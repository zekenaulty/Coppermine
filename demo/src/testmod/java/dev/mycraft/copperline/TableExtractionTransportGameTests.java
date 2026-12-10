package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.logistics.funnel.AbstractHorizontalFunnelBlock;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.ProjectTableEntity.PortMode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class TableExtractionTransportGameTests {
    static ProjectTableEntity table(GameTestHelper h, BlockPos at){
        var level=h.getLevel();level.setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
        var t=(ProjectTableEntity)level.getBlockEntity(at);
        t.setItem(4,new ItemStack(Items.OAK_LOG));t.setPinned(true);t.removeItemNoUpdate(4);
        // The pin is an empty ghost. The only two spendable logs are on an installed hidden drawer page.
        t.installDrawer(false);t.setItem(36,new ItemStack(Items.OAK_LOG,2));
        t.setItem(9,new ItemStack(Items.IRON_NUGGET,11));return t;
    }
    static Container hopper(ServerLevel l,BlockPos p,Direction d){
        l.setBlockAndUpdate(p,Blocks.HOPPER.defaultBlockState().setValue(BlockStateProperties.FACING_HOPPER,d));
        return (Container)l.getBlockEntity(p);
    }
    static void stationary(GameTestHelper h,ProjectTableEntity t,int logs,int buffered,String step){
        h.assertTrue(t.isPinned()&&t.pattern(4).is(Items.OAK_LOG)&&t.getItem(4).isEmpty(),step+" changed ghost or physical grid");
        h.assertTrue(t.countItem(Items.OAK_LOG)==logs&&t.countItem(Items.IRON_NUGGET)==11,step+" changed source or raw drawer sentinel");
        var held=t.bufferedCraft();h.assertTrue(buffered==0?held.isEmpty():held.is(Items.OAK_PLANKS)&&held.getCount()==buffered,step+" unexpected prepaid balance "+held);
    }
    static void configure(GameTestHelper h,ProjectTableEntity t,Direction world,PortMode mode){
        var face=Face.fromWorld(t.front(),world);h.assertTrue(t.setSideMode(face,mode),"could not set "+face+" to "+mode);
    }
    @GameTest(template="test_room",timeoutTicks=230)
    public static void realHopperProbesWithoutSpendingThenDrainsExactlyOnePaidBatch(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,4,3));var t=table(h,at);
        configure(h,t,Direction.DOWN,PortMode.CRAFTED_OUTPUT);
        var pipe=hopper(l,at.below(),Direction.EAST); // The hopper has no destination to push into.
        for(int s=0;s<5;s++)pipe.setItem(s,new ItemStack(Items.COBBLESTONE,64));
        var port=l.getCapability(Capabilities.ItemHandler.BLOCK,at,Direction.DOWN);
        h.assertTrue(port!=null&&port.getSlots()==1,"crafted face must expose exactly one result slot");
        var peek=port.getStackInSlot(0);h.assertTrue(peek.is(Items.OAK_PLANKS)&&peek.getCount()==4,"wrong external result preview: "+peek);
        for(int i=0;i<12;i++){
            var a=port.extractItem(0,1,true);var b=port.extractItem(0,64,true);
            h.assertTrue(a.is(Items.OAK_PLANKS)&&a.getCount()==1&&b.is(Items.OAK_PLANKS)&&b.getCount()==4,"wrong requested preview size");
            // A transport owns its returned stacks and is free to mutate them.
            a.setCount(41);b.shrink(2);
        }
        stationary(h,t,2,0,"direct simulated extractions");
        h.startSequence().thenIdle(25).thenExecute(()->{
            stationary(h,t,2,0,"completely full hopper");
            pipe.setItem(4,new ItemStack(Items.COBBLESTONE,63)); // Open space, wrong item type, so the real extract hook probes and refuses.
        }).thenIdle(24).thenExecute(()->{
            stationary(h,t,2,0,"incompatible destination");h.assertTrue(pipe.countItem(Items.OAK_PLANKS)==0,"blocked hopper gained planks");
            pipe.setItem(4,new ItemStack(Items.OAK_PLANKS,63));
        }).thenWaitUntil(()->h.assertTrue(pipe.getItem(4).getCount()==64,"hopper waiting for one plank"))
        .thenIdle(18).thenExecute(()->{
            stationary(h,t,1,3,"one committed item");pipe.removeItem(4,3);
        }).thenWaitUntil(()->h.assertTrue(pipe.getItem(4).getCount()==64,"hopper waiting for the three prepaid planks"))
        .thenIdle(15).thenExecute(()->stationary(h,t,1,0,"remaining three delivered")).thenSucceed();
    }
    static void filter(FilteringBehaviour f,Item requested,int n){
        f.upTo=false;f.count=n;
        if(!f.setFilter(new ItemStack(requested)))throw new IllegalStateException("Create rejected the brass funnel filter");
    }
    @GameTest(template="test_room",timeoutTicks=420)
    public static void actualBrassFunnelFiltersExactAmountsAndWaitsForItsDepot(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,3,3));var t=table(h,at);configure(h,t,Direction.EAST,PortMode.CRAFTED_OUTPUT);
        var funnel=at.east();l.setBlockAndUpdate(funnel.below(),AllBlocks.DEPOT.getDefaultState());
        l.setBlockAndUpdate(funnel,AllBlocks.BRASS_BELT_FUNNEL.getDefaultState()
                .setValue(AbstractHorizontalFunnelBlock.HORIZONTAL_FACING,Direction.EAST).setValue(BeltFunnelBlock.SHAPE,BeltFunnelBlock.Shape.PUSHING));
        var depot=(DepotBlockEntity)l.getBlockEntity(funnel.below());
        var filtering=BlockEntityBehaviour.get(l,funnel,FilteringBehaviour.TYPE);filter(filtering,Items.IRON_NUGGET,1);
        h.startSequence().thenIdle(50).thenExecute(()->{
            h.assertTrue(depot.getHeldItem().isEmpty(),"filter extracted raw drawer stock");stationary(h,t,2,0,"wrong Create filter");
            filter(filtering,Items.OAK_PLANKS,8);
        }).thenIdle(50).thenExecute(()->{
            h.assertTrue(depot.getHeldItem().isEmpty(),"exactly eight passed a one-batch output");stationary(h,t,2,0,"oversized exact filter");
            depot.setHeldItem(new ItemStack(Items.COBBLESTONE,64));filter(filtering,Items.OAK_PLANKS,2);
        }).thenIdle(50).thenExecute(()->{
            stationary(h,t,2,0,"occupied Create depot");h.assertTrue(depot.getHeldItem().getCount()==64&&depot.getHeldItem().is(Items.COBBLESTONE),"depot overwritten");
            depot.setHeldItem(ItemStack.EMPTY);
        }).thenWaitUntil(()->h.assertTrue(depot.getHeldItem().is(Items.OAK_PLANKS)&&depot.getHeldItem().getCount()==2,"waiting for brass funnel with exact filter two"))
        .thenExecute(()->{stationary(h,t,1,2,"Create committed exactly two");l.removeBlock(funnel,false);}).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=180)
    public static void inboundHoppersCannotBypassOffOrCraftedFacesUsingVanillaContainer(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,3,3));var t=table(h,at);
        configure(h,t,Direction.WEST,PortMode.DISABLED);configure(h,t,Direction.EAST,PortMode.CRAFTED_OUTPUT);
        var west=hopper(l,at.west(),Direction.EAST);var east=hopper(l,at.east(),Direction.WEST);
        west.setItem(0,new ItemStack(Items.AMETHYST_SHARD,3));east.setItem(0,new ItemStack(Items.DIAMOND,3));
        h.startSequence().thenIdle(48).thenExecute(()->{
            h.assertTrue(west.countItem(Items.AMETHYST_SHARD)==3&&east.countItem(Items.DIAMOND)==3,"vanilla fallback inserted through a closed face");
            stationary(h,t,2,0,"inbound hoppers");h.assertTrue(t.countItem(Items.AMETHYST_SHARD)==0&&t.countItem(Items.DIAMOND)==0,"denied items appeared in drawer");
            configure(h,t,Direction.WEST,PortMode.INPUT);configure(h,t,Direction.EAST,PortMode.STORAGE);
        }).thenWaitUntil(()->h.assertTrue(west.isEmpty()&&east.isEmpty(),"same attached hoppers did not resume into permitted faces"))
        .thenExecute(()->{h.assertTrue(t.countItem(Items.AMETHYST_SHARD)==3&&t.countItem(Items.DIAMOND)==3,"allowed inputs not conserved");stationary(h,t,2,0,"old hopper connections, new roles");}).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=180)
    public static void bottomInputAndOffNeverLeakStockButDefaultStorageDoes(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,3,3));var t=table(h,at);
        for(var side:Direction.values())h.assertTrue(t.sideMode(side)==PortMode.STORAGE,"legacy default differs on "+side);
        configure(h,t,Direction.DOWN,PortMode.INPUT);var pipe=hopper(l,at.below(),Direction.EAST);
        h.startSequence().thenIdle(30).thenExecute(()->{
            h.assertTrue(pipe.isEmpty(),"input-only bottom leaked from drawer or pin");stationary(h,t,2,0,"insertion-only bottom");
            configure(h,t,Direction.DOWN,PortMode.DISABLED);
        }).thenIdle(30).thenExecute(()->{
            h.assertTrue(pipe.isEmpty(),"disabled bottom leaked from drawer or pin");stationary(h,t,2,0,"disabled bottom");
            h.assertTrue(t.resetSides(),"reset did not restore a nondefault face");
        }).thenWaitUntil(()->h.assertTrue(pipe.countItem(Items.IRON_NUGGET)>0,"default Storage never resumed extraction"))
        .thenExecute(()->{
            h.assertTrue(pipe.countItem(Items.IRON_NUGGET)+t.countItem(Items.IRON_NUGGET)==11&&pipe.countItem(Items.OAK_PLANKS)==0
                    && t.bufferedCraft().isEmpty() && t.isPinned(),"legacy drawer access crafted something or lost inventory");
        }).thenSucceed();
    }
}
