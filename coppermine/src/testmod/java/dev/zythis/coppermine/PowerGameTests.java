package dev.zythis.coppermine;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** FE generators, batteries, the conduit's energy channel and the refinery power plant. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PowerGameTests {
    private static PowerBatteryEntity battery(GameTestHelper h, BlockPos local, int tier) {
        h.setBlock(local, PowerContent.BATTERIES.get(tier).get());
        return (PowerBatteryEntity) h.getBlockEntity(local);
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void aGlowstoneCoreGeneratorChargesABatteryThroughConduits(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 3), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        for (int x = 2; x <= 4; x++) h.setBlock(new BlockPos(x, 1, 3), SolarThermalContent.CONDUIT.get());
        var cell = battery(h, new BlockPos(5, 1, 3), 0);
        h.succeedWhen(() -> {
            h.assertTrue(CopperlineConduitBlock.connected(h.getBlockState(new BlockPos(2, 1, 3)), Direction.WEST)
                    && CopperlineConduitBlock.connected(h.getBlockState(new BlockPos(4, 1, 3)), Direction.EAST), "the conduit drew no arm to the power blocks");
            h.assertTrue(cell.energy() >= PowerContent.GLOWSTONE_FE * 40, "battery holds only " + cell.energy() + " FE");
            h.assertTrue(h.getBlockState(new BlockPos(1, 1, 3)).getValue(PowerGeneratorBlock.LIT), "the glowstone core is dark");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aBatteryNeverDischargesIntoAnotherBattery(GameTestHelper h) {
        var full = battery(h, new BlockPos(1, 1, 3), 0);
        full.setEnergy(100_000);
        h.setBlock(new BlockPos(2, 1, 3), SolarThermalContent.CONDUIT.get());
        var empty = battery(h, new BlockPos(3, 1, 3), 0);
        h.runAfterDelay(30, () -> {
            h.assertTrue(empty.energy() == 0 && full.energy() == 100_000, "batteries traded charge: " + full.energy() + " / " + empty.energy());
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aClosedConduitFaceStopsEnergy(GameTestHelper h) {
        h.setBlock(new BlockPos(1, 1, 3), PowerContent.GLOWSTONE_GENERATORS.get(0).get());
        h.setBlock(new BlockPos(2, 1, 3), SolarThermalContent.CONDUIT.get());
        var cell = battery(h, new BlockPos(3, 1, 3), 0);
        ((CopperlineConduitEntity) h.getBlockEntity(new BlockPos(2, 1, 3))).setSideClosed(Direction.EAST, true);
        FeNetwork.invalidate(h.getLevel());
        h.runAfterDelay(30, () -> {
            h.assertTrue(cell.energy() == 0, "energy crossed a closed face: " + cell.energy());
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "solar_tier_day", timeoutTicks = 100)
    public static void aSolarGeneratorNeedsTheSky(GameTestHelper h) {
        var l = h.getLevel();
        l.setDayTime(6000L);
        l.setWeatherParameters(6000, 0, false, false);
        var open = h.absolutePos(new BlockPos(1, 46, 1));
        var roofed = h.absolutePos(new BlockPos(3, 46, 1));
        var master = PowerContent.SOLAR_GENERATORS.get(3).get();
        l.setBlockAndUpdate(open, master.defaultBlockState());
        l.setBlockAndUpdate(roofed, master.defaultBlockState());
        SolarTierGameTests.clearSky(h, open);
        SolarTierGameTests.clearSky(h, roofed);
        l.setBlockAndUpdate(roofed.above(2), Blocks.STONE.defaultBlockState());
        h.assertTrue(master.fePerTick == PowerContent.SOLAR_FE * 64, "a master generator is not 64 base generators");
        h.succeedWhen(() -> {
            int expected = Math.round(master.fePerTick * SolarThermalNetwork.solarFactor(l));
            h.assertTrue(master.output(l, open) == expected && expected > 1000, "open sky output " + master.output(l, open) + " expected " + expected);
            h.assertTrue(master.output(l, roofed) == 0, "a roofed generator made power");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void aFittedGeneratorMakesTheRefineryAPowerPlant(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 1, 3));
        h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(at);
        var cell = battery(h, new BlockPos(3, 1, 2), 0);
        h.assertTrue(plant.installGenerator(new ItemStack(PowerContent.GLOWSTONE_GENERATORS.get(1).get())), "the refinery refused a generator");
        // The generator rack (#161) takes a second generator and adds its output.
        h.assertTrue(plant.installGenerator(new ItemStack(PowerContent.GLOWSTONE_GENERATORS.get(0).get()))
            && plant.generator.rate() == PowerContent.GLOWSTONE_FE * 5, "the rack refused a second generator");
        h.succeedWhen(() -> {
            h.assertTrue(cell.energy() >= PowerContent.GLOWSTONE_FE * 4 * 20, "the plant delivered only " + cell.energy() + " FE");
            var last = plant.generator.remove();
            var first = plant.generator.remove();
            h.assertTrue(last.is(PowerContent.GLOWSTONE_GENERATORS.get(0).get().asItem())
                && first.is(PowerContent.GLOWSTONE_GENERATORS.get(1).get().asItem()) && plant.generator.empty(), "the generators did not come back");
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void compressingBatteriesAddsTheirStoredEnergy(GameTestHelper h) {
        var l = h.getLevel();
        var regs = l.registryAccess();
        var plan = (IntegrationPlan) l.getRecipeManager().byKey(Copperline.id("integration/reinforced_battery")).orElseThrow().value();
        var items = new ArrayList<ItemStack>();
        int expected = 0, n = 0;
        var base = PowerContent.BATTERIES.get(0).get();
        for (var in : plan.getIngredients()) {
            if (in.isEmpty()) { items.add(ItemStack.EMPTY); continue; }
            var s = in.getItems()[0].copy();
            if (s.is(base.asItem())) {
                int e = 100_000 + (n++) * 10_000;
                expected += e;
                var tag = new CompoundTag();
                tag.putInt("StoredEnergy", e);
                s.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
            }
            items.add(s);
        }
        h.assertTrue(n == 5, "a reinforced battery should take five batteries, took " + n);
        var input = CraftingInput.of(plan.shape().getWidth(), plan.shape().getHeight(), items);
        h.assertTrue(plan.matches(input, l) && plan.blockers(Integer.MAX_VALUE, input, regs) == 0, "charged batteries were refused");
        var made = plan.assemble(input, regs);
        var cell = battery(h, new BlockPos(3, 1, 3), 1);
        cell.applyComponentsFromItemStack(made);
        h.assertTrue(cell.energy() == expected && cell.capacity() == 5 * PowerBatteryBlock.BASE_CAPACITY, "stored " + cell.energy() + " expected " + expected);
        var kept = new ItemStack(PowerContent.BATTERIES.get(1).get());
        kept.applyComponents(cell.collectComponents());
        h.assertTrue(kept.get(FanModuleContent.CARGO.get()).copyTag().getInt("StoredEnergy") == expected, "a mined battery lost its charge");
        h.succeed();
    }
}
