package dev.mycraft.copperline.mixin;

import dev.mycraft.copperline.ProjectTableMenu;
import dev.mycraft.copperline.IntegratedKilnMenu;
import java.util.List;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Generic external sorting and quick-stacking must never reinterpret a Project Table's recipe slots as storage. */
@Pseudo
@Mixin(targets="invtweaks.util.Sorting",remap=false)
public abstract class RefoxedTableSortGuard {
    @Inject(method="externalSlots",at=@At("HEAD"),cancellable=true)
    private static void copperline$ownDrawer(Player player,String screen,CallbackInfoReturnable<List<Slot>> result) {
        if (player.containerMenu instanceof ProjectTableMenu || player.containerMenu instanceof IntegratedKilnMenu) result.setReturnValue(List.of());
    }
}
