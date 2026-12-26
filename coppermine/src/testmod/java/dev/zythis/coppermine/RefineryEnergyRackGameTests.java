package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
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

    private static ItemStack burner(GameTestHelper h, int index) {
        int tier = index % 4;
        var store = new FuelGeneratorStore(tier);
        var item = new ItemStack(PowerContent.FUEL_GENERATORS.get(tier).get());
        item.set(DataComponents.CUSTOM_NAME, Component.literal("Backup " + index));
        var fuel = switch (index % 3) {
            case 0 -> Items.COAL;
            case 1 -> Items.CHARCOAL;
            default -> Items.COAL_BLOCK;
        };
        h.assertTrue(store.insert(new ItemStack(fuel, index + 2), false).isEmpty(), "could not preload generator");
        for (int i = 0; i <= index; i++) store.generate();
        return store.writeItem(item, h.getLevel().registryAccess());
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void sixteenFuelGeneratorsPackAndEjectTheirOwnBalancesAfterSharedPulls(GameTestHelper h) {
        var plant = refinery(h, new BlockPos(3, 1, 3));
        var regs = h.getLevel().registryAccess();
        var originals = new java.util.ArrayList<ItemStack>();
        int energy = 0, capacity = 0, available = 0;
        for (int i = 0; i < 16; i++) {
            var item = burner(h, i);
            originals.add(item.copy());
            var state = FuelGeneratorStore.fromItem(item, regs);
            energy += state.energy();
            capacity += state.capacity();
            available += Math.min(state.energy(), state.rate() * FeNetwork.STEP);
            h.assertTrue(RefineryComponents.install(plant.table(), null, item, false) == 1, "refused socket " + i);
        }
        h.assertTrue(!plant.installGenerator(burner(h, 0)) && plant.generator.capacity() == capacity
                && plant.generator.rate() * 20 == capacity, "wrong rack limit or a shared buffer was added");
        var copy = packedCopy(h, plant, new BlockPos(6, 1, 3));
        var side = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, copy.getBlockPos(), Direction.EAST);
        var other = h.getLevel().getCapability(Capabilities.EnergyStorage.BLOCK, copy.getBlockPos(), Direction.SOUTH);
        h.assertTrue(side != null && other != null && side.extractEnergy(Integer.MAX_VALUE, true) == available
                && other.extractEnergy(Integer.MAX_VALUE, true) == available && copy.generator.stored() == energy,
                "two simulations changed stored FE");
        h.assertTrue(side.extractEnergy(23, false) == 23 && other.extractEnergy(Integer.MAX_VALUE, false) == available - 23
                && copy.generator.stored() == energy - available, "two pulls spent the same FE or exceeded a generator's rate");
        var reloaded = new CompoundTag();
        copy.generator.write(reloaded, regs);
        copy.generator.read(reloaded, regs);
        h.assertTrue(copy.generator.stored() > 0 && other.extractEnergy(Integer.MAX_VALUE, false) == 0,
                "a reload reopened the five-tick dispatch allowance");
        for (int i = 15; i >= 0; i--) {
            var item = originals.get(i);
            var expected = FuelGeneratorStore.fromItem(item, regs);
            expected.dispatch(Math.floorDiv(h.getLevel().getGameTime(), FeNetwork.STEP), Integer.MAX_VALUE, false);
            var preview = copy.generator.sample();
            var out = RefineryComponents.eject(copy.table(), null, RefineryComponents.ComponentId.FE_GENERATOR);
            h.assertTrue(ItemStack.matches(preview, out) && ItemStack.matches(expected.writeItem(item, regs), out),
                    "name, unburned stock, credit or charge moved between generators at socket " + i);
        }
        h.assertTrue(copy.generator.empty() && copy.generator.capacity() == 0
                && side.extractEnergy(1, false) == 0, "empty rack retained power");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void refittingAPaidGeneratorDoesNotRefreshItsOutputLimit(GameTestHelper h) {
        var source = refinery(h, new BlockPos(3, 1, 3));
        var other = refinery(h, new BlockPos(6, 1, 3));
        var full = burner(h, 12); // base generator with 520 FE
        h.assertTrue(source.installGenerator(full) && source.power.extractEnergy(71, false) == 71,
                "first rack failed to discharge");
        var removed = source.generator.remove();
        h.assertTrue(other.installGenerator(removed) && other.power.extractEnergy(999, true) == 129
                && other.power.extractEnergy(999, false) == 129 && source.installGenerator(other.generator.remove())
                && source.power.extractEnergy(999, false) == 0 && source.generator.stored() == 320,
                "moving the same generator refreshed its output allowance");
        h.startSequence().thenIdle(FeNetwork.STEP).thenExecute(() -> {
            var item = source.generator.remove();
            h.assertTrue(!item.get(FanModuleContent.CARGO.get()).copyTag().contains("Dispatched")
                    && other.installGenerator(item) && other.power.extractEnergy(999, false) == 200,
                    "expired dispatch history followed the item or held the next window");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void fuelRackHonoursBackpressureRedstoneAndBothBatteryDestinations(GameTestHelper h) {
        var at = new BlockPos(3, 1, 3);
        var plant = refinery(h, at);
        var regs = h.getLevel().registryAccess();
        var initial = burner(h, 0);
        h.setBlock(at.west(), Blocks.REDSTONE_BLOCK);
        h.assertTrue(plant.installGenerator(initial) && plant.power.extractEnergy(1, false) == 0,
                "a cable pulled under redstone before the first station tick");
        h.startSequence().thenIdle(7).thenExecute(() -> {
            h.assertTrue(ItemStack.matches(plant.generator.sample(), initial), "paused generator spent fuel");
            h.setBlock(at.west(), Blocks.AIR);
        }).thenIdle(26).thenExecute(() -> {
            var full = FuelGeneratorStore.fromItem(plant.generator.sample(), regs);
            h.assertTrue(full.energy() == full.capacity() && full.credit() + full.energy() == FuelGeneratorStore.COAL_FE
                    && full.stock().getCount() == 1, "blocked output consumed more fuel than the buffer holds");
            h.setBlock(at.west(), Blocks.REDSTONE_BLOCK);
            h.assertTrue(plant.installBattery(new ItemStack(PowerContent.BATTERIES.getFirst().get())), "battery refused");
        }).thenIdle(7).thenExecute(() -> {
            h.assertTrue(plant.batteries.stored() == 0 && plant.power.extractEnergy(1, true) == 0,
                    "redstone allowed a battery top-up or cable pull");
            h.setBlock(at.west(), Blocks.AIR);
        }).thenWaitUntil(() -> h.assertTrue(plant.batteries.stored() > 0, "internal battery did not charge"))
          .thenExecute(() -> h.setBlock(at.east(), PowerContent.BATTERIES.getFirst().get()))
          .thenWaitUntil(() -> h.assertTrue(((PowerBatteryEntity) h.getBlockEntity(at.east())).energy() > 0,
                  "external battery did not charge"))
          .thenExecute(() -> {
              int outside = ((PowerBatteryEntity) h.getBlockEntity(at.east())).energy();
              h.setBlock(at.west(), Blocks.REDSTONE_BLOCK);
              var returned = FuelGeneratorStore.fromItem(plant.generator.remove(), regs);
              h.assertTrue(returned.stock().getCount() == 1 && returned.credit() + returned.energy()
                      + plant.batteries.stored() + outside == FuelGeneratorStore.COAL_FE,
                      "ejection under redstone lost fuel or paid the line twice");
          }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void mixedRackKeepsLegacyOutputAndRejectsUnsafeOrPortableInstalls(GameTestHelper h) {
        var at = new BlockPos(3, 1, 3);
        var plant = refinery(h, at);
        var prepaid = burner(h, 2);
        var malformed = prepaid.copy();
        CustomData.update(FanModuleContent.CARGO.get(), malformed, tag -> tag.putLong("FuelCredit", 1L));
        h.assertTrue(!RefineryComponents.checkInstall(plant.table(), malformed).allowed()
                && !plant.installGenerator(malformed) && plant.generator.empty(), "unsafe generator was fitted");
        h.setBlock(at.west(), Blocks.REDSTONE_BLOCK);
        h.assertTrue(plant.installGenerator(prepaid)
                && plant.installGenerator(new ItemStack(PowerContent.GLOWSTONE_GENERATORS.getFirst().get())), "mix refused");
        plant.generator.tick(h.getLevel());
        h.assertTrue(plant.power.extractEnergy(Integer.MAX_VALUE, false) == PowerContent.GLOWSTONE_FE,
                "redstone changed glowstone output or released fuel FE");
        plant.generator.remove();
        h.assertTrue(ItemStack.matches(prepaid, plant.generator.sample()), "shrinking shared buffer trimmed fuel FE");
        var packed = new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());
        packed.applyComponents(plant.collectComponents());
        var before = packed.copy();
        var player = IntegratedKilnGameTests.actor(h, plant.getBlockPos());
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltWorkshopGameTests.socket(belt); // Exercise the generator restriction after the ordinary socket gate.
        var companion = CompanionContent.TYPE.get().create(h.getLevel()).workshop();
        h.assertTrue(BeltWorkshop.fit(belt, packed, player) == 0 && companion.fit(packed, false) == 0
                && ItemStack.matches(before, packed), "a packed donor bypassed portable rack restrictions");
        plant.resetMachine(player);
        h.assertTrue(plant.generator.empty() && player.getInventory().items.stream().anyMatch(s -> ItemStack.matches(s, prepaid)),
                "reset failed to recover the named, loaded generator");
        h.succeed();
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
