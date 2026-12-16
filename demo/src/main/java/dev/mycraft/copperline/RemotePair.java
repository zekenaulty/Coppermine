package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.entity.BlockEntity;

/** A remote edge exists only while both loaded ends still point back to each other. */
final class RemotePair {
    private static final String SELECT = "CopperlinePairStart";

    private static BlockPos target(BlockEntity be) {
        if (be instanceof RemoteCogEntity cog) return cog.peer;
        if (be instanceof CopperlineConduitEntity c && c.getBlockState().is(SolarThermalContent.REMOTE.get())) return c.peer;
        return null;
    }

    static BlockPos peer(BlockEntity be) {
        var pos = target(be);
        if (pos == null || pos.equals(be.getBlockPos())) return null;
        var level = be.getLevel();
        if (level == null || !level.hasChunkAt(pos)) return null;
        var other = level.getBlockEntity(pos);
        return other != null && !other.isRemoved() && other.getClass() == be.getClass()
                && be.getBlockPos().equals(target(other)) ? pos : null;
    }

    private static void assign(BlockEntity be, BlockPos pos) {
        if (be instanceof RemoteCogEntity cog) {
            cog.peer = pos;
            cog.sendData();
        } else {
            var c = (CopperlineConduitEntity) be;
            c.peer = pos;
            c.syncClient();
        }
        be.setChanged();
    }

    static void connect(ServerLevel level, BlockEntity a, BlockEntity b, boolean link) {
        if (!link && a instanceof RemoteCogEntity first && b instanceof RemoteCogEntity second) {
            first.detachKinetics();
            second.detachKinetics();
        }
        assign(a, link ? b.getBlockPos() : null);
        assign(b, link ? a.getBlockPos() : null);
        if (a instanceof RemoteCogEntity first && b instanceof RemoteCogEntity second) {
            first.attachKinetics();
            second.attachKinetics();
        } else {
            SolarThermalNetwork.markDirty(level, a.getBlockPos());
            ConduitRedstone.invalidate(level);
        }
    }

    static InteractionResult use(UseOnContext ctx) {
        if (!(ctx.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        var level = player.serverLevel();
        var pos = ctx.getClickedPos();
        if (!Copperline.canUse(player, pos, ctx.getHand())) return InteractionResult.FAIL;
        var here = level.getBlockEntity(pos);
        if (here == null) return InteractionResult.FAIL;
        var data = player.getPersistentData();
        String key = SELECT + (here instanceof RemoteCogEntity ? "Cog" : "Conduit");
        String dimension = level.dimension().location().toString();
        if (!dimension.equals(data.getString(key + "World")) || !data.contains(key)) {
            data.putLong(key, pos.asLong());
            data.putString(key + "World", dimension);
            var old = target(here);
            return tell(player, old == null ? "First end selected. Crouch-use the other end to link."
                    : "Paired with " + old.toShortString() + ". Select that end to unlink.");
        }
        var start = BlockPos.of(data.getLong(key));
        data.remove(key);
        data.remove(key + "World");
        if (pos.equals(start)) return tell(player, "Selection cleared.");
        if (!level.hasChunkAt(start) || !Copperline.canUse(player, start, ctx.getHand()))
            return tell(player, "Both ends must be loaded and accessible.");
        var first = level.getBlockEntity(start);
        if (first == null || first.getClass() != here.getClass() || !(here instanceof RemoteCogEntity) && first.getBlockState().getBlock() != here.getBlockState().getBlock())
            return tell(player, "First end missing. Select a new pair.");
        boolean link = !pos.equals(peer(first));
        if (link && (busy(level, first) || busy(level, here)))
            return tell(player, "Unlink the existing pair first, or load its other end.");
        connect(level, first, here, link);
        return tell(player, link ? "Linked to " + start.toShortString() : "Pair disconnected.");
    }

    private static boolean busy(ServerLevel level, BlockEntity be) {
        var pos = target(be);
        return pos != null && (!level.hasChunkAt(pos) || peer(be) != null);
    }

    private static InteractionResult tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
        return InteractionResult.SUCCESS;
    }
}
