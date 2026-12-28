package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Refused clicks and fittings say why, and still change nothing (#534). */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationNoticeGameTests {
    /** Runs one synchronous step and returns what this player was told. */
    private static List<StationNotice.Kind> told(ServerPlayer player, Runnable step) {
        var said = new ArrayList<StationNotice.Kind>();
        StationNotice.sink = (who, kind) -> { if (who == player) said.add(kind); };
        try { step.run(); } finally { StationNotice.sink = null; }
        return said;
    }

    /** Fill every cell with its own named book, so nothing else fits. */
    private static void fill(ProjectTableEntity table) {
        for (int i = 0; i < table.drawerSlots(); i++)
            table.depositDrawer(-1, ProjectTableGameTests.marked(Items.BOOK, "Full " + i, 1), false, null);
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aFullBeltSaysSoAndKeepsEveryItem(GameTestHelper h) {
        var work = BeltGolemGameTests.workshop(h);
        var p = work.player();
        var table = work.table();
        fill(table);
        var menu = new ProjectTableMenu(7, p.getInventory(), table);
        p.containerMenu = menu;
        menu.broadcastChanges();
        p.getInventory().setItem(9, new ItemStack(Items.COAL, 12));
        int slot = -1;
        for (int i = 0; i < menu.slots.size() && slot < 0; i++) if (menu.beltPlayerSlot(i) && menu.getSlot(i).getItem().is(Items.COAL)) slot = i;
        h.assertTrue(slot >= 0, "no player slot holds the coal");
        int at = slot;
        var store = told(p, () -> menu.clickMenuButton(p, ProjectTableMenu.STORE_PLAYER_SLOT + at));
        h.assertTrue(store.equals(List.of(StationNotice.Kind.BELT_FULL)) && p.getInventory().getItem(9).getCount() == 12
            && table.countItem(Items.COAL) == 0, "storing into a full belt: " + store);
        menu.setCarried(new ItemStack(Items.COAL, 3));
        var insert = told(p, () -> menu.clickMenuButton(p, StationPlayerInventory.INSERT_BELT));
        h.assertTrue(insert.equals(List.of(StationNotice.Kind.BELT_FULL)) && menu.getCarried().getCount() == 3, "+ Belt into a full belt: " + insert);
        menu.setCarried(new ItemStack(BeltContent.BELT.get()));
        var nested = told(p, () -> menu.clickMenuButton(p, StationPlayerInventory.INSERT_BELT));
        h.assertTrue(nested.equals(List.of(StationNotice.Kind.NOT_STORABLE)) && menu.getCarried().is(BeltContent.BELT.get()), "belt into a belt: " + nested);
        menu.setCarried(ItemStack.EMPTY);
        // Room again: the same click stores everything and says nothing.
        table.withdrawDrawer(ProjectTableEntity.GRID, 1, false);
        var quiet = told(p, () -> menu.clickMenuButton(p, ProjectTableMenu.STORE_PLAYER_SLOT + at));
        h.assertTrue(quiet.isEmpty() && table.countItem(Items.COAL) == 12 && p.getInventory().getItem(9).isEmpty(), "stored coal but said " + quiet);
        // The open belt sits in the offhand and may not be moved.
        int held = -1;
        for (int i = 0; i < menu.slots.size() && held < 0; i++) if (menu.getSlot(i).getItem() == p.getOffhandItem()) held = i;
        h.assertTrue(held >= 0, "the open belt has no slot");
        int belt = held;
        var locked = told(p, () -> menu.clicked(belt, 0, ClickType.QUICK_MOVE, p));
        h.assertTrue(locked.equals(List.of(StationNotice.Kind.HELD_OPEN)) && p.getOffhandItem().is(BeltContent.BELT.get()), "moving the open belt: " + locked);
        cappedGroupInPlacedTable(h);
        h.succeed();
    }

    private static void cappedGroupInPlacedTable(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var p = bench.p;
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("Pages", 5);
        var stock = BeltContent.storage(data, p.registryAccess());
        int last = stock.size() - 1;
        var sand = new ItemStack(Items.SAND);
        int cap = stock.capacity(sand);
        for (int left = cap - 2; left > 0; left -= 64)
            h.assertTrue(stock.deposit(last, sand.copyWithCount(Math.min(left, 64)), false).isEmpty(), "belt setup");
        BeltContent.saveStorage(belt, data, stock, p.registryAccess());
        BeltCursorTransitionGameTests.wear(p, belt);
        bench.table.depositDrawer(-1, sand.copyWithCount(64), false);
        bench.table.depositDrawer(-1, sand.copyWithCount(6), false);
        var menu = bench.open(p);
        var panel = menu.playerInventory();
        h.assertTrue(menu.clickMenuButton(p, StationPlayerInventory.BELT)
            && menu.clickMenuButton(p, StationPlayerInventory.BELT_PAGE - 4), "select last Belt page");
        var group = panel.beltSlot(last);
        Runnable shift = () -> menu.clicked(ProjectTableMenu.drawerMenuSlot(0), 0, ClickType.QUICK_MOVE, p);
        h.assertTrue(told(p, shift).isEmpty() && bench.table.countItem(Items.SAND) == 68
            && panel.beltCount(group) == cap, "partial transfer must be silent");
        h.assertTrue(told(p, () -> panel.beltRoom(sand)).isEmpty(), "a room probe sent a notice");
        var refused = told(p, shift);
        h.assertTrue(refused.equals(List.of(StationNotice.Kind.BELT_FULL)) && panel.beltPage() == 4
            && panel.beltCount(group) == cap && bench.table.countItem(Items.SAND) == 68
            && p.getInventory().countItem(Items.SAND) == 0 && menu.getCarried().isEmpty(), "group refusal " + refused);
        menu.clicked(group.index, 0, ClickType.SWAP, p);
        h.assertTrue(panel.beltCount(group) == cap - 64 && told(p, shift).isEmpty()
            && panel.beltCount(group) == cap && bench.table.countItem(Items.SAND) == 4, "retry after freeing space");
        h.assertTrue(menu.clickMenuButton(p, StationPlayerInventory.INVENTORY) && told(p, shift).isEmpty()
            && bench.table.countItem(Items.SAND) == 0 && p.getInventory().countItem(Items.SAND) == 68
            && panel.beltCount(group) == cap && menu.getCarried().isEmpty(), "selected bag destination");
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aRefusedFittingNamesTheNextStep(GameTestHelper h) {
        var p = new ProjectTableGameTests.Bench(h).p;
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        p.setItemInHand(InteractionHand.OFF_HAND, belt);
        says(h, belt, p, new ItemStack(AdvancedWorksContent.COG_CORES.getFirst().get()), "Fit a Project Table");
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), p) == 1, "no table");
        says(h, belt, p, new ItemStack(ProjectTableContent.ITEM.get()), "already has a Project Table");
        says(h, belt, p, new ItemStack(BeltContent.RESONANT.get()), "Fit a Belt Magnet first");
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(BeltContent.MAGNET.get()), p) == 1, "no magnet");
        says(h, belt, p, new ItemStack(BeltContent.RESONANT.get()), "Fit a Focused Belt Magnet first");
        says(h, belt, p, new ItemStack(BeltContent.MAGNET.get()), "already has this magnet");
        var first = ProjectTableContent.MATRICES.getFirst().get();
        says(h, belt, p, new ItemStack(ProjectTableContent.MATRICES.getLast().get()), "Fit " + first.getDescription().getString() + " first");
        says(h, belt, p, new ItemStack(AdvancedWorksContent.COG_CORES.getFirst().get()), "Fit an Advanced Refinery");
        says(h, belt, p, new ItemStack(com.simibubi.create.AllBlocks.FLUID_TANK.asItem()), "Fit a Toolmaking Module");
        h.succeed();
    }

    private static void says(GameTestHelper h, ItemStack belt, ServerPlayer p, ItemStack part, String reason) {
        var before = belt.copy();
        h.assertTrue(BeltWorkshop.fit(belt, part.copy(), p) == 0, part + " was accepted");
        String said = BeltWorkshop.refusal(belt, part, p);
        h.assertTrue(said.contains(reason) && ItemStack.matches(before, belt), part + " refused with: " + said);
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aFullOrderBookAndAFullBeltGiveTheirOwnVerdicts(GameTestHelper h) {
        var work = BeltGolemGameTests.workshop(h);
        var p = work.player();
        var table = work.table();
        var sheet = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("create:iron_sheet")));
        table.depositDrawer(-1, new ItemStack(Items.IRON_INGOT, 5), false);
        h.assertTrue(work.docks.mount(-1, 0, new ItemStack(ProcessGolemContent.PRESS_ITEM.get())), "no press");
        h.startSequence().thenExecuteFor(10, () -> BeltWorkshop.tick(p)).thenExecute(() -> {
            var level = p.serverLevel();
            var open = WorkshopRequest.explain(level, table, sheet, 1, 0);
            h.assertTrue(open.actionable() && open.verdict().startsWith("Ready"), "room for a sheet: " + open.verdict());
            fill(table);
            var full = WorkshopRequest.explain(level, table, sheet, 1, 0);
            h.assertTrue(full.actionable() && full.verdict().equals("No room in belt · waits for space"), "no room for a sheet: " + full.verdict());
            // Five sheets would use up the ingots, but the first has to be delivered while four remain.
            var five = WorkshopRequest.explain(level, table, sheet, 5, 0);
            h.assertTrue(five.actionable() && five.verdict().equals("No room in belt · waits for space"), "five sheets: " + five.verdict());
            h.assertTrue(WorkshopRequest.submit(p, table, sheet, 1).order() > 0, "order refused");
            var queued = WorkshopRequest.explain(level, table, sheet, 1, 0);
            h.assertTrue(!queued.actionable() && queued.rows().isEmpty() && queued.verdict().contains("One order at a time"),
                "full book: " + queued.verdict());
        }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 500)
    public static void aFullBeltOrderWaitsWithoutLosingAnything(GameTestHelper h) { fullBeltOrder(h, 5, false); }

    @GameTest(template = "test_room", timeoutTicks = 500)
    public static void aFullBeltOrderUsesTheCellItsIngredientFrees(GameTestHelper h) { fullBeltOrder(h, 1, true); }

    /** Run the order, so the verdict is checked against what the press really does. */
    private static void fullBeltOrder(GameTestHelper h, int ingots, boolean fits) {
        var work = BeltGolemGameTests.workshop(h);
        var p = work.player();
        var table = work.table();
        var sheet = new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse("create:iron_sheet")));
        table.depositDrawer(-1, new ItemStack(Items.IRON_INGOT, ingots), false);
        fill(table);
        h.assertTrue(work.docks.mount(-1, 0, new ItemStack(ProcessGolemContent.PRESS_ITEM.get())), "no press");
        h.startSequence().thenExecuteFor(10, () -> BeltWorkshop.tick(p)).thenExecute(() -> {
            var plan = WorkshopRequest.explain(p.serverLevel(), table, sheet, ingots, 0);
            h.assertTrue(plan.actionable() && plan.verdict().startsWith(fits ? "Ready" : "No room"), ingots + " sheets: " + plan.verdict());
            h.assertTrue(WorkshopRequest.submit(p, table, sheet, ingots).order() > 0, "order refused");
        }).thenExecuteFor(300, () -> BeltWorkshop.tick(p)).thenExecute(() -> {
            int made = table.countItem(sheet.getItem()), left = table.countItem(Items.IRON_INGOT);
            if (fits) {
                h.assertTrue(made == 1 && left == 0 && table.coordinator().size() == 0, "one sheet: made " + made + ", left " + left);
                return;
            }
            h.assertTrue(made == 0 && left == 4 && table.coordinator().size() == 1, "waiting order: made " + made + ", left " + left);
            table.withdrawDrawer(ProjectTableEntity.GRID + 1, 1, false);
        }).thenExecuteFor(fits ? 1 : 150, () -> BeltWorkshop.tick(p)).thenExecute(() -> {
            int made = table.countItem(sheet.getItem()), left = table.countItem(Items.IRON_INGOT);
            h.assertTrue(made > 0 && (fits || made + left >= 4), "after making room: made " + made + ", left " + left);
        }).thenSucceed();
    }
}
