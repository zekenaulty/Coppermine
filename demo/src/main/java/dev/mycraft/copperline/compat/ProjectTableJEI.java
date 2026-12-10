package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.ProjectTableContent;
import dev.mycraft.copperline.ProjectTableMenu;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.constants.RecipeTypes;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;
import java.util.List;
import java.util.Optional;

@JeiPlugin
public final class ProjectTableJEI implements IModPlugin {
    @Override public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("mycraft", "project_table");
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(RecipeTypes.CRAFTING, ProjectTableContent.ITEM.get());
    }
    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration) {
        var helper = registration.getTransferHelper();
        registration.addRecipeTransferHandler(new IRecipeTransferInfo<ProjectTableMenu, RecipeHolder<CraftingRecipe>>() {
            public Class<ProjectTableMenu> getContainerClass() { return ProjectTableMenu.class; }
            public Optional<MenuType<ProjectTableMenu>> getMenuType() { return Optional.of(ProjectTableContent.MENU.get()); }
            public RecipeType<RecipeHolder<CraftingRecipe>> getRecipeType() { return RecipeTypes.CRAFTING; }
            public boolean canHandle(ProjectTableMenu menu, RecipeHolder<CraftingRecipe> recipe) { return !menu.isPinned(); }
            public IRecipeTransferError getHandlingError(ProjectTableMenu menu, RecipeHolder<CraftingRecipe> recipe) {
                return menu.isPinned() ? helper.createUserErrorWithTooltip(Component.translatable("gui.mycraft.project_table.unpin_for_jei")) : null;
            }
            public List<Slot> getRecipeSlots(ProjectTableMenu menu, RecipeHolder<CraftingRecipe> recipe) {
                return List.copyOf(menu.slots.subList(1, 10));
            }
            public List<Slot> getInventorySlots(ProjectTableMenu menu, RecipeHolder<CraftingRecipe> recipe) {
                return menu.transferInventorySlots();
            }
        });
    }
}
