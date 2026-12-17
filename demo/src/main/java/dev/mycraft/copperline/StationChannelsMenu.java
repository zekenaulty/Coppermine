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
 * Channels view of a placed Project Table or Advanced Refinery (#171): which faces reach a conduit network, the sixteen
 * channels on each, what this station drives and what the rest of the network drives, and a label per endpoint.
 * It also binds the station's built-in signals to endpoints (#162). The view never drives a channel itself.
 */
public final class StationChannelsMenu extends AbstractContainerMenu implements StationNavigationMenu, StationPlayerMenu {
    public static final int PLAYER_FIRST = 0, PLAYER_END = PLAYER_FIRST + 36;

    private final ProjectTableEntity table;
    private final Player owner;
    private final StationNavigationState navigation;
    private final StationPlayerInventory personal;
    public CompoundTag snapshot = new CompoundTag();

    public static boolean open(ServerPlayer player, ProjectTableEntity table) {
        if (table == null || table.isRemoved() || table.portable() || !table.stillValid(player) || !table.canOpen(player)
                || !player.containerMenu.getCarried().isEmpty()) return false;
        return player.openMenu(new StationMenuProvider((id, inv, p) -> new StationChannelsMenu(id, inv, table),
            Component.translatable("gui.mycraft.station_channels.title")), buf -> buf.writeBlockPos(table.getBlockPos())).isPresent();
    }

    public StationChannelsMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, (ProjectTableEntity) null);
        buf.readBlockPos();
    }

    public StationChannelsMenu(int id, Inventory inv, ProjectTableEntity host) {
        super(ProjectTableContent.CHANNELS_MENU.get(), id);
        table = host;
        owner = inv.player;
        for (int i = 0; i < 36; i++) {
            addSlot(StationPlayerInventory.playerSlot(inv, (i + 9) % 36, 38 + 18 * (i % 9),
                i < 27 ? 164 + 18 * (i / 9) : 222, this::playerInventory));
        }
        personal = new StationPlayerInventory(this, inv, PLAYER_FIRST,
            new StationPlayerInventory.Layout(236, 38, 164, 222, 94),
            () -> host == null ? ItemStack.EMPTY : host.portableBelt(), stack -> false);
        for (var slot : personal.slots()) addSlot(slot);
        addDataSlots(personal.data());
        navigation = StationNavigationState.forTable(this, owner, () -> this.table,
            () -> StationNavigationState.Destination.CHANNELS,
            destination -> destination == StationNavigationState.Destination.CHANNELS);
        addDataSlots(navigation.data());
        if (table != null && !owner.level().isClientSide) refreshSnapshot();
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

    /** {@link Bind} codes: an installed control's output, and a timer's hold input. Both follow the built-in signals. */
    public static final int CONTROL = 1000, HOLD = 2000;
    /** An installed control as the view shows it. A timer also has a period and a hold input. */
    public record ControlView(int id, StationControls.Kind kind, int number, int channel, int endpoint, boolean on,
                              int period, int hold, boolean held) {
        public int code() { return CONTROL + id; }
        public int holdCode() { return HOLD + id; }
        public boolean timer() { return kind == StationControls.Kind.TIMER; }
    }
    public java.util.List<ControlView> controls() {
        var out = new java.util.ArrayList<ControlView>();
        for (var e : snapshot.getList("Controls", net.minecraft.nbt.Tag.TAG_COMPOUND)) {
            var t = (CompoundTag) e;
            var kind = switch (t.getString("Kind")) {
                case "button" -> StationControls.Kind.BUTTON;
                case "timer" -> StationControls.Kind.TIMER;
                default -> StationControls.Kind.LEVER;
            };
            out.add(new ControlView(t.getInt("Id"), kind, t.getInt("Number"), t.getInt("Channel"), t.getInt("Endpoint"), t.getBoolean("On"),
                t.getInt("Period"), kind == StationControls.Kind.TIMER ? t.getInt("Hold") : StationSignals.UNBOUND, t.getBoolean("Held")));
        }
        return out;
    }
    /** The installed control whose output is bound to an endpoint, or null. */
    public ControlView control(int endpoint) {
        for (var c : controls()) if (c.endpoint() == endpoint) return c;
        return null;
    }
    /** The timer whose hold input is bound to an endpoint, or null. */
    public ControlView holdControl(int endpoint) {
        for (var c : controls()) if (c.timer() && c.hold() == endpoint) return c;
        return null;
    }
    public boolean paused() { return snapshot.getBoolean("SignalPaused"); }
    private int level(String key, Face face, int channel) {
        var levels = snapshot.getByteArray(key);
        int i = StationChannels.index(face, channel);
        return i < levels.length ? levels[i] : 0;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner && (table == null ? player.level().isClientSide
            : !table.isRemoved() && !table.portable() && table.stillValid(player) && table.canOpen(player));
    }

    private boolean canModify(ServerPlayer sp) {
        return stillValid(sp) && sp.containerMenu == this && sp.isAlive() && !sp.isSpectator()
            && IntegrationContent.mayModify(sp, table.getBlockPos(), InteractionHand.MAIN_HAND);
    }

    /** Sets or clears one endpoint's label for a player who may edit the station. */
    boolean rename(ServerPlayer sp, int endpoint, String text) {
        if (table == null || endpoint < 0 || endpoint >= StationChannels.ENDPOINTS || !canModify(sp)) {
            if (table != null && sp.containerMenu == this && stillValid(sp))
                sp.displayClientMessage(Component.translatable("gui.mycraft.project_table.no_edit"), true);
            return false;
        }
        if (!table.channels.setLabel(StationChannels.face(endpoint), endpoint & 15, text)) return false;
        broadcastChanges();
        return true;
    }

    /**
     * Puts a built-in signal ({@code code} is its role id) or an installed control ({@link #CONTROL} plus its id) on
     * one endpoint, or with -1 clears the endpoint, for a player who may edit the station.
     */
    boolean bind(ServerPlayer sp, int endpoint, int code) {
        var signal = code >= 0 && code < CONTROL ? StationSignals.Role.byId(code) : null;
        boolean hold = code >= HOLD;
        var control = code >= CONTROL && table != null ? table.controls.byId(code - (hold ? HOLD : CONTROL)) : null;
        if (hold && control != null && control.kind != StationControls.Kind.TIMER) control = null;
        boolean known = code == -1 || signal != null && table != null && table.signals.offers(signal) || control != null;
        if (table == null || endpoint < 0 || endpoint >= StationChannels.ENDPOINTS || !known || !canModify(sp)) {
            if (table != null && sp.containerMenu == this && stillValid(sp))
                sp.displayClientMessage(Component.translatable("gui.mycraft.project_table.no_edit"), true);
            return false;
        }
        boolean changed = code == -1 ? table.signals.unbindAt(endpoint) | table.controls.unbindAt(endpoint)
            : control != null ? hold ? table.controls.bindHold(endpoint, control) : table.controls.bind(endpoint, control)
            : table.signals.bind(endpoint, signal);
        if (!changed) return false;
        broadcastChanges();
        return true;
    }

    /** Sets the period of the timer on an endpoint, by its output or its hold, for a player who may edit the station. */
    boolean configure(ServerPlayer sp, int endpoint, int period) {
        var timer = table == null ? null : table.controls.at(endpoint);
        if (timer == null || timer.kind != StationControls.Kind.TIMER) timer = table == null ? null : table.controls.holdAt(endpoint);
        if (timer == null || !canModify(sp)) {
            if (table != null && sp.containerMenu == this && stillValid(sp))
                sp.displayClientMessage(Component.translatable("gui.mycraft.project_table.no_edit"), true);
            return false;
        }
        if (!table.controls.setPeriod(timer, period)) return false;
        broadcastChanges();
        return true;
    }

    /**
     * Flips the lever or presses the button bound to an endpoint. Anyone who may use the station may operate its
     * controls, as anyone may use a lever. Changing bindings needs edit rights.
     */
    boolean operate(ServerPlayer sp, int endpoint) {
        if (table == null || !stillValid(sp) || sp.containerMenu != this || !sp.isAlive() || sp.isSpectator()) return false;
        var control = table.controls.at(endpoint);
        if (control == null || !table.controls.operate(control, sp.level().getGameTime())) return false;
        var pos = table.getBlockPos();
        sp.level().playSound(null, pos, control.kind == StationControls.Kind.LEVER
                ? net.minecraft.sounds.SoundEvents.LEVER_CLICK : net.minecraft.sounds.SoundEvents.STONE_BUTTON_CLICK_ON,
            net.minecraft.sounds.SoundSource.BLOCKS, .3f, control.on() ? .6f : .5f);
        broadcastChanges();
        return true;
    }

    @Override
    public boolean clickMenuButton(Player p, int action) {
        if (!stillValid(p) || p.containerMenu != this || !(p instanceof ServerPlayer sp)
                || !sp.isAlive() || sp.isSpectator()) return false;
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
        if (table == null || !(p instanceof ServerPlayer) || p.containerMenu != this || !stillValid(p)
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
        var next = table.channels.view();
        table.signals.view(next);
        table.controls.view(next);
        if (next.equals(snapshot)) return;
        snapshot = next;
        if (owner instanceof ServerPlayer sp && sp.connection != null && sp.connection.getConnection().channel() != null
                && sp.containerMenu == this) {
            PacketDistributor.sendToPlayer(sp, new CoordinatorMenu.View(containerId, next));
        }
    }

    @Override
    public void broadcastChanges() {
        personal.refresh();
        if (table != null && !owner.level().isClientSide && stillValid(owner)) refreshSnapshot();
        super.broadcastChanges();
    }

    /** A built-in signal put on, or with role -1 taken off, one endpoint in the Channels view. */
    public record Bind(int menu, int endpoint, int role) implements CustomPacketPayload {
        public static final Type<Bind> TYPE = new Type<>(Copperline.id("station_signal_bind"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Bind> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.menu); b.writeVarInt(p.endpoint); b.writeVarInt(p.role); },
            b -> new Bind(b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<Bind> type() { return TYPE; }
        public static void handle(Bind p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof StationChannelsMenu menu
                        && menu.containerId == p.menu) menu.bind(sp, p.endpoint, p.role);
            });
        }
    }

    /** A timer's new period, set from the Channels view. */
    public record Configure(int menu, int endpoint, int period) implements CustomPacketPayload {
        public static final Type<Configure> TYPE = new Type<>(Copperline.id("station_control_configure"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Configure> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.menu); b.writeVarInt(p.endpoint); b.writeVarInt(p.period); },
            b -> new Configure(b.readVarInt(), b.readVarInt(), b.readVarInt()));
        @Override public Type<Configure> type() { return TYPE; }
        public static void handle(Configure p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof StationChannelsMenu menu
                        && menu.containerId == p.menu) menu.configure(sp, p.endpoint, p.period);
            });
        }
    }

    /** The lever or button on one endpoint operated from the Channels view. */
    public record Operate(int menu, int endpoint) implements CustomPacketPayload {
        public static final Type<Operate> TYPE = new Type<>(Copperline.id("station_control_operate"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Operate> CODEC = StreamCodec.of(
            (b, p) -> { b.writeVarInt(p.menu); b.writeVarInt(p.endpoint); },
            b -> new Operate(b.readVarInt(), b.readVarInt()));
        @Override public Type<Operate> type() { return TYPE; }
        public static void handle(Operate p, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof StationChannelsMenu menu
                        && menu.containerId == p.menu) menu.operate(sp, p.endpoint);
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
