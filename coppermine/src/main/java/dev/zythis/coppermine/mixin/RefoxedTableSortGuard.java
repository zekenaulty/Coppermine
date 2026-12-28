package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.StationPlayerMenu;
import dev.zythis.coppermine.IntegratedKilnMenu;
import dev.zythis.coppermine.TieredStorageMenu;
import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Station controls own counted storage; generic sorting must never treat native worn Curios or work inputs as storage. */
@Pseudo
@Mixin(targets="invtweaks.util.Sorting",remap=false)
public abstract class RefoxedTableSortGuard {
    @Inject(method="externalSlots",at=@At("HEAD"),cancellable=true)
    private static void copperline$ownDrawer(Player player,String screen,CallbackInfoReturnable<List<Slot>> result) {
        if (player.containerMenu instanceof StationPlayerMenu || player.containerMenu instanceof IntegratedKilnMenu
                || player.containerMenu instanceof TieredStorageMenu menu && menu.fitted()) result.setReturnValue(List.of());
    }
}
