package latchprobe;

import static latchprobe.FoldRoomRegistry.*;
import static latchprobe.FoldRoomLatch.Status.*;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A physical barrel and walkable visitor area. Synthetic room, shutdown and save inputs. No reward path. */
@Mod(value = "latchprobe", dist = Dist.DEDICATED_SERVER)
public final class LatchProbe {
    static final BlockPos DOOR = new BlockPos(40, -60, 40);
    static final AABB INSIDE = new AABB(38, -61, 41, 46, -54, 46);
    static final Gson JSON = new Gson();
    static final int BUDGET = 800;
    final FoldRoomLatch latch = new FoldRoomLatch(BUDGET, this::inspect);
    final UUID scope = UUID.randomUUID();
    ServerLevel level;
    Room room;
    BlockEntity physical;
    FoldRoomLatch.Save delayed;
    FoldRoomLatch.Status status;
    boolean stopped, unloaded, denied;
    int uses, previews, late, attempts;
    long started, shown;
    int guests, expired;

    public LatchProbe() throws IOException {
        var here = Path.of("").toRealPath();
        if (!here.endsWith("runs/qa-server-latch396")
                || !Files.isRegularFile(here.resolve(".mcbotty-disposable"))
                || !Files.readString(here.resolve(".latchprobe")).strip().equals("latch396")
                || !Files.readAllLines(here.resolve("server.properties")).contains("server-ip=127.0.0.1")) return;
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::use);
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    boolean intact() {
        var chunk = level.getChunkSource().getChunkNow(DOOR.getX() >> 4, DOOR.getZ() >> 4);
        return physical != null && !physical.isRemoved() && chunk != null
                && chunk.getBlockEntities().get(DOOR) == physical && chunk.getBlockState(DOOR).is(Blocks.BARREL);
    }

    boolean occupied() {
        return level.players().stream().anyMatch(player -> INSIDE.intersects(player.getBoundingBox()));
    }

    ServerPlayer owner() {
        return room == null ? null : level.getServer().getPlayerList().getPlayer(room.grant().owner());
    }

    FoldRoomLatch.Inspection inspect() {
        var player = owner();
        if (player == null || player.hasDisconnected() || player.level() != level
                || !player.canInteractWithBlock(DOOR, 0) || !intact()) return null;
        return new FoldRoomLatch.Inspection(room, room.entrance().orElseThrow(), scope, attempts,
                !denied, occupied(), false, false, true, stopped, unloaded);
    }

