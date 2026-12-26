package dev.zythis.coppermine;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.*;
import net.neoforged.neoforge.items.*;

/** Mesh upgrades remain physical parts across live machines, saved bays and portable workshops. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MeshIntegrationGameTests {
    private static Item item(String id){return AdvancedWorksGameTests.item("coppermine:"+id);}
    /** Native block use may open a menu; only its absent client transport is replaced. */
    private static ServerPlayer actor(ServerLevel level){
        var player=RollCrusherGameTests.actor(level);var wire=player.connection.getConnection();
        new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server,wire,player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(),false)){
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet){/* no client at this endpoint */}
        };
        return player;
    }
    private static ItemStack named(RefineryMesh mesh){var stack=mesh.sample();stack.set(DataComponents.CUSTOM_NAME,Component.literal("Survey "+mesh.label()));return stack;}
    private static CompoundTag module(GameTestHelper h,AdvancedRefineryEntity plant){var tag=new CompoundTag();plant.writeModule(tag,h.getLevel().registryAccess());return tag;}
    private static CompoundTag quarry(GameTestHelper h,QuarryRefineryEntity plant){return plant.saveWithoutMetadata(h.getLevel().registryAccess()).getCompound("CopperlineRefiner").copy();}
    private static void add(Map<Item,Integer> stock,ItemStack s){if(!s.isEmpty())stock.merge(s.getItem(),s.getCount(),Integer::sum);}
    private static Map<Item,Integer> paid(GameTestHelper h,CompoundTag state){var stock=new HashMap<Item,Integer>();for(var tag:state.getCompound("Stage2").getList("Products",Tag.TAG_COMPOUND))add(stock,ItemStack.parseOptional(h.getLevel().registryAccess(),((CompoundTag)tag).getCompound("Stack")));return stock;}
    private static IItemHandler port(ServerLevel level,BlockPos at,Direction side){return level.getCapability(Capabilities.ItemHandler.BLOCK,at,side);}
    private static void drain(IItemHandler port,Map<Item,Integer> stock){for(int i=0;i<port.getSlots();i++)add(stock,port.extractItem(i,64,false));}
    private static AdvancedRefineryEntity idle(GameTestHelper h,BlockPos pos){h.setBlock(pos,AdvancedWorksContent.REFINERY.get());var be=(AdvancedRefineryEntity)h.getBlockEntity(pos);be.cobbleEnabled=be.deepslateEnabled=be.refiningEnabled=false;return be;}

    @GameTest(template="test_room",timeoutTicks=60)
    public static void legacyFourMeshBaysExpandWithoutReorderingOrLosingNamedNewParts(GameTestHelper h){
        var be=idle(h,new BlockPos(3,3,3));var old=new ItemStackHandler(4);
        var legacy=List.of(RefineryMesh.FIBER,RefineryMesh.COPPER,RefineryMesh.BRASS,RefineryMesh.IRON);
        for(int i=0;i<4;i++)old.setStackInSlot(i,named(legacy.get(i)));
        var state=module(h,be);state.put("Meshes",old.serializeNBT(h.getLevel().registryAccess()));state.putInt("Weave",37);
        be.readModule(state,h.getLevel().registryAccess());
        h.assertTrue(RefineryMesh.SLOTS==7&&be.meshes.getSlots()==RefineryMesh.SLOTS,"old bay did not gain the three new slots");
        for(int i=0;i<4;i++)h.assertTrue(ItemStack.matches(be.meshes.getStackInSlot(i),old.getStackInSlot(i)),"legacy bay moved or changed at "+i);
        for(int i=4;i<RefineryMesh.SLOTS;i++)h.assertTrue(be.meshes.getStackInSlot(i).isEmpty(),"new bay fabricated a mesh at "+i);
        h.assertTrue(be.activeMesh()==RefineryMesh.BRASS,"saved bay ordinal incorrectly outranked brass with iron");
        var player=actor(h.getLevel());
        for(var mesh:List.of(RefineryMesh.GOLD,RefineryMesh.DIAMOND,RefineryMesh.NETHERITE)){
            player.setItemInHand(InteractionHand.MAIN_HAND,named(mesh));FanWorksGameTests.click(player,be.getBlockPos(),Direction.NORTH,false);
            h.assertTrue(player.getMainHandItem().isEmpty()&&ItemStack.matches(be.meshes.getStackInSlot(mesh.ordinal()-1),named(mesh)),"native block fitting failed for "+mesh);
        }
        var menu=new AdvancedRefineryMenu(1,player.getInventory(),be);
        h.assertTrue(menu.activeMesh()==RefineryMesh.NETHERITE&&AdvancedRefineryMenu.PLAYER_FIRST==7,"controls lost the active new tier or player slot boundary");
        for(int i=0;i<RefineryMesh.SLOTS;i++)h.assertTrue(menu.getSlot(i).mayPlace(RefineryMesh.forSlot(i).sample())&&!menu.getSlot(i).mayPlace(new ItemStack(Items.DIRT)),"menu bay admission differs from installed parts");
        var kit=new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get());kit.applyComponents(be.collectComponents());
        var restored=idle(h,new BlockPos(6,3,6));restored.applyComponentsFromItemStack(kit);
        for(int i=0;i<RefineryMesh.SLOTS;i++)h.assertTrue(ItemStack.matches(restored.meshes.getStackInSlot(i),be.meshes.getStackInSlot(i)),"packed refinery lost a named mesh at "+i);
        h.assertTrue(restored.activeMesh()==RefineryMesh.NETHERITE,"legacy cursor changed the selected tier after reload");h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=1200)
    public static void bestFittedTierPaysEveryChargeAndOlderScreensNeverDiluteItsGuarantees(GameTestHelper h){
        var be=AdvancedWorksGameTests.plant(h,new BlockPos(3,3,3),256);be.deepslateEnabled=be.refiningEnabled=false;
        for(int i=0;i<RefineryMesh.SLOTS;i++)be.meshes.setStackInSlot(i,RefineryMesh.forSlot(i).sample());
        h.assertTrue(be.fitCogCore(8),"fixture drive core refused");
        h.onEachTick(()->{if(be.sourceCharges()>=12)be.cobbleEnabled=false;});
        h.startSequence().thenWaitUntil(()->h.assertTrue(!be.cobbleEnabled,"waiting for paid mesh charges"))
        .thenExecute(()->{
            int charges=(int)be.sourceCharges();var table=be.table();
            for(var mineral:List.of("quartz_chips","tin_fines","luminous_grit"))
                h.assertTrue(table.countItem(item(mineral))==charges,"lower fitted meshes diluted inherited "+mineral+" across "+charges+" charges");
            for(var mineral:List.of(item("lapis_concentrate"),item("gold_fines"),Items.AMETHYST_SHARD)){
                int n=table.countItem(mineral);h.assertTrue(n>=charges&&n<=2*charges,"highest screen lost its guarantee or doubled a charge: "+mineral+" = "+n);
            }
            h.assertTrue(table.countItem(item("iron_fines"))==charges&&table.countItem(item("copper_fines"))==charges,"mesh replaced the advanced refinery's ordinary metal line");
            for(var kind:List.of(RefineryMesh.NETHERITE,RefineryMesh.DIAMOND,RefineryMesh.GOLD,RefineryMesh.BRASS,RefineryMesh.COPPER,RefineryMesh.IRON,RefineryMesh.FIBER)){
                h.assertTrue(be.activeMesh()==kind,"highest usable screen was not "+kind);
                h.assertTrue(be.meshes.extractItem(kind.ordinal()-1,1,false).is(kind.sample().getItem()),"selected screen was consumed");
            }
            h.assertTrue(be.activeMesh()==RefineryMesh.NONE,"empty bay retained an active screen");
        }).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=1200)
    public static void goldAndDiamondQuarryChargesKeepExactPaidResultsThroughBlockedPacking(GameTestHelper h){
        var level=h.getLevel();var kinds=List.of(RefineryMesh.GOLD,RefineryMesh.DIAMOND);
        var positions=new BlockPos[]{h.absolutePos(new BlockPos(3,10,3)),h.absolutePos(new BlockPos(7,10,3))};
        var plants=new QuarryRefineryEntity[2];var oldPorts=new IItemHandler[2];
        var saved=new ArrayList<CompoundTag>();var expected=new ArrayList<Map<Item,Integer>>();var earned=new ArrayList<Map<Item,Integer>>();
        var player=actor(level);boolean[] collecting={false};
        for(int i=0;i<2;i++){
            var at=positions[i];level.setBlockAndUpdate(at,RefinerContent.QUARRY_REFINERY.get().defaultBlockState());plants[i]=(QuarryRefineryEntity)level.getBlockEntity(at);
            var state=quarry(h,plants[i]);var full=NonNullList.withSize(9,ItemStack.EMPTY);for(int j=0;j<9;j++)full.set(j,new ItemStack(Items.DIRT,64));
            ContainerHelper.saveAllItems(state,full,level.registryAccess());plants[i].readModule(state,level.registryAccess());
            player.setItemInHand(InteractionHand.MAIN_HAND,named(kinds.get(i)));FanWorksGameTests.click(player,at,Direction.NORTH,false);
            h.assertTrue(plants[i].getBlockState().getValue(QuarryRefineryBlock.MESH)==kinds.get(i),"new mesh was not mirrored to the visible quarry state");
            RollCrusherGameTests.motor(level,at.west(),Direction.EAST,128);oldPorts[i]=port(level,at,Direction.DOWN);earned.add(new HashMap<>());
            h.assertTrue(port(level,at,Direction.UP).insertItem(0,new ItemStack(Items.COBBLESTONE),false).isEmpty(),"new mesh quarry refused its cobble charge");
        }
        h.onEachTick(()->{if(collecting[0])for(int i=0;i<2;i++)drain(port(level,positions[i],Direction.DOWN),earned.get(i));});
        h.startSequence().thenWaitUntil(()->{for(var be:plants)h.assertTrue(!paid(h,quarry(h,be)).isEmpty(),"waiting for actual obstructed mesh payout");})
        .thenExecute(()->{for(var at:positions)level.setBlockAndUpdate(at.west(),Blocks.AIR.defaultBlockState());})
        .thenIdle(5).thenExecute(()->{
            for(int i=0;i<2;i++){
                var state=quarry(h,plants[i]);saved.add(state);expected.add(paid(h,state));
                for(var mineral:List.of("quartz_chips","tin_fines","luminous_grit","lapis_concentrate","gold_fines"))h.assertTrue(expected.get(i).getOrDefault(item(mineral),0)>=1,"new screen omitted "+mineral);
                if(i==1)h.assertTrue(expected.get(i).getOrDefault(Items.AMETHYST_SHARD,0)>=1,"diamond screen omitted its guaranteed amethyst");
                var kit=new ItemStack(RefinerContent.QUARRY_REFINERY.get());kit.applyComponents(plants[i].collectComponents());
                level.setBlockAndUpdate(positions[i],Blocks.AIR.defaultBlockState());level.setBlockAndUpdate(positions[i],RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
                plants[i]=(QuarryRefineryEntity)level.getBlockEntity(positions[i]);plants[i].applyComponentsFromItemStack(kit);
                h.assertTrue(oldPorts[i].getSlots()==0&&quarry(h,plants[i]).equals(state)&&ItemStack.matches(plants[i].installedMesh(),named(kinds.get(i))),"packing rerolled paid cargo or lost a fitted screen");
                var dirt=new HashMap<Item,Integer>();drain(port(level,positions[i],Direction.DOWN),dirt);
                h.assertTrue(dirt.equals(Map.of(Items.DIRT,576)),"screen replaced obstructing output stock");
                RollCrusherGameTests.motor(level,positions[i].west(),Direction.EAST,128);
            }
            collecting[0]=true;
        }).thenWaitUntil(()->{for(int i=0;i<2;i++)h.assertTrue(earned.get(i).equals(expected.get(i)),"waiting for every paid screen product: "+earned.get(i)+" / "+expected.get(i));})
        .thenIdle(25).thenExecute(()->{for(int i=0;i<2;i++)h.assertTrue(earned.get(i).equals(expected.get(i))&&paid(h,quarry(h,plants[i])).isEmpty(),"new screen replayed a paid charge");}).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=90)
    public static void sixteenLoadedResultsSurviveTheNineSlotQuarryOutletAndReload(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(3,4,3));level.setBlockAndUpdate(at,RefinerContent.QUARRY_REFINERY.get().defaultBlockState());
        var be=(QuarryRefineryEntity)level.getBlockEntity(at);
        var minerals=List.of(Items.STONE,Items.ANDESITE,Items.GRANITE,Items.DIORITE,Items.FLINT,Items.CLAY_BALL,Items.QUARTZ,Items.AMETHYST_SHARD,
                Items.IRON_NUGGET,Items.COPPER_INGOT,Items.GOLD_NUGGET,Items.REDSTONE,Items.GLOWSTONE_DUST,Items.LAPIS_LAZULI,Items.COAL,Items.CHARCOAL);
        var json=new JsonObject();json.addProperty("input","minecraft:gravel");json.addProperty("mesh","coppermine:diamond_mesh");var rows=new JsonArray();
        for(var mineral:minerals){var row=new JsonObject();row.addProperty("item",BuiltInRegistries.ITEM.getKey(mineral).toString());rows.add(row);}json.add("results",rows);
        var loaded=new SiftingRecipe.Serializer().codec().codec().parse(RegistryOps.create(JsonOps.INSTANCE,level.registryAccess()),json).getOrThrow();
        h.assertTrue(loaded.results().size()==16,"valid inherited result list did not load");
        var state=quarry(h,be);var stage=new CompoundTag();var products=new ListTag();var expected=new HashMap<Item,Integer>();
        for(var stack:loaded.roll(level.random)){var product=new CompoundTag();product.put("Stack",stack.save(level.registryAccess()));products.add(product);add(expected,stack);}
        stage.put("Products",products);state.put("Stage2",stage);be.readModule(state,level.registryAccess());
        be.readModule(quarry(h,be),level.registryAccess());h.assertTrue(paid(h,quarry(h,be)).equals(expected),"persisted maximum result list was truncated");
        var found=new HashMap<Item,Integer>();h.onEachTick(()->drain(port(level,at,Direction.DOWN),found));
        h.startSequence().thenWaitUntil(()->h.assertTrue(found.equals(expected),"nine-slot outlet has not drained all sixteen result kinds: "+found.size()))
                .thenIdle(10).thenExecute(()->h.assertTrue(found.equals(expected)&&paid(h,quarry(h,be)).isEmpty(),"draining expanded results duplicated or stranded cargo")).thenSucceed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void newMeshesFitPortableRefineriesAndKeepTheirNamesOnReopen(GameTestHelper h){
        var player=actor(h.getLevel());var belt=new ItemStack(BeltContent.BELT.get());BeltContent.identify(belt);player.setItemInHand(InteractionHand.OFF_HAND,belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt,new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),player)==1,"portable refinery fixture failed");
        var companion=CompanionContent.TYPE.get().create(h.getLevel());h.assertTrue(companion!=null,"companion fixture missing");var workshop=companion.workshop();
        h.assertTrue(workshop.fit(new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()),false)==1,"companion refinery fixture failed");
        for(var kind:List.of(RefineryMesh.GOLD,RefineryMesh.DIAMOND,RefineryMesh.NETHERITE)){
            h.assertTrue(BeltWorkshop.fitting(named(kind))&&CompanionWorkshop.fitting(named(kind)),"new tier was not admitted as a portable fitting");
            h.assertTrue(BeltWorkshop.fit(belt,named(kind),player)==1&&workshop.fit(named(kind),false)==1,"portable bay rejected "+kind);
            h.assertTrue(BeltWorkshop.fit(belt,named(kind),player)==0&&workshop.fit(named(kind),false)==0,"duplicate fitting spent another mesh");
        }
        var copy=belt.copy();BeltWorkshop.forget(player);player.setItemInHand(InteractionHand.OFF_HAND,copy);var reopened=BeltWorkshop.live(player,copy);
        workshop.load(workshop.save());
        for(var kind:List.of(RefineryMesh.GOLD,RefineryMesh.DIAMOND,RefineryMesh.NETHERITE)){
            h.assertTrue(ItemStack.matches(reopened.refinery().meshes.getStackInSlot(kind.ordinal()-1),named(kind)),"belt reopen lost named "+kind);
            h.assertTrue(ItemStack.matches(workshop.refinery().meshes.getStackInSlot(kind.ordinal()-1),named(kind)),"companion reopen lost named "+kind);
        }
        h.assertTrue(reopened.refinery().activeMesh()==RefineryMesh.NETHERITE&&workshop.refinery().activeMesh()==RefineryMesh.NETHERITE,"portable refinery selected an older screen");
        BeltWorkshop.forget(player);h.succeed();
    }
}
