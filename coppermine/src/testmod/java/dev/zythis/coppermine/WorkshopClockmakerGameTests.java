package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Feed each part to Create's open hand. The tests never write an assembly step or supply a finished mechanism. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopClockmakerGameTests {
    private static final VillageBlueprint PRESS = VillageBlueprint.PRESS_HOUSE;

    private record Bench(GameTestHelper h, WorkshopLot lot, ServerPlayer player, DeployerBlockEntity hand,
                         DepotBlockEntity work, DepotBlockEntity press) {
        void running() {
            h.assertTrue(WorkshopClockmaker.ready(h.getLevel(), lot), "waiting for " + lot.forward() + " bench at " + hand.getSpeed());
            var net = hand.getOrCreateNetwork();
            if (h.getLevel().getBlockEntity(lot.local(5, 2, 2)) instanceof CompactWaterMillEntity mill)
                h.assertTrue(mill.selectedRpm() == 16 && Math.abs(hand.getSpeed()) == 32
                    && net.calculateCapacity() == mill.availableBudget() && net.calculateStress() == 896,
                    "expected two 32 RPM presses and three 32 RPM hands on the same drive");
            else h.assertTrue(net.calculateCapacity() == 256 && net.calculateStress() == 224, "expected 224 SU of 256");
        }

        void pause(boolean pause) {
            var pos = lot.local(4, 3, 4);
            var state = h.getLevel().getBlockState(pos);
            if (state.getValue(LeverBlock.POWERED) != pause)
                ((LeverBlock) state.getBlock()).pull(state, h.getLevel(), pos, player);
            h.assertTrue(h.getLevel().hasNeighborSignal(hand.getBlockPos()) == pause, "switch missed the hand");
        }

        ItemStack held() { return hand.getPlayer().getMainHandItem(); }

        // Ray trace from the marked standing space. Hitting the casing instead of the fingers doesn't load a part.
        void offer(ItemStack supply, boolean sheet) {
            var at = sheet ? work.getBlockPos() : hand.getBlockPos();
            var aim = Vec3.atBottomCenterOf(at).add(0, sheet ? .8 : .04, 0);
            var hit = h.getLevel().clip(new ClipContext(player.getEyePosition(), aim, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
            h.assertTrue(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(at)
                && hit.getDirection() == (sheet ? Direction.UP : Direction.DOWN), "cannot reach " + at + " from the aisle");
            player.setItemInHand(InteractionHand.MAIN_HAND, supply);
            player.gameMode.useItemOn(player, h.getLevel(), supply, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(player.getMainHandItem().isEmpty(), "part refused or unexpected hand contents at " + at);
        }

        void moveSheet() {
            var port = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, press.getBlockPos(), Direction.UP);
            h.assertTrue(port != null, "press Depot is missing");
            var sheet = port.extractItem(0, 1, false);
            h.assertTrue(sheet.is(AllItems.GOLDEN_SHEET.get()) && press.getHeldItem().isEmpty(), "lost pressed sheet");
            offer(sheet, true);
        }
    }

    /** Set only the paid shaft couplings. These tests exercise the manual reach and wrong-part controls. */
    static void couple(GameTestHelper h, WorkshopLot lot) {
        var level = h.getLevel();
        var targets = ClockmakerLine.targets(level, lot);
        h.assertTrue(targets.size() == 8, "missing Clockmaker targets");
        for (var t : targets) {
            var pipe = (CopperlineConduitEntity) level.getBlockEntity(t.pos());
            var shaft = ClockmakerLine.shafts(lot, t.key());
            for (var face : Direction.values()) if (pipe.shaftCoupled(face) != shaft.contains(face))
                h.assertTrue(pipe.toggleShaft(face, false), "shaft refused at " + t.key());
        }
    }

    private static Bench build(GameTestHelper h, int x, int z, Direction facing) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(PRESS, h.absolutePos(new BlockPos(x, 1, z)), facing);
        var cells = WorkshopPlan.of(PRESS, 2, "water").plan().oriented(facing);
        for (var cell : cells) if (!cell.sample().isAir() && !cell.sample().is(Blocks.WATER))
            level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        for (var cell : cells) if (cell.symbol() == 'U')
            level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        for (var cell : WorkshopClockmaker.plan().oriented(facing)) {
            var at = lot.ground().offset(cell.offset());
            h.assertTrue(lot.bounds().isInside(at) && level.isEmptyBlock(at), "bench would overwrite " + at);
            if (!cell.sample().isAir()) level.setBlockAndUpdate(at, cell.sample());
        }
        couple(h, lot);
        var player = IntegratedKilnGameTests.actor(h, lot.local(4, 1, 4));
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        player.setPos(Vec3.atBottomCenterOf(lot.local(4, 1, 4)));
        return new Bench(h, lot, player,
            (DeployerBlockEntity) level.getBlockEntity(lot.local(5, 3, 4)),
            (DepotBlockEntity) level.getBlockEntity(lot.local(5, 1, 4)),
            (DepotBlockEntity) level.getBlockEntity(lot.local(1, 1, 2)));
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers")
    public static void clockmakerUsesOnlySpareCellsAtEveryTier(GameTestHelper h) {
        var tiers = List.of(ConstructionPlan.preset(PRESS.name(), false, false),
            WorkshopPlan.of(PRESS, 2, "water").plan(), WorkshopPlan.of(PRESS, 3, "automatic").plan(),
            WorkshopPlan.of(PRESS, 4, "forge").plan(), WorkshopPlan.of(PRESS, 5, "forge").plan());
        for (var facing : Direction.Plane.HORIZONTAL) {
            var lot = WorkshopLot.of(PRESS, BlockPos.ZERO, facing);
            var bench = new HashSet<BlockPos>();
            for (var cell : WorkshopClockmaker.plan().oriented(facing))
                h.assertTrue(lot.bounds().isInside(cell.offset()) && bench.add(cell.offset()), "bad bench offset " + cell.offset());
            for (var tier : tiers) for (var cell : tier.oriented(facing))
                h.assertFalse(bench.contains(cell.offset()), "bench overlaps " + tier.title() + " at " + cell.offset());
        }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 2400)
    public static void pressAndHandFinishFiveRoundsInEveryRotation(GameTestHelper h) {
        assemble(h, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 2400)
    public static void gearedPressAndBenchKeepEveryStroke(GameTestHelper h) {
        assemble(h, true);
    }

    private static void assemble(GameTestHelper h, boolean geared) {
        var recipe = SequencedAssemblyHelper.findRecipesForProduct(h.getLevel(), AllItems.PRECISION_MECHANISM.get()).getFirst();
        h.assertTrue(SequencedAssemblyHelper.totalSteps(recipe.value()) == 15, "check the five-round bill");
        var shops = List.of(build(h, 7, 2, Direction.SOUTH), build(h, 15, 10, Direction.NORTH),
            build(h, 1, 16, Direction.EAST), build(h, 21, 20, Direction.WEST));
        if (geared) for (var b : shops) {
            var lot = b.lot;
            var high = lot.forward().getCounterClockWise();
            var hub = lot.local(5, 2, 2);
            h.getLevel().setBlockAndUpdate(hub, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, high.getAxis()));
            var mill = (CompactWaterMillEntity) h.getLevel().getBlockEntity(hub);
            h.assertTrue(mill.setSelectedRpm(16), "cannot set bench motor");
            var gear = CompoundGearboxContent.TIERS.getFirst().get().defaultBlockState();
            h.getLevel().setBlockAndUpdate(lot.local(4, 2, 2), gear.setValue(BlockStateProperties.FACING, high));
            h.getLevel().setBlockAndUpdate(lot.local(6, 3, 3), gear.setValue(BlockStateProperties.FACING, lot.forward()));
        }
        var sequence = h.startSequence()
            .thenWaitUntil(() -> shops.forEach(Bench::running))
            .thenExecute(() -> shops.forEach(b -> b.press.setHeldItem(new ItemStack(Items.GOLD_INGOT))))
            .thenWaitUntil(() -> shops.forEach(b -> h.assertTrue(b.press.getHeldItem().is(AllItems.GOLDEN_SHEET.get()),
                "original press has not made a sheet")))
            .thenExecute(() -> shops.forEach(Bench::moveSheet));
        var order = List.of(AllBlocks.COGWHEEL.asItem(), AllBlocks.LARGE_COGWHEEL.asItem(), Items.IRON_NUGGET);
        for (int stroke = 1; stroke <= 15; stroke++) {
            int step = stroke;
            var part = order.get((step - 1) % 3);
            sequence.thenExecute(() -> shops.forEach(b -> b.offer(new ItemStack(part), false)))
                .thenWaitUntil(() -> {
                    for (var b : shops) {
                        var piece = b.work.getHeldItem();
                        // The last stroke can roll salvage. Only a real output of this recipe is acceptable.
                        boolean done = step < 15 ? SequencedAssemblyHelper.matchingTransitionalStep(piece, recipe) == step
                            : recipe.value().resultPool.stream().anyMatch(r -> ItemStack.matches(r.getStack(), piece));
                        h.assertTrue(done && piece.getCount() == 1 && b.held().isEmpty(),
                            b.lot.forward() + " stroke " + step + " saw " + piece + " and " + b.held());
                    }
                });
        }
        sequence.thenExecute(() -> shops.forEach(Bench::running));
        if (geared) {
            // A backwards box is still a running reduction gear. Do not bless a mismatched press via the bench.
            var b = shops.getFirst();
            var shaft = b.lot.local(4, 2, 2);
            var level = h.getLevel();
            var press = (MechanicalPressBlockEntity) level.getBlockEntity(WorkshopPlan.anchor(b.lot, PRESS));
            sequence.thenExecute(() -> level.removeBlock(shaft, false))
                .thenWaitUntil(() -> h.assertTrue(press.getSpeed() == 0, "shaft removal"))
                .thenExecute(() -> level.setBlockAndUpdate(shaft, CompoundGearboxContent.TIERS.getFirst().get()
                    .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.WEST)))
                .thenWaitUntil(() -> h.assertTrue(Math.abs(press.getSpeed()) == 8 && Math.abs(b.hand.getSpeed()) == 32,
                    "press and hand must both be turning"))
                .thenExecute(() -> {
                    String problem = WorkshopClockmaker.issue(level, b.lot);
                    h.assertTrue(problem.contains("HIGH east") && problem.contains(shaft.toShortString()),
                        "bench accepted a backwards press gear " + problem);
                });
        }
        sequence.thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 700)
    public static void wrongPartPauseAndDisconnectedBranchKeepTheWork(GameTestHelper h) {
        var b = build(h, 11, 12, Direction.EAST);
        var level = h.getLevel();
        // An optional player switch on the aisle-side post can pause the first hand.
        level.setBlockAndUpdate(b.lot.local(4, 3, 4), Blocks.LEVER.defaultBlockState()
            .setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.WALL)
            .setValue(BlockStateProperties.HORIZONTAL_FACING, b.lot.forward()));
        var shaft = b.lot.local(6, 3, 3);
        var original = level.getBlockState(shaft);
        var recipe = SequencedAssemblyHelper.findRecipesForProduct(level, AllItems.PRECISION_MECHANISM.get()).getFirst();
        h.startSequence().thenWaitUntil(b::running)
            .thenExecute(() -> {
                b.offer(AllItems.GOLDEN_SHEET.asStack(), true);
                b.offer(new ItemStack(Items.IRON_NUGGET), false);
            }).thenIdle(85)
            .thenExecute(() -> {
                h.assertTrue(b.held().is(Items.IRON_NUGGET) && b.work.getHeldItem().is(AllItems.GOLDEN_SHEET.get()),
                    "wrong part was spent");
                b.pause(true);
                var at = b.hand.getBlockPos();
                var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atBottomCenterOf(at), Direction.DOWN, at, false);
                b.player.gameMode.useItemOn(b.player, level, ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
                h.assertTrue(b.player.getMainHandItem().is(Items.IRON_NUGGET) && b.held().isEmpty(), "could not recover the nugget");
                b.player.getInventory().setItem(1, b.player.getMainHandItem());
                b.offer(AllBlocks.COGWHEEL.asStack(), false);
            }).thenIdle(85)
            .thenExecute(() -> {
                h.assertTrue(b.held().is(AllBlocks.COGWHEEL.asItem()) && b.work.getHeldItem().is(AllItems.GOLDEN_SHEET.get()),
                    "lever failed to pause before the stroke");
                b.pause(false);
            })
            .thenWaitUntil(() -> h.assertTrue(SequencedAssemblyHelper.matchingTransitionalStep(b.work.getHeldItem(), recipe) == 1,
                "first step did not restart"))
            .thenIdle(50)
            .thenExecute(() -> level.removeBlock(shaft, false))
            .thenWaitUntil(() -> h.assertTrue(!WorkshopClockmaker.ready(level, b.lot) && b.hand.getSpeed() == 0
                && WorkshopTrial.check(level, b.lot, WorkshopPlan.of(PRESS, 2, "water"), true).isEmpty(),
                "disconnecting the branch disturbed the press"))
            .thenExecute(() -> b.offer(AllBlocks.LARGE_COGWHEEL.asStack(), false))
            .thenIdle(85)
            .thenExecute(() -> {
                h.assertTrue(SequencedAssemblyHelper.matchingTransitionalStep(b.work.getHeldItem(), recipe) == 1
                    && b.held().is(AllBlocks.LARGE_COGWHEEL.asItem()), "stalled hand lost a part or advanced");
                level.setBlockAndUpdate(shaft, original);
            })
            .thenWaitUntil(() -> h.assertTrue(SequencedAssemblyHelper.matchingTransitionalStep(b.work.getHeldItem(), recipe) == 2
                && b.held().isEmpty() && b.player.getInventory().getItem(1).is(Items.IRON_NUGGET), "restart lost work"))
            .thenSucceed();
    }
}
