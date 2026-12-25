package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;
import org.slf4j.Logger;

import static dev.zythis.coppermine.ProductionBenchmark.*;

/**
 * One hour of a Quarry Refinery on its Full line (#395, slice 2): two mills and the gravel rolls, started empty, with
 * cobblestone always waiting at the intake and the outlet emptied every tick. Four shaft speeds run without a mesh,
 * and each mesh runs at the fastest of them. The machine's own tick does the work, so its startup ticks, recipe
 * durations and ejection stroke all count. Products every batch pays are exact; chance products are seeded.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class QuarryBenchmarkGameTests {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String BATCH = "benchmark";
    private static final int MESH_RPM = 256;

    /** One refinery per seed, each with its own creative motor on the west face. */
    private static QuarryRefineryEntity[] plants(GameTestHelper h, int rpm, RefineryMesh mesh) { return plants(h, 2, rpm, mesh); }

    static QuarryRefineryEntity[] plants(GameTestHelper h, int y, int rpm, RefineryMesh mesh) {
        var level = h.getLevel();
        var plants = new QuarryRefineryEntity[2];
        for (int i = 0; i < 2; i++) {
            var at = h.absolutePos(new BlockPos(3, y, 2 + 3 * i));
            level.setBlockAndUpdate(at, RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
            RollCrusherGameTests.motor(level, at.west(), Direction.EAST, rpm);
            plants[i] = (QuarryRefineryEntity) level.getBlockEntity(at);
            if (mesh != RefineryMesh.NONE) fit(h, plants[i], mesh);
        }
        return plants;
    }

    /** Fit a mesh the way a player does: one mesh in the main hand, used on the machine. */
    private static void fit(GameTestHelper h, QuarryRefineryEntity plant, RefineryMesh mesh) {
        var at = plant.getBlockPos();
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.nameUUIDFromBytes(("mesh" + at).getBytes()), "Fitter"));
        p.setPos(at.getX() + .5, at.getY(), at.getZ() - 1.5);
        p.setShiftKeyDown(false); // test actors start crouched, and a crouching player removes a mesh instead
        p.setItemInHand(InteractionHand.MAIN_HAND, mesh.sample().copyWithCount(1));
        h.assertTrue(plant.exchangeMesh(p, InteractionHand.MAIN_HAND, false) && RefineryMesh.of(plant.installedMesh()) == mesh,
                "the " + mesh.getSerializedName() + " mesh did not fit");
    }

    /**
     * What one batch pays at the outlet under the loaded recipes: each item's expected count and its variance. An item
     * with no variance is paid the same every batch. Each chance roll is independent, as Create and sifting roll them.
     */
    record Payout(Map<String, double[]> perBatch) {
        boolean sure(String item) { return perBatch.containsKey(item) && perBatch.get(item)[1] == 0; }
        long each(String item) { return Math.round(perBatch.get(item)[0]); }
        void add(String item, double count, double chance, boolean wholeStack) {
            var stats = perBatch.computeIfAbsent(item, k -> new double[2]);
            stats[0] += count * chance;
            // A Create output rolls each unit; a sifting drop pays its whole stack or nothing.
            stats[1] += (wholeStack ? count * count : count) * chance * (1 - chance);
        }
    }

    private static Payout payout(ServerLevel level, RefineryMesh mesh) {
        var payout = new Payout(new HashMap<>());
        // The mills' intermediates move on to the next stage. Anything else they pay goes to the outlet.
        var cobble = AllRecipeTypes.MILLING.<RecipeInput, MillingRecipe>find(new SingleRecipeInput(new ItemStack(Items.COBBLESTONE)), level).orElseThrow();
        var sand = AllRecipeTypes.MILLING.<RecipeInput, MillingRecipe>find(new SingleRecipeInput(new ItemStack(Items.SAND)), level).orElseThrow();
        add(payout, cobble.value().getRollableResults(), Items.SAND);
        add(payout, sand.value().getRollableResults(), Items.GRAVEL);
        if (mesh == RefineryMesh.NONE) {
            var slot = new ItemStackHandler(1);
            slot.setStackInSlot(0, new ItemStack(Items.GRAVEL));
            var rolls = AllRecipeTypes.CRUSHING.<RecipeWrapper, StandardProcessingRecipe<RecipeWrapper>>find(new RecipeWrapper(slot), level).orElseThrow();
            add(payout, rolls.value().getRollableResults(), null);
        } else {
            var sift = SiftingRecipe.find(level, new ItemStack(Items.GRAVEL), mesh.sample());
            if (sift.isEmpty()) payout.add("minecraft:gravel", 1, 1, true); // no draw for this weave: the gravel comes back
            else for (var drop : sift.get().value().results()) payout.add(id(drop.stack()), drop.count(), drop.chance() / 100.0, true);
        }
        return payout;
    }

    static void add(Payout payout, List<ProcessingOutput> outputs, net.minecraft.world.item.Item forwarded) {
        for (var out : outputs) {
            if (forwarded != null && out.getStack().is(forwarded)) continue;
            payout.add(id(out.getStack()), out.getStack().getCount(), Math.min(1f, out.getChance()), false);
        }
    }

    private static long count(ServerLevel level, CompoundTag stack) {
        return stack.isEmpty() ? 0 : ItemStack.parseOptional(level.registryAccess(), stack).getCount();
    }

    /** One refinery's hour: what it was fed, what its outlet paid, and the checks both must pass. */
    static final class Line {
        private final GameTestHelper h;
        private final ServerLevel level;
        private final String scenario;
        private final QuarryRefineryEntity plant;
        private final int rpm;
        private final Payout payout;
        private final net.neoforged.neoforge.items.IItemHandler intake, outlet;
        private final Map<String, Long> made = new HashMap<>();
        private long fed, batches, first = -1, idle;
        private int ticks;

        Line(GameTestHelper h, String scenario, QuarryRefineryEntity plant, int rpm, RefineryMesh mesh) {
            this.h = h;
            level = h.getLevel();
            this.scenario = scenario;
            this.plant = plant;
            this.rpm = rpm;
            h.assertTrue(Math.abs(plant.getSpeed()) == rpm && plant.productionOrder() == QuarryRefineryEntity.FULL,
                    scenario + ": the refinery turns at " + plant.getSpeed() + " RPM, not " + rpm);
            payout = payout(level, mesh);
            intake = plant.itemPort(Direction.UP);
            outlet = plant.itemPort(Direction.DOWN);
        }

        /** Offer up to a stack of cobblestone at the intake; returns how many it took. */
        int offer(int count) {
            if (count <= 0) return 0;
            int took = count - intake.insertItem(0, new ItemStack(Items.COBBLESTONE, count), false).getCount();
            fed += took;
            return took;
        }

        /** Run the machine for one tick and empty its outlet. */
        void tick() {
            ticks++;
            if (intake.getStackInSlot(0).isEmpty() && plant.stageInput(0).isEmpty()) idle++;
            boolean rolling = !plant.stageInput(2).isEmpty();
            plant.tick();
            if (rolling && plant.stageInput(2).isEmpty()) {
                batches++;
                if (first < 0) first = ticks;
            }
            for (int slot = 0; slot < outlet.getSlots(); slot++) {
                var got = outlet.extractItem(slot, 64, false);
                if (!got.isEmpty()) made.merge(id(got), (long) got.getCount(), Long::sum);
            }
        }

        /** Ticks that began with no cobblestone waiting for or in the first mill. */
        long idleTicks() { return idle; }

        /** Add the hour to the report. It must conserve the feed and pay exactly what the loaded recipes allow. */
        void finish(Report report) {
            h.assertTrue(Math.abs(plant.getSpeed()) == rpm, scenario + ": the drive slowed to " + plant.getSpeed() + " RPM during the hour");

            // Everything still inside the machine: unpaid feed at the intake, items between and in the stages, and the
            // last roll's products waiting for their ejection stroke.
            var tag = plant.saveWithoutMetadata(level.registryAccess()).getCompound("CopperlineRefiner");
            long intakeLeft = count(level, tag.getCompound("Stage0").getCompound("Waiting")), unfinished = 0;
            var unejected = new HashMap<String, Long>();
            for (int i = 0; i < 3; i++) {
                var stage = tag.getCompound("Stage" + i);
                if (i > 0) unfinished += count(level, stage.getCompound("Waiting"));
                unfinished += count(level, stage.getCompound("Working"));
                for (var each : stage.getList("Products", Tag.TAG_COMPOUND)) {
                    var product = (CompoundTag) each;
                    var stack = ItemStack.parseOptional(level.registryAccess(), product.getCompound("Stack"));
                    if (product.getBoolean("Forward")) unfinished += stack.getCount();
                    else unejected.merge(id(stack), (long) stack.getCount(), Long::sum);
                }
            }

            report.exact("line.batches", batches);
            report.exact("line.first_batch_tick", first);
            report.exact("feed.cobblestone", fed - intakeLeft);
            report.exact("pipeline.unfinished", unfinished);
            // Only what every batch pays: a chance product in the last roll would move with the seed.
            report.exact("pipeline.unejected", unejected.entrySet().stream().filter(e -> payout.sure(e.getKey())).mapToLong(Map.Entry::getValue).sum());
            report.exact("cost.stress_su", Math.round(plant.calculateStressApplied() * rpm));
            for (var item : payout.perBatch().keySet()) {
                long paid = made.getOrDefault(item, 0L);
                if (payout.sure(item)) report.exact("output." + item, paid);
                else report.seeded("output." + item, paid);
            }

            // The hour must conserve the feed and pay exactly what the loaded recipes allow.
            h.assertTrue(fed - intakeLeft == batches + unfinished, scenario + ": " + (fed - intakeLeft) + " cobblestone entered the line but "
                    + batches + " batches finished and " + unfinished + " are still inside");
            h.assertTrue(payout.perBatch().keySet().containsAll(made.keySet()), scenario + ": the outlet paid items no stage recipe makes: "
                    + made.keySet() + " against " + payout.perBatch().keySet());
            for (var entry : payout.perBatch().entrySet()) {
                var item = entry.getKey();
                long paid = made.getOrDefault(item, 0L) + unejected.getOrDefault(item, 0L);
                if (payout.sure(item)) {
                    h.assertTrue(paid == batches * payout.each(item), scenario + ": " + batches + " batches paid " + paid + " " + item
                            + ", not " + payout.each(item) + " each");
                } else {
                    // Chance products must sit near their analytic expectation: within five standard deviations, plus the
                    // few items the mills finished for batches the rolls had not.
                    double mean = batches * entry.getValue()[0], spread = 5 * Math.sqrt(batches * entry.getValue()[1]) + unfinished + 2;
                    h.assertTrue(Math.abs(paid - mean) <= spread, scenario + ": " + paid + " " + item + " from " + batches
                            + " batches, expected " + Math.round(mean) + " ± " + Math.round(spread));
                }
            }
        }
    }

    /** Run one hour on a refinery that is already turning. */
    private static Report hour(GameTestHelper h, String scenario, QuarryRefineryEntity plant, int rpm, RefineryMesh mesh, long seed) {
        var report = new Report(scenario);
        report.setup("profile_rules", IndustrialProfile.EXPERT.id()).setup("ticks", HOUR).setup("seed", seed)
                .setup("revision", System.getenv().getOrDefault("GITHUB_SHA", "local"))
                .setup("rules_note", "Expert progression rules; recipes as loaded by the GameTest server (Normal)")
                .setup("machine", "Quarry Refinery, Full line, fresh and empty").setup("rpm", rpm)
                .setup("mesh", mesh.getSerializedName()).setup("drive", "creative motor")
                .setup("feed", "cobblestone topped up before every tick").setup("outlet", "emptied after every tick");
        var line = new Line(h, scenario, plant, rpm, mesh);
        h.getLevel().getRandom().setSeed(seed);
        apply(IndustrialProfile.EXPERT);
        try {
            for (int tick = 1; tick <= HOUR; tick++) {
                line.offer(64);
                line.tick();
            }
        } finally {
            clear();
        }
        line.finish(report);
        h.assertTrue(line.idleTicks() == 0, scenario + ": an always supplied line sat without feed for " + line.idleTicks() + " ticks");
        return report;
    }

    private static void scenario(GameTestHelper h, int rpm, RefineryMesh mesh) {
        var plants = plants(h, rpm, mesh);
        String name = "quarry_full_line_" + rpm + "rpm" + (mesh == RefineryMesh.NONE ? "" : "_" + mesh.getSerializedName() + "_mesh");
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(Math.abs(plants[0].getSpeed()) == rpm && Math.abs(plants[1].getSpeed()) == rpm,
                        "refineries not up to speed: " + plants[0].getSpeed() + ", " + plants[1].getSpeed()))
                .thenExecute(() -> {
                    var next = new ArrayDeque<>(List.of(plants));
                    ProductionBenchmarkGameTests.benchmark(h, seed -> hour(h, name, next.pop(), rpm, mesh, seed), r -> {});
                });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineAt32Rpm(GameTestHelper h) { scenario(h, 32, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineAt64Rpm(GameTestHelper h) { scenario(h, 64, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineAt128Rpm(GameTestHelper h) { scenario(h, 128, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineAt256Rpm(GameTestHelper h) { scenario(h, 256, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithFiberMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.FIBER); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithIronMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.IRON); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithCopperMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.COPPER); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithBrassMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.BRASS); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithGoldMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.GOLD); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithDiamondMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.DIAMOND); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkQuarryFullLineWithNetheriteMesh(GameTestHelper h) { scenario(h, MESH_RPM, RefineryMesh.NETHERITE); }
}
