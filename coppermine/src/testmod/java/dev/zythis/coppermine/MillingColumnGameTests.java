package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class MillingColumnGameTests {
    private static Item id(String path){return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("coppermine",path)).orElseThrow();}
    private static void motor(ServerLevel l,BlockPos where,Direction face,int rpm){
        l.setBlockAndUpdate(where,AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,face));
        ((CreativeMotorBlockEntity)l.getBlockEntity(where)).generatedSpeed.setValue(rpm);
    }
    private static MillingColumnEntity column(ServerLevel l,BlockPos at){
        l.setBlockAndUpdate(at,RefinerContent.MILLING_COLUMN.get().defaultBlockState().setValue(DryRefinerBlock.FACING,Direction.NORTH));
        return (MillingColumnEntity)l.getBlockEntity(at);
    }
    private static IItemHandler cap(ServerLevel l,BlockPos at,Direction d){return l.getCapability(Capabilities.ItemHandler.BLOCK,at,d);}
    private static int count(IItemHandler h,Item key){int n=0;for(int i=0;i<h.getSlots();i++){var s=h.getStackInSlot(i);if(s.is(key))n+=s.getCount();}return n;}
    private static void pass(MillstoneBlockEntity a,MillstoneBlockEntity b){
        for(int i=0;i<a.outputInv.getSlots();i++){
            var s=a.outputInv.getStackInSlot(i);if(s.isEmpty())continue;
            var rest=b.inputInv.insertItem(0,s,true);int n=s.getCount()-rest.getCount();if(n==0)continue;
            b.inputInv.insertItem(0,a.outputInv.extractItem(i,n,false),false);
        }
    }
    private static void collect(GameTestHelper h,IItemHandler handler,int[] account){
        for(int i=0;i<handler.getSlots();i++){
            var s=handler.extractItem(i,64,false);if(s.isEmpty())continue;
            int k=s.is(id("iron_fines"))?0:s.is(Items.FLINT)?1:s.is(id("coal_dust"))?2:-1;
            h.assertTrue(k>=0,"unexpected three-pass output "+s);account[k]+=s.getCount();
        }
    }
    private static void compare(GameTestHelper h,int rpm){
        var l=h.getLevel();var base=h.absolutePos(new BlockPos(2,4,2));var col=column(l,base.south(3));var at=col.getBlockPos();
        motor(l,at.west(),Direction.EAST,rpm);var mills=new MillstoneBlockEntity[3];
        for(int i=0;i<3;i++){
            var p=base.east(i*2);l.setBlockAndUpdate(p,AllBlocks.MILLSTONE.getDefaultState());motor(l,p.below(),Direction.UP,rpm);mills[i]=(MillstoneBlockEntity)l.getBlockEntity(p);
        }
        var ci=cap(l,at,Direction.UP);var co=cap(l,at,Direction.DOWN);long[] times={0,-1,-1,-1,-1};int[] nativeCount=new int[3],compact=new int[3],max={0};
        h.startSequence().thenWaitUntil(()->{for(var m:mills)h.assertTrue(Math.abs(m.getSpeed())==rpm,"native stone not powered");h.assertTrue(Math.abs(col.getSpeed())==rpm,"column axle not coupled");})
        .thenExecute(()->{
            h.assertTrue(col.passes()==3 && col.calculateStressApplied()==mills[0].calculateStressApplied()+mills[1].calculateStressApplied()+mills[2].calculateStressApplied(),"wrong default or unpaid stress");
            times[0]=h.getTick();h.assertTrue(ci.insertItem(0,new ItemStack(Items.COBBLESTONE,64),false).isEmpty()&&mills[0].inputInv.insertItem(0,new ItemStack(Items.COBBLESTONE,64),false).isEmpty(),"mill feeds refused the full stack");
        }).thenWaitUntil(()->{
            // Keep both reference chutes and both discharges clear. Only the real block entities perform work.
            pass(mills[1],mills[2]);pass(mills[0],mills[1]);collect(h,mills[2].outputInv,nativeCount);collect(h,co,compact);
            long t=h.getTick()-times[0];if(nativeCount[0]>0 && times[1]<0)times[1]=t;if(compact[0]>0 && times[2]<0)times[2]=t;
            if(nativeCount[0]==64 && times[3]<0)times[3]=t;if(compact[0]==64 && times[4]<0)times[4]=t;
            max[0]=Math.max(max[0],col.occupiedStones());h.assertTrue(times[3]>0&&times[4]>0,"waiting for full-stack native and column discharges");
        }).thenExecute(()->{
            int cycle=1+(int)Math.ceil(250.0/Math.max(1,rpm/16));
            h.assertTrue(max[0]==3&&Math.abs(times[1]-times[2])<=2 && Math.abs(times[3]-times[4])<=2
                    &&times[4]-times[2]==63L*cycle &&Math.abs(times[2]-3L*cycle)<=2,"wrong native timing or no pipeline "+java.util.Arrays.toString(times));
            for(int[] acc:List.of(nativeCount,compact))h.assertTrue(acc[0]==64&&acc[1]==64&&acc[2]>=0&&acc[2]<=64,"wrong milling payments");
            LogUtils.getLogger().info("COLUMN_NATIVE rpm={} firstNative={} firstColumn={} fullNative={} fullColumn={} occupied={} nativeDust={} columnDust={} ironEach=64 flintEach=64 columnSU={}",rpm,times[1],times[2],times[3],times[4],max[0],nativeCount[2],compact[2],rpm*col.calculateStressApplied());
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=8600) public static void threePhysicalStonesAt32Rpm(GameTestHelper h){compare(h,32);}
    @GameTest(template="test_room",timeoutTicks=4500) public static void threePhysicalStonesAt64Rpm(GameTestHelper h){compare(h,64);}
    @GameTest(template="test_room",timeoutTicks=2400) public static void threePhysicalStonesAt128Rpm(GameTestHelper h){compare(h,128);}

    private static void click(ServerPlayer p,BlockPos pos,Direction face){
        p.setPos(pos.getX()+.5,pos.getY(),pos.getZ()-1.5);
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(pos).relative(face,.5),face,pos,false));
    }
    @GameTest(template="test_room")
    public static void creativeWrenchPreservesTheColumnForPacking(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,5,3));column(l,at);var input=cap(l,at,Direction.UP);
        h.assertTrue(input.insertItem(0,new ItemStack(Items.SAND,3),false).isEmpty(),"failed fixture feed");
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"WrenchKeeper"));p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        p.setShiftKeyDown(true);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(com.simibubi.create.AllItems.WRENCH.get()));click(p,at,Direction.NORTH);
        h.assertTrue(l.getBlockEntity(at) instanceof MillingColumnEntity && count(input,Items.SAND)==3,"creative wrench deleted the loaded column");
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setShiftKeyDown(false);h.assertTrue(p.gameMode.destroyBlock(at),"creative mining failed");
        var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5));h.assertTrue(drops.size()==1&&drops.getFirst().getItem().has(FanModuleContent.CARGO.get()),"creative mining failed to recover the packed column once");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=1000)
    public static void manualOrdersLatchWhileTheHoppersKeepTheirStock(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,5,3));var col=column(l,at);
        l.setBlockAndUpdate(at.above(),Blocks.HOPPER.defaultBlockState());l.setBlockAndUpdate(at.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(at.below(),Blocks.HOPPER.defaultBlockState());
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"MillOrder"));var feed=(Container)l.getBlockEntity(at.above());var bin=(Container)l.getBlockEntity(at.below(2));
        var top=cap(l,at,Direction.UP);var bottom=cap(l,at,Direction.DOWN);
        h.assertTrue(cap(l,at,Direction.NORTH)==null && cap(l,at,Direction.EAST)==null && cap(l,at,null)==null && top.extractItem(0,1,false).isEmpty() && !bottom.insertItem(0,new ItemStack(Items.SAND),false).isEmpty()
                &&!top.insertItem(0,new ItemStack(Items.DIAMOND),false).isEmpty(),"wrong side access or unsupported intake");
        p.setShiftKeyDown(false);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COBBLESTONE));click(p,at,Direction.NORTH);
        h.assertTrue(p.getMainHandItem().isEmpty()&&count(top,Items.COBBLESTONE)==1,"front stock transfer failed");
        motor(l,at.west(),Direction.EAST,128);int[] frozen={0};
        h.startSequence().thenWaitUntil(()->h.assertTrue(col.stageStock(0).is(Items.COBBLESTONE)&&col.stageWork(0)<190,"first raw lot did not start"))
        .thenExecute(()->{
            l.removeBlock(at.west(),false);p.setShiftKeyDown(true);click(p,at,Direction.NORTH);
            h.assertTrue(col.passes()==1,"crouch-empty did not select one pass");feed.setItem(0,new ItemStack(Items.COBBLESTONE));
        }).thenIdle(3).thenExecute(()->{frozen[0]=col.stageWork(0);h.assertTrue(col.getSpeed()==0&&frozen[0]>0,"drive did not stop mid-cycle");})
        .thenIdle(45).thenExecute(()->{
            h.assertTrue(col.stageWork(0)==frozen[0]&&count(top,Items.COBBLESTONE)==1&&bin.isEmpty(),"stopped stone spent work or hopper lost next job");motor(l,at.west(),Direction.EAST,-128);
        }).thenWaitUntil(()->h.assertTrue(col.stageStock(1).is(Items.SAND)&&col.stageStock(0).is(Items.COBBLESTONE),"one-pass job did not start behind original three-pass job"))
        .thenExecute(()->{click(p,at,Direction.NORTH);h.assertTrue(col.passes()==2,"crouch-empty did not select two passes");feed.setItem(0,new ItemStack(Items.COBBLESTONE));})
        .thenWaitUntil(()->h.assertTrue(bin.countItem(Items.GRAVEL)==1&&count(cap(l,at,Direction.SOUTH),Items.SAND)==1&&count(cap(l,at,Direction.SOUTH),id("iron_fines"))==1&&count(cap(l,at,Direction.SOUTH),Items.FLINT)==1&&bin.countItem(Items.FLINT)==0,"the gravel hopper and rear recovery did not conserve the three orders"))
        .thenIdle(45).thenExecute(()->h.assertTrue(bin.countItem(id("coal_dust"))<=1&&col.occupiedStones()==0&&top.getStackInSlot(0).isEmpty()&&col.passes()==2,"misrouted byproducts or old stock left after collection")).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=700)
    public static void minedColumnPreservesPartialGrindingAndBlockedPaidResults(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,4,3));var dest=at.south(3);l.setBlockAndUpdate(dest.below(),Blocks.STONE.defaultBlockState());
        var c=column(l,at);var in=cap(l,at,Direction.UP);var out=cap(l,at,Direction.DOWN);var save=c.saveWithFullMetadata(l.registryAccess());
        var full=NonNullList.withSize(9,ItemStack.EMPTY);for(int j=0;j<9;j++)full.set(j,new ItemStack(Items.DIRT,64));
        ContainerHelper.saveAllItems(save.getCompound("CopperlineRefiner"),full,l.registryAccess());c.loadWithComponents(save,l.registryAccess());
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"MillMover"));p.setShiftKeyDown(false);
        var dust=id("coal_dust");var fine=id("iron_fines");var stored=new CompoundTag[1];var expected=new int[3];
        in.insertItem(0,new ItemStack(Items.COBBLESTONE,4),false);motor(l,at.west(),Direction.EAST,128);
        h.startSequence().thenWaitUntil(()->{
            var payload=c.saveCustomOnly(l.registryAccess()).getCompound("CopperlineRefiner");
            h.assertTrue(!payload.getCompound("Stone2").getList("Products",Tag.TAG_COMPOUND).isEmpty() && c.stageWork(0)>0 && c.stageWork(0)<220,"waiting for first paid lot and an upstream partial grind behind nine full output slots");
        }).thenExecute(()->{l.removeBlock(at.west(),false);}).thenIdle(3).thenExecute(()->{
            stored[0]=c.saveCustomOnly(l.registryAccess()).getCompound("CopperlineRefiner").copy();
            for(var v:stored[0].getCompound("Stone2").getList("Products",Tag.TAG_COMPOUND)){
                var stack=ItemStack.parseOptional(l.registryAccess(),((CompoundTag)v).getCompound("Stack"));
                int k=stack.is(fine)?0:stack.is(Items.FLINT)?1:stack.is(dust)?2:-1;h.assertTrue(k>=0,"wrong paid product");expected[k]+=stack.getCount();
            }
            h.assertTrue(expected[0]==1&&expected[1]==1&&expected[2]<=1 && c.occupiedStones()>0,"missing original rolls or simultaneous partial work");
            for(int i=0;i<15;i++)out.extractItem(0,64,true);
        }).thenIdle(40).thenExecute(()->{
            h.assertTrue(c.saveCustomOnly(l.registryAccess()).getCompound("CopperlineRefiner").equals(stored[0]),"simulations or powerless backpressure changed inventory or roll");
            p.setPos(at.getX()+.5,at.getY(),at.getZ()-1.5);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            h.assertTrue(p.gameMode.destroyBlock(at),"survival hand break failed to mine the column");
            var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5));
            h.assertTrue(drops.size()==1&&drops.getFirst().getItem().is(RefinerContent.MILLING_COLUMN.get().asItem())&&drops.getFirst().getItem().has(FanModuleContent.CARGO.get()),"expected only the packed column and no loose inputs/products");
            var kit=drops.getFirst().getItem();drops.getFirst().discard();p.setPos(dest.getX()+.5,dest.getY(),dest.getZ()+2);p.setYRot(0);
            p.setItemInHand(InteractionHand.MAIN_HAND,kit);p.gameMode.useItemOn(p,l,kit,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(dest.below()).add(0,.5,0),Direction.UP,dest.below(),false));
            var moved=(MillingColumnEntity)l.getBlockEntity(dest);
            h.assertTrue(p.getMainHandItem().isEmpty()&&moved!=null&&moved.getSpeed()==0&&moved.saveCustomOnly(l.registryAccess()).getCompound("CopperlineRefiner").equals(stored[0]),"placed machine changed partial timer, rolled results, ordered inputs or settings");
            h.assertTrue(out.getSlots()==0&&out.extractItem(0,1,false).isEmpty()&&!in.insertItem(0,new ItemStack(Items.GRAVEL),false).isEmpty(),"retained old capability still moves packed stock");
            var o=cap(l,dest,Direction.DOWN);int dirt=0;for(int i=0;i<9;i++){var s=o.extractItem(i,64,false);h.assertTrue(s.is(Items.DIRT),"unexpected stock among original full slots");dirt+=s.getCount();}h.assertTrue(dirt==576,"packing lost full storage");
        }).thenIdle(4).thenExecute(()->{
            var o=cap(l,dest,Direction.DOWN);
            h.assertTrue(count(o,fine)==expected[0]&&count(o,Items.FLINT)==expected[1]&&count(o,dust)==expected[2],"opening discharge rerolled or duplicated the original paid branch");
            var moved=(MillingColumnEntity)l.getBlockEntity(dest);
            var dir=moved.getBlockState().getValue(DryRefinerBlock.FACING).getClockWise();
            motor(l,dest.relative(dir.getOpposite()),dir,128);
        }).thenWaitUntil(()->h.assertTrue(count(cap(l,dest,Direction.DOWN),fine)==4&&count(cap(l,dest,Direction.DOWN),Items.FLINT)==4,"not all four original cobblestone completed after moving"))
        .thenExecute(()->h.assertTrue(count(cap(l,dest,Direction.DOWN),dust)<=4,"more chance coal than the four paid third-pass inputs")).thenSucceed();
    }
}
