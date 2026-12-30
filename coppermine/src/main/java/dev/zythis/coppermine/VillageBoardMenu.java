package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

/**
 * The noticeboard's screen (#258). The server lists the jobs ({@link VillageBoard#snapshot}) and sends the list again
 * when it changes; the client filters and draws it. Buttons accept a job, set an accepted one aside, recall an active
 * commission's plan or cancel it, each through the commission's own command or accept path.
 */
public final class VillageBoardMenu extends AbstractContainerMenu {
    public static final String INSPECT_HINT = "Use a noticeboard in the same village. Check who will receive trust before claiming.";
    public static final int CANCEL_ACCEPTED = 1, PLAN = 2, CANCEL_ACTIVE = 3, INSPECT = 4, ACCEPT = 100;
    private static final int REFRESH_TICKS = 20;

    public final BlockPos board;
    private final Player player;
    private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
    final CommissionSession commissions = new CommissionSession();
    private long nextRefresh;

    VillageBoardMenu(int id, Inventory inventory, BlockPos board) {
        super(VillageBoardContent.MENU.get(), id);
        this.board = board;
        this.player = inventory.player;
        this.dimension = player.level().dimension();
    }

    public VillageBoardMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos());
    }

    static boolean open(ServerPlayer player, BlockPos board) {
        if (!VillageBoard.near(player, board)) return false;
        var opened = player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new VillageBoardMenu(id, inventory, board),
            Component.translatable("block.coppermine.village_noticeboard")), buf -> buf.writeBlockPos(board)).isPresent();
        if (opened && player.containerMenu instanceof VillageBoardMenu menu) {
            menu.commissions.refresh(player);
            if (menu.commissions.snapshot().getString("Problem").isEmpty()) Copperline.record(player, "village/noticeboard");
        }
        return opened;
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer sp && sp.containerMenu == this && sp.level().getGameTime() >= nextRefresh) {
            nextRefresh = sp.level().getGameTime() + REFRESH_TICKS;
            commissions.refresh(sp);
        }
    }

    @Override public ItemStack quickMoveStack(Player who, int slot) { return ItemStack.EMPTY; }

    @Override public boolean stillValid(Player who) {
        return !(who instanceof ServerPlayer sp) || sp == player && dimension == sp.level().dimension() && VillageBoard.near(sp, board);
    }
}
