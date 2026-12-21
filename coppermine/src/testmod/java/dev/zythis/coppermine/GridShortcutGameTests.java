package dev.zythis.coppermine;

import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Crafting-grid shortcuts (#243). Alt-click sends an ingredient into the grid, filling a pinned pattern's
 * squares or the first empty square of a loose grid. Ctrl+Shift-click sends a grid square to the inventory Shift
 * would not. Both conserve items and never displace them, and Shift itself is unchanged.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GridShortcutGameTests {
    private GridShortcutGameTests() {}
    /** Menu slot of the player's main-inventory index 9 (the first slot above the hotbar). */
    private static final int FIRST_PACK_SLOT = 37;

    private static int square(int i) { return 1 + i; }
    private static int drawer(int ordinal) { return ProjectTableMenu.drawerMenuSlot(ordinal); }
    private static ItemStack grid(ProjectTableGameTests.Bench b, int i) { return b.table.getItem(i); }
    private static boolean holds(ItemStack stack, Item item, int count) {
        return count == 0 ? stack.isEmpty() : stack.is(item) && stack.getCount() == count;
    }
    private static int total(ProjectTableGameTests.Bench b, ProjectTableMenu m, Item item) {
        int n = m.matchingDrawerCount(new ItemStack(item));
        for (int i = 0; i < 9; i++) if (grid(b, i).is(item)) n += grid(b, i).getCount();
        var inv = b.p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) if (inv.getItem(i).is(item)) n += inv.getItem(i).getCount();
        return n;
    }
    private static void wornBelt(ServerPlayer player) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        if (ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
            .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        else player.setItemSlot(EquipmentSlot.CHEST, belt);
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void altClickFillsEveryPatternSquareThatWantsTheItem(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var m = b.open(b.p);
        b.item(1, Items.OAK_PLANKS, 1); b.item(4, Items.OAK_PLANKS, 1); // sticks
        b.pin(m);
        b.item(1, Items.AIR, 0); b.item(4, Items.AIR, 0);
        b.item(ProjectTableEntity.GRID, Items.OAK_PLANKS, 10);
        b.p.getInventory().setItem(9, new ItemStack(Items.OAK_PLANKS, 5));
        b.sync(m);
        int planks = total(b, m, Items.OAK_PLANKS);

        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + drawer(0)), "Alt-click on the drawer did nothing");
        h.assertTrue(holds(grid(b, 1), Items.OAK_PLANKS, 1) && holds(grid(b, 4), Items.OAK_PLANKS, 1)
            && m.matchingDrawerCount(new ItemStack(Items.OAK_PLANKS)) == 8, "the pattern squares were not filled one each");
        for (int i : new int[]{0, 2, 3, 5, 6, 7, 8}) h.assertTrue(grid(b, i).isEmpty(), "square " + i + " is not in the pattern");

        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID_ONE + drawer(0)), "Alt+right-click did nothing");
        h.assertTrue(holds(grid(b, 1), Items.OAK_PLANKS, 2) && holds(grid(b, 4), Items.OAK_PLANKS, 1),
            "Alt+right-click did not fill only the first square");

        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + FIRST_PACK_SLOT), "Alt-click on the inventory did nothing");
        h.assertTrue(holds(grid(b, 1), Items.OAK_PLANKS, 3) && holds(grid(b, 4), Items.OAK_PLANKS, 2)
            && holds(b.p.getInventory().getItem(9), Items.OAK_PLANKS, 3), "the inventory did not pay exactly two");
        h.assertTrue(total(b, m, Items.OAK_PLANKS) == planks, "planks were created or lost");

        // Never displaces: a stick sitting in a square the pattern wants for planks stays there.
        b.item(4, Items.STICK, 1); b.sync(m);
        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + drawer(0)), "the free pattern square was not filled");
        h.assertTrue(holds(grid(b, 1), Items.OAK_PLANKS, 4) && holds(grid(b, 4), Items.STICK, 1), "an item in the grid was displaced");

        // Exact components: a renamed plank is not what the pattern wants.
        var named = new ItemStack(Items.OAK_PLANKS, 3);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Driftwood"));
        b.p.getInventory().setItem(10, named);
        h.assertFalse(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + FIRST_PACK_SLOT + 1), "a renamed plank filled the pattern");
        h.assertTrue(b.p.getInventory().getItem(10).getCount() == 3 && holds(grid(b, 1), Items.OAK_PLANKS, 4), "the refused click moved items");

        // Nothing the pattern wants: refused without moving anything.
        b.p.getInventory().setItem(11, new ItemStack(Items.COBBLESTONE, 7));
        h.assertFalse(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + FIRST_PACK_SLOT + 2), "an item outside the pattern went in");
        h.assertTrue(b.p.getInventory().getItem(11).getCount() == 7, "the refused item left the inventory");

        m.setCarried(new ItemStack(Items.STICK));
        h.assertFalse(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + drawer(0)), "the shortcut ran with an item on the cursor");
        m.setCarried(ItemStack.EMPTY);
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void altClickFillsTheFirstEmptySquareOfALooseGrid(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var m = b.open(b.p);
        b.item(0, Items.STICK, 1);
        b.item(ProjectTableEntity.GRID, Items.COBBLESTONE, 64);
        b.table.depositDrawer(ProjectTableEntity.GRID, new ItemStack(Items.COBBLESTONE, 36), false); // 100 in one group
        b.item(ProjectTableEntity.GRID + 1, Items.IRON_INGOT, 10);
        b.p.getInventory().setItem(9, new ItemStack(Items.DIRT, 40));
        b.sync(m);

        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + FIRST_PACK_SLOT), "Alt-click on the inventory did nothing");
        h.assertTrue(holds(grid(b, 0), Items.STICK, 1) && holds(grid(b, 1), Items.DIRT, 40)
            && b.p.getInventory().getItem(9).isEmpty(), "the stack did not go whole into the first empty square");

        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + drawer(0)), "Alt-click on the drawer did nothing");
        h.assertTrue(holds(grid(b, 2), Items.COBBLESTONE, 64) && m.matchingDrawerCount(new ItemStack(Items.COBBLESTONE)) == 36,
            "a drawer group did not pay exactly one full stack: " + grid(b, 2));

        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID_ONE + drawer(1)), "Alt+right-click did nothing");
        h.assertTrue(holds(grid(b, 3), Items.IRON_INGOT, 1) && m.matchingDrawerCount(new ItemStack(Items.IRON_INGOT)) == 9,
            "Alt+right-click did not move exactly one");

        for (int i = 4; i < 9; i++) b.item(i, Items.STONE, 1);
        b.sync(m);
        h.assertFalse(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + drawer(1)), "a full grid accepted more");
        h.assertTrue(m.matchingDrawerCount(new ItemStack(Items.IRON_INGOT)) == 9, "a full grid still took items");
        h.assertFalse(m.clickMenuButton(b.p, ProjectTableMenu.TO_GRID + square(0)), "a grid square counted as a source");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void ctrlShiftSendsAGridSquareToTheOtherInventory(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var m = b.open(b.p);
        b.item(0, Items.IRON_INGOT, 5);
        b.item(1, Items.GOLD_INGOT, 6);
        b.sync(m);

        // Shift is unchanged: the player's inventory.
        m.quickMoveStack(b.p, square(1));
        h.assertTrue(grid(b, 1).isEmpty() && b.p.getInventory().countItem(Items.GOLD_INGOT) == 6, "Shift-click no longer goes to the player");

        // Ctrl+Shift goes the other way: into the drawer.
        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.GRID_TO_OTHER), "Ctrl+Shift-click did nothing");
        h.assertTrue(grid(b, 0).isEmpty() && m.matchingDrawerCount(new ItemStack(Items.IRON_INGOT)) == 5
            && b.p.getInventory().countItem(Items.IRON_INGOT) == 0, "Ctrl+Shift-click did not go to the drawer");
        h.assertFalse(m.clickMenuButton(b.p, ProjectTableMenu.GRID_TO_OTHER), "an empty square reported a move");

        // A full drawer: nothing moves and the square keeps its items.
        var kinds = new Item[]{Items.COBBLESTONE, Items.STONE, Items.DIRT, Items.SAND, Items.GRAVEL, Items.GLASS, Items.OAK_LOG,
            Items.BIRCH_LOG, Items.SPRUCE_LOG, Items.JUNGLE_LOG, Items.ACACIA_LOG, Items.DARK_OAK_LOG, Items.OAK_PLANKS,
            Items.BIRCH_PLANKS, Items.SPRUCE_PLANKS, Items.JUNGLE_PLANKS, Items.ACACIA_PLANKS, Items.DARK_OAK_PLANKS, Items.FLINT,
            Items.CLAY_BALL, Items.BRICK, Items.STRING, Items.FEATHER, Items.LEATHER, Items.BONE, Items.WHEAT, Items.PAPER};
        for (int i = 0; i < m.drawerSlots(); i++) b.item(ProjectTableEntity.GRID + i, kinds[i % kinds.length], 1);
        b.item(2, Items.DIAMOND, 4);
        b.sync(m);
        h.assertFalse(m.clickMenuButton(b.p, ProjectTableMenu.GRID_TO_OTHER + 2), "a full drawer accepted a new item");
        h.assertTrue(holds(grid(b, 2), Items.DIAMOND, 4), "the refused square lost items");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void withTheBeltTabOpenCtrlShiftGoesToTheInventory(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        wornBelt(b.p);
        var m = b.open(b.p);
        h.assertTrue(m.clickMenuButton(b.p, StationPlayerInventory.BELT), "the Belt tab was unavailable");
        b.item(0, Items.IRON_INGOT, 5);
        // Only room for four: one slot holds 60, every other slot is full of something else.
        var inv = b.p.getInventory();
        for (int i = 0; i < 36; i++) inv.setItem(i, new ItemStack(Items.DIRT, 64));
        inv.setItem(9, new ItemStack(Items.IRON_INGOT, 60));
        b.sync(m);

        h.assertTrue(m.clickMenuButton(b.p, ProjectTableMenu.GRID_TO_OTHER), "Ctrl+Shift-click did nothing with the Belt tab open");
        h.assertTrue(holds(grid(b, 0), Items.IRON_INGOT, 1) && holds(inv.getItem(9), Items.IRON_INGOT, 64),
            "a partial move did not fill the inventory and leave the rest: " + grid(b, 0) + " / " + inv.getItem(9));
        h.assertFalse(m.clickMenuButton(b.p, ProjectTableMenu.GRID_TO_OTHER), "a full inventory accepted more");
        h.assertTrue(holds(grid(b, 0), Items.IRON_INGOT, 1), "the refused square lost its last ingot");
        h.assertTrue(m.matchingDrawerCount(new ItemStack(Items.IRON_INGOT)) == 0, "the ingots went to the drawer instead");
        h.succeed();
    }
}
