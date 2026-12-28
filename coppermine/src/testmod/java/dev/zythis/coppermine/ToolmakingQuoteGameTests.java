package dev.zythis.coppermine;

import java.util.ArrayDeque;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerSynchronizer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ToolmakingMenu.*;

/** Deliver native slot and data changes one at a time to a separate predicting viewer (#750). */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ToolmakingQuoteGameTests {
    private static final class Pair implements ContainerSynchronizer {
        final GameTestHelper h;
        final Player viewer;
        final ProjectTableGameTests.Bench bench;
        final ToolmakingMenu server,local;
        final ArrayDeque<Runnable> replies=new ArrayDeque<>();

        Pair(GameTestHelper h,boolean worn){
            this.h=h;
            bench=new ProjectTableGameTests.Bench(h);
            h.assertTrue(bench.table.installModule(new ItemStack(ToolmakingContent.MODULE.get())),"module");
            server=new ToolmakingMenu(7,bench.p.getInventory(),bench.table);
            bench.p.containerMenu=server;
            var piece=new ItemStack(EquipmentContent.CHEST.get());
            EquipmentProgress.identity(piece);
            if(worn){
                bench.p.setItemSlot(EquipmentSlot.CHEST,piece);
                h.assertTrue(server.clickMenuButton(bench.p,SELECT_TARGET_BASE+EquippedWorkpiece.Source.CHEST.ordinal()),"select");
            }else server.getSlot(TOOL).set(piece);
            server.getSlot(MATERIAL).set(new ItemStack(Items.COPPER_BLOCK));
            viewer=h.makeMockPlayer(GameType.SURVIVAL);
            viewer.setPos(bench.p.position());
            local=new ToolmakingMenu(7,viewer.getInventory(),bench.table);
            viewer.containerMenu=local;
            server.setSynchronizer(this);
            complete();
            h.assertTrue(local.equippedMode()==worn&&local.change(false)==8&&local.change(true)==1
                    &&local.preview().getMaxDamage()==344&&local.preview(true).getMaxDamage()==391,"initial copper");
        }

        @Override public void sendInitialData(AbstractContainerMenu m,NonNullList<ItemStack> items,ItemStack carried,int[] data){
            int state=m.incrementStateId();
            var copy=items.stream().map(ItemStack::copy).toList();
            replies.add(()->local.initializeContents(state,copy,carried.copy()));
            for(int i=0;i<data.length;i++)sendDataChange(m,i,data[i]);
        }
        @Override public void sendSlotChange(AbstractContainerMenu m,int index,ItemStack stack){
            int state=m.incrementStateId();
            var copy=stack.copy();
            replies.add(()->local.setItem(index,state,copy));
        }
        @Override public void sendDataChange(AbstractContainerMenu m,int index,int value){
            replies.add(()->local.setData(index,(short)value));
        }
        @Override public void sendCarriedChange(AbstractContainerMenu m,ItemStack stack){
            var copy=stack.copy();
            replies.add(()->local.setCarried(copy));
        }

        void pending(){
            h.assertTrue(!local.quoteReady()&&local.preview().isEmpty()&&local.preview(true).isEmpty()
                    &&!local.getSlot(RESULT).isActive()&&!local.canApply(),"mixed quote exposed before last field");
        }
        void complete(){
            h.assertTrue(!replies.isEmpty(),"missing synchronization");
            while(replies.size()>1){
                replies.remove().run();
                pending();
            }
            replies.remove().run();
            h.assertTrue(local.quoteReady()&&local.quoteRevision()==server.quoteRevision()
                    &&ItemStack.matches(local.preview(),server.preview())&&ItemStack.matches(local.preview(true),server.preview(true))
                    &&local.change(false)==server.change(false)&&local.change(true)==server.change(true),"incomplete quote");
        }
        void predict(ItemStack cursor){
            local.setCarried(cursor);
            local.clicked(MATERIAL,0,ClickType.PICKUP,viewer);
            pending();
        }
        void update(ItemStack material){
            server.suppressRemoteUpdates();
            server.getSlot(MATERIAL).set(material);
            server.setRemoteSlot(MATERIAL,material.copy());
            server.resumeRemoteUpdates();
            server.broadcastChanges();
        }
    }

    @GameTest(template="test_room",batch="toolmaking_quote")
    public static void liftingPaymentHidesBothQuotesUntilTheRemovalArrives(GameTestHelper h){
        var p=new Pair(h,false);
        int old=p.local.action(true);
        p.predict(ItemStack.EMPTY);
        h.assertTrue(p.local.getCarried().is(Items.COPPER_BLOCK)&&!p.local.getSlot(MATERIAL).hasItem(),"prediction");
        p.update(ItemStack.EMPTY);
        h.assertTrue(!p.server.clickMenuButton(p.bench.p,old)&&EquipmentProgress.units(p.server.workpiece())==0,"stale action");
        p.complete();
        h.assertTrue(p.local.preview().isEmpty()&&p.local.change(false)==0&&p.local.change(true)==0,"stale change");
        h.succeed();
    }

    @GameTest(template="test_room",batch="toolmaking_quote")
    public static void swappedFamilyNeedsItsOwnCostResultAndDenomination(GameTestHelper h){
        var p=new Pair(h,false);
        int old=p.local.action(false),rendered=p.local.quoteRevision();
        p.predict(new ItemStack(Items.QUARTZ_BLOCK));
        h.assertTrue(p.local.getSlot(MATERIAL).getItem().is(Items.QUARTZ_BLOCK)&&p.local.change(false)==8,"old amount window");
        p.update(new ItemStack(Items.QUARTZ_BLOCK));
        h.assertTrue(!p.server.clickMenuButton(p.bench.p,old)&&p.server.getSlot(MATERIAL).hasItem(),"stale placed action");
        p.complete();
        h.assertTrue(!p.local.canConfirm(rendered,false)&&p.local.canConfirm(p.local.quoteRevision(),false),"unseen replacement");
        h.assertTrue(p.local.change(false)==3&&p.local.preview().getMaxDamage()==320
                &&Metalwork.paid(p.local.preview(),Items.QUARTZ)==1,"wrong family");
        h.succeed();
    }

    @GameTest(template="test_room",batch="toolmaking_quote")
    public static void equippedSwapResistsASecondPredictionAndStaleApply(GameTestHelper h){
        var p=new Pair(h,true);
        int old=p.local.action(true);
        var worn=p.viewer.getItemBySlot(EquipmentSlot.CHEST).copy();
        p.viewer.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        p.pending();
        p.viewer.setItemSlot(EquipmentSlot.CHEST,worn);
        h.assertTrue(p.local.quoteReady(),"restored equipped address");
        p.predict(new ItemStack(Items.QUARTZ_BLOCK));
        p.update(new ItemStack(Items.QUARTZ_BLOCK));
        // The server accepted the predicted slot, so an ordinary reply need not echo it.
        p.local.clicked(MATERIAL,0,ClickType.PICKUP,p.viewer);
        h.assertTrue(p.local.getSlot(MATERIAL).getItem().is(Items.COPPER_BLOCK),"reverse prediction");
        while(!p.replies.isEmpty())p.replies.remove().run();
        p.pending();
        h.assertTrue(!p.server.clickMenuButton(p.bench.p,old)&&EquipmentProgress.units(p.bench.p.getItemBySlot(EquipmentSlot.CHEST))==0
                &&p.server.getSlot(MATERIAL).getItem().is(Items.QUARTZ_BLOCK),"stale equipped action");
        p.update(new ItemStack(Items.COPPER_BLOCK));
        p.complete();
        h.assertTrue(p.local.change(false)==8&&p.local.action(true)!=old,"recycled quote");
        h.succeed();
    }

    @GameTest(template="test_room",batch="toolmaking_quote")
    public static void quoteMirrorsAreReadOnlyAndFullSyncRebuildsTheDisplay(GameTestHelper h){
        var p=new Pair(h,false);
        var material=p.local.getSlot(MATERIAL);
        material.getItem().set(DataComponents.CUSTOM_NAME,Component.literal("Another block"));
        p.pending();
        p.server.broadcastFullState();
        p.complete();
        for(int i=p.server.slots.size()-3;i<p.server.slots.size();i++){
            var slot=p.server.getSlot(i);
            h.assertTrue(!slot.isActive()&&!slot.mayPickup(p.bench.p)&&!slot.mayPlace(new ItemStack(Items.STONE))
                    &&slot.remove(1).isEmpty()&&p.server.quickMoveStack(p.bench.p,i).isEmpty(),"extractable display");
            p.server.clicked(i,0,ClickType.PICKUP,p.bench.p);
        }
        h.assertTrue(p.server.getCarried().isEmpty()&&p.server.getSlot(MATERIAL).getItem().getCount()==1
                &&p.server.getSlot(TOOL).getItem().getCount()==1,"mirror stock");
        h.succeed();
    }
}
