package dev.zythis.coppermine;

import static dev.zythis.coppermine.BuildingSession.Action.PASTE;

import dev.zythis.coppermine.DirectMillGameTests.Build;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SawmillPlanGameTests {
    private static CompoundTag open(Build b) {
        return MillUpgrade.open(b.player, WorkshopPlan.anchor(b.first, b.family), b.route);
    }

    private static void powered(Build b, int stage) {
        String issue = WorkshopTrial.check(b.level, b.first, b.tier(stage), false);
        b.h.assertTrue(issue.isEmpty(), issue);
    }

    private static CompoundTag paste(Build b, CompoundTag menu, int index) {
        return BuildingSession.act(b.player, new BuildingSession.Request(PASTE, menu.getUUID("Session"), index, ""));
    }

    @GameTest(template = "works_lot", batch = "sawmill_orders", timeoutTicks = 600)
    public static void movedPlansCancelWithoutSpendingOrDuplicating(GameTestHelper h) {
        var b = new Build(h, VillageBlueprint.SAWMILL, 2);
        b.starter();
        b.extend(2);
        var id = CompletedBuilding.idOf(b.record);
        var inv = b.player.getInventory();
        for (int i = 0; i < inv.items.size(); i++)
            if (inv.getItem(i).isEmpty()) inv.setItem(i, new ItemStack(Items.FLINT, 64));
        int held = inv.countItem(Items.FLINT);
        h.startSequence().thenWaitUntil(() -> powered(b, 2)).thenExecute(() -> {
            var blocked = open(b);
            h.assertTrue(!blocked.getBoolean("Ready") && blocked.getString("Status").contains("free slot")
                && inv.countItem(Items.FLINT) == held, "full inventory " + blocked.getString("Status"));
            h.assertTrue(inv.getItem(25).is(Items.FLINT), "test slot not filler");
            var filler = inv.removeItemNoUpdate(25);
            open(b);
            var setup = WorkshopService.inspect(b.player, id);
            var plan = inv.removeItemNoUpdate(25);
            h.assertTrue(WorkshopCommission.current(b.player, plan, setup.site), "plan missing from freed slot");
            var book = b.player.getMainHandItem();
            inv.setItem(25, book);
            b.player.setItemInHand(InteractionHand.MAIN_HAND, plan);
            var menu = WorkshopService.open(b.player, setup, null, 0, InteractionHand.MAIN_HAND);
            paste(b, menu, 0);
            var partial = WorkshopService.inspect(b.player, id);
            h.assertTrue(partial.line.nodes.getFirst().ready() && !partial.trained(), "first paste");
            inv.setItem(25, plan);
            b.player.setItemInHand(InteractionHand.MAIN_HAND, book);
            h.assertTrue(MillUpgrade.cancel(b.player) && inv.getItem(25).isEmpty()
                && inv.items.stream().noneMatch(s -> !WorkshopCommission.guide(s).isEmpty()), "moved plan survived cancel");
            h.assertTrue(inv.countItem(Items.FLINT) + filler.getCount() == held
                && b.record.getInt("Stage") == 1 && b.tier(2).ready(b.level, b.first), "cancel spent stock or removed work");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "sawmill_orders", timeoutTicks = 1200)
    public static void keepWorkingSettingsAndTeachOnlyNewRoutes(GameTestHelper h) {
        var b = new Build(h, VillageBlueprint.SAWMILL, 5);
        b.starter();
        var id = CompletedBuilding.idOf(b.record);
        var sequence = h.startSequence();
        for (int i = 2; i <= 5; ++i) {
            int stage = i;
            sequence.thenExecute(() -> b.extend(stage)).thenWaitUntil(() -> powered(b, stage)).thenExecute(() -> {
                var p = b.player;
                if (stage == 3) {
                    var outlet = (CopperlineConduitEntity) b.level.getBlockEntity(b.first.local(1, 1, 4));
                    outlet.port(ConduitDomain.ITEM, Direction.NORTH).extractChannel = 15;
                    outlet.portsChanged();
                }
                var menu = open(b);
                var setup = WorkshopService.inspect(p, id);
                int start = switch (stage) { case 2 -> 0; case 3 -> 3; case 4 -> 5; default -> 10; };
                var nodes = setup.line.nodes;
                h.assertTrue(nodes.stream().filter(WorkshopConnections.Node::ready).count() == start, "prior work " + stage);
                int hand = p.getInventory().selected;
                var copies = p.getInventory().items.stream().filter(s -> WorkshopCommission.current(p, s, setup.site)).toList();
                if (stage == 5) {
                    h.assertTrue(menu.getBoolean("Ready") && copies.isEmpty() && setup.trained(), "unnecessary repeat lesson");
                } else {
                    h.assertTrue(copies.size() == 1 && !menu.getBoolean("Ready") && !setup.trained(), "upgrade plan " + stage);
                    var slot = p.getInventory().items.indexOf(copies.getFirst());
                    h.assertTrue(slot >= 0 && slot < 9, "expected free hotbar slot");
                    p.getInventory().selected = slot;
                    var view = WorkshopService.open(p, setup, null, 0, InteractionHand.MAIN_HAND);
                    for (int n = start; n < nodes.size(); n++) {
                        h.assertFalse(nodes.get(n).ready(), "duplicate target");
                        view = paste(b, view, n);
                        if (stage == 3 && n == 3) {
                            h.assertTrue(view.getCompound("Service").getBoolean("Confirm"), "changed channel had no preview");
                            view = BuildingSession.act(p, new BuildingSession.Request(BuildingSession.Action.CONFIRM,
                                view.getUUID("Session"), 0, ""));
                        }
                        var state = WorkshopService.inspect(p, id);
                        h.assertTrue(state.line.nodes.get(n).ready(), "paste " + stage + "/" + n);
                        if (n + 1 < nodes.size()) {
                            h.assertFalse(state.trained(), "early restore");
                            view = WorkshopService.open(p, state, null, 0, InteractionHand.MAIN_HAND);
                        }
                    }
                    h.assertTrue(p.getMainHandItem().isEmpty(), "unfiled plan");
                    p.getInventory().selected = hand;
                }
                b.choose(21);
                var feed = (CopperlineConduitEntity) b.level.getBlockEntity(b.first.local(1, 1, 1));
                var face = feed.port(ConduitDomain.ITEM, Direction.NORTH);
                if (stage == 2) {
                    face.priority = 17;
                    feed.portsChanged();
                }
                h.assertTrue(b.record.getInt("Stage") == stage && face.priority == 17
                    && WorkshopService.inspect(p, id).ready(), "lost working priority at " + stage);
            });
        }
        sequence.thenSucceed();
    }
}
