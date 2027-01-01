package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.boiler.BoilerHeater;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class SolarThermalGameTests {
    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id)).orElseThrow();
    }

    private static void clearSkyAbove(ServerLevel level, BlockPos pos) {
        int top = Math.min(level.getMaxBuildHeight() - 1, pos.getY() + 32);
        for (int y = pos.getY() + 1; y <= top; y++) {
            BlockPos above = new BlockPos(pos.getX(), y, pos.getZ());
            if (!level.isEmptyBlock(above)) {
                level.setBlockAndUpdate(above, Blocks.AIR.defaultBlockState());
            }
        }
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void allFourPreBrassRecipesCraftCleanlyWithoutBrass(GameTestHelper h) {
        var level = h.getLevel();
        Item copperSheet = item("create:copper_sheet");
        Item zincIngot = item("create:zinc_ingot");
        Item alloy = AllItems.ANDESITE_ALLOY.get();

        // 1. Solar Thermal Panel (3x)
        var panelGrid = CraftingInput.of(3, 3, List.of(
                new ItemStack(Items.GLASS), new ItemStack(Items.GLASS), new ItemStack(Items.GLASS),
                new ItemStack(copperSheet), new ItemStack(zincIngot), new ItemStack(copperSheet),
                new ItemStack(alloy), new ItemStack(Items.IRON_INGOT), new ItemStack(alloy)
        ));
        var panelMatches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, panelGrid, level);
        h.assertTrue(panelMatches.size() == 1 && panelMatches.getFirst().id().equals(Copperline.id("solar_thermal_panel")),
                "missing or ambiguous solar_thermal_panel recipe");
        var panelOut = panelMatches.getFirst().value().assemble(panelGrid, level.registryAccess());
        h.assertTrue(panelOut.is(SolarThermalContent.SOLAR_PANEL_ITEM.get()) && panelOut.getCount() == 3,
                "expected 3 Solar Thermal Panels, got " + panelOut);

        // 2. Copperline Conduit (8x)
        var conduitGrid = CraftingInput.of(3, 3, List.of(
                new ItemStack(copperSheet), new ItemStack(alloy), new ItemStack(copperSheet),
                new ItemStack(Items.REDSTONE), AllBlocks.SHAFT.asStack(), AllBlocks.FLUID_PIPE.asStack(),
                new ItemStack(copperSheet), new ItemStack(alloy), new ItemStack(copperSheet)
        ));
        var conduitMatches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, conduitGrid, level);
        h.assertTrue(conduitMatches.size() == 1 && conduitMatches.getFirst().id().equals(Copperline.id("copperline_conduit")),
                "missing or ambiguous copperline_conduit recipe");
        var conduitOut = conduitMatches.getFirst().value().assemble(conduitGrid, level.registryAccess());
        h.assertTrue(conduitOut.is(SolarThermalContent.CONDUIT_ITEM.get()) && conduitOut.getCount() == 8,
                "expected 8 Coppermine Conduits, got " + conduitOut);

        // 3. Solar Heat Receiver (1x with either Stone Crucible or Furnace)
        for (Item core : List.of(FirstLavaContent.CRUCIBLE_ITEM.get(), Items.FURNACE)) {
            var receiverGrid = CraftingInput.of(3, 3, List.of(
                    new ItemStack(Items.IRON_INGOT), new ItemStack(Items.GLASS), new ItemStack(Items.IRON_INGOT),
                    new ItemStack(copperSheet), new ItemStack(core), new ItemStack(copperSheet),
                    new ItemStack(Items.SMOOTH_STONE), new ItemStack(copperSheet), new ItemStack(Items.BRICKS)
            ));
            var recMatches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, receiverGrid, level);
            h.assertTrue(recMatches.size() == 1 && recMatches.getFirst().id().equals(Copperline.id("solar_heat_receiver")),
                    "missing solar_heat_receiver recipe for core " + core);
        }

        // 4. Insulated Thermal Cell (1x at Project Table -> records quarry/made_thermal_cell)
        var tablePos = h.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(tablePos, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) level.getBlockEntity(tablePos);
        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "SolarWright"));
        p.setPos(tablePos.getX() + 0.5, tablePos.getY(), tablePos.getZ() + 1.4);

        Item[] cellParts = {
                Items.SMOOTH_STONE, copperSheet, Items.BRICKS,
                copperSheet, Items.COPPER_BLOCK, copperSheet,
                Items.BRICKS, alloy, Items.SMOOTH_STONE
        };
        for (int i = 0; i < 9; i++) table.setItem(i, new ItemStack(cellParts[i]));
        var menu = new ProjectTableMenu(81, p.getInventory(), table);
        p.containerMenu = menu;
        menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().is(SolarThermalContent.THERMAL_CELL_ITEM.get()),
                "Project Table did not preview Insulated Thermal Cell");
        menu.clicked(0, 0, ClickType.PICKUP, p);
        h.assertTrue(menu.getCarried().is(SolarThermalContent.THERMAL_CELL_ITEM.get())
                        && Copperline.has(p, SolarThermalContent.MADE_THERMAL_CELL),
                "crafting Insulated Thermal Cell did not record quarry/made_thermal_cell");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "solar_foundry_day", timeoutTicks = 600)
    public static void contiguousArraySinglePortMeltsRealBrassPowersBoilerAndKilnAndObeysWrench(GameTestHelper h) {
        var level = h.getLevel();
        level.setDayTime(6000L);
        level.setWeatherParameters(6000, 0, false, false);

        // Build at y=46 above test_room ceiling for unobstructed sky access, within 11x10 plot bounds.
        var origin = h.absolutePos(new BlockPos(1, 46, 1));
        List<BlockPos> ninePanels = new ArrayList<>();
        for (int dx = 0; dx < 3; dx++) {
            for (int dz = 0; dz < 3; dz++) {
                BlockPos pPos = origin.offset(dx, 0, dz);
                level.setBlockAndUpdate(pPos.below(), Blocks.STONE.defaultBlockState());
                level.setBlockAndUpdate(pPos, SolarThermalContent.SOLAR_PANEL.get().defaultBlockState());
                clearSkyAbove(level, pPos);
                ninePanels.add(pPos);
            }
        }
        // Shade 6 of the 9 panels initially -> only 3 clear panels (3.0 kW = SMOULDERING).
        for (int i = 3; i < 9; i++) {
            level.setBlockAndUpdate(ninePanels.get(i).above(2), Blocks.STONE.defaultBlockState());
        }

        // Connect ONLY ONE single Copperline Conduit to the east edge of corner panel (2, 0, 1) -> route to Receiver!
        BlockPos portConduit = origin.offset(3, 0, 1);
        BlockPos midConduit = origin.offset(4, 0, 1);
        BlockPos receiverPos = origin.offset(5, 0, 1);
        level.setBlockAndUpdate(portConduit, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(midConduit, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(receiverPos, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());

        var p = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "HeliosFounder"));
        p.setShiftKeyDown(false);
        p.setPos(receiverPos.getX() + 0.5, receiverPos.getY(), receiverPos.getZ() + 1.5);
        var receiver = (SolarHeatReceiverEntity) level.getBlockEntity(receiverPos);
        receiver.setOwner(p.getUUID());

        // Mount a real Create Basin + powered Mechanical Mixer on top of the Solar Heat Receiver!
        BlockPos basinPos = receiverPos.above();
        BlockPos mixerPos = receiverPos.above(3);
        level.setBlockAndUpdate(basinPos, AllBlocks.BASIN.getDefaultState());
        level.setBlockAndUpdate(mixerPos, AllBlocks.MECHANICAL_MIXER.getDefaultState());
        // Vertical-axis Cogwheel drive at mixerPos.east() driven from above at 64 RPM
        level.setBlockAndUpdate(mixerPos.east(), AllBlocks.COGWHEEL.getDefaultState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, Direction.Axis.Y));
        RollCrusherGameTests.motor(level, mixerPos.east().above(), Direction.DOWN, 64);

        var basin = (BasinBlockEntity) level.getBlockEntity(basinPos);
        var mixer = (MechanicalMixerBlockEntity) level.getBlockEntity(mixerPos);
        net.neoforged.neoforge.items.IItemHandler basinOut = basin.getOutputInventory();
        Item zincIngot = item("create:zinc_ingot");
        Item brassIngot = item("create:brass_ingot");
        ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), new ItemStack(Items.COPPER_INGOT, 1), false);
        ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), new ItemStack(zincIngot, 1), false);

        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(
                        receiver.heatLevel() == HeatLevel.SMOULDERING
                                && BoilerHeater.findHeat(level, receiverPos, level.getBlockState(receiverPos)) == BoilerHeater.PASSIVE_HEAT,
                        "3 unobstructed panels should produce SMOULDERING passive heat, got " + receiver.heatLevel()))
                .thenIdle(35)
                .thenExecute(() -> {
                    h.assertTrue(MillingGradeGameTests.count(basinOut).isEmpty(),
                            "Smouldering 3-panel array should not melt Brass");
                    // Remove the 6 stone shades -> all 9 touching panels pool 9.0 kW through the single conduit port!
                    for (int i = 3; i < 9; i++) {
                        level.setBlockAndUpdate(ninePanels.get(i).above(2), Blocks.AIR.defaultBlockState());
                    }
                    SolarThermalNetwork.markDirty(level, receiverPos);
                })
                .thenWaitUntil(() -> h.assertTrue(
                        receiver.heatLevel() == HeatLevel.KINDLED
                                && BoilerHeater.findHeat(level, receiverPos, level.getBlockState(receiverPos)) == 1.0f,
                        "9 touching panels via 1 conduit did not reach KINDLED; got " + receiver.heatLevel()))
                .thenExecute(() -> {
                    // Opening the conduit with an Omni Tool reads the bus and witnesses solar_kindled even for detached test actors.
                    ConduitItemGameTests.localConnection(p);
                    var omni = OmniToolGameTests.fresh();
                    p.setItemInHand(InteractionHand.MAIN_HAND, omni);
                    p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    p.gameMode.useItemOn(p, level, omni, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(portConduit), Direction.UP, portConduit, false));
                    h.assertTrue(Copperline.has(p, SolarThermalContent.SOLAR_KINDLED),
                            "Omni Tool inspection of Kindled solar bus did not credit solar_kindled");
                    p.closeContainer();
                })
                .thenWaitUntil(() -> h.assertTrue(
                        MillingGradeGameTests.count(basinOut).getOrDefault(brassIngot, 0) == 2,
                        "Kindled Solar Heat Receiver + Mixer did not alloy 2 Brass Ingots: out="
                                + MillingGradeGameTests.count(basinOut)))
                .thenExecute(() -> {
                    // Wrenching the conduit arm towards the receiver isolates the bus; wrenching again restores it.
                    var wrenchStack = new ItemStack(AllItems.WRENCH.get());
                    p.setItemInHand(InteractionHand.MAIN_HAND, wrenchStack);
                    var hit = new BlockHitResult(Vec3.atCenterOf(midConduit).add(0.35, 0, 0), Direction.UP, midConduit, false);
                    SolarThermalContent.CONDUIT.get().onWrenched(level.getBlockState(midConduit), new UseOnContext(p, InteractionHand.MAIN_HAND, hit));
                    h.assertTrue(!CopperlineConduitBlock.connected(level.getBlockState(midConduit), Direction.EAST),
                            "wrench did not close conduit east arm");
                })
                .thenWaitUntil(() -> h.assertTrue(receiver.heatLevel() == HeatLevel.NONE,
                        "isolated conduit still delivered heat"))
                .thenExecute(() -> {
                    // Re-open the wrenched face, replace Basin with an Integrated Kiln (MECHANICAL_ONLY), and expand to 24 panels -> SEETHING!
                    var hit = new BlockHitResult(Vec3.atCenterOf(midConduit).add(0.15, 0, 0), Direction.EAST, midConduit, false);
                    SolarThermalContent.CONDUIT.get().onWrenched(level.getBlockState(midConduit), new UseOnContext(p, InteractionHand.MAIN_HAND, hit));

                    level.removeBlock(mixerPos, false);
                    level.removeBlock(mixerPos.east(), false);
                    level.removeBlock(mixerPos.east().above(), false);
                    level.setBlockAndUpdate(basinPos, IntegrationContent.KILN.get().defaultBlockState());
                    var kiln = (IntegratedKilnEntity) level.getBlockEntity(basinPos);
                    kiln.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
                    kiln.setItem(IntegratedKilnEntity.baySlot(0, 0), new ItemStack(Items.SAND, 1));

                    // Add 15 more touching panels extending south (3x8 = 24 panels total = 24.0 kW -> SEETHING!)
                    for (int dx = 0; dx < 3; dx++) {
                        for (int dz = 3; dz < 8; dz++) {
                            BlockPos extra = origin.offset(dx, 0, dz);
                            level.setBlockAndUpdate(extra, SolarThermalContent.SOLAR_PANEL.get().defaultBlockState());
                            clearSkyAbove(level, extra);
                        }
                    }
                    SolarThermalNetwork.markDirty(level, receiverPos);
                })
                .thenWaitUntil(() -> {
                    var kiln = (IntegratedKilnEntity) level.getBlockEntity(basinPos);
                    h.assertTrue(receiver.heatLevel() == HeatLevel.SEETHING
                                    && BoilerHeater.findHeat(level, receiverPos, level.getBlockState(receiverPos)) == 2.0f
                                    && kiln.countItem(Items.GLASS) == 1,
                            "24-panel array did not reach SEETHING (boiler=2) or solar-fire Integrated Kiln sand->glass");
                })
                .thenSucceed();
    }

    @GameTest(template = "test_room", batch = "solar_reserve_night", timeoutTicks = 360)
    public static void thermalCellChargesInDaySustainsNightHeatHoldsOnRedstoneAndPacksCharge(GameTestHelper h) {
        var level = h.getLevel();
        level.setDayTime(6000L);
        level.setWeatherParameters(6000, 0, false, false);

        var origin = h.absolutePos(new BlockPos(1, 46, 1));
        // 12 touching panels (4x3 = 12.0 kW) -> 9.0 kW to Kindled Receiver + 3.0 kW surplus into Thermal Cell!
        for (int dx = 0; dx < 4; dx++) {
            for (int dz = 0; dz < 3; dz++) {
                BlockPos pPos = origin.offset(dx, 0, dz);
                level.setBlockAndUpdate(pPos, SolarThermalContent.SOLAR_PANEL.get().defaultBlockState());
                clearSkyAbove(level, pPos);
            }
        }
        BlockPos conduitA = origin.offset(4, 0, 1);
        BlockPos cellPos = origin.offset(5, 0, 1);
        BlockPos conduitB = origin.offset(6, 0, 1);
        BlockPos receiverPos = origin.offset(7, 0, 1);
        BlockPos relocatePos = origin.offset(5, 0, 3);

        level.setBlockAndUpdate(conduitA, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(cellPos, SolarThermalContent.THERMAL_CELL.get().defaultBlockState());
        level.setBlockAndUpdate(conduitB, SolarThermalContent.CONDUIT.get().defaultBlockState());
        level.setBlockAndUpdate(receiverPos, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());

        var cell = (InsulatedThermalCellEntity) level.getBlockEntity(cellPos);
        var receiver = (SolarHeatReceiverEntity) level.getBlockEntity(receiverPos);
        var p = IntegratedKilnGameTests.actor(h, cellPos);
        long[] lockedJoules = {0L};

        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(
                        receiver.heatLevel() == HeatLevel.KINDLED && cell.storedJoules() >= 3000L,
                        "12-panel array did not charge surplus into Thermal Cell while running Kindled receiver"))
                .thenExecute(() -> {
                    // Bank 450 kJ and switch world to midnight (0.0 kW sun)!
                    cell.setStoredJoules(450_000L);
                    h.assertTrue(cell.analogSignal() >= 3, "Thermal Cell comparator did not reflect charge");
                    level.setDayTime(18000L);
                    SolarThermalNetwork.markDirty(level, receiverPos);
                })
                .thenIdle(25)
                .thenExecute(() -> {
                    h.assertTrue(SolarThermalNetwork.solarFactor(level) == 0.0f
                                    && receiver.heatLevel() == HeatLevel.KINDLED
                                    && cell.storedJoules() < 450_000L,
                            "Thermal Cell did not sustain Kindled receiver at midnight: heat=" + receiver.heatLevel());
                    // Apply redstone to Hold Reserve: cell locks its remaining joules and stops discharging.
                    level.setBlockAndUpdate(cellPos.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                })
                .thenWaitUntil(() -> h.assertTrue(cell.isHoldingReserve() && receiver.heatLevel() == HeatLevel.NONE,
                        "redstone did not place Thermal Cell into Hold Reserve mode"))
                .thenExecute(() -> lockedJoules[0] = cell.storedJoules())
                .thenIdle(25)
                .thenExecute(() -> {
                    h.assertTrue(cell.storedJoules() == lockedJoules[0],
                            "redstone-locked Thermal Cell lost stored heat");
                    level.removeBlock(cellPos.south(), false);
                })
                .thenWaitUntil(() -> h.assertTrue(receiver.heatLevel() == HeatLevel.KINDLED,
                        "unlocking Thermal Cell at midnight did not restore Kindled heat"))
                .thenExecute(() -> {
                    // Mine the hot Thermal Cell in survival and relocate it with stored joules intact.
                    long expected = cell.storedJoules();
                    p.setPos(cellPos.getX() + 0.5, cellPos.getY(), cellPos.getZ() + 1.4);
                    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    h.assertTrue(p.gameMode.destroyBlock(cellPos), "survival break of Insulated Thermal Cell failed");
                    var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(cellPos).inflate(1.5));
                    h.assertTrue(drops.size() == 1, "Thermal Cell drop missing or duplicated");
                    ItemStack packed = drops.getFirst().getItem().copy();
                    drops.getFirst().discard();
                    h.assertTrue(packed.is(SolarThermalContent.THERMAL_CELL_ITEM.get())
                                    && packed.getMaxStackSize() == 1
                                    && packed.has(FanModuleContent.CARGO.get()),
                            "mined Thermal Cell did not pack stored heat");

                    level.setBlockAndUpdate(relocatePos.below(), Blocks.STONE.defaultBlockState());
                    p.setPos(relocatePos.getX() + 0.5, relocatePos.getY(), relocatePos.getZ() + 1.4);
                    p.setItemInHand(InteractionHand.MAIN_HAND, packed);
                    p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(relocatePos.below()).add(0, 0.5, 0), Direction.UP, relocatePos.below(), false));
                    var moved = (InsulatedThermalCellEntity) level.getBlockEntity(relocatePos);
                    h.assertTrue(moved != null && moved.storedJoules() == expected,
                            "relocated Thermal Cell lost stored heat: expected " + expected + ", got " + (moved == null ? -1 : moved.storedJoules()));
                    level.setDayTime(6000L);
                })
                .thenSucceed();
    }
}
