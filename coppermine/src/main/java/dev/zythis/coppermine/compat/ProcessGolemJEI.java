package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.*;
import dev.zythis.coppermine.client.ProcessGolemScreen;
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
    public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("coppermine","process_golems");}
    public void registerGuiHandlers(IGuiHandlerRegistration r){
        r.addGhostIngredientHandler(dev.zythis.coppermine.client.WorkerProductionScreen.class,new IGhostIngredientHandler<dev.zythis.coppermine.client.WorkerProductionScreen>(){
            @SuppressWarnings("unchecked") public <I> List<Target<I>> getTargetsTyped(dev.zythis.coppermine.client.WorkerProductionScreen screen,ITypedIngredient<I> ingredient,boolean start){
                if(!screen.getMenu().selectsTarget||ingredient.getItemStack().isEmpty())return List.of();
                Target<ItemStack> target=new Target<>(){public Rect2i getArea(){return new Rect2i(screen.getGuiLeft()+11,screen.getGuiTop()+23,18,18);}public void accept(ItemStack s){screen.acceptJeiTarget(s);}};
                return List.of((Target<I>)target);
            }
            public void onComplete(){}
        });
        r.addGhostIngredientHandler(dev.zythis.coppermine.client.ArtisanGolemScreen.class,new IGhostIngredientHandler<dev.zythis.coppermine.client.ArtisanGolemScreen>(){
            @SuppressWarnings("unchecked") public <I> List<Target<I>> getTargetsTyped(dev.zythis.coppermine.client.ArtisanGolemScreen screen,ITypedIngredient<I> ingredient,boolean start){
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
    });
        r.addGhostIngredientHandler(dev.zythis.coppermine.client.GardenPotScreen.class,new IGhostIngredientHandler<dev.zythis.coppermine.client.GardenPotScreen>(){
            @SuppressWarnings("unchecked") public <I> List<Target<I>> getTargetsTyped(dev.zythis.coppermine.client.GardenPotScreen screen,ITypedIngredient<I> ingredient,boolean start){
                var s=ingredient.getItemStack().orElse(ItemStack.EMPTY);
                if(s.isEmpty()||screen.getMenu().pot()==null||!screen.getMenu().pot().grows(s))return List.of();
                Target<ItemStack> target=new Target<>(){public Rect2i getArea(){return new Rect2i(screen.getGuiLeft()+GardenPotMenu.LOCK_X-1,screen.getGuiTop()+GardenPotMenu.LOCK_Y-1,18,18);}public void accept(ItemStack x){screen.acceptJeiTarget(x);}};
                return List.of((Target<I>)target);
            }
            public void onComplete(){}
        });
    }
}
