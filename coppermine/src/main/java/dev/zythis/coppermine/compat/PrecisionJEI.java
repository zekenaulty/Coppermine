package dev.zythis.coppermine.compat;
import java.util.*;
import dev.zythis.coppermine.client.PrecisionScreen;
import mezz.jei.api.*;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
@JeiPlugin public final class PrecisionJEI implements IModPlugin{
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("coppermine","precision_extraction");}
    @Override public void registerGuiHandlers(IGuiHandlerRegistration r){r.addGhostIngredientHandler(PrecisionScreen.class,new Ghosts());}
    private static final class Ghosts implements IGhostIngredientHandler<PrecisionScreen>{
        @Override public <I> List<Target<I>> getTargetsTyped(PrecisionScreen s,ITypedIngredient<I> ingredient,boolean start){
            if(ingredient.getItemStack().isEmpty())return List.of();
            var targets=new ArrayList<Target<I>>();
            for(int i=0;i<9;i++){final int slot=i;targets.add(new Target<>(){
                public Rect2i getArea(){return new Rect2i(s.guiLeft()+8+slot*26,s.guiTop()+90,20,20);}
                public void accept(I ignored){s.acceptJei(slot,ingredient.getItemStack().orElseThrow());}
            });}return targets;
        }
        @Override public void onComplete(){}
    }
}
