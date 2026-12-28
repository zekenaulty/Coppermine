package dev.zythis.coppermine;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.Objects;
import java.util.WeakHashMap;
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

    static BlockPos target(BlockEntity be) {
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
        // Even unlinking and restoring the same pair invalidates competing selections.
        selections(a).values().removeIf(s -> s.first().refersTo(a) || s.first().refersTo(b));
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

    // Keep the two existing gestures independent. Saved coordinates alone cannot authorize
    // a second click after logout. Weak references must not keep players or chunks alive.
    // A null wrapper means link. A cleared reference means the promised partner disappeared.
    private record Selection(WeakReference<BlockEntity> first, BlockPos target, WeakReference<BlockEntity> partner) {}
    private static final Map<ServerPlayer, Selection> COGS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Selection> CONDUITS = new WeakHashMap<>();

    private static Map<ServerPlayer, Selection> selections(BlockEntity end) {
        return end instanceof RemoteCogEntity ? COGS : CONDUITS;
    }

    private static boolean isEnd(BlockEntity be) {
        return be != null && !be.isRemoved() && (be instanceof RemoteCogEntity
                || be instanceof CopperlineConduitEntity && be.getBlockState().is(SolarThermalContent.REMOTE.get()));
    }

    static InteractionResult use(UseOnContext ctx) {
        if (!(ctx.getPlayer() instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        var level = player.serverLevel();
        var pos = ctx.getClickedPos();
        if (ctx.getLevel() != level || !StationExplorer.loaded(level, pos)) return InteractionResult.FAIL;
        var here = level.getBlockEntity(pos);
        if (!isEnd(here)) return InteractionResult.FAIL;

        var data = player.getPersistentData();
        String key = SELECT + (here instanceof RemoteCogEntity ? "Cog" : "Conduit");
        String dimension = level.dimension().location().toString();
        var selection = selections(here).remove(player);
        var start = data.contains(key) ? BlockPos.of(data.getLong(key)) : null;
        boolean sameWorld = dimension.equals(data.getString(key + "World"));
        data.remove(key);
        data.remove(key + "World");
        if (!Copperline.canUse(player, pos, ctx.getHand())) {
            tell(player, "End inaccessible. Select again.");
            return InteractionResult.FAIL;
        }

        if (start == null && selection == null) {
            var old = target(here);
            if (old != null && !StationExplorer.loaded(level, old))
                return tell(player, "Other end unloaded. Load it and select again.");
            var other = peer(here);
            data.putLong(key, pos.asLong());
            data.putString(key + "World", dimension);
            selections(here).put(player, new Selection(new WeakReference<>(here), old,
                    other == null ? null : new WeakReference<>(level.getBlockEntity(other))));
            return tell(player, other == null ? "Unpaired. Crouch-use another free end to link."
                    : "Paired with " + other.toShortString() + ". Select that end to unlink.");
        }

        if (start == null || !sameWorld || selection == null)
            return tell(player, "Selection expired. Select again.");
        if (pos.equals(start)) return tell(player, "Selection cleared.");
        if (!StationExplorer.loaded(level, start) || !Copperline.canUse(player, start, ctx.getHand()))
            return tell(player, "First end unloaded or inaccessible. Select again.");
        var first = selection.first().get();
        if (!isEnd(first) || level.getBlockEntity(start) != first
                || !Objects.equals(selection.target(), target(first)))
            return tell(player, "First end changed. Select again.");

        boolean link = selection.partner() == null;
        if (link && (busy(level, first) || busy(level, here)))
            return tell(player, "End paired or unloaded. Select again.");
        if (!link && (!selection.partner().refersTo(here) || !pos.equals(peer(first))))
            return tell(player, "Pair no longer matches. Select again.");
        connect(level, first, here, link);
        return tell(player, link ? "Linked to " + start.toShortString() : "Pair disconnected.");
    }

    private static boolean busy(ServerLevel level, BlockEntity be) {
        var pos = target(be);
        return pos != null && (!StationExplorer.loaded(level, pos) || peer(be) != null);
    }

    private static InteractionResult tell(ServerPlayer player, String message) {
        player.displayClientMessage(Component.literal(message), true);
        return InteractionResult.SUCCESS;
    }
}
