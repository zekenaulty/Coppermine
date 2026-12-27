package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;

import static dev.zythis.coppermine.ConduitHardware.Key;
import static dev.zythis.coppermine.ConduitHardwareEdit.*;

/** Local menu selection. There is at most one outstanding, single-use stage quote per open menu. */
final class ConduitStageSession {
    private final ConduitMenu menu;
    private Key selected;
    private long selectedRevision;
    private Preview pending;
    private UUID token;
    private ConduitStageOrder order;
    private Source source;

    ConduitStageSession(ConduitMenu menu) {
        this.menu = menu;
    }

    void clear() {
        if (order != null) order.close();
        order = null;
        selected = null;
        source = null;
        pending = null;
        token = null;
    }

    // This mask includes dormant hardware on the selected arm, including channels with no remaining rule.
    record Selection(Reading reading, int fittedMask) {}
    record Quote(Verdict verdict, UUID token) {}

    private boolean matches(ServerPlayer actor, Key key) {
        var node = menu.conduit;
        return node != null && actor.containerMenu == menu && menu.blockFace == -1
                && key.arm() == menu.side() && key.domain() == menu.domain()
                && node.getLevel() == actor.serverLevel() && !node.isRemoved()
                && ConduitWorldAccess.permitted(actor, menu.pos)
                && ConduitWorldAccess.permitted(actor, menu.pos.relative(key.arm()))
                && node.getBlockState().is(SolarThermalContent.CONDUIT.get()) && menu.editable(actor);
    }

    /** The face and tab are echoed by the client to reject late requests after navigation. */
    Selection select(ServerPlayer actor, int face, int tab, int channel) {
        clear();
        if (actor.containerMenu != menu || face != menu.face || tab != menu.tab
                || face < 0 || face >= 6 || tab < 0 || tab >= 3) return null;
        boolean energy = menu.domain() == ConduitDomain.ENERGY;
        if (energy ? channel != -1 : channel < 0 || channel >= 16) return null;
        var key = new Key(menu.side(), menu.domain(), channel);
        if (!matches(actor, key)) return null;
        var node = menu.conduit;
        long before = node.portRevision();
        var pin = ConduitHardwareEdit.source(actor, node, key);
        var reading = inspect(actor, node, key, pin);
        if (pin != null && !pin.current(actor, node, key)) return null;
        if (!matches(actor, key) || node.portRevision() != before) return null;
        int mask = 0;
        for (var installed : node.hardware().installed()) {
            var slot = installed.key();
            if (slot.arm() == key.arm() && slot.domain() == key.domain())
                mask |= 1 << (energy ? 0 : slot.color());
        }
        selected = key;
        source = pin;
        selectedRevision = before;
        return new Selection(reading, mask);
    }

    boolean hasSource(ServerPlayer actor) {
        return selected != null && matches(actor, selected) && source != null
                && source.current(actor, menu.conduit, selected) && selectedRevision == menu.conduit.portRevision();
    }

    boolean canBoost(ServerPlayer actor) {
        return selected != null && matches(actor, selected) && selectedRevision == menu.conduit.portRevision()
                && ConduitHardwareEdit.canBoost(actor, menu.conduit, selected, source)
                && selectedRevision == menu.conduit.portRevision();
    }

    boolean sample(ServerPlayer actor) {
        if (order != null) order.close();
        order = null;
        var key = selected;
        if (key == null || !matches(actor, key) || menu.conduit.portRevision() != selectedRevision) return false;
        order = ConduitStageOrder.open(actor, menu.conduit, key, 20);
        return order != null;
    }

    ConduitStageOrder.Report report(ServerPlayer actor) {
        if (order == null || selected == null || !matches(actor, selected)
                || menu.conduit.portRevision() != selectedRevision) return null;
        var result = order.read(actor);
        if (result != null) {
            order.close();
            order = null;
        }
        return result;
    }

    Quote preview(ServerPlayer actor, int face, int tab, int channel, Action action) {
        pending = null;
        token = null;
        var key = selected;
        if (key == null || face != menu.face || tab != menu.tab || channel != key.color()
                || action == null || !matches(actor, key) || menu.conduit.portRevision() != selectedRevision) {
            clear();
            return new Quote(Verdict.STALE, null);
        }
        var offer = offer(actor, menu, menu.conduit, key, action, (player, raw, node, slot) ->
                raw == menu && node == menu.conduit && slot.equals(selected) && menu.blockFace == -1
                        && menu.side() == slot.arm() && menu.domain() == slot.domain() && menu.editable(player)
                        && (action == Action.RECOVER || source != null && source.current(player, node, slot)));
        if (offer.verdict() == Verdict.READY && (key != selected || menu.conduit.portRevision() != selectedRevision)) {
            clear();
            return new Quote(Verdict.STALE, null);
        }
        if (offer.verdict() == Verdict.READY) {
            pending = offer.preview();
            token = UUID.randomUUID();
        }
        return new Quote(offer.verdict(), token);
    }

    /** The client cannot supply the charge, requested action or a replacement destination at commit. */
    Verdict confirm(ServerPlayer actor, UUID id) {
        var quote = pending;
        var expected = token;
        pending = null;
        token = null;
        if (quote == null || !expected.equals(id)) {
            clear();
            return Verdict.STALE;
        }
        try {
            return quote.commit(actor, menu);
        } finally {
            clear();
        }
    }
}
