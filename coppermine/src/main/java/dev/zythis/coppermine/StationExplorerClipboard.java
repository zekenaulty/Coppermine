package dev.zythis.coppermine;

import dev.zythis.coppermine.ConduitClipboard.Clip;
import dev.zythis.coppermine.StationExplorer.Rule;
import dev.zythis.coppermine.StationExplorerEdit.Target;
import dev.zythis.coppermine.StationExplorerEdit.View;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A single existing item or fluid rule. The server owns the proposed values and the physical address. */
public final class StationExplorerClipboard {
    public static final int PRIORITY = 1, ROUTING = 2, SELF_FEED = 4, CONTROL = 8;
    /** Cancels a pending preview before its token has reached the client. Never accepts fields. */
    public static final long CANCEL_PENDING = -1;
    public enum Status { PREVIEW, APPLIED, STALE, DENIED, BUSY, NO_CLIP, NO_MATCH, SAME }

    public record Settings(int priority, boolean roundRobin, boolean selfFeed, ConduitPort.Control control) {
        static Settings of(ConduitPort port) {
            return new Settings(port.priority, port.roundRobin, port.selfFeed, port.control);
        }

        int changes(Settings to, boolean insert, boolean extract) {
            int mask = insert && priority != to.priority ? PRIORITY : 0;
            if (extract && roundRobin != to.roundRobin) mask |= ROUTING;
            if (extract && selfFeed != to.selfFeed) mask |= SELF_FEED;
            if (extract && control != to.control) mask |= CONTROL;
            return mask;
        }

        void write(RegistryFriendlyByteBuf b) {
            b.writeByte(priority).writeBoolean(roundRobin).writeBoolean(selfFeed);
            b.writeEnum(control);
        }

        static Settings read(RegistryFriendlyByteBuf b) {
            return new Settings(b.readByte(), b.readBoolean(), b.readBoolean(), b.readEnum(ConduitPort.Control.class));
        }
    }

    /** Zero token asks for a preview. An issued token accepts a nonempty subset or cancels with zero fields. */
    public record Request(int menuId, long view, int node, int rule, long token, int fields) implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Copperline.id("station_clipboard"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (b, r) -> b.writeVarInt(r.menuId).writeLong(r.view).writeByte(r.node).writeByte(r.rule)
                        .writeLong(r.token).writeByte(r.fields),
                b -> new Request(b.readVarInt(), b.readLong(), b.readByte(), b.readByte(), b.readLong(), b.readUnsignedByte()));
        @Override public Type<Request> type() { return TYPE; }

