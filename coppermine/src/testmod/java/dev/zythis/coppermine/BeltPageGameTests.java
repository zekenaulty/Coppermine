package dev.zythis.coppermine;

import io.netty.buffer.Unpooled;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Both pages use slot zero. The client still sees 37 iron until it draws the three diamonds (#250). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class BeltPageGameTests {
    private BeltPageGameTests() {}

    private static BeltMenu open(BeltCursorTransitionGameTests.Viewer player) {
        var belt = BeltCursorTransitionGameTests.stockedBelt(player);
        var menu = new BeltMenu(6, player.getInventory(), BeltContent.identify(belt), null, null);
        player.containerMenu = menu;
        menu.setSynchronizer(new InventorySyncGameTests.Wire());
        return menu;
    }

    private static void button(ServerPlayer player, BeltMenu menu, int action) {
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(bytes,
                new ServerboundContainerButtonClickPacket(menu.containerId, action));
            player.connection.handleContainerButtonClick(ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(bytes));
        } finally {
            bytes.release();
        }
    }

    @GameTest(template = "test_room")
    public static void aStaleSupplyClickCannotWithdrawFromTheNextBeltPage(GameTestHelper h) {
        var player = new BeltCursorTransitionGameTests.Viewer(h);
        var menu = open(player);
        var belt = BeltContent.worn(player);
        var original = belt.get(DataComponents.CUSTOM_DATA);
        int seen = menu.getStateId();
        button(player, menu, 1);
        h.assertTrue(menu.pageIndex() == 1 && menu.getSlot(0).getItem().is(Items.DIAMOND),
            "Next did not expose the second group on the server");
        InventorySyncGameTests.click(player, menu, seen, 0, ItemStack.EMPTY);
        menu.clicked(0, 1, ClickType.PICKUP, player);
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        menu.quickMoveStack(player, 0);
        h.assertTrue(menu.getCarried().isEmpty() && player.getInventory().countItem(Items.DIAMOND) == 0
            && belt.get(DataComponents.CUSTOM_DATA) == original, "A pre-render click changed the cursor or stock");

        button(player, menu, menu.pageConfirmation());
        InventorySyncGameTests.click(player, menu, menu.getStateId(), 0, ItemStack.EMPTY);
        var stock = BeltContent.storage(BeltContent.read(belt), player.registryAccess());
        h.assertTrue(menu.getCarried().is(Items.DIAMOND) && menu.getCarried().getCount() == 3
            && stock.count(0) == 37 && stock.count(27) == 0, "The first confirmed click did not take exactly three diamonds");
        h.assertFalse(menu.clickMenuButton(player, 0), "A carried stack allowed a page turn");
        menu.clicked(0, 0, ClickType.PICKUP, player);
        // Manual deposit fills the first vacancy on page one after the last diamond left page two.
        stock = BeltContent.storage(BeltContent.read(belt), player.registryAccess());
        h.assertTrue(menu.getCarried().isEmpty() && menu.count(0) == 0 && stock.count(0) == 37
            && stock.typeCount(Items.DIAMOND) == 3, "A stock update invalidated the confirmed page");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void anOldBeltPageConfirmationCannotUnlockALaterVisit(GameTestHelper h) {
        var player = new BeltCursorTransitionGameTests.Viewer(h);
        var menu = open(player);
        button(player, menu, BeltMenu.SELECT_PAGE + 1);
        int firstVisit = menu.pageConfirmation();
        button(player, menu, 0);
        button(player, menu, 1);
        button(player, menu, firstVisit);
        menu.clicked(0, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.pageIndex() == 1 && menu.getCarried().isEmpty() && menu.count(0) == 3,
            "A delayed confirmation unlocked a later visit to the same page");
        button(player, menu, menu.pageConfirmation());
        menu.clicked(0, 0, ClickType.QUICK_MOVE, player);
        h.assertTrue(player.getInventory().countItem(Items.DIAMOND) == 3 && menu.count(0) == 0,
            "Confirmed Shift-click did not transfer the diamonds exactly once");
        button(player, menu, 0);
        menu.clicked(0, 1, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().isEmpty() && menu.count(0) == 37, "Previous exposed iron to a stale right-click");
        button(player, menu, menu.pageConfirmation());
        menu.clicked(0, 1, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().is(Items.IRON_INGOT) && menu.getCarried().getCount() == 19
            && menu.count(0) == 18, "Confirmed right-click did not split the iron");
        h.succeed();
    }
}
