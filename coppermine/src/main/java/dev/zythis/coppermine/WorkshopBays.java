package dev.zythis.coppermine;

import static net.minecraft.world.level.block.state.properties.BlockStateProperties.*;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;

/** Independent little production lines. No container in the starter ever becomes an upgrade ingredient. */
final class WorkshopBays {
    private WorkshopBays() {}

    static WorkshopPlan.Proof input(VillageBlueprint family) { return input(family, false); }

    static WorkshopPlan.Proof input(VillageBlueprint family, boolean floorMill) {
        return switch (family) {
            case MILL_HOUSE -> new WorkshopPlan.Proof(0, floorMill ? 1 : 2, 2, "intake");
            case SAWMILL -> new WorkshopPlan.Proof(1, 1, 1, "intake");
            default -> new WorkshopPlan.Proof(1, 1, 3, "intake");
        };
    }

    static WorkshopPlan.Proof output(VillageBlueprint family) { return output(family, false); }

    static WorkshopPlan.Proof output(VillageBlueprint family, boolean floorMill) {
        return switch (family) {
            case MILL_HOUSE -> new WorkshopPlan.Proof(2, floorMill ? 1 : 2, 2, "delivery");
            case SAWMILL -> new WorkshopPlan.Proof(1, 1, 4, "delivery");
            default -> new WorkshopPlan.Proof(1, 1, 1, "delivery");
        };
    }

    static void ports(WorkshopPlan.Builder b, VillageBlueprint family, boolean floorMill) {
        Direction flow = switch (family) {
            case MILL_HOUSE -> Direction.WEST;
            case SAWMILL -> Direction.SOUTH;
            default -> Direction.NORTH;
        };
        port(b, input(family, floorMill), flow, true);
        port(b, output(family, floorMill), flow, false);
    }

    private static void port(WorkshopPlan.Builder b, WorkshopPlan.Proof p, Direction flow, boolean in) {
        int sign = in ? -1 : 1;
        String toward = switch (flow) {
            case NORTH -> "door";
            case SOUTH -> "rear";
            default -> "right";
        };
        b.part(p.right(), p.y(), p.depth(), PrecisionContent.FUNNEL.get().defaultBlockState().setValue(FACING, flow),
            (in ? "Feed" : "Filtered output") + " funnel toward " + toward, "facing");
        b.part(p.right() - sign * flow.getStepX(), p.y(), p.depth() + sign * flow.getStepZ(),
            Blocks.BARREL.defaultBlockState(), in ? "Supply barrel" : "Finished goods barrel");
        b.proof(p.right(), p.y(), p.depth(), p.activity());
    }

    static void specialist(WorkshopPlan.Builder b, VillageBlueprint family, boolean top) {
        if (family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE) {
            heat(b, top || family == VillageBlueprint.WASH_HOUSE, top || family == VillageBlueprint.BLAST_HOUSE);
            return;
        }

        boolean trees = family == VillageBlueprint.SAWMILL;
        Block primary = switch (family) {
            case PRESS_HOUSE -> ProcessGolemContent.PRESS.get();
            case MIX_HOUSE -> ProcessGolemContent.MIXER.get();
            case SAWMILL -> GardenContent.GARDENER.get();
            default -> throw new IllegalArgumentException("No staffed bay");
        };
        b.part(0, 1, 6, ProjectTableContent.BLOCK.get().defaultBlockState(), "Project Table for the crew");
        b.part(0, 1, 7, primary.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH),
            "Face the Project Table toward the door", "facing");
        motor(b, 0, 1, 8, Direction.Axis.Z);
        b.proof(0, 1, 7, trees ? "garden" : "workshop");
        if (trees) b.part(1, 1, 7, GardenContent.TREE_POT.get().defaultBlockState(), "Tree Pot beside gardener");
        if (!top) return;
        Block second = switch (family) {
            case PRESS_HOUSE -> GolemContent.ASSEMBLY_GOLEM.get();
            case MIX_HOUSE -> ProcessGolemContent.PRESS.get();
            default -> ArtisanGolemContent.BLOCK.get();
        };
        b.part(-1, 1, 6, second.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.WEST),
            "Face right toward Project Table", "facing");
        motor(b, -2, 1, 6, Direction.Axis.X);
        b.proof(-1, 1, 6, "workshop");
    }

    private static void motor(WorkshopPlan.Builder b, int r, int y, int d, Direction.Axis axis) {
        b.part(r, y, d, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState().setValue(HORIZONTAL_AXIS, axis),
            axis == Direction.Axis.X ? "Mill axle across building" : "Mill axle toward door", "axis");
    }

    // Either order of construction leads to the same gravity-fed wash and smelt line.
    private static void heat(WorkshopPlan.Builder b, boolean washing, boolean firing) {
        var barrel = Blocks.BARREL.defaultBlockState();
        var down = Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN);
        if (washing) {
            b.part(1, 7, 6, barrel, "Fines barrel");
            b.part(1, 6, 6, down, "Feed hopper down", "facing");
            b.part(1, 5, 6, FanModuleContent.WASHING_CHAMBER.get().defaultBlockState()
                .setValue(HORIZONTAL_FACING, Direction.NORTH), "Chamber facing door", "facing");
            motor(b, 0, 5, 6, Direction.Axis.X);
            b.proof(1, 5, 6, "washing");
        }
        if (firing) {
            b.part(1, 1, 6, barrel, "Metal barrel");
            b.part(1, 2, 6, down, "Output hopper down", "facing");
            b.part(1, 3, 6, IntegrationContent.KILN.get().defaultBlockState(), "Integrated Kiln");
            b.part(1, 4, 6, down, "Charge hopper down", "facing");
            b.part(2, 3, 6, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.EAST),
                "Fuel hopper pointing left", "facing");
            b.part(2, 4, 6, barrel, "Fuel barrel");
            b.proof(1, 3, 6, "smelting");
        }
        for (int y = 1; y <= 7; y++) {
            WorkshopArchitecture.place(b, -1, y, 7, Blocks.STONE_BRICKS, "Access pier");
            b.part(-1, y, 6, Blocks.LADDER.defaultBlockState().setValue(HORIZONTAL_FACING, Direction.NORTH),
                "Ladder on front of pier", "facing");
        }
    }
}
