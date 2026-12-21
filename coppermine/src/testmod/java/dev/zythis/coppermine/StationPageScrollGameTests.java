package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Scrollbars ask the server for a page directly (#242): checked, and never while an item is on the cursor. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class StationPageScrollGameTests {
    private StationPageScrollGameTests() {}

    private static ItemStack wornBelt(ServerPlayer player, int pages) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("Pages", pages);
        BeltContent.write(belt, data);
        if (ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        else player.setItemSlot(EquipmentSlot.CHEST, belt);
        return belt;
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theBeltTabJumpsStraightToAPage(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var p = bench.p;
        wornBelt(p, 3);
        var menu = bench.open(p);
        var personal = menu.playerInventory();
        h.assertTrue(menu.clickMenuButton(p, StationPlayerInventory.BELT), "the Belt tab was unavailable");
        h.assertTrue(StationPlayerInventory.handlesAction(StationPlayerInventory.BELT_PAGE - 2)
            && !StationPlayerInventory.handlesAction(StationPlayerInventory.BELT_PAGE + 1)
            && !StationPlayerInventory.handlesAction(StationPlayerInventory.INVENTORY - 1), "the page action range is wrong");
        h.assertTrue(menu.clickMenuButton(p, StationPlayerInventory.BELT_PAGE - 2) && personal.beltPage() == 2,
            "the scrollbar could not jump to the third page: " + personal.beltPage());
        h.assertFalse(menu.clickMenuButton(p, StationPlayerInventory.BELT_PAGE - 3), "a page past the belt's last was accepted");
        menu.setCarried(new ItemStack(Items.STICK));
        h.assertFalse(menu.clickMenuButton(p, StationPlayerInventory.BELT_PAGE), "the page changed under a carried stack");
        menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(personal.beltPage() == 2, "a refused request moved the page to " + personal.beltPage());
        h.assertTrue(menu.clickMenuButton(p, StationPlayerInventory.BELT_PAGE) && personal.beltPage() == 0, "the scrollbar could not return");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theWorkBeltJumpsStraightToAStoragePage(GameTestHelper h) {
        var p = new ProjectTableGameTests.Bench(h).p;
        var belt = wornBelt(p, 3);
        var menu = new BeltMenu(8, p.getInventory(), BeltContent.identify(belt), null, null);
        p.containerMenu = menu;
        menu.broadcastChanges();
        h.assertTrue(menu.clickMenuButton(p, BeltMenu.SELECT_PAGE + 2) && menu.pageIndex() == 2,
            "the supplies scrollbar could not jump to the third page: " + menu.pageIndex());
        h.assertFalse(menu.clickMenuButton(p, BeltMenu.SELECT_PAGE + 3), "a page past the belt's last was accepted");
        menu.setCarried(new ItemStack(Items.STICK));
        h.assertFalse(menu.clickMenuButton(p, BeltMenu.SELECT_PAGE), "the page changed under a carried stack");
        menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(menu.pageIndex() == 2, "a refused request moved the page to " + menu.pageIndex());
        h.assertTrue(menu.clickMenuButton(p, 0) && menu.pageIndex() == 1, "the old previous-page button stopped working");
        h.succeed();
    }
}
