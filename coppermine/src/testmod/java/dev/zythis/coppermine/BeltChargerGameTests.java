package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.BeltCharger.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BeltChargerGameTests {
    private static ServerPlayer actor(GameTestHelper h) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "Mechanic"));
        p.setShiftKeyDown(false);
        return p;
    }

    private static ItemStack battery(int fe) {
        var result = ProjectTableGameTests.marked(PowerContent.BATTERIES.getFirst().get().asItem(), "For the journey", 1);
        var data = new CompoundTag();
        data.putInt("StoredEnergy", fe);
        result.set(FanModuleContent.CARGO.get(), CustomData.of(data));
        return result;
    }

    private static ItemStack cell() { return new ItemStack(EquipmentContent.CELL.get()); }
    private static int units(ItemStack stack) { return DriveBattery.charge(stack); }

    private static ItemStack wear(GameTestHelper h, ServerPlayer p, int fe, int... switches) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(BeltContent.CHARGER.get()), p) == 1
                && installed(belt) && flags(belt) == 0 && reserve(belt) == 0
                && insert(belt, battery(fe)) && energy(belt) == fe, "fresh charger was enabled or rejected its battery");
        for (int bit : switches) toggle(belt, bit);
        BeltCursorTransitionGameTests.wear(p, belt);
        h.assertTrue(BeltContent.worn(p) == belt, "missing worn belt");
        return belt;
    }

    @GameTest(template = "test_room")
    public static void shutdownSavesAnEjectedChargedBatteryExactlyOnce(GameTestHelper h) {
        var p = actor(h);
        var belt = wear(h, p, 4_321);
        var id = BeltContent.identify(belt);
        var menu = new BeltMenu(2, p.getInventory(), id, null, null);
        p.containerMenu = menu;
        var source = battery(4_321);
        h.assertTrue(menu.clickMenuButton(p, BeltMenu.CHARGER_EJECT)
                && ItemStack.matches(menu.getCarried(), source), "expected an ejected Battery on the cursor");
        WorkshopShutdown.close(p);
        WorkshopShutdown.close(p);
        h.assertTrue(menu.getCarried().isEmpty() && p.containerMenu == p.inventoryMenu
                && capacity(belt) == 0, "shutdown retained a second source");
        var reloaded = CopperlineGameTests.actor(h.getLevel(), p.getGameProfile());
        reloaded.load(p.saveWithoutId(new CompoundTag()));
        h.assertTrue(reloaded.getInventory().countItem(source.getItem()) == 1
                && reloaded.getInventory().items.stream().anyMatch(item -> ItemStack.matches(item, source)),
                "shutdown lost the ejected Battery, its name or its remaining FE");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "gallery")
    public static void galleryVisitFreezesTheChargerUntilExit(GameTestHelper h) {
        var p = new MonsterArenaProtectionGameTests.Scope(h).actor();
        var belt = wear(h, p, 100, ENABLED, INVENTORY, WIND);
        p.getInventory().setItem(9, cell());
        GalleryProgressGameTests.enter(h, p);
        tick(p);
        h.assertTrue(energy(belt) == 100 && units(p.getInventory().getItem(9)) == 0, "spent FE in gallery");
        h.assertTrue(FoldGallery.leave(p), "gallery exit failed");
        tick(p);
        h.assertTrue(energy(belt) == 68 && units(p.getInventory().getItem(9)) == 8, "charging did not resume");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void fittingAndMenuPaymentsRequireTheActualWornBelt(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var p = bench.p;
        var plain = ProjectTableGameTests.marked(BeltContent.BELT.get(), "Shift belt", 1);
        var id = BeltContent.identify(plain);
        var original = plain.copy();
        h.assertTrue(!insert(plain, battery(100_000)) && !installed(plain), "unfitted belt accepted a battery");
        var tools = new ToolmakingMenu(1, p.getInventory(), bench.table);
        p.containerMenu = tools;
        tools.getSlot(ToolmakingMenu.TOOL).set(plain);
        tools.getSlot(ToolmakingMenu.MATERIAL).set(new ItemStack(BeltContent.CHARGER.get(), 2));
        h.assertTrue(tools.status() == ToolmakingMenu.BELT_FIT && installed(tools.preview())
                && ItemStack.matches(original, tools.getSlot(ToolmakingMenu.TOOL).getItem()), "preview changed the source belt");
        tools.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, p);
        var fitted = tools.getCarried();
        tools.setCarried(ItemStack.EMPTY);
        h.assertTrue(installed(fitted) && flags(fitted) == 0 && capacity(fitted) == 0 && id.equals(BeltContent.identify(fitted))
                && original.getHoverName().equals(fitted.getHoverName())
                && tools.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount() == 1, "wrong fitting payment or identity");
        tools.getSlot(ToolmakingMenu.TOOL).set(fitted);
        tools.clicked(ToolmakingMenu.RESULT, 0, ClickType.PICKUP, p);
        h.assertTrue(tools.getCarried().isEmpty() && tools.getSlot(ToolmakingMenu.MATERIAL).getItem().getCount() == 1,
                "duplicate fitting spent a charger");
        var belt = tools.getSlot(ToolmakingMenu.TOOL).remove(1);
        tools.removed(p);
        BeltCursorTransitionGameTests.wear(p, belt);
        var menu = new BeltMenu(2, p.getInventory(), id, null, null);
        p.containerMenu = menu;
        var source = battery(100_000);
        for (var bad : List.of(source.copyWithCount(2), battery(-1), battery(200_001),
                new ItemStack(PowerContent.BATTERIES.get(1).get()), cell())) {
            menu.setCarried(bad.copy());
            h.assertTrue(!menu.clickMenuButton(p, BeltMenu.CHARGER_INSERT) && ItemStack.matches(bad, menu.getCarried())
                    && capacity(belt) == 0, "wrong source consumed");
        }
        menu.setCarried(source.copy());
        h.assertTrue(menu.hasCharger() && menu.chargerWorn() && menu.clickMenuButton(p, BeltMenu.CHARGER_INSERT)
                && menu.getCarried().isEmpty() && menu.chargerEnergy() == 100_000
                && menu.chargerCapacity() == 200_000, "source transfer or full-width FE sync failed");
        h.assertTrue(menu.clickMenuButton(p, BeltMenu.CHARGER_RESERVE_UP)
                && menu.clickMenuButton(p, BeltMenu.CHARGER_RESERVE_UP)
                && menu.clickMenuButton(p, BeltMenu.CHARGER_RESERVE_DOWN) && menu.chargerReserve() == 4_000,
                "reserve controls lost an increment");
        h.assertTrue(!menu.clickMenuButton(p, BeltMenu.CHARGER_TOGGLE + HANDS + WIND), "compound switch accepted");
        for (int bit : List.of(ENABLED, HANDS, WIND))
            h.assertTrue(menu.clickMenuButton(p, BeltMenu.CHARGER_TOGGLE + bit), "switch rejected " + bit);
        p.getInventory().setItem(0, cell());
        menu.setCarried(battery(20));
        tick(p);
        h.assertTrue(!menu.clickMenuButton(p, BeltMenu.CHARGER_INSERT) && !menu.clickMenuButton(p, BeltMenu.CHARGER_EJECT)
                && !menu.clickMenuButton(p, BeltMenu.CHARGER_RESERVE_UP) && energy(belt) == 100_000
                && units(p.getMainHandItem()) == 0 && ItemStack.matches(menu.getCarried(), battery(20)), "cursor was overwritten or billed");
        menu.setCarried(ItemStack.EMPTY);
        h.runAfterDelay(2, () -> {
            tick(p);
            menu.broadcastChanges();
            h.assertTrue(menu.chargerFlags() == (ENABLED | HANDS | WIND) && menu.chargerEnergy() == 99_968
                    && units(p.getMainHandItem()) == 8 && menu.clickMenuButton(p, BeltMenu.CHARGER_EJECT)
                    && ItemStack.matches(menu.getCarried(), battery(99_968)) && capacity(belt) == 0,
                    "menu charged the wrong source or lost its name on ejection");
            h.assertTrue(menu.clickMenuButton(p, BeltMenu.CHARGER_INSERT), "returned battery refused");
            BeltCursorTransitionGameTests.wear(p, belt.copy());
            h.assertTrue(!menu.clickMenuButton(p, BeltMenu.CHARGER_EJECT) && menu.getCarried().isEmpty()
                    && energy(BeltContent.worn(p)) == 99_968, "stale menu operated another stack with the same ID");
            h.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void equipmentPreviewLocksBothTheQuotedBeltAndTheQuotedReceiver(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var p = bench.p;
        var belt = wear(h, p, 100, ENABLED, HANDS, WIND);
        p.getInventory().setItem(0, cell());
        var menu = new ToolmakingMenu(2, p.getInventory(), bench.table);
        p.containerMenu = menu;
        var source = ModList.get().isLoaded("curios") ? EquippedWorkpiece.Source.BELT : EquippedWorkpiece.Source.CHEST;
        h.assertTrue(menu.clickMenuButton(p, ToolmakingMenu.SELECT_TARGET_BASE + source.ordinal()), "cannot select worn belt");
        tick(p);
        h.assertTrue(energy(belt) == 100 && units(p.getMainHandItem()) == 0, "charger edited the selected source");
        h.startSequence().thenIdle(2).thenExecute(() -> {
            h.assertTrue(menu.clickMenuButton(p, ToolmakingMenu.SELECT_TARGET_BASE + EquippedWorkpiece.Source.MAIN_HAND.ordinal()),
                    "cannot select held spring");
            tick(p);
            h.assertTrue(energy(belt) == 100 && units(p.getMainHandItem()) == 0
                    && units(menu.workpiece()) == 0, "charger edited a quoted target");
            h.assertTrue(menu.clickMenuButton(p, ToolmakingMenu.SELECT_PLACED), "cannot deselect held spring");
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(energy(belt) == 68 && units(p.getMainHandItem()) == 8, "deselected tool stayed locked");
        }).thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void selectionMovesWithTheHandAndOnlyWholeUnitsCrossTheReserve(GameTestHelper h) {
        var p = actor(h);
        var belt = wear(h, p, 4140, HOTBAR, WIND);
        setReserve(belt, 4000);
        var inv = p.getInventory();
        inv.selected = 4;
        for (int slot : List.of(2, 4, 31)) inv.setItem(slot, cell());
        tick(p);
        h.assertTrue(energy(belt) == 4140, "disabled charger drew power");
        h.startSequence().thenIdle(2).thenExecute(() -> {
            toggle(belt, ENABLED);
            tick(p);
            tick(p);
            h.assertTrue(units(inv.getItem(2)) == 8 && units(p.getMainHandItem()) == 0
                    && units(inv.getItem(31)) == 0 && energy(belt) == 4108, "hotbar included the hand or paid twice");
            inv.selected = 2;
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(units(inv.getItem(4)) == 8 && units(p.getMainHandItem()) == 8 && energy(belt) == 4076,
                    "hotbar followed a stale selection");
            toggle(belt, HOTBAR);
            toggle(belt, HANDS);
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(units(p.getMainHandItem()) == 16 && units(inv.getItem(4)) == 8 && energy(belt) == 4044,
                    "main hand targeted a different physical item");
            inv.setItem(2, new ItemStack(Items.STICK));
            p.setItemSlot(EquipmentSlot.OFFHAND, cell());
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(units(p.getOffhandItem()) == 8 && energy(belt) == 4012, "offhand was skipped");
            toggle(belt, HANDS);
            toggle(belt, INVENTORY);
            setReserve(belt, 4001);
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(units(inv.getItem(31)) == 2 && energy(belt) == 4004, "charged a fractional drive unit");
            setReserve(belt, 4000);
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(units(inv.getItem(31)) == 3 && energy(belt) == 4000, "last affordable unit missed");
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            var regs = p.registryAccess();
            var loaded = ItemStack.parse(regs, belt.save(regs)).orElseThrow();
            h.assertTrue(units(inv.getItem(31)) == 3 && "reserve".equals(status(p)) && reserve(loaded) == 4000
                    && flags(loaded) == (ENABLED | WIND | INVENTORY) && ItemStack.matches(eject(loaded), battery(4000))
                    && eject(loaded).isEmpty(), "reserve, flags or battery changed after reload");
        }).thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void roundRobinVisitsBothIdenticalCellsAndNeverChargesTheCursor(GameTestHelper h) {
        var p = actor(h);
        var belt = wear(h, p, 96, ENABLED, INVENTORY);
        var inv = p.getInventory();
        inv.setItem(9, cell());
        inv.setItem(35, cell());
        tick(p);
        h.assertTrue(energy(belt) == 96, "winding was enabled implicitly");
        toggle(belt, WIND);
        h.startSequence().thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(units(inv.getItem(9)) + units(inv.getItem(35)) == 8 && energy(belt) == 64, "wrong shared budget");
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(units(inv.getItem(9)) == 8 && units(inv.getItem(35)) == 8 && energy(belt) == 32,
                    "identical cells starved each other");
            p.inventoryMenu.setCarried(cell());
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(energy(belt) == 32 && units(p.inventoryMenu.getCarried()) == 0, "charged during cursor transfer");
        }).thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void swappingBeltsOrWearersCannotResetTheTickBudget(GameTestHelper h) {
        var first = actor(h);
        var next = actor(h);
        var belt = wear(h, first, 100, ENABLED, HANDS, WIND);
        first.getInventory().setItem(0, cell());
        next.getInventory().setItem(0, cell());
        tick(first);
        h.assertTrue(energy(belt) == 68 && units(first.getMainHandItem()) == 8, "first wearer failed");
        BeltCursorTransitionGameTests.wear(first, ItemStack.EMPTY);
        var moved = belt.copy();
        BeltCursorTransitionGameTests.wear(next, moved);
        var fresh = wear(h, first, 100, ENABLED, HANDS, WIND);
        tick(next);
        tick(first);
        h.assertTrue(energy(fresh) == 100 && energy(moved) == 68
                && units(next.getMainHandItem()) == 0 && units(first.getMainHandItem()) == 8, "swap reset a tick budget");
        h.runAfterDelay(2, () -> {
            tick(next);
            tick(first);
            h.assertTrue(units(next.getMainHandItem()) == 8 && units(first.getMainHandItem()) == 16
                    && energy(moved) == 36 && energy(fresh) == 68, "charge followed a previous owner");
            h.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void armorAndActiveCuriosAreSeparateAndFlightStillCostsDrive(GameTestHelper h) {
        if (!ModList.get().isLoaded("curios")) { h.succeed(); return; }
        var p = actor(h);
        var belt = wear(h, p, 200, ENABLED, ARMOR, WIND);
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(EquipmentContent.HARNESS.get()));
        var back = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(p).orElseThrow().getStacksHandler("back").orElseThrow();
        var harness = ProjectTableGameTests.marked(EquipmentContent.HARNESS.get(), "In flight", 1);
        DriveBattery.set(harness, 1000);
        back.getStacks().setStackInSlot(0, harness);
        if (back.getCosmeticStacks().getSlots() > 0) back.getCosmeticStacks().setStackInSlot(0, harness.copy());
        tick(p);
        h.assertTrue(units(p.getItemBySlot(EquipmentSlot.CHEST)) == 8 && units(back.getStacks().getStackInSlot(0)) == 1000
                && energy(belt) == 168, "armor charged the back slot");
        toggle(belt, ARMOR);
        toggle(belt, CURIOS);
        back.getActiveStates().set(0, false);
        h.startSequence().thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(energy(belt) == 168, "inactive or cosmetic Curios slot charged");
            back.getActiveStates().set(0, true);
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            var worn = back.getStacks().getStackInSlot(0);
            h.assertTrue(energy(belt) == 136 && units(worn) == 1008 && worn.getHoverName().equals(harness.getHoverName())
                    && units(p.getItemBySlot(EquipmentSlot.CHEST)) == 8 && FlightHarness.start(p), "Curios charge or takeoff failed");
        }).thenIdle(2).thenExecute(() -> {
            try {
                tick(p);
                h.assertTrue(FlightHarness.active(p) && units(FlightHarness.equipped(p)) == 976 && energy(belt) == 136,
                        "charger repaid active flight");
            } finally {
                FlightHarness.stop(p, false, "Landed");
            }
        }).thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void oneCountedCellChangesWithoutTakingReservedStockOrBeingOverwritten(GameTestHelper h) {
        var p = actor(h);
        var belt = wear(h, p, 100, ENABLED, BELT, WIND);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), p) == 1, "table rejected");
        var work = BeltWorkshop.live(p, belt);
        var table = work.table();
        var plain = cell();
        for (int i = 0; i < 3; i++)
            h.assertTrue(table.depositDrawer(-1, plain.copy(), false).isEmpty(), "cell did not fit");
        h.assertTrue(table.physicalSupply(plain) == 3 && table.setReserveStacks(plain, 3), "failed to reserve stock");
        tick(p);
        h.assertTrue(energy(belt) == 100 && table.physicalSupply(plain) == 3, "spent protected stock");
        table.setReserveStacks(plain, 2);
        h.runAfterDelay(2, () -> {
            tick(p);
            var charged = cell();
            DriveBattery.set(charged, 8);
            h.assertTrue(energy(belt) == 68 && table.physicalSupply(plain) == 2
                    && table.physicalSupply(charged) == 1 && table.availableSupply(plain) == 0,
                    "bulk charged a drawer or left a stale live workshop");
            work.changed();
            BeltWorkshop.forget(p);
            var loaded = BeltWorkshop.live(p, belt).table();
            h.assertTrue(loaded.physicalSupply(plain) == 2 && loaded.reserveStacks(plain) == 2
                    && loaded.physicalSupply(charged) == 1 && energy(belt) == 68, "workshop save rolled back a paid unit");
            BeltWorkshop.forget(p);
            h.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void portableTableNeedsItsKeyForEveryChargingTick(GameTestHelper h) {
        var p = actor(h);
        var belt = wear(h, p, 100, ENABLED, BELT, WIND);
        BeltWorkshopGameTests.socket(belt);
        var donor = new ItemStack(ProjectTableContent.ITEM.get());
        donor.set(DataComponents.LOCK, new LockCode("Service key"));
        h.assertTrue(BeltWorkshop.fit(belt, donor, p) == 1, "locked table rejected");
        var table = BeltWorkshop.live(p, belt).table();
        h.assertTrue(table.depositDrawer(-1, cell(), false).isEmpty()
                && table.collectComponents().has(DataComponents.LOCK), "missing lock or test cell");
        var charged = cell();
        DriveBattery.set(charged, 8);
        p.getInventory().setItem(0, ProjectTableGameTests.marked(Items.TRIPWIRE_HOOK, "Wrong key", 1));
        tick(p);
        h.assertTrue(energy(belt) == 100 && table.physicalSupply(cell()) == 1, "wrong key changed locked stock");
        h.startSequence().thenIdle(2).thenExecute(() -> {
            p.getInventory().setItem(0, ProjectTableGameTests.marked(Items.TRIPWIRE_HOOK, "Service key", 1));
            tick(p);
            h.assertTrue(energy(belt) == 68 && table.physicalSupply(charged) == 1, "correct key did not allow charging");
            p.getInventory().setItem(0, ItemStack.EMPTY);
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(energy(belt) == 68 && table.physicalSupply(charged) == 1, "removing the key left access open");
            BeltWorkshop.forget(p);
        }).thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void bareDrawerRechecksReplacedStockAndLeavesMalformedDataIntact(GameTestHelper h) {
        var p = actor(h);
        var belt = wear(h, p, 100, ENABLED, BELT, WIND);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()), p) == 1, "drawer rejected");
        var regs = p.registryAccess();
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, regs);
        BeltContent.insert(drawer, new ItemStack(Items.IRON_INGOT));
        BeltContent.saveStorage(belt, data, drawer, regs);
        tick(p);
        h.assertTrue(energy(belt) == 100, "idle stock consumed FE");
        var replacement = ProjectTableGameTests.marked(EquipmentContent.CELL.get(), "Replacement", 1);
        h.startSequence().thenIdle(2).thenExecute(() -> {
            drawer.withdraw(0, 1, false);
            BeltContent.insert(drawer, replacement);
            BeltContent.saveStorage(belt, data, drawer, regs);
            tick(p);
            var charged = replacement.copy();
            DriveBattery.set(charged, 8);
            var saved = BeltContent.storage(BeltContent.read(belt), regs);
            h.assertTrue(energy(belt) == 68 && saved.occupiedGroups() == 1 && saved.exactCount(charged) == 1,
                    "charger used the previous contents of a replaced drawer");
        }).thenIdle(2).thenExecute(() -> {
            var broken = BeltContent.read(belt);
            broken.getList("Stock", Tag.TAG_COMPOUND).getCompound(0).putInt("Quantity", 0);
            BeltContent.write(belt, broken);
            var before = belt.copy();
            tick(p);
            h.assertTrue(ItemStack.matches(before, belt), "malformed stock was overwritten or billed");
        }).thenIdle(2).thenExecute(() -> {
            BeltContent.write(belt, data);
            tick(p);
            var charged = replacement.copy();
            DriveBattery.set(charged, 8);
            h.assertTrue(energy(belt) == 36 && BeltContent.storage(BeltContent.read(belt), regs).exactCount(charged) == 1,
                    "repair did not invalidate the malformed drawer or revived a stale charge");
            BeltWorkshop.forget(p);
        }).thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void fullBeltWithNoRoomToSplitSpendsNothing(GameTestHelper h) {
        var p = actor(h);
        var belt = wear(h, p, 100, ENABLED, BELT, WIND);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()), p) == 1, "drawer rejected");
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, p.registryAccess());
        BeltContent.insert(drawer, cell());
        BeltContent.insert(drawer, cell());
        for (int i = 1; i < drawer.size(); i++)
            BeltContent.insert(drawer, ProjectTableGameTests.marked(Items.STONE, "Filler " + i, 1));
        h.assertTrue(drawer.occupiedGroups() == drawer.size() && drawer.exactCount(cell()) == 2, "incomplete test drawer");
        BeltContent.saveStorage(belt, data, drawer, p.registryAccess());
        var before = belt.copy();
        tick(p);
        h.assertTrue(ItemStack.matches(before, belt), "failed split took power or changed stock");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void onlyVerifiedItemLocalFeIsPaidAndOnlyForTheAmountAccepted(GameTestHelper h) {
        var p = actor(h);
        var belt = wear(h, p, 100, ENABLED, HANDS);
        var key = ChargerTestReceiver.CHARGE;
        var external = ChargerTestReceiver.external.copy();
        var full = cell();
        DriveBattery.set(full, DriveBattery.capacity(full));
        var nested = ChargerTestReceiver.tool(0, 20);
        nested.set(DataComponents.CONTAINER, net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(cell())));
        for (var unsafe : List.of(ChargerTestReceiver.tool(1, 20), ChargerTestReceiver.tool(2, 20),
                ChargerTestReceiver.tool(3, 20), ChargerTestReceiver.tool(0, -1), ChargerTestReceiver.tool(0, 1001),
                ChargerTestReceiver.tool(0, 1000), nested, battery(100), belt, full, cell().copyWithCount(2))) {
            var before = unsafe.copy();
            h.assertTrue(BeltChargingTarget.stage(unsafe, 32, true) == null && ItemStack.matches(unsafe, before)
                    && ItemStack.matches(external, ChargerTestReceiver.external), "unsafe target altered " + unsafe);
        }
        var lamp = ChargerTestReceiver.tool(0, 974);
        var staged = BeltChargingTarget.stage(lamp, 32, false);
        h.assertTrue(staged != null && staged.cost() == 19 && staged.stack().get(key) == 993 && lamp.get(key) == 974,
                "test receiver failed staging or staging mutated its source");
        p.getInventory().setItem(0, lamp);
        tick(p);
        h.assertTrue(ItemStack.matches(p.getMainHandItem(), ChargerTestReceiver.tool(0, 993)) && energy(belt) == 81,
                "receiver rate ignored or payment charged the full budget");
        h.startSequence().thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(ItemStack.matches(p.getMainHandItem(), ChargerTestReceiver.tool(0, 1000)) && energy(belt) == 74,
                    "receiver overfilled or overpaid");
        }).thenIdle(2).thenExecute(() -> {
            tick(p);
            h.assertTrue(energy(belt) == 74 && "no_target".equals(status(p)), "full item continued charging");
        }).thenSucceed();
    }
}
