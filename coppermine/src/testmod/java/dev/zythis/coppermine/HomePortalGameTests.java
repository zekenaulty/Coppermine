package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.api.contraption.train.PortalTrackProvider;
import java.util.*;
import net.createmod.catnip.math.BlockFace;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.*;

/** Nether portals of the home worlds and the Wilds (#581). Each test uses its own far-off ground in every world. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class HomePortalGameTests {
    private static final String BATCH="homePortals";
    private static ServerLevel level(GameTestHelper h,ResourceKey<Level> key){
        var level=h.getLevel().getServer().getLevel(key);h.assertTrue(level!=null,"missing world "+key.location());return level;
    }
    private static ServerPlayer player(ServerLevel level,String name){
        return CopperlineGameTests.actor(level,new GameProfile(UUID.nameUUIDFromBytes(name.getBytes()),name));
    }
    /** Builds an empty frame and strikes flint and steel on its floor. Returns the block above that floor. */
    private static BlockPos light(ServerLevel level,BlockPos base){
        level.getChunk(base);
        for(var p:BlockPos.betweenClosed(base.offset(-1,0,-2),base.offset(4,5,2)))level.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        // Links are saved with the world. One left by an earlier run would claim this new portal before its test does.
        if(level.dimension()==Level.NETHER){
            var links=HomePortals.Links.of(level.getServer());
            for(var p:BlockPos.betweenClosed(base,base.offset(3,4,0)))links.remove(p);
        }
        for(int x=0;x<4;x++)for(int y=0;y<5;y++)if(x==0||x==3||y==0||y==4)level.setBlock(base.offset(x,y,0),Blocks.OBSIDIAN.defaultBlockState(),3);
        var floor=base.offset(1,0,0);var player=player(level,"PortalLighter");player.setPos(Vec3.atBottomCenterOf(floor.offset(0,1,1)));
        var flint=new ItemStack(Items.FLINT_AND_STEEL);player.setItemInHand(InteractionHand.MAIN_HAND,flint);
        flint.useOn(new UseOnContext(level,player,InteractionHand.MAIN_HAND,flint,
            new BlockHitResult(Vec3.atCenterOf(floor).add(0,.5,0),Direction.UP,floor,false)));
        return floor.above();
    }
    private static boolean lit(ServerLevel level,BlockPos at){return level.getBlockState(at).is(Blocks.NETHER_PORTAL);}
    private static DimensionTransition route(Entity traveller,BlockPos portal){
        return ((NetherPortalBlock)Blocks.NETHER_PORTAL).getPortalDestination((ServerLevel)traveller.level(),traveller,portal);
    }
    private static BlockPos landing(GameTestHelper h,DimensionTransition to){
        var at=BlockPos.containing(to.pos());h.assertTrue(lit(to.newLevel(),at),"arrival outside a portal at "+at+" in "+to.newLevel().dimension().location());return at;
    }
    private static ItemEntity drop(ServerLevel level,BlockPos at,int count){
        var item=new ItemEntity(level,at.getX()+.5,at.getY(),at.getZ()+.5,new ItemStack(Items.COPPER_INGOT,count),0,0,0);level.addFreshEntity(item);return item;
    }

    @GameTest(template="test_room",batch=BATCH,timeoutTicks=200)
    public static void homePortalsLightAndKeepToTheirOwnWorld(GameTestHelper h){
        var base=new BlockPos(200_000,100,200_000);var nether=level(h,Level.NETHER);
        var arrivals=new HashMap<HubContent.Home,BlockPos>();var starts=new HashMap<HubContent.Home,BlockPos>();
        for(var home:HubContent.Home.values()){
            var world=level(h,home.dimension);var start=light(world,base);starts.put(home,start);
            h.assertTrue(lit(world,start),home+" did not light");
            var item=drop(world,start,17);var out=route(item,start);
            h.assertTrue(out!=null&&out.newLevel()==nether,home+" did not lead to the Nether");
            var arrival=landing(h,out);
            h.assertTrue(arrivals.values().stream().noneMatch(p->HomePortals.corner(nether,p).equals(HomePortals.corner(nether,arrival))),home+" arrived in another home's portal");
            h.assertTrue(arrivals.values().stream().noneMatch(p->p.closerThan(arrival,4)),home+" arrived crowded against another home's portal: "+arrival+" beside "+arrivals);
            arrivals.put(home,arrival);
            var sent=(ItemEntity)item.changeDimension(out);
            h.assertTrue(item.isRemoved()&&sent!=null&&sent.level()==nether&&sent.getItem().getCount()==17,home+" lost or copied the stack");
            sent.discard();
        }
        // Links survive a restart, and lead back whoever walks through: here a stack that never saw a home world.
        var links=HomePortals.Links.of(nether.getServer());
        var saved=HomePortals.Links.load(links.save(new CompoundTag(),nether.registryAccess()),nether.registryAccess());
        h.assertTrue(saved.byPortal.equals(links.byPortal),"links changed over a save");
        for(var home:HubContent.Home.values()){
            var stranger=drop(nether,arrivals.get(home),3);var back=route(stranger,arrivals.get(home));
            h.assertTrue(back!=null&&back.newLevel().dimension()==home.dimension,home+" portal led to "+(back==null?null:back.newLevel().dimension().location()));
            h.assertTrue(landing(h,back).closerThan(starts.get(home),4),home+" returned far from its portal: "+back.pos());
            stranger.discard();
            var again=drop(level(h,home.dimension),starts.get(home),1);
            h.assertTrue(HomePortals.corner(nether,landing(h,route(again,starts.get(home)))).equals(HomePortals.corner(nether,arrivals.get(home))),home+" opened a second Nether portal");
            again.discard();
            // A border drawn in since then rules out saved partners on both sides, as it does for vanilla's search.
            var world=level(h,home.dimension);var shrunk=new net.minecraft.world.level.border.WorldBorder();shrunk.setSize(1000);
            h.assertTrue(HomePortals.arrival(world,starts.get(home),nether,arrivals.get(home),shrunk).isEmpty(),home+" led outside the Nether's border");
            h.assertTrue(HomePortals.partner(nether,arrivals.get(home),world,world.getWorldBorder()).isPresent()
                &&HomePortals.partner(nether,arrivals.get(home),world,shrunk).isEmpty(),home+" ignored the home border");
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH,timeoutTicks=200)
    public static void portalBuiltInTheNetherLeadsWhereItsTravellerEntered(GameTestHelper h){
        var nether=level(h,Level.NETHER);var server=nether.getServer();var at=light(nether,new BlockPos(40_000,100,-40_000));
        h.assertTrue(lit(nether,at),"the Nether frame did not light");
        // Something with no known home cannot claim it, and never falls into the Hub's void.
        var stray=drop(nether,at,1);var lost=HomePortals.leaving(nether,stray,at);stray.discard();
        h.assertTrue(HubContent.isHubWorld(server)?lost==null:lost==Level.OVERWORLD,"stray led to "+lost);
        // However the player reached the Nether, it remembers their home; dying does not forget it.
        var player=player(nether,"NetherBuilder");
        HomePortals.entered(new PlayerEvent.PlayerChangedDimensionEvent(player,HubContent.Home.OCEAN.dimension,Level.NETHER));
        HomePortals.entered(new PlayerEvent.PlayerChangedDimensionEvent(player,Level.END,Level.NETHER));
        h.assertTrue(player.getPersistentData().getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG).contains("coppermine_nether_from"),"memory would not survive death");
        var back=route(player,at);
        h.assertTrue(back!=null&&back.newLevel().dimension()==HubContent.Home.OCEAN.dimension,"the builder was not sent home");
        landing(h,back);
        // It belongs to the Ocean now, for a visitor from elsewhere too.
        var visitor=player(nether,"NetherVisitor");
        HomePortals.entered(new PlayerEvent.PlayerChangedDimensionEvent(visitor,WildsContent.WILDS,Level.NETHER));
        h.assertTrue(HomePortals.leaving(nether,visitor,at)==HubContent.Home.OCEAN.dimension,"a visitor moved a claimed portal");
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH,timeoutTicks=200)
    public static void mobsRememberTheHomeTheyLeft(GameTestHelper h){
        var wilds=level(h,WildsContent.WILDS);var nether=level(h,Level.NETHER);var start=light(wilds,new BlockPos(-240_000,140,240_000));
        var pig=EntityType.PIG.create(wilds);pig.setPos(Vec3.atBottomCenterOf(start));pig.setCustomName(Component.literal("Voyager"));wilds.addFreshEntity(pig);
        var there=pig.changeDimension(route(pig,start));
        h.assertTrue(there!=null&&there.level()==nether,"the mob did not reach the Nether");
        var other=light(nether,new BlockPos(-40_000,100,40_000));
        there.setPos(Vec3.atBottomCenterOf(other));
        var home=there.changeDimension(route(there,other));
        h.assertTrue(home!=null&&home.level()==wilds&&home.hasCustomName()&&there.isRemoved()&&pig.isRemoved(),"the mob did not come home once, intact");
        home.discard();h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH,timeoutTicks=200)
    public static void ordinaryOverworldPortalsKeepTheirWorld(GameTestHelper h){
        var overworld=level(h,Level.OVERWORLD);var wilds=level(h,WildsContent.WILDS);var nether=level(h,Level.NETHER);
        var base=new BlockPos(280_000,100,-280_000);var start=light(overworld,base);
        h.assertTrue(lit(overworld,start),"the Overworld frame did not light");
        var item=drop(overworld,start,1);var arrival=landing(h,route(item,start));item.discard();
        // A portal from before links were kept has no record. A Wilds portal at the same place must still leave it alone.
        HomePortals.Links.of(nether.getServer()).byPortal.clear();
        var wild=light(wilds,base);var walker=drop(wilds,wild,1);var second=landing(h,route(walker,wild));walker.discard();
        h.assertTrue(!HomePortals.corner(nether,second).equals(HomePortals.corner(nether,arrival)),"the Wilds took over the Overworld's Nether portal");
        var back=drop(nether,arrival,1);var out=route(back,arrival);back.discard();
        h.assertTrue(out.newLevel()==overworld&&landing(h,out).closerThan(start,4),"the Overworld portal led elsewhere");
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH,timeoutTicks=200)
    public static void otherPackWorldsStillRefuseNetherPortals(GameTestHelper h){
        for(var key:List.of(MonsterArena.DIMENSION,ProvingGround.DIMENSION,DungeonContent.WORLD,Level.END))
            h.assertTrue(!HomePortals.lights(key),key.location()+" would light a portal");
        var proving=level(h,ProvingGround.DIMENSION);var base=new BlockPos(20_000,100,20_000);
        h.assertTrue(!lit(proving,light(proving,base)),"the Proving Ground lit a portal");
        for(var p:BlockPos.betweenClosed(base,base.offset(3,4,0)))proving.setBlock(p,Blocks.AIR.defaultBlockState(),18);
        h.succeed();
    }

    @GameTest(template="test_room",batch=BATCH,timeoutTicks=200)
    public static void trainTracksReachBothSidesOfAHomePortal(GameTestHelper h){
        var sky=level(h,HubContent.Home.SKY.dimension);var nether=level(h,Level.NETHER);
        var start=light(sky,new BlockPos(-320_000,100,-320_000));
        var there=PortalTrackProvider.getOtherSide(sky,new BlockFace(start.south(),Direction.NORTH));
        h.assertTrue(there!=null&&there.level()==nether,"no track exit in the Nether");
        var back=PortalTrackProvider.getOtherSide(nether,there.face());
        h.assertTrue(back!=null&&back.level()==sky,"the track back left the home world: "+(back==null?null:back.level().dimension().location()));
        h.assertTrue(back.face().getPos().closerThan(start,5),"the track came out far away at "+back.face().getPos());
        h.succeed();
    }
}
