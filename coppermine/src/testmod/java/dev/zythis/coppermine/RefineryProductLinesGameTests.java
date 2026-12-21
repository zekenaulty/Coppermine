package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.logistics.funnel.AbstractHorizontalFunnelBlock;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

/** Native recipes, paid-result persistence, and physical output consumers use the same production stock. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class RefineryProductLinesGameTests {
    private static Item item(String id){return AdvancedWorksGameTests.item(id);}
    private static ItemStack named(Item item,int count,String name){var s=new ItemStack(item,count);s.set(DataComponents.CUSTOM_NAME,Component.literal(name));return s;}
    private static CompoundTag state(GameTestHelper h,AdvancedRefineryEntity e){var tag=new CompoundTag();e.writeModule(tag,h.getLevel().registryAccess());return tag;}
    private static void job(GameTestHelper h,CompoundTag tag,String key,ItemStack... stacks){var list=new ListTag();for(var s:stacks)list.add(s.save(h.getLevel().registryAccess()));tag.put(key+"Products",list);}
    private static int paid(GameTestHelper h,CompoundTag tag,String key,Item item){int n=0;for(var entry:tag.getList(key+"Products",Tag.TAG_COMPOUND)){var s=ItemStack.parseOptional(h.getLevel().registryAccess(),(CompoundTag)entry);if(s.is(item))n+=s.getCount();}return n;}
    private static AdvancedRefineryEntity idle(GameTestHelper h,BlockPos relative){h.setBlock(relative,AdvancedWorksContent.REFINERY.get());var e=(AdvancedRefineryEntity)h.getBlockEntity(relative);e.cobbleEnabled=e.deepslateEnabled=e.refiningEnabled=false;return e;}
    private static void cores(GameTestHelper h,AdvancedRefineryEntity e){for(int credit:new int[]{1,2,4,8,8,8})h.assertTrue(e.fitCogCore(credit),"fixture drive core refused");}
    private static IItemHandler products(GameTestHelper h,AdvancedRefineryEntity e,MachineItemSides.Face face,Direction side){e.table().setSideMode(face,ProjectTableEntity.PortMode.PRODUCTS);var p=h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK,e.getBlockPos(),side);h.assertTrue(p!=null&&p.getSlots()>0,"Products capability missing");return p;}
    private static int slot(IItemHandler p,Item item,int count){for(int i=0;i<p.getSlots();i++){var s=p.getStackInSlot(i);if(s.is(item)&&(count<0||s.getCount()==count))return i;}return -1;}
    private static int visible(IItemHandler p,Item item){int n=0;for(int i=0;i<p.getSlots();i++){var s=p.getStackInSlot(i);if(s.is(item))n+=s.getCount();}return n;}
    private static Map<Item,Integer> contents(Container c){var result=new HashMap<Item,Integer>();for(int i=0;i<c.getContainerSize();i++){var s=c.getItem(i);if(!s.isEmpty())result.merge(s.getItem(),s.getCount(),Integer::sum);}return result;}
    private static void block(Container c){for(int i=0;i<c.getContainerSize();i++)c.setItem(i,new ItemStack(Items.COBBLESTONE,64));}

    @GameTest(template="test_room",timeoutTicks=1400)
    public static void fourGeneratedRoutesUseNativeResultsAndFinishTheirTinAndGold(GameTestHelper h){
        var routes=AdvancedRefineryEntity.CobbleRoute.values();
        var positions=new BlockPos[]{new BlockPos(2,3,2),new BlockPos(6,3,2),new BlockPos(2,3,6),new BlockPos(6,3,6)};
        var plants=new AdvancedRefineryEntity[routes.length];
        for(int i=0;i<plants.length;i++){
            var e=AdvancedWorksGameTests.plant(h,positions[i],256);plants[i]=e;cores(h,e);
            e.deepslateEnabled=e.refiningEnabled=false;e.setCobbleRoute(routes[i]);
            StorageMatrixGameTests.room(e.table(),new ItemStack(Items.IRON_INGOT),10000);
            e.meshes.setStackInSlot(RefineryMesh.BRASS.ordinal()-1,RefineryMesh.BRASS.sample());
        }
        h.onEachTick(()->{for(int i=0;i<plants.length;i++){
            var e=plants[i];var fine=i==1?item("coppermine:tin_fines"):item("coppermine:gold_fines");
            if(e.cobbleEnabled&&e.sourceCharges()>=160&&(i==0||e.table().countItem(fine)>=18))e.cobbleEnabled=false;
        }});
        h.startSequence().thenWaitUntil(()->{for(var e:plants)h.assertTrue(!e.cobbleEnabled,"waiting for route sample: "+e.cobbleRoute()+" / "+e.status());})
        .thenExecute(()->{
            h.assertTrue(plants[0].table().countItem(item("coppermine:iron_fines"))>0&&plants[0].table().countItem(item("coppermine:lapis_concentrate"))>0,"default crushing route or fitted mesh stopped producing");
            for(int i=1;i<plants.length;i++)h.assertTrue(plants[i].table().countItem(item("coppermine:lapis_concentrate"))==0&&plants[i].table().countItem(item("coppermine:copper_fines"))==0,"alternate route silently ran gravel crushing or a mesh");
            h.assertTrue(plants[1].table().countItem(Items.FLINT)>0&&plants[1].table().countItem(Items.IRON_NUGGET)>0,"gravel washing lost native side results");
            h.assertTrue(plants[2].table().countItem(Items.CLAY_BALL)==plants[2].sourceCharges(),"sand crushing lost its guaranteed clay or charged twice");
            h.assertTrue(plants[3].table().countItem(Items.CLAY_BALL)>0,"sand washing lost native clay");
            for(var e:plants)e.refiningEnabled=true;
        }).thenWaitUntil(()->{
            h.assertTrue(plants[1].table().countItem(item("coppermine:tin_ingot"))>=2,"gravel-wash tin did not finish through packing, washing and the kiln");
            h.assertTrue(plants[2].table().countItem(Items.GOLD_INGOT)>=2&&plants[3].table().countItem(Items.GOLD_INGOT)>=2,"sand-route gold did not finish through the existing packed line");
        }).thenExecute(()->{for(var e:plants)h.assertTrue(e.meshes.getStackInSlot(RefineryMesh.BRASS.ordinal()-1).is(RefinerContent.BRASS_MESH.get()),"route consumed a fitted mesh");}).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void everyCompletedDestinationConservesComponentsAndCountsAcrossPartialExtractionAndPacking(GameTestHelper h){
        var e=idle(h,new BlockPos(3,3,3));var t=e.table();var regs=h.getLevel().registryAccess();
        t.setItem(ProjectTableEntity.GRID,named(Items.GUNPOWDER,3,"Assayed powder"));
        t.setItem(ProjectTableEntity.GRID+1,new ItemStack(Items.IRON_INGOT,9));t.setReserveStacks(new ItemStack(Items.IRON_INGOT),1);
        t.setItem(0,new ItemStack(Items.IRON_BLOCK));t.setBufferedCraft(new ItemStack(Items.OAK_PLANKS,4));
        e.craftGrid.setStackInSlot(0,new ItemStack(Items.DIAMOND_BLOCK));e.kilnBay.setStackInSlot(0,new ItemStack(Items.RAW_GOLD));e.trayIn.setStackInSlot(0,new ItemStack(Items.PORKCHOP));
        e.meshes.setStackInSlot(2,RefineryMesh.BRASS.sample());e.trayOut.setStackInSlot(0,new ItemStack(Items.COOKED_CHICKEN,2));e.craftOut.setStackInSlot(0,new ItemStack(Items.TORCH,3));
        var tag=state(h,e);
        job(h,tag,"Cobble",new ItemStack(Items.COAL,5),named(Items.GUNPOWDER,7,"Assayed powder"));job(h,tag,"Deep",new ItemStack(Items.DIAMOND,2));
        job(h,tag,"Wash",new ItemStack(Items.GUNPOWDER,11));tag.putFloat("WashWork",20);
        job(h,tag,"Heat",new ItemStack(Items.REDSTONE,4));job(h,tag,"AndesiteOut",new ItemStack(Items.ANDESITE,6));job(h,tag,"Tray",new ItemStack(Items.BREAD,8));
        job(h,tag,"Craft",new ItemStack(Items.STICK,12));tag.putFloat("CraftWork",20);tag.putFloat("CraftTotal",20);tag.putInt("CraftRuns",3);
        e.readModule(tag,regs);var p=products(h,e,MachineItemSides.Face.BACK,Direction.SOUTH);var before=state(h,e);
        for(int i=0;i<p.getSlots();i++){var view=p.getStackInSlot(i);if(!view.isEmpty())view.setCount(1);p.extractItem(i,64,true);}
        h.assertTrue(before.equals(state(h,e)),"preview or extraction simulation mutated paid stock");
        h.assertTrue(visible(p,Items.GUNPOWDER)==10&&visible(p,Items.STICK)==0,"a timer exposed unpaid completion early");
        int coal=slot(p,Items.COAL,5),powder=slot(p,Items.GUNPOWDER,7),diamond=slot(p,Items.DIAMOND,2);
        h.assertTrue(coal>=0&&powder>coal&&diamond>powder,"pending byproducts were not separately addressable");
        h.assertTrue(p.extractItem(coal,64,false).getCount()==5&&p.extractItem(powder,2,false).getCount()==2,"partial pending extraction failed");
        h.assertTrue(p.getStackInSlot(diamond).is(Items.DIAMOND)&&p.getStackInSlot(diamond).getCount()==2,"draining an earlier lane shifted a later observed address");
        tag=state(h,e);h.assertTrue(paid(h,tag,"Cobble",Items.GUNPOWDER)==5&&paid(h,tag,"Cobble",Items.COAL)==0,"saved pending job retained an extracted result");
        e.readModule(tag,regs);h.assertTrue(visible(p,Items.GUNPOWDER)==8,"partial saved result rerolled or duplicated");
        tag=state(h,e);tag.remove("WashWork");tag.remove("CraftWork");e.readModule(tag,regs);
        var actual=new HashMap<Item,Integer>();int namedPowder=0;
        for(int i=0;i<p.getSlots();i++){var out=p.extractItem(i,64,false);if(out.isEmpty())continue;actual.merge(out.getItem(),out.getCount(),Integer::sum);if(out.is(Items.GUNPOWDER)&&out.has(DataComponents.CUSTOM_NAME))namedPowder+=out.getCount();}
        var expected=new HashMap<Item,Integer>();expected.put(Items.IRON_INGOT,9);expected.put(Items.GUNPOWDER,19);expected.put(Items.DIAMOND,2);expected.put(Items.REDSTONE,4);expected.put(Items.ANDESITE,6);expected.put(Items.BREAD,8);expected.put(Items.STICK,12);expected.put(Items.COOKED_CHICKEN,2);expected.put(Items.TORCH,3);expected.put(Items.OAK_PLANKS,4);
        h.assertTrue(actual.equals(expected)&&namedPowder==8,"completed output counts/components changed: "+actual);
        h.assertTrue(state(h,e).getLong("GridCrafts")==3&&state(h,e).getInt("CraftRuns")==0,"finished craft batch was not counted exactly once");
        h.assertTrue(t.getItem(0).is(Items.IRON_BLOCK)&&e.craftGrid.getStackInSlot(0).is(Items.DIAMOND_BLOCK)&&e.kilnBay.getStackInSlot(0).is(Items.RAW_GOLD)&&e.trayIn.getStackInSlot(0).is(Items.PORKCHOP)&&e.meshes.getStackInSlot(2).is(RefinerContent.BRASS_MESH.get()),"Products extracted working stock or fittings");
        t.setSideMode(MachineItemSides.Face.BACK,ProjectTableEntity.PortMode.DISABLED);h.assertTrue(p.getSlots()==0&&p.extractItem(0,64,false).isEmpty(),"cached Products handle ignored a closed face");
        t.setSideMode(MachineItemSides.Face.BACK,ProjectTableEntity.PortMode.PRODUCTS);
        var kit=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());kit.applyComponents(e.collectComponents());var at=e.getBlockPos();h.getLevel().setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        h.assertTrue(p.getSlots()==0&&p.extractItem(0,64,false).isEmpty(),"stale physical handler extracted from a packed host");
        h.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());var restored=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(at);restored.applyComponentsFromItemStack(kit);
        var restoredPort=products(h,restored,MachineItemSides.Face.BACK,Direction.SOUTH);h.assertTrue(visible(restoredPort,Items.GUNPOWDER)==0&&state(h,restored).getLong("GridCrafts")==3,"packed completed outputs or craft counters replayed");
        restored.table().setItem(ProjectTableEntity.GRID,new ItemStack(item("coppermine:tin_fines"),9));restored.table().setItem(ProjectTableEntity.GRID+1,new ItemStack(item("coppermine:washed_tin_grain_pile"),2));restored.refiningEnabled=true;
        h.assertTrue(visible(restoredPort,item("coppermine:tin_fines"))==0&&visible(restoredPort,item("coppermine:washed_tin_grain_pile"))==0,"Products stole automatic consolidation or kiln inputs");
        restored.refiningEnabled=false;h.assertTrue(visible(restoredPort,item("coppermine:tin_fines"))==9&&visible(restoredPort,item("coppermine:washed_tin_grain_pile"))==2,"Refine off did not release intermediates");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=900)
    public static void actualZincWashKeepsRolledPowderThroughFullDrawerPackingAndFilteredFunnel(GameTestHelper h){
        var e=AdvancedWorksGameTests.plant(h,new BlockPos(3,4,3),32);cores(h,e);e.cobbleEnabled=e.deepslateEnabled=false;e.setCobbleRoute(AdvancedRefineryEntity.CobbleRoute.SAND_WASH);
        e.table().setItem(ProjectTableEntity.GRID,new ItemStack(item("coppermine:zinc_fines_pile"),32));
        for(int i=1;i<27;i++)e.table().setItem(ProjectTableEntity.GRID+i,named(Items.BOOK,64,"Blocked "+i));
        var oldPort=products(h,e,MachineItemSides.Face.BACK,Direction.SOUTH);var restored=new AdvancedRefineryEntity[1];var depot=new DepotBlockEntity[1];int[] powder={0};var paidBefore=new CompoundTag[1];
        h.startSequence().thenWaitUntil(()->h.assertTrue(state(h,e).getFloat("WashWork")>0,"waiting for a real paid zinc wash"))
        .thenExecute(()->{
            h.assertTrue(e.table().countItem(item("coppermine:zinc_fines_pile"))==0,"real wash did not pay its whole batch");
            e.table().setItem(ProjectTableEntity.GRID,named(Items.BOOK,64,"Blocked 0"));e.refiningEnabled=false;
            var saved=state(h,e);powder[0]=paid(h,saved,"Wash",Items.GUNPOWDER);h.assertTrue(powder[0]>0&&paid(h,saved,"Wash",item("coppermine:washed_zinc_grain_pile"))==64,"native zinc wash did not retain all rolled results");
            h.assertTrue(visible(oldPort,Items.GUNPOWDER)==0,"powder escaped before washing finished");
            var kit=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());kit.applyComponents(e.collectComponents());var at=e.getBlockPos();h.getLevel().setBlockAndUpdate(at.west(),Blocks.AIR.defaultBlockState());h.getLevel().setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
            h.getLevel().setBlockAndUpdate(at,AdvancedWorksContent.REFINERY.get().defaultBlockState());restored[0]=(AdvancedRefineryEntity)h.getLevel().getBlockEntity(at);restored[0].applyComponentsFromItemStack(kit);
            var copy=state(h,restored[0]);h.assertTrue(oldPort.getSlots()==0&&copy.getFloat("WashWork")==saved.getFloat("WashWork")&&copy.getList("WashProducts",Tag.TAG_COMPOUND).equals(saved.getList("WashProducts",Tag.TAG_COMPOUND))&&restored[0].cobbleRoute()==AdvancedRefineryEntity.CobbleRoute.SAND_WASH,"packing changed paid wash or its selected route");
            var rear=at.south();h.getLevel().setBlockAndUpdate(rear.below(),AllBlocks.DEPOT.getDefaultState());h.getLevel().setBlockAndUpdate(rear,AllBlocks.BRASS_BELT_FUNNEL.getDefaultState().setValue(AbstractHorizontalFunnelBlock.HORIZONTAL_FACING,Direction.SOUTH).setValue(BeltFunnelBlock.SHAPE,BeltFunnelBlock.Shape.PUSHING));
            depot[0]=(DepotBlockEntity)h.getLevel().getBlockEntity(rear.below());depot[0].setHeldItem(new ItemStack(Items.COBBLESTONE,64));
            h.assertTrue(BlockEntityBehaviour.get(h.getLevel(),rear,FilteringBehaviour.TYPE).setFilter(new ItemStack(Items.GUNPOWDER)),"native brass funnel filter refused powder");
            RollCrusherGameTests.motor(h.getLevel(),at.west(),Direction.EAST,32);
        }).thenWaitUntil(()->h.assertTrue(state(h,restored[0]).getFloat("WashWork")==0,"already-paid wash did not continue with Refine off"))
        .thenExecute(()->paidBefore[0]=state(h,restored[0])).thenIdle(40).thenExecute(()->{
            var now=state(h,restored[0]);h.assertTrue(now.getList("WashProducts",Tag.TAG_COMPOUND).equals(paidBefore[0].getList("WashProducts",Tag.TAG_COMPOUND))&&restored[0].table().countItem(Items.BOOK)==27*64,"backpressure rerolled results or overwrote shared stock");depot[0].setHeldItem(ItemStack.EMPTY);
        }).thenWaitUntil(()->h.assertTrue(depot[0].getHeldItem().is(Items.GUNPOWDER)&&depot[0].getHeldItem().getCount()==powder[0],"filtered physical funnel could not reach powder behind washed metal"))
        .thenIdle(25).thenExecute(()->{
            var now=state(h,restored[0]);h.assertTrue(paid(h,now,"Wash",Items.GUNPOWDER)==0&&paid(h,now,"Wash",item("coppermine:washed_zinc_grain_pile"))==64&&restored[0].sourceCharges()==0,"filtered export duplicated powder or consumed other paid results");
            var port=products(h,restored[0],MachineItemSides.Face.BACK,Direction.SOUTH);int n=0;for(int i=0;i<port.getSlots();i++)if(port.getStackInSlot(i).is(item("coppermine:washed_zinc_grain_pile")))n+=port.extractItem(i,64,false).getCount();h.assertTrue(n==64&&paid(h,state(h,restored[0]),"Wash",item("coppermine:washed_zinc_grain_pile"))==0,"finished metal remainder could not be completely exported");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=500)
    public static void nativeHopperAndConduitDrainAllFinishedKindsAfterBackpressure(GameTestHelper h){
        var first=idle(h,new BlockPos(2,4,2));var second=idle(h,new BlockPos(6,4,2));
        products(h,first,MachineItemSides.Face.BOTTOM,Direction.DOWN);products(h,second,MachineItemSides.Face.BACK,Direction.SOUTH);
        h.setBlock(new BlockPos(2,3,2),Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING,Direction.DOWN));h.setBlock(new BlockPos(2,2,2),Blocks.BARREL);h.setBlock(new BlockPos(6,4,4),Blocks.BARREL);h.setBlock(new BlockPos(6,4,3),SolarThermalContent.CONDUIT.get());
        var hopper=(Container)h.getBlockEntity(new BlockPos(2,3,2));var a=(Container)h.getBlockEntity(new BlockPos(2,2,2));var b=(Container)h.getBlockEntity(new BlockPos(6,4,4));
        var conduit=(CopperlineConduitEntity)h.getBlockEntity(new BlockPos(6,4,3));conduit.setItemMode(Direction.NORTH,CopperlineConduitEntity.ItemMode.EXTRACT);conduit.setItemMode(Direction.SOUTH,CopperlineConduitEntity.ItemMode.INSERT);
        var expected=Map.of(Items.COAL,8,Items.GUNPOWDER,5,item("coppermine:tin_ingot"),3,Items.GOLD_INGOT,2,Items.CLAY_BALL,10,Items.BREAD,2,Items.REDSTONE,4);
        for(var e:List.of(first,second)){
            int i=ProjectTableEntity.GRID;for(var pair:expected.entrySet())if(pair.getKey()!=Items.BREAD&&pair.getKey()!=Items.REDSTONE)e.table().setItem(i++,new ItemStack(pair.getKey(),pair.getValue()));
            e.trayOut.setStackInSlot(0,new ItemStack(Items.BREAD,2));e.table().setItem(0,new ItemStack(Items.DIAMOND_BLOCK));var tag=state(h,e);job(h,tag,"Deep",new ItemStack(Items.REDSTONE,4));e.readModule(tag,h.getLevel().registryAccess());
        }
        block(hopper);block(a);block(b);var firstBefore=state(h,first);var secondBefore=state(h,second);
        h.startSequence().thenIdle(30).thenExecute(()->{
            h.assertTrue(firstBefore.equals(state(h,first))&&secondBefore.equals(state(h,second)),"blocked native transport consumed a product");hopper.clearContent();a.clearContent();b.clearContent();
        }).thenWaitUntil(()->h.assertTrue(contents(a).equals(expected)&&contents(b).equals(expected),"waiting for every product kind through hopper/conduit: "+contents(a)+" / "+contents(b)))
        .thenIdle(20).thenExecute(()->{
            h.assertTrue(contents(a).equals(expected)&&contents(b).equals(expected)&&contents(hopper).isEmpty(),"completed transport duplicated stock");for(var e:List.of(first,second))h.assertTrue(e.table().getItem(0).is(Items.DIAMOND_BLOCK)&&e.table().countItem(Items.GUNPOWDER)==0&&paid(h,state(h,e),"Deep",Items.REDSTONE)==0,"transport reached a working grid or left paid output behind");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void portableRefineriesResumePaidAndZeroResultWashingWithoutBuyingAnotherCharge(GameTestHelper h){
        var fixture=AdvancedWorksGameTests.plant(h,new BlockPos(3,3,3),32);fixture.cobbleEnabled=fixture.deepslateEnabled=fixture.refiningEnabled=false;fixture.setCobbleRoute(AdvancedRefineryEntity.CobbleRoute.SAND_WASH);
        var module=state(h,fixture);module.putFloat("WashWork",64);job(h,module,"Wash",new ItemStack(Items.GUNPOWDER,3));
        var player=IntegratedKilnGameTests.actor(h,fixture.getBlockPos());var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);var data=BeltContent.read(belt);data.putInt("Pages",1);data.put("BeltRefinery",module.copy());BeltContent.write(belt,data);player.setItemInHand(InteractionHand.OFF_HAND,belt);
        var work=BeltWorkshop.live(player,belt);h.assertTrue(work.refinery().portableNeedsDrive(),"Refine off orphaned paid portable washing");
        for(int i=0;i<8;i++)work.refinery().portableTick(32);work.changed();var copy=belt.copy();BeltWorkshop.forget(player);player.setItemInHand(InteractionHand.OFF_HAND,copy);work=BeltWorkshop.live(player,copy);
        h.assertTrue(state(h,work.refinery()).getFloat("WashWork")==32&&work.refinery().cobbleRoute()==AdvancedRefineryEntity.CobbleRoute.SAND_WASH,"belt reload lost remaining work or route");
        for(int i=0;i<10;i++)work.refinery().portableTick(32);h.assertTrue(work.table().countItem(Items.GUNPOWDER)==3&&paid(h,state(h,work.refinery()),"Wash",Items.GUNPOWDER)==0&&work.refinery().itemPort(Direction.SOUTH).getSlots()==0,"belt paid output duplicated or advertised a fake world capability");
        var golem=CompanionContent.TYPE.get().create(h.getLevel());h.assertTrue(golem!=null,"companion fixture missing");var workshop=golem.workshop();var saved=new CompoundTag();saved.put("Refinery",module.copy());workshop.load(saved);
        for(int i=0;i<8;i++)workshop.refinery().portableTick(32);saved=workshop.save();workshop.load(saved);for(int i=0;i<10;i++)workshop.refinery().portableTick(32);
        h.assertTrue(workshop.refinery().table().countItem(Items.GUNPOWDER)==3&&workshop.refinery().cobbleRoute()==AdvancedRefineryEntity.CobbleRoute.SAND_WASH,"companion reload replayed or lost paid output");
        // A valid probabilistic recipe may pay for an empty result list. Its timer is still a busy job.
        var empty=state(h,workshop.refinery());empty.remove("WashProducts");empty.putFloat("WashWork",64);empty.remove("NoRefining");workshop.refinery().readModule(empty,h.getLevel().registryAccess());workshop.refinery().table().setItem(ProjectTableEntity.GRID+1,new ItemStack(item("coppermine:zinc_fines_pile")));
        workshop.refinery().portableTick(32);h.assertTrue(state(h,workshop.refinery()).getFloat("WashWork")==60&&workshop.refinery().table().countItem(item("coppermine:zinc_fines_pile"))==1,"zero-result paid timer bought another wash charge");
        workshop.refinery().refiningEnabled=false;saved=workshop.save();workshop.load(saved);h.assertTrue(workshop.refinery().portableNeedsDrive(),"empty paid wash stopped requesting drive");for(int i=0;i<16;i++)workshop.refinery().portableTick(32);
        h.assertTrue(state(h,workshop.refinery()).getFloat("WashWork")==0&&workshop.refinery().table().countItem(item("coppermine:zinc_fines_pile"))==1&&workshop.refinery().table().countItem(Items.GUNPOWDER)==3,"empty paid job rerolled, paid again or failed to finish");BeltWorkshop.forget(player);h.succeed();
    }
}
