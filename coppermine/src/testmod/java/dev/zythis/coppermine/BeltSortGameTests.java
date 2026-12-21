package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The Work Belt's Sort button packs its groups in the Project Table's orders without losing a single item. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BeltSortGameTests {
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void sortingTheBeltPacksItsGroupsInEachOrder(GameTestHelper h) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "BeltSorter"));
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        p.setItemInHand(InteractionHand.OFF_HAND, belt);
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, p.registryAccess());
        drawer.deposit(5, new ItemStack(Items.STONE, 3), false);
        drawer.deposit(9, new ItemStack(Items.APPLE, 40), false);
        drawer.deposit(2, new ItemStack(Items.COBBLESTONE, 64), false);
        BeltContent.saveStorage(belt, data, drawer, p.registryAccess());
        var menu = new BeltMenu(7, p.getInventory(), BeltContent.identify(belt), InteractionHand.OFF_HAND, null);
        p.containerMenu = menu;

        h.assertTrue(menu.clickMenuButton(p, BeltMenu.SORT_BY_NAME), "the belt refused to sort by name");
        menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().is(Items.APPLE) && menu.getSlot(1).getItem().is(Items.COBBLESTONE)
                && menu.getSlot(2).getItem().is(Items.STONE) && menu.getSlot(3).getItem().isEmpty(),
                "name order is " + menu.getSlot(0).getItem() + ", " + menu.getSlot(1).getItem() + ", " + menu.getSlot(2).getItem());
        h.assertTrue(menu.count(0) == 40 && menu.count(1) == 64 && menu.count(2) == 3, "sorting changed the counts");

        h.assertTrue(menu.clickMenuButton(p, BeltMenu.SORT_BY_COUNT), "the belt refused to sort by quantity");
        menu.broadcastChanges();
        h.assertTrue(menu.getSlot(0).getItem().is(Items.COBBLESTONE) && menu.getSlot(1).getItem().is(Items.APPLE)
                && menu.getSlot(2).getItem().is(Items.STONE), "quantity order is wrong");

        menu.setCarried(new ItemStack(Items.DIRT));
        h.assertTrue(!menu.clickMenuButton(p, BeltMenu.SORT_BY_ID), "the belt sorted with an item on the cursor");
        menu.setCarried(ItemStack.EMPTY);
        h.succeed();
    }
}
