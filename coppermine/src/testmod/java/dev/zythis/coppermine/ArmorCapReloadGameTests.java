package dev.zythis.coppermine;

import net.minecraft.core.component.DataComponents;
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
public final class ArmorCapReloadGameTests {
    private record Batch(double armor,int steps,int blocks,int change) {}
    private static final Batch LOW=new Batch(3.69,10,4,1), HIGH=new Batch(3.7375,3,1,4);

    private static void quote(GameTestHelper h,ToolmakingMenu menu,Batch expected,String label) {
        var batch=menu.preview(true);
        h.assertTrue(Math.abs(EquipmentProgress.armorBonus(menu.workpiece())-expected.armor())<1e-6
            &&menu.status()==INVEST&&menu.cost(false)==1&&menu.change(false)==8
            &&Metalwork.paid(menu.preview(),Items.IRON_INGOT)==1
            &&menu.cost(true)==expected.blocks()&&menu.change(true)==expected.change()&&menu.changeNuggets(true)==0
            &&Metalwork.paid(batch,Items.IRON_INGOT)==expected.steps()
            &&EquipmentProgress.armorBonus(batch)==3.75&&batch.getMaxDamage()==2000,label+" wrong quote "+expected);
    }

    private static ItemStack trainedChest(GameTestHelper h){
        var chest=new ItemStack(EquipmentContent.CHEST.get());
        EquipmentProgress.experience(chest,"Protection",2304);
        chest=EquipmentProgress.plan(chest,new ItemStack(Items.NETHERITE_INGOT),true).result();
        chest=EquipmentProgress.plan(chest,new ItemStack(Items.COPPER_INGOT),true).result();
        h.assertTrue(Metalwork.core(chest)==Items.NETHERITE_INGOT&&Metalwork.paid(chest,Items.COPPER_INGOT)==1,"fixture");
        return chest;
    }

    private static void purchase(ProjectTableGameTests.Bench b,boolean equipped,Batch before,Batch after,Runnable reload) {
        var h=b.h;
        var p=b.viewer("CapBuyer");
        var bag=p.getInventory();
        var chest=trainedChest(h);
        // Iron can only raise armor. Its first step still fits on either side of the reload.
        chest.set(DataComponents.MAX_DAMAGE,2000);
        var original=chest.copy();
        var menu=new ToolmakingMenu(7,bag,b.table);
        p.containerMenu=menu;
        if(equipped){
            p.setItemSlot(EquipmentSlot.CHEST,chest);
            h.assertTrue(menu.clickMenuButton(p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),"select chest");
        }else menu.getSlot(TOOL).set(chest);
        menu.getSlot(MATERIAL).set(new ItemStack(Items.IRON_BLOCK,8));
        String label=(equipped?"equipped ":"placed ")+before.steps()+" to "+after.steps();
        quote(h,menu,before,label);
        int stale=menu.action(true);
        var single=menu.preview();
        var inventory=bag.save(new ListTag());

        reload.run(); // No tick, input change or broadcast before the old Shift action arrives.
        h.assertTrue(!menu.clickMenuButton(p,stale)&&inventory.equals(bag.save(new ListTag()))
            &&ItemStack.matches(original,equipped?p.getItemBySlot(EquipmentSlot.CHEST):menu.getSlot(TOOL).getItem())
            &&ItemStack.matches(menu.getSlot(MATERIAL).getItem(),new ItemStack(Items.IRON_BLOCK,8))
            &&menu.getCarried().isEmpty()&&p.inventoryMenu.getCarried().isEmpty(),label+" stale purchase");
        quote(h,menu,after,label);
        int fresh=menu.action(true);
        var expected=menu.preview(true);
        h.assertTrue(fresh!=stale&&ItemStack.matches(single,menu.preview())&&menu.clickMenuButton(p,fresh)
            &&!menu.clickMenuButton(p,fresh),label+" refresh or replay");
        h.assertTrue(!menu.getSlot(TOOL).hasItem()&&bag.countItem(EquipmentContent.CHEST.get())==1
            &&(equipped?p.getItemBySlot(EquipmentSlot.CHEST)==chest&&ItemStack.matches(expected,chest)
                :bag.findSlotMatchingItem(expected)>=0)
            &&ItemStack.matches(menu.getSlot(MATERIAL).getItem(),new ItemStack(Items.IRON_BLOCK,8-after.blocks()))
            &&bag.countItem(Items.IRON_BLOCK)==0&&bag.countItem(Items.IRON_INGOT)==after.change()
            &&menu.getCarried().isEmpty()&&p.inventoryMenu.getCarried().isEmpty()
            &&h.getLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(3)).isEmpty(),label+" delivery");
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void reloadingAnEarlierMetalInvalidatesIronShiftBeforeDelivery(GameTestHelper h) {
        var b=new ProjectTableGameTests.Bench(h);
        h.assertTrue(b.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module");
        var materials=BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP);
        var key=BuiltInRegistries.ITEM.getResourceKey(Items.COPPER_INGOT).orElseThrow();
        var copper=materials.get(key);
        h.assertTrue(copper!=null&&copper.armor()==.05f,"expected default copper armor");
        // Training and one netherite step give 0.615. One copper step supplies the rest, 2% of its listed armor.
        var weaker=withArmor(copper,153.75f);
        var stronger=withArmor(copper,156.125f);
        try{
            materials.put(key,weaker);
            for(boolean equipped:new boolean[]{false,true}){
                purchase(b,equipped,LOW,HIGH,()->materials.put(key,stronger));
                purchase(b,equipped,HIGH,LOW,()->materials.put(key,weaker));
            }
        }finally{
            materials.put(key,copper);
        }
        h.assertTrue(OmniMaterial.of(Items.COPPER_INGOT)==copper,"copper was not restored");
        h.succeed();
    }

