package dev.zythis.coppermine.mixin.client;

import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Vanilla draws the floating stack privately, using a screen-local count separate from the cursor. */
@Mixin(AbstractContainerScreen.class)
public interface SupplyDragAccess {
    @Accessor("quickCraftingType") int coppermine$dragKind();
    @Accessor("quickCraftingRemainder") int coppermine$dragRemainder();
    @Accessor("quickCraftingRemainder") void coppermine$dragRemainder(int count);
}
