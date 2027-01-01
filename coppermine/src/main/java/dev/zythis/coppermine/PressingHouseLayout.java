package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** From II on the original wheel carries two heads. Offsets face into a south-facing lot. */
final class PressingHouseLayout {
    private PressingHouseLayout() {}

    static void add(WorkshopPlan.Builder b, int stage) {
        b.routes = new WorkshopRoutes.Source(PressingHouseJobs::jobs, PressingHouseJobs::pattern,
            PressingHouseJobs::basinProduct, WorkshopClockmaker::installed,
            ClockmakerLine::targets, ClockmakerLine::shafts);
        var stone = Blocks.STONE_BRICKS.defaultBlockState();
        for (int r = -2; r < 0; r++) for (int d = 0; d <= 3; d++) {
            b.symbol(r, 0, d, 'F', stone);
            b.trim(r, 4, d, Blocks.BRICKS.defaultBlockState(), "Forge eave",
                List.of(Blocks.STONE_BRICKS));
        }
        for (int d : new int[]{0, 3}) for (int y = 1; y <= 3; y++)
            b.trim(-2, y, d, y == 2 ? Blocks.BRICKS.defaultBlockState() : stone,
                "Masonry pier", List.of(Blocks.POLISHED_ANDESITE));
        b.symbol(-1, 0, 4, 'F', stone);

        // A completed I may already have a hot Basin. Move it by hand before fitting the Depot.
        b.symbol(1, 0, 2, 'F', stone);
        b.symbol(1, 1, 2, 'D', AllBlocks.DEPOT.getDefaultState());
        b.part(0, 3, 2, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X),
            "Continue the Depot shaft across the aisle", "axis");
        b.symbol(-1, 3, 2, 'H', AllBlocks.MECHANICAL_PRESS.getDefaultState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        b.symbol(-1, 2, 2, 'A', Blocks.AIR.defaultBlockState());
        b.symbol(-1, 1, 2, 'V', AllBlocks.BASIN.getDefaultState());
        b.symbol(-1, 0, 2, 'Z', stage == 2 ? stone : SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        b.proof(-1, 3, 2, "compacting");

        var barrel = Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH);
        var pipe = SolarThermalContent.CONDUIT.get().defaultBlockState();
        b.part(2, 1, 2, barrel, "Sheet stock and returns");
        b.part(2, 1, 3, pipe, "Take ingots and return sheets");
        b.part(1, 1, 3, pipe, "Supply the Depot and collect pressed sheets");
        b.part(-1, 1, 4, barrel.setValue(BlockStateProperties.FACING, Direction.SOUTH), "Basin stock");
        b.part(-1, 1, 3, pipe, "Meter ingredients into the Basin");
        b.part(-1, 1, 1, pipe, "Collect compacted blocks");
        b.part(-1, 1, 0, barrel, "Finished blocks");
        if (stage < 3) return;

        b.part(1, 1, 1, pipe, "Send Copper Sheets to the Project Table");
        b.part(2, 1, 1, pipe, "Supply the back of the order table");
        b.part(2, 1, 0, ProjectTableContent.BLOCK.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST), "Conduit order table", "facing");
        b.part(2, 2, 0, pipe, "Lift crafted conduits to the top barrel");
        b.part(2, 3, 0, barrel, "Finished conduits");
        // Pair of stepped hammer heads, with a lit inspection slot above each press.
        for (int center : new int[]{-1, 1}) {
            for (int d = 0; d < 4; d++) {
                b.trim(center, 5, d, d == 0 ? Blocks.SHROOMLIGHT.defaultBlockState() : Blocks.GLASS.defaultBlockState(),
                    d == 0 ? "Press light" : "Roof light", List.of());
                b.trim(center, 6, d, Blocks.BRICKS.defaultBlockState(), "Forge ridge", List.of(Blocks.STONE_BRICKS));
            }
        }
        for (int r = -2; r <= 2; r += 2) for (int d = 0; d < 4; d++)
            b.trim(r, 5, d, stone, "Forge cornice", List.of(Blocks.POLISHED_ANDESITE));
    }
}
