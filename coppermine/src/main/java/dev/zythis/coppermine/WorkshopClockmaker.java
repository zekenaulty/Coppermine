package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.DirectionalAxisKineticBlock;
import com.simibubi.create.content.kinetics.deployer.DeployerBlockEntity;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** An optional three-hand cell. The shared water wheel supplies all five machines. */
final class WorkshopClockmaker {
    private WorkshopClockmaker() {}

    private static final class Layout {
        static final ConstructionPlan PLAN = build();
    }

    static ConstructionPlan plan() { return Layout.PLAN; }

    private static ConstructionPlan.Cell part(int right, int y, int depth, BlockState state,
                                               String description, String... properties) {
        return new ConstructionPlan.Cell(new BlockPos(-right, y, depth), state.isAir() ? 'A' : (char) 0, state,
            Set.of(properties), description, WorkshopStorage.options(state), null,
            state.is(Blocks.STONE_BRICKS) || state.is(Blocks.BRICKS) || state.is(Blocks.GLASS));
    }

    private static ConstructionPlan build() {
        var cells = new ArrayList<ConstructionPlan.Cell>();
        var pipe = SolarThermalContent.CONDUIT.get().defaultBlockState();
        var barrel = Blocks.BARREL.defaultBlockState();
        var axis = DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE;
        var hand = AllBlocks.DEPLOYER.getDefaultState()
            .setValue(BlockStateProperties.FACING, Direction.DOWN).setValue(axis, true);
        for (int r = 4; r <= 6; r++) {
            for (int d = 4; d <= 7; d++) cells.add(new ConstructionPlan.Cell(
                new BlockPos(-r, 0, d), 'b', Blocks.COBBLESTONE.defaultBlockState(), Set.of()));
            for (int d = 3; d <= 7; d++) cells.add(part(r, 4, d,
                (r == 5 && d > 3 && d < 7 ? Blocks.GLASS : Blocks.BRICKS).defaultBlockState(), "Bench canopy"));
        }
        for (int d : new int[]{3, 7}) for (int y = 1; y <= 3; y++)
            cells.add(part(4, y, d, Blocks.STONE_BRICKS.defaultBlockState(), "Bench upright"));

        for (int d = 4; d <= 6; d++) {
            for (int y = 1; y <= 2; y++)
                cells.add(part(4, y, d, Blocks.AIR.defaultBlockState(), "Keep the service aisle clear"));
            cells.add(part(5, 1, d, AllBlocks.DEPOT.getDefaultState(), "Depot for work in progress"));
            cells.add(part(5, 2, d, Blocks.AIR.defaultBlockState(), "Leave room for the hand"));
            cells.add(part(5, 3, d, hand, "Deployer down, axle across the doorway", "facing", axis.getName()));
            cells.add(part(6, 1, d, pipe, "Move the work between Depots"));
            cells.add(part(6, 3, d, pipe, "Power and stock the hand"));
        }
        cells.add(part(6, 2, 5, barrel.setValue(BlockStateProperties.FACING, Direction.EAST), "Sheets, parts and returns"));
        cells.add(part(6, 1, 7, barrel.setValue(BlockStateProperties.FACING, Direction.SOUTH), "Mechanisms and salvage"));
        cells.add(part(6, 3, 3, AllBlocks.SHAFT.getDefaultState()
            .setValue(BlockStateProperties.AXIS, Direction.Axis.Z), "Shaft toward the rear", "axis"));
        cells.add(part(6, 3, 2, pipe, "Turn toward the hands"));
        cells.add(part(6, 2, 2, pipe, "Take power upward from the outside hub"));
        return new ConstructionPlan("Clockmaker's bench", WorkshopDrive.fit(cells, true));
    }

    /** Allow the commissioning plan before the first shaft connection, even on a stopped wheel. */
    static boolean installed(ServerLevel level, WorkshopLot lot) {
        return structureIssue(level, lot).isEmpty();
    }

    private static String structureIssue(ServerLevel level, WorkshopLot lot) {
        for (var cell : plan().oriented(lot.forward())) {
            var pos = lot.ground().offset(cell.offset());
            if (!level.hasChunkAt(pos)) return "Load the bench at " + pos.toShortString() + ".";
            if (!cell.matches(level, pos)) return pos.toShortString() + " · " + cell.guide(level, pos);
        }
        return "";
    }

    static boolean ready(ServerLevel level, WorkshopLot lot) {
        return issue(level, lot).isEmpty();
    }

    static String issue(ServerLevel level, WorkshopLot lot) {
        String structure = structureIssue(level, lot);
        if (!structure.isEmpty()) return structure;
        String drive = WorkshopDrive.issue(level, lot, VillageBlueprint.PRESS_HOUSE);
        if (!drive.isEmpty()) return drive;
        var pressAt = WorkshopPlan.anchor(lot, VillageBlueprint.PRESS_HOUSE);
        if (!(level.getBlockEntity(pressAt) instanceof MechanicalPressBlockEntity press)) return "Check the press hub.";
        for (int d = 4; d <= 6; d++) {
            var pos = lot.local(5, 3, d);
            if (!(level.getBlockEntity(pos) instanceof DeployerBlockEntity hand)
                    || !HydraulicCommission.running(hand) || hand.getOrCreateNetwork() != press.getOrCreateNetwork()
                    || !press.getOrCreateNetwork().members.containsKey(hand))
                return "Connect the hand at " + pos.toShortString() + " to the press hub.";
        }
        for (var cell : plan().oriented(lot.forward())) if (WorkshopDrive.transmission(cell)) {
            var problem = WorkshopDrive.connectionIssue(level, lot.ground().offset(cell.offset()), cell, press);
            if (!problem.isEmpty()) return problem;
        }
        return "";
    }

    static List<String> steps() {
        return List.of(
            "Keep both presses. Build behind the wheel on the right side of the lot.",
            "Leave the aisle open. Hang three Deployers over three Depots with one air gap each.",
            "Put the stock barrel between the two rows of conduits. Face the results barrel toward the rear.",
            "Connect the outside hub last. Use the commissioning plan on each conduit, including the two shaft turns.",
            "Stock one Golden Sheet and five each of Cogwheel, Large Cogwheel and Iron Nugget per attempt.",
            "The hands work in that order five times. Keep the middle barrel free for unfinished work.",
            "Collect Precision Mechanisms and salvage at the rear. Returned parts stay separate until you reuse them.");
    }
}
