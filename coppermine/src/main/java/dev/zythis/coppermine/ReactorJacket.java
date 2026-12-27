package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.Protection;
import java.util.UUID;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * A fin sits on exactly one header. That header points at exactly one controller at its own height.
 * No shared inventory, member tick, claim on empty space or search for other possible anchors.
 */
public final class ReactorJacket {
    static final int BANK_WATTS = 24_000;
    public enum Side {
        LEFT("JacketLeft"), RIGHT("JacketRight");

        final String key;
        Side(String key) { this.key = key; }

        // Left and right as seen by a player standing in front of the controller.
        Direction outward(Direction front) {
            return this == LEFT ? front.getClockWise() : front.getCounterClockWise();
        }

        public BlockPos header(BlockPos center, Direction front) {
            return center.relative(outward(front));
        }
    }

    public enum Check { READY, HEADER, TURN, FIN, UNLOADED, DENIED, FIN_DENIED, BOUNDARY, OWNER }

    private static final Side[] SIDES = Side.values();
    private static final UUID UNKNOWN = new UUID(0, 0);
    private final CompactReactorEntity reactor;
    // An independent installer for each side. Adding the other side never borrows or replaces their rights.
    private final UUID[] owners = new UUID[SIDES.length];
    private boolean held;

    ReactorJacket(CompactReactorEntity reactor) { this.reactor = reactor; }

    boolean fitted(Side side) { return owners[side.ordinal()] != null; }
    int mask() { return (fitted(Side.LEFT) ? 1 : 0) | (fitted(Side.RIGHT) ? 2 : 0); }
    boolean held() { return held; }
    int watts() {
        return (fitted(Side.LEFT) ? BANK_WATTS : 0) + (fitted(Side.RIGHT) ? BANK_WATTS : 0);
    }

    /** A disabled controller can always release its own binding. No remote block is changed. */
    boolean configure(ServerPlayer actor, Side side, boolean fit) {
        if (reactor.enabled() || fitted(side) == fit || !reactor.canViewChannels(actor)
                || !Copperline.canUse(actor, reactor.getBlockPos(), InteractionHand.MAIN_HAND)) return false;
        if (fit && inspect(actor.serverLevel(), side, pos -> access(actor, pos)) != Check.READY) return false;
        owners[side.ordinal()] = fit ? actor.getUUID() : null;
        held = false;
        reactor.setChanged();
        reactor.publish(0);
        actor.serverLevel().playSound(null, reactor.getBlockPos(), SoundEvents.COPPER_PLACE, SoundSource.BLOCKS,
                0.7F, fit ? 1.25F : 0.75F);
        return true;
    }

    // Quote time, including the first quote from a different endpoint after a load. At most four members.
    boolean available(ServerLevel level) {
        for (Side side : SIDES) {
            if (fitted(side) && inspect(level, side, null) != Check.READY) {
                held = true;
                return false;
            }
        }
        held = false;
        return true;
    }

    /** Predict formation silently for the viewer, but report live installer rights on fitted sides. */
    Check preview(ServerPlayer viewer, Side side) {
        return inspect(viewer.serverLevel(), side, fitted(side) ? null : pos ->
                IntegrationContent.mightModify(viewer, pos, InteractionHand.MAIN_HAND)
                        && IntegrationContent.previewClaim(viewer, pos, InteractionHand.MAIN_HAND, Protection.INTERACT_BLOCK));
    }

    Check inspect(ServerLevel level, Side side, @Nullable Predicate<BlockPos> installer) {
        var center = reactor.getBlockPos();
        var front = reactor.front();
        var header = side.header(center, front);
        var fin = header.above();
        if (level.isOutsideBuildHeight(fin) || !level.getWorldBorder().isWithinBounds(header)) return Check.BOUNDARY;
        if (!Postmark.loaded(level, header)) return Check.UNLOADED;
        if (installer != null) {
            if (!installer.test(header)) return Check.DENIED;
            if (!installer.test(fin)) return Check.FIN_DENIED;
        } else if (fitted(side)) {
            UUID owner = owners[side.ordinal()];
            if (UNKNOWN.equals(owner)) return Check.OWNER;
            var permitted = IndustrialAccess.work(level, owner);
            if (!permitted.test(center)) return Check.OWNER;
            if (!permitted.test(header)) return Check.DENIED;
            if (!permitted.test(fin)) return Check.FIN_DENIED;
        }
        var state = level.getBlockState(header);
        if (!state.is(CompactReactorContent.HEADER.get())) return Check.HEADER;
        if (state.getValue(BlockStateProperties.HORIZONTAL_FACING) != side.outward(front).getOpposite()) return Check.TURN;
        if (!level.getBlockState(fin).is(CompactReactorContent.FIN.get())) return Check.FIN;
        return Check.READY;
    }

    private static boolean access(ServerPlayer player, BlockPos pos) {
        return IntegrationContent.mayModify(player, pos, InteractionHand.MAIN_HAND)
                && Copperline.canUse(player, pos, InteractionHand.MAIN_HAND);
    }

    // World-only. The portable machine retains the credit and rack, never an authorization for a new site.
    void save(CompoundTag tag) {
        for (Side side : SIDES) if (fitted(side)) tag.putUUID(side.key, owners[side.ordinal()]);
    }

    void load(CompoundTag tag) {
        for (Side side : SIDES) {
            owners[side.ordinal()] = tag.hasUUID(side.key) ? tag.getUUID(side.key) : tag.contains(side.key) ? UNKNOWN : null;
        }
        held = watts() != 0;
    }
}
