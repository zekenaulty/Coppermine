package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Channels view of a station or Compact Reactor (#171, #148): which faces reach a conduit network, the sixteen
 * channels on each, what this station drives and what the rest of the network drives, and a label per endpoint.
 * It also binds the station's built-in signals to endpoints (#162). The view never drives a channel itself.
 */
public final class StationChannelsMenu extends AbstractContainerMenu implements StationNavigationMenu, StationPlayerMenu {
    public static final int PLAYER_FIRST = 0, PLAYER_END = PLAYER_FIRST + 36;

    public static final int RETURN_TO_REACTOR = 1;
    private final StationSignalHost station;
    private final StationControls modules;
    private boolean reactor, snapshotSent;
    private final Player owner;
    private final StationNavigationState navigation;
    private final StationPlayerInventory personal;
    public CompoundTag snapshot = new CompoundTag();

    public static boolean open(ServerPlayer player, StationSignalHost station) {
        if (station == null || !station.canViewChannels(player)
                || !player.containerMenu.getCarried().isEmpty() || !player.inventoryMenu.getCarried().isEmpty()) return false;
        return player.openMenu(new StationMenuProvider((id, inv, p) -> new StationChannelsMenu(id, inv, station),
            Component.translatable("gui.mycraft.station_channels.title")), buf -> {
                buf.writeBlockPos(station.getBlockPos());
                if (station instanceof CompactReactorEntity) buf.writeBoolean(true);
            }).isPresent();
    }

    public StationChannelsMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, (StationSignalHost) null);
        buf.readBlockPos();
        reactor = buf.isReadable() && buf.readBoolean();
    }

    public boolean reactor() { return reactor; }

    public StationChannelsMenu(int id, Inventory inv, StationSignalHost host) {
        super(ProjectTableContent.CHANNELS_MENU.get(), id);
        station = host;
        modules = host == null ? null : host.controls();
        reactor = host instanceof CompactReactorEntity;
        var table = host instanceof ProjectTableEntity t ? t : null;
        owner = inv.player;
        for (int i = 0; i < 36; i++) {
            addSlot(StationPlayerInventory.playerSlot(inv, (i + 9) % 36, 38 + 18 * (i % 9),
                i < 27 ? 164 + 18 * (i / 9) : 222, this::playerInventory));
        }
        personal = new StationPlayerInventory(this, inv, PLAYER_FIRST,
            new StationPlayerInventory.Layout(236, 38, 164, 222, 94),
            () -> table == null ? ItemStack.EMPTY : table.portableBelt(), stack -> false);
        for (var slot : personal.slots()) addSlot(slot);
        addDataSlots(personal.data());
        navigation = StationNavigationState.forTable(this, owner, () -> table,
            () -> StationNavigationState.Destination.CHANNELS,
            destination -> destination == StationNavigationState.Destination.CHANNELS);
        addDataSlots(navigation.data());
        if (station != null && !owner.level().isClientSide) refreshSnapshot();
    }

    @Override public StationNavigationState navigation() { return navigation; }
    @Override public StationPlayerInventory playerInventory() { return personal; }

    void readSnapshot(CompoundTag next) { if (next != null) snapshot = next; }

    // Client reads of the latest view.
    public boolean linked(Face face) { return (snapshot.getInt("Links") & 1 << face.ordinal()) != 0; }
    public int observed(Face face, int channel) { return level("Observed", face, channel); }
    public int driven(Face face, int channel) { return level("Driven", face, channel); }
    public String label(Face face, int channel) {
        return snapshot.getCompound("Labels").getString(Integer.toString(StationChannels.index(face, channel)));
    }
    public boolean offers(StationSignals.Role role) { return (snapshot.getInt("SignalsOffered") & role.bit()) != 0; }
    /** The endpoint a built-in signal is bound to, or {@link StationSignals#UNBOUND}. */
    public int endpoint(StationSignals.Role role) {
        var bindings = snapshot.getIntArray("SignalBindings");
        return role.ordinal() < bindings.length ? bindings[role.ordinal()] : StationSignals.UNBOUND;
    }
    /** The built-in signal bound to an endpoint, or null. */
    public StationSignals.Role signal(int endpoint) {
        for (var role : StationSignals.Role.values()) if (endpoint(role) == endpoint) return role;
        return null;
    }
    public boolean lit(StationSignals.Role role) { return (snapshot.getInt("SignalsLit") & role.bit()) != 0; }

    /**
     * {@link Bind} codes: an installed control's output, its first input (a timer's hold, a latch's set) and its second
     * (a latch's reset). All follow the built-in signals.
     */
    public static final int CONTROL = 1000, HOLD = 2000, INPUT_B = 3000, EXTRA = 4000, CODES_END = 7000;
    /** An installed control as the view shows it, with its period if it is timed and its inputs if it has any. */
    public record ControlView(int id, StationControls.Kind kind, int number, int channel, int endpoint, boolean on,
                              int period, int input0, int input1, boolean high0, boolean high1, int[] extra, int mask, int count) {
        public int output(int pin) { return pin == 0 ? endpoint : pin <= extra.length ? extra[pin - 1] : StationSignals.UNBOUND; }
        public int outputCode(int pin) { return pin == 0 ? code() : EXTRA + (pin - 1) * CONTROL + id; }
        public int outputPin(int at) {
            if (at == StationSignals.UNBOUND) return -1;
            for (int pin = 0; pin < kind.outputs(); pin++) if (output(pin) == at) return pin;
            return -1;
        }
        public int firstOutput() {
            for (int pin = 0; pin < kind.outputs(); pin++) if (output(pin) != StationSignals.UNBOUND) return output(pin);
            return StationSignals.UNBOUND;
        }
        public String setting() { return kind.circuit.setting(period); }
        public int code() { return CONTROL + id; }
        public int inputCode(int slot) { return (slot == 0 ? HOLD : INPUT_B) + id; }
        public int holdCode() { return inputCode(0); }
        public int input(int slot) { return slot == 0 ? input0 : input1; }
        public boolean high(int slot) { return slot == 0 ? high0 : high1; }
        public int hold() { return input0; }
        public boolean held() { return timer() && high0; }
        public boolean timer() { return kind == StationControls.Kind.TIMER; }
        public boolean timed() { return kind.timed(); }
    }
    /** One input of an installed control, as the view shows it. */
    public record InputView(ControlView control, int slot) {
        public int code() { return control.inputCode(slot); }
        public boolean high() { return control.high(slot); }
    }
    public java.util.List<ControlView> controls() {
        var out = new java.util.ArrayList<ControlView>();
        for (var e : snapshot.getList("Controls", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            var t = (CompoundTag) e;
            var kind = StationControls.Kind.byKey(t.getString("Kind"));
            if (kind == null) continue;
            var inputs = t.getIntArray("Inputs");
            int a = kind.inputs > 0 && inputs.length > 0 ? inputs[0] : StationSignals.UNBOUND;
            int b = kind.inputs > 1 && inputs.length > 1 ? inputs[1] : StationSignals.UNBOUND;
            out.add(new ControlView(t.getInt("Id"), kind, t.getInt("Number"), t.getInt("Channel"), t.getInt("Endpoint"), t.getBoolean("On"),
                t.getInt("Period"), a, b, t.getBoolean("High0"), t.getBoolean("High1"),
                t.getIntArray("Extra"), t.getInt("Mask"), t.getInt("Count")));
        }
        return out;
    }
    /** The installed control whose output is bound to an endpoint, or null. */
    public ControlView control(int endpoint) {
        for (var c : controls()) if (c.outputPin(endpoint) >= 0) return c;
        return null;
    }
    /** The control input bound to an endpoint, or null. */
    public InputView input(int endpoint) {
        if (endpoint == StationSignals.UNBOUND) return null;
        for (var c : controls()) for (int slot = 0; slot < c.kind().inputs; slot++) if (c.input(slot) == endpoint) return new InputView(c, slot);
        return null;
    }
    /** The timer whose hold input is bound to an endpoint, or null. */
    public ControlView holdControl(int endpoint) {
        var in = input(endpoint);
        return in != null && in.control().timer() ? in.control() : null;
    }
    public boolean paused() { return snapshot.getBoolean("SignalPaused"); }
    private int level(String key, Face face, int channel) {
        var levels = snapshot.getByteArray(key);
        int i = StationChannels.index(face, channel);
        return i < levels.length ? levels[i] : 0;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner && (station == null ? player.level().isClientSide : station.canViewChannels(player));
    }

    /** A station on a belt or a companion: set up here, but nothing drives and nothing is operated (#213). */
    public boolean portable() { return snapshot.getBoolean("Portable"); }

    private boolean canModify(ServerPlayer sp) {
        return stillValid(sp) && sp.containerMenu == this && sp.isAlive() && !sp.isSpectator()
            && (station.portable() || IntegrationContent.mayModify(sp, station.getBlockPos(), InteractionHand.MAIN_HAND));
    }

    /** Sets or clears one endpoint's label for a player who may edit the station. */
    boolean rename(ServerPlayer sp, int endpoint, String text) {
        if (station == null || endpoint < 0 || endpoint >= StationChannels.ENDPOINTS || !canModify(sp)) {
            if (station != null && sp.containerMenu == this && stillValid(sp))
                sp.displayClientMessage(Component.translatable("gui.mycraft.project_table.no_edit"), true);
            return false;
        }
        if (!station.channels().setLabel(StationChannels.face(endpoint), endpoint & 15, text)) return false;
        broadcastChanges();
        return true;
    }

    /**
     * Puts a built-in signal ({@code code} is its role id) or an installed control ({@link #CONTROL} plus its id) on
     * one endpoint, or with -1 clears the endpoint, for a player who may edit the station.
     */
    boolean bind(ServerPlayer sp, int endpoint, int code) {
        var signal = code >= 0 && code < CONTROL ? StationSignals.Role.byId(code) : null;
        int slot = code >= EXTRA ? -1 : code >= INPUT_B ? 1 : code >= HOLD ? 0 : -1;
        int output = code >= EXTRA ? (code - EXTRA) / CONTROL + 1 : 0;
        var control = code >= CONTROL && code < CODES_END && modules != null
            ? modules.byId(code % CONTROL) : null;
        if (control != null && output >= control.kind.outputs()) control = null;
        if (slot >= 0 && control != null && slot >= control.kind.inputs) control = null;
        boolean known = code == -1 || signal != null && station != null && station.signals().offers(signal) || control != null;
        if (station == null || endpoint < 0 || endpoint >= StationChannels.ENDPOINTS || !known || !canModify(sp)) {
            if (station != null && sp.containerMenu == this && stillValid(sp))
                sp.displayClientMessage(Component.translatable("gui.mycraft.project_table.no_edit"), true);
            return false;
        }
        boolean changed = code == -1 ? station.signals().unbindAt(endpoint) | (modules != null && modules.unbindAt(endpoint))
            : control != null ? slot >= 0 ? modules.bindInput(endpoint, control, slot) : modules.bindOutput(endpoint, control, output)
            : station.signals().bind(endpoint, signal);
        if (!changed) return false;
        broadcastChanges();
        return true;
    }

    /** Sets the period of the timed part on an endpoint, by its output or an input, for a player who may edit the station. */
    boolean configure(ServerPlayer sp, int endpoint, int period) {
        return configure(sp, endpoint, period, -1);
    }
    private boolean configure(ServerPlayer sp, int endpoint, int period, int expected) {
        if (endpoint < 0 || endpoint >= StationChannels.ENDPOINTS) return false;
        var timer = modules == null ? null : modules.at(endpoint);
        if (timer == null || !timer.kind.timed() && timer.kind.circuit == null) {
            var in = modules == null ? null : modules.inputAt(endpoint);
            timer = in == null || !in.control().kind.timed() && in.control().kind.circuit == null ? null : in.control();
        }
        if (timer == null || !canModify(sp)) {
            if (station != null && sp.containerMenu == this && stillValid(sp))
                sp.displayClientMessage(Component.translatable("gui.mycraft.project_table.no_edit"), true);
            return false;
        }
        if (expected != -1 && expected != timer.id) return false;
        if (!modules.setPeriod(timer, period)) return false;
        broadcastChanges();
        return true;
    }

    /**
     * Flips a lever or latch, or presses a button, by its id, from the panel (#213). Anyone who may use the station may
     * operate its controls, as anyone may use a lever. Changing bindings needs edit rights.
     */
    boolean operate(ServerPlayer sp, int id) {
        if (modules == null || !stillValid(sp) || sp.containerMenu != this || !sp.isAlive() || sp.isSpectator()) return false;
        if (station.portable()) {
            sp.displayClientMessage(Component.translatable("gui.mycraft.station_channels.portable_refused"), true);
            return false;
        }
        var control = modules.byId(id);
        if (control == null || !modules.operate(control, sp.level().getGameTime())) return false;
        var pos = station.getBlockPos();
        sp.level().playSound(null, pos, control.kind != StationControls.Kind.BUTTON
                ? net.minecraft.sounds.SoundEvents.LEVER_CLICK : net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON,
            net.minecraft.sounds.SoundSource.BLOCKS, .3f, control.on() ? .6f : .5f);
        broadcastChanges();
        return true;
    }

    @Override
    public boolean clickMenuButton(Player p, int action) {
        if (!stillValid(p) || p.containerMenu != this || !(p instanceof ServerPlayer sp)
                || !sp.isAlive() || sp.isSpectator()) return false;
        if (action == RETURN_TO_REACTOR && station instanceof CompactReactorEntity core)
            return CompactReactorMenu.open(sp, core);
        if (StationNavigationState.handles(action)) return navigation.click(p, action);
        if (StationPlayerInventory.handlesAction(action)) return personal.click(p, action);
        return false;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player) || player instanceof ServerPlayer && player.containerMenu != this || slot >= slots.size()) return;
        if (slot >= 0 && !getSlot(slot).isActive() || personal.clicked(slot, button, type, player)) {
            broadcastChanges();
            return;
        }
        super.clicked(slot, button, type, player);
        if (!player.level().isClientSide) broadcastChanges();
    }

    @Override public boolean canDragTo(Slot slot) { return slot.isActive() && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        if (station == null || !(p instanceof ServerPlayer) || p.containerMenu != this || !stillValid(p)
                || index < 0 || index >= slots.size() || !getSlot(index).isActive()) return ItemStack.EMPTY;
        if (personal.handlesQuickMove(index)) {
            var moved = personal.quickMove(p, index, s -> moveItemStackTo(s, PLAYER_FIRST, PLAYER_END, true));
            broadcastChanges();
            return moved;
        }
        var slot = getSlot(index);
        if (!slot.mayPickup(p) || !slot.hasItem() || !personal.showingBelt()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var old = stack.copy();
        if (!personal.moveToBelt(stack)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(p, stack);
        broadcastChanges();
        return old;
    }

    private void refreshSnapshot() {
        var next = station.channels().view();
        station.signals().view(next);
        if (modules != null) modules.view(next);
        if (station.portable()) next.putBoolean("Portable", true);
        if (snapshotSent && next.equals(snapshot)) return;
        snapshot = next;
        if (owner instanceof ServerPlayer sp && sp.connection != null && sp.connection.getConnection().channel() != null
                && sp.containerMenu == this) {
            PacketDistributor.sendToPlayer(sp, new CoordinatorMenu.View(containerId, next));
            snapshotSent = true;
        }
    }

    @Override
    public void broadcastChanges() {
        personal.refresh();
        if (station != null && !owner.level().isClientSide && stillValid(owner)) refreshSnapshot();
        super.broadcastChanges();
    }

    /** What is on an endpoint as a {@link Bind} code: a signal's id, a control's or an input's code, or -1. */
    public int codeAt(int endpoint) {
        var role = signal(endpoint);
        if (role != null) return role.ordinal();
        var control = control(endpoint);
        if (control != null) return control.outputCode(control.outputPin(endpoint));
        var in = input(endpoint);
        return in == null ? -1 : in.code();
    }

    /** Compare both places the user saw. A concurrent edit must not silently move someone else's pin. */
    public Bind pendingBinding(int endpoint, int code) {
        int source = StationSignals.UNBOUND;
        var role = StationSignals.Role.byId(code);
        if (role != null) source = endpoint(role);
        else if (code >= CONTROL) {
            for (var control : controls()) {
                for (int pin = 0; pin < control.kind().outputs(); pin++)
                    if (code == control.outputCode(pin)) source = control.output(pin);
                for (int slot = 0; slot < control.kind().inputs; slot++)
                    if (code == control.inputCode(slot)) source = control.input(slot);
            }
        }
        return new Bind(containerId, endpoint, code, codeAt(endpoint), source);
    }

    boolean applyBinding(ServerPlayer player, Bind edit) {
        if (edit.menu != containerId || edit.endpoint < 0 || edit.endpoint >= StationChannels.ENDPOINTS
                || station == null || !canModify(player)) return false;
        refreshSnapshot();
        return edit.equals(pendingBinding(edit.endpoint, edit.role)) && bind(player, edit.endpoint, edit.role);
    }

    /** A built-in signal put on, or with role -1 taken off, one endpoint in the Channels view. */
    public record Bind(int menu, int endpoint, int role, int previous, int source) implements CustomPacketPayload {
        public static final Type<Bind> TYPE = new Type<>(Copperline.id("station_signal_bind"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Bind> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.menu); b.writeVarInt(p.endpoint); b.writeVarInt(p.role);
                b.writeVarInt(p.previous); b.writeVarInt(p.source); },
            b -> new Bind(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<Bind> type() { return TYPE; }
        public static void handle(Bind p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof StationChannelsMenu menu
                        && menu.containerId == p.menu) menu.applyBinding(sp, p);
            });
        }
    }

    /** A timer's new period, set from the Channels view. */
    public record Configure(int menu, int endpoint, int period, int id) implements CustomPacketPayload {
        public static final Type<Configure> TYPE = new Type<>(Copperline.id("station_control_configure"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Configure> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.menu); b.writeVarInt(p.endpoint); b.writeVarInt(p.period); b.writeVarInt(p.id); },
            b -> new Configure(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<Configure> type() { return TYPE; }
        public static void handle(Configure p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof StationChannelsMenu menu
                        && menu.containerId == p.menu && p.id > 0) menu.configure(sp, p.endpoint, p.period, p.id);
            });
        }
    }

    /** An installed control, by id, operated from the Channels panel. */
    public record Operate(int menu, int id) implements CustomPacketPayload {
        public static final Type<Operate> TYPE = new Type<>(Copperline.id("station_control_operate"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Operate> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.menu); b.writeVarInt(p.id); },
            b -> new Operate(b.readVarInt(), b.readVarInt()));
        @Override public Type<Operate> type() { return TYPE; }
        public static void handle(Operate p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof StationChannelsMenu menu
                        && menu.containerId == p.menu) menu.operate(sp, p.id);
            });
        }
    }

    /** A label typed into the Channels view. */
    public record Label(int menu, int endpoint, String text) implements CustomPacketPayload {
        public static final Type<Label> TYPE = new Type<>(Copperline.id("station_channel_label"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Label> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.menu); b.writeVarInt(p.endpoint); b.writeUtf(p.text, StationChannels.LABEL_LENGTH * 4); },
            b -> new Label(b.readVarInt(), b.readVarInt(), b.readUtf(StationChannels.LABEL_LENGTH * 4)));
        @Override public Type<Label> type() { return TYPE; }
        public static void handle(Label p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof StationChannelsMenu menu
                        && menu.containerId == p.menu) menu.rename(sp, p.endpoint, p.text);
            });
        }
    }
}
