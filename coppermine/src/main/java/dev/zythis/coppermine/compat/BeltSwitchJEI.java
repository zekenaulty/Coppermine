package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.client.BeltSwitchClient;
import java.util.Collection;
import java.util.Optional;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IClickableIngredientFactory;
import mezz.jei.api.gui.handlers.IGlobalGuiHandler;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.runtime.IClickableIngredient;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;

/** Keeps JEI's list clear of the Inventory / Belt switch, and its recipe keys working on belt items (#955). */
@JeiPlugin
public final class BeltSwitchJEI implements IModPlugin {
    @Override public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath("coppermine", "belt_switch"); }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGlobalGuiHandler(new IGlobalGuiHandler() {
            @Override public Collection<Rect2i> getGuiExtraAreas() { return BeltSwitchClient.areas(); }
            @Override public Optional<? extends IClickableIngredient<?>> getClickableIngredientUnderMouse(IClickableIngredientFactory factory, double x, double y) {
                return BeltSwitchClient.hovered(x, y).flatMap(h -> factory.createBuilder(h.stack()).buildWithArea(h.area()));
            }
        });
    }
}
