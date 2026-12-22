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
    private ProductionBenchmark() {}

    /** The profile whose progression rules apply while a benchmark runs, or null for the world's own. */
    public static IndustrialProfile rules() { return rules; }

    /** Apply {@code profile}'s progression rules (mining pockets, operator caps, proofs) until {@link #clear()}. */
    static void apply(IndustrialProfile profile) { rules = profile; }
    static void clear() { rules = null; }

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
        final Map<String, Long> seeded = new TreeMap<>();
        /** Derived, unchecked figures such as ingots from nuggets. */
        final Map<String, Long> converted = new TreeMap<>();

        Report(String scenario) { this.scenario = scenario; }

        Report setup(String key, Object value) { setup.put(key, String.valueOf(value)); return this; }
        void exact(String key, long value) { exact.merge(key, value, Long::sum); }
        void seeded(String key, long value) { seeded.merge(key, value, Long::sum); }

        long get(String key) {
            var value = exact.containsKey(key) ? exact.get(key) : seeded.get(key);
            return value == null ? 0 : value;
        }

        JsonObject json() {
            var root = new JsonObject();
            root.addProperty("scenario", scenario);
            var config = new JsonObject();
            setup.forEach(config::addProperty);
            root.add("setup", config);
            for (var part : List.of(Map.entry("exact", exact), Map.entry("seeded", seeded), Map.entry("converted", converted))) {
                var values = new JsonObject();
                part.getValue().forEach(values::addProperty);
                root.add(part.getKey(), values);
            }
            return root;
        }

        String line() { return MARKER + json(); }
    }

    /** The checked-in baseline: each scenario's exact values and its seeded values with their tolerances. */
    static JsonObject baseline() {
        try (var stream = ProductionBenchmark.class.getResourceAsStream(BASELINE)) {
            if (stream == null) return new JsonObject();
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + BASELINE, e);
        }
    }

    /**
     * Every difference between {@code report} and its baseline entry. Exact values must be equal. A seeded value may move
     * by its tolerance, which the baseline states with the reason for it. A missing entry is a difference: a new or
     * renamed scenario needs a deliberate rebaseline.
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
        var seeded = entry.getAsJsonObject("seeded");
        var random = new java.util.TreeSet<>(seeded.keySet());
        random.addAll(report.seeded.keySet());
        for (var key : random) {
            long got = report.seeded.getOrDefault(key, 0L);
            if (!seeded.has(key)) {
                problems.add(key + " = " + got + " has no baseline or tolerance");
                continue;
            }
            var band = seeded.getAsJsonObject(key);
            long want = band.get("value").getAsLong(), tolerance = band.get("tolerance").getAsLong();
            if (Math.abs(got - want) > tolerance) problems.add(key + " = " + got + ", baseline " + want + " ± " + tolerance);
        }
        return problems;
    }
}
