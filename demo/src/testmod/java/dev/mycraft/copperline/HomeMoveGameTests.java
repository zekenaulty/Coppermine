package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.nio.file.Files;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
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
@GameTestHolder("mycraft")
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
}
