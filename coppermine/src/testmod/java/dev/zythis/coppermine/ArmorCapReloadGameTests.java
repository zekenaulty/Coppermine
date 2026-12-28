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
    private static final Batch LOW=new Batch(.90,10,4,1), HIGH=new Batch(1.50,3,1,4);

    private static void quote(GameTestHelper h,ToolmakingMenu menu,Batch expected,String label) {
        var batch=menu.preview(true);
        h.assertTrue(Math.abs(EquipmentProgress.armorBonus(menu.workpiece())-expected.armor())<1e-6
            &&menu.status()==INVEST&&menu.cost(false)==1&&menu.change(false)==8
            &&Metalwork.paid(menu.preview(),Items.IRON_INGOT)==1
            &&menu.cost(true)==expected.blocks()&&menu.change(true)==expected.change()&&menu.changeNuggets(true)==0
            &&Metalwork.paid(batch,Items.IRON_INGOT)==expected.steps()
            &&EquipmentProgress.armorBonus(batch)==2&&batch.getMaxDamage()==2000,label+" wrong quote "+expected);
    }

    private static void purchase(ProjectTableGameTests.Bench b,boolean equipped,Batch before,Batch after,Runnable reload) {
        var h=b.h;
        var p=b.viewer("CapBuyer");
        var bag=p.getInventory();
        var chest=new ItemStack(EquipmentContent.CHEST.get());
        EquipmentProgress.experience(chest,"Protection",2304);
        chest=EquipmentProgress.plan(chest,new ItemStack(Items.NETHERITE_INGOT),true).result();
        chest=EquipmentProgress.plan(chest,new ItemStack(Items.COPPER_INGOT),true).result();
        h.assertTrue(Metalwork.core(chest)==Items.NETHERITE_INGOT&&Metalwork.paid(chest,Items.COPPER_INGOT)==1,"fixture");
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
        var stronger=new OmniMaterial(copper.material(),copper.color(),copper.durability(),copper.speed(),
            copper.enchantability(),copper.damage(),.65f,copper.toughness(),copper.trait(),copper.core());
        try{
            for(boolean equipped:new boolean[]{false,true}){
                purchase(b,equipped,LOW,HIGH,()->materials.put(key,stronger));
                purchase(b,equipped,HIGH,LOW,()->materials.put(key,copper));
            }
        }finally{
            materials.put(key,copper);
        }
        h.assertTrue(OmniMaterial.of(Items.COPPER_INGOT)==copper,"copper was not restored");
        h.succeed();
    }
}
