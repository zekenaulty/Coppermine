package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.level.SleepFinishedTimeEvent;
import java.util.List;
import java.util.Set;

/**
 * The Sky Island, Stone Block and Ocean World types: each gets the same small start at spawn when the world is
 * created. The Copperline Hub type builds a protected plaza instead, and each team's start in a home dimension
 * (see {@link HubContent}). The Nether, End, and Wilds follow the world's difficulty. Natural hostile spawns are
 * suppressed in the Overworld and the other home dimensions.
 */
@EventBusSubscriber(modid="coppermine")
public final class WorldStarts {
    private WorldStarts(){}
    public enum Kind{SKY,STONE,OCEAN,WILDS}
    /** Standing height of every start. */
    public static final int START_Y=64;

    /** Which Copperline world type a superflat Overworld is, by its layers; null for anything else. */
    static Kind kindOf(ServerLevel level){
        if(!(level.getChunkSource().getGenerator() instanceof FlatLevelSource flat))return null;
        var info=flat.settings().getLayersInfo();
        if(info.isEmpty())return flat.settings().getBiome().is(net.minecraft.world.level.biome.Biomes.THE_VOID)?null:Kind.SKY; // the void biome marks the hub
        int height=0;boolean water=false;
        for(var layer:info){height+=layer.getHeight();if(layer.getBlockState().is(Blocks.WATER))water=true;}
        if(water)return Kind.OCEAN;
        return height>=300?Kind.STONE:null;
    }

    /** True where players must arrive on the placed spawn rather than vanilla's scattered surface search. */
    public static boolean exactSpawn(ServerLevel level){return level.dimension()==Level.OVERWORLD&&(kindOf(level)!=null||HubContent.isHub(level));}

    @SubscribeEvent
    static void createSpawn(LevelEvent.CreateSpawnPosition event){
        if(!(event.getLevel() instanceof ServerLevel level)||level.dimension()!=Level.OVERWORLD)return;
        var kind=kindOf(level);if(kind==null&&!HubContent.isHub(level))return;
        boolean village=false;
        if((kind==Kind.SKY||kind==Kind.OCEAN)&&level.structureManager().shouldGenerateStructures()
                && ExplorationSites.environment(level.getChunkSource().getGenerator())==kind){
            village=NearbyVillagePlacement.createSpawnVillage(level,NearbyVillagePlacement.commons(level,new BlockPos(0,START_Y,0),kind));
        }
        var spawn=kind==null?HubBuilder.build(level,new BlockPos(0,START_Y,0)):build(level,new BlockPos(0,START_Y,0),kind);
        if(village) VillageLandfall.connect(level,spawn);
        event.getSettings().setSpawn(spawn,kind==null || village?180f:0f);
        event.setCanceled(true); // skip vanilla's surface search: there is no surface in the sky or inside the stone
    }

    /** Builds the start around {@code o} (the standing level) and returns the spawn point. See {@link StartBuilder}. */
    public static BlockPos build(ServerLevel l,BlockPos o,Kind kind){return StartBuilder.build(l,o,kind);}

    // Vanilla posts this only after the dimension's sleep threshold and daylight-cycle check.
    // The Wilds reads the Overworld clock, but DerivedLevelData ignores its own setDayTime call.
    @SubscribeEvent(priority=EventPriority.LOWEST)
    static void wildsMorning(SleepFinishedTimeEvent event){
        if(!(event.getLevel() instanceof ServerLevel level)||event.getNewTime()<=level.getDayTime())return;
        var overworld=level.getServer().overworld();
        var wilds=level.getServer().getLevel(WildsContent.WILDS);
        if(wilds==null||!(wilds.getLevelData() instanceof DerivedLevelData)||(level!=wilds&&level!=overworld))return;
        if(level==wilds)overworld.setDayTime(event.getNewTime());

        // Each dimension checks deep sleepers before refreshing daylight. Wake the other group
        // with the same dawn, or its pending sleep can advance the shared clock a second day.
        var other=level==wilds?overworld:wilds;
        var sleepers=other.getPlayers(player->player.isSleeping());
        if(sleepers.isEmpty())return;
        for(var player:sleepers)player.stopSleepInBed(false,false);
        other.updateSleepingPlayerList();
    }

    // ---------------- a peaceful Overworld ----------------
    /** Spawns a player or command asked for still happen; nothing hostile arrives on its own. */
    private static final Set<MobSpawnType> REQUESTED=Set.of(MobSpawnType.SPAWN_EGG,MobSpawnType.COMMAND,MobSpawnType.BUCKET,MobSpawnType.DISPENSER);
    static boolean peacefulDimension(net.minecraft.resources.ResourceKey<Level> dimension){
        return dimension==Level.OVERWORLD||dimension!=WildsContent.WILDS&&HubContent.Home.of(dimension)!=null;
    }
    @SubscribeEvent
    static void peaceful(FinalizeSpawnEvent event){
        var dim=event.getLevel().getLevel().dimension();
        if(peacefulDimension(dim)&&event.getEntity() instanceof Enemy&&!REQUESTED.contains(event.getSpawnType()))
            BlockedSpawns.block(event);
    }

    /**
     * A hostile rider that the old spawn leak saved with a home chicken (#388): not named or otherwise kept, riding a
     * chicken marked as a jockey, in a peaceful home. Jockeys in the Wilds, Nether and End, named ones, and mobs carried
     * in carts or boats are left alone.
     */
    static boolean strayJockey(Entity rider,ResourceKey<Level> dimension){
        return rider instanceof Mob mob&&rider instanceof Enemy&&!mob.isPersistenceRequired()
            &&rider.getVehicle() instanceof Chicken chicken&&chicken.isChickenJockey()&&peacefulDimension(dimension);
    }
    /** Drops such a rider when its chunk loads; its chicken stays, an ordinary chicken again. */
    @SubscribeEvent
    static void strayJockeyLoaded(EntityJoinLevelEvent event){
        if(!event.loadedFromDisk()||event.getLevel().isClientSide()||!strayJockey(event.getEntity(),event.getLevel().dimension()))return;
        BlockedSpawns.letGo(event.getEntity());
        event.setCanceled(true);
    }
}
