package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.WorldPresetTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.presets.WorldPreset;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.*;

/** World types, the start kit, the peaceful Overworld and the Wild Gate. */
@GameTestHolder("coppermine")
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

    /** Base position above the test grid for the shared world_starts batch. */
    static BlockPos high(GameTestHelper h,int dx){return h.absolutePos(new BlockPos(4,2,4)).offset(dx,90,0);}

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=400)
    public static void theSkyStartIsStockedFireproofAndReadyToMine(GameTestHelper h){
        // Four 13-block columns almost cancel Stone Start's +60 X offset. Keep Sky above its 31-wide fill.
        var l=h.getLevel();var o=high(h,0).above(64);
        var spawn=WorldStarts.build(l,o,WorldStarts.Kind.SKY);
        var spot=o.offset(StartBuilder.GEN_SPOT);
        var forgeTrace=new SkyForgeTrace(l,spot,h.getTick());
        h.onEachTick(()->forgeTrace.observe(h.getTick(),false));
        h.assertTrue(spawn.equals(o)&&!l.getBlockState(o.below()).isAir(),"no ground under the spawn");
        h.assertTrue(l.getBlockState(o.offset(StartBuilder.WHEAT_SPRING)).is(StartContent.SPRING.get())&&l.getBlockState(o.offset(StartBuilder.CANE_SPRING)).is(StartContent.SPRING.get()),"springs missing");
        h.assertTrue(l.getBlockEntity(o.offset(StartBuilder.BARREL)) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity b
            &&b.countItem(GardenContent.CROP_POT_ITEM.get())==0&&b.countItem(GardenContent.TREE_POT_ITEM.get())==0&&b.countItem(Items.OAK_SAPLING)==6
            &&b.countItem(Items.STONE_PICKAXE)==1&&b.countItem(Items.STONE_AXE)==1&&b.countItem(StartContent.STONE_HAMMER.get())==1,"barrel not stocked");
        var originalWood=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.Block>();
        h.startSequence()
        .thenExecute(()->{
            for(var at:BlockPos.betweenClosed(o.offset(-12,-1,-12),o.offset(12,8,12))){
                var state=l.getBlockState(at);
                if(state.is(net.minecraft.tags.BlockTags.LOGS))originalWood.put(at.immutable(),state.getBlock());
            }
        })
        .thenIdle(200)
        .thenExecute(()->{
            var beforeAssertion=forgeTrace.observe(h.getTick(),true);
            var actual=l.getBlockState(spot);
            boolean persisted=actual.is(StartContent.COBBLEFORGE.get());
            h.assertTrue(persisted,persisted?"the Cobbleforge did not persist":
                "the Cobbleforge did not persist: origin="+o+", spot="+spot+", relative="+spot.subtract(o)
                +", chunk="+forgeTrace.chunk+", initial="+forgeTrace.initial
                +", firstUnavailable="+forgeTrace.firstUnavailable+", firstDifferent="+forgeTrace.firstDifferent
                +", beforeAssertion="+beforeAssertion+", actual="+actual);
            int fire=0;
            for(var at:net.minecraft.core.BlockPos.betweenClosed(o.offset(-12,-1,-12),o.offset(12,8,12))){
                var st=l.getBlockState(at);
                if(st.is(Blocks.FIRE)||st.is(Blocks.OBSIDIAN))fire++;
            }
            h.assertTrue(fire==0,"fire or obsidian near the start: "+fire);
            // Growth may add new wood during the observation; every original log must still survive.
            originalWood.forEach((pos,block)->h.assertTrue(l.getBlockState(pos).is(block),
                "original starter wood was lost at "+pos.subtract(o)));
        }).thenSucceed();
    }

    /** #275: observe the existing test's forge without loading a chunk or acquiring a ticket. */
    private static final class SkyForgeTrace {
        private record Observation(long tick,BlockState state,boolean blocksTicking,boolean entitiesLoaded,
                                   boolean entitiesTicking,boolean forced) {}

        private final ServerLevel level;
        private final BlockPos spot;
        private final ChunkPos chunk;
        private final Observation initial;
        private Observation firstUnavailable,firstDifferent;

        private SkyForgeTrace(ServerLevel level,BlockPos spot,long tick){
            this.level=level;this.spot=spot;this.chunk=new ChunkPos(spot);
            initial=observe(tick,true);
        }

        private Observation observe(long tick,boolean snapshot){
            var resident=level.getChunkSource().getChunkNow(chunk.x,chunk.z);
            // A null state means the chunk is unavailable, not that the block is air.
            var state=resident==null?null:resident.getBlockState(spot);
            boolean unavailable=state==null&&firstUnavailable==null;
            boolean different=state!=null&&!state.is(StartContent.COBBLEFORGE.get())&&firstDifferent==null;
            if(!snapshot&&!unavailable&&!different)return null;
            var observation=new Observation(tick,state,level.getChunkSource().isPositionTicking(chunk.toLong()),
                level.areEntitiesLoaded(chunk.toLong()),level.isPositionEntityTicking(spot),
                level.getForcedChunks().contains(chunk.toLong()));
            if(unavailable)firstUnavailable=observation;
            if(different)firstDifferent=observation;
            return observation;
        }
    }

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=80)
    public static void theStoneStartIsACompactConnectedCaveWithAnEarlyKit(GameTestHelper h){
        // Keep the entire fill at grid Y +40..+62, below Dungeon Hold and the hub homestead.
        var l=h.getLevel();var o=high(h,60).below(48);
        fillStone(l,o);
        var spawn=WorldStarts.build(l,o,WorldStarts.Kind.STONE);
        h.assertTrue(spawn.equals(o)&&standingRoom(l,o),"stone spawn has no safe floor and headroom");

        // Measure the carved ground-level footprint, not a particular decorative outline.
        int open=0,rockFloor=0,minX=16,maxX=-16,minZ=16,maxZ=-16;
        Set<Integer> ceilings=new HashSet<>();
        for(int x=-15;x<=15;x++)for(int z=-15;z<=15;z++){
            boolean carved=false;
            for(int y=0;y<=3;y++)if(l.getBlockState(o.offset(x,y,z)).isAir())carved=true;
            if(!carved)continue;
            open++;minX=Math.min(minX,x);maxX=Math.max(maxX,x);minZ=Math.min(minZ,z);maxZ=Math.max(maxZ,z);
            if(caveRock(l.getBlockState(o.offset(x,-1,z))))rockFloor++;
            for(int y=4;y<=18;y++)if(caveRock(l.getBlockState(o.offset(x,y,z)))){ceilings.add(y);break;}
        }
        int bounds=(maxX-minX+1)*(maxZ-minZ+1);
        h.assertTrue(open>0&&open<450,"stone start still has a large hall footprint: "+open+" columns (old floor: 529)");
        h.assertTrue(open<=bounds-12,"carved footprint is still a rectangle: "+open+" of "+bounds+" columns");
        h.assertTrue(rockFloor>open/2,"most of the cave floor should be stone: "+rockFloor+" of "+open);
        h.assertTrue(ceilings.size()>=3&&ceilings.stream().mapToInt(Integer::intValue).max().orElse(0)
            -ceilings.stream().mapToInt(Integer::intValue).min().orElse(0)>=3,"cave roof lacks height variation: "+ceilings);

        int soil=0;
        for(var at:BlockPos.betweenClosed(o.offset(-15,-3,-15),o.offset(15,18,15))){
            var state=l.getBlockState(at);
            if(state.is(BlockTags.DIRT)||state.is(Blocks.FARMLAND))soil++;
            h.assertTrue(!(state.getBlock() instanceof GardenPotBlock)
                &&(!(state.getBlock() instanceof ProjectTableBlock)||at.equals(o.offset(-1,0,6)))
                &&!(state.getBlock() instanceof AdvancedRefineryBlock)&&!(state.getBlock() instanceof QuarryRefineryBlock),
                "the start gives away a pot or advanced workstation at "+at.subtract(o));
        }
        h.assertTrue(soil>0&&soil<160,"fertile soil should be a limited starting resource, got "+soil+" blocks");
        h.assertTrue(l.getBlockState(o.offset(4,-1,1)).is(Blocks.FARMLAND),"the shared wheat field is missing");
        h.assertTrue(l.getBlockState(o.offset(StartBuilder.WHEAT_SPRING)).is(StartContent.SPRING.get())
            &&l.getBlockState(o.offset(StartBuilder.CANE_SPRING)).is(StartContent.SPRING.get()),"stone start lost a Spring");
        h.assertTrue(l.getBlockState(o.offset(-1,0,6)).is(ProjectTableContent.BLOCK.get())
            &&l.getBlockState(o.offset(0,0,6)).is(Blocks.FURNACE),"the shared Project Table or furnace is missing");
        var reachable=walkableFrom(l,o);
        for(var target:new BlockPos[]{StartBuilder.BARREL,StartBuilder.GEN_SPOT,StartBuilder.WHEAT_SPRING,
                StartBuilder.CANE_SPRING,StartBuilder.HUB_GATE,new BlockPos(-1,0,6),new BlockPos(0,0,6),
                new BlockPos(4,0,1),new BlockPos(7,0,7)})
            h.assertTrue(canReach(l,reachable,o.offset(target)),"no clear walking/interacting route from spawn to "+target);
        h.assertTrue(standingRoom(l,o.offset(StartBuilder.HUB_GATE)),"the shared Hub Gate position is obstructed");

        h.assertTrue(l.getBlockEntity(o.offset(StartBuilder.BARREL)) instanceof BarrelBlockEntity,"stone starter barrel is missing");
        var barrel=(BarrelBlockEntity)l.getBlockEntity(o.offset(StartBuilder.BARREL));
        h.assertTrue(barrel.countItem(CompanionContent.COMPANION.get())==1
            &&barrel.countItem(ToolmakingContent.OMNI_TOOL.get())==1,"starter companion or Omni-Tool is missing");
        h.assertTrue(barrel.countItem(Items.STONE_AXE)==1&&barrel.countItem(Items.STONE_PICKAXE)==1
            &&barrel.countItem(StartContent.STONE_HAMMER.get())==1&&barrel.countItem(Items.STONE_SHOVEL)==1
            &&barrel.countItem(Items.STONE_HOE)==1,"starter hand tools are missing");
        h.assertTrue(barrel.countItem(Items.OAK_SAPLING)==6&&barrel.countItem(Items.BIRCH_SAPLING)==3
            &&barrel.countItem(Items.SPRUCE_SAPLING)==3&&barrel.countItem(Items.WHEAT_SEEDS)==8
            &&barrel.countItem(ExpeditionContent.SEEDS.get())==2,"renewable seeds and saplings were removed");
        h.assertTrue(barrel.countItem(Items.BONE_MEAL)==8&&barrel.countItem(Items.DIRT)==8
            &&barrel.countItem(Items.SAND)==4&&barrel.countItem(Items.BREAD)==12,"stone starter supplies are out of balance");
        h.assertTrue(barrel.countItem(Items.TORCH)==16&&barrel.countItem(Items.BUCKET)==1
            &&barrel.countItem(StartContent.SPRING_ITEM.get())==1,"core lighting and water supplies are missing");
        h.assertTrue(barrel.countItem(GardenContent.CROP_POT_ITEM.get())==0&&barrel.countItem(GardenContent.TREE_POT_ITEM.get())==0,
            "pots must be earned after firing clay");
        for(int slot=0;slot<barrel.getContainerSize();slot++)
            h.assertTrue(!barrel.getItem(slot).is(ItemTags.LOGS),"starter logs bypass the first tree harvest");
        h.succeed();
    }

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=600)
    public static void theStoneGroveAndFieldStayLitAndOakCanBeReplanted(GameTestHelper h){
        // Isolate fluid/entity loading from the earlier mobile fixtures' chunk-unload boundary.
        var l=h.getLevel();var o=high(h,2048);var stump=o.offset(7,0,7);
        var chunks=forceStoneTestChunks(h,o);
        h.startSequence().thenWaitUntil(()->{
            // Scheduled ticks require both gates; a loaded block chunk alone does not mean its entity IO is ready.
            for(var chunk:chunks){
                boolean entities=l.areEntitiesLoaded(chunk.toLong()),ticking=l.getChunkSource().isPositionTicking(chunk.toLong());
                h.assertTrue(entities&&ticking,"waiting for cave chunk "+chunk+": entitiesLoaded="+entities+", ticking="+ticking);
            }
        }).thenExecute(()->{
            fillStone(l,o);
            WorldStarts.build(l,o,WorldStarts.Kind.STONE);
            h.assertTrue(l.getBlockState(stump).is(Blocks.OAK_LOG)&&l.getBlockState(stump.above(2)).is(Blocks.OAK_LOG)
                &&!MiningSkill.isPlaced(l,stump),"the first oak is missing or cannot earn natural-harvest progress");
            clearOak(l,o);
            l.setBlockAndUpdate(stump,Blocks.OAK_SAPLING.defaultBlockState());
        }).thenIdle(50).thenWaitUntil(()->{
            h.assertTrue(l.getBrightness(LightLayer.BLOCK,stump)>=9&&l.getBrightness(LightLayer.BLOCK,stump.above())>=9,
                "grove needs permanent growth light after its oak is felled");
            int fields=0;
            for(var at:BlockPos.betweenClosed(o.offset(-15,-1,-15),o.offset(15,-1,15))){
                if(!l.getBlockState(at).is(Blocks.FARMLAND))continue;
                fields++;
                h.assertTrue(l.getBrightness(LightLayer.BLOCK,at.above())>=9&&l.getBrightness(LightLayer.BLOCK,at.above(2))>=9,
                    "wheat has insufficient cave light at "+at.subtract(o));
            }
            h.assertTrue(fields>=16,"the manual wheat patch disappeared: "+fields+" farmland blocks");
        }).thenWaitUntil(()->{
            // Wait for real fluid ticks before checking containment; an unflowed source must not pass.
            h.assertTrue(l.getFluidState(o.offset(-10,1,0)).is(FluidTags.WATER)
                &&l.getFluidState(o.offset(-9,0,0)).is(FluidTags.WATER)
                &&l.getFluidState(o.offset(-9,-1,0)).is(FluidTags.WATER),"the spring cascade never reached its drop and basin: source "
                    +waterState(l,o.offset(-10,1,0))+", outlet "+waterState(l,o.offset(-9,1,0))
                    +", drop "+waterState(l,o.offset(-9,0,0))+", basin "+waterState(l,o.offset(-9,-1,0)));
        }).thenExecute(()->{
            for(var at:BlockPos.betweenClosed(o.offset(-15,0,-15),o.offset(15,12,15))){
                if(!l.getFluidState(at).is(FluidTags.WATER))continue;
                var relative=at.subtract(o);int x=relative.getX(),y=relative.getY(),z=relative.getZ();
                boolean cascade=z==0&&((y==0&&x==-9)||(y==1&&(x==-10||x==-9)));
                h.assertTrue(cascade,"water escaped above the cave floor at "+relative);
            }
            // Exercise the vanilla sapling growth path with several seeds. Only natural oak is cleared between
            // harvests: stone, decorations and lamps stay in place, so a cramped grove cannot pass this test.
            var sapling=(SaplingBlock)Blocks.OAK_SAPLING;
            for(int cycle=0;cycle<3;cycle++){
                if(cycle>0){clearOak(l,o);l.setBlockAndUpdate(stump,Blocks.OAK_SAPLING.defaultBlockState());}
                var random=RandomSource.create(7341L+cycle);
                for(int attempt=0;attempt<16&&l.getBlockState(stump).is(Blocks.OAK_SAPLING);attempt++)
                    sapling.performBonemeal(l,random,stump,l.getBlockState(stump));
                h.assertTrue(l.getBlockState(stump).is(Blocks.OAK_LOG)&&l.getBlockState(stump.above(2)).is(Blocks.OAK_LOG)
                    &&!MiningSkill.isPlaced(l,stump),"vanilla oak could not regrow in the original pocket, cycle "+(cycle+1));
            }
        }).thenSucceed();
    }

    /** The remote cave is outside the template's forced chunks; fluid ticks need its own bounded tickets. */
    private static Set<ChunkPos> forceStoneTestChunks(GameTestHelper h,BlockPos o){
        var l=h.getLevel();Set<ChunkPos> owned=new HashSet<>(),covered=new HashSet<>();
        h.testInfo.addListener(new GameTestListener(){
            private void release(){for(var chunk:owned)TestChunkHolds.release(l,chunk.x,chunk.z);owned.clear();}
            @Override public void testStructureLoaded(GameTestInfo info){}
            @Override public void testPassed(GameTestInfo info,GameTestRunner runner){release();}
            @Override public void testFailed(GameTestInfo info,GameTestRunner runner){release();}
            @Override public void testAddedForRerun(GameTestInfo previous,GameTestInfo next,GameTestRunner runner){release();}
        });
        var min=new ChunkPos(o.offset(-15,0,-15));var max=new ChunkPos(o.offset(15,0,15));
        for(int x=min.x;x<=max.x;x++)for(int z=min.z;z<=max.z;z++){
            // Preserve any tickets that were already owned by the test framework or another fixture.
            var chunk=new ChunkPos(x,z);covered.add(chunk);
            if(owned.add(chunk))TestChunkHolds.hold(l,x,z);
            l.getChunk(x,z);
        }
        return covered;
    }
    private static String waterState(ServerLevel l,BlockPos at){
        return l.getBlockState(at)+" / "+l.getFluidState(at)
            +" / ticking="+l.getChunkSource().isPositionTicking(new ChunkPos(at).toLong())
            +" / entitiesLoaded="+l.areEntitiesLoaded(new ChunkPos(at).toLong())
            +" / entityTicking="+l.isPositionEntityTicking(at)
            +" / scheduledWater="+(l.getFluidTicks().hasScheduledTick(at,Fluids.WATER)
                ||l.getFluidTicks().hasScheduledTick(at,Fluids.FLOWING_WATER));
    }
    /** Enclose the build as real Stone Block terrain would; open test-world sky must not supply growth light. */
    private static void fillStone(ServerLevel l,BlockPos o){
        for(var at:BlockPos.betweenClosed(o.offset(-15,-4,-15),o.offset(15,18,15)))
            l.setBlock(at,Blocks.STONE.defaultBlockState(),Block.UPDATE_CLIENTS);
    }
    private static boolean caveRock(BlockState state){
        return state.is(BlockTags.BASE_STONE_OVERWORLD)||state.is(Blocks.COBBLESTONE)||state.is(Blocks.STONE_BRICKS)
            ||state.is(Blocks.POLISHED_ANDESITE)||state.is(Blocks.CALCITE)||state.is(Blocks.SMOOTH_BASALT);
    }
    private static boolean standingRoom(ServerLevel l,BlockPos feet){
        var standing=standingOn(l,feet.below());
        return standing!=null&&Math.abs(standing.y-feet.getY())<1.0e-6;
    }
    /** Standing positions use collision-shape tops, so farmland, slabs and stairs retain their actual heights. */
    private static Vec3 standingOn(ServerLevel l,BlockPos floorPos){
        var floor=l.getBlockState(floorPos);
        if(!floor.getFluidState().isEmpty())return null;
        double top=Double.NEGATIVE_INFINITY;
        for(var box:floor.getCollisionShape(l,floorPos).toAabbs())
            if(box.maxX>.2&&box.minX<.8&&box.maxZ>.2&&box.minZ<.8)top=Math.max(top,box.maxY);
        if(!Double.isFinite(top))return null;
        var feet=new Vec3(floorPos.getX()+.5,floorPos.getY()+top,floorPos.getZ()+.5);
        return clearBody(l,playerBody(feet))?feet:null;
    }
    private static AABB playerBody(Vec3 feet){
        return new AABB(feet.x-.3,feet.y,feet.z-.3,feet.x+.3,feet.y+1.8,feet.z+.3);
    }
    private static boolean clearBody(ServerLevel l,AABB body){
        return l.noCollision(body)&&l.getBlockStates(body).noneMatch(s->!s.getFluidState().isEmpty()
            ||s.is(Blocks.FIRE)||s.is(Blocks.SOUL_FIRE));
    }
    private static boolean clearStep(ServerLevel l,Vec3 from,Vec3 to){
        // A one-block jump/step must clear the upward, horizontal and downward sweeps, not just its endpoints.
        double raised=Math.max(from.y,to.y);
        var a=playerBody(from);var b=playerBody(to);
        var raisedA=a.move(0,raised-from.y,0);var raisedB=b.move(0,raised-to.y,0);
        return clearBody(l,a.minmax(raisedA))&&clearBody(l,raisedA.minmax(raisedB))&&clearBody(l,raisedB.minmax(b));
    }
    private static Set<Vec3> walkableFrom(ServerLevel l,BlockPos o){
        Set<Vec3> seen=new HashSet<>();var queue=new ArrayDeque<Vec3>();
        var start=Vec3.atBottomCenterOf(o);seen.add(start);queue.add(start);
        while(!queue.isEmpty()){
            var at=queue.removeFirst();
            for(var direction:Direction.Plane.HORIZONTAL){
                int x=(int)Math.floor(at.x)+direction.getStepX(),z=(int)Math.floor(at.z)+direction.getStepZ();
                if(Math.abs(x-o.getX())>15||Math.abs(z-o.getZ())>15)continue;
                for(int floorY=(int)Math.floor(at.y)-2;floorY<=(int)Math.floor(at.y)+1;floorY++){
                    var next=standingOn(l,new BlockPos(x,floorY,z));
                    if(next==null||seen.contains(next)||Math.abs(next.y-at.y)>1.000001
                        ||next.y<o.getY()-1||next.y>o.getY()+2)continue;
                    if(clearStep(l,at,next)){seen.add(next);queue.add(next);}
                }
            }
        }
        return seen;
    }
    private static boolean canReach(ServerLevel l,Set<Vec3> route,BlockPos target){
        for(var at:route){
            if(Math.abs(at.x-target.getX()-.5)+Math.abs(at.y-target.getY())+Math.abs(at.z-target.getZ()-.5)>3)continue;
            var hit=l.clip(new ClipContext(at.add(0,1.62,0),Vec3.atCenterOf(target),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,net.minecraft.world.phys.shapes.CollisionContext.empty()));
            if(hit.getType()==HitResult.Type.MISS||hit.getBlockPos().equals(target))return true;
        }
        return false;
    }
    static void checkWildsFort(GameTestHelper h,BlockPos o){
        var level=h.getLevel();
        var door=o.offset(0,0,4);
        var lower=level.getBlockState(door);
        var upper=level.getBlockState(door.above());
        h.assertTrue(lower.is(Blocks.SPRUCE_DOOR)&&lower.getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER
                &&upper.is(Blocks.SPRUCE_DOOR)&&upper.getValue(DoorBlock.HALF)==DoubleBlockHalf.UPPER
                &&!lower.getValue(DoorBlock.OPEN)&&!upper.getValue(DoorBlock.OPEN),"fort needs a closed two-part door");
        var foot=o.offset(-3,0,7);
        var head=foot.south();
        h.assertTrue(level.getBlockState(foot).is(Blocks.RED_BED)&&level.getBlockState(head).is(Blocks.RED_BED)
                &&level.getBlockState(foot).getValue(BedBlock.PART)==BedPart.FOOT
                &&level.getBlockState(head).getValue(BedBlock.PART)==BedPart.HEAD
                &&level.getBlockState(head).getValue(BedBlock.FACING)==Direction.SOUTH
                &&level.getBlockState(foot).getValue(BedBlock.FACING)==Direction.SOUTH,"fort bed halves do not match");
        var exit=BedBlock.findStandUpPosition(EntityType.PLAYER,level,head,Direction.SOUTH,0);
        h.assertTrue(exit.isPresent()&&clearBody(level,playerBody(exit.get())),"bed has no safe wake-up space");
        h.assertTrue(!walkableFrom(level,o).contains(Vec3.atBottomCenterOf(head.east())),"closed fort admits a walker");
        ((DoorBlock)lower.getBlock()).setOpen(null,level,lower,door,true);
        var inside=walkableFrom(level,o);
        h.assertTrue(inside.contains(Vec3.atBottomCenterOf(head.east()))&&canReach(level,inside,head)
                &&canReach(level,inside,o.offset(StartBuilder.BARREL)),"open door must lead to the bed and barrel");
        h.assertTrue(level.getBlockState(o.offset(7,0,7)).is(Blocks.OAK_LOG),"fort crowded out the starter oak");
    }

    private static void clearOak(ServerLevel l,BlockPos o){
        for(var at:BlockPos.betweenClosed(o.offset(-15,0,-15),o.offset(15,17,15))){
            var state=l.getBlockState(at);
            if(state.is(Blocks.OAK_LOG)||state.is(Blocks.OAK_LEAVES))l.setBlock(at,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
        }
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

    // ---------------- the Coppermine Hub ----------------
    @GameTest(template="test_room",timeoutTicks=20)
    public static void theHubTypeIsAVoidPlazaWithFourHomeWorlds(GameTestHelper h){
        var presets=h.getLevel().registryAccess().registryOrThrow(Registries.WORLD_PRESET);
        var preset=presets.getHolder(ResourceKey.create(Registries.WORLD_PRESET,Copperline.id("hub"))).orElseThrow(()->new GameTestAssertException("no hub world type"));
        h.assertTrue(presets.getTag(WorldPresetTags.NORMAL).orElseThrow().contains(preset),"the hub is not on the World Type button");
        var dims=preset.value().createWorldDimensions().dimensions();
        var over=(FlatLevelSource)dims.get(LevelStem.OVERWORLD).generator();
        h.assertTrue(over.settings().getLayersInfo().isEmpty()&&over.settings().getBiome().is(net.minecraft.world.level.biome.Biomes.THE_VOID),"the hub overworld must be the void-biome void");
        for(var home:HubContent.Home.values()){
            var stem=dims.get(ResourceKey.create(Registries.LEVEL_STEM,home.dimension.location()));
            h.assertTrue(stem!=null&&(home==HubContent.Home.WILDS
                    ?stem.generator() instanceof net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator
                    :stem.generator() instanceof FlatLevelSource),"missing or wrong terrain for home world "+home);
        }
        int stone=((FlatLevelSource)dims.get(ResourceKey.create(Registries.LEVEL_STEM,HubContent.Home.STONE.dimension.location())).generator())
            .settings().getLayersInfo().stream().mapToInt(x->x.getHeight()).sum();
        h.assertTrue(stone==384,"the stone home should be solid stone, got "+stone);
        h.succeed();
    }
    @GameTest(template="test_room",batch="world_starts",timeoutTicks=40)
    public static void theHubPlazaHasHomeGatesAndASafeArrival(GameTestHelper h){
        var l=h.getLevel();var o=high(h,600);
        var spawn=HubBuilder.build(l,o);
        h.assertTrue(spawn.equals(o.offset(HubBuilder.SPAWN))&&l.getBlockState(spawn).isAir()&&l.getBlockState(spawn.above()).isAir()&&!l.getBlockState(spawn.below()).isAir(),"arrival is not a safe standing spot");
        h.assertTrue(l.getBlockState(o.offset(HubBuilder.SKY)).getBlock()==HubContent.SKY_GATE.get(),"no Sky gate");
        h.assertTrue(l.getBlockState(o.offset(HubBuilder.STONE)).getBlock()==HubContent.STONE_GATE.get(),"no Stone gate");
        h.assertTrue(l.getBlockState(o.offset(HubBuilder.OCEAN)).getBlock()==HubContent.OCEAN_GATE.get(),"no Ocean gate");
        h.assertTrue(l.getBlockState(o.offset(HubBuilder.WILDS_GATE)).getBlock()==HubContent.WILDS_GATE.get(),"no Wilds gate by the oak");
        var entrance=o.offset(HubBuilder.WILDS_GATE);
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++){
            l.setBlockAndUpdate(entrance.offset(x,0,z),Blocks.DEEPSLATE_TILES.defaultBlockState());
            l.setBlockAndUpdate(entrance.offset(x,1,z),Blocks.AIR.defaultBlockState());
        }
        l.setBlockAndUpdate(entrance.above(),Blocks.BARREL.defaultBlockState());
        h.assertTrue(!HubBuilder.addWildsGate(l,o)&&l.getBlockState(entrance.above()).is(Blocks.BARREL),"retrofit replaced a customized court");
        l.setBlockAndUpdate(entrance.above(),Blocks.AIR.defaultBlockState());
        h.assertTrue(HubBuilder.addWildsGate(l,o)&&l.getBlockState(entrance).is(HubContent.WILDS_GATE.get()),"clear old court did not gain an entrance");
        h.assertTrue(l.getBlockState(o.offset(-1,0,0)).is(Blocks.WATER)&&l.getBlockState(o.offset(0,0,0)).is(StartContent.SPRING.get()),"no fountain");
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
    public static void unavailableHomeDimensionsFailWithoutMovingOrClaiming(GameTestHelper h){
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
