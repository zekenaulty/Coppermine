package dev.zythis.coppermine;

import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** The two gaps stay available for item ports. Above the rear row the carriage needs a clear run. */
record RefineryHallFrame(ServerLevel level, BlockPos center, Direction front) {
    BlockPos left() { return FoundryStructure.support(center, front, true); }
    BlockPos right() { return FoundryStructure.support(center, front, false); }

    /** A fitted left end also reserves the far saddle, even during repair or before commissioning. */
    static boolean paired(ServerLevel level, BlockPos end, @Nullable BlockPos except) {
        for (var across : Direction.Plane.HORIZONTAL) {
            var anchor = end.relative(across.getOpposite(), 4);
            if (anchor.equals(except)) continue;
            if (!Postmark.loaded(level, anchor)) return true;
            var state = level.getBlockState(anchor);
            if (state.is(FoundryContent.SUPPORT.get()) && state.getValue(FoundrySupportBlock.FITTED)
                    && state.getValue(FoundrySupportBlock.FACING) == across) return true;
        }
        return false;
    }

    /** Only a placed plant with this right-hand support can open its panel. Avoid stale pointers. */
    @Nullable static AdvancedRefineryEntity controller(ServerLevel level, BlockPos right) {
        AdvancedRefineryEntity result = null;
        for (var across : Direction.Plane.HORIZONTAL) {
            var pos = right.relative(across.getOpposite(), 2);
            if (!Postmark.loaded(level, pos)) return null;
            if (!(level.getBlockEntity(pos) instanceof AdvancedRefineryEntity plant)
                    || plant.isRemoved() || plant.hall.front().getCounterClockWise() != across) continue;
            var left = pos.relative(across.getOpposite(), 2);
            if (!Postmark.loaded(level, left)) return null;
            if (!plant.hall.formed() && !(level.getBlockEntity(left) instanceof FoundrySupportEntity support
                    && support.hasBedplate() && support.getBlockState().getValue(FoundrySupportBlock.FACING) == across)) continue;
            if (result != null) return null;
            result = plant;
        }
        return result;
    }

    @Nullable FoundryStructure.Fault access(ServerPlayer actor) {
        var hand = InteractionHand.MAIN_HAND;
        return permissions(pos -> IntegrationContent.mayModify(actor, pos, hand) && Copperline.canUse(actor, pos, hand));
    }

    @Nullable private FoundryStructure.Fault permissions(java.util.function.Predicate<BlockPos> permitted) {
        var box = IndustrialClearance.hall(center, front);
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (level.isOutsideBuildHeight(pos) || !level.getWorldBorder().isWithinBounds(pos))
                return new FoundryStructure.Fault(pos, "Hall crosses a world boundary");
            if (!Postmark.loaded(level, pos)) return new FoundryStructure.Fault(pos, "Hall chunk unavailable");
            if (!permitted.test(pos))
                return new FoundryStructure.Fault(pos, "Hall access denied");
        }
        return null;
    }

    @Nullable FoundryStructure.Fault inspect(UUID owner, @Nullable ServerPlayer actor) {
        var fault = actor == null ? null : access(actor);
        if (fault == null) fault = permissions(IndustrialAccess.work(level, owner));
        if (fault != null) return fault;
        var left = left();
        var right = right();
        var across = front.getCounterClockWise();
        if (!(level.getBlockEntity(left) instanceof FoundrySupportEntity l) || l.isRemoved() || !l.hasBedplate()
                || !l.getBlockState().getValue(FoundrySupportBlock.FITTED)
                || l.getBlockState().getValue(FoundrySupportBlock.FACING) != across)
            return new FoundryStructure.Fault(left, "Fit the bedplate on the left support");
        if (!(level.getBlockEntity(right) instanceof FoundrySupportEntity r) || r.isRemoved() || r.hasBedplate()
                || r.getBlockState().getValue(FoundrySupportBlock.FITTED))
            return new FoundryStructure.Fault(right, "Fit an empty right support");
        if (paired(level, left, null)) return new FoundryStructure.Fault(left, "Check nearby seats and chunks");
        if (paired(level, right, left)) return new FoundryStructure.Fault(right, "Check nearby seats and chunks");
        if (level.getBlockState(center).getValue(DryRefinerBlock.FACING) != front)
            return new FoundryStructure.Fault(center, "Restore the original refinery facing");
        for (int n = 0; n <= 4; n++) {
            var top = left.above().relative(across, n);
            if ((n == 0 || n == 4) && !level.isEmptyBlock(top))
                return new FoundryStructure.Fault(top, "Clear the end bearing");
            var rail = top.relative(front.getOpposite());
            if (!level.isEmptyBlock(rail)) return new FoundryStructure.Fault(rail, "Clear the rear draw rail");
        }
        return IndustrialClearance.overlap(level, center, IndustrialClearance.hall(center, front));
    }
}
