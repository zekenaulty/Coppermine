package dev.zythis.coppermine;

import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Locale;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Disposable hub profiling fixture. Restricted to the test mod, never shipped with the player jar. */
@EventBusSubscriber(modid="coppermine")
public final class SurveyGenerationProbe {
    @SubscribeEvent public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("copper_survey_siding").requires(s->s.hasPermission(4))
            .then(Commands.argument("expected",BoolArgumentType.bool()).executes(c->{
                var level = c.getSource().getServer().overworld();
                if (level.getSeed()!=ExplorationSites.LAST_SIDING_SEED) throw new IllegalStateException("Requires Last Siding fixture");
                var spawn = new BlockPos(0,80,-2);
                var expected = BoolArgumentType.getBool(c,"expected");
                var sites = level.getChunkSource().getGeneratorState().possibleStructureSets();
                if (sites.stream().anyMatch(h->h.is(ExplorationSites.SET)) != expected) throw new IllegalStateException("Wrong structure set admission");
                var target = ExplorationSites.nearest(level,spawn,ExplorationSites.Type.VILLAGE);
                if (target.isPresent()!=expected) throw new IllegalStateException("Wrong compass availability");
                if (target.isPresent()) {
                    var floor=target.get();
                    level.getChunk(floor.getX()>>4,floor.getZ()>>4);
                    if (ExplorationSites.arrival(level,floor.above()).isEmpty()) throw new IllegalStateException("No genuine village at bearing");
                    if (ExplorationSites.arrival(level,spawn.above()).isPresent()) throw new IllegalStateException("Old island registered as a new site");
                }
                c.getSource().sendSuccess(()->Component.literal("SURVEY_SIDING PASS expected="+expected+" target="+target),false);
                return 1;
            })));
        e.getDispatcher().register(Commands.literal("copper_survey_legacy").requires(s->s.hasPermission(4)).executes(c->{
            var level=c.getSource().getServer().getLevel(HubContent.Home.SKY.dimension);
            if(level==null||level.getSeed()!=672941L)throw new IllegalStateException("Requires the dedicated 672941 legacy fixture");
            var old=new BlockPos(424,83,-248);
            if(!level.getBlockState(old).is(Blocks.GOLD_BLOCK))throw new IllegalStateException("existing player fixture changed");
            if(ExplorationSites.arrival(level,old.above()).isPresent())throw new IllegalStateException("old chunk acquired structure");
            var nearest=ExplorationSites.nearest(level,old,ExplorationSites.Type.VILLAGE).orElseThrow();
            if(nearest.equals(old))throw new IllegalStateException("bearing pointed to an old empty start");
            level.getChunk(nearest.getX()>>4,nearest.getZ()>>4);
            if(ExplorationSites.arrival(level,nearest.above()).isEmpty())throw new IllegalStateException("missed fresh structure in legacy world");
            c.getSource().sendSuccess(()->Component.literal("SURVEY_LEGACY PASS original gold marker intact; next genuine village "+nearest.toShortString()),false);
            return 1;
        }));
        e.getDispatcher().register(Commands.literal("copper_survey_probe").requires(s->s.hasPermission(4))
            .then(Commands.argument("home",StringArgumentType.word()).then(Commands.argument("type",StringArgumentType.word())
            .then(Commands.argument("size",IntegerArgumentType.integer(0,2)).then(Commands.argument("reverse",BoolArgumentType.bool())
            .executes(c->{
                var home=HubContent.Home.valueOf(StringArgumentType.getString(c,"home").toUpperCase(Locale.ROOT));
                var level=c.getSource().getServer().getLevel(home.dimension);
                var type=ExplorationSites.Type.valueOf(StringArgumentType.getString(c,"type").toUpperCase(Locale.ROOT));
                if(level==null)throw new IllegalStateException("Use a disposable coppermine:hub world for this probe");
                String result=probe(level,home.kind,type,IntegerArgumentType.getInteger(c,"size"),BoolArgumentType.getBool(c,"reverse"));
                c.getSource().sendSuccess(()->Component.literal("SURVEY_PROBE "+result),false);return 1;
            }))))));
    }

    static String probe(ServerLevel level,WorldStarts.Kind environment,ExplorationSites.Type type,int size,boolean reverse){
        var registry=level.registryAccess();
        var structure=(SurveyStructure)registry.registryOrThrow(Registries.STRUCTURE).getOrThrow(ExplorationSites.STRUCTURE);
        var set=registry.registryOrThrow(Registries.STRUCTURE_SET).getOrThrow(ExplorationSites.SET);
        var placement=(RandomSpreadStructurePlacement)set.placement();
        var state=level.getChunkSource().getGeneratorState();
        var sites=new ArrayList<ExplorationSites.Site>();
        int radius=type==ExplorationSites.Type.VILLAGE?32:8;
        for(int z=-radius;z<=radius;z++)for(int x=-radius;x<=radius;x++){
            var pos=placement.getPotentialStructureChunk(state.getLevelSeed(),x*placement.spacing(),z*placement.spacing());
            var site=structure.describe(environment,level.getSeed(),pos);
            if(site!=null&&site.type()==type&&site.size()==size && VillageSpacing.allowsSurvey(structure,site,level.getSeed(),pos,placement,CopperlineConfig.villageGapChunks()))sites.add(site);
        }
        var site=sites.stream().min(Comparator.comparingDouble(s->s.center().distSqr(BlockPos.ZERO))).orElseThrow();
        var point=site.center();var cp=new ChunkPos(point);
        long startTime=System.nanoTime();
        var start=level.getChunk(cp.x,cp.z).getStartForStructure(structure);
        if(start==null||!start.isValid())throw new IllegalStateException("missing native start at "+point);
        var box=start.getBoundingBox();
        var chunks=ChunkPos.rangeClosed(new ChunkPos(box.minX()>>4,box.minZ()>>4),new ChunkPos(box.maxX()>>4,box.maxZ()>>4)).toList();
        var order=reverse?chunks.reversed():chunks;
        for(var chunk:order)level.getChunk(chunk.x,chunk.z);
        long elapsed=(System.nanoTime()-startTime)/1_000_000;
        int beds=0,farmland=0,rails=0,jobs=0,litFarm=0,underwaterShelf=0, connectedBanks=0;
        long fingerprint=5381;
        var p=new BlockPos.MutableBlockPos();
        for(int x=box.minX();x<=box.maxX();x++)for(int z=box.minZ();z<=box.maxZ();z++){
            boolean water=false;
            for(int y=point.getY()-26;y<=point.getY()+13;y++){
                var bs=level.getBlockState(p.set(x,y,z));
                if(x%3==0&&z%3==0)fingerprint=31L*fingerprint+Block.getId(bs);
                if(bs.is(BlockTags.BEDS))beds++;
                if(bs.is(Blocks.FARMLAND)){
                    farmland++;
                    if(level.getMaxLocalRawBrightness(p.above())>=9)litFarm++;
                }
                if(bs.is(BlockTags.FENCES))rails++;
                if(bs.is(Blocks.BARREL)||bs.is(Blocks.COMPOSTER)||bs.is(Blocks.SMITHING_TABLE))jobs++;
                if(environment==WorldStarts.Kind.OCEAN){
                    if(bs.is(Blocks.WATER)&&y<59)water=true;
                    if(water&&bs.is(Blocks.STONE)){underwaterShelf++;water=false;}
                }
                if(bs.is(Blocks.DIRT_PATH))connectedBanks++;
            }
        }
        if(type==ExplorationSites.Type.VILLAGE&&(beds<2||farmland<1||jobs<1||connectedBanks<5))throw new IllegalStateException("village POIs or paths missing "+point+" beds="+beds+" farmland="+farmland+" jobs="+jobs+" path="+connectedBanks);
        if(environment==WorldStarts.Kind.OCEAN&&underwaterShelf<10)throw new IllegalStateException("no open water below the island");
        if(type==ExplorationSites.Type.VILLAGE&&environment==WorldStarts.Kind.STONE&&litFarm==0)throw new IllegalStateException("dark underground farm");
        if(ExplorationSites.arrival(level,point.above()).isEmpty())throw new IllegalStateException("missing saved structure discovery");
        var marker=ExplorationSites.nearest(level,point,type).orElseThrow();
        if(!marker.equals(point))throw new IllegalStateException("compass disagrees with native start "+marker+" != "+point);
        long used=(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())>>20;
        return environment+" "+type+" "+size+" center="+point.toShortString()+" pieces="+start.getPieces().size()+" chunks="+chunks.size()+" loadMs="+elapsed
            +" heapMiB="+used+" terrain="+Long.toHexString(fingerprint)+" beds="+beds+" farm="+farmland+" litFarm="+litFarm+" paths="+connectedBanks+" jobBlocks="+jobs+" fences="+rails+" wetShelf="+underwaterShelf;
    }
}
