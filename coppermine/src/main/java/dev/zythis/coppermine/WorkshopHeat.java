package dev.zythis.coppermine;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import com.simibubi.create.content.processing.recipe.HeatCondition;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

/** Shared heat semantics for a station and the workers using its basin. */
public final class WorkshopHeat {
    private WorkshopHeat(){}
    static String requirement(HeatCondition condition) {
        return switch (condition) {
            case HEATED -> "Kindled heat";
            case SUPERHEATED -> "Seething heat";
            case NONE -> "no heat";
        };
    }
    public static HeatLevel below(Level level,BlockPos station){return at(level,station.below());}
    public static HeatLevel kilnBelow(Level level,BlockPos station){
        var pos=station.below();var heat=at(level,pos);
        if(heat.isAtLeast(HeatLevel.KINDLED)||level==null||!level.isLoaded(pos))return heat;
        if(level.getBlockState(pos).is(Blocks.LAVA))return HeatLevel.KINDLED;
        return level.getBlockEntity(pos) instanceof KilnHeatProvider provider&&provider.suppliesHeat()?HeatLevel.KINDLED:heat;
    }
    public static HeatLevel at(Level level,BlockPos pos){
        if(level==null||!level.isLoaded(pos))return HeatLevel.NONE;
        var be=level.getBlockEntity(pos);
        if(be instanceof SolarHearthEntity hearth)return hearth.isPaused()?HeatLevel.NONE:hearth.heatLevel();
        if(be instanceof SolarHeatReceiverEntity solar)return solar.isPaused()?HeatLevel.NONE:solar.heatLevel();
        var state=level.getBlockState(pos);
        // Preserve Create basin progression: lava can fire a fan kiln without alloying brass in a basin.
        return BasinBlockEntity.getHeatLevelOf(state);
    }
}
