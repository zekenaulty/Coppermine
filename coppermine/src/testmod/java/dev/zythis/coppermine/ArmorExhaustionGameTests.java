package dev.zythis.coppermine;

import java.util.Arrays;
import java.util.HashMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ToolmakingMenu.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorExhaustionGameTests {
    private static final long OFFER=3_486_784_401L; // 9^9 blocks, nine ingots each
    private record Purchase(ItemStack result,long spent) {}

    // Use legal single-step offers even if the next price exceeds one stack of ingots.
    private static Purchase singles(GameTestHelper h,ItemStack piece,Item ingot,Item block) {
        long spent=0;
        int start=Metalwork.paid(piece,ingot);
        for(int n=start;;n++){
            if(n==start+ARMOR_BATCH)return new Purchase(piece,spent);
            int price=1+(n+1)/2;
            int value=price<=64?1:9;
            int count=Math.ceilDiv(price,value);
            h.assertTrue(count<=64,"ordinary offer out of range");
            var offer=new ItemStack(value==1?ingot:block,count);
            var step=planAtTable(piece,offer,null,false,true);
            if(step.result().isEmpty()){
                h.assertTrue(n>0&&step.status()==NOTHING_TO_DO&&step.materialUse()==0,"unexpected stop for "+ingot+" at "+n);
                return new Purchase(piece,spent);
            }
            h.assertTrue(step.materialUse()==count&&step.change()==count*value-price&&step.nuggets()==0
                &&Metalwork.paid(step.result(),ingot)==n+1&&Metalwork.improved(piece,step.result()),"bad step "+n+" for "+ingot);
            spent+=price;
            piece=step.result();
        }
    }

    private static void exercise(GameTestHelper h,Item first,Item second) {
        var b=new ProjectTableGameTests.Bench(h);
        h.assertTrue(b.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module");
        var bag=b.p.getInventory();
        var menu=new ToolmakingMenu(7,bag,b.table);
        b.p.containerMenu=menu;
        menu.broadcastChanges();
        var piece=new ItemStack(EquipmentContent.CHEST.get());
        var id=EquipmentProgress.identity(piece);
        var access=h.getLevel().registryAccess();
        String firstId=BuiltInRegistries.ITEM.getKey(first).toString();
        var change=new HashMap<Item,Integer>();
        menu.getSlot(TOOL).set(piece);
        // Metals take 484 steps, so each needs a full batch and then the rest.
        for(var ingot:new Item[]{first,first,second,second}){
            boolean finished=Metalwork.paid(piece,ingot)>0;
            var block=ingot==Items.IRON_INGOT?Items.IRON_BLOCK:Items.COPPER_BLOCK;
            var tender=new ItemStack(ResourceCompression.tierItem(block,9));
            var expected=singles(h,piece.copy(),ingot,block);
            int previous=Metalwork.paid(piece,first);
            menu.getSlot(MATERIAL).set(tender.copy());
            h.assertTrue(menu.cost(true)==1&&menu.change(true)==OFFER-expected.spent()&&menu.changeNuggets(true)==0
                &&ItemStack.matches(expected.result(),menu.preview(true)),"Shift disagrees with singles for "+ingot);
            int buy=menu.action(true);
            h.assertTrue(menu.clickMenuButton(b.p,buy)&&!menu.clickMenuButton(b.p,buy)
                &&!menu.getSlot(TOOL).hasItem()&&!menu.getSlot(MATERIAL).hasItem(),"Shift settlement or replay");
            int slot=bag.findSlotMatchingItem(expected.result());
            h.assertTrue(slot>=0&&bag.countItem(EquipmentContent.CHEST.get())==1,"missing or duplicate workpiece");
            var delivered=bag.removeItemNoUpdate(slot);
            h.assertTrue(ItemStack.matches(expected.result(),delivered),"delivered a different result");

            // Independently derive the base-nine denominations and retain both metals' change.
            long left=OFFER-expected.spent();
            for(int tier=-1;left>0;tier++,left/=9){
                if(left%9!=0)change.merge(tier<0?ingot:ResourceCompression.tierItem(block,tier),(int)(left%9),Integer::sum);
            }
            var actual=new HashMap<Item,Integer>();
            for(var stack:bag.items)if(!stack.isEmpty()){
                h.assertTrue(stack.isComponentsPatchEmpty()&&stack.getCount()<=stack.getMaxStackSize(),"invalid change stack");
                actual.merge(stack.getItem(),stack.getCount(),Integer::sum);
            }
            h.assertTrue(change.equals(actual),"wrong physical change for "+ingot);
            var tag=delivered.save(access);
            piece=ItemStack.parse(access,tag.copy()).orElseThrow();
            var data=EquipmentProgress.data(piece);
            h.assertTrue(tag.equals(piece.save(access))&&id.equals(data.getUUID("Id")),"reload changed gear");
            var current=ArmorInvestments.growth(data);
            String key=BuiltInRegistries.ITEM.getKey(ingot).toString();
            int paid=Metalwork.paid(piece,ingot);
            h.assertTrue(paid==(finished?484:ARMOR_BATCH)&&Arrays.equals(current.getIntArray(key),new int[]{0,paid})
                &&EquipmentProgress.units(piece)==paid+(ingot==second?previous:0),"missing credited steps for "+ingot);
            if(ingot==second&&finished){
                var retry=quote(piece,new ItemStack(first==Items.IRON_INGOT?Items.IRON_BLOCK:Items.COPPER_BLOCK,64),
                    b.p,true,true,true);
                h.assertTrue(previous>32&&paid>32&&Metalwork.paid(piece,first)==previous
                    &&Arrays.equals(current.getIntArray(firstId),new int[]{0,previous})
                    &&retry.result().isEmpty()&&retry.status()==NOTHING_TO_DO&&retry.materialUse()==0
                    &&tag.equals(piece.save(access)),"first metal changed or charged again");
            }

            menu.getSlot(TOOL).set(piece);
            if(!finished)continue;
            menu.getSlot(MATERIAL).set(tender.copy());
            var before=bag.save(new ListTag());
            h.assertTrue(menu.status()==NOTHING_TO_DO&&menu.preview().isEmpty()&&menu.preview(true).isEmpty()
                &&!menu.clickMenuButton(b.p,menu.action(true))&&!menu.clickMenuButton(b.p,menu.action(false))
                &&tag.equals(menu.workpiece().save(access))&&before.equals(bag.save(new ListTag()))
                &&ItemStack.matches(tender,menu.getSlot(MATERIAL).getItem()),"recharged exhausted "+ingot);
            menu.getSlot(MATERIAL).remove(1);
            h.assertTrue(menu.getCarried().isEmpty()&&b.p.inventoryMenu.getCarried().isEmpty()
                &&h.getLevel().getEntitiesOfClass(ItemEntity.class,b.p.getBoundingBox().inflate(3)).isEmpty(),"cursor or spill");
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void ironExhaustionStillAllowsCopper(GameTestHelper h) {
        exercise(h,Items.IRON_INGOT,Items.COPPER_INGOT);
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void copperExhaustionStillAllowsIron(GameTestHelper h) {
        exercise(h,Items.COPPER_INGOT,Items.IRON_INGOT);
    }
}
