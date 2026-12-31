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
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** An optional branch off the pressing house's own wheel. Create owns every stroke and result roll. */
final class WorkshopClockmaker {
    private WorkshopClockmaker() {}

    private static final class Layout {
        static final ConstructionPlan PLAN = build();
    }

    static ConstructionPlan plan() { return Layout.PLAN; }

    private static ConstructionPlan.Cell part(int right, int y, int depth, BlockState state,
                                               String description, String... properties) {
        return new ConstructionPlan.Cell(new BlockPos(-right, y, depth), state.isAir() ? 'A' : (char) 0, state,
            Set.of(properties), description, List.of(), null, state.is(Blocks.STONE_BRICKS));
    }

    private static ConstructionPlan build() {
        var cells = new ArrayList<ConstructionPlan.Cell>();
        var masonry = Blocks.STONE_BRICKS.defaultBlockState();
        var axle = BlockStateProperties.AXIS;
        for (var floor : List.of(new BlockPos(-4, 0, 5), new BlockPos(-3, 0, 6),
                new BlockPos(-4, 0, 6), new BlockPos(-4, 0, 7)))
            cells.add(new ConstructionPlan.Cell(floor, 'b', Blocks.COBBLESTONE.defaultBlockState(), Set.of()));
        for (int y = 1; y <= 3; y++)
            cells.add(part(4, y, 5, Blocks.AIR.defaultBlockState(), "Stand here to load the hand"));
        for (int y = 1; y <= 4; y++) cells.add(part(4, y, 7, masonry, "Bench upright"));
        cells.add(part(4, 4, 6, masonry, "Hang the Deployer here"));
        cells.add(part(4, 1, 6, AllBlocks.DEPOT.getDefaultState(), "Depot for one Golden Sheet"));
        cells.add(part(4, 2, 6, Blocks.AIR.defaultBlockState(), "Leave room for the hand"));
        cells.add(part(4, 3, 6, AllBlocks.DEPLOYER.getDefaultState()
            .setValue(BlockStateProperties.FACING, Direction.DOWN)
            .setValue(DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE, true),
            "Deployer down, axle across the doorway", "facing", DirectionalAxisKineticBlock.AXIS_ALONG_FIRST_COORDINATE.getName()));
        for (int y = 1; y <= 2; y++) cells.add(part(3, y, 6, masonry, "Switch post"));
        cells.add(part(3, 3, 6, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.FLOOR),
            "Lever on top, on to pause", "face"));

        // The whole gear plane starts beyond the wheel's last bank at depth 3.
        for (int d = 4; d <= 6; d++) for (int y = 1; y <= 3; y++) {
            if (d == 5 && y == 2) cells.add(part(5, y, d, AllBlocks.LARGE_COGWHEEL.getDefaultState()
                .setValue(axle, Direction.Axis.X), "Large cog across doorway", "axis"));
            else if (d == 6 && y == 3) cells.add(part(5, y, d, AllBlocks.COGWHEEL.getDefaultState()
                .setValue(axle, Direction.Axis.X), "Small cog across doorway", "axis"));
            else cells.add(part(5, y, d, Blocks.AIR.defaultBlockState(), "Keep clear of the gears"));
        }
        var turn = AllBlocks.GEARBOX.getDefaultState().setValue(axle, Direction.Axis.Y);
        cells.add(part(6, 2, 5, turn, "Horizontal Gearbox beside large cog", "axis"));
        for (int d = 4; d >= 3; d--) cells.add(part(6, 2, d, AllBlocks.SHAFT.getDefaultState()
            .setValue(axle, Direction.Axis.Z), "Shaft toward wheel", "axis"));
        cells.add(part(6, 2, 2, turn, "Horizontal Gearbox on outer hub", "axis"));
        return new ConstructionPlan("Clockmaker's bench", WorkshopDrive.fit(cells, true));
    }

    /** Installation check only. The lever can pause the hand while the shared axle keeps turning. */
    static boolean ready(ServerLevel level, WorkshopLot lot) {
        return issue(level, lot).isEmpty();
    }

    static String issue(ServerLevel level, WorkshopLot lot) {
        var cells = plan().oriented(lot.forward());
        for (var cell : cells) {
            var pos = lot.ground().offset(cell.offset());
            if (!level.hasChunkAt(pos)) return "Load the bench at " + pos.toShortString() + ".";
            if (!cell.matches(level, pos)) return pos.toShortString() + " · " + cell.guide(level, pos);
        }
        var drive = WorkshopDrive.issue(level, lot, VillageBlueprint.PRESS_HOUSE);
        if (!drive.isEmpty()) return drive;
        var pressAt = WorkshopPlan.anchor(lot, VillageBlueprint.PRESS_HOUSE);
        var handAt = lot.local(4, 3, 6);
        if (!(level.getBlockEntity(pressAt) instanceof MechanicalPressBlockEntity press)
                || !(level.getBlockEntity(handAt) instanceof DeployerBlockEntity hand)
                || !HydraulicCommission.running(hand) || hand.getOrCreateNetwork() != press.getOrCreateNetwork()
                || !press.getOrCreateNetwork().members.containsKey(hand))
            return "Connect the hand at " + handAt.toShortString() + " to the press hub.";
        for (var cell : cells) if (WorkshopDrive.transmission(cell)) {
            var problem = WorkshopDrive.connectionIssue(level, lot.ground().offset(cell.offset()), cell, hand);
            if (!problem.isEmpty()) return problem;
        }
        return "";
    }

    static List<String> steps() {
        return List.of(
            "Keep the press and hub. Stand behind the hub on the right side of the lot.",
            "Build the upright and cap. Hang a Deployer facing down. Its axle runs across the doorway.",
            "Put a Depot two below the hand. Keep one air gap. Set the lever on its post and switch it ON to pause.",
            "Fit the small cog right of the hand. The large cog sits one lower and one toward the street.",
            "Fit a horizontal Gearbox right of the large cog. Run two Shafts toward the street. Point any Compound HIGH toward the rear.",
            "Gearshift variants fit both turns. Keep the ports horizontal. Either rotation works for the hand.",
            "Connect last with a horizontal Gearbox on the hub's outer face. Check the hand turns. Stock speed is 16 RPM.",
            "Stop the supply barrel. If using a Basin, empty it and restore an ordinary floor before fitting the Depot. Keep the exit filtered to Copper Sheet.",
            "Press a gold ingot into a Golden Sheet. Put just that sheet on the bench Depot.",
            "Use the open brass hand with one small cog. Turn the lever OFF to run.",
            "Wait for the hand to empty. Give one large cog, then one iron nugget, one stroke at a time.",
            "Repeat small cog, large cog, iron nugget five times in total. Leave the work on the Depot.",
            "Pause between strokes to swap a wrong part. Use the brass hand with an empty hand to take it back.",
            "Collect the result. Create can return salvage. Start a fresh sheet for another attempt.");
    }
}
