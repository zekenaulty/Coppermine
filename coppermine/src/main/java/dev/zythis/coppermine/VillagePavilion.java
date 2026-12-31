package dev.zythis.coppermine;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BellAttachType;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The optional furnishings belong to the world. A paid canopy remains paid when they move. */
final class VillagePavilion {
    private VillagePavilion() {}

    // Rows run from street to rear. The right aisle and the entire back approach stay open.
    // 1 rear stand, 2 upper board, 3 table, 4 hanging bell, 5 existing floor bell.
    // A second pair of sockets lets the player build around a central bell without moving it.
    static final List<List<String>> LAYERS = List.of(
        List.of("FFFFF", "FFFFF", "FFFFF", "FFFFF", "FFFFF"),
        List.of("PAAAP", "AAAAA", "A35AA", "A31AA", "PAAAP"),
        List.of("PAAAP", "AAAAA", "AA2AA", "AA2AA", "PAAAP"),
        List.of("PAAAP", "AAAAA", "AA4AA", "AAAAA", "PAAAP"),
        List.of("#*.*#", "=#.#=", "=###=", "=#.#=", "#*.*#"),
        List.of("=###=", ".=#=.", ".=#=.", ".=#=.", "=###="),
        List.of("..=..", "..=..", "..=..", "..=..", "..=.."));

    static final String BILL = "5×5 floor, 12 posts (three per corner), 20 planks, 21 wooden slabs and four hanging lanterns. ";
    static final String GUIDE = "Furnishings are optional. "
        + "Hang a Bell from the centre beam. One step in from the rear, face the board out with the Schematic Table "
        + "on your left as you enter. Or put the board on a standing Bell. Keep the right aisle clear.";

    static boolean socket(char symbol) { return symbol >= '1' && symbol <= '5'; }

    static boolean fits(char symbol, BlockState state) {
        if (!state.getFluidState().isEmpty()) return false;
        return switch (symbol) {
            case '1' -> state.is(BlockTags.PLANKS) || state.is(VillageBoardContent.BOARD.get()) || floorBell(state);
            case '2' -> state.is(VillageBoardContent.BOARD.get());
            case '3' -> state.is(SurveyContent.TABLE.get());
            case '4' -> state.is(Blocks.BELL) && state.getValue(BlockStateProperties.BELL_ATTACHMENT) == BellAttachType.CEILING;
            case '5' -> floorBell(state);
            default -> false;
        };
    }

    private static boolean floorBell(BlockState state) {
        return state.is(Blocks.BELL) && state.getValue(BlockStateProperties.BELL_ATTACHMENT) == BellAttachType.FLOOR;
    }

    record Furnishings(boolean loaded, boolean bell, boolean board, boolean table) {
        boolean furnished() { return loaded && bell && board && table; }
        String title() { return furnished() ? "Village Pavilion" : VillageBlueprint.CANOPY.title; }
        String checklist() {
            if (!loaded) return "Move closer to check the furnishings";
            return "Optional · Bell " + (bell ? "fitted" : "missing") + " · Noticeboard " + (board ? "fitted" : "add facing entrance")
                + " · Schematic Table " + (table ? "fitted" : "missing");
        }
    }

    static Furnishings check(ServerLevel level, BlockPos ground, Direction forward) {
        var middle = ground.relative(forward, 2).relative(forward.getClockWise(), 2).above();
        var rear = middle.relative(forward);
        var left = forward.getCounterClockWise();
        if (!level.hasChunksAt(middle.offset(-2, 0, -2), middle.offset(2, 0, 2)))
            return new Furnishings(false, false, false, false);
        boolean hanging = bell(level, middle.above(2), '4');
        boolean centreBell = bell(level, middle, '5');
        boolean rearBell = bell(level, rear, '5');
        var support = level.getBlockState(rear);
        boolean notice = board(level, rear, forward)
            || (rearBell || support.is(BlockTags.PLANKS)) && board(level, rear.above(), forward)
            || centreBell && board(level, middle.above(), forward);
        return new Furnishings(true, hanging || centreBell || rearBell, notice,
            table(level, rear.relative(left)) || table(level, middle.relative(left)));
    }

    private static boolean bell(ServerLevel level, BlockPos pos, char symbol) {
        var state = level.getBlockState(pos);
        return fits(symbol, state) && state.canSurvive(level, pos) && level.getBlockEntity(pos) instanceof BellBlockEntity;
    }

    private static boolean board(ServerLevel level, BlockPos pos, Direction forward) {
        var state = level.getBlockState(pos);
        return state.is(VillageBoardContent.BOARD.get())
            && state.getValue(BlockStateProperties.HORIZONTAL_FACING) == forward.getOpposite();
    }

    private static boolean table(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).is(SurveyContent.TABLE.get())
            && level.getBlockEntity(pos) instanceof SurveyContent.TableEntity;
    }

    // Plots already store the ordered, rotated cells. Never infer a site from the nearest bell.
    static Furnishings paid(ServerLevel level, CompoundTag site, UUID builder) {
        var plots = site.getCompound("Plots");
        String key = builder + "/CANOPY";
        long[] cells = plots.getLongArray(key);
        if (cells.length == 0) {
            for (var old : site.getCompound("FormerBells").getAllKeys()) {
                cells = plots.getLongArray(old + "/" + key);
                if (cells.length != 0) break;
            }
        }
        if (cells.length < 2) return null;
        var ground = BlockPos.of(cells[0]);
        var right = BlockPos.of(cells[1]).subtract(ground);
        for (var facing : Direction.Plane.HORIZONTAL) {
            if (!facing.getClockWise().getNormal().equals(right)) continue;
            var plan = VillageBlueprint.CANOPY.cells(ground.above(), facing, true);
            // An already paid two-high canopy may have been furnished after inspection.
            if (cells.length != plan.size()) plan = VillageBlueprint.CANOPY.cells(ground.above(), facing);
            if (cells.length != plan.size()) break;
            for (int i = 0; i < cells.length; i++) if (cells[i] != plan.get(i).pos().asLong()) return null;
            return check(level, ground, facing);
        }
        return null;
    }
}
