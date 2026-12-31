package dev.zythis.coppermine;

import io.netty.buffer.Unpooled;
import java.util.Arrays;
import net.minecraft.core.NonNullList;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerSynchronizer;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.IntegrationPlan.Mastery.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorksCommissionGameTests {
    private static ProjectTableMenu mirror(ProjectTableMenu server, ServerPlayer player) {
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(),player.registryAccess());
        buffer.writeBlockPos(server.pos());
        var client = new ProjectTableMenu(server.containerId,player.getInventory(),buffer);
        buffer.release();
        server.setSynchronizer(new ContainerSynchronizer() {
            public void sendInitialData(AbstractContainerMenu menu, NonNullList<ItemStack> items, ItemStack cursor, int[] values) {
                for (int i=0;i<values.length;i++) client.setData(i,(short)values[i]);
            }
            public void sendDataChange(AbstractContainerMenu menu,int index,int value) { client.setData(index,(short)value); }
            public void sendSlotChange(AbstractContainerMenu menu,int index,ItemStack stack) {}
            public void sendCarriedChange(AbstractContainerMenu menu,ItemStack stack) {}
        });
        return client;
    }

    private static void watch(ServerPlayer p, BlockPos at) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        FanWorksGameTests.click(p,at,Direction.NORTH,true);
    }

    private static QuarryRefineryEntity quarry(GameTestHelper h, BlockPos at) {
        var level = h.getLevel();
        level.setBlockAndUpdate(at, RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        RollCrusherGameTests.motor(level,at.west(),Direction.EAST,128);
        return (QuarryRefineryEntity) level.getBlockEntity(at);
    }

    @GameTest(template="test_room", timeoutTicks=400)
    public static void worksNeedOnlyTheOldLessonsWhileBothRunsStayOptional(GameTestHelper h) {
        var level = h.getLevel();
        var crusher = RollCrusherGameTests.kit(h,h.absolutePos(new BlockPos(3,3,2)),Direction.NORTH);
        crusher.inward(64);
        var line = quarry(h,h.absolutePos(new BlockPos(3,3,5)));
        var table = WorkshopPlanningGameTests.table(h,new BlockPos(6,3,4));
        var plan = FabricationKnowledgeGameTests.plan(h,"refinery_works");
        var maker = crusher.p();
        var guest = IntegratedKilnGameTests.actor(h,crusher.left());
        var departed = IntegratedKilnGameTests.actor(h,crusher.left());
        var refused = IntegratedKilnGameTests.actor(h,crusher.left());
        int both = CRUSHER_GRIT.bit | QUARRY_FINES.bit;
        Copperline.record(maker,RefinerCommission.MILL);
        Copperline.record(maker,Copperline.SURVEY); // set the sign bit of the lower packet
        var before = earned(maker);
        for (int i=0;i<plan.getIngredients().size();i++) {
            var ingredient = plan.getIngredients().get(i);
            if (ingredient.isEmpty()) continue;
            var sample = ingredient.getItems()[0].copyWithCount(1);
            int cell = i%plan.shape().getWidth()+3*(i/plan.shape().getWidth());
            table.setItem(cell,sample.copy());
            h.assertTrue(table.depositDrawer(-1,sample,false).isEmpty(),"fixture could not stock the worker");
        }
        var preview = new ProjectTableMenu(1,maker.getInventory(),table);
        var client = mirror(preview,maker);
        h.assertTrue(client.missingMastery()==ROLLS.bit && client.mastery()==before,"signed slot sync lost the missing crushing lesson");
        h.assertTrue(preview.getSlot(0).getItem().isEmpty() && ProjectCrafting.plan(maker,table)==null,
                "a complete stockpile bypassed the crushing lesson");
        h.assertTrue(!GolemFabrication.run(level,plan,before,List.of(table),false,false).blocker().isEmpty(),
                "an untrained worker spent the stock");
        Copperline.record(maker,RefinerCommission.ROLLS);
        h.assertTrue((earned(maker)&both)==0 && plan.missing(earned(maker))==0,"Works still asks for an optional run");
        h.startSequence().thenWaitUntil(()->h.assertTrue(crusher.a().drive().equals("inward")
                        && line.isRunning(),"waiting for native drives"))
            .thenExecute(()->{
                for (var player : List.of(guest,departed,refused)) {
                    watch(player,crusher.left());
                    watch(player,line.getBlockPos());
                }
                departed.setPos(crusher.left().getX()+12,crusher.left().getY(),crusher.left().getZ());
                refused.getAbilities().mayBuild=false;
                maker.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COBBLED_DEEPSLATE));
                FanWorksGameTests.click(maker,crusher.left(),Direction.NORTH,false);
                h.assertTrue(maker.getMainHandItem().isEmpty(),"crusher did not admit a hand-fed charge");
                h.assertTrue((earned(maker)&both)==0 && (earned(guest)&both)==0,"selection or input signed a trial");
            })
            .thenWaitUntil(()->h.assertTrue(!crusher.out().extractItem(0,64,true).isEmpty(),"waiting for real grit"))
            .thenExecute(()->{
                h.assertTrue((earned(maker)&both)==CRUSHER_GRIT.bit && Copperline.has(maker,CRUSHER_GRIT.advancement),"crusher run missed its quest or signed the other");
                RollCrusherGameTests.drainCertain(crusher.out());
                h.assertTrue(!crusher.a().kit().has(FanModuleContent.CARGO.get()),"witness metadata prevents compaction");
                maker.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COBBLESTONE));
                FanWorksGameTests.click(maker,line.getBlockPos(),Direction.NORTH,false);
                h.assertTrue(maker.getMainHandItem().isEmpty(),"quarry did not accept the cobble");
            })
            .thenWaitUntil(()->h.assertTrue(QUARRY_FINES.in(earned(maker)),"waiting for all three fines"))
            .thenExecute(()->{
                h.assertTrue((earned(guest)&both)==both && guest.getMainHandItem().is(Items.PAPER),
                        "an authorized co-worker missed the witnessed run or spent their paper");
                h.assertTrue((earned(departed)&both)==0 && (earned(refused)&both)==0,
                        "an absent or newly forbidden witness got credit");
                preview.broadcastChanges();
                h.assertTrue(client.mastery()==earned(maker) && client.missingMastery()==0,"client lost high knowledge bits");
                h.assertTrue(ProjectCrafting.plan(maker,table)!=null,
                        "the original lessons did not unlock the stocked drawing");
                h.assertTrue(GolemFabrication.run(level,plan,earned(maker),List.of(table),false,false)
                        .product().is(AdvancedWorksContent.WORKS.get()),"worker lost parts or ignored new knowledge");
                var outlet = line.itemPort(Direction.DOWN);
                for (int i=0;i<outlet.getSlots();i++) outlet.extractItem(i,64,false);
                var kit = new ItemStack(RefinerContent.QUARRY_REFINERY.get());
                kit.applyComponents(line.collectComponents());
                h.assertTrue(!kit.has(FanModuleContent.CARGO.get()),"trial left a packed quarry nonempty");
            }).thenSucceed();
    }

    @GameTest(template="test_room", timeoutTicks=400)
    public static void quarryWitnessRequiresDeliveredFinesAndFreshOutput(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(3,3,3));
        var line = quarry(h,pos);
        var player = IntegratedKilnGameTests.actor(h,pos);
        var full = line.transferStock();
        Arrays.setAll(full,i->i==0 ? ItemStack.EMPTY : new ItemStack(Items.DIRT,64));
        line.applyTransferStock(full);
        line.setOverflow(RefineryOverflow.Mode.ALL);
        watch(player,pos);
        var in = line.itemPort(Direction.UP);
        h.assertTrue(in.insertItem(0,new ItemStack(Items.COBBLESTONE),true).isEmpty()
                && !QUARRY_FINES.in(earned(player)),"a simulated load signed the trial");
        in.insertItem(0,new ItemStack(Items.COBBLESTONE),false);
        h.startSequence().thenWaitUntil(()->h.assertTrue(!line.overflow.totals.isEmpty(),"waiting for discarded fines"))
            .thenExecute(()->{
                h.assertTrue(!QUARRY_FINES.in(earned(player)),"discarded output signed the trial");
                var out = line.itemPort(Direction.DOWN);
                for (int i=0;i<out.getSlots();i++) out.extractItem(i,64,false);
                in.insertItem(0,new ItemStack(Items.COBBLESTONE),false);
            })
            .thenWaitUntil(()->h.assertTrue(QUARRY_FINES.in(earned(player)),"a fresh successful run did not teach the trial"))
            .thenExecute(()->{
                var late = IntegratedKilnGameTests.actor(h,pos);
                watch(late,pos);
                line.itemPort(Direction.DOWN).extractItem(0,64,false);
                h.assertTrue(!QUARRY_FINES.in(earned(late)),"a late reader learned from old output");
                var menu = new QuarryOrderMenu(43, player.getInventory(),line);
                player.containerMenu=menu;
                h.assertTrue(!menu.clickMenuButton(player,QuarryOrderMenu.CLEAR_LOG),"reset changed a custom setting");
                line.setOverflow(RefineryOverflow.Mode.EXCESS);
                h.assertTrue(!menu.clickMenuButton(player,QuarryOrderMenu.CLEAR_LOG),"reset allowed with delivered stock");
                var out = line.itemPort(Direction.DOWN);
                for (int i=0;i<out.getSlots();i++) out.extractItem(i,64,false);
                h.assertTrue(menu.clickMenuButton(player,QuarryOrderMenu.CLEAR_LOG) && line.overflow.pristine(),
                        "an empty quarry could not clear its disposal log");
                var kit = new ItemStack(RefinerContent.QUARRY_REFINERY.get());
                kit.applyComponents(line.collectComponents());
                h.assertTrue(!kit.has(FanModuleContent.CARGO.get()),"a past discard still blocked compaction");
                player.containerMenu=player.inventoryMenu;
            }).thenSucceed();
    }

    @GameTest(template="test_room", timeoutTicks=400)
    public static void anOlderMakerCanStillFinishTheRunsAndBuyAReplacement(GameTestHelper h) {
        var crusher = RollCrusherGameTests.kit(h,h.absolutePos(new BlockPos(3,3,3)),Direction.NORTH);
        crusher.inward(64);
        var legacy = crusher.p();
        // The previous version gave older makers both lesson bits without either advancement.
        Copperline.data(legacy).putInt("FabricationKnowledge",CRUSHER_GRIT.bit|QUARRY_FINES.bit);
        Copperline.data(legacy).putBoolean("WorksBeforeCommissioning",true);
        var blocked = IntegratedKilnGameTests.actor(h,crusher.left());
        for (var player : List.of(legacy,blocked)) Copperline.record(player,"quarry/made_refinery_works");
        var works = MiningShop.STOCK.stream().filter(o->o.id().equals("refinery_works")).findFirst().orElseThrow();
        h.assertTrue((earned(blocked)&(CRUSHER_GRIT.bit|QUARRY_FINES.bit))==0
                && works.denial(blocked,IndustrialProfile.NORMAL)==null,"the shop still wants the optional runs");
        h.assertTrue(CRUSHER_GRIT.in(earned(legacy)) && !Copperline.has(legacy,CRUSHER_GRIT.advancement),"unexpected legacy state");
        h.startSequence().thenWaitUntil(()->h.assertTrue(crusher.a().drive().equals("inward"),"waiting for the drive"))
            .thenExecute(()->{
                legacy.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COBBLED_DEEPSLATE));
                FanWorksGameTests.click(legacy,crusher.left(),Direction.NORTH,false);
            })
            .thenWaitUntil(()->h.assertTrue(Copperline.has(legacy,CRUSHER_GRIT.advancement),"an older maker could not finish the optional quest"))
            .thenSucceed();
    }
}
