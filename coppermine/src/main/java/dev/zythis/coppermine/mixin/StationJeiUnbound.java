package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.ProjectTableMenu;
import java.util.List;
import mezz.jei.common.network.ServerPacketContext;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** Native packets carry no selected recipe or item identities. Return JEI's ordinary invalid-grid result. */
@Pseudo
@Mixin(targets = {
        "mezz.jei.common.network.packets.PacketRecipeTransferWithResult",
        "mezz.jei.common.network.packets.PacketRecipeTransferCountedWithResult",
        "mezz.jei.common.network.packets.legacy.PacketRecipeTransfer",
        "mezz.jei.common.network.packets.legacy.PacketRecipeTransferCounted"
}, remap = false)
abstract class StationJeiUnbound {
    @Redirect(method = "process(Lmezz/jei/common/network/ServerPacketContext;)V", require = 1,
            at = @At(value = "INVOKE", ordinal = 0,
                    target = "Lmezz/jei/common/network/packets/PacketRecipeTransferWithResult;getSlots(Lnet/minecraft/world/inventory/AbstractContainerMenu;Ljava/util/List;)Ljava/util/List;"))
    private List<Slot> coppermine$requirePlan(AbstractContainerMenu container, List<Integer> ids, ServerPacketContext ctx) {
        if (container instanceof ProjectTableMenu menu) {
            if (menu.stillValid(ctx.player())) menu.broadcastFullState();
            return null;
        }
        return mezz.jei.common.network.packets.PacketRecipeTransferWithResult.getSlots(container, ids);
    }
}
