package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.crusher.*;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class RollCrusherGameTests{
    static ServerPlayer actor(ServerLevel l){var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"RollKeeper"));p.setShiftKeyDown(false);return p;}
    static void place(ServerPlayer p,BlockPos pos,Direction front){
        p.setYRot(front.getOpposite().toYRot());p.setPos(pos.getX()+.5+front.getStepX()*2,pos.getY(),pos.getZ()+.5+front.getStepZ()*2);
        var floor=pos.below();p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false));
    }
    /** Everything in an outlet, minus the chance bone meal that crushed deepslate may roll. */
    static java.util.List<ItemStack> drainCertain(net.neoforged.neoforge.items.IItemHandler out){
        var got=new java.util.ArrayList<ItemStack>();
        for(int i=0;i<16;i++){var s=out.extractItem(0,64,false);if(s.isEmpty())break;if(!s.is(Items.BONE_MEAL))got.add(s);}
        return got;
    }
    static void motor(ServerLevel l,BlockPos pos,Direction facing,int actual){
        l.setBlockAndUpdate(pos,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,facing));
        ((CreativeMotorBlockEntity)l.getBlockEntity(pos)).generatedSpeed.setValue(actual*facing.getAxisDirection().getStep());
    }
    record Rig(ServerLevel l,BlockPos left,Direction front,ServerPlayer p){
        Direction across(){return front.getCounterClockWise();}
        BlockPos right(){return left.relative(across());}
        RollCrusherEntity a(){return (RollCrusherEntity)l.getBlockEntity(left);}
        RollCrusherEntity b(){return (RollCrusherEntity)l.getBlockEntity(right());}
        IItemHandler in(){return l.getCapability(Capabilities.ItemHandler.BLOCK,left,Direction.UP);}
        IItemHandler out(){return l.getCapability(Capabilities.ItemHandler.BLOCK,a().integrated()?left:right(),Direction.DOWN);}
        void power(int a,int b){motor(l,left.relative(across().getOpposite()),across(),a);if(!a().integrated())motor(l,right().relative(across()),across().getOpposite(),b);}
        void inward(int rpm){power(-front.getAxisDirection().getStep()*rpm,front.getAxisDirection().getStep()*rpm);}
    }
    static Rig kit(GameTestHelper h,BlockPos left,Direction front){
        var l=h.getLevel();var p=actor(l);var r=new Rig(l,left,front,p);l.setBlockAndUpdate(left.below(),Blocks.STONE.defaultBlockState());
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(RefinerContent.ROLL_CRUSHER.get()));place(p,left,front);
        h.assertTrue(p.getMainHandItem().isEmpty()&&r.a()!=null&&r.a().integrated()&&r.a().peer()==null,"one real kit failed to place an integrated housing "+front);
        return r;
    }
    /** Rebuild the linked, saved 0.21 layout. No current item places a new linked pair. */
    static Rig legacy(GameTestHelper h,BlockPos left,Direction front){
        var l=h.getLevel();var r=new Rig(l,left,front,actor(l));var state=RefinerContent.ROLL_CRUSHER.get().defaultBlockState().setValue(RollCrusherBlock.FACING,front);
        l.setBlockAndUpdate(left.below(),Blocks.STONE.defaultBlockState());l.setBlockAndUpdate(left,state);l.setBlockAndUpdate(r.right(),state.setValue(RollCrusherBlock.RIGHT,true));
        var pair=UUID.randomUUID();r.a().pair=pair;r.b().pair=pair;
        h.assertTrue(!r.a().integrated()&&r.a().peer()==r.b()&&r.b().peer()==r.a(),"legacy layout did not link");
        return r;
    }
    static void compare(GameTestHelper h,int rpm){
        var l=h.getLevel();var r=kit(h,h.absolutePos(new BlockPos(5,4,2)),Direction.NORTH);r.inward(rpm);
        var mid=h.absolutePos(new BlockPos(4,4,7));var wheel=AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.Z);
        l.setBlockAndUpdate(mid.east(),wheel);l.setBlockAndUpdate(mid.west(),wheel);
        motor(l,mid.east().south(),Direction.NORTH,rpm);motor(l,mid.west().south(),Direction.NORTH,-rpm);
        for(int x=-1;x<2;x++)l.setBlockAndUpdate(mid.offset(x,-1,0),Blocks.STONE.defaultBlockState());
        long[] time=new long[3];var seq=h.startSequence().thenWaitUntil(()->{
            var nativeState=l.getBlockState(mid);
            h.assertTrue(r.a().drive().equals("inward")&&AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(nativeState)&&nativeState.getValue(CrushingWheelControllerBlock.VALID)&&nativeState.getValue(CrushingWheelControllerBlock.FACING)==Direction.DOWN,"waiting for physical pairs "+r.a().readout().getString());
            h.assertTrue(r.a().getSpeed()==rpm&&r.a().network!=null&&r.b()==null
              &&r.a().calculateStressApplied()==2*BlockStressValues.getImpact(AllBlocks.CRUSHING_WHEEL.get()),"one shaft must pay for both native wheels");
        });
        for(int count:new int[]{1,64})seq=seq.thenExecute(()->{
            var n=(CrushingWheelControllerBlockEntity)l.getBlockEntity(mid);var input=new ItemStack(Items.COBBLED_DEEPSLATE,count);
            h.assertTrue(n.inventory.insertItem(0,input.copy(),false).isEmpty()&&r.in().insertItem(0,input,false).isEmpty(),"failed to admit batches");
            time[0]=h.getTick();time[1]=time[2]=-1;
        }).thenWaitUntil(()->{
            var n=(CrushingWheelControllerBlockEntity)l.getBlockEntity(mid);
            if(time[1]<0&&n.inventory.isEmpty())time[1]=h.getTick()-time[0];
            if(time[2]<0&&!r.out().extractItem(0,64,true).isEmpty())time[2]=h.getTick()-time[0];
            h.assertTrue(time[1]>=0&&time[2]>=0,"waiting for native/compact outputs "+time[1]+"/"+time[2]);
        }).thenExecute(()->{
            h.assertTrue(Math.abs(time[1]-time[2])<=1,"native and compact charge timing diverged "+time[1]+"/"+time[2]);
            int gravel=0,grit=0;var gritItem=BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:redstone_grit"));
            for(int i=0;i<4;i++){var s=r.out().extractItem(0,64,false);if(s.is(Items.GRAVEL))gravel+=s.getCount();if(s.is(gritItem))grit+=s.getCount();}
            h.assertTrue(gravel==count&&grit>=count&&grit<=2*count,"redstone grit and gravel not paid once per input: "+grit+" grit, "+gravel+" gravel");
            LogUtils.getLogger().info("ROLL_BENCH rpm={} size={} nativeTicks={} compactTicks={} gravel={} grit={}",rpm,count,time[1],time[2],gravel,grit);
        });
        seq.thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=1150)public static void bothRollsMatchNativeAt32(GameTestHelper h){compare(h,32);}
    @GameTest(template="test_room",timeoutTicks=1150)public static void bothRollsMatchNativeAt64(GameTestHelper h){compare(h,64);}
    @GameTest(template="test_room",timeoutTicks=1150)public static void bothRollsMatchNativeAt128(GameTestHelper h){compare(h,128);}
    @GameTest(template="test_room",timeoutTicks=600)public static void legacyRejectsWrongDriveAndNewKitFitsBesideSolidWall(GameTestHelper h){
        var l=h.getLevel();var abs=h.absolutePos(new BlockPos(4,4,4));var p=actor(l);
        l.setBlockAndUpdate(abs.below(),Blocks.STONE.defaultBlockState());l.setBlockAndUpdate(abs.west(),Blocks.GOLD_BLOCK.defaultBlockState());
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(RefinerContent.ROLL_CRUSHER.get()));place(p,abs,Direction.NORTH);
        h.assertTrue(p.getMainHandItem().isEmpty()&&l.getBlockEntity(abs) instanceof RollCrusherEntity one&&one.integrated()&&l.getBlockState(abs.west()).is(Blocks.GOLD_BLOCK),"current kit failed one-voxel placement against a solid wall");
        l.removeBlock(abs,false);h.assertTrue(l.getBlockState(abs.west()).is(Blocks.GOLD_BLOCK),"removing integrated housing destroyed its neighbour");l.removeBlock(abs.west(),false);var seq=h.startSequence();Rig[] rig=new Rig[1];var stock=new ItemStack(Items.COBBLESTONE);
        for(var f:new Direction[]{Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST})seq=seq.thenExecute(()->{
            rig[0]=legacy(h,abs,f);var r=rig[0];
            h.assertTrue(!r.in().insertItem(0,stock,true).isEmpty()&&r.l().getCapability(Capabilities.ItemHandler.BLOCK,abs,f)==null,"dry drive admitted feed or opens sideways item port");
            r.power(64,64);
        }).thenIdle(5).thenExecute(()->{
            var r=rig[0];h.assertTrue(r.a().drive().contains("together")&&!r.in().insertItem(0,stock,true).isEmpty(),"same-direction rolls accepted feed");
            r.power(64,-32);
        }).thenIdle(5).thenExecute(()->{
            var r=rig[0];h.assertTrue(r.a().drive().contains("match"),"mismatched gears accepted feed");r.inward(-64);
        }).thenIdle(5).thenExecute(()->{
            var r=rig[0];h.assertTrue(r.a().drive().contains("push up")&&!r.in().insertItem(0,stock,true).isEmpty(),"reverse rolls accepted feed");r.inward(64);
        }).thenWaitUntil(()->h.assertTrue(rig[0].in().insertItem(0,stock,false).isEmpty(),"waiting for inward pair "+f))
          .thenWaitUntil(()->h.assertTrue(rig[0].out().extractItem(0,1,false).is(Items.SAND),"native milling fallback did not produce sand "+f))
          .thenExecute(()->{
            var r=rig[0];l.removeBlock(abs,false);l.removeBlock(abs.relative(r.across().getOpposite()),false);l.removeBlock(r.right().relative(r.across()),false);
            h.assertTrue(l.getBlockState(r.right()).isAir(),"left removal orphaned the right head");
        });
        seq.thenSucceed();
    }
    static ItemStack pack(GameTestHelper h,Rig r,BlockPos struck){
        var l=r.l();var p=r.p();p.setShiftKeyDown(false);p.setPos(struck.getX()+.5,struck.getY(),struck.getZ()+1.5);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(p.gameMode.destroyBlock(struck),"could not mine "+struck);
        var entities=l.getEntitiesOfClass(ItemEntity.class,new AABB(struck).inflate(1.45));
        h.assertTrue(entities.size()==1&&entities.getFirst().getItem().is(RefinerContent.ROLL_CRUSHER.get().asItem())
                &&l.getBlockState(r.left()).isAir()&&l.getBlockState(r.right()).isAir(),"one mined head must return exactly one kit; found "+entities);
        var kit=entities.getFirst().getItem();entities.getFirst().discard();return kit;
    }
    @GameTest(template="works_lot",timeoutTicks=850)public static void crossChunkPackingRetainsOneBatchAndFrozenChanceProducts(GameTestHelper h){
        var l=h.getLevel();
        // Round to the nearest X seam. In the 24-wide lot, both heads and motors (x-2..x+1)
        // stay inside this test's plot for every alignment, including negative coordinates.
        var center=h.absolutePos(new BlockPos(12,4,14));
        var at=new BlockPos((center.getX()+8)&~15,center.getY(),center.getZ());
        var leftChunk=new ChunkPos(at);
        var rightChunk=new ChunkPos(at.west());
        h.assertTrue(leftChunk.x==rightChunk.x+1,"crusher must straddle a chunk boundary at "+at);
        TestChunkHolds.hold(l,leftChunk.x,leftChunk.z);
        TestChunkHolds.hold(l,rightChunk.x,rightChunk.z);
        h.testInfo.addListener(new GameTestListener(){
            private boolean released;
            private void release(){
                if(released)return;
                released=true;
                TestChunkHolds.release(l,leftChunk.x,leftChunk.z);
                TestChunkHolds.release(l,rightChunk.x,rightChunk.z);
            }
            @Override public void testStructureLoaded(GameTestInfo info){}
            @Override public void testPassed(GameTestInfo info,GameTestRunner runner){release();}
            @Override public void testFailed(GameTestInfo info,GameTestRunner runner){release();}
            @Override public void testAddedForRerun(GameTestInfo previous,GameTestInfo next,GameTestRunner runner){release();}
        });
        var r=legacy(h,at,Direction.NORTH);r.inward(64);var oldIn=r.in();var oldOut=r.out();var stock=new ItemStack(Items.GRAVEL,32);
        var frozen=new net.minecraft.nbt.CompoundTag[1];
        h.startSequence().thenWaitUntil(()->{
             TestChunkHolds.assertEntitiesReady(h,l,leftChunk);
             TestChunkHolds.assertEntitiesReady(h,l,rightChunk);
             h.assertTrue(r.in().insertItem(0,stock,false).isEmpty(),"waiting for active crossed seam");
         })
         .thenIdle(22).thenExecute(()->{
             var save=r.a().saveWithoutMetadata(l.registryAccess()).getCompound("RollStock").copy();
             h.assertTrue(save.contains("Batch")&&save.getFloat("Work")>20&&save.getFloat("Work")<250,"fixture not in progress");
             var kit=pack(h,r,r.right());h.assertTrue(kit.has(FanModuleContent.CARGO.get())&&kit.getMaxStackSize()==1&&kit.get(FanModuleContent.CARGO.get()).copyTag().equals(save),"right-head survival drop failed to recover actual in-progress left stock");
             r.p().setItemInHand(InteractionHand.MAIN_HAND,kit);place(r.p(),at,Direction.NORTH);
             h.assertTrue(r.a()!=null&&r.a().integrated(),"first unpack failed at "+at+": "+l.getBlockState(at));
             h.assertTrue(oldIn.insertItem(0,stock,true).getCount()==32&&oldOut.extractItem(0,64,false).isEmpty()&&r.a().saveWithoutMetadata(l.registryAccess()).getCompound("RollStock").equals(save),"reattachment revived stale ports or altered job");
         }).thenWaitUntil(()->{
             h.assertTrue(r.a()!=null&&r.a().integrated(),"unpacked crusher disappeared at "+at+": "+l.getBlockState(at));
             h.assertTrue(!r.out().getStackInSlot(0).isEmpty(),"waiting for frozen multi-output gravel batch");
         })
         .thenExecute(()->{
             frozen[0]=r.a().saveWithoutMetadata(l.registryAccess()).getCompound("RollStock").copy();
             var clone=r.a().saveWithFullMetadata(l.registryAccess());r.a().loadWithComponents(clone,l.registryAccess());
             h.assertTrue(r.a().integrated()&&r.b()==null,"mined legacy pair did not become a single new housing");
             for(int i=0;i<18;i++)r.in().extractItem(0,64,true);
             h.assertTrue(r.a().peer()==null&&r.a().saveWithoutMetadata(l.registryAccess()).getCompound("RollStock").equals(frozen[0]),"save/reload rerolled outputs or lost paired identity");
         }).thenIdle(40).thenExecute(()->{
             var kit=pack(h,r,r.left());h.assertTrue(kit.get(FanModuleContent.CARGO.get()).copyTag().equals(frozen[0]),"left break changed paid products");
             r.p().setItemInHand(InteractionHand.MAIN_HAND,kit);place(r.p(),at,Direction.NORTH);
             h.assertTrue(r.a()!=null&&r.a().integrated(),"second unpack failed at "+at+": "+l.getBlockState(at));
             int iron=0,copper=0,zinc=0,clay=0,total=0;for(int i=0;i<24;i++){var out=r.out().extractItem(0,64,false);total+=out.getCount();
                 if(!out.isEmpty())switch(BuiltInRegistries.ITEM.getKey(out.getItem()).toString()){case "coppermine:iron_fines"->iron+=out.getCount();case "coppermine:copper_fines"->copper+=out.getCount();case "coppermine:zinc_fines"->zinc+=out.getCount();case "coppermine:clay_dust"->clay+=out.getCount();}}
             int paid=0;for(var raw:frozen[0].getList("Products",net.minecraft.nbt.Tag.TAG_COMPOUND))paid+=ItemStack.parseOptional(l.registryAccess(),(net.minecraft.nbt.CompoundTag)raw).getCount();
             h.assertTrue(total==paid&&iron==32&&copper==32&&zinc==32&&clay==32&&r.out().getStackInSlot(0).isEmpty(),"paid lot rerolled, duplicated or lost across unpacking");
             l.removeBlock(at,false);l.removeBlock(at.east(),false);l.removeBlock(at.west(2),false);l.removeBlock(at.below(),false);
         }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=900)public static void oneStandardMillPaysBothRollsAndRecoversFromOverload(GameTestHelper h){
        // Small gears carry a common overhead axle down one block to each bearing. A powered gearshift reverses the right branch.
        var l=h.getLevel();var r=legacy(h,h.absolutePos(new BlockPos(4,6,4)),Direction.NORTH);var a=r.left();
        var cog=AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        var shaft=AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X);
        for(var q:new BlockPos[]{a.east(),a.east().above(),a.west(3),a.west(3).above()})l.setBlockAndUpdate(q,cog);
        for(var q:new BlockPos[]{a.west(2).above(),a.west().above(),a.above(),a.east(2).above(),a.east(3).above()})l.setBlockAndUpdate(q,shaft);
        var shift=a.west(2);l.setBlockAndUpdate(shift.below(),Blocks.REDSTONE_BLOCK.defaultBlockState());
        l.setBlockAndUpdate(shift,AllBlocks.GEARSHIFT.getDefaultState().setValue(BlockStateProperties.AXIS,Direction.Axis.X).setValue(BlockStateProperties.POWERED,true));
        var source=a.east(4).above();var water=source.below();var head=water.east(2);
        for(int n=-1;n<=4;n++){var q=head.west(n);for(var b:new BlockPos[]{q.below(),q.north(),q.south()})l.setBlockAndUpdate(b,Blocks.STONE.defaultBlockState());
            l.setBlockAndUpdate(q,n<0||n==4?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState());}
        l.setBlockAndUpdate(head,Blocks.WATER.defaultBlockState());
        l.setBlockAndUpdate(source,WaterMillContent.STANDARD.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_AXIS,Direction.Axis.X));
        var mill=(CompactWaterMillEntity)l.getBlockEntity(source);mill.setSelectedRpm(64);
        net.minecraft.nbt.CompoundTag[] paused=new net.minecraft.nbt.CompoundTag[1];
        h.startSequence().thenWaitUntil(()->h.assertTrue(r.a().drive().equals("inward")&&r.a().getSpeed()==64&&r.b().getSpeed()==-64,"common shaft: "+r.a().readout().getString()+" mill="+mill.getSpeed()+" / "+mill.networkDemand()))
         .thenExecute(()->{
            h.assertTrue(r.a().network.equals(r.b().network)&&mill.networkBudget()==1024&&mill.networkDemand()==1024,"shared load not counted twice");
            h.assertTrue(r.in().insertItem(0,new ItemStack(Items.COBBLED_DEEPSLATE,16),false).isEmpty(),"funded bank refused batch");
         }).thenIdle(10).thenExecute(()->mill.setSelectedRpm(128))
         .thenWaitUntil(()->h.assertTrue(r.a().isOverStressed()&&r.b().isOverStressed()&&mill.networkDemand()==2048&&mill.networkBudget()==1024,"expected both loads to stall together"))
         .thenExecute(()->{
            paused[0]=r.a().saveWithoutMetadata(l.registryAccess()).getCompound("RollStock").copy();
            h.assertTrue(!r.in().insertItem(0,new ItemStack(Items.GRAVEL),true).isEmpty(),"overstress admitted another charge");
         }).thenIdle(30).thenExecute(()->{
            h.assertTrue(r.a().saveWithoutMetadata(l.registryAccess()).getCompound("RollStock").equals(paused[0]),"overstressed bank continued to crush");
            mill.setSelectedRpm(64);
         }).thenWaitUntil(()->h.assertTrue(!r.out().getStackInSlot(0).isEmpty(),"real shared bank did not recover"))
         .thenExecute(()->{
            // Crushed deepslate may also roll bone meal (25%); the two certain products must still be exact.
            var got=drainCertain(r.out());
            int gravel=got.stream().filter(s->s.is(Items.GRAVEL)).mapToInt(ItemStack::getCount).sum(),grit=got.stream().filter(s->!s.is(Items.GRAVEL)).mapToInt(ItemStack::getCount).sum();
            h.assertTrue(gravel==16&&grit>=16&&grit<=32,"network recovery duplicated or lost stock: "+got);
            LogUtils.getLogger().info("ROLL_NETWORK commonDemand64=1024 commonDemand128=2048 millCapacity=1024 paidBatch=16");
         }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=900)public static void eitherShaftDirectionMillsInAllFourOrientations(GameTestHelper h){
        var l=h.getLevel();var pos=h.absolutePos(new BlockPos(4,5,4));var seq=h.startSequence();Rig[] current=new Rig[1];
        for(var f:new Direction[]{Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST}){
            var side=f.getClockWise();
            seq.thenExecute(()->{l.setBlockAndUpdate(pos.relative(side.getOpposite()),Blocks.GOLD_BLOCK.defaultBlockState());current[0]=kit(h,pos,f);
                h.assertTrue(!current[0].in().insertItem(0,new ItemStack(Items.GRAVEL),true).isEmpty(),"unpowered housing accepted an input");});
            for(int rpm:new int[]{64,-64}) seq.thenExecute(()->motor(l,pos.relative(side),side.getOpposite(),rpm))
                .thenWaitUntil(()->h.assertTrue(current[0].a().getSpeed()==rpm&&current[0].a().drive().equals("inward"),"working signed shaft "+f+" "+rpm))
                .thenExecute(()->h.assertTrue(current[0].in().insertItem(0,new ItemStack(Items.COBBLED_DEEPSLATE),false).isEmpty(),"paid input refused"))
                .thenWaitUntil(()->h.assertTrue(!current[0].out().getStackInSlot(0).isEmpty(),"waiting for 1 paid batch"))
                .thenExecute(()->{var got=drainCertain(current[0].out());
                    var grit=BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:redstone_grit"));
                    h.assertTrue(got.stream().filter(s->s.is(Items.GRAVEL)).mapToInt(ItemStack::getCount).sum()==1&&got.stream().filter(s->s.is(grit)).mapToInt(ItemStack::getCount).sum()>=1&&got.stream().filter(s->s.is(grit)).mapToInt(ItemStack::getCount).sum()<=2,"each signed drive must pay one real batch exactly once: "+got);});
            seq.thenExecute(()->{l.removeBlock(pos,false);l.removeBlock(pos.relative(side),false);h.assertTrue(l.getBlockState(pos.relative(side.getOpposite())).is(Blocks.GOLD_BLOCK),"orientation broke neighboring wall");l.removeBlock(pos.relative(side.getOpposite()),false);});
        }
        seq.thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=160)public static void unloadedPartnerLookupNeverAcquiresAChunkTicket(GameTestHelper h){
        var l=h.getLevel();var start=new net.minecraft.world.level.ChunkPos(h.absolutePos(new BlockPos(4,4,4)));
        // Walk the loaded boundary read-only. A restored detached endpoint stands in for the interval between the two chunk admissions.
        h.startSequence().thenWaitUntil(()->{
            for(int dx=-12;dx<=12;dx++)for(int dz=-12;dz<=12;dz++){
                int x=start.x+dx,z=start.z+dz;
                if(l.getChunkSource().getChunkNow(x,z)==null||l.getChunkSource().getChunkNow(x-1,z)!=null)continue;
                var edge=new BlockPos(x*16,h.absolutePos(new BlockPos(0,4,0)).getY(),z*16+8);
                var block=RefinerContent.ROLL_CRUSHER.get().defaultBlockState().setValue(RollCrusherBlock.FACING,Direction.NORTH);
                var waiting=new RollCrusherEntity(edge,block);waiting.setLevel(l);waiting.pair=UUID.randomUUID();
                var hold=new net.minecraft.nbt.CompoundTag();hold.put("Intake",new ItemStack(Items.GRAVEL,12).save(l.registryAccess()));waiting.restore(hold,l.registryAccess());
                for(int n=0;n<12;n++)h.assertTrue(!RollCrusherEntity.ready(l,waiting.peerPos())&&!RollCrusherEntity.ticking(l,waiting.peerPos())&&waiting.peer()==null
                        &&waiting.drive().equals("partner not ticking")&&waiting.itemPort(Direction.UP).insertItem(0,new ItemStack(Items.SAND),true).is(Items.SAND),"cold peer accepted work");
                h.assertTrue(l.getChunkSource().getChunkNow(x-1,z)==null&&waiting.kit().get(FanModuleContent.CARGO.get()).copyTag().equals(hold),"cold partner loaded or waiting stock changed");return;
            }
            h.fail("no loaded boundary available for cold partner control");
        }).thenSucceed();
    }

}
