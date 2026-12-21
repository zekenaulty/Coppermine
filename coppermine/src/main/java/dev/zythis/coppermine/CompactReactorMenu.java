package dev.zythis.coppermine;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.SlotItemHandler;

public final class CompactReactorMenu extends AbstractContainerMenu {
    public static final int CHANNELS = StationNavigationState.Destination.CHANNELS.action();
    private final CompactReactorEntity reactor;
    private final ContainerData data;
    private static final int FIELDS = 7;

    static boolean open(ServerPlayer player, CompactReactorEntity reactor) {
        if (!reactor.canViewChannels(player) || !player.containerMenu.getCarried().isEmpty()
                || !player.inventoryMenu.getCarried().isEmpty()) return false;
        return player.openMenu(new StationMenuProvider((id, inv, user) -> new CompactReactorMenu(id, inv, reactor),
                Component.translatable("block.coppermine.compact_reactor")), reactor.getBlockPos()).isPresent();
    }

    public CompactReactorMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        this(id, inventory, (CompactReactorEntity)null);
        buffer.readBlockPos();
    }

    CompactReactorMenu(int id, Inventory inventory, CompactReactorEntity reactor) {
        super(CompactReactorContent.MENU.get(), id);
        this.reactor = reactor;
        var rack = reactor == null ? new CompactReactorEntity.Rack() : reactor.rack;
        for (int i = 0; i < rack.getSlots(); i++) {
            addSlot(new SlotItemHandler(rack, i, 17 + i * 42, 35) {
                @Override public void setChanged() {
                    super.setChanged();
                    // A partial shift-click can resize an existing stack without replacing it.
                    if (reactor != null) reactor.setChanged();
                }
            });
        }
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, 9 + i, 8 + i % 9 * 18, 118 + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, 8 + i * 18, 176));
        data = reactor == null ? new SimpleContainerData(FIELDS) : new ContainerData() {
            @Override public int get(int index) {
                return switch (index) {
                    case 0 -> reactor.enabled() ? 1 : 0;
                    case 1 -> reactor.status().ordinal();
                    case 2 -> reactor.lastWatts() / 10;
                    case 3 -> reactor.ratedWatts() / 1000;
                    case 4 -> Math.ceilDiv(reactor.remaining(), 1000);
                    case 5 -> reactor.fuelJoules() / 1000;
                    case 6 -> reactor.xp();
                    default -> 0;
                };
            }
            @Override public void set(int index, int value) {}
            @Override public int getCount() { return FIELDS; }
        };
        addDataSlots(data);
    }
    public boolean enabled() { return data.get(0) == 1; }
    public CompactReactorEntity.Status status() { return CompactReactorEntity.Status.values()[data.get(1)]; }
    public double outputKw() { return data.get(2) / 100.0; }
    public int capacityKw() { return data.get(3); }
    public int creditKj() { return data.get(4); }
    public int capacityKj() { return data.get(5); }
    public int xp() { return data.get(6); }

    @Override public boolean stillValid(Player player) {
        if (reactor == null) return player.level().isClientSide;
        return reactor.canViewChannels(player);
    }
    @Override public boolean clickMenuButton(Player player, int button) {
        if (reactor == null || player.containerMenu != this || !stillValid(player)
                || !getCarried().isEmpty()) return false;
        if (button == CHANNELS && player instanceof ServerPlayer server)
            return StationChannelsMenu.open(server, reactor);
        if (button != 0 && button != 1) return false;
        reactor.setEnabled(button == 1);
        return true;
    }
    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size() || !stillValid(player)) return ItemStack.EMPTY;
        Slot source = slots.get(index);
        if (!source.hasItem() || !source.mayPickup(player)) return ItemStack.EMPTY;
        ItemStack original = source.getItem();
        ItemStack copy = original.copy();
        if (index < 4) {
            if (!moveItemStackTo(original, 4, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            int dest = original.getItem() instanceof CogCoreItem ? 1 : 0;
            if (!slots.get(dest).mayPlace(original) || !moveItemStackTo(original, dest, dest + 1, false)) return ItemStack.EMPTY;
        }
        if (original.isEmpty()) source.setByPlayer(ItemStack.EMPTY);
        else source.setChanged();
        source.onTake(player, original);
        return copy;
    }
}
