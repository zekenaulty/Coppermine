package dev.zythis.coppermine.mixin;

import com.simibubi.create.foundation.utility.BlockHelper;
import dev.zythis.coppermine.TieredStorageMovement;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Both stationary and mounted breakers pass here before Create collects the drops. */
@Mixin(value = BlockHelper.class, remap = false)
abstract class TieredStorageBreakMixin {
    @Inject(method = "destroyBlockAs", at = @At("HEAD"), cancellable = true)
    private static void copperline$keepMatricesPlaced(Level level, BlockPos pos, Player player,
            ItemStack tool, float effectChance, Consumer<ItemStack> drops, CallbackInfo ci) {
        if (TieredStorageMovement.blocksCreateBreak(level, pos)) ci.cancel();
    }
}
