package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.Map;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;
import static dev.zythis.coppermine.MillingGradeGameTests.*;

/** Outdoor vertical hopper fixture with an installed mesh and a live, repacked production order. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class QuarryGradeGameTests {
    private static Item item(String name){return BuiltInRegistries.ITEM.get(ResourceLocation.parse("coppermine:"+name));}
    private static void choose(GameTestHelper h,ServerPlayer p,BlockPos at,int mode){
        FanWorksGameTests.click(p,at,Direction.SOUTH,false);
        h.assertTrue(p.containerMenu.getClass().getSimpleName().equals("QuarryOrderMenu"),"ordinary empty rear click did not open refinery orders");
        h.assertTrue(p.containerMenu.clickMenuButton(p,mode),"server rejected actual click "+mode);
        p.closeContainer();
    }
    @GameTest(template="test_room",timeoutTicks=2100)
    public static void sandGravelAndFullOrdersMeterFreshCobbleBehindPhysicalHoppers(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,13,3));var to=at.south(4);var who=RollCrusherGameTests.actor(l);
        var wire=who.connection.getConnection();new io.netty.channel.embedded.EmbeddedChannel(wire);
        who.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(who.server,wire,who,net.minecraft.server.network.CommonListenerCookie.createInitial(who.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){}
        };
        l.setBlockAndUpdate(at,RefinerContent.QUARRY_REFINERY.get().defaultBlockState().setValue(DryRefinerBlock.FACING,Direction.NORTH));powered(l,at);
        var machine=(QuarryRefineryEntity)l.getBlockEntity(at);var in=port(l,at,Direction.UP);var down=port(l,at,Direction.DOWN);
        l.setBlockAndUpdate(at.below(2),Blocks.BARREL.defaultBlockState());var bin=(Container)l.getBlockEntity(at.below(2));var chips=item("quartz_chips");
        who.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item("fiber_mesh")));FanWorksGameTests.click(who,at,Direction.NORTH,false);
        h.assertTrue(who.getMainHandItem().isEmpty()&&machine.productionOrder()==3,"fresh untuned refinery should run the full line");
        h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(machine.getSpeed())==128,"waiting for drive"))
        .thenExecute(()->h.assertTrue(in.insertItem(0,new ItemStack(Items.COBBLESTONE,3),false).isEmpty(),"could not feed old full order"))
        .thenWaitUntil(()->h.assertTrue(count(down).getOrDefault(chips,0)>=1&&machine.stageInput(2).is(Items.GRAVEL),"waiting for both held and in-flight full orders"))
        .thenExecute(()->{
            choose(h,who,at,1);h.assertTrue(machine.productionOrder()==1&&count(down).isEmpty(),"old fines visible below on switch to Sand");
            l.setBlockAndUpdate(at.below(),Blocks.HOPPER.defaultBlockState());h.assertTrue(in.insertItem(0,new ItemStack(Items.COBBLESTONE,2),false).isEmpty(),"fresh sand feed");
        }).thenWaitUntil(()->h.assertTrue(bin.countItem(Items.SAND)==2,"waiting for 2 sand, barrel="+count(bin)))
        .thenIdle(100).thenExecute(()->{
            h.assertTrue(count(bin).equals(Map.of(Items.SAND,2))&&count(port(l,at,Direction.SOUTH)).getOrDefault(chips,0)==3,"wrong sand or lost in-flight full order");
            bin.clearContent();choose(h,who,at,2);h.assertTrue(count(down).isEmpty(),"Gravel opened other material");
            in.insertItem(0,new ItemStack(Items.COBBLESTONE,2),false);
        }).thenWaitUntil(()->h.assertTrue(machine.stageInput(1).is(Items.SAND)&&machine.workRemaining(1)>0,"waiting for gravel order in flight"))
        .thenExecute(()->{
            l.removeBlock(at.west(),false);who.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
            who.setPos(at.getX()+.5,at.getY(),at.getZ()-1.5);h.assertTrue(who.gameMode.destroyBlock(at),"could not pack commissioned line");
            var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5));h.assertTrue(drops.size()==1,"stock or mesh spilled");
            var kit=drops.getFirst().getItem().copy();drops.getFirst().discard();l.setBlockAndUpdate(to.below(),Blocks.STONE.defaultBlockState());
            who.setItemInHand(InteractionHand.MAIN_HAND,kit);RollCrusherGameTests.place(who,to,Direction.NORTH);var placed=(QuarryRefineryEntity)l.getBlockEntity(to);
            h.assertTrue(placed!=null&&placed.productionOrder()==2&&placed.installedMesh().is(item("fiber_mesh"))&&placed.stageInput(1).is(Items.SAND)&&in.getSlots()==0,"packed order or half-milled sand lost");
            l.setBlockAndUpdate(to.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(to.below(),Blocks.HOPPER.defaultBlockState());powered(l,to);
        }).thenWaitUntil(()->h.assertTrue(l.getBlockEntity(to.below(2)) instanceof Container c&&c.countItem(Items.GRAVEL)==2,"waiting for both relocated gravel lots"))
        .thenIdle(100).thenExecute(()->{
            var moved=(Container)l.getBlockEntity(to.below(2));h.assertTrue(count(moved).equals(Map.of(Items.GRAVEL,2)),"other stock escaped into gravel barrel");
            choose(h,who,to,3);h.assertTrue(port(l,to,Direction.SOUTH)==null,"rear should close for Full");port(l,to,Direction.UP).insertItem(0,new ItemStack(Items.COBBLESTONE),false);
        }).thenWaitUntil(()->h.assertTrue(((Container)l.getBlockEntity(to.below(2))).countItem(chips)==4,"previous mixed and fresh full output should all arrive below"))
        .thenExecute(()->LogUtils.getLogger().info("REFINERY_GRADES inspected Full charges preserved x3, Sand-only x2, relocated Gravel-only x2, and resumed Full with fitted Fiber Mesh. Final barrel {}",count((Container)l.getBlockEntity(to.below(2))))).thenSucceed();
    }
}
