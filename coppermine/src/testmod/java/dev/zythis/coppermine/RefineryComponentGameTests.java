package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Unified component installation, lossless capacity-reduction validation, ejection and persistence (#163). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class RefineryComponentGameTests {
    private static AdvancedRefineryEntity plant(GameTestHelper h, BlockPos at) {
        h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        return (AdvancedRefineryEntity) h.getLevel().getBlockEntity(at);
    }

    private static java.util.List<CoordinatorMenu.View> views(BeltCursorTransitionGameTests.Viewer player) {
        return player.sent.stream().filter(ClientboundCustomPayloadPacket.class::isInstance)
            .map(packet -> ((ClientboundCustomPayloadPacket) packet).payload())
            .filter(CoordinatorMenu.View.class::isInstance).map(CoordinatorMenu.View.class::cast).toList();
    }

    @GameTest(template = "test_room", batch = "station_components_open", timeoutTicks = 40)
    public static void componentsSendTheQuietOpeningOnceThenOnlyChanges(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = new BeltCursorTransitionGameTests.Viewer(h);
        player.setPos(bench.at.getX() + .5, bench.at.getY(), bench.at.getZ() + 1.5);
        h.assertTrue(bench.table.installDrawer(false), "could not prepare a single Barrel Drawer");

        var menu = new StationComponentsMenu(37, player.getInventory(), bench.table);
        h.assertTrue(views(player).isEmpty(), "sent rows before the player owned the menu");
        player.containerMenu = menu;
        menu.broadcastChanges();
        menu.broadcastChanges();
        var opening = views(player);
        h.assertTrue(opening.size() == 1 && opening.getFirst().menu() == menu.containerId,
            "expected exactly one Components view on opening and an idle tick");
        var data = opening.getFirst().data();
        var rows = data.getList("Rows", Tag.TAG_COMPOUND);
        var drawer = rows.getCompound(0);
        h.assertTrue(data.getInt("Pages") > 1 && rows.size() == StationComponentsMenu.ROWS
            && drawer.getInt("Id") == RefineryComponents.ComponentId.BARREL_DRAWER.ordinal()
            && drawer.getInt("Installed") == 1 && !drawer.getString("Title").isEmpty(),
            "the opening view should already describe the installed drawer");

        h.assertTrue(bench.table.depositDrawer(-1, new ItemStack(Items.COPPER_INGOT), false).isEmpty(),
            "could not occupy one drawer slot");
        menu.broadcastChanges();
        menu.broadcastChanges();
        var updated = views(player);
        h.assertTrue(updated.size() == 2 && updated.getLast().menu() == menu.containerId
            && !drawer.getString("Detail").equals(updated.getLast().data().getList("Rows", Tag.TAG_COMPOUND)
                .getCompound(0).getString("Detail")), "the changed drawer detail should arrive exactly once");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void drawerAndMatrixEjectionEnforceLosslessRetentionAndCompactHighPages(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var table = bench.table;
        var player = bench.p;
        player.setGameMode(GameType.SURVIVAL);

        var namedDrawer = new ItemStack(ProjectTableContent.BARREL_DRAWER.get());
        namedDrawer.set(DataComponents.CUSTOM_NAME, Component.literal("North annex barrel"));
        h.assertTrue(RefineryComponents.install(table, player, namedDrawer, false) == 1 && table.drawerSlots() == 54,
            "Barrel Drawer did not expand table to 54 slots");

        // Place stock on the second page while page 1 still has free slots: ejecting must compact without losing a single item.
        table.depositDrawer(ProjectTableEntity.GRID + 31, new ItemStack(Items.DIAMOND, 19), false);
        table.depositDrawer(ProjectTableEntity.GRID, new ItemStack(Items.COPPER_INGOT, 45), false);
        h.assertTrue(RefineryComponents.ejectBlockReason(table, RefineryComponents.ComponentId.BARREL_DRAWER) == null,
            "sparse high-page group falsely blocked lossless drawer ejection");
        var returnedDrawer = RefineryComponents.eject(table, player, RefineryComponents.ComponentId.BARREL_DRAWER);
        h.assertTrue(returnedDrawer.is(ProjectTableContent.BARREL_DRAWER.get())
                && returnedDrawer.getHoverName().getString().equals("North annex barrel")
                && table.drawerSlots() == 27
                && table.countItem(Items.DIAMOND) == 19
                && table.countItem(Items.COPPER_INGOT) == 45,
            "drawer ejection lost item identity or compacted stock");

        // Now fill 28 distinct item groups across 54 slots: ejecting must refuse without losing stock.
        h.assertTrue(RefineryComponents.install(table, player, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()), false) == 1,
            "could not refit drawer");
        for (int i = 0; i < 26; i++) {
            var variant = new ItemStack(Items.COBBLESTONE, 2);
            variant.set(DataComponents.CUSTOM_NAME, Component.literal("Sample " + i));
            h.assertTrue(table.depositDrawer(-1, variant, false).isEmpty(), "sample deposit failed at " + i);
        }
        h.assertTrue(table.occupiedDrawerGroups() == 28, "expected 28 occupied groups");
        h.assertTrue(RefineryComponents.ejectBlockReason(table, RefineryComponents.ComponentId.BARREL_DRAWER) != null
                && RefineryComponents.eject(table, player, RefineryComponents.ComponentId.BARREL_DRAWER).isEmpty()
                && table.drawerSlots() == 54 && table.occupiedDrawerGroups() == 28,
            "over-occupied drawer ejected and discarded groups");

        // Storage Matrix sequential grade gate + lossless depth and reserve guards.
        h.assertTrue(!RefineryComponents.checkInstall(table, new ItemStack(ProjectTableContent.ANDESITE_STORAGE_MATRIX.get())).allowed(),
            "out-of-order matrix grade was accepted");
        h.assertTrue(RefineryComponents.install(table, player, new ItemStack(ProjectTableContent.STORAGE_MATRIX.get(), 2), true) == 2
                && table.stacksPerSlot() == 12,
            "bulk Storage Matrix install failed");

        // Store 10 stacks (640) of iron: removing one matrix (12 -> 8 stacks = 512) must be rejected; at 500 it succeeds.
        for (int i = 0; i < 10; i++) table.depositDrawer(-1, new ItemStack(Items.IRON_INGOT, 64), false);
        h.assertTrue(table.countItem(Items.IRON_INGOT) == 640, "expected 640 iron");
        h.assertTrue(RefineryComponents.ejectBlockReason(table, RefineryComponents.ComponentId.STORAGE_MATRIX) != null
                && RefineryComponents.eject(table, player, RefineryComponents.ComponentId.STORAGE_MATRIX).isEmpty()
                && table.stacksPerSlot() == 12,
            "matrix ejected while stored quantity exceeded reduced slot depth");

        // Withdraw down to 512, then set a protected reserve of 10 stacks: reserve floor must also guard removal!
        int ironSlot = -1;
        for (int s = 0; s < table.drawerSlots(); s++) {
            if (table.drawerPreview(ProjectTableEntity.GRID + s).is(Items.IRON_INGOT)) { ironSlot = ProjectTableEntity.GRID + s; break; }
        }
        table.withdrawDrawer(ironSlot, 64, false);
        table.withdrawDrawer(ironSlot, 64, false);
        h.assertTrue(table.countItem(Items.IRON_INGOT) == 512, "expected 512 iron");
        table.setReserveStacks(new ItemStack(Items.IRON_INGOT), 10);
        h.assertTrue(RefineryComponents.ejectBlockReason(table, RefineryComponents.ComponentId.STORAGE_MATRIX) != null
                && RefineryComponents.eject(table, player, RefineryComponents.ComponentId.STORAGE_MATRIX).isEmpty(),
            "matrix ejected while protected reserve exceeded reduced slot depth");

        table.setReserveStacks(new ItemStack(Items.IRON_INGOT), 6);
        var matrixOut = RefineryComponents.eject(table, player, RefineryComponents.ComponentId.STORAGE_MATRIX);
        h.assertTrue(matrixOut.is(ProjectTableContent.STORAGE_MATRIX.get()) && table.stacksPerSlot() == 8
                && table.countItem(Items.IRON_INGOT) == 512,
            "matrix did not eject cleanly once stock and reserve fit reduced depth");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void refineryComponentsMenuManagesModulesCraftersCoresHearthAndGeneratorIndependently(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(5, 3, 3));
        var plant = plant(h, at);
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setGameMode(GameType.SURVIVAL);

        // Plain Project Table refuses refinery-only Mechanical Crafting Module; Advanced Refinery accepts it.
        var plainBench = new ProjectTableGameTests.Bench(h);
        h.assertTrue(!RefineryComponents.checkInstall(plainBench.table, new ItemStack(GridCraftingContent.MODULE.get())).allowed(),
            "plain Project Table accepted Mechanical Crafting Module");

        var menu = new StationComponentsMenu(15, player.getInventory(), plant.table());
        player.containerMenu = menu;

        // Crafters require Mechanical Crafting Module first.
        menu.setCarried(AllBlocks.MECHANICAL_CRAFTER.asStack(9));
        h.assertTrue(!menu.clickMenuButton(player, StationComponentsMenu.INSTALL_BULK) && menu.getCarried().getCount() == 9,
            "crafters installed before Mechanical Crafting Module");

        menu.setCarried(new ItemStack(GridCraftingContent.MODULE.get()));
        h.assertTrue(menu.clickMenuButton(player, StationComponentsMenu.INSTALL_ONE) && menu.getCarried().isEmpty() && plant.gridFitted(),
            "Mechanical Crafting Module install failed");

        // Fit 9 crafters via GridCraftingMenu's new INSTALL_CRAFTER_BULK button.
        var gridMenu = new GridCraftingMenu(16, player.getInventory(), plant);
        player.containerMenu = gridMenu;
        gridMenu.setCarried(AllBlocks.MECHANICAL_CRAFTER.asStack(9));
        h.assertTrue(gridMenu.clickMenuButton(player, GridCraftingMenu.INSTALL_CRAFTER_BULK)
                && gridMenu.getCarried().isEmpty() && plant.crafters() == 9 && plant.gridSize() == 3,
            "GridCraftingMenu bulk crafter install failed");

        // Mechanical Crafting Module cannot be ejected while crafters are fitted.
        player.containerMenu = menu;
        h.assertTrue(RefineryComponents.ejectBlockReason(plant.table(), RefineryComponents.ComponentId.CRAFTING_MODULE) != null
                && RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.CRAFTING_MODULE).isEmpty(),
            "Mechanical Crafting Module ejected while crafters remained installed");

        // Put an item in outer cell (row 2, col 2 -> index 2*9 + 2 = 20): crafter ejection must block until cleared.
        plant.craftGrid.setStackInSlot(2 * GridCrafting.MAX + 2, new ItemStack(Items.GOLD_INGOT));
        h.assertTrue(RefineryComponents.ejectBlockReason(plant.table(), RefineryComponents.ComponentId.MECHANICAL_CRAFTER) != null
                && RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.MECHANICAL_CRAFTER).isEmpty(),
            "crafter ejected with item in outer grid cell");
        plant.craftGrid.setStackInSlot(2 * GridCrafting.MAX + 2, ItemStack.EMPTY);
        for (int i = 0; i < 9; i++) {
            h.assertTrue(RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.MECHANICAL_CRAFTER)
                .is(AllBlocks.MECHANICAL_CRAFTER.asItem()), "missing ejected crafter " + i);
        }
        h.assertTrue(RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.CRAFTING_MODULE)
                .is(GridCraftingContent.MODULE.get()) && !plant.gridFitted(),
            "Mechanical Crafting Module could not eject after clearing crafters");

        // Install both a charged Solar Hearth (with Cap = KINDLED) AND a Power Generator; eject Generator without touching Hearth!
        var hearth = new ItemStack(SolarThermalContent.HEARTH.get());
        var cargo = new CompoundTag();
        cargo.putLong("StoredJoules", 750_000L);
        cargo.putString("Cap", HeatLevel.KINDLED.getSerializedName());
        hearth.set(FanModuleContent.CARGO.get(), CustomData.of(cargo));

        var generator = new ItemStack(PowerContent.GLOWSTONE_GENERATORS.getFirst().get());
        h.assertTrue(RefineryComponents.install(plant.table(), player, hearth, false) == 1
                && RefineryComponents.install(plant.table(), player, generator, false) == 1,
            "could not install both Solar Hearth and Power Generator");
        h.assertTrue(!plant.hearth.empty() && !plant.generator.empty(), "both hearth and generator must coexist");

        var ejectedGen = RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.FE_GENERATOR);
        h.assertTrue(ejectedGen.is(generator.getItem()) && plant.generator.empty() && !plant.hearth.empty(),
            "ejecting generator disturbed installed hearth");

        var ejectedHearth = RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.SOLAR_HEARTH);
        var savedHearth = ejectedHearth.getOrDefault(FanModuleContent.CARGO.get(), CustomData.EMPTY).copyTag();
        h.assertTrue(ejectedHearth.is(hearth.getItem())
                && savedHearth.getLong("StoredJoules") == 750_000L
                && HeatLevel.KINDLED.getSerializedName().equals(savedHearth.getString("Cap")),
            "ejected hearth lost StoredJoules or Cap");

        // Adventure mode viewer cannot mutate components.
        var core = new ItemStack(AdvancedWorksContent.COG_CORES.get(3).get(), 2);
        core.set(DataComponents.CUSTOM_NAME, Component.literal("Stamped overdrive"));
        menu.setCarried(core.copy());
        player.setGameMode(GameType.ADVENTURE);
        h.assertTrue(!menu.clickMenuButton(player, StationComponentsMenu.INSTALL_BULK) && plant.driveMultiplier() == 1,
            "Adventure viewer installed cog cores");
        player.setGameMode(GameType.SURVIVAL);
        h.assertTrue(menu.clickMenuButton(player, StationComponentsMenu.INSTALL_BULK)
                && menu.getCarried().isEmpty() && plant.coreCount(3) == 2 && plant.driveMultiplier() == 17,
            "Survival cog core bulk install failed");
        var ejectedCore = RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.COG_CORE_3);
        h.assertTrue(ejectedCore.getHoverName().getString().equals("Stamped overdrive") && plant.driveMultiplier() == 9,
            "ejected cog core lost custom component or drive credit");

        player.containerMenu = player.inventoryMenu;
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void beltMountedRefineryPersistsComponentInstallsAndLosslessEjections(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = bench.p;
        player.setGameMode(GameType.SURVIVAL);

        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        player.setItemInHand(InteractionHand.OFF_HAND, belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), player) == 1
                && BeltWorkshop.fit(belt, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), player) == 1,
            "belt refinery fixture failed");

        var work = BeltWorkshop.live(player, belt);
        var menu = new StationComponentsMenu(19, player.getInventory(), work.table());
        player.containerMenu = menu;

        var rec = new ItemStack(BeltContent.RECLAMATION.get());
        rec.set(DataComponents.CUSTOM_NAME, Component.literal("Belt recovery loop"));
        menu.setCarried(rec);
        h.assertTrue(menu.clickMenuButton(player, StationComponentsMenu.INSTALL_ONE)
                && menu.getCarried().isEmpty() && work.refinery().hasReclamation(),
            "belt reclamation unit install failed");

        var mill = new ItemStack(WaterMillContent.ADVANCED_HEAVY.get());
        mill.set(MillGearing.OUTPUT_RPM.get(), 64);
        menu.setCarried(mill.copy());
        h.assertTrue(menu.clickMenuButton(player, StationComponentsMenu.INSTALL_ONE)
                && work.refinery().engines.count(1) == 1,
            "belt water mill install failed");

        // Reload the belt from serialized item NBT and verify all components and lossless ejection survive.
        BeltWorkshop.forget(player);
        var reloaded = ItemStack.parse(player.registryAccess(), belt.save(player.registryAccess())).orElseThrow();
        player.setItemInHand(InteractionHand.OFF_HAND, reloaded);
        var reopened = BeltWorkshop.live(player, reloaded);
        h.assertTrue(reopened.refinery().hasReclamation() && reopened.refinery().engines.count(1) == 1,
            "belt save/reload lost installed components");

        var outRec = RefineryComponents.eject(reopened.table(), player, RefineryComponents.ComponentId.RECLAMATION_MODULE);
        var outMill = RefineryComponents.eject(reopened.table(), player, RefineryComponents.ComponentId.WATER_MILL_1);
        h.assertTrue(outRec.is(BeltContent.RECLAMATION.get())
                && outRec.getHoverName().getString().equals("Belt recovery loop")
                && !reopened.refinery().hasReclamation()
                && ItemStack.matches(outMill, mill),
            "belt ejection lost reclamation name or water mill gearing");

        player.containerMenu = player.inventoryMenu;
        h.succeed();
    }
}
