package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Generator, battery and ThermoCell racks on the Advanced Refinery (#161). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class RefineryEnergyRackGameTests {
    private static AdvancedRefineryEntity refinery(GameTestHelper h, BlockPos local) {
        var at = h.absolutePos(local);
        h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(at);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.refiningEnabled = false;
        return plant;
    }
    private static ItemStack charged(ItemStack item, String key, long amount) {
        CustomData.update(FanModuleContent.CARGO.get(), item, tag -> {
            if (key.equals("StoredJoules")) tag.putLong(key, amount); else tag.putInt(key, (int) amount);
        });
        return item;
    }
    private static AdvancedRefineryEntity packedCopy(GameTestHelper h, AdvancedRefineryEntity plant, BlockPos local) {
        var packed = new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        packed.applyComponents(plant.collectComponents());
        var copy = refinery(h, local);
        copy.applyComponentsFromItemStack(packed);
        return copy;
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void generatorRackSumsAnyMixUpToSixteenAndLoadsSingleSlotSaves(GameTestHelper h) {
        var plant = refinery(h, new BlockPos(3, 1, 3));
        var t = plant.table();
        var solar = new ItemStack(PowerContent.SOLAR_GENERATORS.get(2).get());
        var glow = new ItemStack(PowerContent.GLOWSTONE_GENERATORS.get(1).get(), 3);
        h.assertTrue(RefineryComponents.install(t, null, glow, true) == 3 && RefineryComponents.install(t, null, solar, false) == 1,
            "rack refused a mix of generators");
        int rate = 3 * PowerContent.GLOWSTONE_FE * 4 + PowerContent.SOLAR_FE * 16;
        h.assertTrue(plant.generator.count() == 4 && plant.generator.rate() == rate, "rack rate " + plant.generator.rate() + " != " + rate);
        var row = RefineryComponents.inspect(t, RefineryComponents.ComponentId.FE_GENERATOR);
        h.assertTrue(row.installed() == 4 && row.limit() == RefineryGenerator.LIMIT && row.occupancy().equals("4/16"), "row " + row.occupancy());
        h.assertTrue(RefineryComponents.install(t, null, new ItemStack(PowerContent.GLOWSTONE_GENERATORS.getFirst().get(), 64), true) == 12
            && !RefineryComponents.checkInstall(t, new ItemStack(PowerContent.GLOWSTONE_GENERATORS.getFirst().get())).allowed(),
            "rack took more than sixteen generators");
        // Eject takes the last one fitted, then the next.
        var last = RefineryComponents.eject(t, null, RefineryComponents.ComponentId.FE_GENERATOR);
        h.assertTrue(last.is(PowerContent.GLOWSTONE_GENERATORS.getFirst().get().asItem()) && plant.generator.count() == 15, "eject order");
        // The pack keeps the whole rack.
        var copy = packedCopy(h, plant, new BlockPos(6, 1, 3));
        h.assertTrue(copy.generator.count() == 15 && copy.generator.rate() == plant.generator.rate(), "packed rack lost generators");
        // A refinery saved with the old single generator slot loads it into the rack.
        var old = new CompoundTag();
        var slot = new CompoundTag();
        slot.put("Item", new ItemStack(PowerContent.GLOWSTONE_GENERATORS.get(3).get()).save(h.getLevel().registryAccess()));
        slot.putInt("Energy", 500);
        old.put("InstalledGenerator", slot);
        var legacy = refinery(h, new BlockPos(1, 1, 6));
        legacy.generator.read(old, h.getLevel().registryAccess());
        h.assertTrue(legacy.generator.count() == 1 && legacy.generator.rate() == PowerContent.GLOWSTONE_FE * 64
            && legacy.generator.stored() == 500, "old single-slot save did not load");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void batteryRackTakesPowerFeedsTheLineNotOtherStorageAndEjectsWithItsCharge(GameTestHelper h) {
        var l = h.getLevel();
        var plant = refinery(h, new BlockPos(3, 1, 3));
        var t = plant.table();
        var at = plant.getBlockPos();
        h.assertTrue(l.getCapability(Capabilities.EnergyStorage.BLOCK, at, Direction.NORTH) == null, "bare refinery had an FE port");
        // A reinforced battery keeps its 300,000 FE going in.
        var item = charged(new ItemStack(PowerContent.BATTERIES.get(1).get()), "StoredEnergy", 300_000);
        h.assertTrue(RefineryComponents.install(t, null, item, false) == 1 && plant.batteries.stored() == 300_000
            && plant.batteries.capacity() == 1_000_000, "battery lost its charge on install: " + plant.batteries.stored());
        var port = l.getCapability(Capabilities.EnergyStorage.BLOCK, at, Direction.NORTH);
        h.assertTrue(port instanceof FeNetwork.Storage && port.canReceive() && port.canExtract(), "no storage FE port with a battery");
        // In and out at the battery's own rate for one network step.
        int step = PowerBatteryBlock.BASE_RATE * 5 * FeNetwork.STEP;
        h.assertTrue(port.receiveEnergy(1_000_000, false) == step && port.extractEnergy(5_000, false) == 5_000
            && plant.batteries.stored() == 300_000 + step - 5_000, "port moved the wrong amounts");
        // Rack fills to sixteen.
        h.assertTrue(RefineryComponents.install(t, null, new ItemStack(PowerContent.BATTERIES.getFirst().get(), 64), true) == 15
            && RefineryComponents.checkInstall(t, new ItemStack(PowerContent.BATTERIES.getFirst().get())).reason().contains("full"),
            "battery rack did not stop at sixteen");
        for (int i = 0; i < 15; i++) plant.batteries.remove();
        int before = plant.batteries.stored();
        // A lamp on the refinery's side runs from the batteries; a placed battery beside it is never fed by them.
        h.setBlock(new BlockPos(3, 1, 2), LightingContent.LAMP.get());
        h.setBlock(new BlockPos(2, 1, 3), PowerContent.BATTERIES.getFirst().get());
        var lamp = (ElectricLightEntity) h.getBlockEntity(new BlockPos(3, 1, 2));
        var neighbour = (PowerBatteryEntity) h.getBlockEntity(new BlockPos(2, 1, 3));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(lamp.lit() && plant.batteries.stored() < before,
                "lamp not lit from the battery rack"))
            .thenIdle(20)
            .thenExecute(() -> {
                h.assertTrue(neighbour.energy() == 0, "rack batteries charged another storage: " + neighbour.energy());
                int left = plant.batteries.stored();
                var copy = packedCopy(h, plant, new BlockPos(6, 1, 6));
                h.assertTrue(copy.batteries.count() == 1 && copy.batteries.stored() == left, "pack lost battery charge");
                var back = RefineryComponents.eject(t, null, RefineryComponents.ComponentId.FE_BATTERY);
                h.assertTrue(back.is(PowerContent.BATTERIES.get(1).get().asItem()) && RefineryBatteries.charge(back) == left
                    && plant.batteries.empty(), "ejected battery did not carry its charge");
                h.assertTrue(l.getCapability(Capabilities.EnergyStorage.BLOCK, at, Direction.NORTH) == null, "empty racks left an FE port");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 200)
    public static void thermoCellsNeedAHearthLiftItsHeatAndKeepTheirChargeOut(GameTestHelper h) {
        var plant = refinery(h, new BlockPos(3, 1, 3));
        var t = plant.table();
        var cell = charged(new ItemStack(SolarThermalContent.REINFORCED_CELL.get()), "StoredJoules", 4_000_000L);
        var check = RefineryComponents.checkInstall(t, cell);
        h.assertTrue(!check.allowed() && check.reason().contains("Solar Hearth"), "cell fitted without a hearth: " + check.reason());
        // A plain 10 kW hearth alone runs Kindled (9 kW). A charged cell on its node lifts it to Seething (24 kW).
        h.assertTrue(plant.installHearth(new ItemStack(SolarThermalContent.HEARTH.get()))
            && RefineryComponents.install(t, null, cell, false) == 1 && plant.thermalCells.storedJoules() == 4_000_000L,
            "cell lost its heat on install");
        h.assertTrue(RefineryComponents.ejectBlockReason(t, RefineryComponents.ComponentId.SOLAR_HEARTH) != null
            && plant.hearth.remove().isEmpty(), "hearth could leave under its cells");
        h.startSequence().thenWaitUntil(() -> h.assertTrue(plant.hearth.heatLevel() == HeatLevel.SEETHING
                && plant.thermalCells.storedJoules() < 4_000_000L, "cells did not lift the hearth to Seething: " + plant.hearth.heatLevel()))
            .thenExecute(() -> {
                long left = plant.thermalCells.storedJoules();
                var copy = packedCopy(h, plant, new BlockPos(6, 1, 6));
                h.assertTrue(copy.thermalCells.count() == 1 && copy.thermalCells.storedJoules() == left, "pack lost cell heat");
                var back = RefineryComponents.eject(t, null, RefineryComponents.ComponentId.THERMAL_CELL);
                h.assertTrue(back.is(SolarThermalContent.REINFORCED_CELL.get().asItem()) && RefineryThermalCells.charge(back) == left
                    && plant.thermalCells.empty() && RefineryComponents.ejectBlockReason(t, RefineryComponents.ComponentId.SOLAR_HEARTH) == null,
                    "ejected cell did not carry its heat or still held the hearth");
                SolarThermalNetwork.markDirty(h.getLevel(), plant.getBlockPos());
            })
            .thenWaitUntil(() -> h.assertTrue(plant.hearth.heatLevel() == HeatLevel.KINDLED, "hearth alone not back to Kindled"))
            .thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void beltRefineryCarriesThermoCellsButNoFeRacks(GameTestHelper h) {
        var work = BeltGolemGameTests.workshop(h);
        var plant = work.refinery();
        var t = work.table();
        var battery = RefineryComponents.checkInstall(t, new ItemStack(PowerContent.BATTERIES.getFirst().get()));
        var generator = RefineryComponents.checkInstall(t, new ItemStack(PowerContent.SOLAR_GENERATORS.getFirst().get()));
        h.assertTrue(!battery.allowed() && battery.reason().contains("placed") && !generator.allowed(), "belt took an FE rack");
        h.assertTrue(!RefineryComponents.visibleFor(t, RefineryComponents.Category.ALL).contains(RefineryComponents.ComponentId.FE_BATTERY)
            && RefineryComponents.visibleFor(t, RefineryComponents.Category.ALL).contains(RefineryComponents.ComponentId.THERMAL_CELL),
            "belt components list shows the wrong racks");
        h.assertTrue(plant.installHearth(new ItemStack(SolarThermalContent.HEARTH.get()))
            && RefineryComponents.install(t, null, charged(new ItemStack(SolarThermalContent.REINFORCED_CELL.get()), "StoredJoules", 1_000_000L), false) == 1,
            "belt refused a ThermoCell under its hearth");
        // Off the network the hearth's own loop draws the cell (60 kW): 10 kW short of Seething's 24 kW is 700 J a tick.
        plant.hearth.portableTick(0);
        h.assertTrue(plant.hearth.heatLevel() == HeatLevel.SEETHING && plant.thermalCells.storedJoules() == 1_000_000L - 700,
            "portable hearth did not draw its cell: " + plant.hearth.heatLevel() + " " + plant.thermalCells.storedJoules());
        h.succeed();
    }
}
