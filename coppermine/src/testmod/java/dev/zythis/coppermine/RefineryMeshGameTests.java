package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.IItemHandler;

/** A single shared cobble route is measured at the physical discharge as screens inherit earlier finds. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class RefineryMeshGameTests {
    private static Item item(String id) {
        return BuiltInRegistries.ITEM.getOptional(ResourceLocation.fromNamespaceAndPath("coppermine",id)).orElseThrow();
    }
    private static QuarryRefineryEntity install(ServerLevel l,BlockPos at) {
        l.setBlockAndUpdate(at,RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        return (QuarryRefineryEntity)l.getBlockEntity(at);
    }
    private static IItemHandler port(ServerLevel l,BlockPos at,Direction face) {
        return l.getCapability(Capabilities.ItemHandler.BLOCK,at,face);
    }
    private static void add(Map<Item,Integer> result,ItemStack s) {
        if(!s.isEmpty())result.merge(s.getItem(),s.getCount(),Integer::sum);
    }
    private static CompoundTag work(QuarryRefineryEntity be) {
        return be.saveWithoutMetadata(be.getLevel().registryAccess()).getCompound("CopperlineRefiner").copy();
    }
    private static Map<Item,Integer> extract(IItemHandler source) {
        var map=new HashMap<Item,Integer>();
        if(source==null)return map; // A failed prior step must not crash the entire GameTest server.
        for(int i=0;i<source.getSlots();i++)add(map,source.extractItem(i,64,false));
        return map;
    }
    private static Map<Item,Integer> items(Container c) {
        var map=new HashMap<Item,Integer>();
        for(int i=0;i<c.getContainerSize();i++)add(map,c.getItem(i));
        return map;
    }
    private static ItemStack named(Item i,String title){
        var stack=new ItemStack(i);stack.set(DataComponents.CUSTOM_NAME,Component.literal(title));return stack;
    }
    private static void checkLot(GameTestHelper h,Map<Item,Integer> all,int kind,int count) {
        var minimum=new HashMap<Item,Integer>();var maximum=new HashMap<Item,Integer>();
        if(kind==0){
            for(var base:List.of(item("iron_fines"),item("copper_fines"),item("zinc_fines"),item("clay_dust")))minimum.put(base,count);
            for(var extra:List.of(Items.FLINT,Items.CLAY_BALL,item("coal_dust")))maximum.put(extra,count);
        }else{
            minimum.put(item("quartz_chips"),count);maximum.put(Items.FLINT,count);
            if(kind>=2){
                minimum.put(item("tin_fines"),count);minimum.put(item("luminous_grit"),count);
                maximum.put(item("coal_dust"),count);maximum.put(item("gold_fines"),count);
            }
            if(kind>=3){minimum.put(item("lapis_concentrate"),count);maximum.put(item("lapis_concentrate"),2*count);maximum.put(Items.AMETHYST_SHARD,count);}
        }
        minimum.forEach((i,n)->maximum.putIfAbsent(i,n));
        for(var e:minimum.entrySet())h.assertTrue(all.getOrDefault(e.getKey(),0)>=e.getValue(),"lost inherited "+kind+" payout for "+count+" cobble: "+all);
        for(var e:all.entrySet())h.assertTrue(e.getValue()<=maximum.getOrDefault(e.getKey(),0),"mixed mesh orders or rerolled payout: "+all);
    }
    @GameTest(template="test_room",timeoutTicks=3200)
    public static void fourOrdersReplaceTheSamePaidGravelCharge(GameTestHelper h) {
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,10,3));var be=install(l,at);var p=RollCrusherGameTests.actor(l);
        RollCrusherGameTests.motor(l,at.east(),Direction.WEST,-128);
        l.setBlockAndUpdate(at.above(),Blocks.HOPPER.defaultBlockState());l.setBlockAndUpdate(at.below(2),Blocks.BARREL.defaultBlockState());l.setBlockAndUpdate(at.below(),Blocks.HOPPER.defaultBlockState());
        var inlet=(Container)l.getBlockEntity(at.above());var collector=(Container)l.getBlockEntity(at.below(2));
        // This fixture starts with a commissioned refinery. The paid products and claims below are real.
        CommissionRewardGameTests.login(p);
        for(var fact:List.of("mill_trial","roll_trial","made_crusher","made_refinery")){
            var badge=p.server.getAdvancements().get(Copperline.id("quarry/"+fact));
            h.assertTrue(badge!=null&&p.getAdvancements().award(badge,"witnessed"),"missing fixture prerequisite "+fact);
        }
        h.onEachTick(()->dev.architectury.event.events.common.TickEvent.PLAYER_POST.invoker().tick(p));
        final int count=4;
        var seq=h.startSequence().thenWaitUntil(()->h.assertTrue(Math.abs(be.getSpeed())==128,"waiting for drive"));
        for(int i=0;i<4;i++){
            final int mode=i;var primary=item(i==0?"iron_fines":i==1?"quartz_chips":i==2?"luminous_grit":"lapis_concentrate");
            seq.thenExecute(()->{
                if(mode>0){
                    String key=mode==1?"fiber_mesh":mode==2?"copper_mesh":"brass_mesh";
                    var recipe=l.getRecipeManager().byKey(Copperline.id("sifting/"+key)).orElseThrow();
                    h.assertTrue(BuiltInRegistries.RECIPE_TYPE.getKey(recipe.value().getType()).equals(Copperline.id("refinery_sifting")),"sifting page is not a loaded machine recipe");
                    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item(key)));FanWorksGameTests.click(p,at,Direction.NORTH,false);
                    h.assertTrue(be.installedMesh().is(item(key)),"front face did not fit "+key);
                }
                h.assertTrue(inlet.isEmpty()&&collector.isEmpty(),"prior metered lot not fully delivered");
                inlet.setItem(0,new ItemStack(Items.COBBLESTONE,count));
            }).thenWaitUntil(()->h.assertTrue(collector.countItem(primary)>=count,"waiting for hopper payout "+mode+": "+items(collector)))
            .thenIdle(180).thenExecute(()->{
                var goods=items(collector);checkLot(h,goods,mode,count);
                h.assertTrue(extract(port(l,at,Direction.DOWN)).isEmpty()&&inlet.isEmpty(),"residual products after hopper discharge");
                if(mode==3){
                    var menu=p.inventoryMenu;p.containerMenu=menu;for(int j=1;j<=4;j++){
                        int slot=0;while(!collector.getItem(slot).is(primary))slot++;menu.getSlot(j).set(collector.removeItem(slot,1));
                    }
                    menu.broadcastChanges();menu.clicked(0,0,net.minecraft.world.inventory.ClickType.PICKUP,p);
                    h.assertTrue(menu.getCarried().is(Items.LAPIS_LAZULI)&&menu.getCarried().getCount()==1,"four actual brass-screen concentrates failed the 2x2 lapis recipe");menu.setCarried(ItemStack.EMPTY);
                }else if(mode>0){
                    String path=mode==1?"assay/first_quartz_chips":"assay/first_luminous_grit";
                    h.assertTrue(!Copperline.has(p,path),"mere machine output granted "+path);
                    int slot=0;while(!collector.getItem(slot).is(primary))slot++;
                    ItemStack sample=collector.removeItem(slot,1);p.getInventory().setItem(11+mode,sample);
                    net.minecraft.advancements.CriteriaTriggers.INVENTORY_CHANGED.trigger(p,p.getInventory(),sample);
                    h.assertTrue(Copperline.has(p,path),"collecting the real output failed "+path);
                }
                LogUtils.getLogger().info("REFINERY_MESH_ROUTE order={} input={} cobblestone barrel={}",mode,count,goods);collector.clearContent();
            });
            if(mode==1||mode==2){
                var supply=mode==1?new CommissionRewardGameTests.Supply("quarryworks.coarse_sample","quarry_sieve_sheet",CopperlineGameTests.sheet(),1)
                        :new CommissionRewardGameTests.Supply("quarryworks.lamp_sample","quarry_lamp_wire",Items.REDSTONE,4);
                seq.thenWaitUntil(()->h.assertTrue(CommissionRewardGameTests.team(p).isCompleted(CommissionRewardGameTests.quest(supply.card())),"waiting for FTB observation "+supply.card()))
                    .thenExecute(()->{CommissionRewardGameTests.claimOnce(h,p,supply);LogUtils.getLogger().info("REFINERY_MESH_REWARD real product {} claimed once; supply {} x{}",primary,supply.item(),supply.count());});
            }
        }
        seq.thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=1200)
    public static void lockedFiberChargeSurvivesASwapPackedObstructionAndReload(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(2,11,2));var to=at.south(4);var be=install(l,at);var actor=RollCrusherGameTests.actor(l);
        var full=NonNullList.withSize(9,ItemStack.EMPTY);for(int i=0;i<9;i++)full.set(i,new ItemStack(Items.DIRT,64));
        var tag=be.saveWithFullMetadata(l.registryAccess());ContainerHelper.saveAllItems(tag.getCompound("CopperlineRefiner"),full,l.registryAccess());be.loadWithComponents(tag,l.registryAccess());
        var fiber=named(item("fiber_mesh"),"Warp A");var copper=named(item("copper_mesh"),"Warp B");
        actor.setItemInHand(InteractionHand.MAIN_HAND,fiber.copy());FanWorksGameTests.click(actor,at,Direction.NORTH,false);
        h.assertTrue(ItemStack.matches(be.installedMesh(),fiber)&&actor.getMainHandItem().isEmpty(),"installed physical fiber mesh differs");
        RollCrusherGameTests.motor(l,at.west(),Direction.EAST,128);var old=port(l,at,Direction.DOWN);
        var paid=new HashMap<Item,Integer>();var other=new HashMap<Item,Integer>();var saved=new CompoundTag[1];
        h.assertTrue(port(l,at,Direction.UP).insertItem(0,new ItemStack(Items.COBBLESTONE,2),false).isEmpty(),"no metered feed");
        h.startSequence().thenWaitUntil(()->h.assertTrue(be.stageInput(2).is(Items.GRAVEL)&&be.workRemaining(2)>0,"waiting for first real gravel charge"))
        .thenExecute(()->{
            actor.setItemInHand(InteractionHand.MAIN_HAND,copper.copy());FanWorksGameTests.click(actor,at,Direction.NORTH,false);
            h.assertTrue(ItemStack.matches(be.installedMesh(),copper)&&ItemStack.matches(actor.getMainHandItem(),fiber),"old physical screen not returned intact");
            actor.getInventory().setItem(10,actor.getMainHandItem());actor.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        }).thenWaitUntil(()->{
            var products=work(be).getCompound("Stage2").getList("Products",Tag.TAG_COMPOUND);
            h.assertTrue(!products.isEmpty(),"waiting for obstructed first payment");
        }).thenExecute(()->{l.removeBlock(at.west(),false);}).thenIdle(9).thenExecute(()->{
            saved[0]=work(be);
            for(var t:saved[0].getCompound("Stage2").getList("Products",Tag.TAG_COMPOUND))
                add(paid,ItemStack.parseOptional(l.registryAccess(),((CompoundTag)t).getCompound("Stack")));
            checkLot(h,paid,1,1);
            actor.setPos(at.getX()+.5,at.getY(),at.getZ()-1.5);actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(actor.gameMode.destroyBlock(at),"survival mining did not recover the refinery");
            var drops=l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(1.5));
            h.assertTrue(drops.size()==1,"unexpected extra item on breaking a fitted, blocked machine: "+drops);
            var kit=drops.getFirst().getItem().copy();drops.getFirst().discard();
            h.assertTrue(kit.is(RefinerContent.QUARRY_REFINERY.get().asItem())&&kit.getMaxStackSize()==1&&kit.get(FanModuleContent.CARGO.get()).copyTag().equals(saved[0]),"single kit did not preserve everything");
            l.setBlockAndUpdate(to.below(),Blocks.STONE.defaultBlockState());actor.setItemInHand(InteractionHand.MAIN_HAND,kit);RollCrusherGameTests.place(actor,to,Direction.NORTH);
            var placed=(QuarryRefineryEntity)l.getBlockEntity(to);var stored=placed.saveWithFullMetadata(l.registryAccess());placed.loadWithComponents(stored,l.registryAccess());
            h.assertTrue(old.getSlots()==0&&ItemStack.matches(placed.installedMesh(),copper)&&work(placed).equals(saved[0]),"stale port or lost work, paid result or installed mesh on restore");
            h.assertTrue(extract(port(l,to,Direction.DOWN)).equals(Map.of(Items.DIRT,576)),"outlet contents lost or replaced");
            RollCrusherGameTests.motor(l,to.east(),Direction.WEST,128);
        }).thenWaitUntil(()->{
            var found=extract(port(l,to,Direction.DOWN));if(found.isEmpty()){h.assertTrue(false,"waiting for restored payout");return;}
            h.assertTrue(found.equals(paid),"already rolled fiber charge paid differently after restore: "+found+" vs "+paid);
        }).thenWaitUntil(()->{
            extract(port(l,to,Direction.DOWN)).forEach((i,n)->other.merge(i,n,Integer::sum));h.assertTrue(other.containsKey(item("luminous_grit")),"next gravel charge did not use copper mesh");
        }).thenIdle(32).thenExecute(()->{
            extract(port(l,to,Direction.DOWN)).forEach((i,n)->other.merge(i,n,Integer::sum));checkLot(h,other,2,1);
            actor.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);FanWorksGameTests.click(actor,to,Direction.NORTH,true);
            h.assertTrue(ItemStack.matches(actor.getMainHandItem(),copper)&&ItemStack.matches(actor.getInventory().getItem(10),fiber),"fit/unfit failed to return both original named meshes");
            LogUtils.getLogger().info("REFINERY_MESH_PACK latched fiber={} next copper={} returned both physical weaves",paid,other);
        }).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=900)
    public static void changedMeshDrawingReturnsOnlyTheUnpaidGravel(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(4,11,4));var be=install(l,at);var p=RollCrusherGameTests.actor(l);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(item("fiber_mesh")));FanWorksGameTests.click(p,at,Direction.NORTH,false);
        RollCrusherGameTests.motor(l,at.west(),Direction.EAST,128);var in=port(l,at,Direction.UP);var out=port(l,at,Direction.DOWN);
        h.assertTrue(in.insertItem(0,new ItemStack(Items.COBBLESTONE,2),false).isEmpty(),"missing test feed");var yields=new HashMap<Item,Integer>();
        h.startSequence().thenWaitUntil(()->h.assertTrue(be.stageInput(2).is(Items.GRAVEL)&&be.workRemaining(2)>0,"waiting for loaded mesh drawing"))
        .thenExecute(()->{
            var saved=be.saveWithFullMetadata(l.registryAccess());var stage=saved.getCompound("CopperlineRefiner").getCompound("Stage2");
            h.assertTrue(!stage.getString("SiftDefinition").isBlank(),"drawing signature never latched");
            // Emulate a pending charge saved under a previous datapack definition with the same recipe ID.
            stage.putString("SiftDefinition","previous definition");be.readModule(saved.getCompound("CopperlineRefiner"),l.registryAccess());
        }).thenWaitUntil(()->h.assertTrue(!out.getStackInSlot(0).isEmpty(),"waiting for safe return"))
        .thenExecute(()->h.assertTrue(extract(out).equals(Map.of(Items.GRAVEL,1)),"changed unpaid recipe emitted wrong or extra cargo"))
        .thenWaitUntil(()->{extract(out).forEach((i,n)->yields.merge(i,n,Integer::sum));h.assertTrue(yields.containsKey(item("quartz_chips")),"fresh second charge did not find current recipe");})
        .thenExecute(()->{checkLot(h,yields,1,1);LogUtils.getLogger().info("REFINERY_MESH_RELOAD changed drawing returned one gravel; next current recipe paid {}",yields);}).thenSucceed();
    }
    @GameTest(template="test_room",timeoutTicks=95)
    public static void fullBackpackSwapReturnsExactlyTheInstalledMesh(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,4,4));var be=install(l,at);var p=RollCrusherGameTests.actor(l);
        for(int i=0;i<36;i++)p.getInventory().setItem(i,new ItemStack(Items.DIRT,64));
        var fiber=named(item("fiber_mesh"),"Original net");var copper=named(item("copper_mesh"),"Replacement net");
        p.setItemInHand(InteractionHand.MAIN_HAND,fiber.copy());FanWorksGameTests.click(p,at,Direction.NORTH,false);
        h.assertTrue(ItemStack.matches(be.installedMesh(),fiber),"failed to install named net");
        p.setItemInHand(InteractionHand.MAIN_HAND,copper.copy());p.getAbilities().mayBuild=false;FanWorksGameTests.click(p,at,Direction.NORTH,false);
        h.assertTrue(ItemStack.matches(be.installedMesh(),fiber)&&ItemStack.matches(p.getMainHandItem(),copper),"denied edit consumed or exchanged a weave");
        p.getAbilities().mayBuild=true;FanWorksGameTests.click(p,at,Direction.NORTH,false);
        h.assertTrue(ItemStack.matches(be.installedMesh(),copper)&&ItemStack.matches(p.getMainHandItem(),fiber),"full backpack destroyed/duplicated a mesh");
        h.assertTrue(p.getInventory().countItem(Items.DIRT)==35*64&&l.getEntitiesOfClass(ItemEntity.class,new AABB(at).inflate(2)).isEmpty(),"unrelated stacks changed or overflow was dropped");
        var clone=be.installedMesh();clone.set(DataComponents.CUSTOM_NAME,Component.literal("Tampered copy"));h.assertTrue(ItemStack.matches(be.installedMesh(),copper),"readback exposed fitted physical mesh by reference");
        p.getInventory().setItem(8,p.getMainHandItem());p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        FanWorksGameTests.click(p,at,Direction.NORTH,true);
        h.assertTrue(ItemStack.matches(p.getMainHandItem(),copper)&&be.installedMesh().isEmpty(),"could not retrieve mesh from front");
        // Vanilla creative keeps a placement stack on generic block interactions. This is a physical part exchange.
        p.gameMode.changeGameModeForPlayer(net.minecraft.world.level.GameType.CREATIVE);p.setShiftKeyDown(false);
        FanWorksGameTests.click(p,at,Direction.NORTH,false);
        h.assertTrue(p.getMainHandItem().isEmpty()&&ItemStack.matches(be.installedMesh(),copper),"creative duplicated the passed part when fitting");
        p.getInventory().selected=8;FanWorksGameTests.click(p,at,Direction.NORTH,false);
        h.assertTrue(ItemStack.matches(p.getMainHandItem(),copper)&&ItemStack.matches(be.installedMesh(),fiber),"creative swap mutated part counts");
        LogUtils.getLogger().info("REFINERY_MESH_SWAP signed mesh preserved, full inventory and denied action safe");h.succeed();
    }
}
