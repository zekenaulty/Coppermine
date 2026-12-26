package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Expandable shared refinery fluid pool using Create copper Fluid Tanks (#149). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class RefineryFluidPoolGameTests {
    private static Fluid createFluid(String id) {
        return BuiltInRegistries.FLUID.get(ResourceLocation.parse(id));
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void equipmentScreenExpandsPlacedUpgradedAndBeltRefineriesWithToolmakingGate(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = bench.p;
        player.setGameMode(GameType.SURVIVAL);

        // 1. Ineligible equipment (Omni-Tool, plain Work Belt without refinery, non-empty Create Fluid Tank) cannot install tanks.
        bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        var eq = new ToolmakingMenu(21, player.getInventory(), bench.table);
        player.containerMenu = eq;
        eq.getSlot(ToolmakingMenu.TOOL).set(OmniToolGameTests.fresh());
        eq.getSlot(ToolmakingMenu.MATERIAL).set(AllBlocks.FLUID_TANK.asStack(2));
        h.assertTrue(eq.status() == ToolmakingMenu.NOT_MATERIAL && eq.preview().isEmpty(),
            "Omni-Tool accepted Copper Fluid Tank");

        var plainBelt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(plainBelt);
        BeltContent.install(plainBelt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        eq.getSlot(ToolmakingMenu.TOOL).set(plainBelt.copy());
        h.assertTrue(eq.status() == ToolmakingMenu.TANK_NEEDS_REFINERY && eq.preview().isEmpty(),
            "Work Belt without a fitted station accepted Copper Fluid Tank");
        // #172: a belt that carries only a Project Table keeps its own tank pool, so the bench now fits it too.
        BeltWorkshopGameTests.socket(plainBelt);
        BeltWorkshop.fit(plainBelt, new ItemStack(ProjectTableContent.ITEM.get()), player);
        eq.getSlot(ToolmakingMenu.TOOL).set(plainBelt.copy());
        h.assertTrue(eq.status() == ToolmakingMenu.TANK_FIT && !eq.preview().isEmpty(),
            "Work Belt with a Project Table refused Copper Fluid Tank");

        // 2. Belt-mounted refinery requires Toolmaking Module, installs tanks via Equipment screen, and preserves fluids.
        var belt = plainBelt.copy();
        h.assertTrue(BeltWorkshop.hasSocket(BeltContent.read(belt)), "Copy lost its paid workshop socket");
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), player) == 1,
            "fixture belt refinery failed");
        var plainTablePos = h.absolutePos(new BlockPos(5, 3, 3));
        h.getLevel().setBlockAndUpdate(plainTablePos, ProjectTableContent.BLOCK.get().defaultBlockState());
        var plainTable = (ProjectTableEntity) h.getLevel().getBlockEntity(plainTablePos);
        var plainEq = new ToolmakingMenu(22, player.getInventory(), plainTable);
        player.containerMenu = plainEq;
        plainEq.getSlot(ToolmakingMenu.TOOL).set(belt.copy());
        plainEq.getSlot(ToolmakingMenu.MATERIAL).set(AllBlocks.FLUID_TANK.asStack(3));
        h.assertTrue(plainEq.status() == ToolmakingMenu.NEEDS_MODULE && plainEq.preview().isEmpty(),
            "belt refinery without Toolmaking installed tanks on plain bench");

        // Non-empty fluid-carrying Create tank item must be rejected rather than voiding its fluid.
        player.containerMenu = eq;
        var filledTank = AllBlocks.FLUID_TANK.asStack();
        var beData = new CompoundTag();
        var tankContent = new CompoundTag();
        tankContent.putInt("Amount", 4000);
        beData.put("TankContent", tankContent);
        filledTank.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(beData));
        eq.getSlot(ToolmakingMenu.TOOL).set(belt.copy());
        eq.getSlot(ToolmakingMenu.MATERIAL).set(filledTank);
        h.assertTrue(eq.status() == ToolmakingMenu.TANK_NOT_EMPTY && eq.preview().isEmpty(),
            "fluid-carrying Create tank was accepted and voided");

        // Fit 3 Copper Fluid Tanks onto the belt refinery via shift-click batch pickup on Equipment screen!
        eq.getSlot(ToolmakingMenu.MATERIAL).set(AllBlocks.FLUID_TANK.asStack(3));
        h.assertTrue(eq.status() == ToolmakingMenu.TANK_FIT && eq.cost(false) == 1 && eq.cost(true) == 3,
            "wrong single/batch quote for belt Copper Fluid Tanks");
        eq.clicked(ToolmakingMenu.RESULT, 0, ClickType.QUICK_MOVE, player);
        ItemStack upgradedBelt = ItemStack.EMPTY;
        for (var invItem : player.getInventory().items) if (invItem.is(BeltContent.BELT.get())) { upgradedBelt = invItem; break; }
        h.assertTrue(!upgradedBelt.isEmpty() && eq.getSlot(ToolmakingMenu.MATERIAL).getItem().isEmpty(),
            "batch tank upgrade on belt did not consume 3 tanks");
        var beltSummary = RefineryFluidPool.inspectItem(upgradedBelt, player.registryAccess());
        h.assertTrue(beltSummary != null && beltSummary.tanks() == 3
                && beltSummary.totalCapacity() == 5_000 + 3 * 8_000
                && beltSummary.maxTypes() == 2 + 3,
            "belt refinery summary did not gain +24,000 mB and +3 fluid types");

        // 3. Upgrade Project Table in place to Advanced Refinery (carrying its Toolmaking Module) and expand via Equipment -> STATION!
        var convertPos = h.absolutePos(new BlockPos(5, 3, 5));
        h.getLevel().setBlockAndUpdate(convertPos, ProjectTableContent.BLOCK.get().defaultBlockState());
        var preTable = (ProjectTableEntity) h.getLevel().getBlockEntity(convertPos);
        preTable.depositDrawer(-1, new ItemStack(Items.COPPER_INGOT, 24), false);
        var heldRefinery = new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        player.setPos(convertPos.getX() + 0.5, convertPos.getY(), convertPos.getZ() + 1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, heldRefinery);
        player.setShiftKeyDown(true);
        NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(
            player, InteractionHand.MAIN_HAND, convertPos, new BlockHitResult(Vec3.atCenterOf(convertPos), Direction.UP, convertPos, false)));
        player.setShiftKeyDown(false);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);

        var upgradedPlant = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(convertPos);
        h.assertTrue(upgradedPlant != null && upgradedPlant.table().countItem(Items.COPPER_INGOT) == 24,
            "Project Table did not upgrade in place to Advanced Refinery");
        upgradedPlant.water.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
        upgradedPlant.lava.fill(new FluidStack(Fluids.LAVA, 2500), FluidAction.EXECUTE);

        var stationEq = new ToolmakingMenu(23, player.getInventory(), upgradedPlant.table());
        player.containerMenu = stationEq;
        h.assertTrue(stationEq.clickMenuButton(player, ToolmakingMenu.SELECT_TARGET_BASE + EquippedWorkpiece.Source.STATION.ordinal()),
            "could not select This refinery target in Equipment screen");
        stationEq.getSlot(ToolmakingMenu.MATERIAL).set(AllBlocks.FLUID_TANK.asStack(2));
        h.assertTrue(stationEq.status() == ToolmakingMenu.NEEDS_MODULE && !stationEq.canApply(),
            "upgraded refinery without Toolmaking allowed tank installation");

        upgradedPlant.table().installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        stationEq.broadcastChanges();
        h.assertTrue(stationEq.status() == ToolmakingMenu.TANK_FIT && stationEq.canApply() && stationEq.cost(true) == 2,
            "Toolmaking Module did not unlock live station tank quote");
        h.assertTrue(stationEq.clickMenuButton(player, stationEq.action(true))
                && upgradedPlant.fluids.installedTanks() == 2
                && upgradedPlant.fluids.totalCapacity() == 21_000
                && upgradedPlant.fluids.maxDistinctTypes() == 4
                && upgradedPlant.water.getFluidAmount() == 1000
                && upgradedPlant.lava.getFluidAmount() == 2500
                && upgradedPlant.table().countItem(Items.COPPER_INGOT) == 24,
            "applying live station tank upgrade failed or lost existing fluids/items");

        player.containerMenu = player.inventoryMenu;
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void sharedFluidPoolEnforcesDynamicVolumeDistinctTypeCapSimulationAndLosslessRemoval(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(4, 3, 4));
        h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(at);
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setGameMode(GameType.SURVIVAL);

        plant.table().installModule(new ItemStack(ToolmakingContent.MODULE.get()));
        h.assertTrue(RefineryComponents.install(plant.table(), player, AllBlocks.FLUID_TANK.asStack(2), true) == 2,
            "failed to install 2 Copper Fluid Tanks via RefineryComponents");
        // 2 tanks => totalCapacity = 5,000 + 16,000 = 21,000 mB, maxDistinctTypes = 2 + 2 = 4.
        var port = plant.fluidPort();
        var honey = createFluid("create:honey");
        var tea = createFluid("create:tea");
        var chocolate = createFluid("create:chocolate");
        h.assertTrue(honey != Fluids.EMPTY && tea != Fluids.EMPTY && chocolate != Fluids.EMPTY,
            "Create fluids missing from registry");

        // Dynamic uneven allocation: put 15,000 mB of Water (well past old 1,000 mB cap!), 2,000 mB Lava, 1,500 mB Honey, 1,000 mB Tea = 19,500 / 21,000 mB across 4/4 types!
        h.assertTrue(port.fill(new FluidStack(Fluids.WATER, 15_000), FluidAction.SIMULATE) == 15_000
                && plant.fluids.usedVolume() == 0,
            "SIMULATE mutated shared fluid pool");
        h.assertTrue(port.fill(new FluidStack(Fluids.WATER, 15_000), FluidAction.EXECUTE) == 15_000
                && port.fill(new FluidStack(Fluids.LAVA, 2_000), FluidAction.EXECUTE) == 2_000
                && port.fill(new FluidStack(honey, 1_500), FluidAction.EXECUTE) == 1_500
                && port.fill(new FluidStack(tea, 1_000), FluidAction.EXECUTE) == 1_000,
            "dynamic uneven multi-fluid fills failed");
        h.assertTrue(plant.fluids.usedDistinctTypes() == 4 && plant.fluids.usedVolume() == 19_500,
            "unexpected pool utilization");

        // Distinct-type limit reached (4/4) with 1,500 mB aggregate capacity remaining:
        // A 5th distinct fluid (chocolate) MUST be rejected identically in SIMULATE and EXECUTE!
        h.assertTrue(port.fill(new FluidStack(chocolate, 500), FluidAction.SIMULATE) == 0
                && port.fill(new FluidStack(chocolate, 500), FluidAction.EXECUTE) == 0,
            "5th distinct fluid bypassed the 4-type limit");

        // Existing stored fluid (tea) CAN continue filling up to the remaining 1,500 mB aggregate volume, rejecting excess!
        h.assertTrue(port.fill(new FluidStack(tea, 2_500), FluidAction.SIMULATE) == 1_500
                && port.fill(new FluidStack(tea, 2_500), FluidAction.EXECUTE) == 1_500
                && plant.fluids.usedVolume() == 21_000,
            "existing fluid could not fill remaining shared volume or overflowed capacity");

        // Toolmaking Module cannot be ejected while tanks are installed; tanks cannot be ejected while volume (21,000 > 13,000) or types (4 > 3) exceed 1-tank limits!
        h.assertTrue(RefineryComponents.ejectBlockReason(plant.table(), RefineryComponents.ComponentId.TOOLMAKING_MODULE) != null
                && RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.TOOLMAKING_MODULE).isEmpty(),
            "Toolmaking Module ejected while fluid tanks were installed");
        h.assertTrue(RefineryComponents.ejectBlockReason(plant.table(), RefineryComponents.ComponentId.COPPER_FLUID_TANK) != null
                && RefineryComponents.eject(plant.table(), player, RefineryComponents.ComponentId.COPPER_FLUID_TANK).isEmpty(),
            "Fluid Tank ejected while pool held 21,000 mB across 4 types");

        // Save & reload across packed refinery item components -> preserves tanks and all 4 fluids byte-for-byte!
        var packed = new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        packed.applyComponents(plant.collectComponents());
        var reloadPos = h.absolutePos(new BlockPos(2, 3, 4));
        h.getLevel().setBlockAndUpdate(reloadPos, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var reloaded = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(reloadPos);
        reloaded.applyComponentsFromItemStack(packed);
        h.assertTrue(reloaded.fluids.installedTanks() == 2
                && reloaded.fluids.usedVolume() == 21_000
                && reloaded.fluids.usedDistinctTypes() == 4
                && reloaded.water.getFluidAmount() == 15_000,
            "packed refinery save/reload lost installed tanks or multi-fluid pool");

        // Drain 10,000 mB Water (leaving 11,000 mB <= 13,000 mB), still 4 types > 3 -> tank eject MUST STILL refuse on type count!
        h.assertTrue(reloaded.fluidPort().drain(new FluidStack(Fluids.WATER, 10_000), FluidAction.EXECUTE).getAmount() == 10_000,
            "water drain failed");
        h.assertTrue(RefineryComponents.ejectBlockReason(reloaded.table(), RefineryComponents.ComponentId.COPPER_FLUID_TANK) != null,
            "tank eject ignored 4 > 3 distinct fluid types");

        // Drain all 1,500 mB Honey -> now 3 types and 9,500 mB <= 13,000 mB -> 1st tank ejects cleanly with zero fluid loss!
        h.assertTrue(reloaded.fluidPort().drain(new FluidStack(honey, 1_500), FluidAction.EXECUTE).getAmount() == 1_500,
            "honey drain failed");
        var ejectedTank = RefineryComponents.eject(reloaded.table(), player, RefineryComponents.ComponentId.COPPER_FLUID_TANK);
        h.assertTrue(AllBlocks.FLUID_TANK.isIn(ejectedTank)
                && reloaded.fluids.installedTanks() == 1
                && reloaded.fluids.usedVolume() == 9_500
                && reloaded.fluids.usedDistinctTypes() == 3,
            "tank ejection failed or altered remaining stored fluids");

        // Last tank cannot eject while Tea (non-reservoir fluid) or 5,000 mB Water (> 1,000 mB base) remains!
        h.assertTrue(RefineryComponents.ejectBlockReason(reloaded.table(), RefineryComponents.ComponentId.COPPER_FLUID_TANK) != null,
            "last tank allowed ejection while non-reservoir fluid and >1,000 mB water remained");
        reloaded.fluidPort().drain(new FluidStack(tea, 2_500), FluidAction.EXECUTE);
        reloaded.fluidPort().drain(new FluidStack(Fluids.WATER, 4_000), FluidAction.EXECUTE);
        var secondTank = RefineryComponents.eject(reloaded.table(), player, RefineryComponents.ComponentId.COPPER_FLUID_TANK);
        h.assertTrue(AllBlocks.FLUID_TANK.isIn(secondTank)
                && reloaded.fluids.installedTanks() == 0
                && reloaded.water.getFluidAmount() == 1_000
                && reloaded.lava.getFluidAmount() == 2_000,
            "last tank did not return cleanly to base reservoirs");

        h.succeed();
    }
}
