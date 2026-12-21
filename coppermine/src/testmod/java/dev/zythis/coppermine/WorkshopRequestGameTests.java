package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.AdvancedWorksGameTests.put;

/** Item requests from the Advanced Refinery workbench (#165): a read-only plan, then an ordinary finite order. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class WorkshopRequestGameTests {
    private static final WorkshopRequest.Status STOCK = WorkshopRequest.Status.STOCK, MAKE = WorkshopRequest.Status.MAKE,
        MISSING = WorkshopRequest.Status.MISSING, BLOCKED = WorkshopRequest.Status.BLOCKED;

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void requestPlanSeparatesStockShortagesReservesAndUnsupportedWork(GameTestHelper h) {
        var l = h.getLevel();
        // A plain Project Table never takes requests, even with a Coordinator.
        var plainPos = h.absolutePos(new BlockPos(1, 3, 1));
        l.setBlockAndUpdate(plainPos, ProjectTableContent.BLOCK.get().defaultBlockState());
        var plain = (ProjectTableEntity) l.getBlockEntity(plainPos);
        h.assertTrue(plain.installModule(new ItemStack(CoordinatorContent.MODULE.get()))
            && WorkshopRequest.unavailable(plain).contains("Advanced Refinery"), "plain table offered requests");
        var refinery = CoordinatorGameTests.station(h);
        var t = refinery.table();
        h.assertTrue(WorkshopRequest.unavailable(t).contains("golem"), "crewless refinery offered requests");
        var sheet = new ItemStack(item("create:iron_sheet"));
        put(t, "minecraft:iron_ingot", 3);
        AdvancedWorksGameTests.golem(h, t, false, Direction.NORTH);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(WorkshopRequest.unavailable(t).isEmpty(), "press never joined the crew"))
            .thenExecute(() -> {
                // Enough stock: one pressing step over three ingots.
                var ready = WorkshopRequest.explain(l, t, sheet, 3, 0);
                h.assertTrue(ready.actionable() && ready.verdict().startsWith("Ready") && ready.recipe() != null
                    && ready.recipe().getPath().startsWith("pressing/"), "three sheets not ready: " + ready.verdict());
                var rows = ready.rows();
                h.assertTrue(rows.size() == 2 && rows.get(0).status() == MAKE && rows.get(0).item().is(sheet.getItem())
                    && rows.get(0).need() == 3 && rows.get(1).status() == STOCK && rows.get(1).item().is(Items.IRON_INGOT)
                    && rows.get(1).need() == 3 && rows.get(1).depth() == 1, "wrong tree for three sheets: " + rows);

                // A shortage names what to supply. Nothing here can make ingots, so the plan says why.
                var shortPlan = WorkshopRequest.explain(l, t, sheet, 5, 0);
                var gap = shortPlan.rows().stream().filter(r -> r.status() == MISSING).findFirst().orElse(null);
                h.assertTrue(!shortPlan.actionable() && shortPlan.verdict().startsWith("Missing: 2 × Iron Ingot")
                    && gap != null && gap.have() == 3 && gap.need() == 5 && gap.note().startsWith("Supply 2"),
                    "five sheets not reported as two missing ingots: " + shortPlan.verdict() + " " + shortPlan.rows());

                // Protected reserves are not spendable, and the plan names the reserve.
                h.assertTrue(t.setReserveStacks(new ItemStack(Items.IRON_INGOT), 1), "reserve refused");
                var reserved = WorkshopRequest.explain(l, t, sheet, 3, 0);
                h.assertTrue(!reserved.actionable() && reserved.rows().stream()
                    .anyMatch(r -> r.status() == MISSING && r.note().contains("Protected")), "reserve ignored: " + reserved.rows());
                h.assertTrue(t.setReserveStacks(new ItemStack(Items.IRON_INGOT), 0), "reserve not cleared");

                // Unsupported production is blocked, not a shortage: a press cannot run a crafting recipe.
                var planks = WorkshopRequest.explain(l, t, new ItemStack(Items.OAK_PLANKS), 4, 0);
                h.assertTrue(!planks.actionable() && planks.rows().size() == 1 && planks.rows().getFirst().status() == BLOCKED
                    && planks.verdict().contains("No attached golem"), "planks not blocked: " + planks.verdict());
                var nothing = WorkshopRequest.explain(l, t, new ItemStack(Items.BEDROCK), 1, 0);
                h.assertTrue(!nothing.actionable() && nothing.verdict().contains("No golem recipe"), "bedrock: " + nothing.verdict());

                // Previews change nothing.
                h.assertTrue(t.countItem(Items.IRON_INGOT) == 3 && t.coordinator().size() == 0, "preview spent stock or queued work");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 600)
    public static void requestViewQueuesAFiniteOrderThatLeavesTheBookWhenDelivered(GameTestHelper h) {
        var l = h.getLevel();
        var refinery = CoordinatorGameTests.station(h);
        var t = refinery.table();
        var sheet = new ItemStack(item("create:iron_sheet"));
        put(t, "minecraft:iron_ingot", 3);
        var player = CopperlineGameTests.actor(l, new GameProfile(UUID.randomUUID(), "Requester"));
        var at = t.getBlockPos();
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5);
        player.setShiftKeyDown(false);
        var bench = new ProjectTableMenu(1, player.getInventory(), t);
        player.containerMenu = bench;
        bench.broadcastChanges();
        h.assertFalse(bench.requestable(), "workbench offered requests without a crew");
        var press = AdvancedWorksGameTests.golem(h, t, false, Direction.NORTH);
        WorkshopRequestMenu[] view = {null};
        h.startSequence().thenWaitUntil(() -> {
            bench.broadcastChanges();
            h.assertTrue(bench.requestable(), "press never enabled the workbench request control");
        }).thenExecute(() -> {
            var menu = new WorkshopRequestMenu(2, player.getInventory(), t, ItemStack.EMPTY);
            view[0] = menu;
            player.containerMenu = menu;
            menu.broadcastChanges();
            h.assertFalse(menu.clickMenuButton(player, WorkshopRequestMenu.SUBMIT), "submitted without a target");

            // A sample on the cursor chooses the target and stays on the cursor.
            menu.setCarried(sheet.copyWithCount(5));
            h.assertTrue(menu.clickMenuButton(player, WorkshopRequestMenu.TARGET_FROM_CARRIED)
                && menu.getCarried().getCount() == 5 && menu.getCarried().is(sheet.getItem()), "sample consumed or moved");
            menu.setCarried(ItemStack.EMPTY);
            h.assertTrue(menu.snapshot.contains("Target") && menu.snapshot.getInt("Quantity") == 1, "target not chosen");

            // Five is short: Request explains and queues nothing.
            menu.draft(ItemStack.EMPTY, 5);
            h.assertTrue(!menu.snapshot.getBoolean("Actionable") && menu.snapshot.getString("Verdict").startsWith("Missing"),
                "five sheets looked actionable: " + menu.snapshot.getString("Verdict"));
            h.assertTrue(menu.clickMenuButton(player, WorkshopRequestMenu.SUBMIT) && t.coordinator().size() == 0
                && !menu.snapshot.getBoolean("NoticeOk") && menu.snapshot.getString("Notice").startsWith("Missing"),
                "short request queued or gave no reason: " + menu.snapshot.getString("Notice"));

            // Three is ready and becomes one ordinary finite order.
            menu.draft(ItemStack.EMPTY, 3);
            h.assertTrue(menu.snapshot.getBoolean("Actionable"), "three sheets not actionable: " + menu.snapshot.getString("Verdict"));
            h.assertTrue(menu.clickMenuButton(player, WorkshopRequestMenu.SUBMIT) && menu.snapshot.getBoolean("NoticeOk"),
                "request refused: " + menu.snapshot.getString("Notice"));
            var orders = t.coordinator().orders(refinery);
            h.assertTrue(orders.size() == 1 && orders.getFirst().once() && !orders.getFirst().keepStock()
                && orders.getFirst().quantity() == 3 && orders.getFirst().target().is(sheet.getItem())
                && menu.snapshot.getLong("Order") == orders.getFirst().id(), "request did not become one finite order");
            h.assertTrue(t.countItem(Items.IRON_INGOT) == 3, "request spent stock itself");
        }).thenWaitUntil(() -> h.assertTrue(t.countItem(sheet.getItem()) == 3 && t.coordinator().size() == 0,
            "finite order did not deliver and leave the book: " + t.countItem(sheet.getItem()) + " sheets, "
                + t.coordinator().size() + " orders"))
            .thenExecute(() -> {
                h.assertTrue(t.countItem(Items.IRON_INGOT) == 0, "ingots not spent by the press");
                player.containerMenu = bench;
                bench.broadcastChanges();
                h.assertTrue(bench.requestable(), "request control lost after delivering the order");
                l.removeBlock(press.getBlockPos(), false);
            }).thenWaitUntil(() -> {
                bench.broadcastChanges();
                h.assertFalse(bench.requestable(), "request control stayed visible after losing the only crew member");
            })
            .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 500)
    public static void beltRefineryTakesRequestsFromItsDockedCrew(GameTestHelper h) {
        var work = BeltGolemGameTests.workshop(h);
        var t = work.table();
        var player = work.player();
        var sheet = new ItemStack(item("create:iron_sheet"));
        put(t, "minecraft:iron_ingot", 2);
        h.assertTrue(WorkshopRequest.unavailable(t).contains("golem"), "belt offered requests without a docked golem");
        h.assertTrue(work.docks.mount(-1, 0, new ItemStack(ProcessGolemContent.PRESS_ITEM.get())), "no press");
        h.startSequence().thenExecuteFor(10, () -> BeltWorkshop.tick(player))
            .thenExecute(() -> {
                h.assertTrue(WorkshopRequest.unavailable(t).isEmpty(), "docked press not in the crew: " + WorkshopRequest.unavailable(t));
                var plan = WorkshopRequest.explain(player.serverLevel(), t, sheet, 2, 0);
                h.assertTrue(plan.actionable(), "belt plan not actionable: " + plan.verdict());
                var result = WorkshopRequest.submit(player, t, sheet, 2);
                h.assertTrue(result.order() > 0 && t.coordinator().orders(work.refinery()).getFirst().once(),
                    "belt request refused: " + result.message());
            }).thenExecuteFor(240, () -> BeltWorkshop.tick(player))
            .thenExecute(() -> h.assertTrue(t.countItem(sheet.getItem()) == 2 && t.coordinator().size() == 0,
                "belt request did not deliver and clear: " + t.countItem(sheet.getItem())))
            .thenSucceed();
    }
}
