package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.ConduitFilter;
import dev.zythis.coppermine.client.ConduitScreen;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.neoforge.NeoForgeTypes;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.FluidUtil;

/** Drag items or fluids from JEI onto a conduit filter. */
@JeiPlugin
public final class ConduitJEI implements IModPlugin {
    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("coppermine", "conduit_filters");
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration r) {
        r.addGhostIngredientHandler(ConduitScreen.class, new Ghosts());
    }

    private static final class Ghosts implements IGhostIngredientHandler<ConduitScreen> {
        @Override
        public <I> List<Target<I>> getTargetsTyped(ConduitScreen s, ITypedIngredient<I> ingredient, boolean doStart) {
            var target = s.sampleTarget();
            if (target == null) return List.of();
            ItemStack item = ingredient.getItemStack().orElse(ItemStack.EMPTY);
            FluidStack fluid = ingredient.getIngredient(NeoForgeTypes.FLUID_STACK).orElse(FluidStack.EMPTY);
            if (s.takesFluids() && fluid.isEmpty() && !item.isEmpty()) fluid = FluidUtil.getFluidContained(item).orElse(FluidStack.EMPTY);
            boolean fits = s.takesItems() ? !item.isEmpty() : s.takesFluids() && !fluid.isEmpty();
            if (!fits) return List.of();
            final ItemStack sendItem = s.takesItems() ? item : ItemStack.EMPTY;
            final FluidStack sendFluid = s.takesFluids() ? fluid : FluidStack.EMPTY;
            var targets = new ArrayList<Target<I>>();
            for (int i = 0; i < ConduitFilter.SIZE; i++) {
                final int slot = i;
                targets.add(new Target<>() {
                    @Override public Rect2i getArea() {
                        return new Rect2i(s.guiLeft() + ConduitScreen.GHOST_X + slot * ConduitScreen.GHOST_STEP, s.guiTop() + ConduitScreen.GHOST_Y, 18, 18);
                    }
                    @Override public void accept(I ignored) { s.acceptJei(target, slot, sendItem, sendFluid); }
                });
            }
            return targets;
        }

        @Override
        public void onComplete() {}
    }
}
