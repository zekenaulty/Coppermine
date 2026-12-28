package dev.zythis.coppermine;

import com.simibubi.create.api.contraption.BlockMovementChecks;
import com.simibubi.create.api.contraption.BlockMovementChecks.CheckResult;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Counted stock and its paid fittings stay at their site. Never make a portable copy. */
public final class TieredStorageMovement {
    private TieredStorageMovement() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, TieredStorageMovement::breaking);
        BlockMovementChecks.registerMovementAllowedCheck((state, level, pos) ->
                state.getBlock() instanceof TieredStorageBlock && blocked(level, pos)
                        ? CheckResult.FAIL : CheckResult.PASS);
    }

    /** Called only for our own blocks. An unreadable store cannot prove it is safe to move. */
    static boolean blocked(BlockGetter view, BlockPos pos) {
        if (view instanceof Level level && (!level.hasChunkAt(pos) || StorageUpgrade.changing(level, pos))) return true;
        return !(view.getBlockEntity(pos) instanceof TieredStorageEntity storage) || storage.protectedStock();
    }

    private static void breaking(BlockEvent.BreakEvent event) {
        if (!(event.getState().getBlock() instanceof TieredStorageBlock)
                || !blocked(event.getLevel(), event.getPos())) return;
        event.setCanceled(true);
        if (event.getLevel().getBlockEntity(event.getPos()) instanceof TieredStorageEntity storage
                && storage.protectedStock() && storage.stock() == null) recoveryHint(event.getPlayer());
        else event.getPlayer().displayClientMessage(Component.translatableWithFallback(
                "message.coppermine.tiered_storage.empty_first",
                "Empty the storage and remove every Storage Matrix before breaking it."), true);
    }

    static void recoveryHint(Player player) {
        player.displayClientMessage(Component.translatableWithFallback("message.coppermine.tiered_storage.recovery",
                "Storage needs recovery. Leave it in place and ask an operator to retrieve the preserved data."), true);
    }

    /** Create's block breakers can harvest without a player or player break event. */
    public static boolean blocksCreateBreak(Level level, BlockPos pos) {
        return level.hasChunkAt(pos) && level.getBlockState(pos).getBlock() instanceof TieredStorageBlock
                && blocked(level, pos);
    }
}
