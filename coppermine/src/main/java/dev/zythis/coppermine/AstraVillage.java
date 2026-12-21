package dev.zythis.coppermine;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** An opt-in, creative flat-world tour. Never writes into the survival village placement path. */
@EventBusSubscriber(modid="coppermine")
public final class AstraVillage {
    private static final List<String> STYLES=List.of("highland","river","crown");
    private static final int TILE=56, Y=92;
    private static final Map<MinecraftServer,Build> ACTIVE=new WeakHashMap<>();
    record Plot(String name,String resident,String daily,String handoff,int grade) {}
    record Region(String name,String districtStory,List<String> crew,Map<String,int[]> plots) {}
    record Catalog(Map<String,Plot> plots,Map<String,Region> regions) {}
    private record Tile(int x,int z,String lot) {}
    private record Build(UUID owner,String style,ArrayDeque<Tile> todo) {}
    private static final class CatalogHolder {
        static final Catalog BOOK=load();
        private static Catalog load() {
            try (var stream=AstraVillage.class.getResourceAsStream("/data/coppermine/copperline/astra.json")) {
                if (stream==null) throw new IllegalStateException("Missing Astra catalog");
                return new Gson().fromJson(new InputStreamReader(stream,StandardCharsets.UTF_8),Catalog.class);
            } catch (IOException e) { throw new IllegalStateException(e); }
        }
    }
    static Catalog book() { return CatalogHolder.BOOK; }

