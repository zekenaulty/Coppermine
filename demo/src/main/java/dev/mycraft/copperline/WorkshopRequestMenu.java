package dev.mycraft.copperline;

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
 * Request view of an Advanced Refinery's workbench (#165). The viewer picks a target (a JEI drag or a sample on the
 * cursor, never consumed) and a quantity; the server keeps a read-only {@link WorkshopRequest.Plan} of what the order
 * would take. Request submits an ordinary finite Coordinator order only after the server explains it again.
 */
public final class WorkshopRequestMenu extends AbstractContainerMenu implements StationNavigationMenu, StationPlayerMenu {
    public static final int SUBMIT = 1, TARGET_FROM_CARRIED = 2, CLEAR = 3;
    public static final int PLAYER_FIRST = 0, PLAYER_END = PLAYER_FIRST + 36;
    private final Player viewer;
    private final ProjectTableEntity station;
    private final StationNavigationState navigation;
    private final StationPlayerInventory personal;
    private boolean noticeOk;
    public final ItemStack initialTarget;
    private ItemStack target;
    private int quantity = 1;
    private String notice = "";
    private long lastOrder;
    private int receipt;
    private boolean dirty = true;
    private long nextPlan;
    private CompoundTag plan = new CompoundTag();
    public CompoundTag snapshot = new CompoundTag();

