package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.ArrayList;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.util.RandomSource;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class AstraGameTests {
    @GameTest(template="test_room",timeoutTicks=1400)
    public static void islandProfiles(GameTestHelper h) {
        var context=net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext.fromLevel(h.getLevel());
        var names=new HashSet<String>();
        for (var kind:java.util.List.of(WorldStarts.Kind.SKY, WorldStarts.Kind.OCEAN))
            for (var form:SurveyTerrainProfile.Form.values()) for (int size=0;size<3;size++) {
                var site=new ExplorationSites.Site(ExplorationSites.Type.LANDFORM,new BlockPos(8,80,8),size,1729,kind,
                    new SurveyTerrainProfile(form,19,6));
                var island=AstraIsland.choose(site);
                names.add(island.name());
                var terrain=new SurveyTerrainPiece(site,null);
                var tag=terrain.createTag(context);
                var copy=new SurveyTerrainPiece(tag);
                int area=0;
                for(int x=-110;x<=110;x++)for(int z=-110;z<=110;z++){
                    var point=site.center().offset(x,0,z);
                    boolean land=terrain.containsVisitor(point) || terrain.containsVisitor(point.above(14));
                    h.assertTrue(land==(copy.containsVisitor(point) || copy.containsVisitor(point.above(14))),"Island seam");
                    if (land) {
                        area++;
                        h.assertTrue(terrain.getBoundingBox().isInside(point),"Out of bounds");
                    }
                }
                h.assertTrue(area>Math.PI*Math.pow(19+size*6,2)*1.8,"Island area "+area);
                tag.remove("AstraIsland");
                h.assertTrue(!new SurveyTerrainPiece(tag).createTag(context).contains("AstraIsland"),"Migrated old island");
            }
        h.assertTrue(names.size()==6,"Missing distinct island designs");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=1400)
    public static void islands(GameTestHelper h) {
        var level=h.getLevel();
        for (var kind : java.util.List.of(WorldStarts.Kind.SKY,WorldStarts.Kind.OCEAN)) {
            var center=new BlockPos(kind==WorldStarts.Kind.SKY?8200:8600,110,8200);
            for (int size=0; size<=2; size++) for (int seed=0; seed<16; seed++) {
                var plan=new StructurePiecesBuilder();
                ExplorationSettlements.addPieces(level.getStructureManager(),level.registryAccess(),plan,center,kind,false,size,seed);
                var parts=plan.build().pieces();
                var lots=parts.stream().map(p -> (PoolElementStructurePiece)p)
                    .filter(p -> p.getElement().toString().contains("coppermine:astra/")).toList();
                h.assertTrue(lots.size()==size+1,"Island plots "+kind+" "+seed+" size "+size+" got "+lots.size());
                for (var lot:lots) {
                    var box=lot.getBoundingBox();
                    h.assertTrue(box.minX()>=center.getX()-78 && box.maxX()<=center.getX()+78
                        && box.minZ()>=center.getZ()-78 && box.maxZ()<=center.getZ()+78,"Estate beyond island");
                    var step=lot.getPosition().offset(new BlockPos(22,0,-1).rotate(lot.getRotation())).atY(center.getY());
                    h.assertTrue(parts.stream().anyMatch(p -> p.getBoundingBox().isInside(step)
                        && ((PoolElementStructurePiece)p).getElement().toString().contains("astra_lane/")),"Missing path");
                }
                if (seed!=0 || size!=0) continue;
                var nearby=NearbyVillagePlacement.plan(level,center,kind,seed);
                var box=lots.getFirst().getBoundingBox();
                var volume=AABB.of(box);
                var picked=nearby.start().getPieces().stream().filter(piece -> piece instanceof PoolElementStructurePiece q
                    && q.getElement().toString().contains("coppermine:astra/")).findFirst().orElseThrow();
                h.assertTrue(picked.getBoundingBox().equals(box),"Inconsistent island plan "+kind);
                for (var chunk:nearby.chunks()) if (box.intersects(chunk.getMinBlockX(),chunk.getMinBlockZ(),chunk.getMaxBlockX(),chunk.getMaxBlockZ()))
                    level.getChunk(chunk.x,chunk.z);
                for (var v:level.getEntitiesOfClass(Villager.class,volume)) v.discard();
                for (var chunk:nearby.chunks()) {
                    if (!box.intersects(chunk.getMinBlockX(),chunk.getMinBlockZ(),chunk.getMaxBlockX(),chunk.getMaxBlockZ())) continue;
                    var clip=new BoundingBox(chunk.getMinBlockX(),50,chunk.getMinBlockZ(),chunk.getMaxBlockX(),200,chunk.getMaxBlockZ());
                    nearby.start().placeInChunk(level,level.structureManager(),level.getChunkSource().getGenerator(),
                        RandomSource.create(chunk.toLong()),clip,chunk);
                }
                var people=level.getEntitiesOfClass(Villager.class,volume);
                h.assertTrue(people.size()==1,"Island resident "+kind+" "+lots.getFirst().getElement()+" "+box+" "+people);
                var step=lots.getFirst().getPosition().offset(new BlockPos(22,0,0).rotate(lots.getFirst().getRotation())).atY(center.getY());
                h.assertTrue(!level.isEmptyBlock(step) && level.isEmptyBlock(step.above()) && level.isEmptyBlock(step.above(2)),"Island sill");
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=1400)
    public static void atlas(GameTestHelper h) {
        var level=h.getLevel();
        var catalog=AstraVillage.book();
        h.assertTrue(catalog.plots().size()==37 && catalog.regions().size()==3,"Missing Astra content");
        var owned=new HashSet<ChunkPos>();
        var mills=new ArrayList<BlockPos>();
        int index=0;
        for (var entry:catalog.plots().entrySet()) {
            var at=new BlockPos(6400+(index%7)*64,110,6400+(index/7)*64);
            var key=entry.getKey();
            var box=new AABB(at).expandTowards(46,49,47);
            for (var resident:level.getEntitiesOfClass(Villager.class,box)) resident.discard();
            AstraVillage.place(level,at.below(entry.getValue().grade()),key);
            var residents=level.getEntitiesOfClass(Villager.class,box);
            h.assertTrue(residents.size()==1 && residents.getFirst().getName().getString().equals(entry.getValue().resident()),key+" cast");
            for (int z=1;z<10;z++)
                h.assertTrue(level.isEmptyBlock(at.offset(22,1,z)) && level.isEmptyBlock(at.offset(22,2,z)),key+" approach");
            index++;
        }
        for (var entry:catalog.regions().entrySet()) {
            var region=entry.getValue();
            h.assertTrue(region.plots().keySet().equals(catalog.plots().keySet()),"Missing district");
            var sites=new HashSet<Integer>();
            for (var xy:region.plots().values()) {
                int radius=Math.max(Math.abs(xy[0]),Math.abs(xy[1]));
                h.assertTrue(radius>=3 && radius<=4 && sites.add(xy[0]*10+xy[1]),"Overlapping district");
            }
            var at=new BlockPos(8192+256*(index++-37),110,8192);
            for (int[] pair:new int[][]{{19,72},{45,72},{33,36},{43,36}}) {
                var mill=at.offset(pair[0],4,pair[1]);
                var c=new ChunkPos(mill);
                if (level.setChunkForced(c.x,c.z,true)) owned.add(c);
                mills.add(mill);
            }
            var court=new AABB(at).expandTowards(194,49,194);
            for (var villager:level.getEntitiesOfClass(Villager.class,court)) villager.discard();
            AstraVillage.place(level,at,entry.getKey());
            var crew=level.getEntitiesOfClass(Villager.class,court);
            h.assertTrue(crew.size()==4 && crew.stream().allMatch(v -> region.crew().stream()
                .anyMatch(bio -> bio.startsWith(v.getName().getString()+" "))),"Missing crew "+entry.getKey());
        }
        for (var pos:mills) {
            var mill=(MillstoneBlockEntity)level.getBlockEntity(pos);
            h.assertTrue(mill!=null,"Missing mill "+pos);
            mill.inputInv.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));
        }
        h.succeedWhen(()->{
            for (var pos:mills) {
                var barrel=(BarrelBlockEntity)level.getBlockEntity(pos.below(3));
                h.assertTrue(barrel!=null && barrel.countItem(Items.SAND)>0,"Delivery "+pos);
            }
            for (var c:owned) level.setChunkForced(c.x,c.z,false);
        });
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void islandDiscoveries(GameTestHelper h) {
        var level=h.getLevel();
        var templates=level.getStructureManager();
        var seen=new HashSet<String>();
        for(var kind:java.util.List.of(WorldStarts.Kind.SKY,WorldStarts.Kind.OCEAN)) {
            for(int seed=0;seed<512;seed++) {
                var site=new ExplorationSites.Site(ExplorationSites.Type.LANDFORM,BlockPos.ZERO,seed%3,seed*7907L,kind,
                    new SurveyTerrainProfile(SurveyTerrainProfile.Form.values()[0],19,6));
                String key=SurveyStructure.discovery(site);
                if(site.size()==2) h.assertTrue(key.isEmpty(),"Large landform lost its wilderness");
                if(!key.isEmpty() && seen.add(key))
                    h.assertTrue(templates.get(Copperline.id(key)).isPresent(),"Missing "+key);
            }
        }
        h.assertTrue(seen.size()==14,"Expected fourteen distinct finds, got "+seen);
        int index=0;
        for(String ship:java.util.List.of("corsair","blackwake")) {
            var template=templates.get(Copperline.id("landfall/"+ship)).orElseThrow();
            for(var turn:net.minecraft.world.level.block.Rotation.values()) {
                var origin=h.absolutePos(BlockPos.ZERO).offset(1600+64*index++,65,1600);
                var settings=new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings()
                    .setRotation(turn).setKnownShape(true);
                h.assertTrue(template.placeInWorld(level,origin,origin,settings,level.random,2),"Ship placement failed");
                var seal=origin.offset(new BlockPos(11,1,4).rotate(turn));
                var vault=(SurveyVaultEntity)level.getBlockEntity(seal);
                var def=vault.definition();
                h.assertTrue(def!=null && def.waves().size()==2 && vault.rotation()==turn,"Invalid pirate room "+ship+turn);
                var powered=new HashSet<String>();
                for(var input:def.inputs()) {
                    var anchor=vault.at(input.offset());
                    var lever=anchor.offset(new BlockPos(0,0,1).rotate(turn));
                    var state=level.getBlockState(lever);
                    h.assertTrue(!level.hasNeighborSignal(anchor),"Relay starts active");
                    level.setBlockAndUpdate(lever,state.setValue(net.minecraft.world.level.block.LeverBlock.POWERED,true));
                    h.assertTrue(level.hasNeighborSignal(anchor),"Relay is unreachable "+turn);
                    powered.add(input.id());
                    var signals=SurveySignals.evaluate(def,powered,new net.minecraft.nbt.CompoundTag(),10);
                    h.assertTrue(signals.get(def.solution())==(powered.size()==2),"Both deck levers must be raised");
                }
            }
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=400)
    public static void villageFirstHome(GameTestHelper h) {
        var level=h.getLevel();
        var blocks=net.minecraft.world.level.block.Blocks.STONE_BRICKS;
        for(var kind:java.util.List.of(WorldStarts.Kind.SKY,WorldStarts.Kind.OCEAN)) {
            var home=h.absolutePos(BlockPos.ZERO).offset(kind==WorldStarts.Kind.SKY?2208:2464,0,2048).atY(64);
            var plan=NearbyVillagePlacement.commons(level,home,kind);
            h.assertTrue(NearbyVillagePlacement.createSpawnVillage(level,plan),"Founding failed "+kind);
            WorldStarts.build(level,home,kind);
            VillageLandfall.connect(level,home);
            for(int x=-16;x<=-10;x++) for(int z=-25;z<=-19;z++)
                h.assertTrue(level.getBlockState(home.offset(x,3,z)).is(x%2==0
                    ? net.minecraft.world.level.block.Blocks.WHITE_WOOL : net.minecraft.world.level.block.Blocks.GREEN_WOOL),
                    "Workshop erased the market canopy");
            h.assertTrue(HubContent.safeHome(level,home),"Unsafe spawn "+kind);
            h.assertTrue(NearbyVillageLookup.startAt(level,home.below())!=null,"No native village "+kind);
            h.assertTrue(!NearbyVillagePlacement.createSpawnVillage(level,plan),"Replayed village "+kind);
            for(int z=-16;z<=-5;z++) {
                var lane=home.offset(2,0,z);
                h.assertTrue(level.getBlockState(lane.below()).is(blocks) && level.isEmptyBlock(lane)
                    && level.isEmptyBlock(lane.above()),"Market lane obstructed at "+z);
            }
            if(kind==WorldStarts.Kind.OCEAN)
                h.assertTrue(level.getBlockState(home.offset(-46,-1,9)).is(net.minecraft.world.level.block.Blocks.SPRUCE_PLANKS),
                    "Missing outer pier");
        }
        h.succeed();
    }
}
