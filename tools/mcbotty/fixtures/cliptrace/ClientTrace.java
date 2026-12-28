package cliptrace;

import com.google.gson.Gson;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;

/** Record the buyer chunk's native client callbacks and the screen open at each callback. */
@Mod(value = "cliptrace232", dist = Dist.CLIENT)
public final class ClientTrace {
    private static final long TARGET = ChunkPos.asLong(10, 6);
    private static final Gson JSON = new Gson();
    private final BufferedWriter out;
    private int rows;

    private record Row(long tick, String phase, String screen) {}

    public ClientTrace() throws IOException {
        var dir = Path.of("").toRealPath();
        var opt = dir.resolve(".cliptrace232");
        if (!dir.endsWith("runs/qa-client-ul232a")
                || !Files.isRegularFile(dir.resolve(".mcbotty-disposable"), LinkOption.NOFOLLOW_LINKS)
                || !Files.isRegularFile(opt, LinkOption.NOFOLLOW_LINKS)
                || !Files.readString(opt).strip().equals("cliptrace232")) {
            out = null;
            return;
        }
        out = Files.newBufferedWriter(dir.resolve("cliptrace232.jsonl"), StandardOpenOption.CREATE_NEW);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ChunkEvent.Load e) -> observe(e, "load"));
        bus.addListener((ChunkEvent.Unload e) -> observe(e, "unload"));
        bus.addListener((GameShuttingDownEvent e) -> close());
    }

    private synchronized void observe(ChunkEvent event, String phase) {
        if (rows >= 4096 || !(event.getLevel() instanceof ClientLevel level)
                || level.dimension() != Level.OVERWORLD || !(event.getChunk() instanceof LevelChunk chunk)
                || chunk.getPos().toLong() != TARGET) return;
        var game = Minecraft.getInstance();
        if (game.level != level) return;
        var screen = game.screen;
        if (++rows == 4096) phase = "limit";
        try {
            out.write(JSON.toJson(new Row(level.getGameTime(), phase,
                    screen == null ? "" : screen.getClass().getSimpleName())));
            out.newLine();
            out.flush();
        } catch (IOException failed) {
            rows = 4096;
            System.err.println("cliptrace232 client write failed. Discard this trial.");
        }
    }

    private synchronized void close() {
        rows = 4096;
        try {
            out.close();
        } catch (IOException failed) {
            System.err.println("cliptrace232 client close failed. Discard this trial.");
        }
    }
}
