package dev.zythis.coppermine;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;

/** One explicit set of keys from one survey on one station menu. No prepaid balance or offline work. */
final class StationUpgradeBatch {
    record Index(long token, StationUpgradeSurvey survey, StationUpgradeStock stock) {
        static final Index NONE = new Index(0, null, new StationUpgradeStock(0, 0));
    }

    record Quote(long token, long mask, Action action, StationUpgradeStock stock, Verdict verdict) {
        int amount() { return Long.bitCount(mask); }
    }

    record Progress(int completed, int skipped, int remaining, Verdict verdict) {}

    private static long serial; // Server thread. Do not reuse an earlier menu's index or quote.
    private Index index = Index.NONE;
    private Predicate<BlockPos> tracked;
    private Quote proposal;
    private long quoteExpires;
    private Action running;
    private long remaining;
    private long lastTick = Long.MIN_VALUE;
    private Progress progress = new Progress(0, 0, 0, STALE);

    boolean running() { return running != null; }
    Progress progress() { return progress; }

    boolean selectable(long token, long mask) {
        if (running != null || token == 0 || index.token != token || mask == 0) return false;
        int size = index.survey.size();
        return size == Long.SIZE || (mask >>> size) == 0;
    }

    void close() {
        if (running != null) progress = new Progress(progress.completed, 0, Long.bitCount(remaining), STALE);
        index = Index.NONE;
        tracked = null;
        proposal = null;
        running = null;
        remaining = 0;
    }

    Index open(ServerPlayer actor, ProjectTableMenu menu, long cursor, Predicate<BlockPos> tracked) {
        if (menu.explorer.edits.upgrades != this || running != null || !StationUpgrades.allowed(actor, menu))
            return Index.NONE;
        var view = menu.explorer.edits.takeForUpgrades(cursor, actor.serverLevel().getGameTime());
        if (view == null || !menu.explorer.edits.stillVisible(actor, menu, view, tracked)) return Index.NONE;
        var survey = StationUpgradeSurvey.scan(actor, menu, view.snapshot().request().branch(), tracked);
        if (!survey.valid(actor, menu, tracked)) return Index.NONE;
        this.tracked = tracked;
        return index = new Index(++serial, survey, StationUpgradeStock.read(actor));
    }

    private static Verdict stock(StationUpgradeStock stock, int amount, Action action) {
        if (action == Action.INSTALL) return stock.available() < amount ? MISSING_STAGE : READY;
        return stock.room() < amount ? NO_SPACE : READY;
    }

    // A bit selects an immutable server row. No address, part, count, new tier or channel comes from the client.
    Quote preview(ServerPlayer actor, ProjectTableMenu menu, long token, long mask, Action action,
                  boolean acceptIncompleteCoverage) {
        if (!selectable(token, mask) || action == null
                || menu.explorer.edits.upgrades != this
                || !index.survey.valid(actor, menu, tracked))
            return new Quote(0, 0, action, Index.NONE.stock, STALE);
        proposal = null;
        var inventory = StationUpgradeStock.read(actor);
        if (!index.survey.complete() && !acceptIncompleteCoverage)
            return new Quote(0, mask, action, inventory, UNAVAILABLE);
        var verdict = check(actor, menu, mask, action);
        inventory = StationUpgradeStock.read(actor);
        if (verdict == READY) verdict = stock(inventory, Long.bitCount(mask), action);
        if (verdict != READY) return new Quote(0, mask, action, inventory, verdict);
        quoteExpires = actor.serverLevel().getGameTime() + 200;
        return proposal = new Quote(++serial, mask, action, inventory, READY);
    }

