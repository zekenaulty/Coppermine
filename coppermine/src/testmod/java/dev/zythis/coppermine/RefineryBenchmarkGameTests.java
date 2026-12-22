package dev.zythis.coppermine;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.millstone.MillingRecipe;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeInput;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.RecipeWrapper;

import static dev.zythis.coppermine.ProductionBenchmark.*;

/**
 * One hour of an Advanced Refinery's cobble line on Gravel crush (#430 slice 3, with #395's harness): the reservoirs
 * full, the deepslate lane, andesite and refining switched off, and the drawer emptied after every tick, so the line
 * never waits for room. It runs at 256 RPM, the production cap, bare and with one, three and all six cog cores (1, 2,
 * 8 and 32 times). The Netherite Mesh runs bare and at full drive, which measures the gravel fleck route its proposal
 * projected (#430: 1% of charges, nine flecks a debris, four scrap an ingot). Every charge must pay its two millings,
 * its crushing and its mesh roll exactly as the loaded recipes allow.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RefineryBenchmarkGameTests {
    private static final String BATCH = "benchmark";
    private static final int RPM = 256;
    /** Cog cores by drive credits: bare, one Drive core, Drive + Compound + Precision, and every socket full. */
    private static final int[] BARE = {}, DRIVE = {1}, EIGHT = {1, 2, 4}, FULL = {1, 2, 4, 8, 8, 8};

    /** One refinery per seed, each on its own creative motor and hearth, its cobble line held until its hour starts. */
    private static AdvancedRefineryEntity[] plants(GameTestHelper h, int[] cores, RefineryMesh mesh) {
        var plants = new AdvancedRefineryEntity[2];
        for (int i = 0; i < 2; i++) {
            var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 2 + 3 * i), RPM);
            plant.cobbleEnabled = plant.deepslateEnabled = plant.refiningEnabled = plant.andesiteEnabled = false;
            for (int credits : cores) h.assertTrue(plant.fitCogCore(credits), "a " + credits + "x cog core did not fit");
            if (mesh != RefineryMesh.NONE)
                h.assertTrue(plant.meshes.insertItem(mesh.ordinal() - 1, mesh.sample(), false).isEmpty(), "the " + mesh.label() + " Mesh did not fit");
            plants[i] = plant;
        }
        return plants;
    }

    /** What one charge pays: both mills' by-products, the gravel crushing and, with a mesh, its sifting roll on top. */
    private static QuarryBenchmarkGameTests.Payout payout(ServerLevel level, RefineryMesh mesh) {
        var payout = new QuarryBenchmarkGameTests.Payout(new HashMap<>());
        var cobble = AllRecipeTypes.MILLING.<RecipeInput, MillingRecipe>find(new SingleRecipeInput(new ItemStack(Items.COBBLESTONE)), level).orElseThrow();
        var sand = AllRecipeTypes.MILLING.<RecipeInput, MillingRecipe>find(new SingleRecipeInput(new ItemStack(Items.SAND)), level).orElseThrow();
        QuarryBenchmarkGameTests.add(payout, cobble.value().getRollableResults(), Items.SAND);
        QuarryBenchmarkGameTests.add(payout, sand.value().getRollableResults(), Items.GRAVEL);
        var slot = new ItemStackHandler(1);
        slot.setStackInSlot(0, new ItemStack(Items.GRAVEL));
        var crush = AllRecipeTypes.CRUSHING.<RecipeWrapper, StandardProcessingRecipe<RecipeWrapper>>find(new RecipeWrapper(slot), level).orElseThrow();
        QuarryBenchmarkGameTests.add(payout, crush.value().getRollableResults(), null);
        if (mesh != RefineryMesh.NONE)
            for (var drop : SiftingRecipe.find(level, new ItemStack(Items.GRAVEL), mesh.sample()).orElseThrow().value().results())
                payout.add(id(drop.stack()), drop.count(), drop.chance() / 100.0, true);
        return payout;
    }

    private static void drain(ProjectTableEntity table, Map<String, Long> made) {
        for (int i = 0; i < table.drawerSlots(); i++) {
            int slot = ProjectTableEntity.GRID + i;
            for (int n = table.drawerCount(slot); n > 0; n = table.drawerCount(slot)) {
                var got = table.withdrawDrawer(slot, n, false);
                if (got.isEmpty()) break;
                made.merge(id(got), (long) got.getCount(), Long::sum);
            }
        }
    }

    private static Report hour(GameTestHelper h, String scenario, AdvancedRefineryEntity plant, RefineryMesh mesh, long seed) {
        var level = h.getLevel();
        var report = new Report(scenario);
        report.setup("profile_rules", IndustrialProfile.EXPERT.id()).setup("ticks", HOUR).setup("seed", seed)
                .setup("revision", System.getenv().getOrDefault("GITHUB_SHA", "local"))
                .setup("rules_note", "Expert progression rules; recipes as loaded by the GameTest server (Normal)")
                .setup("machine", "Advanced Refinery, Gravel crush, cobble lane only").setup("rpm", RPM)
                .setup("drive_multiplier", plant.driveMultiplier()).setup("mesh", mesh.getSerializedName())
                .setup("drive", "creative motor").setup("feed", "its own water and lava reservoirs, full")
                .setup("outlet", "drawer emptied after every tick");
        h.assertTrue(Math.abs(plant.getSpeed()) == RPM && !plant.isOverStressed(),
                scenario + ": the refinery turns at " + plant.getSpeed() + " RPM, overstressed " + plant.isOverStressed());
        var payout = payout(level, mesh);
        var table = plant.table();
        var made = new HashMap<String, Long>();
        drain(table, new HashMap<>()); // anything from before the hour is not part of it
        long start = plant.sourceCharges(), first = -1;
        level.getRandom().setSeed(seed);
        apply(IndustrialProfile.EXPERT);
        plant.cobbleEnabled = true;
        try {
            for (int tick = 1; tick <= HOUR; tick++) {
                plant.tick();
                if (first < 0 && plant.sourceCharges() > start) first = tick;
                drain(table, made);
            }
        } finally {
            plant.cobbleEnabled = false;
            clear();
        }
        h.assertTrue(Math.abs(plant.getSpeed()) == RPM && !plant.isOverStressed(), scenario + ": the drive slowed or overstressed during the hour");
        long charges = plant.sourceCharges() - start;

        report.exact("line.charges", charges);
        report.exact("line.first_charge_tick", first);
        report.exact("cost.stress_su", Math.round(plant.calculateStressApplied() * RPM));
        for (var item : payout.perBatch().keySet()) {
            long paid = made.getOrDefault(item, 0L);
            if (payout.sure(item)) report.exact("output." + item, paid);
            else report.seeded("output." + item, paid);
        }

        h.assertTrue(payout.perBatch().keySet().containsAll(made.keySet()), scenario + ": the drawer received items no stage recipe makes: "
                + made.keySet() + " against " + payout.perBatch().keySet());
        for (var entry : payout.perBatch().entrySet()) {
            var item = entry.getKey();
            long paid = made.getOrDefault(item, 0L);
            if (payout.sure(item)) {
                h.assertTrue(paid == charges * payout.each(item), scenario + ": " + charges + " charges paid " + paid + " " + item
                        + ", not " + payout.each(item) + " each");
            } else {
                double mean = charges * entry.getValue()[0], spread = 5 * Math.sqrt(charges * entry.getValue()[1]) + 2;
                h.assertTrue(Math.abs(paid - mean) <= spread, scenario + ": " + paid + " " + item + " from " + charges
                        + " charges, expected " + Math.round(mean) + " ± " + Math.round(spread));
            }
        }
        return report;
    }

    private static void scenario(GameTestHelper h, String name, int[] cores, RefineryMesh mesh) {
        var plants = plants(h, cores, mesh);
        int multiplier = 1 + Arrays.stream(cores).sum();
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(Math.abs(plants[0].getSpeed()) == RPM && Math.abs(plants[1].getSpeed()) == RPM,
                        "refineries not up to speed: " + plants[0].getSpeed() + ", " + plants[1].getSpeed()))
                .thenExecute(() -> {
                    h.assertTrue(plants[0].driveMultiplier() == multiplier, name + ": the drive is " + plants[0].driveMultiplier() + "x, not " + multiplier + "x");
                    var next = new ArrayDeque<>(List.of(plants));
                    ProductionBenchmarkGameTests.benchmark(h, seed -> hour(h, name, next.pop(), mesh, seed), r -> {});
                });
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkAdvancedRefineryBare(GameTestHelper h) { scenario(h, "refinery_gravel_crush_256rpm_x1", BARE, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkAdvancedRefineryWithADriveCore(GameTestHelper h) { scenario(h, "refinery_gravel_crush_256rpm_x2", DRIVE, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkAdvancedRefineryAtEightTimes(GameTestHelper h) { scenario(h, "refinery_gravel_crush_256rpm_x8", EIGHT, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkAdvancedRefineryAtFullDrive(GameTestHelper h) { scenario(h, "refinery_gravel_crush_256rpm_x32", FULL, RefineryMesh.NONE); }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkAdvancedRefineryNetheriteMeshBare(GameTestHelper h) {
        scenario(h, "refinery_gravel_crush_256rpm_x1_netherite_mesh", BARE, RefineryMesh.NETHERITE);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void benchmarkAdvancedRefineryNetheriteMeshAtFullDrive(GameTestHelper h) {
        scenario(h, "refinery_gravel_crush_256rpm_x32_netherite_mesh", FULL, RefineryMesh.NETHERITE);
    }
}
