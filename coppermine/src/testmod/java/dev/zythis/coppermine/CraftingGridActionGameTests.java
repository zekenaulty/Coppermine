package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CraftingGridActionGameTests {
    @GameTest(template="test_room", timeoutTicks=20)
    public static void vanillaBalancesByComponentAndKeepsOverflow(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var at = bench.at.east();
        h.getLevel().setBlockAndUpdate(at, Blocks.CRAFTING_TABLE.defaultBlockState());
        var player = bench.p;
        var menu = new CraftingMenu(7, player.getInventory(), ContainerLevelAccess.create(h.getLevel(), at));
        player.containerMenu = menu;
        var marked = ProjectTableGameTests.marked(Items.OAK_PLANKS, "Carpenter", 2);
        menu.getSlot(1).set(marked.copy());
        menu.getSlot(4).set(new ItemStack(Items.OAK_PLANKS, 5));
        menu.getSlot(7).set(new ItemStack(Items.OAK_PLANKS));

        CraftingGridAction.BALANCE.apply(player, 6);
        h.assertTrue(menu.getSlot(4).getItem().getCount()==5, "stale grid command acted on current menu");
        CraftingGridAction.BALANCE.apply(player, 7);
        h.assertTrue(ItemStack.matches(menu.getSlot(1).getItem(), marked)
                && menu.getSlot(4).getItem().getCount()==3 && menu.getSlot(7).getItem().getCount()==3,
                "balance mixed variants or changed shape");
        CraftingGridAction.ROTATE.apply(player, 7);
        h.assertTrue(ItemStack.matches(menu.getSlot(3).getItem(), marked)
                && menu.getSlot(1).getItem().getCount()==3 && menu.getSlot(2).getItem().getCount()==3,
                "clockwise rotation lost orientation or a stack's data");
        CraftingGridAction.SPREAD.apply(player, 7);
        int occupied=0, markedUnits=0, plain=0;
        for(int i=1;i<=9;i++) {
            var s=menu.getSlot(i).getItem();
            if(s.isEmpty())continue;
            occupied++;
            if(ItemStack.isSameItemSameComponents(s,marked)) markedUnits+=s.getCount(); else plain+=s.getCount();
        }
        h.assertTrue(occupied==8 && markedUnits==2 && plain==6,"spread lost ingredients or merged distinct variants");
        for(int i=0;i<36;i++)player.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        player.getInventory().setItem(17,new ItemStack(Items.OAK_PLANKS,63));
        CraftingGridAction.EMPTY.apply(player, 7);
        int left=0;
        for(int i=1;i<=9;i++)left+=menu.getSlot(i).getItem().getCount();
        h.assertTrue(left==7 && player.getInventory().getItem(17).getCount()==64,"full inventory discarded grid overflow");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=20)
    public static void pinnedTableKeepsPatternAndReturnsOnlyWhatFits(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        bench.item(0, Items.OAK_PLANKS, 5);
        bench.item(3, Items.OAK_PLANKS, 1);
        var menu = bench.open(bench.p);
        bench.pin(menu);
        bench.table.setItem(3,ItemStack.EMPTY);
        CraftingGridAction.SPREAD.apply(bench.p, menu.containerId);
        CraftingGridAction.ROTATE.apply(bench.p, menu.containerId);
        bench.slot(0,new ItemStack(Items.OAK_PLANKS,3));
        bench.slot(3,new ItemStack(Items.OAK_PLANKS,2));
        bench.slot(1,ItemStack.EMPTY);
        for(int n:new int[]{64,64,64,63})bench.table.depositDrawer(-1,new ItemStack(Items.OAK_PLANKS,n),false);
        CraftingGridAction.EMPTY.apply(bench.p, menu.containerId);
        bench.slot(0,new ItemStack(Items.OAK_PLANKS,2));
        bench.slot(3,new ItemStack(Items.OAK_PLANKS,2));
        h.assertTrue(bench.table.drawerCount(ProjectTableEntity.GRID)==256 && bench.table.isPinned()
                && bench.table.pattern(0).is(Items.OAK_PLANKS) && bench.table.pattern(3).is(Items.OAK_PLANKS),
                "stowing the grid lost overflow, drawer stock or pin");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=20)
    public static void itemSidesRefusesEveryGridActionUntilTheWorkbenchReturns(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        bench.table.installDrawer(false);
        bench.item(0, Items.OAK_LOG, 5);
        bench.item(1, Items.OAK_LOG, 1);
        var menu = bench.open(bench.p);
        h.assertTrue(menu.clickMenuButton(bench.p, ProjectTableMenu.SIDES) && menu.showingSides(), "item sides did not open");
        for (var action : CraftingGridAction.values()) {
            action.apply(bench.p, menu.containerId);
            bench.slot(0, new ItemStack(Items.OAK_LOG, 5));
            bench.slot(1, new ItemStack(Items.OAK_LOG));
            for (int i = 2; i < 9; i++) bench.slot(i, ItemStack.EMPTY);
            h.assertTrue(bench.table.drawerCount(ProjectTableEntity.GRID) == 0, action + " reached the drawer from item sides");
        }
        h.assertTrue(menu.clickMenuButton(bench.p, ProjectTableMenu.BACK_TO_DRAWER) && !menu.showingSides(), "workbench did not return");
        CraftingGridAction.EMPTY.apply(bench.p, menu.containerId);
        bench.slot(0, ItemStack.EMPTY);
        bench.slot(1, ItemStack.EMPTY);
        h.assertTrue(bench.table.drawerCount(ProjectTableEntity.GRID) == 6, "empty grid stayed blocked on the workbench");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=20)
    public static void refineryGridActionsUseItsSharedDrawer(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var plant = AdvancedWorksGameTests.plant(h,new BlockPos(5,3,3),16);
        var table=plant.table();
        var menu=new ProjectTableMenu(5,bench.p.getInventory(),table);
        bench.p.containerMenu=menu;
        table.setItem(2,new ItemStack(Items.COPPER_INGOT,4));
        CraftingGridAction.EMPTY.apply(bench.p,5);
        h.assertTrue(table.getItem(2).isEmpty() && table.drawerCount(ProjectTableEntity.GRID)==4 &&
                table.drawerPreview(ProjectTableEntity.GRID).is(Items.COPPER_INGOT), "refinery did not receive its own grid ingredients");
        h.succeed();
    }
}
