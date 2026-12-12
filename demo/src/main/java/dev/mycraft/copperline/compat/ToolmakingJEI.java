package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.*;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * The Omni-Tool and the Toolmaking Module, explained (their work is not a recipe JEI can draw: repair, investment and
 * added functions all keep the tool's own history), and the Artisan and refinery as catalysts for the recipes they
 * work.
 */
@JeiPlugin
public final class ToolmakingJEI implements IModPlugin {
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("mycraft","toolmaking");}
    @Override public void registerRecipes(IRecipeRegistration r){
        r.addItemStackInfo(new ItemStack(ToolmakingContent.OMNI_TOOL.get()),Component.translatable("item.mycraft.omni_tool.info"));
        r.addItemStackInfo(new ItemStack(ToolmakingContent.MODULE.get()),Component.translatable("item.mycraft.toolmaking_module.info"));
        r.addItemStackInfo(new ItemStack(GridCraftingContent.MODULE.get()),Component.translatable("item.mycraft.mechanical_crafting_module.info"));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        r.addRecipeCatalysts(mezz.jei.api.recipe.RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("create","cutting")),ArtisanGolemContent.ITEM.get());
        // The refinery's crafting grid works Create's mechanical crafting recipes that fit it.
        r.addRecipeCatalysts(mezz.jei.api.recipe.RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("create","mechanical_crafting")),
            GridCraftingContent.MODULE.get(),AdvancedWorksContent.REFINERY_ITEM.get());
    }
}
