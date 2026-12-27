package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** The controller is the only authority. End supports never remember a pointer to a packed or moved machine. */
public final class FoundryStructure {
    private FoundryStructure() {}

    record Fault(BlockPos pos, String reason) {
        Fault { pos = pos.immutable(); }
        Component message() { return Component.literal(reason + " at " + pos.toShortString()); }
    }

    // Viewed from the front, each layer runs rear to front. The upper layer is the mold's travel space.
    private static final String[][] LAYERS = {
            {"#####", "##H##", "#####"},
            {"##A##", "I#C#O", "##.##"},
            {".....", ".....", "....."}
    };

    /** The build guide uses exactly the cells checked on the server. */
    public static char part(int layer, int row, int column) {
        return LAYERS[layer][row].charAt(column);
    }

    static BlockPos support(BlockPos center, Direction front, boolean input) {
        return center.relative(input ? front.getClockWise() : front.getCounterClockWise(), 2);
    }

    /** A paused Foundry keeps its span. Do not seat a refinery part if a possible anchor is unloaded. */
    static boolean occupied(ServerLevel level, BlockPos support) {
        if (!Postmark.loaded(level, support)) return true;
        for (var dir : Direction.Plane.HORIZONTAL) {
            var center = support.relative(dir, 2);
            if (!Postmark.loaded(level, center)) return true;
            var state = level.getBlockState(center);
            if (state.is(FoundryContent.FOUNDRY.get()) && state.getValue(FoundryBlock.FACING).getAxis() != dir.getAxis()
                    && (!(level.getBlockEntity(center) instanceof FoundryEntity end) || end.isRemoved() || end.formed())) return true;
        }
        return false;
    }

    @Nullable static FoundryEntity controller(ServerLevel level, BlockPos support) {
        if (!Postmark.loaded(level, support)) return null;
        FoundryEntity result = null;
        for (var dir : Direction.Plane.HORIZONTAL) {
            var center = support.relative(dir, 2);
            if (!Postmark.loaded(level, center) || !(level.getBlockEntity(center) instanceof FoundryEntity candidate)
                    || candidate.isRemoved() || !candidate.formed() || candidate.front().getAxis() == dir.getAxis()) continue;
            if (result != null || check(level, center, candidate.front(), candidate.owner()) != null) return null;
            result = candidate;
        }
        return result;
    }

    /** The menu or click handler checks reach to the block actually used, not to every brick. */
    @Nullable static Fault access(ServerPlayer actor, BlockPos center, Direction front, InteractionHand hand) {
        return inspect(actor.serverLevel(), center, front, pos -> IntegrationContent.mayModify(actor, pos, hand)
                && Copperline.canUse(actor, pos, hand), false);
    }

    /** Recheck the live frame and the owner's current rights before crediting work. */
    @Nullable static Fault check(ServerLevel level, BlockPos center, Direction front, @Nullable UUID owner) {
        var fault = inspect(level, center, front, IndustrialAccess.work(level, owner), true);
        return fault != null ? fault : overlap(level, center, front);
    }

    @Nullable private static Fault inspect(ServerLevel level, BlockPos center, Direction front,
                                          java.util.function.Predicate<BlockPos> permitted, boolean checkBlocks) {
        var left = front.getClockWise();
        for (int layer = 0; layer < 3; layer++) {
            for (int row = 0; row < 3; row++) {
                var middle = center.above(layer - 1).relative(front, row - 1);
                for (int column = 0; column < 5; column++) {
                    var pos = middle.relative(left, 2 - column);
                    if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos))
                        return new Fault(pos, "Foundry would cross a world boundary");
                    if (!Postmark.loaded(level, pos)) return new Fault(pos, "Foundry chunk unavailable");
                    if (!permitted.test(pos)) return new Fault(pos, "Foundry access denied");
                    if (checkBlocks) {
                        String missing = missing(level, pos, front, part(layer, row, column));
                        if (missing != null) return new Fault(pos, missing);
                    }
                }
            }
        }
        return null;
    }

    @Nullable private static String missing(ServerLevel level, BlockPos pos, Direction front, char part) {
        var state = level.getBlockState(pos);
        return switch (part) {
            case '#' -> state.is(Blocks.STONE_BRICKS) ? null : "Place stone bricks";
            case '.' -> state.isAir() ? null : "Clear space for the mold";
            case 'C' -> state.is(FoundryContent.FOUNDRY.get()) && state.getValue(FoundryBlock.FACING) == front
                    && level.getBlockEntity(pos) instanceof FoundryEntity controller && !controller.isRemoved()
                    ? null : "Check controller facing";
            case 'H' -> state.getBlock() instanceof SolarHearthBlock
                    && level.getBlockEntity(pos) instanceof SolarHearthEntity hearth && !hearth.isRemoved()
                    ? null : "Install a Solar Hearth";
            case 'A' -> state.is(AllBlocks.SHAFT.get()) && state.getValue(BlockStateProperties.AXIS) == front.getAxis()
                    && level.getBlockEntity(pos) instanceof KineticBlockEntity shaft && !shaft.isRemoved()
                    ? null : "Aim a Create Shaft into the back";
            case 'I', 'O' -> state.is(FoundryContent.SUPPORT.get()) && !state.getValue(FoundrySupportBlock.FITTED)
                    && !RefineryHallFrame.paired(level, pos, null)
                    && level.getBlockEntity(pos) instanceof FoundrySupportEntity end && !end.isRemoved() && !end.hasBedplate()
                    ? null : part == 'I' ? "Fit an empty left support" : "Fit an empty right support";
            default -> throw new IllegalStateException("Unknown Foundry part " + part);
        };
    }

    @Nullable private static Fault overlap(ServerLevel level, BlockPos center, Direction front) {
        return IndustrialClearance.overlap(level, center, IndustrialClearance.foundry(center, front));
    }
}
