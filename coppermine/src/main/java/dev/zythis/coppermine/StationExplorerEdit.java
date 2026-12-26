package dev.zythis.coppermine;

import dev.zythis.coppermine.StationExplorer.*;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** One proposal against the last authorized scene of this station menu. All addresses stay server-side. */
public final class StationExplorerEdit {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static long nextView; // Server thread. Never recycle a menu's token on close/reopen.
    private View current;
    private Result received;

    public enum Verdict { APPLIED, STALE, DENIED, BUSY }

    public record Apply(int menuId, long view, int node, int rule, boolean extracting, int channel)
            implements CustomPacketPayload {
        static final Type<Apply> TYPE = new Type<>(Copperline.id("station_channel"));
        static final StreamCodec<RegistryFriendlyByteBuf, Apply> CODEC = StreamCodec.of(
                (b, a) -> b.writeVarInt(a.menuId).writeLong(a.view).writeByte(a.node).writeByte(a.rule)
                        .writeBoolean(a.extracting).writeByte(a.channel),
                b -> new Apply(b.readVarInt(), b.readLong(), b.readByte(), b.readByte(), b.readBoolean(), b.readByte()));
        @Override public Type<Apply> type() { return TYPE; }

        static void handle(Apply a, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer player)
                        || !(player.containerMenu instanceof ProjectTableMenu menu) || menu.containerId != a.menuId) return;
                var verdict = menu.explorer.edits.apply(player, menu, a, StationExplorer.tracked(player));
                ctx.reply(new Result(a.menuId, a.view, verdict));
            });
        }
    }

    public record Result(int menuId, long view, Verdict verdict) implements CustomPacketPayload {
        static final Type<Result> TYPE = new Type<>(Copperline.id("station_channel_result"));
        static final StreamCodec<RegistryFriendlyByteBuf, Result> CODEC = StreamCodec.of(
                (b, r) -> { b.writeVarInt(r.menuId).writeLong(r.view); b.writeEnum(r.verdict); },
                b -> new Result(b.readVarInt(), b.readLong(), b.readEnum(Verdict.class)));
        @Override public Type<Result> type() { return TYPE; }

        static void handle(Result result, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player().containerMenu instanceof ProjectTableMenu menu && menu.containerId == result.menuId)
                    menu.explorer.edits.received = result;
            });
        }
    }

    public Result received() { return received; }
    void invalidate() { current = null; }

    // Never hold a disconnected chunk alive. Same-looking replacements and hidden setting changes invalidate drafts.
    private record Identity(WeakReference<BlockEntity> ref, long revision) {
        Identity(BlockEntity be) {
            this(be == null ? null : new WeakReference<>(be),
                    be instanceof CopperlineConduitEntity conduit ? conduit.portRevision() : 0);
        }

        boolean matches(Identity other) {
            if (ref == null || other.ref == null) return ref == other.ref;
            var be = ref.get();
            return be != null && !be.isRemoved() && be == other.ref.get() && revision == other.revision;
        }
    }

    private record View(Snapshot snapshot, List<Identity> identities, long expires) {
        boolean matches(View newer) {
            var request = snapshot.request();
            var next = newer.snapshot;
            if (request.front() != next.request().front() || request.branch() != next.request().branch()
                    || !snapshot.scene().equals(next.scene()) || !snapshot.editable().equals(next.editable())) return false;
            for (int i = 0; i < identities.size(); i++)
                if (!identities.get(i).matches(newer.identities.get(i))) return false;
            return true;
        }
    }

    private static boolean eligible(ServerPlayer player, CopperlineConduitEntity conduit, Rule rule) {
        return (rule.domain() == ConduitDomain.FLUID
                || rule.domain() == ConduitDomain.ITEM && !conduit.fitted(rule.arm()))
                && ConduitMenu.mayEditArm(player, conduit, rule.arm(), rule.domain());
    }

    private static View inspect(ServerPlayer player, ProjectTableMenu menu, Request request, Predicate<BlockPos> tracked) {
        var level = player.serverLevel();
        var origin = menu.pos();
        var scene = StationExplorer.scan(level, origin, request.branch(), tracked, pos -> Copperline.canUse(player, pos, HAND));
        var identities = new ArrayList<Identity>();
        var modifiable = new HashSet<BlockPos>();
        // Only positions admitted by the loaded, tracked, use-permitted scan. Check each at most once.
        for (var node : scene.nodes()) {
            var pos = origin.offset(node.offset());
            var be = level.getBlockEntity(pos);
            identities.add(new Identity(be));
            if (be != null && !be.isRemoved() && IntegrationContent.mightModify(player, pos, HAND))
                modifiable.add(pos);
        }
        var masks = new ArrayList<Integer>();
        for (var node : scene.nodes()) {
            int mask = 0;
            var pos = origin.offset(node.offset());
            if (!node.rules().isEmpty() && modifiable.contains(origin) && modifiable.contains(pos)
                    && level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit) {
                for (int i = 0; i < node.rules().size(); i++) {
                    var rule = node.rules().get(i);
                    if (modifiable.contains(pos.relative(rule.arm())) && eligible(player, conduit, rule))
                        mask |= 1 << i;
                }
            }
            masks.add(mask);
        }
        return new View(new Snapshot(request, scene, 0, masks), identities, level.getGameTime() + 60);
    }

    Snapshot open(ServerPlayer player, ProjectTableMenu menu, Request request, Predicate<BlockPos> tracked) {
        if (menu.explorer.edits != this || !menu.canExplore(player) || menu.containerId != request.menuId()
                || menu.front() != request.front()) {
            invalidate();
            return new Snapshot(request, Scene.empty(Stop.UNAVAILABLE));
        }
        var fresh = inspect(player, menu, request, tracked);
        if (fresh.snapshot.editable().stream().allMatch(mask -> mask == 0)) {
            invalidate();
            return new Snapshot(request, fresh.snapshot.scene());
        }
        // Refresh the lease across an unchanged periodic scan without rebasing a draft onto new settings.
        long token = current != null && current.expires >= player.serverLevel().getGameTime() && current.matches(fresh)
                ? current.snapshot.view() : ++nextView;
        var snapshot = new Snapshot(request, fresh.snapshot.scene(), token, fresh.snapshot.editable());
        current = new View(snapshot, fresh.identities, fresh.expires);
        return snapshot;
    }

    Verdict apply(ServerPlayer player, ProjectTableMenu menu, Apply a, Predicate<BlockPos> tracked) {
        var view = current;
        if (view == null || view.snapshot.view() != a.view) return Verdict.STALE;
        invalidate();
        var request = view.snapshot.request();
        if (menu.explorer.edits != this || menu.containerId != a.menuId || !menu.canExplore(player)
                || menu.front() != request.front() || !view.snapshot.canEdit(a.node, a.rule)
                || a.channel < 0 || a.channel > 15) return Verdict.DENIED;
        var node = view.snapshot.scene().nodes().get(a.node);
        var rule = node.rules().get(a.rule);
        int old = a.extracting ? rule.extract() : rule.insert();
        if (old < 0 || old == a.channel) return Verdict.DENIED;
        var level = player.serverLevel();
        if (level.getGameTime() > view.expires) return Verdict.STALE;
        if (!StationExplorer.allow(level.getServer())) return Verdict.BUSY;
        if (!view.matches(inspect(player, menu, request, tracked))) return Verdict.STALE;

        var pos = menu.pos().offset(node.offset());
        for (var at : List.of(menu.pos(), pos, pos.relative(rule.arm())))
            if (!IntegrationContent.mayModify(player, at, HAND)) return Verdict.DENIED;
        if (!(level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)
                || !eligible(player, conduit, rule)) return Verdict.DENIED;
        // rule(...) creates missing routes. A stale request must never even materialize a new port.
        ConduitPort found = null;
        for (var port : conduit.routes(rule.domain(), rule.arm())) {
            if (port.target != rule.target() || port.rule != rule.number()) continue;
            if (found != null || !rule.equals(Rule.of(rule.arm(), port))) return Verdict.STALE;
            found = port;
        }
        if (found == null) return Verdict.STALE;
        ConduitMenu.setChannel(found, a.extracting, a.channel);
        conduit.portsChanged();
        return Verdict.APPLIED;
    }
}
