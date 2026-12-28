package dev.zythis.coppermine;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Unified station & Advanced Refinery component rack. Modeled on the Fluids and Engines tabs:
 * pick up a compatible component and click Install (or Shift-click from inventory), inspect live
 * capacity and contributions, and click Eject with lossless capacity-reduction validation.
 */
public final class StationComponentsMenu extends StationInventoryMenu implements StationNavigationMenu {
    public static final int ROWS = 4, PLAYER_FIRST = ROWS, PLAYER_END = PLAYER_FIRST + 36;
    public static final int INSTALL_ONE = 1, INSTALL_BULK = 2, PREVIOUS_PAGE = 3, NEXT_PAGE = 4,
            CYCLE_CATEGORY = 5, EJECT_ROW_BASE = 10;

    private final ProjectTableEntity table;
    private final Player owner;
    private final StationNavigationState navigation;
    private final StationPlayerInventory personal;
    private final SimpleContainer icons = new SimpleContainer(ROWS);
    private RefineryComponents.Category category = RefineryComponents.Category.ALL;
    private int page;
    public CompoundTag snapshot = new CompoundTag();
    private boolean snapshotSent;

    public static boolean open(ServerPlayer player, ProjectTableEntity table) {
        if (table == null || table.isRemoved() || !table.stillValid(player) || !table.canOpen(player)
                || !player.containerMenu.getCarried().isEmpty()) return false;
        return player.openMenu(new StationMenuProvider((id, inv, p) -> new StationComponentsMenu(id, inv, table),
            Component.literal("Station components")), buf -> buf.writeBlockPos(table.getBlockPos())).isPresent();
    }

