package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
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
public class MillingOutletGameTests {
    private static MillingColumnEntity place(ServerLevel l,BlockPos at){
        l.setBlockAndUpdate(at,RefinerContent.MILLING_COLUMN.get().defaultBlockState().setValue(DryRefinerBlock.FACING,Direction.NORTH));return (MillingColumnEntity)l.getBlockEntity(at);
    }
    private static ServerPlayer actor(ServerLevel l,BlockPos at){
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"OutletKeeper"));
        var wire=p.connection.getConnection();new io.netty.channel.embedded.EmbeddedChannel(wire);
        p.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(p.server,wire,p,
                net.minecraft.server.network.CommonListenerCookie.createInitial(p.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){} // no remote screen at this endpoint
        };
        p.setShiftKeyDown(false);position(p,at);return p;
    }
    private static void position(ServerPlayer p,BlockPos at){p.setPos(at.getX()+.5,at.getY(),at.getZ()-1.8);}
    private static void click(ServerPlayer p,BlockPos at,Direction face,double y){
        p.gameMode.useItemOn(p,p.serverLevel(),p.getMainHandItem(),InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(at).relative(face,.5).add(0,y-.5,0),face,at,false));
    }
    private static IItemHandler cap(ServerLevel l,BlockPos at,Direction d){return l.getCapability(Capabilities.ItemHandler.BLOCK,at,d);}
    private static int count(IItemHandler port,Item what){int total=0;for(int i=0;i<port.getSlots();i++){var s=port.getStackInSlot(i);if(s.is(what))total+=s.getCount();}return total;}
    private static void motor(ServerLevel l,BlockPos at){
        l.setBlockAndUpdate(at.west(),AllBlocks.CREATIVE_MOTOR.getDefaultState().setValue(BlockStateProperties.FACING,Direction.EAST));
        ((CreativeMotorBlockEntity)l.getBlockEntity(at.west())).generatedSpeed.setValue(128);
    }
    @GameTest(template="test_room",timeoutTicks=600)
    public static void stopAtActualProductAndRouteLiveStock(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,5,3));var mill=place(l,at);var p=actor(l,at);var in=cap(l,at,Direction.UP);var below=cap(l,at,Direction.DOWN);
        var gravel=new ItemStack(Items.GRAVEL,7);gravel.set(DataComponents.CUSTOM_NAME,Component.literal("Sieve sample"));p.getInventory().setItem(4,gravel);
        h.assertTrue(mill.productionOrder()==3&&mill.bottomSample().isEmpty()&&cap(l,at,Direction.SOUTH)==null,"legacy default must send every product below");
        click(p,at,Direction.NORTH,.84);h.assertTrue(p.containerMenu instanceof MillingOutletMenu,"upper front did not open when sides are piped in");
        var menu=(MillingOutletMenu)p.containerMenu;
        h.assertTrue(menu.clickMenuButton(p,MillingColumnEntity.GRAVEL)&&!menu.clickMenuButton(p,MillingOutletMenu.SAMPLE+4),"sample or product order refused");
        h.assertTrue(p.getInventory().getItem(4).getCount()==7&&!mill.bottomSample().has(DataComponents.CUSTOM_NAME),"sampling spent the stack or copied unrelated components");
        var rear=cap(l,at,Direction.SOUTH);h.assertTrue(rear!=null&&cap(l,at,Direction.NORTH)==null&&cap(l,at,Direction.EAST)==null,"secondary outlet is not rear-only");
        motor(l,at);h.assertTrue(in.insertItem(0,new ItemStack(Items.COBBLESTONE),false).isEmpty(),"cobble intake");
        h.startSequence().thenWaitUntil(()->h.assertTrue(mill.stageStock(1).is(Items.SAND),"old gravel order did not enter its second stone"))
        .thenExecute(()->{h.assertTrue(menu.clickMenuButton(p,MillingColumnEntity.SAND),"new sand order refused");in.insertItem(0,new ItemStack(Items.COBBLESTONE),false);})
        .thenWaitUntil(()->h.assertTrue(count(below,Items.SAND)==1&&count(rear,Items.GRAVEL)==1,"latched gravel job or new sand job misrouted"))
        .thenExecute(()->{
            h.assertTrue(count(below,Items.GRAVEL)==0&&count(rear,Items.SAND)==0,"item exposed to both outlets");
            h.assertTrue(in.insertItem(0,new ItemStack(Items.SAND),false).isEmpty(),"target feed could not enter");
        }).thenWaitUntil(()->h.assertTrue(count(below,Items.SAND)==2,"already-finished sand was ground into gravel"))
        .thenExecute(()->{
            h.assertTrue(!menu.clickMenuButton(p,MillingOutletMenu.CLEAR)&&menu.clickMenuButton(p,3)&&rear.getSlots()==0&&count(below,Items.SAND)==2&&count(below,Items.GRAVEL)==1,"clear did not reclassify stock or cached rear stayed open");
            menu.clicked(31,0,ClickType.THROW,p);h.assertTrue(p.getInventory().getItem(4).getCount()==7,"palette allowed throwing or changing the sample");
            h.assertTrue(!menu.clickMenuButton(p,99)&&!menu.clickMenuButton(p,MillingOutletMenu.SAMPLE+23),"invalid button or empty sample accepted");
            p.getAbilities().mayBuild=false;h.assertTrue(!menu.clickMenuButton(p,1)&&mill.productionOrder()==3,"player lacking edit permission changed settings");p.getAbilities().mayBuild=true;
            p.setPos(at.getX()+100,at.getY(),at.getZ());h.assertTrue(!menu.clickMenuButton(p,2),"out-of-range menu changed settings");
            LogUtils.getLogger().info("COLUMN_OUTLETS native menu + two real milling jobs: sand below, previous gravel rear, held seven samples unchanged; denied stale/edit-disabled requests");
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void blockedPaidByproductDoesNotHideMatchAndPackedOutletSurvives(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,5,3));var dest=at.south(3);var mill=place(l,at);var p=actor(l,at);
        var iron=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("coppermine","iron_fines"));
        // Model a saved full line in exactly the old schema: first paid lot is blocked, later one has an existing pocket.
        var save=mill.saveWithFullMetadata(l.registryAccess());var cargo=save.getCompound("CopperlineRefiner");
        var bins=NonNullList.withSize(9,ItemStack.EMPTY);for(int i=0;i<8;i++)bins.set(i,new ItemStack(Items.DIRT,64));
        bins.set(8,new ItemStack(iron,63));ContainerHelper.saveAllItems(cargo,bins,l.registryAccess());
        var stone=new CompoundTag();stone.putInt("Goal",3);var products=new ListTag();
        for(Item item:new Item[]{Items.FLINT,iron}){var tag=new CompoundTag();tag.put("Stack",new ItemStack(item).save(l.registryAccess()));products.add(tag);}
        stone.put("Products",products);cargo.put("Stone2",stone);cargo.putInt("Passes",2);mill.loadWithComponents(save,l.registryAccess());
        h.assertTrue(mill.passes()==2&&mill.bottomSample().isEmpty(),"old save migration changed pass order/stock");
        click(p,at,Direction.UP,1);var menu=(MillingOutletMenu)p.containerMenu;
        p.getInventory().setItem(3,new ItemStack(iron));h.assertTrue(menu.clickMenuButton(p,3)&&menu.clickMenuButton(p,MillingOutletMenu.SAMPLE+3),"could not choose new controls");
        var lower=cap(l,at,Direction.DOWN);var rear=cap(l,at,Direction.SOUTH);
        h.startSequence().thenWaitUntil(()->h.assertTrue(count(lower,iron)==64,"first blocked flint masked later iron with a free pocket"))
        .thenExecute(()->{
            var saved=mill.saveCustomOnly(l.registryAccess()).getCompound("CopperlineRefiner");
            for(int i=0;i<12;i++)h.assertTrue(lower.extractItem(8,12,true).getCount()==12&&rear.extractItem(0,2,true).getCount()==2,"wrong simulation or slot projection");
            h.assertTrue(mill.saveCustomOnly(l.registryAccess()).getCompound("CopperlineRefiner").equals(saved),"simulated extraction changed saved inventory");
            // The old world-space rear capability must close after a physical 90-degree rotation.
            l.setBlockAndUpdate(at,mill.getBlockState().setValue(DryRefinerBlock.FACING,Direction.EAST));
            h.assertTrue(rear.getSlots()==0&&rear.extractItem(0,1,false).isEmpty()&&cap(l,at,Direction.WEST)!=null,"rotated stale face allowed extraction");
            p.closeContainer();position(p,at);click(p,at,Direction.EAST,.5);h.assertTrue(p.getMainHandItem().is(Items.DIRT)&&p.getMainHandItem().getCount()==64,"manual front did not recover stock with a different bottom sample");
            p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);l.setBlockAndUpdate(dest.below(),Blocks.STONE.defaultBlockState());h.assertTrue(p.gameMode.destroyBlock(at),"could not mine column");
            var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.1));h.assertTrue(drops.size()==1&&drops.getFirst().getItem().has(FanModuleContent.CARGO.get()),"expected exactly one packed column");
            var kit=drops.getFirst().getItem();drops.getFirst().discard();p.setPos(dest.getX()+.5,dest.getY(),dest.getZ()+2);p.setItemInHand(InteractionHand.MAIN_HAND,kit);
            p.gameMode.useItemOn(p,l,kit,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(dest.below()).add(0,.5,0),Direction.UP,dest.below(),false));
            var moved=(MillingColumnEntity)l.getBlockEntity(dest);
            h.assertTrue(moved!=null&&moved.productionOrder()==3&&moved.bottomSample().is(iron)&&lower.getSlots()==0&&count(cap(l,dest,Direction.DOWN),iron)==64,"mining or placement changed stock/order/sample");
        }).thenIdle(3).thenExecute(()->{
            var moved=(MillingColumnEntity)l.getBlockEntity(dest);var off=cap(l,dest,moved.getBlockState().getValue(DryRefinerBlock.FACING).getOpposite());
            h.assertTrue(count(off,Items.FLINT)==1&&count(off,Items.DIRT)==448,"opening space rerolled, deleted or duplicated the paid reject");
            LogUtils.getLogger().info("COLUMN_OUTLETS packed full order and bottom sample survived, 64 fines reached bottom behind blocked flint; rotating closed cached rear; 448 dirt + one paid flint left in byproduct outlet");
        }).thenSucceed();
    }
}
