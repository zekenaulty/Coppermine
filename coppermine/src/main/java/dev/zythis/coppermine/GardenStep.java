package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Instructions for one planting column. Inspection still checks both original cells. */
public enum GardenStep {
    DIRT("Place dirt, then till it"),
    PAVED("Replace with dirt, then till it"),
    TILL("Till with a hoe, then plant"),
    SAND("Use soul sand under Nether wart"),
    CLEAR("Clear the space above the bed"),
    PLANT("Plant a crop on the farmland"),
    WART("Plant Nether wart on the soul sand"),
    WAIT("Let the crop ripen"),
    READY("Ripe · leave in place for inspection");

    public final String hint;

    GardenStep(String hint) { this.hint = hint; }

    public static boolean isBed(char symbol) { return symbol == 'O' || symbol == 'C'; }

    // Progress can show prepared soil before planting. The original inspection score stays separate.
    public static boolean prepared(Level level, BlockPos soil) {
        return level.getBlockState(soil).is(level.dimensionType().ultraWarm() ? Blocks.SOUL_SAND : Blocks.FARMLAND);
    }

    static String instruction(Level level, BlockPos pos, char symbol) {
        var soil = symbol == 'O' ? pos : pos.below();
        return at(level, soil).hint + " at " + soil.toShortString();
    }

    public static GardenStep at(Level level, BlockPos soil) {
        return next(level.getBlockState(soil), level.getBlockState(soil.above()), level.dimensionType().ultraWarm());
    }

    static GardenStep next(BlockState soil, BlockState plant, boolean hot) {
        if (hot) {
            if (!soil.is(Blocks.SOUL_SAND)) return SAND;
            if (plant.is(Blocks.NETHER_WART)) return plant.getValue(NetherWartBlock.AGE) == 3 ? READY : WAIT;
        } else {
            if (soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.DIRT_PATH))
                return plant.isAir() ? TILL : CLEAR;
            if (!soil.is(Blocks.FARMLAND)) return soil.isAir() ? DIRT : PAVED;
            if (plant.getBlock() instanceof CropBlock crop) return crop.isMaxAge(plant) ? READY : WAIT;
        }
        if (!plant.isAir()) return CLEAR;
        return hot ? WART : PLANT;
    }
}
