package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.BlockUtil;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.*;
import net.minecraft.resources.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.village.poi.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Nether portals for the home worlds and the Wilds (#581). Vanilla lights frames only in the Overworld and the Nether,
 * and sends everything leaving the Nether to the Overworld, which in a Hub save is the void around the plaza.
 * <p>
 * Here each Nether portal belongs to one world, and that record decides where it leads for players, items, mobs and
 * trains alike. Home worlds share plot coordinates, so two of them can arrive at the same Nether spot; each gets its own
 * portal there. A portal nobody has claimed takes the world its first traveller came from. Vanilla still finds, builds
 * and enters the portals themselves, and portals of the ordinary Overworld keep its rules.
 */
@EventBusSubscriber(modid="coppermine")
public final class HomePortals {
    private HomePortals(){}
    private static final String FROM="coppermine_nether_from";
    /** Vanilla's search radius on the Nether side. */
    private static final int REACH=16;

    /** The world a Nether portal leads to, and the portal there that last led into it, if any. */
    record Link(ResourceKey<Level> world,BlockPos home){}

    static final class Links extends SavedData {
        private static final Factory<Links> FACTORY=new Factory<>(Links::new,Links::load,null);
        /** Keyed by any block of the Nether portal; new links use its lowest corner. */
        final Map<BlockPos,Link> byPortal=new HashMap<>();
        static Links of(MinecraftServer server){return server.overworld().getDataStorage().computeIfAbsent(FACTORY,"coppermine_home_portals");}
        void put(BlockPos at,Link link){if(!link.equals(byPortal.put(at.immutable(),link)))setDirty();}
        void remove(BlockPos at){if(byPortal.remove(at)!=null)setDirty();}
        @Override public CompoundTag save(CompoundTag tag,HolderLookup.Provider lookup){
            var list=new ListTag();
            byPortal.forEach((at,link)->{
                var e=new CompoundTag();e.putLong("Pos",at.asLong());e.putString("World",link.world().location().toString());
                if(link.home()!=null)e.putLong("Home",link.home().asLong());
                list.add(e);
            });
            tag.put("Portals",list);return tag;
        }
        static Links load(CompoundTag tag,HolderLookup.Provider lookup){
            var links=new Links();
            for(var t:tag.getList("Portals",Tag.TAG_COMPOUND)){
                var e=(CompoundTag)t;var world=world(e.getString("World"));
                if(world!=null)links.byPortal.put(BlockPos.of(e.getLong("Pos")),
                    new Link(world,e.contains("Home",Tag.TAG_LONG)?BlockPos.of(e.getLong("Home")):null));
            }
            return links;
        }
    }

    private static ResourceKey<Level> world(String id){
        var key=id.isEmpty()?null:ResourceLocation.tryParse(id);
        return key==null?null:ResourceKey.create(Registries.DIMENSION,key);
    }
    /** Worlds beyond vanilla's two where a frame lights. */
    public static boolean lights(ResourceKey<Level> dimension){return HubContent.Home.of(dimension)!=null;}
    private static boolean routed(ResourceKey<Level> dimension){return dimension==Level.OVERWORLD||lights(dimension);}

    // ---------------- the portal standing at a block ----------------
    private static BlockUtil.FoundRectangle shape(ServerLevel level,BlockPos at){
        var state=level.getBlockState(at);
        if(!state.is(Blocks.NETHER_PORTAL))return null;
        return BlockUtil.getLargestRectangleAround(at,state.getValue(NetherPortalBlock.AXIS),21,Direction.Axis.Y,21,p->level.getBlockState(p)==state);
    }
    static BlockPos corner(ServerLevel level,BlockPos at){var s=shape(level,at);return s==null?null:s.minCorner;}
    /** Where this portal's link is filed. Any block counts, so a rebuilt or widened portal keeps its world. */
    private static BlockPos filed(ServerLevel nether,BlockPos at){
        var links=Links.of(nether.getServer()).byPortal;var s=links.isEmpty()?null:shape(nether,at);
        if(s==null)return null;
        var along=nether.getBlockState(at).getValue(NetherPortalBlock.AXIS)==Direction.Axis.X?Direction.EAST:Direction.SOUTH;
        for(int i=0;i<s.axis1Size;i++)for(int y=0;y<s.axis2Size;y++){
            var p=s.minCorner.relative(along,i).above(y);if(links.containsKey(p))return p;
        }
        return null;
    }
    private static Link link(ServerLevel nether,BlockPos at){var p=filed(nether,at);return p==null?null:Links.of(nether.getServer()).byPortal.get(p);}
    private static void claim(ServerLevel nether,BlockPos at,ResourceKey<Level> world,BlockPos home){
        var corner=corner(nether,at);if(corner==null)return;
        var links=Links.of(nether.getServer());var old=filed(nether,at);
        if(old!=null&&!old.equals(corner))links.remove(old);
        links.put(corner,new Link(world,home));
    }
    /** Portals from before links were kept: vanilla would lead this one to a portal that already stands in the Overworld. */
    private static boolean meetsOverworld(ServerLevel nether,BlockPos at){
        var overworld=nether.getServer().overworld();var border=overworld.getWorldBorder();
        double scale=DimensionType.getTeleportationScale(nether.dimensionType(),overworld.dimensionType());
        return overworld.getPortalForcer().findClosestPortalPosition(border.clampToBounds(at.getX()*scale,at.getY(),at.getZ()*scale),false,border).isPresent();
    }

    // ---------------- which world a traveller came from ----------------
    private static CompoundTag memory(Entity entity){
        var root=entity.getPersistentData();
        if(!(entity instanceof Player))return root;
        if(!root.contains(Player.PERSISTED_NBT_TAG,Tag.TAG_COMPOUND))root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
    /** The Hub's own Overworld is never somewhere to be sent back to. */
    private static void remember(Entity entity,ServerLevel from){
        if(routed(from.dimension())&&!HubContent.isHub(from))memory(entity).putString(FROM,from.dimension().location().toString());
    }
    private static ResourceKey<Level> remembered(MinecraftServer server,Entity entity){
        var data=memory(entity);if(!data.contains(FROM,Tag.TAG_STRING))return null;
        var world=world(data.getString(FROM));var level=world==null||!routed(world)?null:server.getLevel(world);
        return level==null||HubContent.isHub(level)?null:world;
    }
    /** Gates, commands and other ways into the Nether count too. */
    @SubscribeEvent static void entered(PlayerEvent.PlayerChangedDimensionEvent event){
        if(event.getTo()!=Level.NETHER||!(event.getEntity() instanceof ServerPlayer player))return;
        var from=player.server.getLevel(event.getFrom());if(from!=null)remember(player,from);
    }
    private static ResourceKey<Level> origin(ServerLevel nether,Entity traveller){
        var server=nether.getServer();var party=new ArrayList<Entity>();
        traveller.getSelfAndPassengers().forEach(party::add);
        // A dropped stack or a pet belongs with whoever dropped or owns it.
        if(traveller instanceof TraceableEntity t&&t.getOwner()!=null)party.add(t.getOwner());
        if(traveller instanceof OwnableEntity o&&o.getOwner()!=null)party.add(o.getOwner());
        for(var e:party){var world=remembered(server,e);if(world!=null)return world;}
        if(HubContent.isHubWorld(server))for(var e:party)if(e instanceof ServerPlayer player){
            var home=HubContent.homeOf(player);
            if(home!=null&&server.getLevel(home.home().dimension)!=null)return home.home().dimension;
        }
        return null;
    }

    // ---------------- vanilla's portal steps, called from the mixins ----------------
    /** Before leaving for the Nether. Players are remembered on arrival instead. */
    public static void departing(ServerLevel from,Entity entity){
        for(var e:entity.getSelfAndPassengers().toList())if(!(e instanceof Player))remember(e,from);
    }
    /** The world a Nether portal leads to, or null to stay put rather than fall into the Hub's void. */
    public static ResourceKey<Level> leaving(ServerLevel nether,Entity traveller,BlockPos at){
        var link=link(nether,at);if(link!=null)return link.world();
        if(meetsOverworld(nether,at)){claim(nether,at,Level.OVERWORLD,null);return Level.OVERWORLD;}
        var origin=traveller==null?null:origin(nether,traveller);
        if(origin!=null){claim(nether,at,origin,null);return origin;}
        if(!HubContent.isHubWorld(nether.getServer()))return Level.OVERWORLD;
        if(traveller instanceof ServerPlayer player)Copperline.say(player,"This portal has no home to lead to. Found a home through a Hub gate first.");
        return null;
    }
    public static boolean handles(Level from,ServerLevel to){return to.dimension()==Level.NETHER&&from instanceof ServerLevel&&routed(from.dimension());}
    /** The Nether portal that already serves {@code from}, near {@code target}. Another world's portal is never used. */
    public static Optional<BlockPos> arrival(ServerLevel from,BlockPos entry,ServerLevel nether,BlockPos target,WorldBorder border){
        var world=from.dimension();var home=corner(from,entry);var links=Links.of(nether.getServer());
        // A home portal keeps the partner it opened, even where that partner had to stand aside for another world's.
        // The Overworld asks vanilla's question first, so its portals pair up as they always have.
        if(world!=Level.OVERWORLD){var kept=kept(nether,links,world,home,border);if(kept.isPresent())return kept;}
        var found=portals(nether,target,REACH).filter(border::isWithinBounds)
            .sorted(Comparator.<BlockPos>comparingDouble(p->p.distSqr(target)).thenComparingInt(Vec3i::getY))
            .filter(p->{
                var link=link(nether,p);
                return link!=null?link.world()==world:world==Level.OVERWORLD||!meetsOverworld(nether,p);
            }).findFirst();
        found.ifPresent(p->claim(nether,p,world,home));
        return found.isEmpty()&&world==Level.OVERWORLD?kept(nether,links,world,home,border):found;
    }
    private static Optional<BlockPos> kept(ServerLevel nether,Links links,ResourceKey<Level> world,BlockPos home,WorldBorder border){
        if(home!=null)for(var e:List.copyOf(links.byPortal.entrySet())){
            if(e.getValue().world()!=world||!home.equals(e.getValue().home())||!border.isWithinBounds(e.getKey()))continue;
            if(nether.getBlockState(e.getKey()).is(Blocks.NETHER_PORTAL))return Optional.of(e.getKey());
            links.remove(e.getKey());
        }
        return Optional.empty();
    }
    public static void opened(ServerLevel from,BlockPos entry,ServerLevel nether,BlockPos at){claim(nether,at,from.dimension(),corner(from,entry));}
    /**
     * Vanilla takes the nearest free floor, or clears a room exactly at the target. Both would crowd or overwrite another
     * world's portal standing there, so aim a little to one side of it.
     */
    public static BlockPos aside(ServerLevel nether,BlockPos target){
        for(int step=0;step<=24;step+=12)for(var side:Direction.Plane.HORIZONTAL){
            var p=target.relative(side,step);
            if(portals(nether,p,10).findAny().isEmpty())return p;
        }
        return target;
    }
    /** The home portal that last led here, for when it stands too far off for vanilla's search. */
    public static Optional<BlockPos> partner(ServerLevel nether,BlockPos at,ServerLevel home,WorldBorder border){
        var link=link(nether,at);
        return link!=null&&link.home()!=null&&link.world()==home.dimension()&&border.isWithinBounds(link.home())&&home.getBlockState(link.home()).is(Blocks.NETHER_PORTAL)
            ?Optional.of(link.home()):Optional.empty();
    }
    private static java.util.stream.Stream<BlockPos> portals(ServerLevel level,BlockPos around,int reach){
        var poi=level.getPoiManager();poi.ensureLoadedAndValid(level,around,reach);
        return poi.getInSquare(t->t.is(PoiTypes.NETHER_PORTAL),around,reach,PoiManager.Occupancy.ANY).map(PoiRecord::getPos)
            .filter(p->level.getBlockState(p).is(Blocks.NETHER_PORTAL)).toList().stream();
    }
}
