package dev.zythis.coppermine.compat;
import java.util.List;
import dev.zythis.coppermine.client.GolemMobilityScreen;
import mezz.jei.api.*;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
@JeiPlugin public final class MobileGolemJEI implements IModPlugin {
    public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("coppermine","mobile_golem");}
    public void registerGuiHandlers(IGuiHandlerRegistration r){r.addGhostIngredientHandler(GolemMobilityScreen.class,new IGhostIngredientHandler<GolemMobilityScreen>(){
        public <I> List<Target<I>> getTargetsTyped(GolemMobilityScreen s,ITypedIngredient<I> in,boolean start){
            if(in.getItemStack().isEmpty())return List.of();return List.of(new Target<>(){
                public Rect2i getArea(){return new Rect2i(s.guiLeft()+142,s.guiTop()+33,19,19);}
                public void accept(I ignored){s.acceptJei(in.getItemStack().orElseThrow());}
            });
        }
        public void onComplete(){}
    });}
}
