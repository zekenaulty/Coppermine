package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.*;
import dev.mycraft.copperline.client.ProcessGolemScreen;
import java.util.List;
import mezz.jei.api.*;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.*;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class ProcessGolemJEI implements IModPlugin {
    public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("mycraft","process_golems");}
    @SuppressWarnings({"rawtypes","unchecked"}) public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        for(String id:List.of("mixing","pressing","compacting"))r.addRecipeCatalysts(mezz.jei.api.recipe.RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("create",id)),id.equals("mixing")?ProcessGolemContent.MIXER_ITEM.get():ProcessGolemContent.PRESS_ITEM.get());
        r.addRecipeCatalysts(mezz.jei.api.constants.RecipeTypes.CRAFTING,AdvancedWorksContent.REFINERY_ITEM.get(),ProcessGolemContent.MIXER_ITEM.get(),ArtisanGolemContent.ITEM.get());
        for(String id:List.of("mixing","pressing","compacting","item_application","deploying","sequenced_assembly"))r.addRecipeCatalysts(mezz.jei.api.recipe.RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("create",id)),ArtisanGolemContent.ITEM.get());
    }
    public void registerGuiHandlers(IGuiHandlerRegistration r){
        r.addGhostIngredientHandler(dev.mycraft.copperline.client.ArtisanGolemScreen.class,new IGhostIngredientHandler<dev.mycraft.copperline.client.ArtisanGolemScreen>(){
            @SuppressWarnings("unchecked") public <I> List<Target<I>> getTargetsTyped(dev.mycraft.copperline.client.ArtisanGolemScreen screen,ITypedIngredient<I> ingredient,boolean start){
                if(ingredient.getItemStack().isEmpty())return List.of();
                Target<ItemStack> target=new Target<>(){public Rect2i getArea(){return new Rect2i(screen.getGuiLeft()+15,screen.getGuiTop()+24,20,20);}public void accept(ItemStack s){screen.acceptJeiTarget(s);}};
                return List.of((Target<I>)target);
            }
            public void onComplete(){}
        });r.addGhostIngredientHandler(ProcessGolemScreen.class,new IGhostIngredientHandler<ProcessGolemScreen>(){
        @SuppressWarnings("unchecked") public <I> List<Target<I>> getTargetsTyped(ProcessGolemScreen screen,ITypedIngredient<I> ingredient,boolean start){
            if(ingredient.getItemStack().isEmpty())return List.of();
            Target<ItemStack> target=new Target<>(){public Rect2i getArea(){return new Rect2i(screen.getGuiLeft()+15,screen.getGuiTop()+24,20,20);}public void accept(ItemStack s){screen.acceptJeiTarget(s);}};
            return List.of((Target<I>)target);
        }
        public void onComplete(){}
    });}
}