    void use(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getPos().equals(DOOR)
                || player.level() != level || !level.getBlockState(DOOR).is(Blocks.BARREL)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) return;
        if (room == null && player.getGameProfile().getName().equals("LatchKeeper")) {
            var grant = new Grant(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), player.getUUID(),
                    UUID.randomUUID(), 0, UUID.randomUUID());
            var door = new Entrance(GlobalPos.of(Level.OVERWORLD, DOOR), UUID.randomUUID(),
                    new Key(grant.save(), grant.room(), 2, UUID.randomUUID()));
            room = new Room(grant, Phase.ACTIVE, 0, Map.of(), Optional.of(door), Optional.empty());
            physical = level.getBlockEntity(DOOR);
        }
        if (player != owner()) {
            guests++;
            player.displayClientMessage(Component.literal("Only the owner can move this door"), true);
            return;
        }
        uses++;
        long now = level.getGameTime();
        if (latch.attempt() == null) {
            if (player.isShiftKeyDown()) return;
            attempts++;
            started = now;
            stopped = unloaded = false;
            show(latch.begin(player.getUUID(), now));
        } else if (player.isShiftKeyDown()) {
            show(latch.cancel(player.getUUID(), latch.attempt()));
        } else {
            // Holding use can repeat. Only the link issued after this exact save can confirm.
            var next = latch.poll(latch.attempt(), now);
            if (next != status) show(next);
        }
    }

    void tick(ServerTickEvent.Post event) {
        level = event.getServer().overworld();
        long now = level.getGameTime();
        if (latch.attempt() != null) {
            var next = latch.poll(latch.attempt(), now);
            if (next != status) show(next);
        }
        if (status != null && now % 15 == 0 && (latch.attempt() != null || now - shown < 90)) message();
    }

    void show(FoldRoomLatch.Status next) {
        if (next == WOULD_MOVE) previews++;
        status = next;
        shown = level.getGameTime();
        if (next == CONFIRM) {
            String command = "/latchconfirm " + latch.attempt();
            var link = Component.literal("[Confirm pickup]").withStyle(style -> style
                    .withColor(ChatFormatting.GOLD).withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command)));
            owner().sendSystemMessage(Component.empty().append(link)
                    .append(Component.literal("  Workshop saved · Trial " + attempts)));
        }
        message();
    }

    void message() {
        if (owner() == null || !intact() || owner().level() != level || !owner().canInteractWithBlock(DOOR, 0)) return;
        var text = switch (status) {
            case STOPPING -> "Waiting for the workshop to stop · Sneak-use to cancel";
            case SAVING -> "Waiting for the save · Sneak-use to cancel";
            case CONFIRM -> "Workshop saved · Confirm in chat";
            case VISITOR -> "Someone is inside · Door stays here";
            case SPONSORED -> "Another entrance is in use";
            case TIMEOUT -> "Still busy · Door stays here · Try again later";
            case CANCELLED -> "Move cancelled · Door stays here";
            case DENIED -> "Permission changed · Door stays here";
            case WOULD_MOVE -> "Move checked · Preview only · Door stays here";
            default -> "Check the workshop · Door stays here";
        };
        var color = status == CONFIRM || status == WOULD_MOVE ? ChatFormatting.GREEN
                : status == STOPPING || status == SAVING ? ChatFormatting.AQUA : ChatFormatting.GOLD;
        owner().displayClientMessage(Component.literal(text).withStyle(color), true);
    }

    record Report(long tick, String status, int uses, int attempts, long start, int previews, int late,
                  int guests, int expired, boolean occupied, boolean door, boolean active, boolean requested) {}

    void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("latchconfirm")
                .requires(s -> s.getEntity() instanceof ServerPlayer)
                .then(Commands.argument("attempt", UuidArgument.uuid()).executes(ctx -> {
                    var actor = ctx.getSource().getPlayerOrException();
                    if (level == null || actor != owner()) return 0;
                    var id = UuidArgument.getUuid(ctx, "attempt");
                    var next = latch.confirm(actor.getUUID(), id, level.getGameTime());
                    if (next == STALE) expired++;
                    else if (next != status) show(next);
                    return 1;
                })));
        var root = Commands.literal("latchprobe").requires(s -> s.hasPermission(4) && s.getEntity() == null)
                .executes(ctx -> {
                    if (level == null) return 0;
                    var report = new Report(level.getGameTime(), status == null ? "idle" : status.name(),
                            uses, attempts, started, previews, late, guests, expired, occupied(), intact(),
                            latch.attempt() != null, latch.requested() != null);
                    ctx.getSource().sendSuccess(() -> Component.literal(JSON.toJson(report)), false);
                    return 1;
                });
        for (String action : new String[]{"stop", "unload", "hold", "late", "ack", "deny", "allow"}) {
            root.then(Commands.literal(action).executes(ctx -> {
                switch (action) {
                    case "stop" -> stopped = true;
                    case "unload" -> unloaded = true;
                    case "hold" -> delayed = latch.requested();
                    case "late" -> {
                        if (delayed == null) return 0;
                        late++;
                        latch.saved(delayed, Barrier.DURABLE);
                    }
                    case "ack" -> {
                        if (latch.requested() == null) return 0;
                        latch.saved(latch.requested(), Barrier.DURABLE);
                    }
                    case "deny" -> denied = true;
                    case "allow" -> denied = false;
                }
                ctx.getSource().sendSuccess(() -> Component.literal(action), false);
                return 1;
            }));
        }
        event.getDispatcher().register(root);
    }
}
