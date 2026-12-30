package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.CommissionSession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.trading.Merchant;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/** Keep the view on the actual trade, without looking up a resident by client-supplied ID. */
@Mixin(MerchantMenu.class)
abstract class MerchantCommissionMixin implements CommissionSession.Trade {
    @Shadow @Final private Merchant trader;
    @Unique private final CommissionSession coppermine$session = new CommissionSession();

    @Override public Merchant coppermine$trader() { return trader; }
    @Override public CommissionSession coppermine$commissions() { return coppermine$session; }
}