    // A signal can change without advancing the conduit revision. Check every selected
    // source before accepting the order, including the last one. Recoveries need no signal.
    private Verdict check(ServerPlayer actor, ProjectTableMenu menu, long mask, Action action) {
        var survey = index.survey;
        var level = actor.serverLevel();
        if (!survey.timeFor(level.getGameTime(), Long.bitCount(mask))) return STALE;
        var rows = survey.rows();
        for (long pending = mask; pending != 0; pending &= pending - 1) {
            var row = rows.get(Long.numberOfTrailingZeros(pending));
            var reading = row.reading();
            if (!row.ordinary()) return INELIGIBLE;
            if (action == Action.INSTALL ? reading.installed() == ConduitHardware.MAX : reading.installed() == 0)
                return UNCHANGED;
            if (action == Action.INSTALL) {
                var at = menu.pos().offset(row.offset());
                if (!StationExplorer.loaded(level, at)
                        || !(level.getBlockEntity(at) instanceof CopperlineConduitEntity pipe)) return STALE;
                if (!survey.canInstall(actor, pipe, row, tracked)) return UNAVAILABLE;
            }
        }
        return index.survey == survey && survey.valid(actor, menu, tracked) ? READY : STALE;
    }

    int quoted(long token) {
        return proposal != null && proposal.token == token ? proposal.amount() : 0;
    }

    void discard(long token) {
        if (proposal != null && proposal.token == token) proposal = null;
    }

    Verdict begin(ServerPlayer actor, ProjectTableMenu menu, long token) {
        if (proposal == null || proposal.token != token) return STALE;
        var quote = proposal;
        proposal = null;
        if (menu.explorer.edits.upgrades != this
                || quoteExpires - actor.serverLevel().getGameTime() < quote.amount()
                || !index.survey.valid(actor, menu, tracked)) return STALE;
        var eligible = check(actor, menu, quote.mask, quote.action);
        if (eligible != READY) return eligible;
        var payment = stock(StationUpgradeStock.read(actor), quote.amount(), quote.action);
        if (payment != READY) return payment;
        running = quote.action;
        remaining = quote.mask;
        progress = new Progress(0, 0, quote.amount(), READY);
        return READY;
    }

    // One server tick can complete at most one operation on this menu. A rejected attempted
    // key is skipped. Leave every later row unattempted and require a new survey to continue.
    Progress tick(ServerPlayer actor, ProjectTableMenu menu) {
        long now = actor.serverLevel().getGameTime();
        if (running == null || now == lastTick) return progress;
        lastTick = now;
        int i = Long.numberOfTrailingZeros(remaining);
        var row = index.survey.rows().get(i);
        var result = exchange(actor, menu, row);
        remaining &= remaining - 1;
        boolean paid = result == CHANGED;
        boolean done = !paid || remaining == 0;
        progress = new Progress(progress.completed + (paid ? 1 : 0), paid ? 0 : 1, Long.bitCount(remaining),
                done ? result : READY);
        if (done) {
            running = null;
            close();
        }
        return progress;
    }

    private Verdict exchange(ServerPlayer actor, ProjectTableMenu menu, StationUpgradeSurvey.Row row) {
        if (menu.explorer.edits.upgrades != this || !StationUpgrades.allowed(actor, menu)
                || !IntegrationContent.mayModify(actor, menu.pos(), InteractionHand.MAIN_HAND)) return DENIED;
        var survey = index.survey;
        if (!survey.valid(actor, menu, tracked)) return STALE;
        var stock = stock(StationUpgradeStock.read(actor), Long.bitCount(remaining), running);
        if (stock != READY) return stock;
        var at = menu.pos().offset(row.offset());
        if (!(actor.serverLevel().getBlockEntity(at) instanceof CopperlineConduitEntity pipe)) return STALE;
        var key = row.reading().key();
        var offer = ConduitHardwareEdit.offer(actor, menu, pipe, key, running,
                (player, session, node, selected) -> player == actor && session == menu && node == pipe
                        && selected.equals(key) && index.survey == survey && running != null
                        && survey.reaches(player, menu, tracked, row, node)
                        && (running == Action.RECOVER || survey.sourceCurrent(player, node, row, tracked)));
        if (offer.verdict() != READY) return offer.verdict();
        var result = offer.preview().commit(actor, menu);
        if (result == CHANGED) survey.exchanged(pipe, row, running == Action.INSTALL ? 1 : -1);
        return result;
    }
}
