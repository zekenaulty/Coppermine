package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

import static dev.zythis.coppermine.StationExplorerEdit.Identity;

/**
 * Server-only census of the physical network on one station exit. A complete continuation
 * page says nothing about earlier branches. Start at the station even when opened after Follow.
 */
final class StationUpgradeSurvey {
    static final int MAX_PIPES = 128, MAX_KEYS = 64;
    private static final Direction[] ARMS = Direction.values();

    record Row(BlockPos offset, ConduitHardwareEdit.Reading reading, boolean ordinary, boolean missingSource) {}
    private record Step(BlockPos at, int depth) {}

    private final ProjectTableMenu menu;
    private final Direction front;
    private final long expires;
    private final Map<BlockPos, Identity> seen = new HashMap<>();
    private final Map<BlockPos, BlockPos> parent = new HashMap<>();
    private final List<Step> queue = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private final Map<Row, ConduitHardwareEdit.Source> sources = new HashMap<>();
    private int visited;
    private boolean limited, unloaded, hidden, disconnected;

    private StationUpgradeSurvey(ProjectTableMenu menu, long now) {
        this.menu = menu;
        front = menu.front();
        // Up to a minute to read 64 rows. A payment quote has its own shorter lifetime.
        expires = now + 1200;
    }

    int pipes() { return visited; }
    int size() { return rows.size(); }
    List<Row> rows() { return List.copyOf(rows); }
    boolean limited() { return limited; }
    boolean unloaded() { return unloaded; }
    boolean hidden() { return hidden; }
    boolean timeFor(long now, int count) { return expires - now >= count; }
    boolean complete() { return !limited && !hidden && !unloaded && !disconnected; }

    static StationUpgradeSurvey scan(ServerPlayer player, ProjectTableMenu menu, Direction branch,
                                     Predicate<BlockPos> tracked) {
        var survey = new StationUpgradeSurvey(menu, player.serverLevel().getGameTime());
        if (!StationUpgrades.allowed(player, menu) || !survey.admit(player, menu.pos(), tracked)) {
            survey.hidden = true;
            return survey;
        }
        var root = menu.pos().relative(branch);
        if (!survey.admit(player, root, tracked)) return survey;
        if (!(player.serverLevel().getBlockEntity(root) instanceof CopperlineConduitEntity first)
                || !StationExplorer.open(first, branch.getOpposite())) {
            survey.disconnected = true;
            return survey;
        }
        // A closed arm with paid hardware can pin a neighbour without reaching it.
        // Only reciprocal links mark a conduit reached in this walk.
        survey.parent.put(root, menu.pos());
        survey.queue.add(new Step(root, 1));
        for (int i = 0; i < survey.queue.size(); i++) {
            if (!survey.visit(player, survey.queue.get(i), tracked)) break;
        }
        return survey;
    }

    // Only use loaded, tracked, authorized positions. Even a disconnected paid contact pins
    // its neighbour so replacing air with a machine requires another preview.
    private boolean admit(ServerPlayer player, BlockPos at, Predicate<BlockPos> tracked) {
        var level = player.serverLevel();
        var stop = StationExplorer.access(level, at, tracked,
                p -> Copperline.canUse(player, p, InteractionHand.MAIN_HAND));
        if (stop != StationExplorer.Stop.COMPLETE) {
            if (stop == StationExplorer.Stop.UNLOADED) unloaded = true;
            else hidden = true;
            return false;
        }
        var entity = level.getBlockEntity(at);
        if (entity == null && level.getBlockState(at).hasBlockEntity()) {
            unloaded = true;
            return false;
        }
        var current = Identity.of(level, at, entity);
        var prior = seen.putIfAbsent(at, current);
        if (prior != null && !prior.matches(current)) {
            disconnected = true;
            return false;
        }
        return true;
    }