        static void handle(Request r, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)
                        || !(player.containerMenu instanceof ProjectTableMenu menu) || menu.containerId != r.menuId) return;
                var reply = menu.explorer.edits.clipboard.handle(player, menu, r, StationExplorer.tracked(player));
                if (r.token == 0 || r.fields != 0) ctx.reply(reply);
            });
        }

        Reply result(Status status) { return new Reply(menuId, view, token, status, 0, null, null); }
    }

    public record Reply(int menuId, long view, long token, Status status, int selectable, Settings before, Settings copied)
            implements CustomPacketPayload {
        static final Type<Reply> TYPE = new Type<>(Copperline.id("station_clipboard_result"));
        static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.of(
                (b, r) -> {
                    b.writeVarInt(r.menuId).writeLong(r.view).writeLong(r.token);
                    b.writeEnum(r.status);
                    if (r.status == Status.PREVIEW) {
                        b.writeByte(r.selectable);
                        r.before.write(b);
                        r.copied.write(b);
                    }
                },
                b -> {
                    int menu = b.readVarInt();
                    long view = b.readLong(), token = b.readLong();
                    var status = b.readEnum(Status.class);
                    return status == Status.PREVIEW
                            ? new Reply(menu, view, token, status, b.readUnsignedByte(), Settings.read(b), Settings.read(b))
                            : new Reply(menu, view, token, status, 0, null, null);
                });
        @Override public Type<Reply> type() { return TYPE; }

        static void handle(Reply r, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player().containerMenu instanceof ProjectTableMenu menu && menu.containerId == r.menuId)
                    menu.explorer.edits.clipboard.received = r;
            });
        }
    }

    private Reply received;
    public Reply received() { return received; }

    public void send(int menuId, long view, int node, int rule, long token, int fields) {
        received = null;
        PacketDistributor.sendToServer(new Request(menuId, view, node, rule, token, fields));
    }

    // A one-face clip rotates. A wider clip keeps the absolute arm. Never invoke whole-face
    // paste here: it can delete other rules. A real arm has at most six targets x sixteen rules.
    private static CompoundTag entry(Clip clip, Rule rule) {
        if (clip.scope().oneDomain() && clip.domain() != rule.domain()) return null;
        var from = clip.scope().oneFace() ? clip.face() : rule.arm();
        var faces = clip.ports().getCompound(rule.domain().getSerializedName());
        var entries = faces.getList(from.getName(), Tag.TAG_COMPOUND);
        if (entries.size() > 6 * 16) return null;
        CompoundTag found = null;
        for (int i = 0; i < entries.size(); i++) {
            var t = entries.getCompound(i);
            var target = Direction.byName(t.getString("Target"));
            if (target == null || !t.contains("Rule", Tag.TAG_INT) || t.getInt("Rule") < 0 || t.getInt("Rule") > 15)
                return null;
            if (t.getInt("Rule") != rule.number() || ConduitClipboard.turn(from, rule.arm(), target) != rule.target())
                continue;
            if (found != null) return null;
            found = t;
        }
        return found;
    }

    private static Settings settings(CompoundTag t) {
        // Decode only supported scalar settings. Filters and item components never enter this operation.
        for (String name : new String[]{"Insert", "Extract", "RoundRobin", "SelfFeed"})
            if (t.contains(name) && (!t.contains(name, Tag.TAG_BYTE) || (t.getByte(name) & ~1) != 0)) return null;
        int priority = t.getInt("Priority");
        if (t.contains("Priority") && !t.contains("Priority", Tag.TAG_INT)
                || priority < ConduitPort.MIN_PRIORITY || priority > ConduitPort.MAX_PRIORITY) return null;
        var control = ConduitPort.Control.WITHOUT_SIGNAL;
        if (t.contains("Control")) {
            try { control = ConduitPort.Control.valueOf(t.getString("Control")); }
            catch (IllegalArgumentException e) { return null; }
        }
        return new Settings(priority, !t.contains("RoundRobin") || t.getBoolean("RoundRobin"),
                t.getBoolean("SelfFeed"), control);
    }

    private static long nextToken; // Server thread. A reopened menu never inherits an old proposal.
    private record Draft(View view, int node, int rule, long expires, ItemStack tool, boolean mainHand,
                         Clip clip, Reply preview) {}
    private Draft draft;
    void discard() { draft = null; }

    private static Status refusal(Target target) {
        if (target.refusal() != null) return switch (target.refusal()) {
            case BUSY -> Status.BUSY;
            case STALE -> Status.STALE;
            default -> Status.DENIED;
        };
        var rule = target.rule();
        if (!target.conduit().supportsDomain(rule.domain())
                || rule.domain() == ConduitDomain.ITEM && target.conduit().nozzle(rule.arm().getOpposite()))
            return Status.DENIED;
        return null;
    }

    Reply handle(ServerPlayer player, ProjectTableMenu menu, Request r, Predicate<BlockPos> tracked) {
        var edits = menu.explorer.edits;
        if (edits.clipboard != this || menu.containerId != r.menuId || player.containerMenu != menu)
            return r.result(Status.DENIED);
        if (r.token != 0) return apply(player, menu, r, tracked);

        var view = edits.take(r.view);
        if (!player.inventoryMenu.getCarried().isEmpty()) return r.result(Status.DENIED);
        if (view == null || r.fields != 0) return r.result(Status.STALE);
        var target = edits.resolve(player, menu, view, r.node, r.rule, view.expires(), tracked);
        var problem = refusal(target);
        if (problem != null) return r.result(problem);
        var tool = ConduitClipboard.tool(player);
        var clip = ConduitClipboard.clip(tool);
        if (clip == null) return r.result(Status.NO_CLIP);
        var tag = entry(clip, target.rule());
        var copied = tag == null ? null : settings(tag);
        if (copied == null) return r.result(Status.NO_MATCH);
        var port = target.port();
        var before = Settings.of(port);
        boolean insert = port.insert && tag.getBoolean("Insert");
        boolean extract = port.extract && tag.getBoolean("Extract");
        if (!insert && !extract) return r.result(Status.NO_MATCH);
        int mask = before.changes(copied, insert, extract);
        if (mask == 0) return r.result(Status.SAME);
        var preview = new Reply(r.menuId, r.view, ++nextToken, Status.PREVIEW, mask, before, copied);
        var saved = new Clip(clip.scope(), clip.face(), clip.domain(), clip.ports().copy());
        draft = new Draft(view, r.node, r.rule, player.serverLevel().getGameTime() + 1200,
                tool, player.getMainHandItem() == tool, saved, preview);
        return preview;
    }

    private Reply apply(ServerPlayer player, ProjectTableMenu menu, Request r, Predicate<BlockPos> tracked) {
        var pending = draft;
        if (pending == null) return r.result(Status.STALE);
        if (r.token == CANCEL_PENDING) {
            if (r.fields == 0 && r.view == pending.preview.view && r.node == pending.node && r.rule == pending.rule)
                discard();
            return r.result(Status.STALE);
        }
        if (pending.preview.token != r.token) return r.result(Status.STALE);
        discard(); // Every outcome, including a refusal or Cancel, spends the proposal.
        if (!player.inventoryMenu.getCarried().isEmpty()) return r.result(Status.DENIED);
        var proposal = pending.preview;
        if (r.view != proposal.view || r.node != pending.node || r.rule != pending.rule
                || r.fields == 0 || (r.fields & ~proposal.selectable) != 0) return r.result(Status.STALE);
        var target = menu.explorer.edits.resolve(player, menu, pending.view, pending.node, pending.rule,
                pending.expires, tracked);
        var problem = refusal(target);
        if (problem != null) return r.result(problem);
        var tool = ConduitClipboard.tool(player);
        var port = target.port();
        if (tool != pending.tool || pending.mainHand != (player.getMainHandItem() == tool)
                || !pending.clip.equals(ConduitClipboard.clip(tool)) || !proposal.before.equals(Settings.of(port)))
            return r.result(Status.STALE);

        // No callback or reload between validation and these writes. Keep both filters, all
        // channels, the cursor, service history, fittings and paid hardware where they were.
        var copied = proposal.copied;
        if ((r.fields & PRIORITY) != 0) port.priority = copied.priority;
        if ((r.fields & ROUTING) != 0) port.roundRobin = copied.roundRobin;
        if ((r.fields & SELF_FEED) != 0) port.selfFeed = copied.selfFeed;
        if ((r.fields & CONTROL) != 0) port.control = copied.control;
        target.conduit().portsChanged();
        return r.result(Status.APPLIED);
    }
}
