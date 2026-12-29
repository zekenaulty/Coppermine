package exitprobe;

import com.mojang.brigadier.arguments.StringArgumentType;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Private server only. The Nether roof stands in for an isolated threshold. */
@Mod(value = "exitprobe", dist = Dist.DEDICATED_SERVER)
public final class ExitProbe implements FoldRoomExit.Directory {
    private FoldRoomExit exit;

    public ExitProbe() throws IOException {
        var here = Path.of("").toRealPath();
        if (!here.endsWith("runs/qa-server-escape396") || !Files.isRegularFile(here.resolve(".mcbotty-disposable"))
                || !Files.readAllLines(here.resolve("server.properties")).contains("server-ip=127.0.0.1")) return;
        var room = UUID.fromString(Files.readString(here.resolve(".exitprobe")).strip());
        exit = new FoldRoomExit(room, GlobalPos.of(Level.NETHER, new BlockPos(8, 128, 8)), this);
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::changed);
    }

    @Override public Optional<BlockPos> home(ServerPlayer p) {
        return p.getRespawnDimension() == Level.OVERWORLD && p.isRespawnForced()
                ? Optional.ofNullable(p.getRespawnPosition()) : Optional.empty();
    }

    @Override public boolean allowed(ServerPlayer p, BlockPos at, boolean shared) {
        var api = FTBChunksAPI.api();
        return api.isManagerLoaded() && api.getManager().getChunk(new ChunkDimPos(p.server.overworld(), at)) == null;
    }

    private void changed(PlayerEvent.PlayerChangedDimensionEvent event) {
        System.out.println("EXIT396 crossed " + event.getEntity().getScoreboardName() + " "
                + event.getFrom().location() + " -> " + event.getTo().location() + " " + event.getEntity().position());
    }

    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("exitproof")
                .then(Commands.literal("arm").requires(src -> src.hasPermission(4) && src.getEntity() == null)
                        .executes(ctx -> {
                            var src = ctx.getSource();
                            var p = src.getServer().getPlayerList().getPlayerByName("ExitSmith");
                            if (p == null || p.hasPermissions(2) || p.serverLevel() != p.server.overworld()) return 0;
                            var visit = exit.prepare(p);
                            src.sendSuccess(() -> Component.literal("visit=" + visit + " base=" + home(p)
                                    + " spawn=" + spawn(p)), false);
                            return visit.isPresent() ? 1 : 0;
                        }))
                .then(Commands.literal("leave").then(Commands.argument("visit", StringArgumentType.word())
                        .executes(ctx -> {
                            var p = ctx.getSource().getPlayerOrException();
                            var visit = UUID.fromString(StringArgumentType.getString(ctx, "visit"));
                            var result = exit.leave(p, visit);
                            String line = "EXIT396 " + p.getScoreboardName() + " " + result + " "
                                    + p.serverLevel().dimension().location() + " " + p.position();
                            System.out.println(line);
                            p.sendSystemMessage(Component.literal(line));
                            return 1;
                        }))));
    }
}