    private boolean visit(ServerPlayer player, Step step, Predicate<BlockPos> tracked) {
        var level = player.serverLevel();
        var at = step.at;
        if (!admit(player, at, tracked) || !(level.getBlockEntity(at) instanceof CopperlineConduitEntity pipe)
                || pipe.isRemoved()) {
            disconnected = true;
            return false;
        }
        visited++;
        var paid = pipe.hardware().installed();
        boolean ordinary = pipe.getBlockState().is(SolarThermalContent.CONDUIT.get());
        for (var arm : ARMS) {
            boolean open = StationExplorer.open(pipe, arm);
            boolean installed = paid.stream().anyMatch(stage -> stage.key().arm() == arm);
            if (!open && !installed) continue;
            var face = at.relative(arm);
            if (step.depth >= StationExplorer.MAX_HOPS) {
                // A dormant installation may point back at an already visited conduit.
                if (installed || !parent.containsKey(face)) limited = true;
                continue;
            }
            if (!admit(player, face, tracked)) continue;
            var neighbor = level.getBlockEntity(face);
            if (open && neighbor instanceof CopperlineConduitEntity peer
                    && StationExplorer.open(peer, arm.getOpposite()) && !parent.containsKey(face)) {
                if (queue.size() == MAX_PIPES) limited = true;
                else {
                    parent.put(face, at);
                    queue.add(new Step(face, step.depth + 1));
                }
            }
            boolean linked = open && !(neighbor instanceof CopperlineConduitEntity) && !level.getBlockState(face).isAir();
            var keys = StationUpgrades.keys(pipe, arm, linked, paid);
            if (keys.isEmpty()) continue;
            if (!ConduitWorldAccess.permitted(player, at) || !ConduitWorldAccess.permitted(player, face)) {
                hidden = true;
                continue;
            }
            for (var key : keys) {
                if (!ConduitMenu.mayEditArm(player, pipe, arm, key.domain())) {
                    hidden = true;
                    continue;
                }
                if (rows.size() == MAX_KEYS) {
                    limited = true;
                    return false;
                }
                var pin = StationUpgrades.pin(player, pipe, key, linked, tracked);
                var reading = StationUpgrades.read(player, pipe, key, pin, tracked);
                if (reading == null) {
                    disconnected = true;
                    return false;
                }
                var row = new Row(at.subtract(menu.pos()), reading, ordinary, linked && pin == null);
                if (row.missingSource) hidden = true;
                if (pin != null) sources.put(row, pin);
                rows.add(row);
            }
        }
        return true;
    }

    private boolean current(ServerPlayer player, ProjectTableMenu session) {
        return !queue.isEmpty() && !disconnected && session == menu && menu.front() == front
                && player.serverLevel().getGameTime() <= expires && StationUpgrades.allowed(player, menu);
    }

    private boolean matches(ServerPlayer player, BlockPos at, Predicate<BlockPos> tracked) {
        var level = player.serverLevel();
        var prior = seen.get(at);
        return prior != null && StationExplorer.access(level, at, tracked,
                p -> Copperline.canUse(player, p, InteractionHand.MAIN_HAND)) == StationExplorer.Stop.COMPLETE
                && prior.matches(Identity.of(level, at, level.getBlockEntity(at)));
    }

    boolean sourceCurrent(ServerPlayer player, CopperlineConduitEntity pipe, Row row, Predicate<BlockPos> tracked) {
        return StationUpgrades.current(player, pipe, row.reading.key(), sources.get(row), tracked);
    }

    // Never replace a survey pin with a source newly discovered while confirming an order.
    boolean canInstall(ServerPlayer player, CopperlineConduitEntity pipe, Row row, Predicate<BlockPos> tracked) {
        return row.reading.usable() && sourceCurrent(player, pipe, row, tracked)
                && ConduitHardwareEdit.inspect(player, pipe, row.reading.key(), sources.get(row)).usable()
                && sourceCurrent(player, pipe, row, tracked);
    }

    // The shared offer can recheck after a capability query. Revisit this exact physical path,
    // including both ends. Never rescan a branch or switch to a different route in the callback.
    boolean reaches(ServerPlayer player, ProjectTableMenu session, Predicate<BlockPos> tracked, Row row,
                    CopperlineConduitEntity pipe) {
        if (!current(player, session)) return false;
        var at = menu.pos().offset(row.offset);
        var key = row.reading.key();
        if (!pipe.getBlockPos().equals(at) || pipe.hardware().count(key) != row.reading.installed()
                || !matches(player, at.relative(key.arm()), tracked)) return false;
        for (var pos = at; pos != null; pos = parent.get(pos)) {
            if (!matches(player, pos, tracked)) return false;
            if (pos.equals(menu.pos())) return player.serverLevel().getBlockEntity(at) == pipe;
        }
        return false;
    }

    // Advance only the single revision written by the shared exchange. This also covers
    // the case where a later selected channel sits on the same conduit or behind it.
    // An unexpected write leaves the old identity in place, invalidating every subsequent step.
    void exchanged(CopperlineConduitEntity pipe, Row row, int delta) {
        var at = pipe.getBlockPos();
        var prior = seen.get(at);
        if (prior == null || prior.ref().get() != pipe || pipe.portRevision() != prior.revision() + 1
                || pipe.hardware().count(row.reading.key()) != row.reading.installed() + delta) return;
        seen.put(at, new Identity(prior.ref(), null, pipe.portRevision()));
    }

    /** No stored world references. Revalidate before exposing a result or spending from it. */
    boolean valid(ServerPlayer player, ProjectTableMenu session, Predicate<BlockPos> tracked) {
        var level = player.serverLevel();
        if (!current(player, session)) return false;
        for (var at : seen.keySet()) if (!matches(player, at, tracked)) return false;
        for (var row : rows) {
            var at = menu.pos().offset(row.offset);
            var key = row.reading.key();
            if (!(level.getBlockEntity(at) instanceof CopperlineConduitEntity pipe)
                    || !ConduitWorldAccess.permitted(player, at) || !ConduitWorldAccess.permitted(player, at.relative(key.arm()))
                    || !ConduitMenu.mayEditArm(player, pipe, key.arm(), key.domain())) return false;
        }
        return true;
    }
}
