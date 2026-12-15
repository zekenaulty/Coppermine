package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.client.CoordinatorScreen;
import dev.mycraft.copperline.client.BeltDockScreen;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

@JeiPlugin
public final class CoordinatorJEI implements IModPlugin {
    @Override public ResourceLocation getPluginUid() { return ResourceLocation.fromNamespaceAndPath("mycraft","workshop_coordinator"); }
    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration) {
        registration.addGuiContainerHandler(BeltDockScreen.class,new IGuiContainerHandler<BeltDockScreen>(){
            @Override public List<Rect2i> getGuiExtraAreas(BeltDockScreen screen){return screen.capabilityAreas();}
        });
        registration.addGhostIngredientHandler(BeltDockScreen.class,new IGhostIngredientHandler<BeltDockScreen>(){
            @Override @SuppressWarnings("unchecked")
            public <I> List<Target<I>> getTargetsTyped(BeltDockScreen screen,ITypedIngredient<I> ingredient,boolean start){
                if(screen.getMenu().garden>=0||ingredient.getItemStack().isEmpty())return List.of();
                Target<ItemStack> target=new Target<>(){
                    public Rect2i getArea(){return screen.targetArea();}
                    public void accept(ItemStack stack){screen.acceptTarget(stack);}
                };
                return List.of((Target<I>)target);
            }
            @Override public void onComplete(){}
        });
        registration.addGuiContainerHandler(CoordinatorScreen.class,new IGuiContainerHandler<CoordinatorScreen>() {
            @Override public List<Rect2i> getGuiExtraAreas(CoordinatorScreen screen) { return List.of(screen.railArea()); }
        });
        registration.addGhostIngredientHandler(CoordinatorScreen.class,new IGhostIngredientHandler<CoordinatorScreen>() {
            @Override @SuppressWarnings("unchecked")
            public <I> List<Target<I>> getTargetsTyped(CoordinatorScreen screen, ITypedIngredient<I> ingredient, boolean start) {
                if (!screen.editingOrders() || ingredient.getItemStack().isEmpty()) return List.of();
                Target<ItemStack> target=new Target<>() {
                    public Rect2i getArea() { return screen.targetArea(); }
                    public void accept(ItemStack stack) { screen.acceptTarget(stack); }
                };
                return List.of((Target<I>)target);
            }
            @Override public void onComplete() {}
        });
    }
}
