package dev.zythis.coppermine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/**
 * Reproducible production benchmarks (#395). A scenario runs the real production code for one hour of game time
 * (72,000 ticks) inside a single test tick and reports what that hour produced. Exact numbers must match the checked-in
 * baseline; seeded ones (random rewards drawn from a fixed seed) must stay within a stated tolerance of it.
 *
 * <p>Run only these tests with {@code -PgameTests=benchmark}. {@code scripts/production_benchmark.py} reads the report
 * lines from a GameTest log, prints the change from the baseline and, only when asked, writes a new baseline.
 */
public final class ProductionBenchmark {
    /** One hour at 20 ticks a second. */
    static final int HOUR = 72_000;
    /** The issue's reference cadence: 30 completed strokes a minute. */
    static final int REFERENCE_STROKE_TICKS = 40;
    static final String MARKER = "COPPERMINE-BENCHMARK ";
    static final String BASELINE = "/benchmarks/production-baseline.json";

    private static volatile IndustrialProfile rules;
    private static volatile boolean talentsHeld;
    private ProductionBenchmark() {}

    /** The profile whose progression rules apply while a benchmark runs, or null for the world's own. */
    public static IndustrialProfile rules() { return rules; }

    /** Apply {@code profile}'s progression rules (mining pockets, operator caps, proofs) until {@link #clear()}. */
    static void apply(IndustrialProfile profile) { rules = profile; }
    static void clear() { rules = null; talentsHeld = false; }

    /**
     * Whether companions must not buy talents until {@link #clear()}. The game has no switch for a companion's talent
     * auto-buy; a test-only mixin holds it while this is set, so a benchmark can measure a companion without talents.
     */
    public static boolean talentsHeld() { return talentsHeld; }
    static void holdTalents() { talentsHeld = true; }

    /**
     * Ticks from one completed stroke to the next while attack is held on the same face, following vanilla's client
     * loop ({@code MultiPlayerGameMode.continueDestroyBlock}). The client adds {@code progress} a tick as a float until
     * it reaches one, then waits five ticks and spends one more restarting on the face. A face that breaks in one
     * tick is broken again every tick.
     */
    static int heldStrokeTicks(float progress) {
        if (progress >= 1) return 1;
        if (!(progress > 0)) throw new IllegalArgumentException("This tool cannot break the face: " + progress);
        float sum = 0;
        int ticks = 0;
        while (sum < 1) {
            sum += progress;
            ticks++;
        }
        return ticks + 6;
    }

    static String id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(); }

    /** One scenario's numbers, in a stable order. */
    static final class Report {
        final String scenario;
        final Map<String, String> setup = new LinkedHashMap<>();
        final Map<String, Long> exact = new TreeMap<>();
        /**
         * Nearly fixed: totals that follow from a fixed process but move a little with random draws, such as strokes
         * while an Omni-Tool's growth draws fractional XP. Both seeds must agree within {@link #nearBand}.
         */
        final Map<String, Long> near = new TreeMap<>();
        final Map<String, Long> seeded = new TreeMap<>();
        /** Derived, unchecked figures such as ingots from nuggets. */
        final Map<String, Long> converted = new TreeMap<>();
        /** Unchecked observations: when each talent rank was bought, XP spent and left, and the bonuses in force. */
        final Map<String, Long> info = new TreeMap<>();

        Report(String scenario) { this.scenario = scenario; }

        Report setup(String key, Object value) { setup.put(key, String.valueOf(value)); return this; }
        void exact(String key, long value) { exact.merge(key, value, Long::sum); }
        void near(String key, long value) { near.merge(key, value, Long::sum); }
        void seeded(String key, long value) { seeded.merge(key, value, Long::sum); }
        void info(String key, long value) { info.put(key, value); }

        long get(String key) {
            for (var values : List.of(exact, near, seeded)) if (values.containsKey(key)) return values.get(key);
            return 0;
        }

        JsonObject json() {
            var root = new JsonObject();
            root.addProperty("scenario", scenario);
            var config = new JsonObject();
            setup.forEach(config::addProperty);
            root.add("setup", config);
            for (var part : List.of(Map.entry("exact", exact), Map.entry("near", near), Map.entry("seeded", seeded),
                    Map.entry("converted", converted), Map.entry("info", info))) {
                var values = new JsonObject();
                part.getValue().forEach(values::addProperty);
                root.add(part.getKey(), values);
            }
            return root;
        }

        String line() { return MARKER + json(); }
    }

    /** How far a nearly fixed value may move: one percent, and at least one. */
    static long nearBand(long value) { return Math.max(1, (Math.abs(value) + 99) / 100); }

    /** The checked-in baseline: each scenario's exact values, and its near and seeded values with their tolerances. */
    static JsonObject baseline() {
        try (var stream = ProductionBenchmark.class.getResourceAsStream(BASELINE)) {
            if (stream == null) return new JsonObject();
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + BASELINE, e);
        }
    }

    /**
     * Every difference between {@code report} and its baseline entry. Exact values must be equal. A near or seeded value
     * may move by the tolerance the baseline gives it. A missing entry is a difference: a new or renamed scenario needs a
     * deliberate rebaseline.
     */
    static List<String> compare(Report report, JsonObject baseline) {
        var problems = new ArrayList<String>();
        var scenarios = baseline.has("scenarios") ? baseline.getAsJsonObject("scenarios") : new JsonObject();
        if (!scenarios.has(report.scenario)) {
            problems.add("no baseline for " + report.scenario + "; rebaseline deliberately with scripts/production_benchmark.py");
            return problems;
        }
        var entry = scenarios.getAsJsonObject(report.scenario);
        var exact = entry.getAsJsonObject("exact");
        var keys = new java.util.TreeSet<>(exact.keySet());
        keys.addAll(report.exact.keySet());
        for (var key : keys) {
            long want = exact.has(key) ? exact.get(key).getAsLong() : 0, got = report.exact.getOrDefault(key, 0L);
            if (want != got) problems.add(key + " = " + got + ", baseline " + want);
        }
        banded(problems, entry, "near", report.near);
        banded(problems, entry, "seeded", report.seeded);
        return problems;
    }

    private static void banded(List<String> problems, JsonObject entry, String kind, Map<String, Long> values) {
        var bands = entry.has(kind) ? entry.getAsJsonObject(kind) : new JsonObject();
        var keys = new java.util.TreeSet<>(bands.keySet());
        keys.addAll(values.keySet());
        for (var key : keys) {
            long got = values.getOrDefault(key, 0L);
            if (!bands.has(key)) {
                problems.add(key + " = " + got + " has no " + kind + " baseline or tolerance");
                continue;
            }
            var band = bands.getAsJsonObject(key);
            long want = band.get("value").getAsLong(), tolerance = band.get("tolerance").getAsLong();
            if (Math.abs(got - want) > tolerance) problems.add(key + " = " + got + ", baseline " + want + " ± " + tolerance);
        }
    }
}