    private static final class Built extends SavedData {
        final Set<String> parcels=new HashSet<>();
        static Built read(CompoundTag tag,HolderLookup.Provider lookup) {
            var data=new Built();
            data.parcels.addAll(tag.getAllKeys());
            return data;
        }
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup) {
            for (String key:parcels) tag.putBoolean(key,true);
            return tag;
        }
    }

    private static boolean eligible(ServerPlayer p) {
        return p!=null && p.server.isSingleplayer() && p.server.isSingleplayerOwner(p.getGameProfile())
            && (p.isCreative() || p.isSpectator()) && p.level().dimension()==Level.OVERWORLD
            && p.serverLevel().getChunkSource().getGenerator() instanceof FlatLevelSource
            && p.server.getWorldData().getLevelName().equals("Astra");
    }

    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        var root=Commands.literal("astra").requires(s->s.hasPermission(2))
            .executes(c->visit(c.getSource().getPlayerOrException(),"crown","court"));
        for (String style:STYLES) {
            var group=Commands.literal(style).executes(c->visit(c.getSource().getPlayerOrException(),style,"court"));
            for (String key:book().plots.keySet())
                group.then(Commands.literal(key).executes(c->visit(c.getSource().getPlayerOrException(),style,key)));
            group.then(Commands.literal("crew").executes(ctx -> {
                var player=ctx.getSource().getPlayerOrException();
                var region=book().regions.get(style);
                Copperline.say(player,region.name+" mill crews");
                for (var bio:region.crew) Copperline.say(player,bio);
                return 1;
            }));
            root.then(group);
        }
        event.getDispatcher().register(root);
    }

    private static BlockPos center(String style) {
        return new BlockPos(1024*(STYLES.indexOf(style)+1),Y,1024);
    }

    static int visit(ServerPlayer p,String style,String key) {
        if (!eligible(p)) {
            Copperline.say(p,"Use a fresh Creative Superflat singleplayer world named Astra with commands enabled.");
            return 0;
        }
        var region=book().regions.get(style);
        var plot=book().plots.get(key);
        int[] focus=region.plots.getOrDefault(key,new int[]{0,0});
        var queue=new ArrayDeque<Tile>();
        var lots=new java.util.HashMap<Integer,String>();
        region.plots.forEach((name,xy)->lots.put(xy[0]*10+xy[1],name));
        // The 5x5 central reservation is one piece. Neighbourhoods can be visited first.
        for (int radius=0;radius<=8;radius++) for (int x=-4;x<=4;x++) for (int z=-4;z<=4;z++) {
            if (Math.max(Math.abs(x-focus[0]),Math.abs(z-focus[1]))!=radius) continue;
            if (Math.abs(x)<=2 && Math.abs(z)<=2) {
                if (x==0 && z==0) queue.add(new Tile(0,0,"court"));
            } else queue.add(new Tile(x,z,lots.get(x*10+z)));
        }
        var job=new Build(p.getUUID(),style,queue);
        if (!advance(p,job)) return 0;
        ACTIVE.put(p.server,job);
        var at=center(style).offset(TILE*focus[0],0,TILE*focus[1]);
        if (p.isCreative()) {
            p.getAbilities().flying=true;
            p.onUpdateAbilities();
        }
        boolean core=plot==null;
        p.teleportTo(p.serverLevel(),at.getX()-(core?32:14),Y+(core?155:24),at.getZ()-(core?105:29),
                core?-17:-25,core?51:24);
        Copperline.say(p,core ? region.name+" / "+region.districtStory :
                plot.name+" / "+plot.resident+" / "+plot.daily+" "+plot.handoff);
        return 1;
    }

    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        var server=event.getServer();
        var job=ACTIVE.get(server);
        if (job==null || server.getTickCount()%3!=0) return;
        var p=server.getPlayerList().getPlayer(job.owner);
        if (!eligible(p) || !advance(p,job)) ACTIVE.remove(server);
        else if (job.todo.isEmpty()) {
            ACTIVE.remove(server);
            Copperline.say(p,book().regions.get(job.style).name+" is ready. Use /astra "+job.style+" followed by a building name.");
        }
    }

    private static boolean advance(ServerPlayer p,Build job) {
        var level=p.serverLevel();
        var data=level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(Built::new,Built::read,null),"coppermine_astra");
        var tile=job.todo.remove();
        String id=job.style+"_"+tile.x+"_"+tile.z;
        if (data.parcels.contains(id)) return true;
        var at=center(job.style).offset(tile.x*TILE,0,tile.z*TILE);
        boolean core="court".equals(tile.lot);
        int half=core?140:28;
        // Height queries can return the lower build limit for unloaded chunks.
        for (int x=(at.getX()-half)>>4;x<=((at.getX()+half-1)>>4);x++)
            for (int z=(at.getZ()-half)>>4;z<=((at.getZ()+half-1)>>4);z++) level.getChunk(x,z);
        // Do not bulldoze player work or duplicate a parcel whose receipt was lost.
        for (int x=-half;x<half;x++) for (int z=-half;z<half;z++) {
            if (level.getHeight(Heightmap.Types.WORLD_SURFACE,at.getX()+x,at.getZ()+z)>Y-1) {
                Copperline.say(p,"Astra stopped at occupied parcel "+id+". No existing blocks were replaced.");
                return false;
            }
        }
        for (int x=-half;x<half;x++) for (int z=-half;z<half;z++) {
            int edge=Math.max(Math.abs(x),Math.abs(z));
            boolean ring=core && edge>=109 && edge<=115;
            boolean street=ring || edge>=half-2 || (Math.min(Math.abs(x),Math.abs(z))<=3 && (!core || edge>=97));
            var pos=at.offset(x,0,z);
            level.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),18);
            level.setBlock(pos,(street?Blocks.STONE_BRICKS:Blocks.GRASS_BLOCK).defaultBlockState(),18);
        }
        if (core) {
            for (int x=-112;x<=112;x+=56) for (int z=-112;z<=112;z+=56) {
                if (Math.max(Math.abs(x),Math.abs(z))!=112) continue;
                // Keep the direct approaches and ring walk clear.
                var tree=at.offset(x==0?9:x*119/112,1,z==0?9:z*119/112);
                for (int y=0;y<5;y++) level.setBlock(tree.above(y),Blocks.SPRUCE_LOG.defaultBlockState(),18);
                for (int y=3;y<=6;y++) {
                    int r=y==6?1:2;
                    for (int a=-r;a<=r;a++) for (int b=-r;b<=r;b++) {
                        if ((a!=0 || b!=0 || y>=5) && Math.abs(a)+Math.abs(b)<=r+1)
                            level.setBlock(tree.offset(a,y,b),Blocks.SPRUCE_LEAVES.defaultBlockState()
                                    .setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT,true),18);
                    }
                }
            }
        }
        if (tile.lot==null) {
            place(level,at.offset(-22,0,-22),job.style+"_green");
        } else {
            var origin=core?at.offset(-97,0,-97):at.offset(-22,-book().plots.get(tile.lot).grade,-22);
            place(level,origin,core?job.style:tile.lot);
        }
        data.parcels.add(id);
        data.setDirty();
        return true;
    }

    static void place(ServerLevel level,BlockPos at,String key) {
        var template=level.getStructureManager().get(ResourceLocation.parse("coppermine:astra/"+key)).orElseThrow();
        var settings=new StructurePlaceSettings().addProcessor(JigsawReplacementProcessor.INSTANCE);
        if (!template.placeInWorld(level,at,at,settings,RandomSource.create(key.hashCode()),3))
            throw new IllegalStateException("Cannot place "+key);
    }

    private AstraVillage() {}
}
