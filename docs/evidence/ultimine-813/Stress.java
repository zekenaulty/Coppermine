package observation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;

/** Disposable diagnostic only. Run after the loader has finished all registrations. */
public final class Stress {
    public static void run(Map<?, ?> codecs) throws Exception {
        var groups = new TreeMap<String, List<Object>>();
        for (var id : codecs.keySet()) {
            groups.computeIfAbsent(id.toString().split(":")[0], key -> new ArrayList<>()).add(id);
        }
        // Reading the synchronized source during the race would also serialize the writers.
        var source = new HashMap<>(codecs);
        var pool = Executors.newFixedThreadPool(groups.size());
        var lost = new TreeMap<String, Integer>();
        int bad = 0;
        try {
            for (int trial = 0; trial < 300; trial++) {
                Map<Object, Object> copy = new HashMap<>();
                if (codecs.getClass() != HashMap.class) copy = Collections.synchronizedMap(copy);
                if (copy.getClass() != codecs.getClass()) throw new AssertionError(codecs.getClass());
                var sink = copy;
                var gate = new CyclicBarrier(groups.size());
                var jobs = new ArrayList<Callable<Void>>();
                for (var group : groups.values()) {
                    jobs.add(() -> {
                        gate.await();
                        for (var id : group) sink.put(id, source.get(id));
                        return null;
                    });
                }
                for (var task : pool.invokeAll(jobs)) task.get();
                boolean missing = false;
                for (var id : codecs.keySet()) {
                    if (copy.get(id) != codecs.get(id)) {
                        lost.merge(id.toString(), 1, Integer::sum);
                        missing = true;
                    }
                }
                if (missing) bad++;
            }
            System.out.println("OBS813 scratch groups=" + groups.size() + " missing=" + bad + "/300 shape="
                    + lost.getOrDefault("ftbultimine:send_shape_packet", 0) + " config="
                    + lost.getOrDefault("ftblibrary:sync_config_from_server_packet", 0));
        } finally {
            pool.shutdown();
        }
    }
}
