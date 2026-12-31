package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.zythis.coppermine.WorksCredit;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import org.spongepowered.asm.mixin.Mixin;

/** A player lifting items out of a furnace is not automation. */
@Mixin(AbstractContainerMenu.class)
abstract class HandExtractionMixin {
    @WrapMethod(method = "clicked")
    private void coppermine$hand(int slot, int button, ClickType type, Player player, Operation<Void> click) {
        if (player instanceof ServerPlayer) WorksCredit.byHand(() -> click.call(slot, button, type, player));
        else click.call(slot, button, type, player);
    }
}