    static boolean open(ServerPlayer player, ProjectTableEntity table, ItemStack sample) {
        if (table == null || table.isRemoved() || !table.stillValid(player) || !table.canOpen(player)
                || !player.containerMenu.getCarried().isEmpty() || !WorkshopRequest.unavailable(table).isEmpty()) return false;
        var target = sample == null || sample.isEmpty() ? ItemStack.EMPTY : sample.getItem().getDefaultInstance();
        return player.openMenu(new StationMenuProvider((id, inv, p) -> new WorkshopRequestMenu(id, inv, table, target),
            Component.literal("Request")), buf -> {
                buf.writeBlockPos(table.getBlockPos());
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, target);
            }).isPresent();
    }

    public WorkshopRequestMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, skip(buf), ItemStack.OPTIONAL_STREAM_CODEC.decode(buf));
    }
    private static ProjectTableEntity skip(RegistryFriendlyByteBuf buf) { buf.readBlockPos(); return null; }

    WorkshopRequestMenu(int id, Inventory inv, ProjectTableEntity host, ItemStack sample) {
        super(CoordinatorContent.REQUEST.get(), id);
        station = host;
        viewer = inv.player;
        initialTarget = sample.copy();
        target = sample.copy();
        for (int i = 0; i < 36; i++) {
            addSlot(StationPlayerInventory.playerSlot(inv, (i + 9) % 36, 38 + 18 * (i % 9),
                i < 27 ? 158 + 18 * (i / 9) : 216, this::playerInventory));
        }
        personal = new StationPlayerInventory(this, inv, PLAYER_FIRST,
            new StationPlayerInventory.Layout(236, 38, 158, 216, 92),
            () -> host == null ? ItemStack.EMPTY : host.portableBelt(), stack -> false);
        for (var slot : personal.slots()) addSlot(slot);
        addDataSlots(personal.data());
        navigation = StationNavigationState.forTable(this, viewer, () -> station,
            () -> StationNavigationState.Destination.PRODUCTION, destination -> false);
        addDataSlots(navigation.data());
    }

    public static int maxQuantity() { return WorkshopRequest.MAX_QUANTITY; }

    @Override public StationNavigationState navigation() { return navigation; }
    @Override public StationPlayerInventory playerInventory() { return personal; }

    @Override public boolean stillValid(Player player) {
        return player == viewer && (station == null ? player.level().isClientSide
            : !station.isRemoved() && station.stillValid(player) && station.canOpen(player)
              && StationNavigationState.refinery(station) != null);
    }

    @Override public boolean canDragTo(Slot slot) { return slot.isActive() && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }

    /** Shift-click only moves between the inventory and a worn belt: a sample is never taken into the station. */
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (station == null || !(player instanceof ServerPlayer) || player.containerMenu != this || !stillValid(player)
                || index < 0 || index >= slots.size() || !getSlot(index).isActive()) return ItemStack.EMPTY;
        if (personal.handlesQuickMove(index)) {
            var moved = personal.quickMove(player, index, s -> moveItemStackTo(s, PLAYER_FIRST, PLAYER_END, true));
            broadcastChanges();
            return moved;
        }
        var slot = getSlot(index);
        if (!slot.mayPickup(player) || !slot.hasItem() || !personal.showingBelt()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var old = stack.copy();
        if (!personal.moveToBelt(stack)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(player, stack);
        broadcastChanges();
        return old;
    }

    @Override public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player) || player instanceof ServerPlayer && player.containerMenu != this || slot >= slots.size()) return;
        if (slot >= 0 && !getSlot(slot).isActive() || personal.clicked(slot, button, type, player)) {
            broadcastChanges();
            return;
        }
        super.clicked(slot, button, type, player);
        if (!player.level().isClientSide) broadcastChanges();
    }

    /** A draft from the client: an empty sample keeps the current target and only changes the quantity. */
    void draft(ItemStack sample, int units) { select(sample == null || sample.isEmpty() ? target : sample, units); }

    void select(ItemStack sample, int units) {
        var next = sample == null || sample.isEmpty() ? ItemStack.EMPTY : sample.getItem().getDefaultInstance();
        int amount = WorkshopRequest.clampQuantity(units);
        if (ItemStack.isSameItem(next, target) && next.isEmpty() == target.isEmpty() && amount == quantity) return;
        target = next;
        quantity = amount;
        notice = "";
        noticeOk = false;
        dirty = true;
        broadcastChanges();
    }

    @Override public boolean clickMenuButton(Player player, int button) {
        if (!(player instanceof ServerPlayer sp) || sp.containerMenu != this || !stillValid(sp)) return false;
        if (StationNavigationState.handles(button)) return navigation.click(player, button);
        if (StationPlayerInventory.handlesAction(button)) return personal.click(player, button);
        if (button == TARGET_FROM_CARRIED) {
            if (getCarried().isEmpty()) return false;
            select(getCarried(), quantity);
            return true;
        }
        if (button == CLEAR) { select(ItemStack.EMPTY, 1); return true; }
        if (button != SUBMIT || !getCarried().isEmpty() || target.isEmpty()) return false;
        if (!station.portable() && !IntegrationContent.mayModify(sp, station.getBlockPos(), InteractionHand.MAIN_HAND)) {
            notice = "You do not have permission to change station orders.";
            noticeOk = false;
        } else {
            var result = WorkshopRequest.submit(sp, station, target, quantity);
            notice = result.message();
            lastOrder = result.order();
            noticeOk = result.order() > 0;
        }
        receipt++;
        dirty = true;
        broadcastChanges();
        return true;
    }

    @Override public void broadcastChanges() {
        personal.refresh();
        super.broadcastChanges();
        if (!(viewer instanceof ServerPlayer player) || player.containerMenu != this || !stillValid(player)) return;
        long tick = player.level().getGameTime();
        // Previews never run per frame: on a change, then once a second for stock and crew movements.
        if (dirty || tick >= nextPlan) {
            plan = WorkshopRequest.explain(player.serverLevel(), station, target, quantity,
                IntegrationPlan.Mastery.earned(player)).save(player.registryAccess());
            dirty = false;
            nextPlan = tick + 20;
        }
        var data = plan.copy();
        if (!target.isEmpty()) data.put("Target", target.save(player.registryAccess()));
        data.putInt("Quantity", quantity);
        data.putInt("MaxQuantity", WorkshopRequest.MAX_QUANTITY);
        data.putString("Notice", notice);
        data.putBoolean("NoticeOk", noticeOk);
        data.putLong("Order", lastOrder);
        data.putInt("Receipt", receipt);
        var book = station.coordinator();
        data.putInt("Queued", book.size());
        data.putInt("Capacity", book.limit());
        if (!data.equals(snapshot)) {
            snapshot = data;
            if (player.connection != null && player.connection.getConnection().channel() != null)
                PacketDistributor.sendToPlayer(player, new CoordinatorMenu.View(containerId, data));
        }
    }

    /**
     * A target or quantity from the client. On the workbench it opens the request view with that target, which is
     * how a JEI drag onto the workbench's Request button arrives; on the request view it updates the draft.
     */
    public record Pick(int menu, ItemStack target, int quantity) implements CustomPacketPayload {
        static final Type<Pick> TYPE = new Type<>(Copperline.id("request_pick"));
        static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.of((b, pick) -> {
            b.writeVarInt(pick.menu);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(b, pick.target);
            b.writeVarInt(pick.quantity);
        }, b -> new Pick(b.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readVarInt()));
        @Override public Type<Pick> type() { return TYPE; }
        static void handle(Pick msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if (!(ctx.player() instanceof ServerPlayer sp) || sp.containerMenu.containerId != msg.menu) return;
                if (sp.containerMenu instanceof WorkshopRequestMenu request) request.draft(msg.target, msg.quantity);
                else if (sp.containerMenu instanceof ProjectTableMenu bench) bench.openRequest(sp, msg.target);
            });
        }
    }
}
