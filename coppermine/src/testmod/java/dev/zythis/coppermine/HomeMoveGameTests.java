package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #285/#300: a whole base moves to a destination, and a revert puts both sites back from the saved snapshot. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HomeMoveGameTests {
    private static float shaftSpeed(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof KineticBlockEntity kinetic ? kinetic.getSpeed() : 0;
    }

    private static int diamonds(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ChestBlockEntity chest ? chest.getItem(0).getCount() : -1;
    }

    @GameTest(template = "test_room", timeoutTicks = 300)
    public static void aMovedBaseTakesItsBlocksStorageMachinesEntitiesAndHomeAndRevertRestoresBothSites(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var min = origin.offset(-2, -1, -2);
        var max = origin.offset(2, 3, 2);
        var shift = new BlockPos(0, 10, 0);
        var target = origin.offset(shift);
        var owner = UUID.randomUUID();

        // The base: a stocked chest, a copper marker, a motor turning a shaft, a sheep and a framed emerald.
        level.setBlockAndUpdate(origin, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(origin)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        level.setBlockAndUpdate(origin.east(), Blocks.COPPER_BLOCK.defaultBlockState());
        var motor = origin.north();
        var shaft = motor.west();
        RollCrusherGameTests.motor(level, motor, Direction.WEST, 16);
        level.setBlockAndUpdate(shaft, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        var sheep = EntityType.SHEEP.create(level);
        sheep.setNoAi(true);
        sheep.moveTo(Vec3.atBottomCenterOf(origin.south()));
        level.addFreshEntity(sheep);
        var wall = origin.offset(-1, 1, 1);
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        var frame = new ItemFrame(level, wall.east(), Direction.EAST);
        frame.setItem(new ItemStack(Items.EMERALD));
        level.addFreshEntity(frame);
        // The destination's own ground, which should fill the old site.
        var ground = max.offset(shift);
        level.setBlockAndUpdate(ground, Blocks.DIRT.defaultBlockState());
        HubContent.Registry.of(server).register(owner, HubContent.Home.WILDS, origin);
        var sheepId = sheep.getUUID();
        var frameId = frame.getUUID();
        var sheepAt = sheep.position();

        h.startSequence().thenWaitUntil(() -> h.assertTrue(shaftSpeed(level, shaft) == 16, "the base's shaft is not turning"))
        .thenExecute(() -> {
            var failure = HomeRelocation.move(level, owner, origin, min, max, target, null);
            h.assertTrue(failure.isEmpty(), "the move was refused: " + failure);
            h.assertTrue(diamonds(level, target) == 7 && level.getBlockState(target.east()).is(Blocks.COPPER_BLOCK),
                "the chest or marker did not move: " + diamonds(level, target));
            h.assertTrue(level.getBlockState(origin).isAir() && level.getBlockState(max).is(Blocks.DIRT),
                "the destination's ground did not fill the old site: " + level.getBlockState(max));
            var movedSheep = level.getEntity(sheepId);
            h.assertTrue(movedSheep instanceof Sheep && movedSheep.position().distanceTo(sheepAt.add(Vec3.atLowerCornerOf(shift))) < .01,
                "the sheep did not move with the base: " + (movedSheep == null ? "missing" : movedSheep.position()));
            h.assertTrue(level.getEntity(frameId) instanceof ItemFrame moved && moved.getItem().is(Items.EMERALD)
                && moved.getPos().equals(wall.east().offset(shift)), "the framed emerald did not move with its wall");
            h.assertTrue(HubContent.Registry.of(server).get(owner, HubContent.Home.WILDS).pos().equals(target),
                "the home address did not follow the base");
            h.assertTrue(Files.exists(HomeRelocation.file(server, owner)), "no revert snapshot was saved");
            h.assertTrue(HomeRelocation.shifted(new CompoundTag(), shift).isEmpty(), "shifting an empty tag invented data");
        })
        .thenWaitUntil(() -> h.assertTrue(shaftSpeed(level, shaft.offset(shift)) == 16,
            "the moved shaft is not turning: " + shaftSpeed(level, shaft.offset(shift))))
        .thenExecute(() -> {
            var failure = HomeRelocation.revert(level, owner);
            h.assertTrue(failure.isEmpty(), "the revert was refused: " + failure);
            h.assertTrue(diamonds(level, origin) == 7 && level.getBlockState(origin.east()).is(Blocks.COPPER_BLOCK),
                "the chest or marker did not come back");
            h.assertTrue(level.getBlockState(target).isAir() && level.getBlockState(ground).is(Blocks.DIRT)
                && level.getBlockState(max).isAir(), "the destination was not put back as it was");
            var back = level.getEntity(sheepId);
            h.assertTrue(back != null && back.position().distanceTo(sheepAt) < .01, "the sheep did not come back");
            h.assertTrue(level.getEntity(frameId) instanceof ItemFrame returned && returned.getPos().equals(wall.east())
                && returned.getItem().is(Items.EMERALD), "the framed emerald did not come back");
            h.assertTrue(HubContent.Registry.of(server).get(owner, HubContent.Home.WILDS).pos().equals(origin),
                "the home address did not come back");
            h.assertTrue(!Files.exists(HomeRelocation.file(server, owner)), "the used snapshot was kept");
            h.assertTrue(HomeRelocation.revert(level, owner).isPresent(), "a second revert found something to undo");
        })
        .thenWaitUntil(() -> h.assertTrue(shaftSpeed(level, shaft) == 16, "the returned shaft is not turning"))
        .thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void aMoveMustLandOnWholeChunks(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var failure = HomeRelocation.move(level, UUID.randomUUID(), origin, origin, origin, origin.east(3), null);
        h.assertTrue(failure.isPresent() && failure.get().contains("chunk"), "a move off the chunk grid was allowed");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void changingArrivalKeepsTheBuildCenteredAcrossMoveReloadAndRevert(GameTestHelper h) {
        var level = h.getLevel();
        var owner = UUID.randomUUID();
        var registry = HubContent.Registry.of(level.getServer());
        var wilds = HubContent.Home.WILDS;
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var arrival = origin.east(2);
        var min = origin.offset(-2, -1, -2);
        var max = origin.offset(2, 2, 2);
        var target = origin.above(10);
        registry.register(owner, wilds, origin);
        registry.setArrival(owner, wilds, arrival);
        var address = registry.get(owner, wilds);
        h.assertTrue(address.origin().equals(origin) && address.arrivalInside(min,max)
            && !address.arrivalInside(min,max.west()) && !address.arrivalInside(min.above(),max)
            && !address.arrivalInside(min,max.below(2)), "an unsafe arrival was accepted or the base shifted");
        h.assertTrue(!registry.homeClearance(wilds, origin, 1) && !registry.homeClearance(wilds, arrival, 1),
            "moving the arrival opened the original site to another team");
        level.setBlockAndUpdate(origin.west(2), Blocks.COPPER_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(arrival.below(), Blocks.STONE.defaultBlockState());
        h.assertTrue(HomeRelocation.move(level,owner,arrival,min,max,target,null).isPresent(),
            "the custom arrival became a valid relocation origin");
        var result = HomeRelocation.move(level,owner,origin,min,max,target,null);
        h.assertTrue(result.isEmpty(), "move failed " + result);
        var restored = HubContent.Registry.load(registry.save(new CompoundTag(), level.registryAccess()),level.registryAccess());
        var moved = restored.get(owner, wilds);
        h.assertTrue(moved.origin().equals(target) && moved.pos().equals(target.east(2))
            && HubContent.safeHome(level, moved.pos()) && level.getBlockState(target.west(2)).is(Blocks.COPPER_BLOCK),
            "arrival offset, support or opposite wall lost on move");
        registry.setArrival(owner, wilds, target.north());
        h.assertTrue(HomeRelocation.revert(level,owner).isEmpty() && registry.get(owner,wilds).equals(address)
            && level.getBlockState(origin.west(2)).is(Blocks.COPPER_BLOCK) && HubContent.safeHome(level,arrival),
            "revert lost the original center or arrival");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void legacyMoveCanRevertAfterChangingArrivalWithinItsNewSite(GameTestHelper h) throws IOException {
        var level = h.getLevel();
        var server = level.getServer();
        var owner = UUID.randomUUID();
        var registry = HubContent.Registry.of(server);
        var wilds = HubContent.Home.WILDS;
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var target = origin.above(10);
        var original = registry.register(owner, wilds, origin);
        level.setBlockAndUpdate(origin, Blocks.COPPER_BLOCK.defaultBlockState());
        h.assertTrue(HomeRelocation.move(level,owner,origin,origin.west(),origin.east(),target,null).isEmpty(),
            "could not set up migration");
        var file = HomeRelocation.file(server, owner);
        var saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        registry.register(owner, wilds, target.east());
        h.assertTrue(HomeRelocation.revert(level,owner).isPresent(), "exact center check ignored on modern record");
        saved.remove("Origin");
        NbtIo.writeCompressed(saved, file);
        registry.register(owner, wilds, target.east(2));
        h.assertTrue(HomeRelocation.revert(level,owner).isPresent() && HomeRelocation.hasRecord(server,owner),
            "legacy snapshot allowed revert from a different site");
        registry.register(owner, wilds, target.east());
        h.assertTrue(HomeRelocation.revert(level,owner).isEmpty() && registry.get(owner,wilds).equals(original)
            && level.getBlockState(origin).is(Blocks.COPPER_BLOCK), "legacy offset made the old move impossible to undo");
        h.succeed();
    }
}
