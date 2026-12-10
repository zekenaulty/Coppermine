package dev.mycraft.copperline;

import com.mojang.logging.LogUtils;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class HandSiftingGameTests {
    private static final InteractionHand MAIN=InteractionHand.MAIN_HAND, OFF=InteractionHand.OFF_HAND;
    private static void aim(ServerPlayer p,BlockPos pos){
        p.setPos(pos.getX()+.5,pos.getY()+1.05,pos.getZ()+.5);p.setXRot(90);p.setYRot(0);
    }
    private static void use(ServerPlayer p,InteractionHand hand){
        p.gameMode.useItem(p,p.serverLevel(),p.getItemInHand(hand),hand);
    }
    private static void amounts(GameTestHelper h,ServerPlayer p,int cobble,int paid){
        h.assertTrue(p.getOffhandItem().is(Items.COBBLESTONE)&&p.getOffhandItem().getCount()==cobble,"offhand cobblestone count "+p.getOffhandItem()+" expected "+cobble);
        h.assertTrue(p.getInventory().countItem(Items.ANDESITE)==paid&&p.getInventory().countItem(Items.IRON_NUGGET)==paid,"wrong mineral payout "+p.getInventory().countItem(Items.ANDESITE)+"/"+p.getInventory().countItem(Items.IRON_NUGGET));
    }
    @GameTest(template="test_room",timeoutTicks=220)
    public static void missedHandSiftCannotPlaceOffhandCobble(GameTestHelper h){
        var l=h.getLevel();var p=RollCrusherGameTests.actor(l);
        var floor=h.absolutePos(new BlockPos(3,15,3));l.setBlockAndUpdate(floor,Blocks.STONE.defaultBlockState());
        l.setBlockAndUpdate(floor.above(),Blocks.AIR.defaultBlockState());
        var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false);
        p.setPos(floor.getX()+2.5,floor.getY()+1,floor.getZ()+.5);
        p.setItemInHand(MAIN,new ItemStack(RefinerContent.FIBER_MESH.get()));p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,8));
        for(int attempt=0;attempt<2;attempt++){
            if(attempt==1)p.getCooldowns().addCooldown(p.getMainHandItem().getItem(),40);
            use(p,MAIN);
            p.gameMode.useItemOn(p,l,p.getOffhandItem(),OFF,hit);
            h.assertTrue(l.isEmptyBlock(floor.above()),"offhand fallback placed the assay feed");
            amounts(h,p,8,0);
        }
        p.setItemInHand(MAIN,ItemStack.EMPTY);
        p.gameMode.useItemOn(p,l,p.getOffhandItem(),OFF,hit);
        h.assertTrue(l.getBlockState(floor.above()).is(Blocks.COBBLESTONE)&&p.getOffhandItem().getCount()==7,"ordinary offhand building should still work");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=220)
    public static void meshNeedsCorrectHandsHorizontalFlowAndFourCobblestone(GameTestHelper h){
        var l=h.getLevel();var p=RollCrusherGameTests.actor(l);var origin=h.absolutePos(new BlockPos(2,15,3));var stream=origin.east();
        HydraulicRigGameTests.flume(l,origin,Direction.EAST,1,4);
        var fiber=new ItemStack(RefinerContent.FIBER_MESH.get());fiber.set(DataComponents.CUSTOM_NAME,Component.literal("River net"));
        var high=origin.south(3);for(var side:Direction.Plane.HORIZONTAL)l.setBlockAndUpdate(high.relative(side),Blocks.STONE.defaultBlockState());
        h.startSequence().thenWaitUntil(()->h.assertTrue(l.getFluidState(stream).getFlow(l,stream).horizontalDistanceSqr()>0.01,"waiting for real stream"))
        .thenExecute(()->{
            p.setItemInHand(MAIN,fiber.copy());p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,12));
            aim(p,origin);h.assertTrue(l.getFluidState(origin).isSource(),"still water fixture");use(p,MAIN);amounts(h,p,12,0);
            l.setBlockAndUpdate(high,Fluids.FLOWING_WATER.getFlowing(8,true).createLegacyBlock());
            h.assertTrue(!l.getFluidState(high).isSource()&&l.getFluidState(high).getFlow(l,high).horizontalDistanceSqr()<.01,"vertical-only fixture");aim(p,high);use(p,MAIN);amounts(h,p,12,0);
            aim(p,stream);p.setItemInHand(MAIN,new ItemStack(Items.COBBLESTONE,12));p.setItemInHand(OFF,fiber.copy());use(p,OFF);
            h.assertTrue(p.getMainHandItem().getCount()==12&&ItemStack.matches(p.getOffhandItem(),fiber)&&p.getInventory().countItem(Items.ANDESITE)==0,"reversed hands paid");
            p.setItemInHand(MAIN,new ItemStack(RefinerContent.COPPER_MESH.get()));p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,12));use(p,MAIN);amounts(h,p,12,0);
            p.setItemInHand(MAIN,fiber.copy());p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,3));use(p,MAIN);amounts(h,p,3,0);
            p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,12));p.getAbilities().mayBuild=false;use(p,MAIN);amounts(h,p,12,0);
            h.assertTrue(!Copperline.has(p,"quarry/first_hand_sift")&&!p.getCooldowns().isOnCooldown(fiber.getItem()),"one of the invalid uses paid or armed a cooldown");
            p.getAbilities().mayBuild=true;use(p,MAIN);amounts(h,p,8,1);
            h.assertTrue(ItemStack.matches(p.getMainHandItem(),fiber)&&Copperline.has(p,"quarry/first_hand_sift")&&p.getCooldowns().isOnCooldown(fiber.getItem()),"valid sift lost physical net or omitted cooldown or journal");
            use(p,MAIN);amounts(h,p,8,1);
            // Synthetic players used by GameTest aren't in the online tick list. Drive the vanilla cooldown clock.
            for(int i=0;i<39;i++)p.getCooldowns().tick();use(p,MAIN);amounts(h,p,8,1);
            p.getCooldowns().tick();use(p,MAIN);amounts(h,p,4,2);
            h.assertTrue(ItemStack.matches(p.getMainHandItem(),fiber),"repeat use modified the named reusable tool");
            h.assertTrue(MiningSkill.marks(p)==4,"two paid hand sifts did not credit four mining marks");
            LogUtils.getLogger().info("HAND_SIFT source/vertical/reversed hands/copper mesh/3 cobble/denied edit all retained stock. Two paid uses of named Fiber Mesh with 40-tick cooldown gave 2 andesite and 2 nuggets from 8 cobblestone.");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void handSiftingTriggersMiningPocketsWithEarlyCopperAndZinc(GameTestHelper h){
        var l=h.getLevel();var p=RollCrusherGameTests.actor(l);var origin=h.absolutePos(new BlockPos(2,15,3));var stream=origin.east();
        HydraulicRigGameTests.flume(l,origin,Direction.EAST,1,4);
        h.startSequence().thenWaitUntil(()->h.assertTrue(l.getFluidState(stream).getFlow(l,stream).horizontalDistanceSqr()>0.01,"waiting for stream"))
        .thenExecute(()->{
            p.setItemInHand(MAIN,new ItemStack(RefinerContent.FIBER_MESH.get()));
            p.setItemInHand(OFF,new ItemStack(Items.COBBLESTONE,8));
            Copperline.child(Copperline.data(p),"Mining").putInt("Dry",11);
            aim(p,stream);use(p,MAIN);
            var inv=p.getInventory();
            int panned=inv.countItem(com.simibubi.create.AllItems.COPPER_NUGGET.get())
                +inv.countItem(com.simibubi.create.AllItems.ZINC_NUGGET.get())
                +inv.countItem(Items.COAL)+inv.countItem(Items.FLINT);
            h.assertTrue(MiningSkill.marks(p)==2&&panned>=2&&p.totalExperience>=11,"hand-sift mining pocket or XP did not pay");
        }).thenSucceed();
    }
}
