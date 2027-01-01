package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import dev.zythis.coppermine.BuildingSession.Action;
import dev.zythis.coppermine.MixingHouseGameTests.Line;
import dev.zythis.coppermine.WorkshopActions.Change;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Fixtures stage construction and stock. The service actions, water, transport and recipes run live. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MixingOrderGameTests {
    // Stage both independent endpoints for tests of machine work. The commissioning cases below
    // start from bare conduits and perform the two actual service actions instead.
    static void configure(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan, String key) {
        var level = h.getLevel();
        var job = plan.routes().jobs().installed(level, lot, plan.stage()).stream()
            .filter(j -> j.key().equals(key)).findFirst().orElseThrow();
        for (var target : job.targets()) PressingHouseGameTests.configure(level, target);
        var selector = new WorkshopOrder(level, lot, plan.routes(), job);
        h.assertTrue(selector.fault.isEmpty() && selector.apply(), "Basin selector " + key);
    }

    static boolean idle(GameTestHelper h, WorkshopLot lot) {
        var at = h.getLevel().getBlockEntity(lot.local(1, 1, 3));
        return at instanceof CopperlineConduitEntity pipe && !pipe.port(ConduitDomain.ITEM, lot.forward()).precisionBusy();
    }

    static void commission(GameTestHelper h, ServerPlayer owner, java.util.UUID id) {
        var setup = WorkshopService.inspect(owner, id);
        h.assertTrue(setup != null && setup.unsafe().isEmpty(), "Mixing connections unavailable");
        for (int i = 0; i < setup.line.nodes.size(); i++) {
            if (setup.line.nodes.get(i).ready()) continue;
            var change = new Change(Action.PASTE, i);
            var reply = WorkshopActions.run(owner, setup, change, false);
            if (reply.preview() != null) {
                h.assertTrue(change.equals(reply.preview()) && !setup.order.change.isEmpty(), "unexpected overwrite");
                WorkshopActions.run(owner, WorkshopService.inspect(owner, id), change, true);
            }
            setup = WorkshopService.inspect(owner, id);
            h.assertTrue(setup != null && setup.line.nodes.get(i).ready(), reply.note());
        }
        h.assertTrue(setup.ready() && setup.trained(), "incomplete Mixing lesson");
    }

    private record Shop(Line line, ServerPlayer owner) {
        WorkshopSetup view() {
            var setup = WorkshopService.inspect(owner, line.id);
            line.h.assertTrue(setup != null, "Missing Mixing House service");
            return setup;
        }

        void change(Action action, int index) {
            var key = new Change(action, index);
            var review = WorkshopActions.run(owner, view(), key, false);
            line.h.assertTrue(key.equals(review.preview()), "Expected a preview for " + action + " · " + review.note());
            var receipt = WorkshopActions.run(owner, view(), key, true);
            line.h.assertTrue(receipt.preview() == null, receipt.note());
        }

        void teach() {
            var setup = view();
            line.h.assertTrue(setup.unsafe().isEmpty() && !setup.trained() && setup.line.nodes.size() == 2,
                "Mixing plan " + setup.unsafe());
            WorkshopCommission.supply(owner, setup, false);
            line.h.assertTrue(owner.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 1, "plan absent");
            change(Action.PASTE, 0);
            line.h.assertTrue(!view().ready() && view().line.nodes.getFirst().ready(), "one paste taught both ports");
            change(Action.PASTE, 1);
            line.h.assertTrue(view().ready() && view().trained() && owner.getInventory().countItem(
                VillageBoardContent.BLUEPRINT.get()) == 0, "incomplete line or unfiled plan");
        }
    }

    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 1500)
    public static void portionWaitsForClayThenRestartsAfterAnIdleBarrel(GameTestHelper h) {
        var line = new Line(h, Direction.WEST);
        line.grow(2);
        var shop = new Shop(line, line.register());
        var stock = line.barrel(true);
        var goods = line.barrel(false);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(shop.view().power.isEmpty(), shop.view().power))
            .thenExecute(() -> {
                shop.teach();
                stock.setItem(0, new ItemStack(Items.SAND, 4));
                stock.setItem(1, new ItemStack(Items.GRAVEL, 3));
                stock.setItem(2, new ItemStack(Items.CLAY, 6));
            }).thenIdle(100).thenExecute(() -> {
                h.assertTrue(line.basin.isEmpty() && goods.isEmpty() && WorkshopLink.total(stock) == 13,
                    "an incomplete portion left the barrel");
                stock.setItem(3, new ItemStack(Items.CLAY_BALL, 2));
            }).thenWaitUntil(() -> h.assertTrue(goods.countItem(Items.DIRT) == 4, "waiting for two cold portions"))
            .thenIdle(100).thenExecute(() -> {
                h.assertTrue(line.basin.isEmpty() && stock.countItem(Items.SAND) == 2 && stock.countItem(Items.GRAVEL) == 1
                    && stock.countItem(Items.CLAY) == 6 && WorkshopLink.total(stock) == 9, "excess stock leaked");
                stock.setItem(3, new ItemStack(Items.CLAY_BALL));
            }).thenWaitUntil(() -> h.assertTrue(goods.countItem(Items.DIRT) == 6, "refill failed"))
            .thenIdle(60).thenExecute(() -> {
                h.assertTrue(line.basin.isEmpty() && stock.countItem(Items.SAND) == 1 && stock.countItem(Items.CLAY) == 6
                    && WorkshopLink.total(stock) == 7 && WorkshopLink.total(goods) == 6, "wrong final cold balance");
                LogUtils.getLogger().info("MIX971 cold 3 portions tick={} mixer={} RPM stress={}", h.getTick(),
                    line.mixer.getSpeed(), line.mixer.calculateStressApplied() * Math.abs(line.mixer.getSpeed()));
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 1500)
    public static void oneHotPortionSurvivesAStoppedDriveAndAFullBarrel(GameTestHelper h) {
        var line = new Line(h, Direction.EAST);
        var level = h.getLevel();
        var stop = line.heat.below();
        level.setBlockAndUpdate(line.heat, SolarThermalContent.HEARTH.get().defaultBlockState());
        level.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
        line.grow(3);
        var shop = new Shop(line, line.register());
        var goods = line.barrel(false);
        var brass = AllItems.BRASS_INGOT.get();
        for (int i = 0; i < goods.getContainerSize(); i++) goods.setItem(i, new ItemStack(Items.STONE, 64));
        var shaft = line.lot.local(4, 2, 6);
        var installed = level.getBlockState(shaft);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(shop.view().power.isEmpty(), shop.view().power))
            .thenExecute(() -> {
                shop.teach();
                shop.change(Action.JOB, 1);
                h.assertTrue(shop.view().ready() && shop.view().job.key().equals("brass"), "brass job unavailable");
                line.stock(1);
            }).thenIdle(100).thenExecute(() -> {
                var input = line.basin.getInputInventory();
                h.assertTrue(OreAssayMachineGameTests.count(input, Items.COPPER_INGOT) == 1
                    && OreAssayMachineGameTests.count(input, AllItems.ZINC_INGOT.get()) == 1
                    && line.barrel(true).isEmpty() && line.basin.getOutputInventory().isEmpty(), "cold metals leaked");
                var change = new Change(Action.JOB, 0);
                var reply = WorkshopActions.run(shop.owner(), shop.view(), change, false);
                h.assertTrue(reply.preview() == null && reply.note().contains("Basin")
                    && shop.view().job.key().equals("brass"), "live charge allowed a recipe switch");
                level.removeBlock(shaft, false);
            }).thenWaitUntil(() -> h.assertTrue(line.mixer.getSpeed() == 0, "Mixer still powered"))
            .thenExecute(() -> level.removeBlock(stop, false)).thenIdle(80).thenExecute(() -> {
                h.assertTrue(!line.basin.getInputInventory().isEmpty() && line.basin.getOutputInventory().isEmpty()
                    && shop.view().trained() && !shop.view().power.isEmpty(), "lost history or mixed without drive");
                level.setBlockAndUpdate(shaft, installed);
            }).thenWaitUntil(() -> h.assertTrue(OreAssayMachineGameTests.count(line.basin.getOutputInventory(), brass) == 2,
                "brass did not wait at the blocked exit"))
            .thenIdle(60).thenExecute(() -> {
                for (int depth : new int[]{1, 3}) {
                    var pipe = level.getBlockEntity(line.lot.local(1, 1, depth));
                    pipe.loadWithComponents(pipe.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                }
                h.assertTrue(shop.view().ready() && goods.countItem(brass) == 0 && line.basin.getInputInventory().isEmpty()
                    && goods.removeItem(0, 64).getCount() == 64, "invalid exit or lost blocker");
            }).thenWaitUntil(() -> h.assertTrue(goods.countItem(brass) == 2, "stalled on clearing the exit"))
            .thenIdle(100).thenExecute(() -> {
                h.assertTrue(line.basin.isEmpty() && line.barrel(true).isEmpty() && goods.countItem(brass) == 2
                    && goods.countItem(Items.STONE) == 64 * (goods.getContainerSize() - 1), "wrong final hot balance");
                shop.change(Action.JOB, 0);
                h.assertTrue(shop.view().ready() && shop.view().job.key().equals("dirt"), "clean switch failed");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 2200)
    public static void adjacentMixerCannotLendAChargeOrAnOldDelivery(GameTestHelper h) {
        var first = new Line(h, Direction.SOUTH, new net.minecraft.core.BlockPos(9, 4, 6));
        var other = new Line(h, Direction.SOUTH, new net.minecraft.core.BlockPos(18, 4, 6));
        for (var line : java.util.List.of(first, other)) {
            line.grow(3);
            configure(h, line.lot, line.plan, "dirt");
        }
        var stock = other.barrel(true);
        var goods = first.barrel(false);
        h.startSequence().thenWaitUntil(() -> {
            first.ready();
            other.ready();
        }).thenExecute(() -> {
            first.arm();
            other.arm();
            // The exact same successful recipe, placed by hand, has no routed input receipt.
            first.charge(Items.SAND);
            first.charge(Items.GRAVEL);
            first.charge(Items.CLAY_BALL);
            stock.setItem(0, new ItemStack(Items.SAND));
            stock.setItem(1, new ItemStack(Items.GRAVEL));
            stock.setItem(2, new ItemStack(Items.CLAY_BALL));
        }).thenWaitUntil(() -> h.assertTrue(goods.countItem(Items.DIRT) == 2 && other.done(), "two independent mixes"))
          .thenExecute(() -> {
              other.finish();
              h.assertFalse(first.done(), "borrowed the other lot's receipt");
              WorkshopTrial.clear(first.level, first.lot, first.plan, first.ticket);
              first.arm();
          }).thenIdle(1205).thenExecute(() -> {
              h.assertTrue(WorkshopTrial.remaining(first.level, first.lot, first.plan, first.ticket).contains("expired"),
                  "old goods credited an expired probe");
              WorkshopTrial.clear(first.level, first.lot, first.plan, first.ticket);
              first.arm();
              first.barrel(true).setItem(0, new ItemStack(Items.SAND));
              first.barrel(true).setItem(1, new ItemStack(Items.GRAVEL));
              first.barrel(true).setItem(2, new ItemStack(Items.CLAY_BALL));
          }).thenWaitUntil(() -> h.assertTrue(first.done() && goods.countItem(Items.DIRT) == 4,
              "fresh delivery on the original lot")).thenExecute(first::finish).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "mixing_orders")
    public static void mixerReceiptRequiresOrderedEvidence(GameTestHelper h) {
        var brass = AllItems.BRASS_INGOT.get();
        var zinc = AllItems.ZINC_INGOT.get();
        var bad = new MixingShipment(brass);
        bad.feed(Items.COPPER_INGOT, 2);
        bad.feed(Items.DIRT, 1);
        bad.feed(zinc, 0);
        h.assertFalse(bad.produced(brass), "repeated, refused or foreign input credited");
        bad.feed(zinc, 1);
        bad.collect(brass, 2);
        h.assertFalse(bad.produced(brass) || bad.remaining(false).isEmpty(), "late feed adopted an older batch");
        var probe = new MixingShipment(brass);
        probe.feed(zinc, 1);
        probe.feed(Items.COPPER_INGOT, 1);
        probe.collect(brass, 2);
        h.assertTrue(probe.produced(brass), "missing charge");
        probe.collect(Items.DIRT, 2);
        probe.collect(brass, 0);
        probe.collect(brass, 1);
        h.assertFalse(probe.remaining(false).isEmpty(), "credited a prior, incorrect, refused or partial delivery");
        probe.collect(brass, 1);
        h.assertTrue(probe.remaining(false).isEmpty(), "two new ingots did not count");
        h.succeed();
    }
}
