package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict;

/** One local view, optional one-shot measurement and one explicit confirmation per open menu. */
public final class ConduitStagePanel {
    public enum Step { LOOK, MEASURE, INSTALL, RECOVER, CONFIRM, BACK }
    public enum State { VIEW, SAMPLING, MEASURED, UNKNOWN, READY, INSTALLED, RETURNED, STALE,
                        DENIED, INELIGIBLE, UNAVAILABLE, MISSING_STAGE, NO_SPACE, UNCHANGED }
    public enum Source { NO_RULE, IDLE, SIGNAL_UNKNOWN, BASE, MAXIMUM, UNMEASURED }

    public record Request(int menuId, long serial, int face, int tab, int color, Step step, UUID token)
            implements CustomPacketPayload {
        static final Type<Request> TYPE = new Type<>(Copperline.id("conduit_stages"));
        static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = StreamCodec.of(
                (b, q) -> {
                    b.writeVarInt(q.menuId).writeLong(q.serial).writeByte(q.face).writeByte(q.tab).writeByte(q.color);
                    b.writeEnum(q.step);
                    b.writeNullable(q.token, (buf, id) -> buf.writeUUID(id));
                }, b -> new Request(b.readVarInt(), b.readLong(), b.readByte(), b.readByte(), b.readByte(),
                        b.readEnum(Step.class), b.readNullable(buf -> buf.readUUID())));

        @Override public Type<Request> type() { return TYPE; }

        static void handle(Request request, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer actor && actor.containerMenu instanceof ConduitMenu menu) {
                    var answer = menu.panel.process(actor, request);
                    if (answer != null) context.reply(answer);
                }
            });
        }
    }

    /** No addresses, arbitrary stack data, labels or inventory contents leave the server. */
    public record Sample(int ticks, int arm, int color, int full, int deferred, Item product, int waiting,
                         int shipped, boolean split) {
        private void write(RegistryFriendlyByteBuf b) {
            b.writeVarInt(ticks).writeVarInt(arm).writeVarInt(color).writeVarInt(full).writeVarInt(deferred);
            b.writeBoolean(product != null);
            if (product != null) {
                b.writeResourceLocation(BuiltInRegistries.ITEM.getKey(product));
                b.writeVarInt(waiting).writeVarInt(shipped).writeBoolean(split);
            }
        }

        private static Sample read(RegistryFriendlyByteBuf b) {
            int ticks = b.readVarInt(), arm = b.readVarInt(), color = b.readVarInt();
            int full = b.readVarInt(), deferred = b.readVarInt();
            if (!b.readBoolean()) return new Sample(ticks, arm, color, full, deferred, null, 0, 0, false);
            return new Sample(ticks, arm, color, full, deferred, BuiltInRegistries.ITEM.get(b.readResourceLocation()),
                    b.readVarInt(), b.readVarInt(), b.readBoolean());
        }
    }

    public record Reply(int menuId, long serial, State state, Source source, int installed, int fittedMask,
                        UUID token, Sample sample) implements CustomPacketPayload {
        static final Type<Reply> TYPE = new Type<>(Copperline.id("conduit_stages_result"));
        static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.of(
                (b, r) -> {
                    b.writeVarInt(r.menuId).writeLong(r.serial);
                    b.writeEnum(r.state);
                    b.writeEnum(r.source);
                    b.writeByte(r.installed).writeShort(r.fittedMask);
                    b.writeNullable(r.token, (buf, id) -> buf.writeUUID(id));
                    b.writeBoolean(r.sample != null);
                    if (r.sample != null) r.sample.write(b);
                }, b -> new Reply(b.readVarInt(), b.readLong(), b.readEnum(State.class), b.readEnum(Source.class),
                        b.readUnsignedByte(), b.readUnsignedShort(), b.readNullable(buf -> buf.readUUID()),
                        b.readBoolean() ? Sample.read(b) : null));

        @Override public Type<Reply> type() { return TYPE; }

        static void handle(Reply response, IPayloadContext context) {
            context.enqueueWork(() -> {
                if (context.player().containerMenu instanceof ConduitMenu menu && menu.containerId == response.menuId)
                    menu.panel.received = response;
            });
        }
    }

    private final ConduitMenu menu;
    private Reply received;
    private Request selection, measuring;
    private long due;
    private Source source;
    private int installed, mask;
    private Action quoted;

    ConduitStagePanel(ConduitMenu menu) { this.menu = menu; }

    public Reply received() { return received; }

    void reset() {
        selection = measuring = null;
        quoted = null;
        menu.stages.clear();
    }

    private boolean same(Request q) {
        return selection != null && selection.face == menu.face && selection.tab == menu.tab
                && menu.blockFace == -1 && q.face == selection.face && q.tab == selection.tab
                && q.color == selection.color;
    }

    private Reply reply(Request q, State state) {
        if (state == State.STALE || state == State.DENIED || state == State.INELIGIBLE) {
            reset();
            return new Reply(q.menuId, q.serial, state, Source.UNMEASURED, 0, 0, null, null);
        }
        return new Reply(q.menuId, q.serial, state, source, installed, mask, null, null);
    }

    private State result(Verdict verdict) {
        return switch (verdict) {
            case READY -> State.READY;
            case DENIED -> State.DENIED;
            case INELIGIBLE -> State.INELIGIBLE;
            case UNAVAILABLE -> State.UNAVAILABLE;
            case MISSING_STAGE -> State.MISSING_STAGE;
            case NO_SPACE -> State.NO_SPACE;
            case UNCHANGED -> State.UNCHANGED;
            case CHANGED, STALE -> State.STALE;
        };
    }

    Reply process(ServerPlayer actor, Request q) {
        if (actor.containerMenu != menu || q.menuId != menu.containerId) return null;
        if (q.step == Step.BACK) {
            reset();
            return null;
        }
        if ((q.step == Step.CONFIRM) != (q.token != null)) return reply(q, State.STALE);
        if (q.step == Step.LOOK || q.step == Step.MEASURE) {
            reset();
            if (menu.conduit == null || !menu.conduit.getBlockState().is(SolarThermalContent.CONDUIT.get()))
                return reply(q, State.INELIGIBLE);
            var view = menu.stages.select(actor, q.face, q.tab, q.color);
            if (view == null) return reply(q, State.DENIED);
            var reading = view.reading();
            selection = q;
            mask = view.fittedMask();
            installed = reading.installed();
            source = !reading.configured() ? Source.NO_RULE
                    : reading.signalUnknown() ? Source.SIGNAL_UNKNOWN
                    : !menu.stages.hasSource(actor) ? Source.UNMEASURED
                    : !reading.usable() ? Source.IDLE
                    : menu.stages.canBoost(actor) ? Source.MAXIMUM : Source.BASE;
            if (q.step == Step.LOOK) return reply(q, State.VIEW);
            if (source == Source.UNMEASURED || !menu.stages.sample(actor)) return reply(q, State.UNKNOWN);
            measuring = q;
            // Count the next 20 whole ticks. The last one becomes readable on tick 21.
            due = actor.serverLevel().getGameTime() + 21;
            return reply(q, State.SAMPLING);
        }
        if (!same(q) || measuring != null) return reply(q, State.STALE);
        if (q.step == Step.CONFIRM) {
            if (quoted == null || quoted == Action.INSTALL && !menu.stages.canBoost(actor)) return reply(q, State.STALE);
            var action = quoted;
            var outcome = menu.stages.confirm(actor, q.token);
            reset();
            if (outcome != Verdict.CHANGED) return reply(q, result(outcome));
            installed += action == Action.INSTALL ? 1 : -1;
            int bit = 1 << Math.max(0, q.color);
            mask = installed > 0 ? mask | bit : mask & ~bit;
            return reply(q, action == Action.INSTALL ? State.INSTALLED : State.RETURNED);
        }
        Action action = q.step == Step.INSTALL ? Action.INSTALL : Action.RECOVER;
        if (action == Action.INSTALL && !menu.stages.canBoost(actor)) return reply(q, State.STALE);
        var offer = menu.stages.preview(actor, q.face, q.tab, q.color, action);
        quoted = offer.verdict() == Verdict.READY ? action : null;
        if (quoted == null) return reply(q, result(offer.verdict()));
        return new Reply(q.menuId, q.serial, State.READY, source, installed, mask, offer.token(), null);
    }

    /** A single delayed reply via the normal menu broadcast. No polling packets or global player tracking. */
    Reply finish(ServerPlayer actor) {
        if (measuring == null || actor.serverLevel().getGameTime() < due) return null;
        var q = measuring;
        measuring = null;
        if (!same(q) || !menu.stages.hasSource(actor)) return reply(q, State.STALE);
        var report = menu.stages.report(actor);
        if (report == null) return reply(q, State.UNKNOWN);
        var sample = new Sample(report.ticks(), report.armDelivered(), report.colorDelivered(), report.full(),
                report.deferred(), report.item(), report.stocked(), report.delivered(), report.trySplit());
        return new Reply(q.menuId, q.serial, State.MEASURED, source, installed, mask, null, sample);
    }
}
