package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import com.simibubi.create.content.logistics.chute.ChuteBlock;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** A new public work, independent of the mill upgrade tree and the generated village crusher. */
public final class CrushingHouse {
    private CrushingHouse() {}

    static final String FEED = "Put gravel in the upper hopper. Collect fines and dust from the barrel below.";

    // Looking into the site. The barrel and upper hopper open onto the same two-deep aisle.
    // Leave the roof open above the hopper for a future feed. Nothing is built in the rest of the lot.
    static final List<List<String>> DRAWING = List.of(
        List.of("FFFFF", "FFFFF", "FFFFF", "FFFFF", "FFFFF", "FFFFF"),
        List.of("PAAAP", "AAAAA", "PP$PP", "AAAAA", "AATTA", "PAAAP"),
        List.of("PAAAP", "AAAAA", "AP!PA", "AATTA", "AT~UT", "PATTP"),
        List.of("PAAAP", "AAAAA", "A@:@A", "A+-+A", "AAA%A", "PAAAP"),
        List.of("PAAAP", "AAAAA", "AA^AA", "AAAAA", "AAAAA", "PAAAP"),
        List.of("RRRRR", "RRRRR", "RRARR", "RRRRR", "RRRRR", "RRRRR"));

    // Public works share one legend. Keep the pavilion's numbered sockets separate.
    private static final char WHEEL = '@', SHAFT = '-', GEARBOX = '+', WATER_WHEEL = '%', HOPPER = '^';
    private static final char OUTFLOW = '~', CHUTE = '!', OUTPUT = '$';
    static final char GAP = ':';

    public static boolean automatic(char symbol) { return symbol == OUTFLOW || symbol == GAP; }

    // The Chute and temporary support both focus the automatic gap, one block below the hopper.
    public static String automaticGuide(char symbol, Level level, BlockPos pos, Direction forward) {
        if (symbol != GAP) return material(symbol);
        var gap = level.getBlockState(pos);
        if ((!gap.isAir() && !gap.is(Blocks.DIRT)) || !matches(CHUTE, level.getBlockState(pos.below()), sample(CHUTE)))
            return material(GAP);
        var left = pos.relative(forward.getCounterClockWise());
        var right = pos.relative(forward.getClockWise());
        if (!level.hasChunkAt(left) || !level.hasChunkAt(right)
                || AllBlocks.CRUSHING_WHEEL.has(level.getBlockState(left)) || AllBlocks.CRUSHING_WHEEL.has(level.getBlockState(right)))
            return material(GAP);
        var feed = level.getBlockState(pos.above());
        if (feed.isAir()) return gap.isAir()
            ? "Crouch · dirt on Chute, hopper on dirt, remove dirt"
            : "Crouch-place hopper on dirt, then remove dirt";
        if (gap.is(Blocks.DIRT) && matches(HOPPER, feed, sample(HOPPER)))
            return "Remove dirt under the hopper before fitting wheels";
        return material(GAP);
    }

    static String material(char symbol) {
        return switch (symbol) {
            case WHEEL -> "Crushing Wheel · axle front to back";
            case SHAFT -> "Shaft · join the two gearboxes sideways";
            case GEARBOX -> "Gearbox · four horizontal ports";
            case WATER_WHEEL -> "Water Wheel · behind the right gearbox";
            case HOPPER -> "Hopper · point straight down";
            case CHUTE -> "Create Chute · straight down to barrel";
            case OUTPUT -> "barrel · ordinary or upgraded Coppermine barrel";
            case OUTFLOW -> "flow from the source · leave empty";
            case GAP -> "automatic gap · leave empty for downward pull";
            default -> throw new IllegalArgumentException("Unknown plan symbol " + symbol);
        };
    }

    static BlockState sample(char symbol) {
        return switch (symbol) {
            case WHEEL -> AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
            case SHAFT -> AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
            case GEARBOX -> AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
            case WATER_WHEEL -> AllBlocks.WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.FACING, Direction.SOUTH);
            case HOPPER -> Blocks.HOPPER.defaultBlockState();
            case CHUTE -> AllBlocks.CHUTE.getDefaultState().setValue(ChuteBlock.FACING, Direction.DOWN);
            case OUTPUT -> Blocks.BARREL.defaultBlockState();
            case OUTFLOW -> Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 1);
            case GAP -> AllBlocks.CRUSHING_WHEEL_CONTROLLER.getDefaultState()
                .setValue(CrushingWheelControllerBlock.FACING, Direction.DOWN)
                .setValue(CrushingWheelControllerBlock.VALID, true);
            default -> throw new IllegalArgumentException("Unknown plan symbol " + symbol);
        };
    }

    static boolean matches(char symbol, BlockState state, BlockState expected) {
        // Barrels open from any side, including under a chute. No other commission changes its fittings.
        if (symbol == OUTPUT) return state.is(Blocks.BARREL) || state.getBlock() instanceof TieredBarrelBlock;
        if (!state.is(expected.getBlock())) return false;
        return switch (symbol) {
            case WHEEL, SHAFT, GEARBOX -> state.getFluidState().isEmpty()
                && state.getValue(BlockStateProperties.AXIS) == expected.getValue(BlockStateProperties.AXIS);
            case WATER_WHEEL -> state.getFluidState().isEmpty()
                && state.getValue(BlockStateProperties.FACING).getAxis() == expected.getValue(BlockStateProperties.FACING).getAxis();
            case CHUTE -> state.getFluidState().isEmpty() && state.getValue(ChuteBlock.FACING) == Direction.DOWN;
            // Include enabled on the hopper. The gap is Create's own live direction check.
            case HOPPER, OUTFLOW, GAP -> state.equals(expected);
            default -> false;
        };
    }
}
