package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Stage II shaft trains. Each one plugs into the starter crank position, leaving its machine in place. */
final class WorkshopDrives {
    private WorkshopDrives() {}

    static void add(WorkshopPlan.Builder b, VillageBlueprint family) {
        switch (family) {
            case PRESS_HOUSE -> {
                sideWheel(b, 3);
                b.proof(1, 3, 2, "pressing");
            }
            case SAWMILL -> {
                sideWheel(b, 1);
                b.proof(1, 1, 2, "sawing");
            }
            case MIX_HOUSE -> {
                mixer(b);
                b.proof(1, 1, 2, "mixing");
            }
            default -> throw new IllegalArgumentException("No side or mixer drive for " + family);
        }
    }

    // The same pair of small gears steps up to the press or down to the saw at 1:1.
    // Flow toward the door and one reversal carry the cut log to the original rear Depot.
    private static void sideWheel(WorkshopPlan.Builder b, int height) {
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        var cog = AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        b.part(2, height, 2, shaft, "Shaft across doorway", "axis");
        b.part(3, height, 2, cog, "Small cog across doorway", "axis");
        b.part(3, 2, 2, cog, "Small cog across doorway", "axis");
        b.part(4, 2, 2, shaft, "Shaft across doorway", "axis");
        b.wheel(5, 2, 2, Direction.WEST, Direction.NORTH);
    }

    // Looking from the back, two large-to-small diagonal meshes give 8 -> 16 -> 32 RPM.
    // Stack the intermediate cogs on one vertical axle outside the rear corner post.
    private static void mixer(WorkshopPlan.Builder b) {
        var cog = AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        var large = AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        b.symbol(2, 2, 2, 'G', cog);
        b.symbol(2, 2, 3, 'G', cog);
        b.part(3, 2, 4, large, "Large cog, vertical axle", "axis");
        b.symbol(3, 3, 4, 'G', cog);
        b.part(4, 3, 5, large, "Large cog, vertical axle", "axis");
        b.symbol(4, 2, 5, 'v', AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        b.symbol(4, 2, 6, 's', AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        b.wheel(4, 2, 7, Direction.SOUTH, Direction.WEST);
    }
}
