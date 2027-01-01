package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.PRESS_HOUSE;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

import com.simibubi.create.AllItems;
import dev.zythis.coppermine.DirectMillGameTests.Build;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopPlanReturnGameTests {
    private static Build start(GameTestHelper h) {
        var b = new Build(h, PRESS_HOUSE, 2);
        b.starter();
        b.extend(2);
        b.player.getInventory().selected = 7;
        return b;
    }

    private static void running(Build b, WorkshopLot lot, int tier) {
        String issue = WorkshopTrial.check(b.level, lot, b.tier(tier), false);
        b.h.assertTrue(issue.isEmpty(), issue);
    }

    private static void begin(Build b) {
        WorkshopCommission.upgradeTick(b.player, b.ledger().getCompound(MillUpgrade.KEY));
        var site = WorkshopSetup.Site.resolve(b.player, CompletedBuilding.idOf(b.record));
        b.h.assertTrue(WorkshopCommission.current(b.player, b.player.getMainHandItem(), site), "No active upgrade plan");
    }

    private static void teach(Build b, UUID id) {
        var p = b.player;
        var setup = WorkshopService.inspect(p, id);
        b.h.assertTrue(WorkshopCommission.current(p, p.getMainHandItem(), setup.site), "Missing current plan");
        var menu = WorkshopService.open(p, setup, null, 0, MAIN_HAND);
        for (int i = 0; i < setup.line.nodes.size(); i++) {
            if (setup.line.nodes.get(i).ready()) continue;
            menu = BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.PASTE,
                menu.getUUID("Session"), i, ""));
            b.h.assertTrue(menu.contains("Service"), "Lost setup at connection " + i);
        }
        var actual = WorkshopService.inspect(p, id);
        b.h.assertTrue(actual.ready() && actual.trained() && p.getMainHandItem().isEmpty(), "Plan did not file");
    }

    private static void finish(Build b, int tier) {
        b.player.setPos(Vec3.atBottomCenterOf(b.first.local(2, 1, 0)));
        teach(b, CompletedBuilding.idOf(b.record));
        b.player.getInventory().selected = 8;
        b.choose(21);
        b.h.assertTrue(b.record.getInt("Stage") == tier, "Upgrade did not finish");
        b.player.getInventory().selected = 7;
    }

    private static SimpleContainer replace(Build b, UUID id, WorkshopLot lot) {
        var p = b.player;
        p.setPos(Vec3.atBottomCenterOf(lot.local(2, 1, 4)));
        WorkshopCommission.use(p, MAIN_HAND, lot.local(2, 1, 3));
        var original = p.getInventory().removeItemNoUpdate(p.getInventory().selected);
        var guide = WorkshopCommission.guide(original);
        b.h.assertTrue(guide.getInt("Configured") == 1 && guide.getInt("Total") == 4, "No partial plan");
        var box = new SimpleContainer(original);
        p.setPos(Vec3.atBottomCenterOf(lot.ground().above()));
        b.h.assertTrue(WorkshopCommission.recover(p, lot.ground()), "Recovery at original corner failed");
        var setup = WorkshopService.inspect(p, id);
        b.h.assertTrue(setup.line.nodes.getFirst().ready() && !setup.trained()
            && !WorkshopCommission.current(p, original, setup.site)
            && WorkshopCommission.current(p, p.getMainHandItem(), setup.site), "Reissue state or serial");
        return box;
    }

    private static void retrieve(Build b, SimpleContainer box, String phase) {
        var p = b.player;
        p.setPos(Vec3.atCenterOf(b.first.ground().above(23)));
        var original = box.removeItemNoUpdate(0);
        var guide = WorkshopCommission.guide(original);
        b.h.assertTrue(guide.getInt("Configured") == 1 && guide.getList("Targets", 10).size() == 4, "Stored sheet changed");
        p.setItemInHand(OFF_HAND, original);
        p.getInventory().tick();
        b.h.assertTrue(p.getOffhandItem().isEmpty(), "Returned " + guide.getString("Job") + " 1/4 still in offhand " + phase);
    }

    @GameTest(template = "works_lot", batch = "workshop_plan_return", timeoutTicks = 600)
    public static void afterPaidBuilderFiling(GameTestHelper h) {
        var b = start(h);
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            begin(b);
            finish(b, 2);
            b.checkBill(2);
            b.direct();
        }).thenWaitUntil(() -> running(b, b.other, 2)).thenExecute(() -> {
            Blueprints.refresh(b.player, Blueprints.active(b.ledger()));
            var box = replace(b, CompletedBuilding.idOf(b.ticket), b.other);
            teach(b, CompletedBuilding.idOf(b.ticket));
            b.finish();
            h.assertTrue(b.player.getMainHandItem().isEmpty(), "Replacement not filed");
            // Round-trip the player's persisted ledger and inventory while the first plan is elsewhere.
            b.player.load(b.player.saveWithoutId(new CompoundTag()));
            retrieve(b, box, "after filing and player reload");
            b.barrel(b.other, 2, 1).setItem(0, new ItemStack(Items.COPPER_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(b.barrel(b.other, 2, 1).countItem(AllItems.COPPER_SHEET.get()) == 1,
            "Filed copy failed to deliver")).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_plan_return", timeoutTicks = 500)
    public static void duringReplacement(GameTestHelper h) {
        var b = start(h);
        var p = b.player;
        var id = CompletedBuilding.idOf(b.record);
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            begin(b);
            var box = replace(b, id, b.first);
            var replacement = p.getMainHandItem().copy();
            var other = VillageBoardGameTests.viewer(b.level, "PlanCarrier");
            other.setGameMode(GameType.SURVIVAL);
            other.setItemInHand(MAIN_HAND, box.removeItemNoUpdate(0));
            other.getInventory().tick();
            box.setItem(0, other.getInventory().removeItemNoUpdate(other.getInventory().selected));
            h.assertFalse(WorkshopCommission.guide(box.getItem(0)).isEmpty(), "The other holder lost the sheet");
            p.setServerLevel(p.server.getLevel(Level.NETHER));
            p.getInventory().tick();
            p.setServerLevel(b.level);
            p.setGameMode(GameType.SPECTATOR);
            p.getInventory().tick();
            p.setGameMode(GameType.SURVIVAL);
            h.assertTrue(ItemStack.matches(replacement, p.getMainHandItem()), "Current guide lost during interruption");
            retrieve(b, box, "beside current replacement");
            h.assertTrue(WorkshopCommission.current(p, p.getMainHandItem(), WorkshopSetup.Site.resolve(p, id)), "Replacement lost");
            finish(b, 2);
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_plan_return", timeoutTicks = 500)
    public static void afterCancellation(GameTestHelper h) {
        var b = start(h);
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            begin(b);
            var box = replace(b, CompletedBuilding.idOf(b.record), b.first);
            var last = new SimpleContainer(b.player.getInventory().removeItemNoUpdate(7));
            h.assertTrue(MillUpgrade.cancel(b.player), "Cancellation failed");
            retrieve(b, last, "after cancellation with the replacement stored");
            retrieve(b, box, "after cancellation");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_plan_return", timeoutTicks = 700)
    public static void oldTierBesideNewTierAndActiveNeighbor(GameTestHelper h) {
        var b = start(h);
        var p = b.player;
        var inv = p.getInventory();
        var id = CompletedBuilding.idOf(b.record);
        var box = new SimpleContainer(1);
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            begin(b);
            box.setItem(0, replace(b, id, b.first).removeItemNoUpdate(0));
            finish(b, 2);
            b.direct();
        }).thenWaitUntil(() -> running(b, b.other, 2)).thenExecute(() -> {
            Blueprints.refresh(p, Blueprints.active(b.ledger()));
            h.assertTrue(inv.getItem(20).isEmpty(), "Expected an empty bag slot");
            inv.setItem(20, inv.removeItemNoUpdate(7));
            p.setPos(Vec3.atBottomCenterOf(b.first.local(2, 1, 0)));
            inv.selected = 8;
            b.extend(3);
            inv.selected = 7;
        }).thenWaitUntil(() -> running(b, b.first, 3)).thenExecute(() -> {
            begin(b);
            var next = WorkshopService.inspect(p, id);
            h.assertTrue(next.line.nodes.size() == 7 && next.line.nodes.stream().filter(WorkshopConnections.Node::ready).count() == 4
                && !next.trained(), "Should teach just the three new conduits");
            var neighbor = WorkshopSetup.Site.resolve(p, CompletedBuilding.idOf(b.ticket));
            var plaque = BlockPos.of(b.record.getLong(BuildingPlaque.KEY));
            h.assertFalse(b.level.isEmptyBlock(plaque), "Expected a plaque");
            b.level.setBlockAndUpdate(plaque, Blocks.AIR.defaultBlockState());
            var ordinary = Blueprints.print(p, new CompoundTag(), "Personal print", false);
            h.assertTrue(inv.add(ordinary.copy()), "Print did not fit");
            retrieve(b, box, "at the next tier");
            h.assertTrue(WorkshopCommission.current(p, p.getMainHandItem(), next.site)
                && WorkshopCommission.current(p, inv.getItem(20), neighbor) && inv.items.stream().anyMatch(i -> ItemStack.matches(i, ordinary)),
                "Current upgrade, active neighbor or ordinary blueprint removed");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_plan_return", timeoutTicks = 600)
    public static void rotatedPrivateCancellationReturnsOrdinaryPrint(GameTestHelper h) {
        var b = start(h);
        var p = b.player;
        var lot = WorkshopLot.of(PRESS_HOUSE, b.other.local(4, 0, 8), Direction.NORTH);
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            begin(b);
            finish(b, 2);
            var original = CompletedBuilding.find(b.level, CompletedBuilding.idOf(b.record));
            var saved = WorkshopCapture.inspect(p, original, false);
            h.assertTrue(saved.issue().isEmpty() && WorkshopDesign.save(p, "Birch", saved.drawing()).startsWith("Saved"), "Capture");
            var row = SchematicShelf.catalog(p).getList("Rows", 10).stream().map(CompoundTag.class::cast)
                .filter(r -> r.getBoolean(WorkshopDesign.KEY)).findFirst().orElseThrow();
            b.ticket = b.anchor(lot, row.getString("Key"));
            b.install(lot, b.tier(2));
        }).thenWaitUntil(() -> running(b, lot, 2)).thenExecute(() -> {
            var plot = Blueprints.active(b.ledger());
            Blueprints.refresh(p, plot);
            var box = replace(b, CompletedBuilding.idOf(b.ticket), lot);
            h.assertTrue(Blueprints.recover(p, plot) == 1, "Private print recovery failed");
            retrieve(b, box, "after private cancellation");
            h.assertFalse(Blueprints.find(p, b.ticket).isEmpty(), "Recovered private blueprint lost");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_plan_return", timeoutTicks = 600)
    public static void optionalBenchFailedAndSuccessfulReissue(GameTestHelper h) {
        var b = start(h);
        var p = b.player;
        var inv = p.getInventory();
        var id = CompletedBuilding.idOf(b.record);
        h.startSequence().thenWaitUntil(() -> running(b, b.first, 2)).thenExecute(() -> {
            begin(b);
            finish(b, 2);
            for (var cell : WorkshopClockmaker.plan().oriented(b.first.forward())) {
                var at = b.first.ground().offset(cell.offset());
                if (!cell.matches(b.level, at)) {
                    h.assertTrue(b.level.isEmptyBlock(at), "Clockmaker collision " + at);
                    b.level.setBlockAndUpdate(at, cell.sample());
                }
            }
        }).thenExecuteAfter(20, () -> {
            var setup = WorkshopService.inspect(p, id);
            h.assertTrue(setup.bench && !setup.trained() && setup.line.nodes.size() == 12, "Bench should require setup");
            var plaque = BlockPos.of(b.record.getLong(BuildingPlaque.KEY));
            p.setPos(Vec3.atBottomCenterOf(plaque.relative(b.first.forward().getOpposite())));
            var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE, plaque, b.level.dimension().location().toString(), "");
            var menu = WorkshopService.open(p, setup, door, 0, null);
            var original = inv.items.stream().filter(i -> WorkshopCommission.current(p, i, setup.site)).findFirst().orElseThrow();
            var box = new SimpleContainer(inv.removeItemNoUpdate(inv.items.indexOf(original)));
            for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) if (inv.getItem(i).isEmpty())
                inv.setItem(i, new ItemStack(Items.GRAVEL));
            h.assertFalse(WorkshopCommission.supply(p, WorkshopService.inspect(p, id), true).isEmpty(), "Full bag allowed reissue");
            h.assertTrue(WorkshopCommission.current(p, original, setup.site), "Failed reissue invalidated current plan");
            inv.setItem(7, ItemStack.EMPTY);
            inv.setItem(20, ItemStack.EMPTY);
            var renewed = BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.REISSUE,
                menu.getUUID("Session"), 0, ""));
            h.assertTrue(renewed.contains("Service") && WorkshopCommission.current(p, inv.getItem(20), setup.site),
                "No replacement from plaque");
            h.assertTrue(inv.removeItemNoUpdate(21).is(Items.GRAVEL), "Expected only the staged filler");
            inv.setItem(21, box.removeItemNoUpdate(0));
            inv.tick();
            h.assertTrue(WorkshopCommission.current(p, inv.getItem(20), setup.site), "Bench replacement lost");
            h.assertTrue(inv.getItem(21).isEmpty(), "Original bench plan still in bag");
            p.setItemInHand(MAIN_HAND, inv.removeItemNoUpdate(20));
            teach(b, id);
        }).thenWaitUntil(() -> h.assertTrue(WorkshopClockmaker.ready(b.level, b.first), "Bench stalled")).thenSucceed();
    }
}
