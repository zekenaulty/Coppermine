package dev.zythis.coppermine;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Keep the hand saw, its catch and the side wheel. All coordinates face into the lot. */
final class SawmillLayout {
    private SawmillLayout() {}

    static void add(WorkshopPlan.Builder b, int stage) {
        b.routes = new WorkshopRoutes.Source(SawmillJobs::jobs);
        var barrel = Blocks.BARREL.defaultBlockState();
        var pipe = SolarThermalContent.CONDUIT.get().defaultBlockState();
        b.part(1, 1, 0, barrel.setValue(BlockStateProperties.FACING, Direction.NORTH), "Street feed barrel");
        b.part(1, 1, 1, pipe, "Meter raw timber into the saw");
        // A direct loop can leave a cut waiting on the Depot while another is stuck in the saw.
        b.part(1, 2, 3, pipe, "Lift and reclaim stripped timber");
        b.part(1, 3, 3, barrel.setValue(BlockStateProperties.FACING, Direction.EAST), "Stripped return buffer");
        b.part(1, 2, 2, pipe, "Return stripped timber to the saw");
        b.part(1, 1, 4, pipe, "Collect the selected cut from the Depot");
        b.part(1, 1, 5, barrel.setValue(BlockStateProperties.FACING, Direction.WEST), "Finished timber barrel");
        if (stage < 3) return;
        WorkshopArchitecture.front(b, VillageBlueprint.SAWMILL);
        // Leave (2,1,5) clear for the crew bay post. A Builder can face the table from (3,1,6).
        b.part(1, 1, 6, pipe, "Send surplus boards to the building drawer");
        b.part(2, 1, 6, ProjectTableContent.BLOCK.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), "Building order table", "facing");
        if (stage < 4) return;
        b.part(0, 1, 5, pipe, "Take surplus logs from the crew drawer");
        b.part(0, 1, 4, pipe, "Carry logs to the outlet crossing");
        b.part(1, 2, 4, pipe, "Lift logs onto the return line");
        b.part(1, 2, 1, pipe, "Carry logs above the inlet");
        b.part(1, 2, 0, pipe, "Refill the street barrel");
    }
}
