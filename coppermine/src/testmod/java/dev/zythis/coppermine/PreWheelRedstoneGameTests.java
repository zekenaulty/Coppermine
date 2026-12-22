package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * #432 measurements, not balance: how quickly first-water-wheel machines turn Cobbled Deepslate into Redstone Grit
 * before the first Crushing Wheels. The Millstone recipe is test-only
 * ({@code data/coppermine/recipe/test/millstone_deepslate_redstone_experiment.json}: one gravel and a 25% chance of
 * one grit, 250 ticks). 25% is the owner's test value, not a decision.
 *
 * <p>Every machine is real: Create's small water wheel, stressometer, gearboxes, Millstones, press and basin, and
 * Coppermine's Cobble Crucible with a Deepslate Core. The network forms over ordinary ticks. The long runs then tick
 * only these machines' block entities in a loop inside one test tick, so hours of game time fit in one test while
 * nothing else in the world moves. Moving items between machines after each tick stands in for hoppers and chutes.
 * Each test logs one {@code COPPERMINE-MEASURE} line. It fails only when a run is invalid, never on a yield.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PreWheelRedstoneGameTests {
    static final String MARKER = "COPPERMINE-MEASURE ";
    private static final String BATCH = "prewheel";
    private static final int GRIT_PER_DUST = 4, CRAFTER_DUST = 56, REWARD_DUST = 6, RPM = 8;
    /** All 56 dust from zero, and what is left after the 6 dust the quest cards give a solo player first. */
    private static final int GOAL = CRAFTER_DUST * GRIT_PER_DUST, AFTER_REWARDS = (CRAFTER_DUST - REWARD_DUST) * GRIT_PER_DUST;
    private static final long[] SEEDS = {432, 1432, 2432, 3432, 4432, 5432, 6432, 7432};
    private static final long LIMIT = 2_000_000;

    private static Item grit() {
        return BuiltInRegistries.ITEM.get(Copperline.id("redstone_grit"));
    }

    // ---------------- the rig ----------------

    /** A small water wheel at (1,4,4) in a south-flowing flume, turning a stressometer at (2,4,4). Machines go on +X. */
    private static BlockPos waterWheel(GameTestHelper h) {
        var level = h.getLevel();
        var wheel = h.absolutePos(new BlockPos(1, 4, 4));
        HydraulicRigGameTests.flume(level, wheel.below().north(3), Direction.SOUTH, 1, 7);
        HydraulicRigGameTests.putWheel(level, wheel, false, false);
        HydraulicRigGameTests.gauge(level, wheel.east());
        return wheel.east();
    }

    /** A gearbox at x carrying the shaft on east and turning a Millstone above it. */
    private static BlockPos millstone(GameTestHelper h, int x) {
        var level = h.getLevel();
        var gearbox = h.absolutePos(new BlockPos(x, 4, 4));
        level.setBlockAndUpdate(gearbox, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        level.setBlockAndUpdate(gearbox.above(), AllBlocks.MILLSTONE.getDefaultState());
        return gearbox.above();
    }

    private static BlockPos crucible(GameTestHelper h, int x) {
        var at = h.absolutePos(new BlockPos(x, 4, 4));
        h.getLevel().setBlockAndUpdate(at, FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState()
                .setValue(CobbleCrucibleBlock.FACING, Direction.NORTH).setValue(CobbleCrucibleBlock.CORE, CrucibleCore.DEEPSLATE));
        return at;
    }

    /** What the stressometer and each machine report once the wheel turns them all at 8 RPM without overstress. */
    private static Map<String, Object> settled(GameTestHelper h, BlockPos gauge, List<BlockPos> machines) {
        var level = h.getLevel();
        var meter = HydraulicRigGameTests.meter(level, gauge);
        h.assertTrue(meter != null && Math.abs(meter.getSpeed()) == RPM && !meter.isOverStressed(),
                "the water wheel is not turning the line at " + RPM + " RPM yet");
        for (var at : machines) {
            var machine = (KineticBlockEntity) level.getBlockEntity(at);
            h.assertTrue(machine != null && Math.abs(machine.getSpeed()) == RPM && !machine.isOverStressed(),
                    "waiting for " + at + " to turn at " + RPM + " RPM");
        }
        var power = new LinkedHashMap<String, Object>();
        power.put("rpm", RPM);
        power.put("capacity_su", meter.getNetworkCapacity());
        power.put("load_su", meter.getNetworkStress());
        power.put("wheel_capacity_per_rpm", BlockStressValues.getCapacity(AllBlocks.WATER_WHEEL.get()));
        return power;
    }

    // ---------------- item moves ----------------

    private static int count(IItemHandler inventory, Item item) {
        int n = 0;
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            var stack = inventory.getStackInSlot(slot);
            if (stack.is(item)) n += stack.getCount();
        }
        return n;
    }

    /** Takes everything the handler lets go of, by item. */
    private static Map<Item, Integer> drain(IItemHandler inventory) {
        var taken = new LinkedHashMap<Item, Integer>();
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
            var stack = inventory.extractItem(slot, 64, false);
            if (!stack.isEmpty()) taken.merge(stack.getItem(), stack.getCount(), Integer::sum);
        }
        return taken;
    }

    private static boolean insertOne(IItemHandler inventory, Item item) {
        return ItemHandlerHelper.insertItem(inventory, new ItemStack(item), false).isEmpty();
    }

    // ---------------- the milling run ----------------

    private record Run(long seed, long ticksAfterRewards, long milledAfterRewards, long ticks, long milled,
                       int grit, long starvedMillTicks, long millTicks) {
        Map<String, Object> json() {
            var out = new LinkedHashMap<String, Object>();
            out.put("seed", seed);
            out.put("ticks_to_" + (CRAFTER_DUST - REWARD_DUST) + "_dust", ticksAfterRewards);
            out.put("deepslate_to_" + (CRAFTER_DUST - REWARD_DUST) + "_dust", milledAfterRewards);
            out.put("ticks_to_" + CRAFTER_DUST + "_dust", ticks);
            out.put("deepslate_to_" + CRAFTER_DUST + "_dust", milled);
            out.put("grit", grit);
            out.put("millstone_idle_share", millTicks == 0 ? 0 : (double) starvedMillTicks / millTicks);
            return out;
        }
    }

    /**
     * From idle Millstones to 56 dust of grit. Without a crucible each Millstone is kept stocked, as a hopper would.
     * With one, the Millstones get only what the crucible has made. Afterwards the Millstones finish what they hold,
     * uncounted, so the next seed starts idle.
     */
    private static Run run(GameTestHelper h, long seed, List<BlockPos> millAt, BlockPos crucibleAt) {
        var level = h.getLevel();
        var grit = grit();
        var mills = millAt.stream().map(at -> (MillstoneBlockEntity) level.getBlockEntity(at)).toList();
        var ports = millAt.stream().map(at -> level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.UP)).toList();
        var crucible = crucibleAt == null ? null : (CobbleCrucibleEntity) level.getBlockEntity(crucibleAt);
        var cruciblePort = crucible == null ? null : crucible.itemPort(Direction.DOWN);
        level.random.setSeed(seed);
        long ticks = 0, fed = 0, starved = 0, millTicks = 0, afterTicks = -1, afterMilled = -1, milled = 0;
        int made = 0, stock = 0;
        if (crucible == null) for (var port : ports) if (insertOne(port, Items.COBBLED_DEEPSLATE)) fed++;
        while (made < GOAL) {
            h.assertTrue(++ticks <= LIMIT, "no " + GOAL + " grit after " + LIMIT + " ticks");
            if (crucible != null) {
                crucible.tick();
                var out = drain(cruciblePort);
                stock += out.getOrDefault(Items.COBBLED_DEEPSLATE, 0);
                h.assertTrue(out.keySet().stream().allMatch(item -> item == Items.COBBLED_DEEPSLATE), "the crucible made " + out.keySet());
            }
            for (int i = 0; i < mills.size(); i++) {
                mills.get(i).tick();
                millTicks++;
                var out = drain(ports.get(i));
                made += out.getOrDefault(grit, 0);
                milled += out.getOrDefault(Items.GRAVEL, 0);
                h.assertTrue(out.keySet().stream().allMatch(item -> item == grit || item == Items.GRAVEL),
                        "a Millstone made something other than gravel and grit: " + out.keySet());
                if (count(ports.get(i), Items.COBBLED_DEEPSLATE) == 0) {
                    if (crucible == null) {
                        if (insertOne(ports.get(i), Items.COBBLED_DEEPSLATE)) fed++;
                    } else if (stock > 0 && insertOne(ports.get(i), Items.COBBLED_DEEPSLATE)) {
                        stock--;
                        fed++;
                    } else starved++;
                }
            }
            if (afterTicks < 0 && made >= AFTER_REWARDS) {
                afterTicks = ticks;
                afterMilled = milled;
            }
        }
        long waiting = 0;
        for (var port : ports) waiting += count(port, Items.COBBLED_DEEPSLATE);
        h.assertTrue(fed == milled + waiting, "deepslate went missing: fed " + fed + ", milled " + milled + ", waiting " + waiting);
        for (int tick = 0; tick < 1000 && ports.stream().anyMatch(port -> count(port, Items.COBBLED_DEEPSLATE) > 0); tick++) {
            for (int i = 0; i < mills.size(); i++) {
                mills.get(i).tick();
                drain(ports.get(i));
            }
        }
        h.assertTrue(ports.stream().allMatch(port -> count(port, Items.COBBLED_DEEPSLATE) == 0), "a Millstone never finished its last item");
        return new Run(seed, afterTicks, afterMilled, ticks, milled, made, starved, millTicks);
    }

    private static void report(GameTestHelper h, String scenario, Map<String, Object> power, List<Run> runs, Map<String, Object> extra) {
        var report = new LinkedHashMap<String, Object>();
        report.put("scenario", scenario);
        report.put("issue", 432);
        report.put("grit_chance", 0.25);
        report.put("power", power);
        report.putAll(extra);
        if (!runs.isEmpty()) {
            var ticks = runs.stream().mapToLong(Run::ticks).sorted().toArray();
            var milled = runs.stream().mapToLong(Run::milled).sorted().toArray();
            report.put("ticks_to_" + CRAFTER_DUST + "_dust_min_mean_max",
                    List.of(ticks[0], Math.round(java.util.Arrays.stream(ticks).average().orElse(0)), ticks[ticks.length - 1]));
            report.put("deepslate_to_" + CRAFTER_DUST + "_dust_min_mean_max",
                    List.of(milled[0], Math.round(java.util.Arrays.stream(milled).average().orElse(0)), milled[milled.length - 1]));
            report.put("runs", runs.stream().map(Run::json).toList());
        }
        LogUtils.getLogger().info(MARKER + new GsonBuilder().disableHtmlEscaping().create().toJson(report));
    }

    private static void restoreRandom(GameTestHelper h) {
        h.getLevel().random.setSeed(RandomSource.create().nextLong());
    }

    /** The test recipe is the one Create picks for Cobbled Deepslate, with exactly the yields under test. */
    private static Map<String, Object> experiment(GameTestHelper h) {
        var holder = h.getLevel().getRecipeManager().byKey(Copperline.id("test/millstone_deepslate_redstone_experiment")).orElse(null);
        h.assertTrue(holder != null && holder.value() instanceof MillingRecipe, "the test Millstone recipe did not load");
        var recipe = (MillingRecipe) holder.value();
        var outputs = recipe.getRollableResults();
        h.assertTrue(outputs.size() == 2 && outputs.get(0).getStack().is(Items.GRAVEL) && outputs.get(0).getChance() == 1
                && outputs.get(1).getStack().is(grit()) && outputs.get(1).getChance() == 0.25f,
                "the test recipe's outputs changed");
        var milling = h.getLevel().getRecipeManager().getAllRecipesFor(com.simibubi.create.AllRecipeTypes.MILLING.getType()).stream()
                .filter(r -> ((MillingRecipe) r.value()).getIngredients().getFirst().test(new ItemStack(Items.COBBLED_DEEPSLATE))).toList();
        h.assertTrue(milling.size() == 1, "more than one Millstone recipe takes Cobbled Deepslate: " + milling.stream().map(r -> r.id()).toList());
        var about = new LinkedHashMap<String, Object>();
        about.put("recipe", holder.id().toString());
        about.put("processing_ticks", recipe.getProcessingDuration());
        return about;
    }

    // ---------------- scenarios ----------------

    private static void millstones(GameTestHelper h, String scenario, int count) {
        var gauge = waterWheel(h);
        var mills = new ArrayList<BlockPos>();
        for (int i = 0; i < count; i++) mills.add(millstone(h, 3 + i));
        h.startSequence().thenWaitUntil(() -> settled(h, gauge, mills)).thenExecute(() -> {
            var extra = experiment(h);
            var power = settled(h, gauge, mills);
            power.put("millstone_su_each", RPM * BlockStressValues.getImpact(AllBlocks.MILLSTONE.get()));
            var runs = new ArrayList<Run>();
            try {
                for (long seed : SEEDS) runs.add(run(h, seed, mills, null));
            } finally {
                restoreRandom(h);
            }
            var first = runs.getFirst();
            extra.put("millstones", count);
            extra.put("ticks_per_deepslate_per_millstone", (double) first.ticks() * count / first.milled());
            report(h, scenario, power, runs, extra);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureOneMillstoneOnTheFirstWaterWheel(GameTestHelper h) {
        millstones(h, "prewheel_millstone_x1", 1);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureTwoMillstonesSharingTheFirstWaterWheel(GameTestHelper h) {
        millstones(h, "prewheel_millstone_x2", 2);
    }

    /** The powered source: a Deepslate Core in a Cobble Crucible on the same wheel, with nothing fed in. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureTheDeepslateCrucibleOnTheFirstWaterWheel(GameTestHelper h) {
        var gauge = waterWheel(h);
        var at = crucible(h, 3);
        h.startSequence().thenWaitUntil(() -> settled(h, gauge, List.of(at))).thenExecute(() -> {
            var power = settled(h, gauge, List.of(at));
            var crucible = (CobbleCrucibleEntity) h.getLevel().getBlockEntity(at);
            var port = crucible.itemPort(Direction.DOWN);
            drain(port);
            h.assertTrue(crucible.installedCore() == CrucibleCore.DEEPSLATE, "the crucible lost its Deepslate Core");
            int made = 0, goal = 32;
            long ticks = 0;
            while (made < goal) {
                h.assertTrue(++ticks <= LIMIT, "the crucible stopped making deepslate");
                crucible.tick();
                var out = drain(port);
                made += out.getOrDefault(Items.COBBLED_DEEPSLATE, 0);
                h.assertTrue(out.keySet().stream().allMatch(item -> item == Items.COBBLED_DEEPSLATE), "the crucible made " + out.keySet());
            }
            var extra = new LinkedHashMap<String, Object>();
            extra.put("work_per_deepslate", CrucibleCore.DEEPSLATE.workRequired());
            extra.put("deepslate_made", made);
            extra.put("ticks", ticks);
            extra.put("ticks_per_deepslate", (double) ticks / made);
            extra.put("crucible_su", crucible.calculateStressApplied() * RPM);
            report(h, "prewheel_crucible_deepslate", power, List.of(), extra);
        }).thenSucceed();
    }

    /** The seed route: a press over an unheated basin compacting two stone and one gravel into Cobbled Deepslate. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 300)
    public static void measurePressAndBasinDeepslateOnTheFirstWaterWheel(GameTestHelper h) {
        var level = h.getLevel();
        var basinAt = h.absolutePos(new BlockPos(3, 2, 4));
        var pressAt = basinAt.above(2);
        level.setBlockAndUpdate(basinAt, AllBlocks.BASIN.getDefaultState());
        level.setBlockAndUpdate(pressAt, AllBlocks.MECHANICAL_PRESS.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        var basin = (BasinBlockEntity) level.getBlockEntity(basinAt);
        // A player fills the basin, then the wheel starts the press, which is when Create picks the recipe.
        ItemHandlerHelper.insertItem(basin.getInputInventory(), new ItemStack(Items.STONE, 64), false);
        ItemHandlerHelper.insertItem(basin.getInputInventory(), new ItemStack(Items.GRAVEL, 32), false);
        var gauge = waterWheel(h);
        h.startSequence().thenWaitUntil(() -> settled(h, gauge, List.of(pressAt))).thenExecute(() -> {
            var power = settled(h, gauge, List.of(pressAt));
            var press = (MechanicalPressBlockEntity) level.getBlockEntity(pressAt);
            var in = basin.getInputInventory();
            var out = basin.getOutputInventory();
            int made = drain(out).getOrDefault(Items.COBBLED_DEEPSLATE, 0), goal = made + 32;
            long ticks = 0, first = -1, startMade = made;
            while (made < goal) {
                h.assertTrue(++ticks <= 200_000, "the press stopped compacting deepslate after " + (made - startMade));
                basin.tick();
                press.tick();
                var taken = drain(out);
                made += taken.getOrDefault(Items.COBBLED_DEEPSLATE, 0);
                h.assertTrue(taken.keySet().stream().allMatch(item -> item == Items.COBBLED_DEEPSLATE), "the press made " + taken.keySet());
                if (first < 0 && made > startMade) first = ticks;
                if (count(in, Items.STONE) < 16) ItemHandlerHelper.insertItem(in, new ItemStack(Items.STONE, 32), false);
                if (count(in, Items.GRAVEL) < 8) ItemHandlerHelper.insertItem(in, new ItemStack(Items.GRAVEL, 16), false);
            }
            var extra = new LinkedHashMap<String, Object>();
            extra.put("press_su", RPM * BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get()));
            extra.put("deepslate_made", made - startMade);
            extra.put("ticks", ticks);
            extra.put("ticks_to_first", first);
            extra.put("ticks_per_deepslate_after_first", (double) (ticks - first) / (made - startMade - 1));
            report(h, "prewheel_press_basin_deepslate", power, List.of(), extra);
        }).thenSucceed();
    }

    /** The whole powered line on one wheel: a Deepslate Core crucible feeding two Millstones, nothing else put in. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureACrucibleFeedingTwoMillstonesOnOneWaterWheel(GameTestHelper h) {
        var gauge = waterWheel(h);
        var mills = List.of(millstone(h, 3), millstone(h, 4));
        var at = crucible(h, 5);
        var machines = new ArrayList<>(mills);
        machines.add(at);
        h.startSequence().thenWaitUntil(() -> settled(h, gauge, machines)).thenExecute(() -> {
            var extra = experiment(h);
            var power = settled(h, gauge, machines);
            drain(((CobbleCrucibleEntity) h.getLevel().getBlockEntity(at)).itemPort(Direction.DOWN));
            var runs = new ArrayList<Run>();
            try {
                for (long seed : List.of(SEEDS[0], SEEDS[1], SEEDS[2], SEEDS[3])) runs.add(run(h, seed, mills, at));
            } finally {
                restoreRandom(h);
            }
            extra.put("millstones", 2);
            report(h, "prewheel_crucible_feeds_two_millstones", power, runs, extra);
        }).thenSucceed();
    }

    /** Four grit make quarry redstone, and Create's Rose Quartz takes it like any redstone dust. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 20)
    public static void quarryRedstoneMakesRoseQuartz(GameTestHelper h) {
        var level = h.getLevel();
        var manager = level.getRecipeManager();
        var grit = new ItemStack(grit());
        var dust = manager.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(2, 2, List.of(grit, grit, grit, grit)), level)
                .map(r -> r.value().assemble(CraftingInput.of(2, 2, List.of(grit, grit, grit, grit)), level.registryAccess()))
                .orElse(ItemStack.EMPTY);
        h.assertTrue(dust.is(Items.REDSTONE) && dust.getCount() == 1, "four grit did not make one redstone: " + dust);
        var grid = new ArrayList<ItemStack>(Collections.nCopies(8, dust.copy()));
        grid.add(new ItemStack(Items.QUARTZ));
        var input = CraftingInput.of(3, 3, grid);
        var rose = manager.getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(r -> r.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
        h.assertTrue(rose.is(AllItems.ROSE_QUARTZ.get()), "eight quarry redstone and a quartz did not make Rose Quartz: " + rose);
        h.succeed();
    }
}
