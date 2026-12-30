package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Per-viewer draft and readouts. Only an explicit Save changes the station's orders. */
public final class CoordinatorMenu extends AbstractContainerMenu implements StationNavigationMenu {
    public enum Action { INSPECT, SAVE, PAUSE, RESUME, REMOVE, SEND_ONCE, UNDO_SEND }
    private final Player viewer;
    public final boolean onBelt;
    public final ItemStack initialTarget;
    private final BlockPos pos;
    private final ProjectTableEntity station;
    private final StationNavigationState navigation;
    private ItemStack inspected = ItemStack.EMPTY;
    private List<ResourceLocation> variants = List.of();
    private String notice = "";
    private long savedId;
    private int saveReceipt;
    // Only an explicit Edit can act on the quoted server-side pair.
    public static final int TRIP = 1, LEAVE_TRIP = 2;
    private ExpeditionPreview trip;
    private long selectedOrder;
    private long nextUpdate;
    public CompoundTag snapshot = new CompoundTag();

    public CoordinatorMenu(int id, Inventory inv, RegistryFriendlyByteBuf buffer) {
        this(id, inv, buffer.readBlockPos(), null,buffer.isReadable()&&buffer.readBoolean(),
                buffer.isReadable()?ItemStack.OPTIONAL_STREAM_CODEC.decode(buffer):ItemStack.EMPTY);
    }
    CoordinatorMenu(int id, Inventory inv, BlockPos pos, ProjectTableEntity station) {
        this(id,inv,pos,station,false,ItemStack.EMPTY);
    }
    CoordinatorMenu(int id,Inventory inv,BlockPos pos,ProjectTableEntity station,boolean onBelt,ItemStack target){
        super(CoordinatorContent.MENU.get(), id);
        this.onBelt=onBelt;initialTarget=target;
        if(station!=null&&!target.isEmpty()){
            inspected=target;
            variants=WorkshopCoordinator.variants(((ServerPlayer)inv.player).serverLevel(),target);
        }
        this.pos = pos;
        this.station = station;
        this.viewer = inv.player;
        for (int i = 0; i < 9; i++) addSlot(new Slot(inv, i, 26 + 18*i, 200));
        navigation=StationNavigationState.forTable(this,viewer,()->station,
            ()->onBelt&&station!=null&&!station.hasModule(StationModule.COORDINATOR)
                ?StationNavigationState.Destination.GOLEMS:StationNavigationState.Destination.PRODUCTION,
            destination->destination==StationNavigationState.Destination.PRODUCTION);
        addDataSlots(navigation.data());
    }
    @Override public StationNavigationState navigation(){return navigation;}
    @Override public boolean stillValid(Player player) {
        if(onBelt&&station!=null)return player==viewer&&station.docks()!=null&&station.docks().valid(player);
        return player == viewer && (station == null ? player.level().isClientSide :
            player.level().isLoaded(pos) && ProjectTableEntity.at(player.level(), pos) == station && station.hasModule(StationModule.COORDINATOR)
                && player.canInteractWithBlock(pos, 0) && station.canOpen(player));
    }
    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
    @Override public boolean clickMenuButton(Player player, int button) {
        if(StationNavigationState.handles(button))return navigation.click(player,button);
        if (button == TRIP || button == LEAVE_TRIP) {
            if (onBelt || !(player instanceof ServerPlayer sp) || sp.containerMenu != this || !stillValid(sp)
                    || station != sp.level().getBlockEntity(pos) || button == TRIP && !getCarried().isEmpty()) return false;
            if (button == TRIP && trip == null) trip = new ExpeditionPreview(selectedOrder);
            if (button == LEAVE_TRIP) trip = null;
            return true; // regular broadcast cadence bounds even repeated clicks
        }
        if (button != 0 || !(player instanceof ServerPlayer sp) || sp.containerMenu != this
                || !stillValid(sp) || !getCarried().isEmpty()) return false;
        if(onBelt)return BeltDockMenu.open(sp,station.docks(),-1);
        sp.openMenu(station, pos);
        return true;
    }
    void apply(ServerPlayer player, Edit change) {
        if (player.containerMenu!=this||!stillValid(player)) return;
        if (change.action == Action.SEND_ONCE || change.action == Action.UNDO_SEND) {
            if (trip == null || onBelt || !getCarried().isEmpty() || change.menu != containerId
                    || !change.target.isEmpty() || change.recipe != null || change.quantity != 0 || change.keep || change.once) return;
            if (!trip.choose(player, station, change.id, change.action == Action.UNDO_SEND))
                Copperline.say(player, "Trip changed · check the table before choosing again.");
            nextUpdate = 0;
            broadcastChanges();
            return;
        }
        if (trip != null) return;
        var queue = station.coordinator();
        notice = "";
        if (!onBelt && change.action != Action.INSPECT && !IntegrationContent.mayModify(player, pos, InteractionHand.MAIN_HAND)) {
            notice = "You do not have permission to change station orders.";
            if (change.action == Action.SAVE) { savedId = 0; saveReceipt++; }
            nextUpdate = 0;
            broadcastChanges();
            return;
        }
        switch (change.action) {
            case INSPECT -> {
                selectedOrder = change.id;
                inspected = change.target.isEmpty() ? ItemStack.EMPTY : change.target.copyWithCount(1);
                variants = inspected.isEmpty() ? List.of() : WorkshopCoordinator.variants(player.serverLevel(), inspected);
            }
            case SAVE -> {
                if (change.target.isEmpty() || change.quantity <= 0 || change.recipe == null) return;
                var product = change.target.copyWithCount(1);
                int knowledge = IntegrationPlan.Mastery.earned(player);
                String full = change.id == 0 ? queue.capacityBlock() : "";
                if (change.id == 0) {
                    savedId = queue.add(player.serverLevel(), product, change.recipe, change.keep, change.quantity, knowledge,change.once,ProductionMastery.issuer(player));
                } else {
                    savedId = queue.edit(player.serverLevel(), change.id, product, change.recipe,
                        change.keep, change.quantity, knowledge,change.once,ProductionMastery.issuer(player)) ? change.id : 0;
                }
                if (savedId > 0) selectedOrder = savedId;
                saveReceipt++;
                notice = savedId > 0 ? "Order saved" : !full.isEmpty() ? full : "Check recipe or queue";
            }
            case PAUSE, RESUME -> {
                if (!queue.pause(change.id, change.action == Action.PAUSE)) notice = "Order has changed";
            }
            case REMOVE -> {
                if (!queue.remove(change.id)) notice = "Order has changed";
            }
        }
        nextUpdate = 0;
        broadcastChanges();
    }
    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (!(viewer instanceof ServerPlayer player) || player.containerMenu != this || !stillValid(player)) return;
        long tick = player.level().getGameTime();
        if (tick < nextUpdate) return;
        nextUpdate = tick + 10;
        GolemWorkstation ws=onBelt?station.portableRefinery():player.level().getBlockEntity(pos) instanceof GolemWorkstation placed?placed:null;
        if(ws==null)return;
        var queue = station.coordinator();
        var data = new CompoundTag();
        var orders = new ListTag();
        var views = queue.orders(ws);
        if (station == ws && !onBelt) {
            data.putBoolean("CanPreview", true);
            if (trip != null) data.put("Trip", trip.read(player, station, views));
        }
        for (var order : views) {
            var row = new CompoundTag();
            row.putLong("Id", order.id());
            row.put("Target", order.target().save(player.registryAccess()));
            row.putString("Recipe", order.recipe().toString());
            row.putBoolean("Keep", order.keepStock());
            row.putBoolean("Once",order.once());
            row.putInt("Quantity", order.quantity());
            row.putBoolean("Paused", order.paused());
            row.putLong("Stock", order.stock());
            row.putLong("Pending", order.pending());
            row.putString("Status", order.status());
            orders.add(row);
        }
        data.put("Orders", orders);
        var workers = new ListTag();
        for (var worker : queue.workers(ws)) {
            var row = new CompoundTag();
            row.putString("Name", worker.name());
            row.putString("Role", worker.role());
            row.putString("Status", worker.status());
            row.putString("Pos", onBelt?"Dock "+worker.pos().getX():worker.pos().toShortString());
            row.putLong("Order", worker.orderId());
            workers.add(row);
        }
        data.put("Workers", workers);
        // The book's capacity and the crew's concurrency are separate limits: more orders never add workers.
        data.putInt("Queued", queue.size());
        data.putInt("Capacity", queue.limit());
        data.putInt("Running", queue.running(ws));
        data.putInt("Crew", workers.size());
        data.putInt("MaxCrew", ws.maxActiveWorkers());
        data.putInt("Ledgers", station.orderLedgers());
        data.putBoolean("Refinery", RefineryComponents.refinery(station) != null);
        data.putString("Full", queue.capacityBlock());
        if (!inspected.isEmpty()) data.put("Inspected", inspected.save(player.registryAccess()));
        var ids = new ListTag();
        for (var id : variants) ids.add(net.minecraft.nbt.StringTag.valueOf(id.toString()));
        data.put("Variants", ids);
        data.putString("Notice", notice);
        data.putLong("SavedId", savedId);
        data.putInt("Receipt", saveReceipt);
        if (!data.equals(snapshot)) {
            snapshot = data;
            PacketDistributor.sendToPlayer(player, new View(containerId, data));
        }
    }

    public record Edit(int menu, Action action, long id, ItemStack target, ResourceLocation recipe,
                       boolean keep, int quantity,boolean once) implements CustomPacketPayload {
        public Edit(int menu,Action action,long id,ItemStack target,ResourceLocation recipe,boolean keep,int quantity){
            this(menu,action,id,target,recipe,keep,quantity,false);
        }
        static final Type<Edit> TYPE = new Type<>(Copperline.id("production_edit"));
        static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((b, edit) -> {
            b.writeVarInt(edit.menu);
            b.writeEnum(edit.action);
            b.writeVarLong(edit.id);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(b, edit.target);
            b.writeNullable(edit.recipe, (buf, value) -> buf.writeResourceLocation(value));
            b.writeBoolean(edit.keep);
            b.writeVarInt(edit.quantity);b.writeBoolean(edit.once);
        }, b -> new Edit(b.readVarInt(), b.readEnum(Action.class), b.readVarLong(),
            ItemStack.OPTIONAL_STREAM_CODEC.decode(b), b.readNullable(buf -> buf.readResourceLocation()),
            b.readBoolean(), b.readVarInt(),b.readBoolean()));
        @Override public Type<Edit> type() { return TYPE; }
        static void handle(Edit msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if(ctx.player() instanceof ServerPlayer owner&&owner.containerMenu instanceof BeltDockMenu open
                        &&open.containerId==msg.menu&&msg.action==Action.INSPECT)open.request(owner,msg.target);
                if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof CoordinatorMenu menu
                        && menu.containerId == msg.menu) menu.apply(sp, msg);
            });
        }
    }
    record View(int menu, CompoundTag data) implements CustomPacketPayload {
        static final Type<View> TYPE = new Type<>(Copperline.id("production_view"));
        static final StreamCodec<RegistryFriendlyByteBuf, View> CODEC = StreamCodec.of((b, v) -> {
            b.writeVarInt(v.menu);
            b.writeNbt(v.data);
        }, b -> new View(b.readVarInt(), b.readNbt()));
        @Override public Type<View> type() { return TYPE; }
        static void handle(View msg, IPayloadContext ctx) {
            ctx.enqueueWork(() -> {
                if(msg.data==null||ctx.player().containerMenu.containerId!=msg.menu)return;
                if(ctx.player().containerMenu instanceof AdvancedRefineryMenu plant)plant.overflow.data=msg.data;
                if(ctx.player().containerMenu instanceof QuarryOrderMenu quarry)quarry.overflow.data=msg.data;
                if(ctx.player().containerMenu instanceof BeltDockMenu docks)docks.snapshot=msg.data;
                if(ctx.player().containerMenu instanceof StationComponentsMenu comp)comp.readSnapshot(msg.data);
                if(ctx.player().containerMenu instanceof StationFluidsMenu tanks)tanks.readSnapshot(msg.data);
                if(ctx.player().containerMenu instanceof StationChannelsMenu channels)channels.readSnapshot(msg.data);
                if(ctx.player().containerMenu instanceof WorkshopRequestMenu request)request.snapshot=msg.data;
                var commissions = CommissionSession.of(ctx.player().containerMenu);
                if (commissions != null) commissions.read(msg.data);
                if(ctx.player().containerMenu instanceof DockedWorkerMenu worker)worker.readDockView(msg.data);
                if (ctx.player().containerMenu instanceof CoordinatorMenu menu
                        && menu.containerId == msg.menu) menu.snapshot = msg.data;
            });
        }
    }
}
