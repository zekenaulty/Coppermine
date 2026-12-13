package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import java.util.List;
import java.util.Set;

/**
 * The Sky Island, Stone Block and Ocean World types: each gets the same small start at spawn when the world is
 * created. The Copperline Hub type builds a protected plaza instead, and each team's start in a home dimension
 * (see {@link HubContent}). In every world type the Overworld (and every home dimension) is peaceful: monsters do not spawn there, while the Nether,
 * the End and the Wilds follow the world's difficulty.
 */
@EventBusSubscriber(modid="mycraft")
public final class WorldStarts {
    private WorldStarts(){}
    public enum Kind{SKY,STONE,OCEAN}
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
        var spawn=kind==null?HubBuilder.build(level,new BlockPos(0,START_Y,0)):build(level,new BlockPos(0,START_Y,0),kind);
        event.getSettings().setSpawn(spawn,kind==null?180f:0f);
        event.setCanceled(true); // skip vanilla's surface search: there is no surface in the sky or inside the stone
    }

    /** Builds the start around {@code o} (the standing level) and returns the spawn point. See {@link StartBuilder}. */
    public static BlockPos build(ServerLevel l,BlockPos o,Kind kind){return StartBuilder.build(l,o,kind);}

    // ---------------- a peaceful Overworld ----------------
    /** Spawns a player or command asked for still happen; nothing hostile arrives on its own. */
    private static final Set<MobSpawnType> REQUESTED=Set.of(MobSpawnType.SPAWN_EGG,MobSpawnType.COMMAND,MobSpawnType.BUCKET,MobSpawnType.DISPENSER);
    @SubscribeEvent
    static void peaceful(FinalizeSpawnEvent event){
        var dim=event.getLevel().getLevel().dimension();
        if((dim==Level.OVERWORLD||HubContent.Home.of(dim)!=null)&&event.getEntity() instanceof Enemy&&!REQUESTED.contains(event.getSpawnType()))
            event.setSpawnCancelled(true);
    }
}
