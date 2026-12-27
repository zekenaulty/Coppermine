package dev.zythis.coppermine;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

/** No virtual item slots. Charge and collection happen in the world at the two supports. */
public final class FoundryMenu extends AbstractContainerMenu {
    public static final int FORM = 0, POUR = 1, RELEASE = 2;
    private static final int SIZE = 12;
    private final FoundryEntity target;
    private final Player viewer;
    private final SimpleContainerData data;

    public FoundryMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, (FoundryEntity) null);
        buf.readBlockPos();
    }

    FoundryMenu(int id, Inventory inventory, FoundryEntity target) {
        super(FoundryContent.MENU.get(), id);
        this.target = target;
        viewer = inventory.player;
        data = target == null ? new SimpleContainerData(SIZE) : new SimpleContainerData(SIZE) {
            @Override public int get(int i) {
                var batch = target.charge();
                return switch (i) {
                    case 0 -> target.status().ordinal();
                    case 1 -> target.formed() ? 1 : 0;
                    case 2 -> target.progress();
                    case 3 -> batch.iron();
                    case 4 -> batch.water();
                    case 5 -> batch.fitted() ? 1 : 0;
                    case 6 -> batch.full() ? 1 : 0;
                    case 7 -> Math.round(Math.abs(target.getSpeed()));
                    case 8 -> target.menuHot() ? 1 : 0;
                    case 9 -> batch.heat();
                    case 10 -> target.commissioned() ? 1 : 0;
                    case 11 -> batch.phase().ordinal();
                    default -> 0;
                };
            }
        };
        addDataSlots(data);
    }

    public FoundryEntity.Status status() {
        var status = FoundryEntity.Status.values()[data.get(0)];
        if (status != FoundryEntity.Status.READY) return status;
        if (rpm() == 0) return FoundryEntity.Status.DRIVE;
        return hot() ? status : FoundryEntity.Status.COLD;
    }
    public boolean formed() { return data.get(1) != 0; }
    public int progress() { return data.get(2); }
    public int iron() { return data.get(3); }
    public int water() { return data.get(4); }
    public boolean mold() { return data.get(5) != 0; }
    public boolean output() { return data.get(6) != 0; }
    public int rpm() { return data.get(7); }
    public boolean hot() { return data.get(8) != 0; }
    public int heat() { return data.get(9); }
    public boolean commissioned() { return data.get(10) != 0; }
    public boolean tipping() { return data.get(11) == FoundryCharge.Phase.TIP.ordinal(); }
    public boolean quenching() { return data.get(11) == FoundryCharge.Phase.QUENCH.ordinal(); }

    @Override public boolean stillValid(Player p) {
        if (p != viewer) return false;
        if (target == null) return p.level().isClientSide;
        var pos = target.getBlockPos();
        return p instanceof ServerPlayer sp && p.level() == target.getLevel() && !target.isRemoved()
                && p.canInteractWithBlock(pos, 0) && Postmark.loaded(sp.serverLevel(), pos)
                && p.level().getBlockEntity(pos) == target && Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND);
    }

    @Override public boolean clickMenuButton(Player p, int action) {
        if (!(p instanceof ServerPlayer sp) || target == null || sp.containerMenu != this
                || !stillValid(p) || !getCarried().isEmpty()) return false;
        boolean accepted = switch (action) {
            case FORM -> target.form(sp);
            case POUR -> target.pour(sp);
            case RELEASE -> target.release(sp);
            default -> false;
        };
        if (accepted) broadcastChanges();
        else if (action == FORM && !target.formed()) sp.closeContainer(); // show the highlighted part in the world
        return accepted;
    }

    @Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }
}
