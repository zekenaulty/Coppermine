package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Project Table fluid storage through installed copper tanks (#172). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class StationFluidsGameTests {
    private static Fluid fluid(String id) {
        return BuiltInRegistries.FLUID.get(ResourceLocation.parse(id));
    }

    private static java.util.List<CoordinatorMenu.View> views(BeltCursorTransitionGameTests.Viewer player) {
        return player.sent.stream()
            .filter(packet -> packet instanceof ClientboundCustomPayloadPacket custom
                && custom.payload() instanceof CoordinatorMenu.View)
            .map(packet -> (CoordinatorMenu.View) ((ClientboundCustomPayloadPacket) packet).payload()).toList();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void stationFluidOpeningSendsTheExistingPoolOnceBeforeAnyChanges(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = new BeltCursorTransitionGameTests.Viewer(h);
        player.setPos(bench.at.getX() + .5, bench.at.getY(), bench.at.getZ() + 1.5);
        var pool = bench.table.fluids;
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        h.assertTrue(pool.installTanks(AllBlocks.FLUID_TANK.asStack(), 1) == 1
            && pool.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000,
            "could not prepare the filled tank");

        var menu = new StationFluidsMenu(37, player.getInventory(), bench.table);
        h.assertTrue(views(player).isEmpty(), "sent a view before the player opened the menu");
        player.containerMenu = menu;
        menu.broadcastChanges();
        menu.broadcastChanges();
        var opening = views(player);
        h.assertTrue(opening.size() == 1 && opening.getFirst().menu() == menu.containerId
            && opening.getFirst().data().getInt("PoolUsed") == 1000
            && opening.getFirst().data().getInt("TypesUsed") == 1,
            "expected one filled view on open and no duplicate on the idle tick");

        pool.drain(1000, FluidAction.EXECUTE);
        menu.broadcastChanges();
        menu.broadcastChanges();
        var updated = views(player);
        h.assertTrue(updated.size() == 2 && updated.getLast().data().getInt("PoolUsed") == 0
            && updated.getLast().data().getInt("FluidTanks") == 1,
            "the changed tank view should be delivered once");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void projectTableTanksNeedToolmakingThenOpenFluidsConduitsAndGolemSupply(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var table = bench.table;
        var player = bench.p;
        player.setGameMode(GameType.SURVIVAL);
        var level = h.getLevel();
        var honey = fluid("create:honey");
        var tea = fluid("create:tea");
        h.assertTrue(honey != Fluids.EMPTY && tea != Fluids.EMPTY, "Create fluids missing from registry");

        // A plain table holds no fluid at all: no Fluids tab, no conduit port and no reservoirs.
        var rack = new StationComponentsMenu(31, player.getInventory(), table);
        player.containerMenu = rack;
        h.assertTrue(!rack.navigation().available(StationNavigationState.Destination.FLUIDS)
                && level.getCapability(Capabilities.FluidHandler.BLOCK, bench.at, Direction.UP) == null
                && table.fluids.totalCapacity() == 0 && table.fluids.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 0,
            "a table without tanks exposed fluid storage");
        var check = RefineryComponents.checkInstall(table, AllBlocks.FLUID_TANK.asStack());
        h.assertTrue(!check.allowed() && check.id() == RefineryComponents.ComponentId.COPPER_FLUID_TANK
                && check.reason().contains("Toolmaking"),
            "copper tank skipped the Toolmaking Module gate: " + check.reason());
        h.assertTrue(RefineryComponents.visibleFor(table, RefineryComponents.Category.STORAGE)
                .contains(RefineryComponents.ComponentId.COPPER_FLUID_TANK),
            "Components rack hid copper tanks on a plain table");

        // Toolmaking Module first, then two tanks from the Components rack: 16,000 mB across two fluid types.
        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        rack.setCarried(AllBlocks.FLUID_TANK.asStack(2));
        h.assertTrue(rack.clickMenuButton(player, StationComponentsMenu.INSTALL_BULK) && rack.getCarried().isEmpty()
                && table.fluids.installedTanks() == 2 && table.fluids.totalCapacity() == 16_000
                && table.fluids.maxDistinctTypes() == 2,
            "table did not take two copper tanks");
        h.assertTrue(rack.navigation().available(StationNavigationState.Destination.FLUIDS),
            "copper tanks did not unlock the Fluids tab");
        h.assertTrue(RefineryComponents.ejectBlockReason(table, RefineryComponents.ComponentId.TOOLMAKING_MODULE) != null,
            "Toolmaking Module could be removed under fitted tanks");

        // Conduits and pipes reach the pool through the block's fluid capability on every face.
        var port = level.getCapability(Capabilities.FluidHandler.BLOCK, bench.at, Direction.NORTH);
        h.assertTrue(port != null, "table with tanks exposed no fluid port");
        h.assertTrue(port.fill(new FluidStack(Fluids.WATER, 6_000), FluidAction.SIMULATE) == 6_000 && table.fluids.isEmpty(),
            "simulated fill changed the pool");
        h.assertTrue(port.fill(new FluidStack(Fluids.WATER, 6_000), FluidAction.EXECUTE) == 6_000
                && port.fill(new FluidStack(honey, 4_000), FluidAction.EXECUTE) == 4_000
                && port.fill(new FluidStack(tea, 500), FluidAction.EXECUTE) == 0
                && port.fill(new FluidStack(Fluids.WATER, 9_000), FluidAction.EXECUTE) == 6_000
                && table.fluids.usedVolume() == 16_000,
            "table pool ignored its volume or type limits");
        h.assertTrue(port.drain(new FluidStack(Fluids.WATER, 4_000), FluidAction.EXECUTE).getAmount() == 4_000,
            "conduit could not drain the table pool");

        // The Fluids view fills an empty bucket with the chosen fluid, and empties a full one back.
        var view = new StationFluidsMenu(32, player.getInventory(), table);
        player.containerMenu = view;
        view.broadcastChanges();
        int honeyRow = table.fluids.storedFluids().get(0).getFluid() == honey ? 0 : 1;
        h.assertTrue(view.clickMenuButton(player, StationFluidsMenu.SELECT_ROW_BASE + honeyRow) && view.selected() == honeyRow,
            "could not choose honey in the Fluids view");
        view.setCarried(new ItemStack(Items.BUCKET));
        h.assertTrue(view.clickMenuButton(player, StationFluidsMenu.EXCHANGE) && !view.getCarried().is(Items.BUCKET)
                && table.fluids.pureAmount(honey) == 3_000,
            "bucket did not draw the selected fluid: " + view.getCarried());
        h.assertTrue(view.clickMenuButton(player, StationFluidsMenu.EXCHANGE) && view.getCarried().is(Items.BUCKET)
                && table.fluids.pureAmount(honey) == 4_000,
            "filled bucket did not empty back into the pool");
        view.setCarried(ItemStack.EMPTY);

        // Golems draw recipe fluid from a table's whole pool: a table has no plant charge to keep.
        var water = SizedFluidIngredient.of(Fluids.WATER, 1_000);
        h.assertTrue(table.countAvailableFluidMilliBuckets(water, FluidStack.EMPTY) >= 8_000,
            "golem supply did not count the table pool");
        var drawn = table.tryConsumeSupplyFluid(water);
        h.assertTrue(drawn.getFluid() == Fluids.WATER && drawn.getAmount() == 1_000 && table.fluids.pureAmount(Fluids.WATER) == 7_000,
            "golem supply did not draw from the table pool");

        // The pool survives saving and loading with the rest of the station.
        var copy = new ProjectTableEntity(bench.at, table.getBlockState());
        copy.loadAdditional(table.saveCustomOnly(level.registryAccess()), level.registryAccess());
        h.assertTrue(copy.fluids.installedTanks() == 2 && copy.fluids.pureAmount(Fluids.WATER) == 7_000
                && copy.fluids.pureAmount(honey) == 4_000 && !copy.isFactoryDefault(),
            "table fluid pool did not survive a save");

        // Ejecting is lossless: 11,000 mB will not fit one tank, and nothing may stay behind the last one.
        h.assertTrue(RefineryComponents.ejectBlockReason(table, RefineryComponents.ComponentId.COPPER_FLUID_TANK) != null,
            "tank ejected while the pool needed it");
        port.drain(new FluidStack(Fluids.WATER, 7_000), FluidAction.EXECUTE);
        h.assertTrue(view.clickMenuButton(player, StationFluidsMenu.EJECT_TANK) && table.fluids.installedTanks() == 1,
            "Fluids view could not eject a spare tank");
        h.assertTrue(!table.canResetMachine(), "table reset while it still held fluid");
        h.assertTrue(RefineryComponents.ejectBlockReason(table, RefineryComponents.ComponentId.COPPER_FLUID_TANK) != null,
            "last tank ejected over stored honey");
        port.drain(new FluidStack(honey, 4_000), FluidAction.EXECUTE);
        h.assertTrue(table.canResetMachine(), "an empty pool still blocked reset");
        int before = player.getInventory().countItem(AllBlocks.FLUID_TANK.asItem());
        table.resetMachine(player);
        h.assertTrue(table.fluids.installedTanks() == 0
                && player.getInventory().countItem(AllBlocks.FLUID_TANK.asItem()) == before + 1
                && level.getCapability(Capabilities.FluidHandler.BLOCK, bench.at, Direction.UP) == null,
            "reset did not refund the last tank and close the fluid port");
        player.containerMenu = player.inventoryMenu;
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void tableTanksAndFluidsMoveIntoTheRefineryWhenUpgraded(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(4, 3, 4));
        var level = h.getLevel();
        level.setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) level.getBlockEntity(at);
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setGameMode(GameType.SURVIVAL);
        var honey = fluid("create:honey");

        table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        h.assertTrue(RefineryComponents.install(table, player, AllBlocks.FLUID_TANK.asStack(2), true) == 2,
            "fixture tanks did not fit");
        table.fluids.fill(new FluidStack(honey, 9_000), FluidAction.EXECUTE);
        table.fluids.fill(new FluidStack(Fluids.WATER, 3_000), FluidAction.EXECUTE);

        player.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
        player.setShiftKeyDown(true);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(
            player, InteractionHand.MAIN_HAND, at, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false)));
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        h.assertTrue(level.getBlockEntity(at) instanceof AdvancedRefineryEntity, "table did not upgrade in place");
        var plant = (AdvancedRefineryEntity) level.getBlockEntity(at);
        h.assertTrue(plant.fluids.installedTanks() == 2 && plant.fluids.totalCapacity() == 21_000
                && plant.fluids.maxDistinctTypes() == 4 && plant.fluids.pureAmount(honey) == 9_000
                && plant.water.getFluidAmount() == 3_000,
            "refinery did not take over the table's tanks and fluids");
        h.assertTrue(plant.table().fluids.installedTanks() == 0 && plant.table().fluids.isEmpty()
                && plant.table().fluidPool() == plant.fluids,
            "the embedded table kept a second fluid inventory");

        // Reloading the refinery must not count the migrated tanks twice.
        var packed = new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        packed.applyComponents(plant.collectComponents());
        var elsewhere = h.absolutePos(new BlockPos(2, 3, 4));
        level.setBlockAndUpdate(elsewhere, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var reloaded = (AdvancedRefineryEntity) level.getBlockEntity(elsewhere);
        reloaded.applyComponentsFromItemStack(packed);
        h.assertTrue(reloaded.fluids.installedTanks() == 2 && reloaded.fluids.usedVolume() == 12_000,
            "reloaded refinery duplicated or lost migrated tanks");

        // An older refinery item whose embedded table still carries a pool migrates it on load.
        var legacy = new ProjectTableEntity(at, ProjectTableContent.BLOCK.get().defaultBlockState());
        legacy.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        legacy.fluids.installTanks(AllBlocks.FLUID_TANK.asStack(), 1);
        legacy.fluids.fill(new FluidStack(honey, 2_000), FluidAction.EXECUTE);
        var carried = RefineryUpgrade.withSharedTable(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),
            legacy.saveCustomOnly(level.registryAccess()));
        var third = h.absolutePos(new BlockPos(6, 3, 4));
        level.setBlockAndUpdate(third, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var built = (AdvancedRefineryEntity) level.getBlockEntity(third);
        built.applyComponentsFromItemStack(carried);
        h.assertTrue(built.fluids.installedTanks() == 1 && built.fluids.pureAmount(honey) == 2_000
                && built.table().fluids.installedTanks() == 0,
            "a fabricated refinery did not adopt its packed table's pool");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void beltTableTanksCarryIntoABeltRefineryAndOverflowStaysSafe(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = bench.p;
        player.setGameMode(GameType.SURVIVAL);
        var regs = player.registryAccess();

        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), player) == 1,
            "belt table fixture failed");
        h.assertTrue(BeltWorkshop.fit(belt, AllBlocks.FLUID_TANK.asStack(), player) == 0,
            "belt table took a tank without a Toolmaking Module");
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ToolmakingContent.MODULE.get()), player) == 1
                && BeltWorkshop.fit(belt, AllBlocks.FLUID_TANK.asStack(), player) == 1
                && BeltWorkshop.fit(belt, AllBlocks.FLUID_TANK.asStack(), player) == 1,
            "belt table did not take copper tanks after its Toolmaking Module");
        var tableSummary = RefineryFluidPool.inspectItem(belt, regs);
        h.assertTrue(tableSummary != null && tableSummary.tanks() == 2 && tableSummary.totalCapacity() == 16_000
                && tableSummary.maxTypes() == 2,
            "belt table pool summary wrong: " + tableSummary);

        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), player) == 1,
            "belt refinery did not fit over the tanked table");
        var plantSummary = RefineryFluidPool.inspectItem(belt, regs);
        h.assertTrue(plantSummary != null && plantSummary.tanks() == 2 && plantSummary.totalCapacity() == 21_000
                && plantSummary.maxTypes() == 4,
            "belt refinery did not adopt the table's tanks: " + plantSummary);
        var shared = BeltContent.read(belt).getCompound("BeltRefinery").getCompound("SharedTable");
        h.assertTrue(!shared.contains(RefineryFluidPool.STATION_KEY), "belt refinery kept a second table pool");

        // Tank sockets are finite: a merge that would pass 32 keeps the rest in the source pool, never deletes it.
        var plant = new RefineryFluidPool(() -> {});
        plant.installTanks(AllBlocks.FLUID_TANK.asStack(31), 31);
        var station = RefineryFluidPool.forStation(() -> {});
        station.installTanks(AllBlocks.FLUID_TANK.asStack(3), 3);
        station.fill(new FluidStack(Fluids.LAVA, 20_000), FluidAction.EXECUTE);
        h.assertTrue(!plant.canAbsorb(station), "canAbsorb allowed more than 32 tanks");
        plant.absorb(station);
        h.assertTrue(plant.installedTanks() == RefineryFluidPool.MAX_TANKS && station.installedTanks() == 2
                && plant.pureAmount(Fluids.LAVA) + station.pureAmount(Fluids.LAVA) == 20_000,
            "an overfull merge lost tanks or fluid");
        player.containerMenu = player.inventoryMenu;
        h.succeed();
    }
}
