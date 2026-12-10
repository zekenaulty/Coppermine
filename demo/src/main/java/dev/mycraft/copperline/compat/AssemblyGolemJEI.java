package dev.mycraft.copperline.compat;

import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import dev.mycraft.copperline.AssemblyGolemMenu;
import dev.mycraft.copperline.GolemContent;
import dev.mycraft.copperline.client.AssemblyGolemScreen;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * JEI integration for the Mechanical Assembly Golem:
 * 1. Allows dragging any item directly from JEI into the golem's ghost target slot without owning a sample.
 * 2. Registers the Mechanical Assembly Golem as a catalyst on Create's Sequenced Assembly category.
 * 3. Adds a clickable recipe area over the golem's progress bar to browse Sequenced Assembly recipes.
 */
@JeiPlugin
public final class AssemblyGolemJEI implements IModPlugin {
    public static final RecipeType<RecipeHolder<SequencedAssemblyRecipe>> SEQUENCED_ASSEMBLY =
            RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("create", "sequenced_assembly"));

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("mycraft", "assembly_golem");
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(SEQUENCED_ASSEMBLY, GolemContent.ASSEMBLY_GOLEM_ITEM.get());
    }

    @Override
    public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addRecipeClickArea(AssemblyGolemScreen.class, 38, 34, 124, 10, SEQUENCED_ASSEMBLY);
        registration.addGhostIngredientHandler(AssemblyGolemScreen.class, new GhostHandler());
    }

    private static final class GhostHandler implements IGhostIngredientHandler<AssemblyGolemScreen> {
        @Override
        @SuppressWarnings("unchecked")
        public <I> List<Target<I>> getTargetsTyped(AssemblyGolemScreen screen, ITypedIngredient<I> ingredient, boolean doStart) {
            if (!screen.getMenu().mayEdit()) return List.of();
            var optStack = ingredient.getItemStack();
            if (optStack.isEmpty()) return List.of();
            Rect2i area = new Rect2i(
                    screen.getGuiLeft() + AssemblyGolemMenu.GHOST_SLOT_X - 1,
                    screen.getGuiTop() + AssemblyGolemMenu.GHOST_SLOT_Y - 1,
                    18, 18);
            Target<ItemStack> target = new Target<>() {
                @Override
                public Rect2i getArea() {
                    return area;
                }

                @Override
                public void accept(ItemStack stack) {
                    screen.acceptJeiTarget(stack);
                }
            };
            return List.of((Target<I>) target);
        }

        @Override
        public void onComplete() {}
    }
}
