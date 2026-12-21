package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class AssayFreightGameTests {
    @GameTest(template="test_room",timeoutTicks=490)
    public static void reclaimedWorkshopKilnCanSignBothAssayReceipts(GameTestHelper h){
        var p=CopperlineGameTests.actor(h.getLevel(),new GameProfile(UUID.randomUUID(),"KilnAssayer"));
        var k=IntegratedKilnGameTests.kiln(h,new BlockPos(2,2,2));var pos=k.getBlockPos();
        p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()+1.5);
        var fine=BuiltInRegistries.ITEM.get(Copperline.id("iron_fines"));
        var grains=new ItemStack(BuiltInRegistries.ITEM.get(Copperline.id("washed_iron_grain")),2);
        k.setItem(IntegratedKilnEntity.baySlot(0,0),new ItemStack(fine));
        k.setItem(IntegratedKilnEntity.baySlot(1,0),new ItemStack(Items.COAL));
        h.runAtTickTime(220,()->{
            h.assertTrue(!Copperline.has(p,"assay/dry_receipt") && k.countItem(Items.IRON_NUGGET)==1,
                    "automated smelt must wait for a player's result collection");
            var menu=KilnSideGameTests.open(p,k,4);menu.clickMenuButton(p,2);menu.clicked(3,0,ClickType.PICKUP,p);
            h.assertTrue(Copperline.has(p,"assay/dry_receipt") && menu.getCarried().is(Items.IRON_NUGGET),
                    "manual take from the Integrated Kiln did not sign the dry receipt");
            p.getInventory().setItem(12,grains.copy());
            CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),p.getInventory().getItem(12));
            h.assertTrue(!Copperline.has(p,"assay/wash_receipt"),"unfired grains signed the wet receipt");
            k.setItem(IntegratedKilnEntity.baySlot(0,0),p.getInventory().removeItem(12,1));
        });
        h.runAtTickTime(445,()->{
            var menu=KilnSideGameTests.open(p,k,5);menu.clickMenuButton(p,2);menu.clicked(3,0,ClickType.PICKUP,p);
            h.assertTrue(Copperline.has(p,"assay/wash_receipt") && menu.getCarried().is(Items.IRON_NUGGET),
                    "manual take after firing a washed grain did not sign the wet receipt");
            h.succeed();
        });
    }
    @GameTest(template="test_room")
    public static void receivingClerkSignsOnlyForAWholeDeliveredSample(GameTestHelper h){
        var l=h.getLevel();var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"AssayPorter"));
        var home=h.absolutePos(new BlockPos(2,2,2)); var far=home.east(3);
        var data=Copperline.data(p);
        // A previously signed and tuned line. The existing route tests cover site distance and commissioning.
        for(var pos:new BlockPos[]{home,far}){
            CopperlineGameTests.station(l,pos);
            ((BarrelBlockEntity)l.getBlockEntity(pos)).getPersistentData().putUUID(Copperline.OWNER,p.getUUID());
        }
        data.putLong(Copperline.HOME,home.asLong());data.putLong(Copperline.FIELD,far.asLong());
        Copperline.record(p,Copperline.AGE);Copperline.record(p,Copperline.TUNED);data.putBoolean("attuned",true);
        var a=(BarrelBlockEntity)l.getBlockEntity(home);var b=(BarrelBlockEntity)l.getBlockEntity(far);
        var grain=BuiltInRegistries.ITEM.get(Copperline.ZINC_SAMPLE);
        h.assertTrue(grain!=Items.AIR,"washed zinc is not registered");
        a.setItem(0,new ItemStack(grain));
        h.assertTrue(CopperlineGameTests.use(p,home,Items.REDSTONE,2)==1 && b.countItem(grain)==1
                && !Copperline.has(p,Copperline.ASSAY_DELIVERED),"one grain completed a two-grain consignment");
        b.clearContent();
        var counterfeit=new ItemStack(Items.IRON_NUGGET,2);
        counterfeit.set(DataComponents.CUSTOM_NAME,Component.literal("Washed Zinc Grain"));a.setItem(1,counterfeit);
        h.assertTrue(CopperlineGameTests.use(p,home,Items.REDSTONE,2)==1 && !Copperline.has(p,Copperline.ASSAY_DELIVERED),
                "a renamed nugget counted as a zinc sample");
        var sample=new ItemStack(grain,2);sample.set(DataComponents.CUSTOM_NAME,Component.literal("Lot 14"));
        a.setItem(4,sample.copy());
        for(int i=0;i<b.getContainerSize();i++)b.setItem(i,new ItemStack(Items.DIRT,64));
        h.assertTrue(CopperlineGameTests.use(p,home,Items.REDSTONE,2)==2 && a.countItem(grain)==2
                && !Copperline.has(p,Copperline.ASSAY_DELIVERED),"full receiving station paid or signed a refused load");
        b.clearContent();
        h.assertTrue(CopperlineGameTests.use(p,home,Items.REDSTONE,2)==1 && a.isEmpty() && ItemStack.matches(sample,b.getItem(0))
                && Copperline.has(p,Copperline.ASSAY_DELIVERED),"delivered cargo, cost or assay receipt incorrect");
        h.succeed();
    }
}
