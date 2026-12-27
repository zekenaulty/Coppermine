package dev.zythis.coppermine;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict;

/** One placed station's order. The menu owns the transaction. No queue survives closing that menu. */
public final class StationUpgradeOrder {
    // Leave both ends closed until the shared installation and recovery paths are ready.
    public static boolean enabled() { return false; }

    public enum Operation { SURVEY, INSTALL, RECOVER, CONFIRM, STOP }
    public enum State {
        LIST, QUOTE, WORKING, BUSY, STOPPED, CHANGED, UNCHANGED, STALE, DENIED, INELIGIBLE, UNAVAILABLE,
        MISSING_STAGE, NO_SPACE;
        static State from(Verdict verdict) { return verdict == Verdict.READY ? WORKING : valueOf(verdict.name()); }
    }

    /** Public details of a physical key, with no route, world or inventory objects. */
    public record Row(BlockPos offset, Direction arm, ConduitDomain domain, int color, int tier,
                      boolean configured, boolean active, boolean unknown, boolean ordinary) {
        static Row of(StationUpgradeSurvey.Row row) {
            var reading = row.reading();
            var key = reading.key();
            return new Row(row.offset(), key.arm(), key.domain(), key.color(), reading.installed(),
                    reading.configured(), reading.usable(), reading.signalUnknown() || row.missingSource(), row.ordinary());
        }

        /** Only a complete observation with consistent rule-level evidence can mark a key as saturated. */
        public String finding(StationExplorerSupply.Report reading, int input) {
            if (domain != ConduitDomain.ITEM || reading == null || !reading.complete() || reading.partial()
                    || reading.status() != StationExplorerSupply.Status.AVAILABLE) return null;
            String result = null;
            for (var source : reading.sources()) {
                if (!source.offset().equals(offset) || source.arm() != arm || source.channel() != color) continue;
                var next = StationExplorerSupply.finding(source, input, true);
                if (result != null && !result.equals(next)) return "mixed";
                result = next;
            }
            return result;
        }

        public boolean eligible(boolean install) {
            return ordinary && (install ? active && tier < ConduitHardware.MAX : tier > 0);
        }
    }

    /** One transport at its current tier. Mask bits retain their original survey indices. */
    public record Group(ConduitDomain domain, int tier, int keys, int active, int dormant, long mask) {
        public int fitted() { return tier == 0 ? 0 : keys; }
        public int eligible() { return Long.bitCount(mask); }
        public int excluded() { return keys - eligible(); }
        public int selected(long selection) { return Long.bitCount(selection & mask); }
    }

    public record Survey(int pipes, boolean limited, boolean unloaded, boolean hidden, List<Row> rows) {
        public Survey {
            rows = List.copyOf(rows);
            if (rows.size() > StationUpgradeSurvey.MAX_KEYS) throw new IllegalArgumentException("Too many station keys");
        }
        public boolean complete() { return !limited && !unloaded && !hidden; }

        /** Recompute on survey or operation change, never per frame. */
        public List<Group> groups(boolean install) {
            var groups = new ArrayList<Group>();
            for (var domain : ConduitDomain.values()) {
                for (int tier = 0; tier <= ConduitHardware.MAX; tier++) {
                    int keys = 0, active = 0, dormant = 0;
                    long mask = 0;
                    for (int i = 0; i < rows.size(); i++) {
                        var row = rows.get(i);
                        if (row.domain() != domain || row.tier() != tier) continue;
                        keys++;
                        if (row.active()) active++;
                        else if (tier > 0 && !row.unknown()) dormant++;
                        if (row.eligible(install)) mask |= 1L << i;
                    }
                    if (keys > 0) groups.add(new Group(domain, tier, keys, active, dormant, mask));
                }
            }
            return List.copyOf(groups);
        }

        static Survey of(StationUpgradeSurvey survey) {
            return new Survey(survey.pipes(), survey.limited(), survey.unloaded(), survey.hidden(),
                    survey.rows().stream().map(Row::of).toList());
        }

        void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(pipes).writeBoolean(limited).writeBoolean(unloaded).writeBoolean(hidden).writeByte(rows.size());
            for (var row : rows) {
                b.writeBlockPos(row.offset);
                b.writeEnum(row.arm);
                b.writeEnum(row.domain);
                b.writeByte(row.color).writeByte(row.tier).writeBoolean(row.configured)
                        .writeBoolean(row.active).writeBoolean(row.unknown).writeBoolean(row.ordinary);
            }
        }

