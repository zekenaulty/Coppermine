package dev.zythis.coppermine;

import java.util.HashMap;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ToolmakingMenu.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorSettlementGameTests {
    private static ToolmakingMenu open(ProjectTableGameTests.Bench b,int free) {
        b.h.assertTrue(b.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module");
        var bag=b.p.getInventory();
        for(int i=free;i<bag.items.size();i++)bag.setItem(i,new ItemStack(Items.DIRT,64));
        var menu=new ToolmakingMenu(7,bag,b.table);
        b.p.containerMenu=menu;
        menu.broadcastChanges();
        return menu;
    }

    private static void clean(ProjectTableGameTests.Bench b,ToolmakingMenu menu) {
        b.h.assertTrue(menu.getCarried().isEmpty()&&b.p.inventoryMenu.getCarried().isEmpty()
            &&b.h.getLevel().getEntitiesOfClass(ItemEntity.class,b.p.getBoundingBox().inflate(3)).isEmpty(),"cursor or spill");
    }

    private static void settled(ProjectTableGameTests.Bench b,ToolmakingMenu menu,ItemStack original,ItemStack result,int iron) {
        var paid=new HashMap<>(Metalwork.history(original));
        paid.put(Items.IRON_INGOT,iron);
        var bag=b.p.getInventory();
        b.h.assertTrue(EquipmentProgress.data(result).getUUID("Id").equals(EquipmentProgress.data(original).getUUID("Id"))
            &&Metalwork.history(result).equals(paid)&&Metalwork.bonus(result).legacy()==0
            &&Math.abs(EquipmentProgress.armorBonus(result)-(iron==5?.6225:.615))<1e-6,"wrong identity or metal credit");
        b.h.assertTrue(!menu.getSlot(TOOL).hasItem()&&!menu.getSlot(MATERIAL).hasItem()
            &&bag.countItem(EquipmentContent.CHEST.get())==1&&bag.countItem(Items.IRON_BLOCK)==0
            &&bag.countItem(Items.IRON_INGOT)==(iron==5?3:6),"wrong stock after replay");
        clean(b,menu);
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void placedShiftPaysTwoFurtherIronStepsOnce(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);
        var menu=open(b,2);
        var chest=ArmorHistoryGameTests.fixture(h,"unpaid");
        menu.getSlot(TOOL).set(chest.copy());
        menu.getSlot(MATERIAL).set(new ItemStack(Items.IRON_BLOCK));
        var preview=menu.preview(true);
        h.assertTrue(Metalwork.paid(chest,Items.IRON_INGOT)==3&&menu.cost(true)==1&&menu.change(true)==3
            &&menu.changeNuggets(true)==0&&Metalwork.paid(preview,Items.IRON_INGOT)==5,"Shift quote");
        int action=menu.action(true);
        h.assertTrue(menu.clickMenuButton(b.p,action)&&!menu.clickMenuButton(b.p,action),"Shift settlement or replay");
        var bag=b.p.getInventory();
        h.assertTrue(ItemStack.matches(preview,bag.getItem(1))&&bag.countItem(Items.DIRT)==34*64,"placed result");
        settled(b,menu,chest,bag.getItem(1),5);
        h.succeed();
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void equippedSingleRechecksRoomBeforeFourthIronStep(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);
        var menu=open(b,1);
        var chest=ArmorHistoryGameTests.fixture(h,"unpaid");
        var original=chest.copy();
        b.p.setItemSlot(EquipmentSlot.CHEST,chest);
        h.assertTrue(menu.clickMenuButton(b.p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),"select chest");
        menu.getSlot(MATERIAL).set(new ItemStack(Items.IRON_BLOCK));
        int stale=menu.action(false);
        var preview=menu.preview();
        h.assertTrue(menu.canApply()&&menu.cost(false)==1&&menu.change(false)==6&&menu.changeNuggets(false)==0
            &&Metalwork.paid(preview,Items.IRON_INGOT)==4,"single quote");

        // A pickup occupies the only change slot before the next capacity poll.
        var bag=b.p.getInventory();
        bag.setItem(0,new ItemStack(Items.DIRT,64));
        var full=bag.save(new ListTag());
        h.assertTrue(!menu.clickMenuButton(b.p,stale)&&menu.status()==CHANGE_NEEDS_ROOM&&!menu.canApply()
            &&full.equals(bag.save(new ListTag()))&&ItemStack.matches(original,chest)
            &&ItemStack.matches(menu.getSlot(MATERIAL).getItem(),new ItemStack(Items.IRON_BLOCK)),"charged full bag");
        clean(b,menu);
        bag.setItem(0,ItemStack.EMPTY);
        b.p.tickCount=10;
        menu.broadcastChanges();
        int fresh=menu.action(false);
        h.assertTrue(fresh!=stale&&!menu.clickMenuButton(b.p,stale)&&ItemStack.matches(preview,menu.preview()),"stale Apply");
        h.assertTrue(menu.clickMenuButton(b.p,fresh)&&!menu.clickMenuButton(b.p,fresh),"single settlement or replay");
        h.assertTrue(b.p.getItemBySlot(EquipmentSlot.CHEST)==chest&&ItemStack.matches(preview,chest)
            &&bag.countItem(Items.DIRT)==35*64,"equipped result");
        settled(b,menu,original,chest,4);
        h.succeed();
    }
}
