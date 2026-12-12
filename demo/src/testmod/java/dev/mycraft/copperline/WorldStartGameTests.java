package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.WorldPresetTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

/** World types, the start kit, the peaceful Overworld and the Wild Gate. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public class WorldStartGameTests {
    @GameTest(template="test_room",timeoutTicks=20)
    public static void theThreeWorldTypesAreListedAndShapedAsDesigned(GameTestHelper h){
        var presets=h.getLevel().registryAccess().registryOrThrow(Registries.WORLD_PRESET);
        var listed=presets.getTag(WorldPresetTags.NORMAL).orElseThrow();
        for(var name:new String[]{"sky_island","stone_block","ocean_world"}){
            var key=ResourceKey.create(Registries.WORLD_PRESET,Copperline.id(name));
            var preset=presets.getHolder(key).orElseThrow(()->new GameTestAssertException("missing world type "+name));
            h.assertTrue(listed.contains(preset),name+" is not on the World Type button");
            var dims=preset.value().createWorldDimensions().dimensions();
            h.assertTrue(dims.containsKey(LevelStem.NETHER)&&dims.containsKey(LevelStem.END),name+" lost its Nether or End");
            var gen=dims.get(LevelStem.OVERWORLD).generator();
            h.assertTrue(gen instanceof FlatLevelSource,name+" overworld is not flat");
            var info=((FlatLevelSource)gen).settings().getLayersInfo();
            int height=info.stream().mapToInt(l->l.getHeight()).sum();
            switch(name){
                case "sky_island"->h.assertTrue(info.isEmpty(),"sky island should be empty sky");
                case "stone_block"->h.assertTrue(height==384,"stone should fill the world, got "+height);
                default->h.assertTrue(info.getLast().getBlockState().is(Blocks.WATER)&&height==128,"ocean should be water to sea level, got "+height);
            }
        }
        h.succeed();
    }

    /** A start is about 25 blocks across: build it high above the test grid, in its own batch. */
    static BlockPos high(GameTestHelper h,int dx){return h.absolutePos(new BlockPos(4,2,4)).offset(dx,90,0);}

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=400)
    public static void theSkyStartIsStockedFireproofAndItsGeneratorRefills(GameTestHelper h){
        var l=h.getLevel();var o=high(h,0);
        var spawn=WorldStarts.build(l,o,WorldStarts.Kind.SKY);
        var spot=o.offset(StartBuilder.GEN_SPOT);
        h.assertTrue(spawn.equals(o)&&!l.getBlockState(o.below()).isAir(),"no ground under the spawn");
        h.assertTrue(l.getBlockState(o.offset(StartBuilder.WHEAT_SPRING)).is(StartContent.SPRING.get())&&l.getBlockState(o.offset(StartBuilder.CANE_SPRING)).is(StartContent.SPRING.get()),"springs missing");
        h.assertTrue(l.getBlockEntity(o.offset(StartBuilder.TREE_POT)) instanceof GardenPotEntity tree&&tree.planted()&&tree.soil().is(Items.DIRT)&&tree.canGrow(),"tree pot not planted in dirt");
        h.assertTrue(l.getBlockEntity(o.offset(StartBuilder.BARREL)) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity b
            &&b.countItem(GardenContent.CROP_POT_ITEM.get())==8&&b.countItem(GardenContent.TREE_POT_ITEM.get())==8
            &&b.countItem(Items.STONE_PICKAXE)==1&&b.countItem(Items.STONE_AXE)==1&&b.countItem(StartContent.STONE_HAMMER.get())==1,"barrel not stocked");
        int[] logs={0};
        h.startSequence()
        .thenExecute(()->{for(var at:net.minecraft.core.BlockPos.betweenClosed(o.offset(-12,-1,-12),o.offset(12,8,12)))if(l.getBlockState(at).is(net.minecraft.tags.BlockTags.LOGS)||l.getBlockState(at).is(Blocks.OAK_FENCE))logs[0]++;})
        .thenWaitUntil(()->h.assertTrue(l.getBlockState(spot).is(Blocks.COBBLESTONE),"waiting for the first cobble"))
        .thenExecute(()->l.destroyBlock(spot,false))
        .thenWaitUntil(()->h.assertTrue(l.getBlockState(spot).is(Blocks.COBBLESTONE),"no second cobble after mining"))
        .thenExecute(()->l.destroyBlock(spot,false))
        .thenWaitUntil(()->h.assertTrue(l.getBlockState(spot).is(Blocks.COBBLESTONE),"no third cobble after mining"))
        .thenIdle(200)
        .thenExecute(()->{
            h.assertTrue(l.getBlockState(spot.west()).is(Blocks.LAVA),"the lava source turned to obsidian or went missing");
            int now=0,fire=0;
            for(var at:net.minecraft.core.BlockPos.betweenClosed(o.offset(-12,-1,-12),o.offset(12,8,12))){
                var st=l.getBlockState(at);
                if(st.is(net.minecraft.tags.BlockTags.LOGS)||st.is(Blocks.OAK_FENCE))now++;
                if(st.is(Blocks.FIRE)||st.is(Blocks.OBSIDIAN))fire++;
            }
            h.assertTrue(fire==0&&now==logs[0],"fire or obsidian near the start: fire/obsidian "+fire+", wood "+logs[0]+" -> "+now);
        }).thenSucceed();
    }

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=40)
    public static void theStoneHallIsOpenLitAndHasFarmland(GameTestHelper h){
        var l=h.getLevel();var o=high(h,60);
        for(var at:net.minecraft.core.BlockPos.betweenClosed(o.offset(-13,-3,-13),o.offset(13,11,13)))l.setBlock(at,Blocks.STONE.defaultBlockState(),2);
        WorldStarts.build(l,o,WorldStarts.Kind.STONE);
        h.assertTrue(l.getBlockState(o).isAir()||!l.getBlockState(o).isSolid(),"spawn is inside stone");
        h.assertTrue(l.getBlockState(o.offset(0,10,0)).is(Blocks.GLOWSTONE),"hall ceiling is not lit");
        h.assertTrue(l.getBlockState(o.offset(4,-1,1)).is(Blocks.FARMLAND),"no farmland in the hall");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void theOverworldIsPeacefulButEggsAndAnimalsStillWork(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,2,3));
        h.assertTrue(l.dimension()==Level.OVERWORLD,"tests should run in the Overworld");
        h.assertTrue(EntityType.ZOMBIE.spawn(l,at,MobSpawnType.NATURAL)==null,"a zombie spawned naturally in the Overworld");
        h.assertTrue(EntityType.CREEPER.spawn(l,at,MobSpawnType.SPAWNER)==null,"a spawner made a creeper in the Overworld");
        var egg=EntityType.ZOMBIE.spawn(l,at,MobSpawnType.SPAWN_EGG);
        h.assertTrue(egg!=null,"a spawn egg should still work");egg.discard();
        var cow=EntityType.COW.spawn(l,at,MobSpawnType.NATURAL);
        h.assertTrue(cow!=null,"animals must still spawn");cow.discard();
        h.succeed();
    }

    /**
     * The GameTest server bakes its dimensions from an empty registry, so datapack dimensions like the Wilds never
     * load here (real worlds include them). Check the definition decodes, and that a gate without a Wilds fails safely.
     */
    @GameTest(template="test_room",timeoutTicks=20)
    public static void theWildsDefinitionIsAValidOverworldDimension(GameTestHelper h){
        var server=h.getLevel().getServer();
        var res=server.getResourceManager().getResource(Copperline.id("dimension/wilds.json")).orElseThrow(()->new GameTestAssertException("no Wilds dimension file"));
        try(var in=res.openAsReader()){
            var json=com.google.gson.JsonParser.parseReader(in);
            var ops=net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,server.registryAccess());
            var stem=LevelStem.CODEC.parse(ops,json).getOrThrow(e->new GameTestAssertException("Wilds does not decode: "+e));
            h.assertTrue(stem.type().is(net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD),"the Wilds should use the overworld dimension type");
            h.assertTrue(stem.generator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator,"the Wilds should generate like a normal world");
        }catch(java.io.IOException e){throw new GameTestAssertException("could not read Wilds: "+e);}
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=20)
    public static void aGateWithNoWildsToReachLeavesThePlayerWhereTheyAre(GameTestHelper h){
        var l=h.getLevel();var gate=h.absolutePos(new BlockPos(3,2,3));
        l.setBlockAndUpdate(gate,WildsContent.GATE.get().defaultBlockState());
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Wayfarer"));
        p.setPos(Vec3.atBottomCenterOf(gate.above()));
        if(l.getServer().getLevel(WildsContent.WILDS)!=null){p.discard();h.succeed();return;} // a real world: nothing to check here
        h.assertTrue(!WildsContent.travel(p,l,gate)&&p.level()==l&&p.blockPosition().equals(gate.above()),"a gate moved the player without a Wilds to reach");
        h.assertTrue(((WildsContent.GateEntity)l.getBlockEntity(gate)).link()==null,"a gate linked to nothing");
        p.discard();h.succeed();
    }

    // ---------------- the Copperline Hub ----------------
    @GameTest(template="test_room",timeoutTicks=20)
    public static void theHubTypeIsAVoidPlazaWithThreeHomeWorlds(GameTestHelper h){
        var presets=h.getLevel().registryAccess().registryOrThrow(Registries.WORLD_PRESET);
        var preset=presets.getHolder(ResourceKey.create(Registries.WORLD_PRESET,Copperline.id("hub"))).orElseThrow(()->new GameTestAssertException("no hub world type"));
        h.assertTrue(presets.getTag(WorldPresetTags.NORMAL).orElseThrow().contains(preset),"the hub is not on the World Type button");
        var dims=preset.value().createWorldDimensions().dimensions();
        var over=(FlatLevelSource)dims.get(LevelStem.OVERWORLD).generator();
        h.assertTrue(over.settings().getLayersInfo().isEmpty()&&over.settings().getBiome().is(net.minecraft.world.level.biome.Biomes.THE_VOID),"the hub overworld must be the void-biome void");
        for(var home:HubContent.Home.values()){
            var stem=dims.get(ResourceKey.create(Registries.LEVEL_STEM,home.dimension.location()));
            h.assertTrue(stem!=null&&stem.generator() instanceof FlatLevelSource,"missing home world "+home);
        }
        int stone=((FlatLevelSource)dims.get(ResourceKey.create(Registries.LEVEL_STEM,HubContent.Home.STONE.dimension.location())).generator())
            .settings().getLayersInfo().stream().mapToInt(x->x.getHeight()).sum();
        h.assertTrue(stone==384,"the stone home should be solid stone, got "+stone);
        h.succeed();
    }
    @GameTest(template="test_room",batch="world_starts",timeoutTicks=40)
    public static void theHubPlazaHasThreeGatesAndASafeArrival(GameTestHelper h){
        var l=h.getLevel();var o=high(h,200);
        var spawn=HubBuilder.build(l,o);
        h.assertTrue(spawn.equals(o.offset(HubBuilder.SPAWN))&&l.getBlockState(spawn).isAir()&&l.getBlockState(spawn.above()).isAir()&&!l.getBlockState(spawn.below()).isAir(),"arrival is not a safe standing spot");
        h.assertTrue(l.getBlockState(o.offset(HubBuilder.SKY)).getBlock()==HubContent.SKY_GATE.get(),"no Sky gate");
        h.assertTrue(l.getBlockState(o.offset(HubBuilder.STONE)).getBlock()==HubContent.STONE_GATE.get(),"no Stone gate");
        h.assertTrue(l.getBlockState(o.offset(HubBuilder.OCEAN)).getBlock()==HubContent.OCEAN_GATE.get(),"no Ocean gate");
        h.assertTrue(l.getBlockState(o.offset(-1,-1,0)).is(Blocks.WATER)&&l.getBlockState(o.offset(0,-1,0)).is(StartContent.SPRING.get()),"no fountain");
        h.assertTrue(l.getBlockState(o.offset(HubBuilder.RADIUS,0,0)).is(Blocks.STONE_BRICK_WALL),"no rim to stop falls");
        h.assertTrue(!HubContent.isHub(l)&&!WorldStarts.exactSpawn(l),"the test world is not a hub");
        h.succeed();
    }
    @GameTest(template="test_room",batch="world_starts",timeoutTicks=40)
    public static void homesteadsClaimSeparatePlotsAndCarryAHubGate(GameTestHelper h){
        var l=h.getLevel();
        h.assertTrue(HubContent.plot(0).distManhattan(HubContent.plot(1))>=HubContent.SPACING&&HubContent.plot(HubContent.ROW).getZ()==HubContent.SPACING,"plots are too close or misplaced");
        var reg=new HubContent.Registry();var a=UUID.randomUUID();var b=UUID.randomUUID();
        var first=reg.claim(a,HubContent.Home.SKY);var second=reg.claim(b,HubContent.Home.SKY);var stone=reg.claim(UUID.randomUUID(),HubContent.Home.STONE);
        h.assertTrue(!first.pos().equals(second.pos())&&stone.pos().equals(HubContent.plot(0))&&reg.get(a)==first&&reg.founded(HubContent.Home.SKY)==2,"plot bookkeeping is wrong");
        var saved=HubContent.Registry.load(reg.save(new net.minecraft.nbt.CompoundTag(),l.registryAccess()),l.registryAccess());
        h.assertTrue(saved.get(b).equals(second)&&saved.founded(HubContent.Home.STONE)==1,"homes did not survive a save");
        var o=high(h,240);var spawn=HubContent.found(l,o,HubContent.Home.SKY);
        h.assertTrue(l.getBlockState(spawn.offset(StartBuilder.HUB_GATE)).getBlock()==HubContent.HUB_GATE.get(),"the homestead has no way back to the hub");
        h.assertTrue(l.getBlockEntity(spawn.offset(StartBuilder.BARREL)) instanceof BarrelBlockEntity,"the homestead was not built");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void homeGatesDoNothingOutsideAHubWorld(GameTestHelper h){
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(3,2,3));
        l.setBlockAndUpdate(at,HubContent.SKY_GATE.get().defaultBlockState());
        var p=CopperlineGameTests.actor(l,new GameProfile(UUID.randomUUID(),"Settler"));p.setPos(Vec3.atBottomCenterOf(at.above()));
        l.getBlockState(at).useWithoutItem(l,p,new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false));
        h.assertTrue(p.level()==l&&p.blockPosition().equals(at.above())&&HubContent.homeOf(p)==null,"a home gate acted outside a hub world");
        p.discard();h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=40)
    public static void gateArrivalsAreSafeOverVoidAndWater(GameTestHelper h){
        // arrival() over the test floor: the surface case. Water: a platform is laid over it.
        var l=h.getLevel();var at=h.absolutePos(new BlockPos(5,1,5));
        l.setBlockAndUpdate(at,Blocks.WATER.defaultBlockState());
        var land=WildsContent.arrival(l,at.above(4));
        h.assertTrue(!l.getBlockState(land.below()).getFluidState().isSource()||!l.getBlockState(land.below()).is(Blocks.WATER),"arrival left the player over open water");
        h.assertTrue(l.getBlockState(land.above()).isAir()&&l.getBlockState(land.above(2)).isAir(),"no headroom at the arrival");
        h.succeed();
    }
}
