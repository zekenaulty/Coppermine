package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.feature.EndPlatformFeature;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.*;

/** Native portals and credits stay in charge. Only a missing or unsafe respawn needs a home fallback. */
@EventBusSubscriber(modid="coppermine")
public final class EndJourney {
    private static final String RETURN="coppermine_end_home",NOTICE="coppermine_end_return_notice";
    record HomeAddress(ResourceKey<Level> dimension,BlockPos pos){}
    private EndJourney(){}

    private static CompoundTag saved(Player player){
        var root=player.getPersistentData();
        if(!root.contains(Player.PERSISTED_NBT_TAG,10))root.put(Player.PERSISTED_NBT_TAG,new CompoundTag());
        return root.getCompound(Player.PERSISTED_NBT_TAG);
    }
    private static HomeAddress address(HubContent.Homestead h){return new HomeAddress(h.home().dimension,h.pos());}
    private static HubContent.Homestead respawnHome(ServerPlayer player){
        var kind=HubContent.Home.of(player.getRespawnDimension());
        return kind==null?null:HubContent.homeOf(player,kind);
    }
    static void rememberHome(ServerPlayer player){
        var h=respawnHome(player);if(h==null)h=HubContent.homeOf(player);
        var home=h==null?new HomeAddress(Level.OVERWORLD,player.server.overworld().getSharedSpawnPos()):address(h);
        var data=new CompoundTag();data.putString("Dimension",home.dimension().location().toString());
        data.putLong("Pos",home.pos().asLong());data.putUUID("Owner",HubContent.owner(player));saved(player).put(RETURN,data);
    }
    @SubscribeEvent static void changed(PlayerEvent.PlayerChangedDimensionEvent event){
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        // A visit from the End is neither a homecoming nor a new expedition.
        if(event.getFrom()==FoldGallery.DIMENSION||event.getTo()==FoldGallery.DIMENSION)return;
        if(event.getTo()==Level.END)rememberHome(player);
        if(event.getFrom()==Level.END&&event.getTo()!=Level.END&&event.getTo()!=MonsterArena.DIMENSION)Copperline.record(player,"journey/returned");
        deliverNotice(player);
    }
    @SubscribeEvent static void respawned(PlayerEvent.PlayerRespawnEvent event){
        if(event.getEntity() instanceof ServerPlayer player){
            if(event.isEndConquered()&&player.level().dimension()!=Level.END)Copperline.record(player,"journey/returned");
            deliverNotice(player);
        }
    }
    @SubscribeEvent static void cloned(PlayerEvent.Clone event){
        var previous=saved(event.getOriginal());var next=saved(event.getEntity());
        if(previous.contains(RETURN,10))next.put(RETURN,previous.getCompound(RETURN).copy());
        if(previous.contains(NOTICE,8))next.putString(NOTICE,previous.getString(NOTICE));
    }
    private static void deliverNotice(ServerPlayer player){
        var data=saved(player);if(!data.contains(NOTICE,8))return;
        player.sendSystemMessage(Component.literal(data.getString(NOTICE)));data.remove(NOTICE);
    }
    private static List<HomeAddress> candidates(ServerPlayer player){
        var homes=new LinkedHashSet<HomeAddress>();var match=respawnHome(player);if(match!=null)homes.add(address(match));
        var entry=saved(player).getCompound(RETURN);
        if(entry.hasUUID("Owner")&&entry.getUUID("Owner").equals(HubContent.owner(player))){
            var id=ResourceLocation.tryParse(entry.getString("Dimension"));
            if(id!=null){
                var dimension=ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,id);
                var kind=HubContent.Home.of(dimension);
                // A receipt cannot retain access to a previous team's home.
                if(kind!=null&&HubContent.homeOf(player,kind)!=null||dimension==Level.OVERWORLD)
                    homes.add(new HomeAddress(dimension,BlockPos.of(entry.getLong("Pos"))));
            }
        }
        var active=HubContent.homeOf(player);if(active!=null)homes.add(address(active));
        for(var kind:HubContent.Home.values()){var h=HubContent.homeOf(player,kind);if(h!=null)homes.add(address(h));}
        homes.add(new HomeAddress(Level.OVERWORLD,player.server.overworld().getSharedSpawnPos()));
        return List.copyOf(homes);
    }
    private static boolean safe(ServerLevel level,BlockPos pos){
        return level.getWorldBorder().isWithinBounds(pos)&&HubContent.safeHome(level,pos)
            &&!level.getBlockState(pos).is(BlockTags.FIRE)&&!level.getBlockState(pos.above()).is(BlockTags.FIRE);
    }
    /** Searches around the address's floor, never the Stoneworld roof or another plot's surface. */
    static BlockPos nearby(ServerLevel level,BlockPos preferred){
        for(int radius=0;radius<=12;radius++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
            if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
            for(int dy:new int[]{0,1,-1,2,-2,3,-3,4,-4}){
                var candidate=preferred.offset(dx,dy,dz);
                if(candidate.getY()<=level.getMinBuildHeight()||candidate.getY()+2>=level.getMaxBuildHeight())continue;
                if(safe(level,candidate))return candidate;
            }
        }
        return null;
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void returnHome(PlayerRespawnPositionEvent event){
        var player=(ServerPlayer)event.getEntity();var current=event.getDimensionTransition();
        var replacement=resolve(player,current,event.isFromEndFight(),current!=event.getOriginalDimensionTransition());
        if(replacement!=current){event.setDimensionTransition(replacement);event.setCopyOriginalSpawnPosition(true);}
    }
    public static DimensionTransition resolveEndExit(ServerPlayer player,DimensionTransition current){
        return resolve(player,current,true,false);
    }
    private static DimensionTransition resolve(ServerPlayer player,DimensionTransition current,boolean fromEnd,boolean overridden){
        boolean pack=WorldStarts.exactSpawn(player.server.overworld())||HubContent.homeOf(player)!=null;
        if(!pack)return current;
        boolean explicit=player.getRespawnPosition()!=null||overridden;
        // Vanilla already validated beds and anchors, including their partial-height standing positions.
        if(explicit&&!current.missingRespawnBlock()&&(!player.isRespawnForced()||safe(current.newLevel(),BlockPos.containing(current.pos()))))return current;
        for(var home:candidates(player)){
            var level=player.server.getLevel(home.dimension());if(level==null)continue;
            var pos=nearby(level,home.pos());if(pos==null)continue;
            saved(player).putString(NOTICE,"Your bed or arrival was unavailable. Returning to safe ground at "+pos.toShortString()+" in "+home.dimension().location()+".");
            return new DimensionTransition(level,Vec3.atBottomCenterOf(pos),Vec3.ZERO,current.yRot(),0,current.postDimensionTransition());
        }
        // An uninhabitable home must not send an End traveller into the void, water or the stone roof.
        // Keep that traveller on the ordinary End platform; do not grant End access to a new player.
        if(fromEnd||player.level().dimension()==Level.END){
            var end=player.server.getLevel(Level.END);if(end==null)return current;
            var platform=ServerLevel.END_SPAWN_POINT.below();EndPlatformFeature.createEndPlatform(end,platform,true);
            saved(player).putString(NOTICE,"No safe home landing remains. Waiting on the End arrival platform; restore your bed or a home arrival before returning.");
            return new DimensionTransition(end,Vec3.atBottomCenterOf(platform),Vec3.ZERO,90,0,current.postDimensionTransition());
        }
        return current;
    }
    /** Gates choose a home fallback without silently replacing a player's chosen bed or respawn anchor. */
    static void setHomeRespawn(ServerPlayer player,ResourceKey<Level> dimension,BlockPos pos){
        if(player.getRespawnPosition()==null||player.isRespawnForced())player.setRespawnPosition(dimension,pos,0,true,false);
    }
}