    private static OmniMaterial withArmor(OmniMaterial m,float amount){
        return new OmniMaterial(m.material(),m.color(),m.durability(),m.speed(),m.enchantability(),
            m.damage(),amount,m.toughness(),m.trait(),m.core());
    }

    private static void laminates(GameTestHelper h,ToolmakingMenu menu,int count,String label){
        h.assertTrue(menu.status()==TREAT&&menu.cost(false)==1&&menu.cost(true)==count
            &&EquipmentProgress.fitted(menu.preview(),"laminate")==1
            &&EquipmentProgress.fitted(menu.preview(true),"laminate")==count
            &&Math.abs(EquipmentProgress.armorBonus(menu.preview(true))-(count==2?3.75:1.366))<1e-6,label+" quote");
    }

    @GameTest(template="test_room",batch="armor_investment")
    public static void metalReloadInvalidatesLaminateBatchEvenWithoutAPaymentMetal(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var materials=BuiltInRegistries.ITEM.getDataMap(OmniMaterial.MAP);
        var key=BuiltInRegistries.ITEM.getResourceKey(Items.COPPER_INGOT).orElseThrow();
        var copper=materials.get(key);
        var stronger=withArmor(copper,134.25f);
        var accepted=new java.util.ArrayList<String>();
        try{
            for(boolean equipped:new boolean[]{false,true})for(int oldCount:new int[]{3,2}){
                int newCount=5-oldCount;
                String label=(equipped?"equipped ":"placed ")+oldCount+" to "+newCount;
                materials.put(key,oldCount==3?copper:stronger);
                var p=b.viewer("Fitter");
                var bag=p.getInventory();
                var chest=trainedChest(h);
                chest=EquipmentProgress.plan(chest,new ItemStack(EquipmentContent.LINING.get()),false).result();
                chest=EquipmentProgress.plan(chest,new ItemStack(EquipmentContent.DAMPER.get()),false).result();
                var before=chest.copy();
                var stack=new ItemStack(EquipmentContent.PLATE.get(),3);
                h.assertTrue(EquipmentProgress.slots(chest)-EquipmentProgress.usedSlots(chest)==3
                    &&Metalwork.payment(stack)==null,"three open slots and a nonmetal fitting");
                var menu=new ToolmakingMenu(7,bag,b.table);
                p.containerMenu=menu;
                if(equipped){
                    p.setItemSlot(EquipmentSlot.CHEST,chest);
                    h.assertTrue(menu.clickMenuButton(p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),label);
                }else menu.getSlot(TOOL).set(chest);
                menu.getSlot(MATERIAL).set(stack.copy());
                laminates(h,menu,oldCount,label);
                int stale=menu.action(true);
                var inventory=bag.save(new ListTag());
                var single=menu.preview();

                materials.put(key,newCount==3?copper:stronger);
                if(menu.clickMenuButton(p,stale)){
                    accepted.add(label);
                    continue;
                }
                h.assertTrue(inventory.equals(bag.save(new ListTag()))&&ItemStack.matches(before,menu.workpiece())
                    &&(equipped?p.getItemBySlot(EquipmentSlot.CHEST):menu.getSlot(TOOL).getItem())==chest
                    &&ItemStack.matches(stack,menu.getSlot(MATERIAL).getItem())&&ItemStack.matches(single,menu.preview())
                    &&menu.getCarried().isEmpty()&&p.inventoryMenu.getCarried().isEmpty(),label+" stale mutation");
                laminates(h,menu,newCount,label);
                var result=menu.preview(true);
                int fresh=menu.action(true);
                h.assertTrue(stale!=fresh&&menu.clickMenuButton(p,fresh)&&!menu.clickMenuButton(p,fresh)
                    &&menu.getSlot(MATERIAL).getItem().getCount()==3-newCount&&!menu.getSlot(TOOL).hasItem()
                    &&(newCount==3||menu.getSlot(MATERIAL).getItem().is(EquipmentContent.PLATE.get()))
                    &&bag.countItem(EquipmentContent.PLATE.get())==0&&bag.countItem(EquipmentContent.CHEST.get())==1
                    &&(equipped?p.getItemBySlot(EquipmentSlot.CHEST)==chest&&ItemStack.matches(result,chest)
                        :bag.findSlotMatchingItem(result)>=0)
                    &&menu.getCarried().isEmpty()&&p.inventoryMenu.getCarried().isEmpty()
                    &&h.getLevel().getEntitiesOfClass(ItemEntity.class,p.getBoundingBox().inflate(3)).isEmpty(),label+" delivery");
            }
        }finally{
            materials.put(key,copper);
        }
        h.assertTrue(accepted.isEmpty(),"stale laminate actions accepted "+accepted);
        h.succeed();
    }
}
