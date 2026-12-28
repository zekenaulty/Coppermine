package dev.zythis.coppermine;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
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
public final class ArmorDenominationGameTests {
    private static ItemStack quote(GameTestHelper h,ToolmakingMenu menu,boolean direct,boolean bulk,String label) {
        var unit=direct?Items.IRON_BLOCK:Items.IRON_INGOT;
        int steps=!direct&&bulk?4:1;
        var result=menu.preview(bulk);
        h.assertTrue(new Metalwork.Payment(unit,direct?1:9).equals(Metalwork.payment(menu.getSlot(MATERIAL).getItem()))
            &&menu.cost(bulk)==1&&menu.change(bulk)==(direct?0:bulk?1:8)&&menu.changeNuggets(bulk)==0
            &&EquipmentProgress.units(result)==steps&&Metalwork.history(result).equals(Map.of(unit,steps)),label+" quote");
        return result;
    }

    private static void exercise(ProjectTableGameTests.Bench b,boolean equipped,boolean bulk,boolean direct,Runnable reload) {
        var h=b.h;
        String label=(equipped?"equipped":"placed")+(bulk?" Shift":" single")+(direct?" to block":" to ingots");
        var p=b.viewer("Smith");
        var bag=p.getInventory();
        var piece=new ItemStack(EquipmentContent.CHEST.get());
        var id=EquipmentProgress.identity(piece);
        var original=piece.copy();
        if(equipped)p.setItemSlot(EquipmentSlot.CHEST,piece);
        var menu=new ToolmakingMenu(7,bag,b.table);
        p.containerMenu=menu;
        if(equipped)h.assertTrue(menu.clickMenuButton(p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),label);
        else menu.getSlot(TOOL).set(piece);
        menu.getSlot(MATERIAL).set(new ItemStack(Items.IRON_BLOCK));
        quote(h,menu,!direct,bulk,label+" old");
        int stale=menu.action(bulk);
        var before=bag.save(new ListTag());

        // No intervening menu broadcast. The click itself must reject the old denomination.
        reload.run();
        h.assertTrue(!menu.clickMenuButton(p,stale)&&menu.action(bulk)!=stale
            &&before.equals(bag.save(new ListTag()))&&ItemStack.matches(original,menu.workpiece())
            &&(equipped?p.getItemBySlot(EquipmentSlot.CHEST):menu.getSlot(TOOL).getItem())==piece
            &&ItemStack.matches(new ItemStack(Items.IRON_BLOCK),menu.getSlot(MATERIAL).getItem())
            &&menu.getCarried().isEmpty()&&p.inventoryMenu.getCarried().isEmpty(),label+" stale click");
        var expected=quote(h,menu,direct,bulk,label+" new");
        int fresh=menu.action(bulk);
        h.assertTrue(menu.clickMenuButton(p,fresh),label+" settlement");
        var stowed=bag.items.stream().filter(s->s.is(EquipmentContent.CHEST.get())).toList();
        h.assertTrue(stowed.size()==(!equipped&&bulk?1:0)&&bag.countItem(EquipmentContent.CHEST.get())==(equipped||bulk?1:0)
            &&menu.getCarried().isEmpty()==(equipped||bulk)&&p.inventoryMenu.getCarried().isEmpty()
            &&!menu.getSlot(TOOL).hasItem()&&!menu.getSlot(MATERIAL).hasItem()
            &&bag.countItem(Items.IRON_BLOCK)==0&&bag.countItem(Items.IRON_INGOT)==(direct?0:bulk?1:8),label+" stock");
        var actual=equipped?p.getItemBySlot(EquipmentSlot.CHEST):bulk?stowed.getFirst():menu.getCarried();
        h.assertTrue((!equipped||actual==piece)&&ItemStack.matches(actual,expected)
            &&id.equals(EquipmentProgress.data(actual).getUUID("Id")),label+" result");

        // Keep a payable next step and an empty cursor so replay cannot fail just for lack of stock.
        if(!equipped){
            if(bulk)bag.removeItemNoUpdate(bag.items.indexOf(actual));
            else menu.setCarried(ItemStack.EMPTY);
            menu.getSlot(TOOL).set(actual);
        }
        menu.getSlot(MATERIAL).set(new ItemStack(Items.IRON_BLOCK,2));
        var settled=bag.save(new ListTag());
        h.assertTrue(!menu.preview(bulk).isEmpty()&&!menu.clickMenuButton(p,fresh)&&!menu.clickMenuButton(p,stale)
            &&settled.equals(bag.save(new ListTag()))&&ItemStack.matches(expected,menu.workpiece())
            &&ItemStack.matches(new ItemStack(Items.IRON_BLOCK,2),menu.getSlot(MATERIAL).getItem())
            &&menu.getCarried().isEmpty()&&p.inventoryMenu.getCarried().isEmpty()
            &&h.getLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(3)).isEmpty(),label+" replay or spill");
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void changingOnlyTheIronBlockDenominationInvalidatesArmorQuotes(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);
        h.assertTrue(b.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module");
        var materials=BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP);
        var block=BuiltInRegistries.ITEM.getResourceKey(Items.IRON_BLOCK).orElseThrow();
        var iron=OmniMaterial.of(Items.IRON_INGOT);
        h.assertTrue(iron!=null&&!materials.containsKey(block),"expected the default iron family");
        var original=new IdentityHashMap<>(materials);
        // Synchronous on the server thread. Touch only the previously absent block key.
        try{
            var both=List.of(false,true);
            for(boolean equipped:both)for(boolean bulk:both)for(boolean direct:both){
                if(direct)materials.remove(block);else materials.put(block,iron);
                exercise(b,equipped,bulk,direct,()->{
                    if(direct)materials.put(block,iron);else materials.remove(block);
                });
            }
        }finally{
            materials.remove(block);
        }
        h.assertTrue(original.equals(materials)&&OmniMaterial.of(Items.IRON_BLOCK)==null,"material map restoration");
        h.succeed();
    }
}
