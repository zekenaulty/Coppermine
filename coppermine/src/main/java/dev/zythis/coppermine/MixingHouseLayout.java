package dev.zythis.coppermine;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Preserve the starter Basin, both aisles and the service space below its heat socket. */
final class MixingHouseLayout {
    private MixingHouseLayout() {}

    static void add(WorkshopPlan.Builder b, int stage) {
        b.routes = MixingHouseJobs.SOURCE;
        var barrel = Blocks.BARREL.defaultBlockState();
        var pipe = SolarThermalContent.CONDUIT.get().defaultBlockState();
        b.part(1, 1, 4, barrel.setValue(BlockStateProperties.FACING, Direction.SOUTH), "Mixing stock at the rear");
        b.part(1, 1, 3, pipe, "Meter complete portions into the Basin");
        b.part(1, 1, 1, pipe, "Collect finished batches");
        b.part(1, 1, 0, barrel.setValue(BlockStateProperties.FACING, Direction.NORTH), "Finished goods at the street");
        if (stage < 3) return;

        // The direct drawing supplies heat. An upgrade can retain an earlier floor or heater.
        b.floor(1, 2, 'Z', SolarThermalContent.HEARTH.get().defaultBlockState());
        WorkshopArchitecture.front(b, VillageBlueprint.MIX_HOUSE);
    }
}
