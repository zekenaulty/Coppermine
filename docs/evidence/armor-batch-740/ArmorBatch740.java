package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.zythis.coppermine.ToolmakingMenu.*;

/** Run only in a fresh, filtered test export. No config file save. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ArmorBatch740 {
    static long change(ProjectTableGameTests.Bench b){
        long total=0;
        for(var stack:b.p.getInventory().items)if(!stack.isEmpty()){
            var p=Metalwork.payment(stack);
            b.h.assertTrue(p!=null&&p.item()==Items.COPPER_INGOT&&stack.getCount()<=stack.getMaxStackSize(),"change stack");
            total+=p.value()*stack.getCount();
        }
        return total;
    }

    @GameTest(template="test_room",batch="foundry_batch_740")
    public static void foundryLongArmorBatch(GameTestHelper h){
        var b=new ProjectTableGameTests.Bench(h);
        var bag=b.p.getInventory();
        var menu=new ToolmakingMenu(7,bag,b.table);
        b.p.containerMenu=menu;
        var chest=new ItemStack(EquipmentContent.CHEST.get());
        var id=EquipmentProgress.identity(chest);
        b.p.setItemSlot(EquipmentSlot.CHEST,chest);
        menu.broadcastChanges();
        h.assertTrue(menu.clickMenuButton(b.p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),"select");
        var growth=CopperlineConfig.INVEST_COST_GROWTH;
        var decay=CopperlineConfig.INVEST_FALLOFF;
        double oldGrowth=growth.get(),oldDecay=decay.get();
        var initial=chest.copy();
        var original=bag.save(new ListTag());
        try{
            var slot=menu.getSlot(MATERIAL);
            slot.set(new ItemStack(Items.COPPER_BLOCK));
            int old=menu.action(true);
            h.assertTrue(oldGrowth==.5&&oldDecay==.8&&menu.change(false)==8&&menu.change(true)==1
                &&EquipmentProgress.units(menu.preview(true))==4&&change(b)==0,"initial");
            growth.set(1.0);
            h.assertTrue(!menu.clickMenuButton(b.p,old)&&menu.action(true)!=old
                &&menu.change(false)==8&&menu.change(true)==3&&EquipmentProgress.units(menu.preview(true))==3
                &&original.equals(bag.save(new ListTag()))&&ItemStack.matches(chest,initial)&&slot.getItem().is(Items.COPPER_BLOCK),
                "stale batch under identical single");
            growth.set(0.0);
            decay.set(1.0);
            h.assertTrue(slot.remove(1).is(Items.COPPER_BLOCK),"fixture block");
            for(int i=1;i<=2;i++){
                var tender=new ItemStack(ResourceCompression.tierItem(Items.COPPER_BLOCK,9));
                long before=System.nanoTime();
                slot.set(tender);
                long quoted=System.nanoTime();
                int action=menu.action(true);
                var expected=menu.preview(true).copy();
                int count=i*256;
                h.assertTrue(menu.canApply()&&menu.cost(true)==1&&menu.change(true)==3486784401L-256
                    &&EquipmentProgress.units(expected)==count,"quote "+i);
                h.assertTrue(menu.clickMenuButton(b.p,action),"apply "+i);
                long applied=System.nanoTime();
                var equipped=b.p.getItemBySlot(EquipmentSlot.CHEST);
                h.assertTrue(!menu.clickMenuButton(b.p,action)&&!slot.hasItem()&&ItemStack.matches(equipped,expected)
                    &&EquipmentProgress.identity(equipped).equals(id)&&Metalwork.paid(equipped,Items.COPPER_INGOT)==count
                    &&equipped.getMaxDamage()==320+24*count&&equipped.getEnchantmentValue()==12+count
                    &&change(b)==i*(3486784401L-256)&&menu.getCarried().isEmpty(),"settlement "+i);
                var access=h.getLevel().registryAccess();
                h.assertTrue(ItemStack.matches(equipped,ItemStack.parse(access,equipped.save(access)).orElseThrow()),"round trip");
                System.out.println("ARMOR_BATCH_740 steps="+count+" change="+change(b)+" quote_ns="+(quoted-before)+" apply_ns="+(applied-quoted));
            }
        }finally{
            growth.set(oldGrowth);
            decay.set(oldDecay);
        }
        h.succeed();
    }
}
