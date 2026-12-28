package cliptrace;

import com.google.gson.Gson;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Passive witness for the #232 disposable station. Never request a chunk or inspect blocks. */
@Mod(value = "cliptrace232", dist = Dist.DEDICATED_SERVER)
public final class ClipTrace {
    private static final long TARGET = ChunkPos.asLong(10, 6);
    private static final Gson JSON = new Gson();
    private final BufferedWriter out;
    private int samples, rows;
    private State last;

    private record State(boolean table, boolean pipe, boolean target, boolean ticking,
                         boolean online, boolean inView, boolean pending, boolean tracked) {}
    private record Row(long tick, int serverTick, String phase, int samples, State state) {}

    public ClipTrace() throws IOException {
        var dir = Path.of("").toRealPath();
        var opt = dir.resolve(".cliptrace232");
        if (!(dir.endsWith("runs/qa-server-unload232") || dir.endsWith("runs/qa-server-ul232b"))
                || !Files.isRegularFile(dir.resolve(".mcbotty-disposable"), LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(opt, LinkOption.NOFOLLOW_LINKS)
                || !Files.readString(opt).strip().equals("cliptrace232")
                || !Files.isRegularFile(dir.resolve("server.properties"), LinkOption.NOFOLLOW_LINKS)
                || !Files.readAllLines(dir.resolve("server.properties")).contains("server-ip=127.0.0.1")) {
            out = null;
            return;
        }
        out = Files.newBufferedWriter(dir.resolve("cliptrace232.jsonl"), StandardOpenOption.CREATE_NEW);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ServerTickEvent.Pre e) -> sample(e.getServer().overworld(), "pre"));
        bus.addListener((ServerTickEvent.Post e) -> sample(e.getServer().overworld(), "post"));
        bus.addListener((ChunkEvent.Load e) -> observe(e, "load"));
        bus.addListener((ChunkEvent.Unload e) -> observe(e, "unload"));
        bus.addListener((ServerStoppedEvent e) -> close());
    }

    private synchronized void sample(ServerLevel level, String phase) {
        if (rows >= 4096 || !"127.0.0.1".equals(level.getServer().getLocalIp())) return;
        var chunks = level.getChunkSource();
        var player = level.getServer().getPlayerList().getPlayerByName("Delta232");
        boolean online = player != null && player.serverLevel() == level;
        boolean view = online && player.getChunkTrackingView().contains(10, 6);
        boolean pending = online && player.connection.chunkSender.isPending(TARGET);
        var now = new State(chunks.getChunkNow(6, 6) != null, chunks.getChunkNow(9, 6) != null,
                chunks.getChunkNow(10, 6) != null, chunks.isPositionTicking(TARGET),
                online, view, pending, view && !pending);
        samples++;
        if (!now.equals(last) || samples % 80 == 0) record(level, phase, now);
        last = now;
    }

    private synchronized void observe(ChunkEvent event, String phase) {
        // Chunk events can precede readiness. Do not call the chunk source during this callback.
        if (rows < 4096 && event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD
                && event.getChunk() instanceof LevelChunk chunk && chunk.getPos().toLong() == TARGET
                && "127.0.0.1".equals(level.getServer().getLocalIp())) record(level, phase, null);
    }

    private void record(ServerLevel level, String phase, State state) {
        if (++rows == 4096) phase = "limit";
        try {
            out.write(JSON.toJson(new Row(level.getGameTime(), level.getServer().getTickCount(), phase, samples, state)));
            out.newLine();
            out.flush();
        } catch (IOException failed) {
            rows = 4096;
            System.err.println("cliptrace232 write failed. Discard this trial.");
        }
    }

    private synchronized void close() {
        rows = 4096;
        try {
            out.close();
        } catch (IOException failed) {
            System.err.println("cliptrace232 close failed. Discard this trial.");
        }
    }
}