        static Survey read(RegistryFriendlyByteBuf b) {
            int pipes = b.readVarInt();
            boolean limited = b.readBoolean(), unloaded = b.readBoolean(), hidden = b.readBoolean();
            int count = b.readUnsignedByte();
            if (count > StationUpgradeSurvey.MAX_KEYS) throw new IllegalArgumentException("Invalid station row count");
            var rows = new ArrayList<Row>(count);
            for (int i = 0; i < count; i++) rows.add(new Row(b.readBlockPos(), b.readEnum(Direction.class),
                    b.readEnum(ConduitDomain.class), b.readByte(), b.readByte(), b.readBoolean(), b.readBoolean(),
                    b.readBoolean(), b.readBoolean()));
            return new Survey(pipes, limited, unloaded, hidden, rows);
        }
    }

    public record Request(int menuId, int serial, Operation operation, long token, long mask, boolean partial)
            implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Copperline.id("station_order"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
            (b, r) -> {
                b.writeVarInt(r.menuId).writeInt(r.serial);
                b.writeEnum(r.operation);
                b.writeLong(r.token).writeLong(r.mask).writeBoolean(r.partial);
            },
            b -> new Request(b.readVarInt(), b.readInt(), b.readEnum(Operation.class), b.readLong(),
                    b.readLong(), b.readBoolean()));
        @Override public Type<Request> type() { return TYPE; }

        static void handle(Request request, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!enabled() || !(ctx.player() instanceof ServerPlayer actor)
                        || !(actor.containerMenu instanceof ProjectTableMenu menu) || menu.containerId != request.menuId)
                    return;
                var response = menu.order.accept(actor, menu, request, StationExplorer.tracked(actor));
                if (response != null) ctx.reply(response);
            });
        }
    }

    public record Report(int menuId, int serial, State state, long token, int available, int room,
                         int completed, int skipped, int remaining, Survey survey) implements CustomPacketPayload {
        static final Type<Report> TYPE = new Type<>(Copperline.id("station_order_result"));
        static final StreamCodec<RegistryFriendlyByteBuf, Report> CODEC = StreamCodec.of(
            (b, r) -> {
                b.writeVarInt(r.menuId).writeInt(r.serial);
                b.writeEnum(r.state);
                b.writeLong(r.token);
                b.writeVarInt(r.available);
                b.writeVarInt(r.room);
                b.writeByte(r.completed).writeByte(r.skipped).writeByte(r.remaining);
                if (r.state == State.LIST) r.survey.write(b);
            },
            b -> {
                int id = b.readVarInt(), serial = b.readInt();
                var state = b.readEnum(State.class);
                return new Report(id, serial, state, b.readLong(), b.readVarInt(), b.readVarInt(),
                        b.readUnsignedByte(), b.readUnsignedByte(), b.readUnsignedByte(),
                        state == State.LIST ? Survey.read(b) : null);
            });
        @Override public Type<Report> type() { return TYPE; }

        static void handle(Report response, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player().containerMenu instanceof ProjectTableMenu menu
                        && menu.containerId == response.menuId && menu.order.serial == response.serial)
                    menu.order.received = response;
            });
        }
    }

    private int serial;
    private Request confirmation;
    private Report received;
    public Report received() { return received; }
    public Request request(int menuId, Operation operation, long token, long mask, boolean partial) {
        // A repeated click or a late Stop must still accept the first click's in-flight receipt.
        if (operation == Operation.STOP) return new Request(menuId, serial, operation, token, mask, partial);
        if (confirmation != null && confirmation.menuId == menuId && confirmation.token == token
                && operation == Operation.CONFIRM)
            return new Request(menuId, confirmation.serial, operation, token, mask, partial);
        received = null;
        var request = new Request(menuId, ++serial, operation, token, mask, partial);
        confirmation = operation == Operation.CONFIRM ? request : null;
        return request;
    }

    // Server thread. Reserve execution slots on confirmation, never in the middle of a
    // purchase. Controls at most two new survey/quote/confirm operations and four steps per tick.
    private static final WeakHashMap<MinecraftServer, Budget> BUDGETS = new WeakHashMap<>();
    static final class Slot {
        private final WeakReference<StationUpgradeBatch> batch;
        int spent;

        Slot(StationUpgradeBatch batch, int tick) {
            this.batch = new WeakReference<>(batch);
            spent = tick;
        }

        boolean held(int tick) {
            var current = batch.get();
            return spent == tick || current != null && current.running();
        }
    }

    static final class Budget {
        private final List<Slot> reservations = new ArrayList<>(4);
        private int tick, used;
        Slot reserve(StationUpgradeBatch batch) {
            var slot = new Slot(batch, tick);
            reservations.add(slot);
            return slot;
        }
        boolean admit(int now, boolean confirming) {
            if (now != tick) { tick = now; used = 0; }
            if (used++ >= 2) return false;
            if (!confirming) return true;
            // Even a finished order owns its slot through the tick of its last exchange.
            reservations.removeIf(slot -> !slot.held(now));
            return reservations.size() < 4;
        }
    }

    private long nextSurvey, nextAction, busyAt = Long.MIN_VALUE;
    private Request running;
    private Slot slot;
    private Report latest;
    private long replayed = Long.MIN_VALUE;
    private StationUpgradeBatch.Progress previous;

    private static Report reply(Request request, State state, long token, StationUpgradeStock stock,
                                int remaining, Survey survey) {
        return new Report(request.menuId, request.serial, state, token, stock.available(), stock.room(),
                0, 0, remaining, survey);
    }

    private static Report refusal(Request r, State state) {
        return reply(r, state, 0, StationUpgradeBatch.Index.NONE.stock(), 0, null);
    }

    private Report busy(Request r, StationUpgradeBatch batch, long now) {
        // A Confirm can arrive on the same slow server tick that issued its quote.
        // Reply once without running a second scan. A refused payment needs a fresh quote.
        if (r.operation == Operation.CONFIRM && r.mask == 0 && !r.partial) batch.discard(r.token);
        if (busyAt == now) return null;
        busyAt = now;
        return refusal(r, State.BUSY);
    }

    Report accept(ServerPlayer actor, ProjectTableMenu menu, Request r, Predicate<BlockPos> tracked) {
        if (menu.order != this || actor.containerMenu != menu || menu.containerId != r.menuId || r.token == 0)
            return null;
        var batch = menu.explorer.edits.upgrades;
        var level = actor.serverLevel();
        long now = level.getGameTime();
        if (latest != null && r.token == latest.token && r.mask == 0 && !r.partial
                && (r.operation == Operation.CONFIRM || r.operation == Operation.STOP)) {
            if (running != null && r.operation == Operation.STOP) {
                batch.close();
                latest = receipt(running, State.STOPPED, batch.progress());
                running = null;
            } else if (now == replayed) return null;
            replayed = now;
            return latest;
        }
        if (r.operation == Operation.STOP) return null;
        if (running != null) return null;
        if (now < nextAction) return busy(r, batch, now);
        nextAction = now + 1;
        boolean read = r.operation == Operation.SURVEY;
        if (read && now < nextSurvey) return busy(r, batch, now);
        boolean confirm = r.operation == Operation.CONFIRM;
        boolean preview = !read && !confirm;
        if (preview ? !batch.selectable(r.token, r.mask) : r.mask != 0 || r.partial)
            return refusal(r, State.STALE);
        var server = level.getServer();
        var budget = BUDGETS.computeIfAbsent(server, key -> new Budget());
        if (!budget.admit(server.getTickCount(), confirm)) return busy(r, batch, now);
        if (read) {
            nextSurvey = now + 10;
            var index = batch.open(actor, menu, r.token, tracked);
            if (index.token() == 0) return refusal(r, State.STALE);
            latest = null;
            return reply(r, State.LIST, index.token(), index.stock(), 0, Survey.of(index.survey()));
        }
        if (preview) {
            var action = r.operation == Operation.INSTALL ? Action.INSTALL : Action.RECOVER;
            var quote = batch.preview(actor, menu, r.token, r.mask, action, r.partial);
            return reply(r, quote.verdict() == Verdict.READY ? State.QUOTE : State.from(quote.verdict()),
                    quote.token(), quote.stock(), quote.amount(), null);
        }
        int quoted = batch.quoted(r.token);
        var result = batch.begin(actor, menu, r.token);
        if (result != Verdict.READY) {
            // A known quote refused before its first exchange leaves every row unattempted.
            // Stock refusals keep the selection editable and report current capacity instead.
            boolean terminal = quoted != 0 && result != Verdict.MISSING_STAGE && result != Verdict.NO_SPACE;
            return reply(r, State.from(result), terminal ? r.token : 0, StationUpgradeStock.read(actor), quoted, null);
        }
        slot = budget.reserve(batch);
        running = r;
        previous = batch.progress();
        return latest = receipt(r, State.WORKING, previous);
    }

    private static Report receipt(Request r, State state, StationUpgradeBatch.Progress p) {
        return new Report(r.menuId, r.serial, state, r.token, 0, 0, p.completed(), p.skipped(), p.remaining(), null);
    }

    Report advance(ServerPlayer actor, ProjectTableMenu menu) {
        if (running == null || menu.order != this) return null;
        slot.spent = actor.serverLevel().getServer().getTickCount();
        var result = menu.explorer.edits.upgrades.tick(actor, menu);
        if (result == previous) return null;
        previous = result;
        var update = receipt(running, State.from(result.verdict()), result);
        if (result.verdict() != Verdict.READY) running = null;
        return latest = update;
    }

    void broadcast(ServerPlayer actor, ProjectTableMenu menu) {
        var report = advance(actor, menu);
        if (report != null && actor.containerMenu == menu && actor.connection != null
                && actor.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(actor, report);
    }
}
