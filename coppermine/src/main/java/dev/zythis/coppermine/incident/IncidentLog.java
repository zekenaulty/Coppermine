package dev.zythis.coppermine.incident;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/** Server-thread journal for one explicitly watched rig. Only immutable, allowlisted values leave this thread. */
final class IncidentLog {
    static final int HISTORY = 1200, AFTER = 100, LIMIT = 512;
    private static final String ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private final ArrayDeque<Event> events = new ArrayDeque<>();
    private final Set<String> gaps = new LinkedHashSet<>();
    private final long[] timings = new long[HISTORY + AFTER];
    private final String session = id() + id();
    private int samples, seq, firstMark;
    private String incident;
    private State last;

    // All counts are absolute. Slot numbers describe vanilla inventory slots and -1 denotes the cursor.
    record Slot(int slot, String item, int count) {}
    record State(Map<String,Integer> in, Map<String,Integer> out, Map<String,Integer> overflow,
                 Map<String,Integer> drops, Map<String,Integer> player, List<Slot> slots,
                 float rpm, boolean running, String filter, String heat) {}
    record Evidence(State state, String recipe, String face, String hand, List<Double> hit, Long client_tick) {
        static Evidence snapshot(State state) { return new Evidence(state, null, null, null, null, null); }
    }
    record Event(int seq, int tick, String action_id, String kind, String initiator, String executor,
                 String phase, String outcome, Evidence evidence) {}
    record Capture(String session, String incident, List<Event> events, List<String> gaps, long[] timings) {}

    private static String id() {
        var random = ThreadLocalRandom.current();
        var text = new StringBuilder();
        for (int i = 0; i < 6; i++) text.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        return text.toString();
    }

    void gap(String reason) { gaps.add(reason); }
    boolean marked() { return incident != null; }
    boolean due(int tick) { return marked() && tick >= firstMark + AFTER; }
    String interruption(String reason) { return marked() ? "failed " + incident : reason; }
    void timed(long nanos) { timings[samples++ % timings.length] = nanos; }

    void observe(int tick, State state) {
        if (state.equals(last)) return;
        add(tick, last == null ? "baseline" : "state", "world", "observer", "result", "observed", Evidence.snapshot(state));
    }

    void add(int tick, String kind, String initiator, String executor, String phase, String outcome, Evidence evidence) {
        // Freeze the time window at the first bookmark. The record cap still applies to the whole incident.
        int oldest = (marked() ? firstMark : tick) - HISTORY;
        while (!events.isEmpty() && events.getFirst().tick < oldest) {
            events.removeFirst();
            gap("history_expired");
        }
        if (events.size() >= LIMIT) {
            events.removeFirst();
            gap("event_limit");
        }
        if (evidence.state != null) last = evidence.state;
        int number = ++seq;
        String action = Integer.toString(number);
        if (kind.equals("apply") && phase.equals("result")) {
            var pre = events.peekLast();
            if (pre != null && pre.kind.equals("apply") && pre.phase.equals("pre") && pre.tick == tick)
                action = pre.action_id;
            else gap("missing_pre_action");
        }
        events.addLast(new Event(number, tick, action, kind, initiator, executor, phase, outcome, evidence));
    }

    String mark(int tick, long clientTick, State current) {
        if (!marked()) {
            incident = id();
            firstMark = tick;
        }
        add(tick, "bookmark", "local", "observer", "result", "queued",
                new Evidence(current, null, null, null, null, clientTick));
        return incident;
    }

    Capture finish(int tick, State state) {
        if (!marked()) throw new IllegalStateException("No bookmark");
        if (!due(tick)) gap("short_aftermath");
        add(tick, "end", "world", "observer", "result", "observed", Evidence.snapshot(state));
        if (events.stream().noneMatch(e -> e.kind.equals("bookmark"))) gap("bookmark_evicted");
        return new Capture(session, incident, List.copyOf(events), List.copyOf(gaps),
                Arrays.copyOf(timings, Math.min(samples, timings.length)));
    }
}
