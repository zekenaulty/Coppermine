package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.BeltLoan;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Follows belt stock on any menu's cursor (#955). Vanilla shrinks the cursor in place, so the record is checked around
 * every click as well as every replacement. {@code removed} is where vanilla hands the cursor to the player.
 */
@Mixin(AbstractContainerMenu.class)
abstract class BeltLoanMixin implements BeltLoan.Holder {
    @Unique private BeltLoan coppermine$loan;

    @Override public BeltLoan coppermine$beltLoan() { return coppermine$loan; }
    @Override public void coppermine$beltLoan(BeltLoan loan) { coppermine$loan = loan; }

    @Unique private void coppermine$trim() { if (coppermine$loan != null) BeltLoan.trim((AbstractContainerMenu) (Object) this); }

    @Inject(method = "clicked", at = @At("HEAD"))
    private void coppermine$beforeClick(int slot, int button, ClickType type, Player player, CallbackInfo ci) { coppermine$trim(); }
    @Inject(method = "clicked", at = @At("RETURN"))
    private void coppermine$afterClick(int slot, int button, ClickType type, Player player, CallbackInfo ci) { coppermine$trim(); }
    @Inject(method = "setCarried", at = @At("HEAD"))
    private void coppermine$beforeCarry(ItemStack stack, CallbackInfo ci) { coppermine$trim(); }
    @Inject(method = "setCarried", at = @At("RETURN"))
    private void coppermine$afterCarry(ItemStack stack, CallbackInfo ci) { coppermine$trim(); }

    @Inject(method = "removed", at = @At("HEAD"))
    private void coppermine$returnLoan(Player player, CallbackInfo ci) {
        if (coppermine$loan != null && player instanceof ServerPlayer server) BeltLoan.close((AbstractContainerMenu) (Object) this, server);
    }
}
