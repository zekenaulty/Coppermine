package dev.zythis.coppermine;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** A control panel at the takeoff end, with no item slots or client-selected costs. */
public final class RefineryHallMenu extends AbstractContainerMenu {
    public static final int FORM = 0, DRAW = 1, REPEAT = 2, RELEASE = 3, CHECK = 4, STOP = 5;
    private static final int SIZE = 11;
    private final FoundrySupportEntity support;
    private final AdvancedRefineryEntity plant;
    private final Player viewer;
    private final SimpleContainerData data;

    static boolean open(ServerPlayer player, FoundrySupportEntity end) {
        var plant = RefineryHallFrame.controller(player.serverLevel(), end.getBlockPos());
        if (plant == null || !access(player, plant, end)) return false;
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new RefineryHallMenu(id, inv, plant, end),
                Component.translatable("gui.coppermine.hall.title")));
        return true;
    }

    private static boolean access(ServerPlayer player, AdvancedRefineryEntity plant, FoundrySupportEntity end) {
        var level = player.serverLevel();
        var hand = InteractionHand.MAIN_HAND;
        var center = plant.getBlockPos();
        var right = end.getBlockPos();
        return !plant.portable() && !plant.isRemoved() && !end.isRemoved()
                && level == plant.getLevel() && level == end.getLevel() && player.canInteractWithBlock(right, 0)
                && Postmark.loaded(level, right) && Postmark.loaded(level, center)
                && level.getBlockEntity(right) == end && level.getBlockEntity(center) == plant
                && plant.hall.frame(level).right().equals(right)
                && IntegrationContent.mayModify(player, right, hand) && Copperline.canUse(player, right, hand)
                && IntegrationContent.mayModify(player, center, hand) && Copperline.canUse(player, center, hand)
                && plant.table().canOpen(player);
    }

    public RefineryHallMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, null, null);
    }

    RefineryHallMenu(int id, Inventory inventory, AdvancedRefineryEntity plant, FoundrySupportEntity support) {
        super(FoundryContent.HALL_MENU.get(), id);
        this.support = support;
        this.plant = plant;
        viewer = inventory.player;
        data = plant == null ? new SimpleContainerData(SIZE) : new SimpleContainerData(SIZE) {
            @Override public int get(int i) {
                var hall = plant.hall;
                return switch (i) {
                    case 0 -> hall.status().ordinal();
                    case 1 -> hall.formed() ? 1 : 0;
                    case 2 -> hall.dryPercent();
                    case 3 -> hall.job.progress();
                    case 4 -> hall.job.empty() ? 0 : 1;
                    case 5 -> hall.repeating() ? 1 : 0;
                    case 6 -> Math.round(Math.abs(plant.getSpeed()));
                    case 7 -> hall.missing() + 1;
                    case 8 -> IndustrialProfile.active(viewer.getServer()).ordinal();
                    case 9 -> hall.job.ready() ? 1 : 0;
                    case 10 -> hall.hot() ? 1 : 0;
                    default -> 0;
                };
            }
        };
        addDataSlots(data);
    }

    public RefineryHall.Status status() { return RefineryHall.Status.values()[data.get(0)]; }
    public boolean formed() { return data.get(1) != 0; }
    public int dry() { return data.get(2); }
    public int progress() { return data.get(3); }
    public boolean paid() { return data.get(4) != 0; }
    public boolean repeat() { return data.get(5) != 0; }
    public int rpm() { return data.get(6); }
    public int missing() { return status() == RefineryHall.Status.STOCK ? data.get(7) - 1 : -1; }
    public IndustrialProfile profile() { return IndustrialProfile.values()[data.get(8)]; }
    public boolean ready() { return data.get(9) != 0; }
    public boolean hot() { return data.get(10) != 0; }

    @Override public boolean stillValid(Player p) {
        if (p != viewer) return false;
        if (plant == null) return p.level().isClientSide;
        return p instanceof ServerPlayer sp && access(sp, plant, support);
    }

    @Override public boolean clickMenuButton(Player p, int action) {
        if (!(p instanceof ServerPlayer sp) || plant == null || sp.containerMenu != this
                || !getCarried().isEmpty() || !stillValid(p) || action < FORM || action > STOP) return false;
        if (action == CHECK) {
            sp.closeContainer();
            plant.hall.inspect(sp);
            return true;
        }
        boolean accepted = plant.hall.action(sp, action);
        if (!accepted && action == FORM) sp.closeContainer();
        else broadcastChanges();
        return accepted;
    }

    @Override public ItemStack quickMoveStack(Player p, int slot) { return ItemStack.EMPTY; }
}
