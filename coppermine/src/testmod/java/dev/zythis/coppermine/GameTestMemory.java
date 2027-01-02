package dev.zythis.coppermine;

import com.sun.management.GarbageCollectionNotificationInfo;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.zythis.coppermine.testmixin.PlayerListAccessor;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import javax.management.ListenerNotFoundException;
import javax.management.NotificationEmitter;
import javax.management.NotificationListener;
import javax.management.openmbean.CompositeData;
import net.minecraft.server.MinecraftServer;

/** Advisory samples for the headless runner. Never request a collection, hold players or initialize FTB. */
public final class GameTestMemory {
    private static final Set<String> HEAP = new HashSet<>();
    private static final ArrayList<NotificationEmitter> sources = new ArrayList<>();
    private static long peak, postGc = -1, gcEnd = -1;

    private static final NotificationListener collection = (notification, handback) -> {
        if (GarbageCollectionNotificationInfo.GARBAGE_COLLECTION_NOTIFICATION.equals(notification.getType())) {
            var info = GarbageCollectionNotificationInfo.from((CompositeData) notification.getUserData()).getGcInfo();
            synchronized (GameTestMemory.class) {
                peak = Math.max(peak, used(info.getMemoryUsageBeforeGc()));
                if (info.getEndTime() >= gcEnd) {
                    gcEnd = info.getEndTime();
                    postGc = used(info.getMemoryUsageAfterGc());
                }
            }
        }
    };

    private static long used(Map<String, MemoryUsage> pools) {
        if (HEAP.isEmpty() || !pools.keySet().containsAll(HEAP)) return -1;
        return HEAP.stream().mapToLong(pool -> pools.get(pool).getUsed()).sum();
    }

    public static void start() {
        try {
            for (var pool : ManagementFactory.getMemoryPoolMXBeans())
                if (pool.getType() == MemoryType.HEAP) HEAP.add(pool.getName());
            for (var gc : ManagementFactory.getGarbageCollectorMXBeans()) {
                if (gc instanceof NotificationEmitter emitter) {
                    emitter.addNotificationListener(collection, null, null);
                    sources.add(emitter);
                }
            }
        } catch (RuntimeException e) {
            System.out.println("GameTest GC notifications unavailable: " + e.getClass().getSimpleName());
        }
    }

    public static void shutdown(MinecraftServer server) {
        sample(server, "shutdown", "-", 0, 0, 0);
        for (var source : sources) {
            try {
                source.removeNotificationListener(collection);
            } catch (ListenerNotFoundException | RuntimeException ignored) {
                // Shutdown diagnostics must never change the result of a run.
            }
        }
        sources.clear();
    }

    public static synchronized void sample(MinecraftServer server, String phase, String batch, int tests,
                                            int sweptAdvancements, int sweptStats) {
        try {
            var heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
            peak = Math.max(peak, heap.getUsed());
            long gcTime = 0;
            for (var gc : ManagementFactory.getGarbageCollectorMXBeans()) {
                long time = gc.getCollectionTime();
                if (time < 0) {
                    gcTime = -1;
                    break;
                }
                gcTime += time;
            }
            var players = server.getPlayerList();
            var held = (PlayerListAccessor) players;
            long advancements = held == null ? -1 : held.copperline$advancements().keySet().stream()
                    .filter(id -> players.getPlayer(id) == null).count();
            long stats = held == null ? -1 : held.copperline$stats().keySet().stream()
                    .filter(id -> players.getPlayer(id) == null).count();
            var teams = FTBTeamsAPI.api();
            int count = teams.isManagerLoaded() ? teams.getManager().getTeams().size() : -1;
            System.out.println("GTMEM phase=" + phase + " batch=" + batch + " tests=" + tests
                    + " uptimeMs=" + ManagementFactory.getRuntimeMXBean().getUptime() + " limit=" + heap.getMax()
                    + " used=" + heap.getUsed() + " peak=" + peak + " postGc=" + postGc + " gcEndMs=" + gcEnd
                    + " gcMs=" + gcTime + " advancements=" + advancements + " stats=" + stats
                    + " sweptAdvancements=" + sweptAdvancements + " sweptStats=" + sweptStats + " teams=" + count);
        } catch (RuntimeException e) {
            System.out.println("GameTest memory sample unavailable for " + phase + " " + batch + ": " + e.getClass().getSimpleName());
        }
    }
}
