package dev.zythis.coppermine;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Leave the original trough, proof plate, stop and water race in service at every stage. */
final class WashHouseLayout {
    private WashHouseLayout() {}

    static void add(WorkshopPlan.Builder b, int stage) {
        b.routes = WashHouseJobs.SOURCE;
        var barrel = Blocks.BARREL.defaultBlockState();
        var pipe = SolarThermalContent.CONDUIT.get().defaultBlockState();
        b.part(1, 1, 4, barrel.setValue(BlockStateProperties.FACING, Direction.SOUTH), "Wash stock at the rear");
        b.part(1, 1, 3, pipe, "Supply the wet Depot");
        b.part(1, 1, 1, pipe, "Split wet goods from the side catches");
        b.part(1, 1, 0, barrel.setValue(BlockStateProperties.FACING, Direction.NORTH), "Wet goods at the street");
        b.part(0, 1, 1, barrel.setValue(BlockStateProperties.FACING, Direction.EAST), "Side catches beside the stop");
        if (stage < 3) return;
        // Second receiver on the same exit. Leave the street barrel's underside free for the player's link.
        b.part(1, 2, 1, pipe, "Give side catches a second exit");
        b.part(0, 2, 1, barrel.setValue(BlockStateProperties.FACING, Direction.EAST), "Upper relief barrel");
        WorkshopArchitecture.front(b, VillageBlueprint.WASH_HOUSE);
    }
}
