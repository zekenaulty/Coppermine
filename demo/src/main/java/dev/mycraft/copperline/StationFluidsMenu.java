package dev.mycraft.copperline;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Fluids view of a Project Table that has Create copper Fluid Tanks fitted (#172). An Advanced Refinery keeps its
 * own Fluids tab; a plain table, Work Belt table or companion table uses this one. Hold a bucket or any fluid
 * container and press Fill/Empty: a full container empties into the pool, an empty one draws the selected fluid.
 */
public final class StationFluidsMenu extends StationInventoryMenu implements StationNavigationMenu {
    public static final int ROWS = 5, PLAYER_FIRST = 0, PLAYER_END = PLAYER_FIRST + 36;
    public static final int INSTALL_ONE = 1, INSTALL_BULK = 2, EJECT_TANK = 3, EXCHANGE = 4,
            PREVIOUS_PAGE = 5, NEXT_PAGE = 6, SELECT_ROW_BASE = 10;

    private final ProjectTableEntity table;
    private final Player owner;
    private final StationNavigationState navigation;
    private final StationPlayerInventory personal;
    private int page, selected;
    private boolean snapshotSent;
    public CompoundTag snapshot = new CompoundTag();

    public static boolean open(ServerPlayer player, ProjectTableEntity table) {
        if (table == null || table.isRemoved() || !table.stillValid(player) || !table.canOpen(player)
                || !player.containerMenu.getCarried().isEmpty() || StationNavigationState.refinery(table) != null
                || !table.fluids.expanded()) return false;
        return player.openMenu(new StationMenuProvider((id, inv, p) -> new StationFluidsMenu(id, inv, table),
            Component.literal("Station fluids")), buf -> buf.writeBlockPos(table.getBlockPos())).isPresent();
    }

    public StationFluidsMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, (ProjectTableEntity) null);
        buf.readBlockPos();
    }

    public StationFluidsMenu(int id, Inventory inv, ProjectTableEntity host) {
        super(ProjectTableContent.FLUIDS_MENU.get(), id);
        table = host;
        owner = inv.player;
        for (int i = 0; i < 36; i++) {
            addSlot(StationPlayerInventory.playerSlot(inv, (i + 9) % 36, 38 + 18 * (i % 9),
                i < 27 ? 148 + 18 * (i / 9) : 206, this::playerInventory));
        }
        personal = new StationPlayerInventory(this, inv, PLAYER_FIRST,
            new StationPlayerInventory.Layout(236, 38, 148, 206, 94),
            () -> host == null ? ItemStack.EMPTY : host.portableBelt(), this::installFromQuickMove);
        for (var slot : personal.slots()) addSlot(slot);
        addDataSlots(personal.data());
        navigation = StationNavigationState.forTable(this, owner, () -> this.table,
            () -> StationNavigationState.Destination.FLUIDS,
            destination -> destination == StationNavigationState.Destination.FLUIDS);
        addDataSlots(navigation.data());
        if (table != null && !owner.level().isClientSide) refreshSnapshot();
    }

    @Override public StationNavigationState navigation() { return navigation; }
    @Override public StationPlayerInventory playerInventory() { return personal; }
    public int page() { return snapshot.getInt("Page"); }
    public int pages() { return Math.max(1, snapshot.getInt("Pages")); }
    public int selected() { return snapshot.getInt("Selected"); }

    void readSnapshot(CompoundTag next) {
        if (next != null) snapshot = next;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner && (table == null ? player.level().isClientSide
            : !table.isRemoved() && table.stillValid(player) && table.canOpen(player)
              && StationNavigationState.refinery(table) == null);
    }

    private boolean canModify(ServerPlayer sp) {
        return stillValid(sp) && sp.containerMenu == this && sp.isAlive() && !sp.isSpectator()
            && sp.inventoryMenu.getCarried().isEmpty()
            && (table.portable() || IntegrationContent.mayModify(sp, table.getBlockPos(), InteractionHand.MAIN_HAND));
    }

    private RefineryFluidPool pool() { return table.fluids; }

    @Override
    public boolean clickMenuButton(Player p, int action) {
        if (!stillValid(p) || p.containerMenu != this || !(p instanceof ServerPlayer sp)
                || !sp.isAlive() || sp.isSpectator()) return false;
        if (StationNavigationState.handles(action)) return navigation.click(p, action);
        if (StationPlayerInventory.handlesAction(action)) return personal.click(p, action);
        if (action == INSTALL_ONE || action == INSTALL_BULK) {
            if (!canModify(sp) || !RefineryFluidPool.isTankItem(getCarried())) return false;
            var carried = getCarried();
            int used = RefineryComponents.install(table, sp, carried, action == INSTALL_BULK);
            if (used <= 0) {
                var reason = RefineryComponents.checkInstall(table, carried).reason();
                if (reason != null) sp.displayClientMessage(Component.literal(reason), true);
                return false;
            }
            setCarried(carried.copyWithCount(carried.getCount() - used));
            broadcastChanges();
            return true;
        }
        if (action == EXCHANGE) return canModify(sp) && exchange(sp);
        if (!getCarried().isEmpty()) return false;
        if (action == EJECT_TANK) {
            if (!canModify(sp)) return false;
            String blocked = RefineryComponents.ejectBlockReason(table, RefineryComponents.ComponentId.COPPER_FLUID_TANK);
            if (blocked != null) {
                sp.displayClientMessage(Component.literal(blocked), true);
                return false;
            }
            var removed = RefineryComponents.eject(table, sp, RefineryComponents.ComponentId.COPPER_FLUID_TANK);
            if (removed.isEmpty()) return false;
            sp.getInventory().placeItemBackInInventory(removed);
            // The last tank closes the view: nothing is left to manage here.
            if (!pool().expanded()) {
                sp.closeContainer();
                return true;
            }
            broadcastChanges();
            return true;
        }
        if (action == PREVIOUS_PAGE || action == NEXT_PAGE) {
            int maxPages = Math.max(1, Math.ceilDiv(pool().usedDistinctTypes(), ROWS));
            int next = Math.clamp(page + (action == NEXT_PAGE ? 1 : -1), 0, maxPages - 1);
            if (next == page) return false;
            page = next;
            broadcastChanges();
            return true;
        }
        if (action >= SELECT_ROW_BASE && action < SELECT_ROW_BASE + ROWS) {
            int index = page * ROWS + action - SELECT_ROW_BASE;
            if (index >= pool().usedDistinctTypes()) return false;
            selected = index;
            broadcastChanges();
            return true;
        }
        return false;
    }

    /** The selected stored fluid, or the first one when the selection has drained away. */
    private FluidStack selectedFluid() {
        var stored = pool().storedFluids();
        if (stored.isEmpty()) return FluidStack.EMPTY;
        selected = Math.clamp(selected, 0, stored.size() - 1);
        return stored.get(selected);
    }

    /** Fill and drain only the selected fluid, so a container never draws whichever type happens to be first. */
    private IFluidHandler selectedOnly(FluidStack chosen) {
        var pool = pool();
        return new IFluidHandler() {
            @Override public int getTanks() { return 1; }
            @Override public FluidStack getFluidInTank(int tank) { return tank == 0 ? chosen.copy() : FluidStack.EMPTY; }
            @Override public int getTankCapacity(int tank) { return tank == 0 ? chosen.getAmount() : 0; }
            @Override public boolean isFluidValid(int tank, FluidStack stack) { return false; }
            @Override public int fill(FluidStack resource, FluidAction action) { return 0; }
            @Override public FluidStack drain(FluidStack resource, FluidAction action) {
                return FluidStack.isSameFluidSameComponents(resource, chosen) ? pool.drain(resource, action) : FluidStack.EMPTY;
            }
            @Override public FluidStack drain(int maxDrain, FluidAction action) {
                return maxDrain <= 0 ? FluidStack.EMPTY : pool.drain(chosen.copyWithAmount(maxDrain), action);
            }
        };
    }

    public boolean canExchange() {
        var cursor = getCarried();
        if (cursor.isEmpty() || RefineryFluidPool.isTankItem(cursor)) return false;
        if (cursor.getCount() > 1 && owner.getInventory().getFreeSlot() < 0) return false;
        return cursor.copyWithCount(1).getCapability(Capabilities.FluidHandler.ITEM) != null;
    }

    private boolean exchange(ServerPlayer player) {
        if (!canExchange()) return false;
        var cursor = getCarried();
        int free = player.getInventory().getFreeSlot();
        var single = cursor.copyWithCount(1);
        var result = FluidUtil.tryEmptyContainer(single, pool(), Integer.MAX_VALUE, player, true);
        if (!result.isSuccess()) {
            var chosen = selectedFluid();
            if (chosen.isEmpty()) return false;
            result = FluidUtil.tryFillContainer(single, selectedOnly(chosen), Integer.MAX_VALUE, player, true);
        }
        if (!result.isSuccess()) return false;
        if (cursor.getCount() == 1) setCarried(result.getResult());
        else {
            cursor.shrink(1);
            player.getInventory().setItem(free, result.getResult());
            player.getInventory().setChanged();
        }
        broadcastChanges();
        return true;
    }

    private boolean installFromQuickMove(ItemStack stack) {
        if (!(owner instanceof ServerPlayer sp) || table == null || !canModify(sp) || !RefineryFluidPool.isTankItem(stack)) return false;
        int used = RefineryComponents.install(table, sp, stack, true);
        if (used <= 0) return false;
        stack.shrink(used);
        return true;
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
        if (!slot.mayPickup(p) || !slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var old = stack.copy();
        if (!installFromQuickMove(stack) && (!personal.showingBelt() || !personal.moveToBelt(stack))) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(p, stack);
        broadcastChanges();
        return old;
    }

    private void refreshSnapshot() {
        var pool = pool();
        var regs = owner.level().registryAccess();
        var stored = pool.storedFluids();
        int maxPages = Math.max(1, Math.ceilDiv(stored.size(), ROWS));
        page = Math.clamp(page, 0, maxPages - 1);
        selected = stored.isEmpty() ? 0 : Math.clamp(selected, 0, stored.size() - 1);
        var next = new CompoundTag();
        pool.appendView(next, regs, table.hasModule(StationModule.TOOLMAKING));
        next.putInt("Page", page);
        next.putInt("Pages", maxPages);
        next.putInt("Selected", selected);
        var rows = new ListTag();
        for (int i = page * ROWS; i < Math.min(stored.size(), (page + 1) * ROWS); i++)
            rows.add(stored.get(i).save(regs, new CompoundTag()));
        next.put("Rows", rows);
        var carried = getCarried();
        if (!carried.isEmpty()) {
            var check = RefineryComponents.checkInstall(table, carried);
            boolean tank = check.id() == RefineryComponents.ComponentId.COPPER_FLUID_TANK;
            next.putBoolean("CanInstall", tank && check.allowed());
            next.putBoolean("CanExchange", canExchange());
            next.putString("Hint", tank ? (check.allowed() ? "Install to add 8,000 mB and one fluid type" : check.reason())
                : canExchange() ? "Fill/Empty moves fluid between this container and the pool"
                : "Hold a bucket, fluid container or empty Copper Fluid Tank");
        }
        // Construction computes a view before the player owns this menu. Send it on the first live tick.
        if (snapshotSent && next.equals(snapshot)) return;
        snapshot = next;
        snapshotSent = false;
        if (owner instanceof ServerPlayer sp && sp.connection != null && sp.connection.getConnection().channel() != null
                && sp.containerMenu == this) {
            PacketDistributor.sendToPlayer(sp, new CoordinatorMenu.View(containerId, next));
            snapshotSent = true;
        }
    }

    @Override
    public void broadcastChanges() {
        if (table != null && !owner.level().isClientSide && stillValid(owner)) refreshSnapshot();
        super.broadcastChanges();
    }
}
