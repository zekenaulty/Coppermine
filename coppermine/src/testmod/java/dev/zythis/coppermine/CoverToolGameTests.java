package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.zythis.coppermine.CopperlineConduitEntity.ItemMode;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Cover Tool (#210): a full-block disguise that leaves every conduit behaviour in place. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class CoverToolGameTests {
    private CoverToolGameTests() {}

    private static CopperlineConduitEntity conduit(GameTestHelper h, BlockPos local) {
        h.setBlock(local, SolarThermalContent.CONDUIT.get());
        return (CopperlineConduitEntity) h.getBlockEntity(local);
    }

    private static ChestBlockEntity chest(GameTestHelper h, BlockPos local) {
        h.setBlock(local, Blocks.CHEST);
        return (ChestBlockEntity) h.getBlockEntity(local);
    }

    private static int count(ChestBlockEntity chest) {
        int n = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) n += chest.getItem(i).getCount();
        return n;
    }

    private static int carried(ServerPlayer p, Item item) {
        return p.getInventory().countItem(item);
    }

    /** A survival player holding the Cover Tool, with the cover block in the other hand. */
    private static ServerPlayer coverer(GameTestHelper h, BlockPos local, ItemStack material) {
        var p = IntegratedKilnGameTests.actor(h, h.absolutePos(local).west(3));
        p.setGameMode(GameType.SURVIVAL);
        p.setShiftKeyDown(false);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SolarThermalContent.COVER_TOOL.get()));
        p.setItemInHand(InteractionHand.OFF_HAND, material);
        return p;
    }

    /** Uses the tool on one face of the block, as a click would. */
    private static InteractionResult use(ServerPlayer p, GameTestHelper h, BlockPos local, Direction face) {
        var at = h.absolutePos(local);
        var hit = Vec3.atCenterOf(at).relative(face, .5);
        return p.gameMode.useItemOn(p, p.serverLevel(), p.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(hit, face, at, false));
    }

    private static boolean full(GameTestHelper h, BlockPos local) {
        var at = h.absolutePos(local);
        return Block.isShapeFullBlock(h.getLevel().getBlockState(at).getCollisionShape(h.getLevel(), at, CollisionContext.empty()));
    }

    private static BlockState facade(GameTestHelper h, BlockPos local) {
        return ((CopperlineConduitEntity) h.getBlockEntity(local)).facade();
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void aCoveredConduitIsASolidCubeThatStillCarriesItems(GameTestHelper h) {
        var source = chest(h, new BlockPos(1, 1, 3));
        var pull = conduit(h, new BlockPos(2, 1, 3));
        var end = conduit(h, new BlockPos(3, 1, 3));
        var target = chest(h, new BlockPos(4, 1, 3));
        source.setItem(0, new ItemStack(Items.FLINT, 16));
        pull.setItemMode(Direction.WEST, ItemMode.EXTRACT);
        end.setItemMode(Direction.EAST, ItemMode.INSERT);
        var local = new BlockPos(2, 1, 3);
        var at = h.absolutePos(local);
        var level = h.getLevel();
        // Draw the fittings for the new item faces first, so the comparison below sees only the cover.
        for (var conduit : List.of(at, at.east()))
            level.setBlockAndUpdate(conduit, SolarThermalContent.CONDUIT.get().computeArms(level, conduit, level.getBlockState(conduit)));
        var arms = h.getBlockState(local);
        h.assertFalse(full(h, local), "a bare conduit was already a full block");
        var p = coverer(h, local, new ItemStack(Items.STONE_BRICKS, 4));
        h.assertTrue(use(p, h, local, Direction.UP) == InteractionResult.CONSUME, "the tool did not cover the conduit");
        h.assertTrue(facade(h, local) == Blocks.STONE_BRICKS.defaultBlockState(), "the cover is " + facade(h, local));
        h.assertTrue(p.getOffhandItem().getCount() == 3, "covering took " + (4 - p.getOffhandItem().getCount()) + " blocks");
        h.assertTrue(p.getMainHandItem().getDamageValue() == 1, "covering cost " + p.getMainHandItem().getDamageValue() + " durability");
        h.assertTrue(h.getBlockState(local) == arms, "covering changed the conduit's arms");
        h.assertTrue(pull.itemMode(Direction.WEST) == ItemMode.EXTRACT, "covering cleared the extracting face");
        h.assertTrue(full(h, local), "a covered conduit is not a full cube");
        var state = level.getBlockState(at);
        for (var face : Direction.values())
            h.assertTrue(state.isFaceSturdy(level, at, face), "the cover's " + face + " face cannot hold a torch or lever");
        h.assertTrue(state.getSoundType(level, at, p) == SoundType.STONE, "a stone brick cover still sounds like copper");
        h.assertFalse(state.isRedstoneConductor(level, at), "the cover made the conduit a redstone conductor");
        h.assertTrue(state.getLightBlock(level, at) == 0, "the cover blocks light");
        h.assertTrue(end.getModelData().get(ConduitFacade.MODEL) == null, "an uncovered neighbour reports a cover");
        h.assertTrue(pull.getModelData().get(ConduitFacade.MODEL) == facade(h, local), "the model does not see the cover");
        h.succeedWhen(() -> {
            h.assertTrue(count(source) == 0, "the covered conduit stopped extracting: " + count(source) + " left");
            h.assertTrue(count(target) == 16, "the covered line delivered " + count(target));
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void logsFollowTheClickedFaceAndASwapReturnsTheOldCover(GameTestHelper h) {
        var local = new BlockPos(3, 2, 3);
        conduit(h, local);
        var p = coverer(h, local, new ItemStack(Items.OAK_LOG, 2));
        use(p, h, local, Direction.EAST);
        h.assertTrue(facade(h, local) == Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.X),
                "a log clicked on its east face is " + facade(h, local));
        h.assertTrue(use(p, h, local, Direction.EAST) == InteractionResult.CONSUME, "repeating the same cover failed");
        h.assertTrue(p.getOffhandItem().getCount() == 1 && p.getMainHandItem().getDamageValue() == 1,
                "repeating the same cover used a block or durability");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BIRCH_LOG, 1));
        use(p, h, local, Direction.UP);
        h.assertTrue(facade(h, local) == Blocks.BIRCH_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y),
                "the swapped log is " + facade(h, local));
        h.assertTrue(carried(p, Items.OAK_LOG) == 1, "the swap did not return the oak log");
        h.assertTrue(carried(p, Items.BIRCH_LOG) == 0, "the swap did not use the birch log");
        h.assertTrue(p.getMainHandItem().getDamageValue() == 2, "the swap cost " + p.getMainHandItem().getDamageValue() + " durability in all");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void anEmptyOtherHandTakesTheCoverBack(GameTestHelper h) {
        var local = new BlockPos(3, 2, 3);
        conduit(h, local);
        var p = coverer(h, local, ItemStack.EMPTY);
        h.assertTrue(use(p, h, local, Direction.UP) == InteractionResult.FAIL, "an empty hand on a bare conduit did something");
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BRICKS, 1));
        use(p, h, local, Direction.UP);
        h.assertTrue(facade(h, local) != null && p.getOffhandItem().isEmpty(), "the bricks did not cover the conduit");
        h.assertTrue(use(p, h, local, Direction.UP) == InteractionResult.CONSUME, "the cover was not taken back");
        h.assertTrue(facade(h, local) == null, "the cover is still on");
        h.assertTrue(carried(p, Items.BRICKS) == 1, "the bricks did not come back");
        h.assertFalse(full(h, local), "an uncovered conduit kept the full shape");
        // In creative, covering takes nothing and removal gives nothing back.
        p.setGameMode(GameType.CREATIVE);
        p.getInventory().clearContent();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(SolarThermalContent.COVER_TOOL.get()));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.MOSSY_COBBLESTONE, 1));
        use(p, h, local, Direction.UP);
        h.assertTrue(facade(h, local) == Blocks.MOSSY_COBBLESTONE.defaultBlockState(), "creative covering failed");
        h.assertTrue(p.getOffhandItem().getCount() == 1, "creative covering used the block");
        p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        use(p, h, local, Direction.UP);
        h.assertTrue(facade(h, local) == null && carried(p, Items.MOSSY_COBBLESTONE) == 0, "creative removal duplicated the cover");
        h.succeed();
    }

    /** The case from the kinetic conduit question: a cog on a remote conduit beside a press or mixer is refused. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void machinesCogsGlassAndPartialBlocksAreRefused(GameTestHelper h) {
        var local = new BlockPos(3, 2, 3);
        h.setBlock(local, SolarThermalContent.REMOTE.get());
        var remote = (CopperlineConduitEntity) h.getBlockEntity(local);
        var press = local.east();
        var mixer = local.west();
        h.setBlock(press, AllBlocks.MECHANICAL_PRESS.getDefaultState());
        h.setBlock(mixer, AllBlocks.MECHANICAL_MIXER.getDefaultState());
        var pressBefore = h.getBlockState(press);
        var mixerBefore = h.getBlockState(mixer);
        var arms = h.getBlockState(local);
        var refused = List.of(AllBlocks.COGWHEEL.asItem(), AllBlocks.LARGE_COGWHEEL.asItem(), AllBlocks.SHAFT.asItem(),
                AllBlocks.MECHANICAL_PRESS.asItem(), Items.CHEST, Items.FURNACE, Items.GLASS, Items.OAK_LEAVES,
                Items.OAK_SLAB, Items.STONE_STAIRS, Items.OAK_FENCE, Items.TORCH, Items.STICK, Items.WATER_BUCKET,
                SolarThermalContent.CONDUIT.get().asItem(), SolarThermalContent.REMOTE.get().asItem());
        var p = coverer(h, local, ItemStack.EMPTY);
        for (var item : refused) {
            p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(item, 2));
            h.assertTrue(use(p, h, local, Direction.NORTH) == InteractionResult.FAIL, item + " was accepted as a cover");
            h.assertTrue(remote.facade() == null, item + " covered the remote conduit");
            h.assertTrue(p.getOffhandItem().is(item) && p.getOffhandItem().getCount() == 2, item + " was consumed");
        }
        h.assertTrue(p.getMainHandItem().getDamageValue() == 0, "refusals cost durability");
        h.assertTrue(h.getBlockState(local) == arms, "a refusal changed the conduit");
        h.assertTrue(h.getBlockState(press) == pressBefore && h.getBlockState(mixer) == mixerBefore, "a refusal changed the machines");
        h.assertTrue(((KineticBlockEntity) h.getBlockEntity(press)).getSpeed() == 0, "the press picked up rotation");
        h.assertTrue(((KineticBlockEntity) h.getBlockEntity(mixer)).getSpeed() == 0, "the mixer picked up rotation");
        // The tool does nothing to a block that is not a conduit, so the block in the other hand is not placed either.
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STONE, 1));
        h.assertTrue(use(p, h, press, Direction.UP) == InteractionResult.FAIL, "the tool acted on the press");
        h.assertTrue(h.getBlockState(press) == pressBefore && h.getBlockState(press.above()).isAir(), "the press was changed or built on");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void breakingACoveredConduitDropsTheConduitAndItsCover(GameTestHelper h) {
        var local = new BlockPos(3, 2, 3);
        var conduit = conduit(h, local);
        conduit.setFacade(Blocks.POLISHED_ANDESITE.defaultBlockState());
        var at = h.absolutePos(local);
        var drops = Block.getDrops(h.getBlockState(local), h.getLevel(), at, conduit);
        h.assertTrue(drops.stream().anyMatch(s -> s.is(SolarThermalContent.CONDUIT.get().asItem())), "the conduit did not drop itself: " + drops);
        h.assertTrue(drops.stream().filter(s -> s.is(Items.POLISHED_ANDESITE)).mapToInt(ItemStack::getCount).sum() == 1,
                "the cover did not drop exactly once: " + drops);
        h.getLevel().destroyBlock(at, true);
        h.assertItemEntityPresent(Items.POLISHED_ANDESITE, local, 2);
        h.assertItemEntityPresent(SolarThermalContent.CONDUIT.get().asItem(), local, 2);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theCoverSurvivesSavingAndReachesTheClient(GameTestHelper h) {
        var local = new BlockPos(3, 2, 3);
        var conduit = conduit(h, local);
        var log = Blocks.SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Z);
        conduit.setFacade(log);
        var registries = h.getLevel().registryAccess();
        var saved = conduit.saveWithoutMetadata(registries);
        var copy = new CopperlineConduitEntity(conduit.getBlockPos(), conduit.getBlockState());
        copy.loadWithComponents(saved, registries);
        h.assertTrue(copy.facade() == log, "the cover did not survive saving: " + copy.facade());
        var update = new CopperlineConduitEntity(conduit.getBlockPos(), conduit.getBlockState());
        update.loadWithComponents(conduit.getUpdateTag(registries), registries);
        h.assertTrue(update.facade() == log, "the client update lost the cover: " + update.facade());
        conduit.setFacade(null);
        var bare = new CopperlineConduitEntity(conduit.getBlockPos(), conduit.getBlockState());
        bare.loadWithComponents(conduit.getUpdateTag(registries), registries);
        h.assertTrue(bare.facade() == null, "a removed cover came back from the update tag");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aLeverHoldsOnTheCoverWithoutPoweringThroughAndDropsWhenItGoes(GameTestHelper h) {
        var local = new BlockPos(3, 2, 3);
        var conduit = conduit(h, local);
        var lever = local.west();
        var lamp = local.east();
        h.setBlock(lamp, Blocks.REDSTONE_LAMP);
        var p = coverer(h, local, new ItemStack(Items.STONE, 1));
        use(p, h, local, Direction.WEST);
        var attached = Blocks.LEVER.defaultBlockState().setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL)
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, Direction.WEST);
        h.assertTrue(attached.canSurvive(h.getLevel(), h.absolutePos(lever)), "a lever cannot hang on the cover");
        h.setBlock(lever, attached);
        ((LeverBlock) Blocks.LEVER).pull(h.getBlockState(lever), h.getLevel(), h.absolutePos(lever), null);
        h.runAfterDelay(4, () -> {
            h.assertTrue(h.getBlockState(lever).getValue(LeverBlock.POWERED), "the lever did not switch on");
            h.assertFalse(h.getBlockState(lamp).getValue(RedstoneLampBlock.LIT), "the lever powered the lamp through the cover");
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            use(p, h, local, Direction.WEST);
            h.assertTrue(conduit.facade() == null, "the cover was not removed");
            h.assertTrue(h.getBlockState(lever).isAir(), "the lever outlived its support");
            h.assertItemEntityPresent(Items.LEVER, lever, 2);
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aChannelSwitchOnACoveredConduitStillDrivesItsChannel(GameTestHelper h) {
        var local = new BlockPos(3, 2, 3);
        var hub = conduit(h, local);
        int orange = DyeColor.ORANGE.getId();
        hub.port(ConduitDomain.REDSTONE, Direction.WEST).extract = true;
        hub.portsChanged();
        var p = coverer(h, local, new ItemStack(Items.DEEPSLATE_TILES, 1));
        use(p, h, local, Direction.WEST);
        h.assertTrue(hub.facade() != null, "the conduit was not covered");
        h.setBlock(local.west(), LightingContent.SWITCH.get().defaultBlockState()
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACE, AttachFace.WALL)
                .setValue(FaceAttachedHorizontalDirectionalBlock.FACING, Direction.WEST));
        var panel = (ChannelSwitchEntity) h.getBlockEntity(local.west());
        panel.setChannel(0, orange);
        panel.toggle(0);
        var level = h.getLevel();
        var at = hub.getBlockPos();
        h.runAfterDelay(4, () -> {
            h.assertTrue(ConduitRedstone.level(level, at, orange) == 15, "the switch on the covered conduit did not reach the network");
            p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            use(p, h, local, Direction.WEST);
            h.assertTrue(hub.facade() == null, "the cover was not removed");
            h.assertTrue(h.getBlockState(local.west()).is(LightingContent.SWITCH.get()), "removing the cover dropped the switch");
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(ConduitRedstone.level(level, at, orange) == 15, "the channel fell when the cover came off");
            h.succeed();
        });
    }
}
