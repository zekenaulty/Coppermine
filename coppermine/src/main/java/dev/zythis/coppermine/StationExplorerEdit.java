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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** One proposal against the last authorized scene of this station menu. All addresses stay server-side. */
public final class StationExplorerEdit {
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static long nextView; // Server thread. Never recycle a menu's token on close/reopen.
    private View current;
    private long activeEdit;
    final StationUpgradeBatch upgrades = new StationUpgradeBatch();
    private final StationExplorerSupply supply = new StationExplorerSupply();
    public final StationExplorerClipboard clipboard = new StationExplorerClipboard();
    private Result received;

    public enum Verdict { APPLIED, STALE, DENIED, BUSY }
    public enum Field { TO, FROM, PRIORITY, ROUTING }

    public record Apply(int menuId, long view, int node, int rule, Field field, int value)
            implements CustomPacketPayload {
        static final Type<Apply> TYPE = new Type<>(Copperline.id("station_channel"));
        static final StreamCodec<RegistryFriendlyByteBuf, Apply> CODEC = StreamCodec.of(
                (b, a) -> {
                    if (a.value != (byte)a.value) throw new IllegalArgumentException("Invalid station edit value");
                    b.writeVarInt(a.menuId).writeLong(a.view).writeByte(a.node).writeByte(a.rule);
                    b.writeEnum(a.field);
                    b.writeByte(a.value);
                },
                b -> new Apply(b.readVarInt(), b.readLong(), b.readByte(), b.readByte(), b.readEnum(Field.class), b.readByte()));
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
    void cancelSupply(StationExplorerSupply.Cancel cancel) { supply.cancel(cancel); }
    StationExplorerSupply.Report report() { return supply.report(); }
    void cancelEdit() { activeEdit = 0; supply.stop(); upgrades.close(); clipboard.discard(); }
    void invalidate() { cancelEdit(); current = null; supply.reset(); }

    // Never hold a disconnected chunk alive. Same-looking replacements and hidden setting changes invalidate drafts.
    record Identity(WeakReference<?> ref, BlockState plain, long revision) {
        static Identity of(ServerLevel level, BlockPos pos, BlockEntity be) {
            if (be != null) return new Identity(new WeakReference<>(be), null,
                    be instanceof CopperlineConduitEntity conduit ? conduit.portRevision() : 0);
            // A Spring exposes its fluid handler directly on the block. Pin its full state and loaded chunk
            // privately, without projecting extra properties or treating a missing machine entity as a Spring.
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            return new Identity(new WeakReference<>(chunk), level.getBlockState(pos), 0);
        }

        boolean matches(Identity other) {
            var object = ref.get();
            return object != null && object == other.ref.get() && plain == other.plain && revision == other.revision
                    && !(object instanceof BlockEntity be && be.isRemoved());
        }
    }

    record View(Snapshot snapshot, List<BlockPos> path, List<Identity> identities, long expires) {
        boolean matches(View newer) {
            var request = snapshot.request();
            var next = newer.snapshot;
            if (request.front() != next.request().front() || request.branch() != next.request().branch()
                    || !path.equals(newer.path) || !snapshot.scene().equals(next.scene())
                    || !snapshot.editable().equals(next.editable())) return false;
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

    private static View inspect(ServerPlayer player, ProjectTableMenu menu, Request request, List<BlockPos> path,
                                Predicate<BlockPos> tracked) {
        var level = player.serverLevel();
        var origin = menu.pos();
        var scene = StationExplorer.scan(level, origin, path, tracked, pos -> Copperline.canUse(player, pos, HAND), player);
        var identities = new ArrayList<Identity>();
        var modifiable = new HashSet<BlockPos>();
        if (scene.continued()) {
            // scan has rechecked every hop. Pin even the off-screen section for an eventual Apply.
            identities.add(Identity.of(level, origin, level.getBlockEntity(origin)));
            if (IntegrationContent.mightModify(player, origin, HAND)) modifiable.add(origin);
            for (int i = 0; i < path.size() - 1; i++) {
                var pos = origin.offset(path.get(i));
                identities.add(Identity.of(level, pos, level.getBlockEntity(pos)));
            }
        }
        // Only positions admitted by the loaded, tracked, use-permitted scan. Check each at most once.
        for (var node : scene.nodes()) {
            var pos = origin.offset(node.offset());
            var be = level.getBlockEntity(pos);
            var identity = Identity.of(level, pos, be);
            identities.add(identity);
            boolean present = be != null ? !be.isRemoved() : node.kind() == Kind.ENDPOINT && !identity.plain.hasBlockEntity();
            if (present && IntegrationContent.mightModify(player, pos, HAND))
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
        var result = masks.stream().allMatch(mask -> mask == 0) ? new Snapshot(request, scene)
                : new Snapshot(request, scene, 0, 0, masks);
        return new View(result, path, identities, level.getGameTime() + 60);
    }

    // A hardware selection takes over from rule editing. Returning to Explorer discards it.
    View takeForUpgrades(long cursor, long now) {
        if (current == null || cursor == 0 || cursor != current.snapshot.cursor() || now > current.expires)
            return null;
        cancelEdit();
        return current;
    }

    boolean stillVisible(ServerPlayer player, ProjectTableMenu menu, View view, Predicate<BlockPos> tracked) {
        return view == current && menu.front() == view.snapshot.request().front()
                && view.matches(inspect(player, menu, view.snapshot.request(), view.path, tracked));
    }

    private List<BlockPos> path(Request request, long now) {
        if (request.cursor() == 0)
            return request.via() == -1 ? List.of(BlockPos.ZERO.relative(request.branch())) : List.of();
        if (current == null) return List.of();
        var last = current.snapshot;
        if (request.front() != last.request().front() || request.branch() != last.request().branch()) return List.of();
        // The retained path is only a bookmark. An identical retry rechecks the destination,
        // never a second hop. Only a live page can supply an index for a new hop.
        if (request.equals(last.request())) return current.path;
        if (request.cursor() != last.cursor()) return List.of();
        if (request.via() == -1) return current.path;
        return current.expires < now ? List.of() : StationExplorer.follow(current.path, last.scene(), request.via());
    }

    Snapshot open(ServerPlayer player, ProjectTableMenu menu, Request request, Predicate<BlockPos> tracked) {
        upgrades.close();
        clipboard.discard();
        if (menu.explorer.edits != this || !menu.canExplore(player) || menu.containerId != request.menuId()
                || menu.front() != request.front()) {
            invalidate();
            return new Snapshot(request, Scene.empty(Stop.UNAVAILABLE));
        }
        long now = player.serverLevel().getGameTime();
        var path = path(request, now);
        if (path.isEmpty()) {
            invalidate();
            return new Snapshot(request, Scene.empty(Stop.UNAVAILABLE));
        }
        var fresh = inspect(player, menu, request, path, tracked);
        if (fresh.snapshot.scene().nodes().isEmpty()) {
            invalidate();
            return fresh.snapshot;
        }
        // Keep navigation independent of write permission and one-shot proposal consumption.
        boolean same = current != null && current.expires >= now && current.matches(fresh);
        long cursor = same ? current.snapshot.cursor() : ++nextView;
        activeEdit = fresh.snapshot.editable().isEmpty() ? 0 : same && activeEdit != 0 ? activeEdit : ++nextView;
        var snapshot = new Snapshot(request, fresh.snapshot.scene(), cursor, activeEdit, fresh.snapshot.editable());
        supply.update(player, menu.pos(), tracked, current == null ? null : current.snapshot, snapshot, path);
        current = new View(snapshot, path, fresh.identities, fresh.expires);
        return snapshot;
    }

    // A clipboard draft consumes the same edit right as a direct change.
    View take(long token) {
        if (current == null || activeEdit == 0 || activeEdit != token) return null;
        cancelEdit();
        return current;
    }

    record Target(CopperlineConduitEntity conduit, ConduitPort port, Rule rule, Verdict refusal) {
        Target(Verdict refusal) { this(null, null, null, refusal); }
    }

    Target resolve(ServerPlayer player, ProjectTableMenu menu, View view, int nodeIndex, int ruleIndex,
                   long expires, Predicate<BlockPos> tracked) {
        var request = view.snapshot.request();
        if (menu.explorer.edits != this || menu.containerId != request.menuId() || !menu.canExplore(player)
                || menu.front() != request.front() || !view.snapshot.canEdit(nodeIndex, ruleIndex))
            return new Target(Verdict.DENIED);
        var level = player.serverLevel();
        if (view != current || level.getGameTime() > expires) return new Target(Verdict.STALE);
        if (!StationExplorer.allow(level.getServer())) return new Target(Verdict.BUSY);
        if (!view.matches(inspect(player, menu, request, view.path, tracked))) return new Target(Verdict.STALE);

        var node = view.snapshot.scene().nodes().get(nodeIndex);
        var rule = node.rules().get(ruleIndex);
        var pos = menu.pos().offset(node.offset());
        for (var at : List.of(menu.pos(), pos, pos.relative(rule.arm())))
            if (!IntegrationContent.mayModify(player, at, HAND)) return new Target(Verdict.DENIED);
        if (!(level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit)
                || !eligible(player, conduit, rule)) return new Target(Verdict.DENIED);
        // rule(...) creates missing routes. A stale request must never even materialize a new port.
        ConduitPort found = null;
        for (var port : conduit.routes(rule.domain(), rule.arm())) {
            if (port.target != rule.target() || port.rule != rule.number()) continue;
            if (found != null || !rule.equals(Rule.of(rule.arm(), port, conduit.nozzle(rule.arm().getOpposite()))))
                return new Target(Verdict.STALE);
            found = port;
        }
        return found == null ? new Target(Verdict.STALE) : new Target(conduit, found, rule, null);
    }

    Verdict apply(ServerPlayer player, ProjectTableMenu menu, Apply a, Predicate<BlockPos> tracked) {
        var view = take(a.view);
        if (view == null) return Verdict.STALE;
        if (menu.containerId != a.menuId || !view.snapshot.canEdit(a.node, a.rule)) return Verdict.DENIED;
        var rule = view.snapshot.scene().nodes().get(a.node).rules().get(a.rule);
        boolean valid = switch (a.field) {
            case ROUTING -> rule.supportsRouting() && a.value == (rule.roundRobin() ? 0 : 1);
            case PRIORITY -> rule.insert() >= 0 && a.value >= ConduitPort.MIN_PRIORITY
                    && a.value <= ConduitPort.MAX_PRIORITY && a.value != rule.priority();
            case TO, FROM -> {
                int old = a.field == Field.FROM ? rule.extract() : rule.insert();
                yield old >= 0 && a.value >= 0 && a.value <= 15 && old != a.value;
            }
        };
        if (!valid) return Verdict.DENIED;
        var target = resolve(player, menu, view, a.node, a.rule, view.expires, tracked);
        if (target.refusal != null) return target.refusal;
        if (a.field == Field.FROM && target.port.precisionBusy()) return Verdict.DENIED;
        switch (a.field) {
            case ROUTING -> {
                // As for clipboard routing, never reconfigure a world nozzle's feed here.
                if (!target.conduit.supportsDomain(rule.domain())
                        || rule.domain() == ConduitDomain.ITEM && target.conduit.nozzle(rule.arm().getOpposite()))
                    return Verdict.DENIED;
                target.port.roundRobin = a.value == 1;
            }
            case PRIORITY -> target.port.priority = a.value;
            case TO, FROM -> ConduitMenu.setChannel(target.port, a.field == Field.FROM, a.value);
        }
        target.conduit.portsChanged();
        return Verdict.APPLIED;
    }
}