    public StationComponentsMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        this(id, inv, (ProjectTableEntity) null);
        buf.readBlockPos();
    }

    public StationComponentsMenu(int id, Inventory inv, ProjectTableEntity host) {
        super(ProjectTableContent.COMPONENTS_MENU.get(), id);
        table = host;
        owner = inv.player;
        for (int i = 0; i < ROWS; i++) {
            addSlot(new Slot(icons, i, 8, 23 + i * 24) {
                @Override public boolean mayPlace(ItemStack stack) { return false; }
                @Override public boolean mayPickup(Player player) { return false; }
            });
        }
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
            () -> StationNavigationState.Destination.COMPONENTS,
            destination -> destination == StationNavigationState.Destination.COMPONENTS);
        addDataSlots(navigation.data());
        if (table != null && !owner.level().isClientSide) refreshSnapshot();
    }

    @Override public StationNavigationState navigation() { return navigation; }
    @Override public StationPlayerInventory playerInventory() { return personal; }
    public RefineryComponents.Category category() {
        var values = RefineryComponents.Category.values();
        return values[Math.clamp(snapshot.getInt("Category"), 0, values.length - 1)];
    }
    public int page() { return snapshot.getInt("Page"); }
    public int pages() { return Math.max(1, snapshot.getInt("Pages")); }

    void readSnapshot(CompoundTag next) {
        if (next != null) snapshot = next;
    }

    @Override
    public boolean stillValid(Player player) {
        return player == owner && (table == null ? player.level().isClientSide
            : !table.isRemoved() && table.stillValid(player) && table.canOpen(player));
    }

    private boolean canModify(ServerPlayer sp) {
        return stillValid(sp) && sp.containerMenu == this && sp.isAlive() && !sp.isSpectator()
            && sp.inventoryMenu.getCarried().isEmpty()
            && (table.portable() || IntegrationContent.mayModify(sp, table.getBlockPos(), InteractionHand.MAIN_HAND));
    }

    private RefineryComponents.ComponentId rowComponent(int row) {
        if (table == null || row < 0 || row >= ROWS) return null;
        var visible = RefineryComponents.visibleFor(table, category);
        int maxPages = Math.max(1, Math.ceilDiv(visible.size(), ROWS));
        page = Math.clamp(page, 0, maxPages - 1);
        int idx = page * ROWS + row;
        return idx >= 0 && idx < visible.size() ? visible.get(idx) : null;
    }

    @Override
    public boolean clickMenuButton(Player p, int action) {
        if (!stillValid(p) || p.containerMenu != this || !(p instanceof ServerPlayer sp)
                || !sp.isAlive() || sp.isSpectator()) return false;
        if (StationNavigationState.handles(action)) return navigation.click(p, action);
        if (StationPlayerInventory.handlesAction(action)) return personal.click(p, action);
        if (action == INSTALL_ONE || action == INSTALL_BULK) {
            if (!canModify(sp) || getCarried().isEmpty()) return false;
            var carried = getCarried();
            int used = RefineryComponents.install(table, sp, carried, action == INSTALL_BULK);
            if (used <= 0) return false;
            setCarried(carried.copyWithCount(carried.getCount() - used));
            broadcastChanges();
            return true;
        }
        if (!getCarried().isEmpty() || !sp.inventoryMenu.getCarried().isEmpty()) return false;
        if (action == PREVIOUS_PAGE) {
            if (page <= 0) return false;
            page--;
            broadcastChanges();
            return true;
        }
        if (action == NEXT_PAGE) {
            var visible = RefineryComponents.visibleFor(table, category);
            int maxPages = Math.max(1, Math.ceilDiv(visible.size(), ROWS));
            if (page + 1 >= maxPages) return false;
            page++;
            broadcastChanges();
            return true;
        }
        if (action == CYCLE_CATEGORY) {
            var values = RefineryComponents.Category.values();
            category = values[(category.ordinal() + 1) % values.length];
            page = 0;
            broadcastChanges();
            return true;
        }
        if (action >= EJECT_ROW_BASE && action < EJECT_ROW_BASE + ROWS) {
            if (!canModify(sp)) return false;
            var id = rowComponent(action - EJECT_ROW_BASE);
            if (id == null) return false;
            String blocked = RefineryComponents.ejectBlockReason(table, id);
            if (blocked != null) {
                sp.displayClientMessage(Component.literal(blocked), true);
                return false;
            }
            var kind = RefineryComponents.kindOf(id);
            if (kind != null && kind.circuit != null && sp.getInventory().getFreeSlot() < 0
                    && sp.getInventory().getSlotWithRemainingSpace(table.controls.previewEject(kind)) < 0) {
                sp.displayClientMessage(Component.literal("Make room for the circuit first."), true);
                return false;
            }
            var removed = RefineryComponents.eject(table, sp, id);
            if (removed.isEmpty()) return false;
            sp.getInventory().placeItemBackInInventory(removed);
            broadcastChanges();
            return true;
        }
        return false;
    }

    private boolean installFromQuickMove(ItemStack stack) {
        if (!(owner instanceof ServerPlayer sp) || table == null || !canModify(sp) || stack.isEmpty()) return false;
        int used = RefineryComponents.install(table, sp, stack, false);
        if (used <= 0) return false;
        stack.shrink(used);
        return true;
    }

    @Override
    public void clicked(int slot, int button, ClickType type, Player player) {
        if (!stillValid(player) || player instanceof ServerPlayer && player.containerMenu != this || slot >= slots.size()) return;
        if (slot >= 0 && slot < ROWS) {
            if (table == null || !(player instanceof ServerPlayer sp) || type != ClickType.PICKUP || button < 0 || button > 1) return;
            var carried = getCarried();
            var id = rowComponent(slot);
            if (!carried.isEmpty() && id != null && canModify(sp)) {
                var check = RefineryComponents.checkInstall(table, carried);
                if (check.allowed() && check.id() == id) {
                    int used = RefineryComponents.install(table, sp, carried, button == 1 ? false : false);
                    if (used > 0) setCarried(carried.copyWithCount(carried.getCount() - used));
                } else if (check.reason() != null) {
                    sp.displayClientMessage(Component.literal(check.reason()), true);
                }
            }
            broadcastChanges();
            return;
        }
        if (slot >= 0 && !getSlot(slot).isActive() || personal.clicked(slot, button, type, player)) {
            broadcastChanges();
            return;
        }
        super.clicked(slot, button, type, player);
        if (!player.level().isClientSide) broadcastChanges();
    }

    @Override public boolean canDragTo(Slot slot) { return slot.index >= PLAYER_FIRST && slot.isActive() && super.canDragTo(slot); }
    @Override public boolean canTakeItemForPickAll(ItemStack stack, Slot slot) {
        return slot.index >= PLAYER_FIRST && slot.isActive() && super.canTakeItemForPickAll(stack, slot);
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        if (table == null || !(p instanceof ServerPlayer) || p.containerMenu != this || !stillValid(p)
                || index < PLAYER_FIRST || index >= slots.size() || !getSlot(index).isActive()) return ItemStack.EMPTY;
        if (personal.handlesQuickMove(index)) {
            var moved = personal.quickMove(p, index, s -> moveItemStackTo(s, PLAYER_FIRST, PLAYER_END, true));
            broadcastChanges();
            return moved;
        }
        var slot = getSlot(index);
        if (!slot.mayPickup(p) || !slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var old = stack.copy();
        if (!installFromQuickMove(stack) && (RefineryFluidPool.isCreateTank(stack)
                || !personal.showingBelt() || !personal.moveToBelt(stack))) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
        slot.onTake(p, stack);
        broadcastChanges();
        return old;
    }

    private void refreshSnapshot() {
        var visible = RefineryComponents.visibleFor(table, category);
        int maxPages = Math.max(1, Math.ceilDiv(visible.size(), ROWS));
        page = Math.clamp(page, 0, maxPages - 1);
        int start = page * ROWS;
        for (int i = 0; i < ROWS; i++) {
            var icon = start + i < visible.size() ? RefineryComponents.inspect(table, visible.get(start + i)).icon() : ItemStack.EMPTY;
            if (!ItemStack.matches(icon, icons.getItem(i))) icons.setItem(i, icon);
        }
        var next = RefineryComponents.buildSnapshot(table, category, page, ROWS, getCarried());
        // Construction computes the rows before the player owns the menu. Deliver them on the first live tick.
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
