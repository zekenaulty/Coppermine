package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The noticeboard's screen (#258). The server lists the jobs ({@link VillageBoard#snapshot}) and sends the list again
 * when it changes; the client filters and draws it. Buttons accept a job, set an accepted one aside, recall an active
 * commission's plan or cancel it, each through the commission's own command or accept path.
 */
public final class VillageBoardMenu extends AbstractContainerMenu {
    public static final String INSPECT_HINT = "To use Inspect at the board, stay within 8 blocks of your current contact.";
    public static final int CANCEL_ACCEPTED = 1, PLAN = 2, CANCEL_ACTIVE = 3, ACCEPT = 100;
    private static final int REFRESH_TICKS = 20;

    public final BlockPos board;
    private final Player player;
    /** The latest listing from the server. */
    public CompoundTag snapshot = new CompoundTag();
    private CompoundTag sent;
    private long nextRefresh;

    VillageBoardMenu(int id, Inventory inventory, BlockPos board) {
        super(VillageBoardContent.MENU.get(), id);
        this.board = board;
        this.player = inventory.player;
    }

    public VillageBoardMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos());
    }

    static boolean open(ServerPlayer player, BlockPos board) {
        if (!VillageBoard.near(player, board)) return false;
        var opened = player.openMenu(new SimpleMenuProvider((id, inventory, p) -> new VillageBoardMenu(id, inventory, board),
            Component.translatable("block.coppermine.village_noticeboard")), buf -> buf.writeBlockPos(board)).isPresent();
        if (opened && player.containerMenu instanceof VillageBoardMenu menu) {
            menu.refresh(player);
            if (menu.snapshot.getString("Problem").isEmpty()) Copperline.record(player, "village/noticeboard");
        }
        return opened;
    }

    /** List the jobs again and send them if anything changed. */
    void refresh(ServerPlayer sp) {
        snapshot = VillageBoard.snapshot(sp, board);
        nextRefresh = sp.level().getGameTime() + REFRESH_TICKS;
        if (snapshot.equals(sent)) return;
        sent = snapshot.copy();
        // GameTest actors have no network channel to carry the payload.
        if (sp.connection != null && sp.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(sp, new CoordinatorMenu.View(containerId, snapshot));
    }

    public void readSnapshot(CompoundTag next) { if (next != null) snapshot = next; }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (player instanceof ServerPlayer sp && sp.containerMenu == this && sp.level().getGameTime() >= nextRefresh) refresh(sp);
    }

    @Override public boolean clickMenuButton(Player who, int button) {
        if (!(who instanceof ServerPlayer sp) || sp.containerMenu != this || !stillValid(sp)) return false;
        var ledger = VillageCommissions.ledger(sp);
        boolean done = switch (button) {
            case CANCEL_ACCEPTED -> VillageBoard.cancel(sp) > 0;
            case PLAN -> {
                var project = ledger.getCompound(ledger.contains(VillageCommissions.PROJECT)
                    ? VillageCommissions.PROJECT : VillageIndustry.ACTIVE);
                if (project.getBoolean("Built")) yield run(sp, ledger.contains(VillageCommissions.PROJECT)
                    ? "coppermine village inspect" : "coppermine village industry inspect");
                if (project.contains(Blueprints.PAPER)) {
                    if (Blueprints.recover(sp) == 0) yield false;
                    // The board has no player slots. While it is open, slot updates alone miss the backpack.
                    sp.inventoryMenu.sendAllDataToRemote();
                    yield true;
                }
                yield run(sp, ledger.contains(VillageCommissions.PROJECT) ? "coppermine village plan"
                    : ledger.contains(VillageIndustry.ACTIVE) ? "coppermine village industry plan" : "");
            }
            case CANCEL_ACTIVE -> run(sp, ledger.contains(VillageCommissions.PROJECT) ? "coppermine village cancel"
                : ledger.contains(VillageIndustry.ACTIVE) ? "coppermine village industry cancel" : "");
            default -> {
                var ids = VillageBoard.ids();
                int index = button - ACCEPT;
                yield index >= 0 && index < ids.size() && VillageBoard.accept(sp, board, ids.get(index));
            }
        };
        refresh(sp);
        return done;
    }

    /** Run one of the commission's own commands as the player, so the board adds no path of its own. */
    private static boolean run(ServerPlayer player, String command) {
        if (command.isEmpty()) return false;
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
        return true;
    }

    @Override public ItemStack quickMoveStack(Player who, int slot) { return ItemStack.EMPTY; }

    @Override public boolean stillValid(Player who) {
        return !(who instanceof ServerPlayer sp) || VillageBoard.near(sp, board);
    }
}
