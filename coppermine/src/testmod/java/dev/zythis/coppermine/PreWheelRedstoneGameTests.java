package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.HorizontalAxisKineticBlock;
import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.content.kinetics.crafter.MechanicalCrafterBlock;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import net.createmod.catnip.math.Pointing;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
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
 * #432 measurements: how quickly first-water-wheel machines turn Cobbled Deepslate into Redstone Grit before the first
 * Crushing Wheels. The test server runs Normal, which has no such recipe, so the runs use a test copy
 * ({@code data/coppermine/recipe/test/millstone_deepslate_redstone_experiment.json}: one gravel and a 25% chance of
 * one grit, 250 ticks). The owner adopted 25% for Expert and Extreme, which ship the same recipe as
 * {@code milling/cobbled_deepslate}; WheelCommissionProfileGameTests keeps the two equal.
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
    static final long[] SEEDS = {432, 1432, 2432, 3432, 4432, 5432, 6432, 7432};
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
    static BlockPos millstone(GameTestHelper h, int x) {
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
        return settled(h, gauge, machines, RPM);
    }

    static Map<String, Object> settled(GameTestHelper h, BlockPos gauge, List<BlockPos> machines, int rpm) {
        var level = h.getLevel();
        var meter = HydraulicRigGameTests.meter(level, gauge);
        h.assertTrue(meter != null && Math.abs(meter.getSpeed()) == rpm && !meter.isOverStressed(),
                "the source is not turning the line at " + rpm + " RPM yet");
        for (var at : machines) {
            var machine = (KineticBlockEntity) level.getBlockEntity(at);
            h.assertTrue(machine != null && Math.abs(machine.getSpeed()) == rpm && !machine.isOverStressed(),
                    "waiting for " + at + " to turn at " + rpm + " RPM");
        }
        var power = new LinkedHashMap<String, Object>();
        power.put("rpm", rpm);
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
    static Map<Item, Integer> drain(IItemHandler inventory) {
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

    record Run(long seed, long ticksAfterRewards, long milledAfterRewards, long ticks, long milled,
                       int grit, long starvedMillTicks, long millTicks, long supplied) {
        Map<String, Object> json() {
            var out = new LinkedHashMap<String, Object>();
            out.put("seed", seed);
            out.put("ticks_to_" + (CRAFTER_DUST - REWARD_DUST) + "_dust", ticksAfterRewards);
            out.put("deepslate_to_" + (CRAFTER_DUST - REWARD_DUST) + "_dust", milledAfterRewards);
            out.put("ticks_to_" + CRAFTER_DUST + "_dust", ticks);
            out.put("deepslate_to_" + CRAFTER_DUST + "_dust", milled);
            out.put("grit", grit);
            out.put("millstone_idle_share", millTicks == 0 ? 0 : (double) starvedMillTicks / millTicks);
            out.put("deepslate_milled_per_minute", milled * 1200.0 / ticks);
            if (supplied > 0) out.put("crucible_deepslate_per_minute", supplied * 1200.0 / ticks);
            return out;
        }
    }

    /**
     * From idle Millstones to 56 dust of grit. Without crucibles each Millstone is kept stocked, as a hopper would.
     * With them, the Millstones share only what the crucibles have made. Afterwards the Millstones finish what they
     * hold, uncounted, so the next seed starts idle.
     */
    static Run run(GameTestHelper h, long seed, List<BlockPos> millAt, List<BlockPos> crucibleAt) {
        var level = h.getLevel();
        var grit = grit();
        var mills = millAt.stream().map(at -> (MillstoneBlockEntity) level.getBlockEntity(at)).toList();
        var ports = millAt.stream().map(at -> level.getCapability(Capabilities.ItemHandler.BLOCK, at, Direction.UP)).toList();
        var crucibles = crucibleAt.stream().map(at -> (CobbleCrucibleEntity) level.getBlockEntity(at)).toList();
        var cruciblePorts = crucibles.stream().map(c -> c.itemPort(Direction.DOWN)).toList();
        boolean stocked = crucibles.isEmpty();
        level.random.setSeed(seed);
        long ticks = 0, fed = 0, starved = 0, millTicks = 0, afterTicks = -1, afterMilled = -1, milled = 0, supplied = 0;
        int made = 0, stock = 0;
        if (stocked) for (var port : ports) if (insertOne(port, Items.COBBLED_DEEPSLATE)) fed++;
        while (made < GOAL) {
            h.assertTrue(++ticks <= LIMIT, "no " + GOAL + " grit after " + LIMIT + " ticks");
            for (int i = 0; i < crucibles.size(); i++) {
                crucibles.get(i).tick();
                var out = drain(cruciblePorts.get(i));
                int now = out.getOrDefault(Items.COBBLED_DEEPSLATE, 0);
                stock += now;
                supplied += now;
                h.assertTrue(out.keySet().stream().allMatch(item -> item == Items.COBBLED_DEEPSLATE), "a crucible made " + out.keySet());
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
                    if (stocked) {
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
        return new Run(seed, afterTicks, afterMilled, ticks, milled, made, starved, millTicks, supplied);
    }

    private static void report(GameTestHelper h, String scenario, Map<String, Object> power, List<Run> runs, Map<String, Object> extra) {
        var report = new LinkedHashMap<String, Object>();
        report.put("scenario", scenario);
        report.put("issue", 432);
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

    static void restoreRandom(GameTestHelper h) {
        h.getLevel().random.setSeed(RandomSource.create().nextLong());
    }

    /** The test recipe is the one Create picks for Cobbled Deepslate, with exactly the yields under test. */
    static Map<String, Object> experiment(GameTestHelper h) {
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
        about.put("grit_chance", recipe.getRollableResults().get(1).getChance());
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
                for (long seed : SEEDS) runs.add(run(h, seed, mills, List.of()));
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

    private record PressRig(BasinBlockEntity basin, MechanicalPressBlockEntity press) {
        void tick() {
            basin.tick();
            press.tick();
        }
    }

    /** A basin at x and a press two above it, turning on the shaft line from the west. */
    private static BlockPos pressOverBasin(GameTestHelper h, int x) {
        var level = h.getLevel();
        var basinAt = h.absolutePos(new BlockPos(x, 2, 4));
        level.setBlockAndUpdate(basinAt, AllBlocks.BASIN.getDefaultState());
        level.setBlockAndUpdate(basinAt.above(2), AllBlocks.MECHANICAL_PRESS.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        return basinAt;
    }

    private static PressRig pressRig(GameTestHelper h, BlockPos basinAt) {
        var level = h.getLevel();
        return new PressRig((BasinBlockEntity) level.getBlockEntity(basinAt), (MechanicalPressBlockEntity) level.getBlockEntity(basinAt.above(2)));
    }

    /**
     * The seed route: a press over an unheated basin compacting two stone and one gravel into Cobbled Deepslate.
     * One basin gets a bulk load, as a hopper or a player's stack would leave it. Create's press picks the recipe
     * with the most ingredient entries it can complete, so four stone pack into stone bricks first. The other basin
     * gets exactly two stone and a gravel whenever it is empty, which is the rate a metered feed could reach.
     */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 300)
    public static void measurePressAndBasinDeepslateOnTheFirstWaterWheel(GameTestHelper h) {
        var bulkAt = pressOverBasin(h, 3);
        var meteredAt = pressOverBasin(h, 4);
        var bulkBasin = (BasinBlockEntity) h.getLevel().getBlockEntity(bulkAt);
        var meteredBasin = (BasinBlockEntity) h.getLevel().getBlockEntity(meteredAt);
        // Both basins are filled before the wheel turns: Create picks a recipe when the press gains speed.
        ItemHandlerHelper.insertItem(bulkBasin.getInputInventory(), new ItemStack(Items.STONE, 8), false);
        ItemHandlerHelper.insertItem(bulkBasin.getInputInventory(), new ItemStack(Items.GRAVEL, 4), false);
        ItemHandlerHelper.insertItem(meteredBasin.getInputInventory(), new ItemStack(Items.STONE, 2), false);
        ItemHandlerHelper.insertItem(meteredBasin.getInputInventory(), new ItemStack(Items.GRAVEL, 1), false);
        var gauge = waterWheel(h);
        var presses = List.of(bulkAt.above(2), meteredAt.above(2));
        h.startSequence().thenWaitUntil(() -> settled(h, gauge, presses)).thenExecute(() -> {
            var power = settled(h, gauge, presses);
            var bulk = pressRig(h, bulkAt);
            var metered = pressRig(h, meteredAt);
            var in = metered.basin().getInputInventory();
            var out = metered.basin().getOutputInventory();
            int made = 0, goal = 32;
            long ticks = 0, loads = 1;
            var firstTicks = new ArrayList<Long>();
            while (made < goal) {
                h.assertTrue(++ticks <= 200_000, "the metered press stopped compacting deepslate after " + made);
                bulk.tick();
                metered.tick();
                var taken = drain(out);
                h.assertTrue(taken.keySet().stream().allMatch(item -> item == Items.COBBLED_DEEPSLATE), "the metered press made " + taken.keySet());
                int now = taken.getOrDefault(Items.COBBLED_DEEPSLATE, 0);
                for (int i = 0; i < now; i++) firstTicks.add(ticks);
                made += now;
                if (count(in, Items.STONE) == 0 && count(in, Items.GRAVEL) == 0 && made < goal) {
                    ItemHandlerHelper.insertItem(in, new ItemStack(Items.STONE, 2), false);
                    ItemHandlerHelper.insertItem(in, new ItemStack(Items.GRAVEL, 1), false);
                    loads++;
                }
            }
            h.assertTrue(loads == goal, "the metered basin took " + loads + " loads for " + goal + " deepslate");
            var bulkMade = drain(bulk.basin().getOutputInventory());
            var bulkLeft = new LinkedHashMap<String, Integer>();
            for (var item : List.of(Items.STONE, Items.GRAVEL)) bulkLeft.put(BuiltInRegistries.ITEM.getKey(item).toString(), count(bulk.basin().getInputInventory(), item));
            var bulkOut = new LinkedHashMap<String, Integer>();
            bulkMade.forEach((item, n) -> bulkOut.put(BuiltInRegistries.ITEM.getKey(item).toString(), n));
            var extra = new LinkedHashMap<String, Object>();
            extra.put("press_su", RPM * BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get()));
            extra.put("metered_deepslate", made);
            extra.put("metered_ticks", ticks);
            extra.put("metered_ticks_per_deepslate", (double) (firstTicks.getLast() - firstTicks.getFirst()) / (made - 1));
            extra.put("bulk_load", Map.of("minecraft:stone", 8, "minecraft:gravel", 4));
            extra.put("bulk_made_in_same_ticks", bulkOut);
            extra.put("bulk_left", bulkLeft);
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
                for (long seed : List.of(SEEDS[0], SEEDS[1], SEEDS[2], SEEDS[3])) runs.add(run(h, seed, mills, List.of(at)));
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

    // ---------------- after the dust: Crushing Wheels at first-wheel speed ----------------

    /** Every grit, gravel and bone meal around a crushing rig: in the barrel, the hopper under it, and loose items. */
    private static Map<Item, Integer> crushed(GameTestHelper h, BlockPos mid, Container barrel, Container hopper) {
        var found = new LinkedHashMap<Item, Integer>();
        for (var box : List.of(barrel, hopper))
            for (int slot = 0; slot < box.getContainerSize(); slot++)
                if (!box.getItem(slot).isEmpty()) found.merge(box.getItem(slot).getItem(), box.getItem(slot).getCount(), Integer::sum);
        for (var loose : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(mid.below(3)).expandTowards(0, 5, 0).inflate(2)))
            found.merge(loose.getItem().getItem(), loose.getItem().getCount(), Integer::sum);
        return found;
    }

    /** A native pair of Crushing Wheels either side of {@code mid}, turning inward at 8 RPM, over a hopper and barrel. */
    private static void crushingPair(GameTestHelper h, BlockPos mid) {
        crushingPair(h, mid, RPM);
    }

    private static void crushingPair(GameTestHelper h, BlockPos mid, int rpm) {
        var level = h.getLevel();
        var wheel = AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        level.setBlockAndUpdate(mid.west(), wheel);
        level.setBlockAndUpdate(mid.east(), wheel);
        OreAssayMachineGameTests.motor(level, mid.west().south(), Direction.NORTH).generatedSpeed.setValue(rpm);
        OreAssayMachineGameTests.motor(level, mid.east().north(), Direction.SOUTH).generatedSpeed.setValue(rpm);
        level.setBlockAndUpdate(mid.below(2), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(mid.below(), Blocks.HOPPER.defaultBlockState());
        level.setBlockAndUpdate(mid.above(), Blocks.HOPPER.defaultBlockState());
    }

    private static void pairTurning(GameTestHelper h, BlockPos mid) {
        pairTurning(h, mid, RPM);
    }

    private static void pairTurning(GameTestHelper h, BlockPos mid, int rpm) {
        var level = h.getLevel();
        var controller = level.getBlockState(mid);
        h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(controller) && controller.getValue(CrushingWheelControllerBlock.VALID)
                && controller.getValue(CrushingWheelControllerBlock.FACING) == Direction.DOWN, "waiting for an opposed pair");
        for (var side : List.of(mid.west(), mid.east()))
            h.assertTrue(Math.abs(((KineticBlockEntity) level.getBlockEntity(side)).getSpeed()) == rpm, "waiting for the pair to turn at " + rpm + " RPM");
    }

    /**
     * The post-wheel comparison. A hopper feeds 208 Cobbled Deepslate into a native pair turning at 8 RPM, the speed of
     * a first water wheel. This runs on ordinary ticks, because the pair drops its products as items. The shipped
     * crushing recipe pays one grit, a 20% chance of another, a gravel and a 25% chance of bone meal.
     */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 9000)
    public static void measureHopperFedCrushingWheelsAtFirstWheelSpeed(GameTestHelper h) {
        crush(h, RPM, 0, "postwheel_crushing_pair_hopper_fed");
    }

    /**
     * 208 Cobbled Deepslate through a native pair at {@code rpm}. With {@code batch} 0, a hopper above the pair feeds it
     * at a hopper's pace, one item every eight ticks at best. Otherwise the test offers {@code batch} deepslate straight
     * to the pair each time it is empty: one at a time shows the wheels' own pace without a feed limit, and a stack shows
     * whether speed helps a bulk load.
     */
    private static void crush(GameTestHelper h, int rpm, int batch, String scenario) {
        crush(h, rpm, batch, 208, scenario);
    }

    /** {@code load} below 208 measures only the rate: it is too little deepslate for 56 dust. */
    private static void crush(GameTestHelper h, int rpm, int batch, int load, String scenario) {
        boolean hopper = batch == 0;
        var level = h.getLevel();
        var mid = h.absolutePos(new BlockPos(3, 4, 3));
        crushingPair(h, mid, rpm);
        var feed = (Container) level.getBlockEntity(mid.above());
        var barrel = (Container) level.getBlockEntity(mid.below(2));
        var under = (Container) level.getBlockEntity(mid.below());
        long[] at = {0, -1, -1, -1, -1, 0, 0};
        h.startSequence().thenWaitUntil(() -> pairTurning(h, mid, rpm)).thenExecute(() -> {
            if (hopper) for (int slot = 0; slot * 64 < load; slot++) feed.setItem(slot, new ItemStack(Items.COBBLED_DEEPSLATE, Math.min(64, load - slot * 64)));
            at[0] = h.getTick();
        }).thenWaitUntil(() -> {
            if (!hopper && at[5] < load && ((CrushingWheelControllerBlockEntity) level.getBlockEntity(mid)).inventory.isEmpty()) {
                var port = level.getCapability(Capabilities.ItemHandler.BLOCK, mid, Direction.UP);
                int offer = (int) Math.min(batch, load - at[5]);
                int taken = port == null ? 0 : offer - ItemHandlerHelper.insertItem(port, new ItemStack(Items.COBBLED_DEEPSLATE, offer), false).getCount();
                h.assertTrue(taken > 0, "the empty pair refused deepslate");
                at[5] += taken;
                at[6] = Math.max(at[6], taken);
            }
            var made = crushed(h, mid, barrel, under);
            int grit = made.getOrDefault(grit(), 0), gravel = made.getOrDefault(Items.GRAVEL, 0);
            if (at[1] < 0 && grit >= AFTER_REWARDS) { at[1] = h.getTick() - at[0]; at[2] = gravel; }
            if (at[3] < 0 && grit >= GOAL) { at[3] = h.getTick() - at[0]; at[4] = gravel; }
            h.assertTrue(gravel == load && (hopper ? feed.isEmpty() : at[5] == load), "crushed " + gravel + " of " + load);
        }).thenExecute(() -> {
            var made = crushed(h, mid, barrel, under);
            long ticks = h.getTick() - at[0];
            h.assertTrue(made.keySet().stream().allMatch(item -> item == grit() || item == Items.GRAVEL || item == Items.BONE_MEAL),
                    "the pair made " + made.keySet());
            h.assertTrue(at[3] > 0 || load < 208, load + " deepslate gave only " + made.getOrDefault(grit(), 0) + " grit");
            var power = new LinkedHashMap<String, Object>();
            power.put("rpm", rpm);
            power.put("driven_by", "creative motors at " + rpm + " RPM");
            double su = 0;
            for (var side : List.of(mid.west(), mid.east())) su += ((KineticBlockEntity) level.getBlockEntity(side)).calculateStressApplied() * rpm;
            power.put("load_su", su);
            power.put("small_water_wheel_su", RPM * BlockStressValues.getCapacity(AllBlocks.WATER_WHEEL.get()));
            var extra = new LinkedHashMap<String, Object>();
            extra.put("feed", hopper ? "one hopper above the pair" : batch + " deepslate offered each time the pair is empty");
            if (!hopper) extra.put("most_taken_at_once", at[6]);
            extra.put("recipe", "coppermine:crushing/cobbled_deepslate: one grit and a 20% chance of another");
            extra.put("deepslate_loaded", load);
            extra.put("grit", made.getOrDefault(grit(), 0));
            extra.put("bone_meal", made.getOrDefault(Items.BONE_MEAL, 0));
            extra.put("ticks_for_all", ticks);
            extra.put("ticks_per_deepslate", (double) ticks / load);
            extra.put("ticks_to_" + (CRAFTER_DUST - REWARD_DUST) + "_dust", at[1]);
            extra.put("deepslate_to_" + (CRAFTER_DUST - REWARD_DUST) + "_dust", at[2]);
            extra.put("ticks_to_" + CRAFTER_DUST + "_dust", at[3]);
            extra.put("deepslate_to_" + CRAFTER_DUST + "_dust", at[4]);
            report(h, scenario, power, List.of(), extra);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureHopperFedCrushingWheelsAt16Rpm(GameTestHelper h) { crush(h, 16, 0, "postwheel_crushing_pair_16rpm_hopper_fed"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureHopperFedCrushingWheelsAt32Rpm(GameTestHelper h) { crush(h, 32, 0, "postwheel_crushing_pair_32rpm_hopper_fed"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureHopperFedCrushingWheelsAt64Rpm(GameTestHelper h) { crush(h, 64, 0, "postwheel_crushing_pair_64rpm_hopper_fed"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureHopperFedCrushingWheelsAt128Rpm(GameTestHelper h) { crush(h, 128, 0, "postwheel_crushing_pair_128rpm_hopper_fed"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureHopperFedCrushingWheelsAt256Rpm(GameTestHelper h) { crush(h, 256, 0, "postwheel_crushing_pair_256rpm_hopper_fed"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 9000)
    public static void measureUnthrottledCrushingWheelsAt8Rpm(GameTestHelper h) { crush(h, 8, 1, "postwheel_crushing_pair_8rpm_unthrottled"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 6000)
    public static void measureUnthrottledCrushingWheelsAt16Rpm(GameTestHelper h) { crush(h, 16, 1, "postwheel_crushing_pair_16rpm_unthrottled"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureUnthrottledCrushingWheelsAt32Rpm(GameTestHelper h) { crush(h, 32, 1, "postwheel_crushing_pair_32rpm_unthrottled"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureUnthrottledCrushingWheelsAt64Rpm(GameTestHelper h) { crush(h, 64, 1, "postwheel_crushing_pair_64rpm_unthrottled"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureUnthrottledCrushingWheelsAt128Rpm(GameTestHelper h) { crush(h, 128, 1, "postwheel_crushing_pair_128rpm_unthrottled"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 4000)
    public static void measureUnthrottledCrushingWheelsAt256Rpm(GameTestHelper h) { crush(h, 256, 1, "postwheel_crushing_pair_256rpm_unthrottled"); }

    /** A stack crushes slowly at 8 RPM (about 60 ticks a deepslate), so this one measures the rate on four stacks. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 9000)
    public static void measureStackFedCrushingWheelsAt8Rpm(GameTestHelper h) { crush(h, 8, 16, 64, "postwheel_crushing_pair_8rpm_stack_fed"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 6000)
    public static void measureStackFedCrushingWheelsAt64Rpm(GameTestHelper h) { crush(h, 64, 16, "postwheel_crushing_pair_64rpm_stack_fed"); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 6000)
    public static void measureStackFedCrushingWheelsAt256Rpm(GameTestHelper h) { crush(h, 256, 16, "postwheel_crushing_pair_256rpm_stack_fed"); }

    // ---------------- geared production: two Millstones and Deepslate Core crucibles from 8 to 256 RPM ----------------

    /** A sealed Industrial Heavy Water Mill at (1,4,4) geared to {@code rpm}, turning a stressometer at (2,4,4). */
    private static BlockPos industrialMill(GameTestHelper h, int rpm) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(1, 4, 4));
        level.setBlockAndUpdate(at, WaterMillContent.INDUSTRIAL_HEAVY.get().defaultBlockState()
                .setValue(HorizontalAxisKineticBlock.HORIZONTAL_AXIS, Direction.Axis.X));
        var mill = (CompactWaterMillEntity) level.getBlockEntity(at);
        h.assertTrue(mill != null && mill.setSelectedRpm(rpm), "the Industrial Heavy Water Mill cannot be geared to " + rpm + " RPM");
        HydraulicRigGameTests.gauge(level, at.east());
        return at.east();
    }

    /**
     * Up to four Deepslate Core crucibles past the Millstones. A gearbox at (5,4,4) turns two on the line, at x = 6
     * and 7, and two on a branch either side of it, at z = 3 and 5. The first ones listed are used first.
     */
    static List<BlockPos> crucibleBank(GameTestHelper h, int count) {
        var level = h.getLevel();
        level.setBlockAndUpdate(h.absolutePos(new BlockPos(5, 4, 4)), AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        var spots = List.of(Map.entry(new BlockPos(6, 4, 4), Direction.NORTH), Map.entry(new BlockPos(5, 4, 3), Direction.EAST),
                Map.entry(new BlockPos(5, 4, 5), Direction.EAST), Map.entry(new BlockPos(7, 4, 4), Direction.NORTH));
        var placed = new ArrayList<BlockPos>();
        for (var spot : spots.subList(0, count)) {
            var at = h.absolutePos(spot.getKey());
            level.setBlockAndUpdate(at, FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState()
                    .setValue(CobbleCrucibleBlock.FACING, spot.getValue()).setValue(CobbleCrucibleBlock.CORE, CrucibleCore.DEEPSLATE));
            placed.add(at);
        }
        return placed;
    }

    private static double impact(GameTestHelper h, BlockPos at) {
        return ((KineticBlockEntity) h.getLevel().getBlockEntity(at)).calculateStressApplied();
    }

    /** One configuration of the line: four comparable seeds, with the stress of the machines it actually uses. */
    private static void configuration(GameTestHelper h, String scenario, Map<String, Object> power, Map<String, Object> about,
                                      List<BlockPos> mills, List<BlockPos> crucibles, Map<BlockPos, Integer> rpm) {
        var runs = new ArrayList<Run>();
        for (int i = 0; i < 4; i++) runs.add(run(h, SEEDS[i], mills, crucibles));
        var used = new LinkedHashMap<String, Object>(power);
        double su = 0;
        for (var at : mills) su += impact(h, at) * rpm.get(at);
        for (var at : crucibles) su += impact(h, at) * rpm.get(at);
        used.put("machines_in_use_su", su);
        var extra = new LinkedHashMap<String, Object>(about);
        extra.put("millstones", mills.size());
        extra.put("crucibles", crucibles.size());
        extra.put("feed", crucibles.isEmpty() ? "each Millstone kept stocked" : "only what the crucibles make");
        report(h, scenario, used, runs, extra);
    }

    /**
     * Two Millstones on one shaft line at {@code rpm} with {@code placed} crucibles beside them. The Millstones are kept
     * stocked first if {@code stocked}, then fed by each number of crucibles in {@code counts}. {@code industrial} drives
     * the line from an Industrial Heavy Water Mill, otherwise from the first small water wheel.
     */
    private static void geared(GameTestHelper h, int rpm, boolean industrial, int placed, List<Integer> counts, boolean stocked) {
        var gauge = industrial ? industrialMill(h, rpm) : waterWheel(h);
        var mills = List.of(millstone(h, 3), millstone(h, 4));
        var crucibles = crucibleBank(h, placed);
        var machines = new ArrayList<>(mills);
        machines.addAll(crucibles);
        h.startSequence().thenWaitUntil(() -> settled(h, gauge, machines, rpm)).thenExecute(() -> {
            var about = experiment(h);
            var power = settled(h, gauge, machines, rpm);
            power.put("source", industrial ? "Industrial Heavy Water Mill geared to " + rpm + " RPM" : "one small water wheel");
            var speeds = new LinkedHashMap<BlockPos, Integer>();
            machines.forEach(at -> speeds.put(at, rpm));
            for (var at : crucibles) drain(((CobbleCrucibleEntity) h.getLevel().getBlockEntity(at)).itemPort(Direction.DOWN));
            String line = "prewheel_two_millstones_" + rpm + "rpm";
            try {
                if (stocked) configuration(h, line + "_stocked", power, about, mills, List.of(), speeds);
                for (int count : counts)
                    configuration(h, line + "_" + count + (count == 1 ? "_crucible" : "_crucibles"), power, about, mills, crucibles.subList(0, count), speeds);
            } finally {
                restoreRandom(h);
            }
        }).thenSucceed();
    }

    /** The first water wheel can carry four crucibles and two Millstones: 192 SU of its 256. */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureTwoMillstonesWithTwoToFourCruciblesOnTheFirstWaterWheel(GameTestHelper h) {
        geared(h, RPM, false, 4, List.of(2, 3, 4), false);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureTwoMillstonesAndCruciblesAt16Rpm(GameTestHelper h) { geared(h, 16, true, 2, List.of(1, 2), true); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureTwoMillstonesAndCruciblesAt32Rpm(GameTestHelper h) { geared(h, 32, true, 2, List.of(1, 2), true); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureTwoMillstonesAndCruciblesAt64Rpm(GameTestHelper h) { geared(h, 64, true, 2, List.of(1, 2), true); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureTwoMillstonesAndCruciblesAt128Rpm(GameTestHelper h) { geared(h, 128, true, 2, List.of(1, 2), true); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureTwoMillstonesAndCruciblesAt256Rpm(GameTestHelper h) { geared(h, 256, true, 2, List.of(1, 2), true); }

    private static void cog(net.minecraft.server.level.ServerLevel level, BlockPos at, boolean large) {
        level.setBlockAndUpdate(at, (large ? AllBlocks.LARGE_COGWHEEL : AllBlocks.COGWHEEL).getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.X));
    }

    /**
     * The owner's prediction to check: one crucible geared up to 32 RPM by two large-to-small cog stages feeds two
     * Millstones at 8 RPM, all on the first small water wheel (192 SU of its 256 before any transport).
     */
    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 200)
    public static void measureACrucibleGearedTo32RpmFeedingTwoMillstonesOnTheFirstWaterWheel(GameTestHelper h) {
        var level = h.getLevel();
        var gauge = waterWheel(h);
        var mills = List.of(millstone(h, 3), millstone(h, 4));
        var a = h.absolutePos(new BlockPos(5, 4, 4));
        var b = a.below().south();
        var c = b.east();
        var d = c.below().north();
        var at = d.east();
        cog(level, a, true);
        cog(level, b, false);
        cog(level, c, true);
        cog(level, d, false);
        level.setBlockAndUpdate(at, FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState()
                .setValue(CobbleCrucibleBlock.FACING, Direction.NORTH).setValue(CobbleCrucibleBlock.CORE, CrucibleCore.DEEPSLATE));
        int geared = 4 * RPM;
        h.startSequence().thenWaitUntil(() -> {
            settled(h, gauge, mills);
            var crucible = (KineticBlockEntity) level.getBlockEntity(at);
            h.assertTrue(Math.abs(crucible.getSpeed()) == geared && !crucible.isOverStressed(),
                    "waiting for the crucible to turn at " + geared + " RPM");
        }).thenExecute(() -> {
            var about = experiment(h);
            var power = settled(h, gauge, mills);
            power.put("source", "one small water wheel; the crucible geared up through two large-to-small cog stages");
            power.put("crucible_rpm", geared);
            drain(((CobbleCrucibleEntity) level.getBlockEntity(at)).itemPort(Direction.DOWN));
            var speeds = new LinkedHashMap<BlockPos, Integer>();
            mills.forEach(m -> speeds.put(m, RPM));
            speeds.put(at, geared);
            try {
                configuration(h, "prewheel_geared_crucible_32rpm_two_millstones_8rpm", power, about, mills, List.of(at), speeds);
            } finally {
                restoreRandom(h);
            }
        }).thenSucceed();
    }

    // ---------------- seven tubes, 21 crafters, a working pair ----------------

    private static ItemStack craft(GameTestHelper h, int width, int height, List<ItemStack> grid, Item expected) {
        var level = h.getLevel();
        var input = CraftingInput.of(width, height, grid);
        var made = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
                .map(r -> r.value().assemble(input, level.registryAccess())).orElse(ItemStack.EMPTY);
        h.assertTrue(made.is(expected), "expected " + expected + " from " + grid + ", got " + made);
        return made;
    }

    private static ProcessingRecipe<?, ?> processing(GameTestHelper h, String id, Item input, Item output) {
        var holder = h.getLevel().getRecipeManager().byKey(ResourceLocation.parse(id)).orElse(null);
        h.assertTrue(holder != null && holder.value() instanceof ProcessingRecipe<?, ?>, "missing " + id);
        var recipe = (ProcessingRecipe<?, ?>) holder.value();
        h.assertTrue(recipe.getIngredients().getFirst().test(new ItemStack(input))
                && recipe.getRollableResults().getFirst().getStack().is(output), id + " no longer turns " + input + " into " + output);
        return recipe;
    }

    /**
     * Seven Electron Tubes from nothing but 224 Redstone Grit, 14 sand, paper and 7 iron ingots, all through the live
     * recipes: four grit make quarry redstone, a Fiber Mesh sifts sand into quartz chips, eight redstone and a quartz
     * make Rose Quartz, one sheet of sandpaper polishes all seven, and a press makes the iron sheets.
     */
    private static List<ItemStack> sevenTubes(GameTestHelper h) {
        var level = h.getLevel();
        var grit = new ItemStack(grit());
        var dust = new ArrayList<ItemStack>();
        for (int i = 0; i < CRAFTER_DUST; i++) dust.add(craft(h, 2, 2, Collections.nCopies(GRIT_PER_DUST, grit), Items.REDSTONE));
        var chipItem = BuiltInRegistries.ITEM.get(Copperline.id("quartz_chips"));
        var sift = (SiftingRecipe) level.getRecipeManager().byKey(Copperline.id("sifting/fiber_mesh_from_sand")).orElseThrow().value();
        int chips = 0;
        for (int i = 0; i < 14; i++) for (var stack : sift.roll(level.random)) if (stack.is(chipItem)) chips += stack.getCount();
        h.assertTrue(chips == 28, "14 sand gave " + chips + " quartz chips");
        var quartz = new ArrayList<ItemStack>();
        for (int i = 0; i < 7; i++) quartz.add(craft(h, 2, 2, Collections.nCopies(4, new ItemStack(chipItem)), Items.QUARTZ));
        var paper = craft(h, 2, 1, List.of(new ItemStack(Items.PAPER), new ItemStack(Items.SAND)), AllItems.SAND_PAPER.get());
        h.assertTrue(paper.getMaxDamage() >= 7, "one sandpaper no longer polishes seven Rose Quartz: " + paper.getMaxDamage());
        var polish = processing(h, "create:sandpaper_polishing/rose_quartz", AllItems.ROSE_QUARTZ.get(), AllItems.POLISHED_ROSE_QUARTZ.get());
        var press = processing(h, "create:pressing/iron_ingot", Items.IRON_INGOT, AllItems.IRON_SHEET.get());
        var tubes = new ArrayList<ItemStack>();
        for (int i = 0; i < 7; i++) {
            var grid = new ArrayList<ItemStack>();
            for (int d = 0; d < 8; d++) grid.add(dust.removeLast());
            grid.add(quartz.removeLast());
            var rose = craft(h, 3, 3, grid, AllItems.ROSE_QUARTZ.get());
            h.assertTrue(polish.getIngredients().getFirst().test(rose), "sandpaper refused quarry-made Rose Quartz");
            var polished = polish.getRollableResults().getFirst().getStack().copy();
            var sheet = press.getRollableResults().getFirst().getStack().copy();
            tubes.add(craft(h, 1, 2, List.of(polished, sheet), AllItems.ELECTRON_TUBE.get()));
        }
        h.assertTrue(dust.isEmpty() && quartz.isEmpty() && tubes.size() == 7, "the 56 dust did not make exactly seven tubes");
        return tubes;
    }

    private static CraftingRecipe crafterRecipe(GameTestHelper h, IndustrialProfile profile) throws java.io.IOException {
        var level = h.getLevel();
        var file = Copperline.id("industrial_profiles/" + profile.id() + "/create/crafting/kinetics/mechanical_crafter.json");
        var resource = level.getServer().getResourceManager().getResource(file).orElse(null);
        h.assertTrue(resource != null, "no " + profile.id() + " Mechanical Crafter recipe");
        try (var reader = resource.openAsReader()) {
            var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            return (CraftingRecipe) Recipe.CODEC.parse(ops, JsonParser.parseReader(reader)).getOrThrow();
        }
    }

    /** Which way each crafter of the wheel grid hands its item on, so every path ends at the bottom-middle crafter. */
    private static Direction handOff(int x, int y) {
        if (y == 0) return x == 1 ? Direction.EAST : x == 3 ? Direction.WEST : Direction.DOWN;
        if (y == 1 && x == 0) return Direction.EAST;
        if (y == 1 && x == 4) return Direction.WEST;
        return Direction.DOWN;
    }

    private static boolean corner(int x, int y) {
        return (x == 0 || x == 4) && (y == 0 || y == 4);
    }

    private static BlockState crafter(GameTestHelper h, Direction target) {
        for (var pointing : Pointing.values()) {
            var state = AllBlocks.MECHANICAL_CRAFTER.getDefaultState()
                    .setValue(HorizontalKineticBlock.HORIZONTAL_FACING, Direction.NORTH).setValue(MechanicalCrafterBlock.POINTING, pointing);
            if (MechanicalCrafterBlock.getTargetDirection(state) == target) return state;
        }
        throw new net.minecraft.gametest.framework.GameTestAssertException("no crafter pointing reaches " + target);
    }

    /**
     * #432's end-to-end check for the hard profiles. The seven tubes come from 224 grit. The profile's own crafter recipe
     * turns them into 21 Mechanical Crafters, which stand as the 5 x 5 wheel grid without corners and are driven
     * through a corner cog by small water wheels. The grid crafts a pair of Crushing Wheels, and the pair then crushes
     * Cobbled Deepslate into grit. Brass Casings, crafting tables, bushings and frames are supplied: their recipes are
     * priced in docs/audits/industrial-costs.md.
     */
    private static void tubesToCraftersToAPair(GameTestHelper h, IndustrialProfile profile) throws java.io.IOException {
        var level = h.getLevel();
        var tubes = sevenTubes(h);
        var recipe = crafterRecipe(h, profile);
        var frame = BuiltInRegistries.ITEM.get(Copperline.id("pressure_frame"));
        var bushing = BuiltInRegistries.ITEM.get(Copperline.id("mill_bushing"));
        var casing = AllBlocks.BRASS_CASING.asItem();
        int crafters = 0;
        var spent = new LinkedHashMap<String, Integer>();
        for (var tube : tubes) {
            var none = ItemStack.EMPTY;
            var top = profile == IndustrialProfile.EXTREME ? new ItemStack(frame) : none;
            var grid = List.of(top, tube, top, new ItemStack(bushing), new ItemStack(casing), new ItemStack(bushing),
                    none, new ItemStack(Items.CRAFTING_TABLE), none);
            var input = CraftingInput.of(3, 3, grid);
            h.assertTrue(recipe.matches(input, level), "the " + profile.id() + " crafter recipe refused " + grid);
            var made = recipe.assemble(input, level.registryAccess());
            h.assertTrue(made.is(AllBlocks.MECHANICAL_CRAFTER.asItem()), "the " + profile.id() + " recipe made " + made);
            crafters += made.getCount();
            for (var stack : grid) if (!stack.isEmpty()) spent.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(), 1, Integer::sum);
        }
        h.assertTrue(crafters == 21, "seven tubes made " + crafters + " crafters on " + profile.id());
        final int grid = crafters;

        var wheelRecipe = level.getRecipeManager().byKey(ResourceLocation.parse("create:mechanical_crafting/crushing_wheel")).orElseThrow().value();
        var pattern = (ShapedRecipe) wheelRecipe;
        h.assertTrue(pattern.getWidth() == 5 && pattern.getHeight() == 5, "the wheel recipe is no longer 5 x 5");
        var origin = h.absolutePos(new BlockPos(2, 3, 3));
        var cells = new LinkedHashMap<BlockPos, ItemStack>();
        var choices = List.of(AllItems.ANDESITE_ALLOY.get(), Items.OAK_PLANKS, Items.STONE);
        for (int y = 0; y < 5; y++) for (int x = 0; x < 5; x++) {
            var ingredient = pattern.getIngredients().get((4 - y) * 5 + x);
            h.assertTrue(ingredient.isEmpty() == corner(x, y), "the wheel recipe's empty cells are no longer its corners");
            if (corner(x, y)) continue;
            var item = choices.stream().filter(c -> ingredient.test(new ItemStack(c))).findFirst().orElse(null);
            h.assertTrue(item != null, "no alloy, planks or stone fits wheel cell " + x + "," + y);
            var at = origin.east(x).above(y);
            level.setBlockAndUpdate(at, crafter(h, handOff(x, y)));
            cells.put(at, new ItemStack(item));
        }
        h.assertTrue(cells.size() == grid, "the grid needs " + cells.size() + " crafters, not " + grid);
        // The bottom-middle crafter hands the pair down into a barrel. A cog in the empty corner turns the grid.
        level.setBlockAndUpdate(origin.east(2).below(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(origin, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        level.setBlockAndUpdate(origin.south(), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        var gauge = origin.south(2);
        level.setBlockAndUpdate(gauge, AllBlocks.STRESSOMETER.getDefaultState().setValue(BlockStateProperties.FACING, Direction.UP)
                .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, false));
        HydraulicRigGameTests.flume(level, origin.west().below().south(4), Direction.EAST, 2, 4);
        var wheels = List.of(origin.south(3), origin.south(4));
        var axisZ = AllBlocks.WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.FACING, Direction.SOUTH);
        level.setBlockAndUpdate(wheels.getFirst(), axisZ);

        var barrel = origin.east(2).below();
        var mid = h.absolutePos(new BlockPos(4, 4, 1));
        double impact = BlockStressValues.getImpact(AllBlocks.MECHANICAL_CRAFTER.get());
        double load = grid * impact * RPM, oneWheel = RPM * BlockStressValues.getCapacity(AllBlocks.WATER_WHEEL.get());
        var report = new LinkedHashMap<String, Object>();
        long[] at = {0, 0};
        h.startSequence().thenWaitUntil(() -> {
            var meter = HydraulicRigGameTests.meter(level, gauge);
            h.assertTrue(meter.getNetworkCapacity() == oneWheel && meter.getNetworkStress() == load, "waiting for one wheel to read the grid");
        }).thenIdle(20).thenExecute(() -> {
            report.put("one_wheel_su", oneWheel);
            report.put("one_wheel_overstressed", HydraulicRigGameTests.meter(level, gauge).isOverStressed());
            h.assertTrue(HydraulicRigGameTests.meter(level, gauge).isOverStressed() == (load > oneWheel), "the gauge disagrees with Create's stress values");
            level.setBlockAndUpdate(wheels.getLast(), axisZ);
        }).thenWaitUntil(() -> settled(h, gauge, new ArrayList<>(cells.keySet()))).thenExecute(() -> {
            var power = settled(h, gauge, new ArrayList<>(cells.keySet()));
            report.put("power", power);
            cells.forEach((pos, item) -> {
                var slot = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.NORTH);
                h.assertTrue(slot != null && ItemHandlerHelper.insertItem(slot, item.copy(), false).isEmpty(), "crafter at " + pos + " refused " + item);
            });
            at[0] = h.getTick();
        }).thenWaitUntil(() -> {
            var box = level.getCapability(Capabilities.ItemHandler.BLOCK, barrel, Direction.UP);
            h.assertTrue(count(box, AllBlocks.CRUSHING_WHEEL.asItem()) == 2, "waiting for the grid to hand down a pair");
        }).thenExecute(() -> {
            at[1] = h.getTick() - at[0];
            for (var pos : cells.keySet()) {
                var slot = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.NORTH);
                for (int i = 0; i < slot.getSlots(); i++) h.assertTrue(slot.getStackInSlot(i).isEmpty(), "a crafter kept " + slot.getStackInSlot(i));
            }
            var box = level.getCapability(Capabilities.ItemHandler.BLOCK, barrel, Direction.UP);
            h.assertTrue(drain(box).equals(Map.of(AllBlocks.CRUSHING_WHEEL.asItem(), 2)), "the grid made more than a pair");
            // The pair it made now goes to work.
            crushingPair(h, mid);
        }).thenWaitUntil(() -> pairTurning(h, mid)).thenExecute(() ->
            ((Container) level.getBlockEntity(mid.above())).setItem(0, new ItemStack(Items.COBBLED_DEEPSLATE, 4))
        ).thenWaitUntil(() -> {
            var made = crushed(h, mid, (Container) level.getBlockEntity(mid.below(2)), (Container) level.getBlockEntity(mid.below()));
            h.assertTrue(made.getOrDefault(Items.GRAVEL, 0) == 4 && made.getOrDefault(grit(), 0) >= 4, "waiting for the new pair to crush four deepslate: " + made);
        }).thenExecute(() -> {
            @SuppressWarnings("unchecked") var power = (Map<String, Object>) report.remove("power");
            var extra = new LinkedHashMap<String, Object>();
            extra.put("profile", profile.id());
            extra.put("tubes_from_grit", tubes.size());
            extra.put("crafter_parts", spent);
            extra.put("crafters", grid);
            extra.put("crafter_su_per_rpm", impact);
            extra.put("grid_load_su", load);
            extra.putAll(report);
            extra.put("ticks_to_craft_pair", at[1]);
            report(h, "first_pair_" + profile.id(), power, List.of(), extra);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 6000)
    public static void expertSevenTubesMakeTwentyOneCraftersAndAWorkingPair(GameTestHelper h) throws java.io.IOException {
        tubesToCraftersToAPair(h, IndustrialProfile.EXPERT);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 6000)
    public static void extremeSevenTubesMakeTwentyOneCraftersAndAWorkingPair(GameTestHelper h) throws java.io.IOException {
        tubesToCraftersToAPair(h, IndustrialProfile.EXTREME);
    }
}
