package foldprobe;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** One release episode in the four-site loopback fixture. Clock labels are server Pre game times. */
final class DrainTrace {
    static final int TIMEOUT = 200;
    static final class Site {
        long lastHeld = -1, removed = -1, lastWork = -1, stoppedTicking = -1, vanished = -1, unload = -1;
        long unloadTime = -1;
        int in = -1, out = -1;
        boolean reloaded, accountingGap;
    }

    final Map<String, Site> sites = new TreeMap<>();
    String pickup = "none";
    long requested = -1, carried = -1;
    private transient long clock;

    DrainTrace() {
        FoldProbe.SITES.keySet().forEach(name -> sites.put(name, new Site()));
    }

    void begin(long tick) {
        clock = tick;
    }

    void ticket(String name, boolean held, boolean removed) {
        var site = sites.get(name);
        if (held) {
            if (site.removed >= 0) site.reloaded = true;
            site.lastHeld = clock;
        }
        if (removed) site.removed = clock;
    }

    void observe(String name, List<Integer> values, boolean postTick) {
        var site = sites.get(name);
        var origin = sites.get(name.endsWith("A") ? "A" : "B");
        if (origin.removed >= 0) {
            if (values.get(1) == 0 && site.stoppedTicking < 0) site.stoppedTicking = clock;
            if (values.get(0) == 0 && site.vanished < 0) site.vanished = clock;
        }
        if (values.get(0) == 0) return;
        if (site.unload >= 0 || site.vanished >= 0) site.reloaded = true;
        int in = values.get(2), out = values.get(3);
        if (in < 0 || out < 0 || in + out != 320) {
            site.accountingGap = true;
            return;
        }
        if (site.out >= 0 && out != site.out) {
            if (!postTick || out != site.out + 1 || in != site.in - 1) site.accountingGap = true;
            site.lastWork = clock;
        }
        site.in = in;
        site.out = out;
    }

    void event(ChunkEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level != level.getServer().overworld()
                || !(event.getChunk() instanceof LevelChunk chunk)) return;
        FoldProbe.SITES.forEach((name, pos) -> {
            if (!pos.chunkPos().equals(chunk.getPos())) return;
            var site = sites.get(name);
            if (event instanceof ChunkEvent.Unload) {
                // The unload event is independent of the server cache's ticking observation.
                var actual = FoldProbe.inventory(chunk, false);
                if (actual.get(2) != site.in || actual.get(3) != site.out || site.in < 0 || site.out < 0)
                    site.accountingGap = true;
                site.unloadTime = level.getGameTime();
                site.unload = clock;
            } else if (event instanceof ChunkEvent.Load) site.reloaded = true;
        });
    }

    boolean settled() {
        return sites.values().stream().allMatch(s -> s.vanished >= 0 && s.unload >= 0
                && s.stoppedTicking >= 0 && !s.reloaded && !s.accountingGap);
    }
}
