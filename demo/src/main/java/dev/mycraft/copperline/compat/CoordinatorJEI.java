package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.client.CoordinatorScreen;
import dev.mycraft.copperline.client.BeltDockScreen;
import dev.mycraft.copperline.client.ProjectTableScreen;
import dev.mycraft.copperline.client.WorkshopRequestScreen;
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
            @Override public List<Rect2i> getGuiExtraAreas(CoordinatorScreen screen) { return screen.capabilityAreas(); }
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
        // Item requests (#165): drop a target on the request view, or on the workbench's Request button to open it.
        registration.addGuiContainerHandler(WorkshopRequestScreen.class,new IGuiContainerHandler<WorkshopRequestScreen>() {
            @Override public List<Rect2i> getGuiExtraAreas(WorkshopRequestScreen screen) { return screen.capabilityAreas(); }
        });
        registration.addGhostIngredientHandler(WorkshopRequestScreen.class,new IGhostIngredientHandler<WorkshopRequestScreen>() {
            @Override @SuppressWarnings("unchecked")
            public <I> List<Target<I>> getTargetsTyped(WorkshopRequestScreen screen, ITypedIngredient<I> ingredient, boolean start) {
                if (ingredient.getItemStack().isEmpty()) return List.of();
                Target<ItemStack> target=new Target<>() {
                    public Rect2i getArea() { return screen.targetArea(); }
                    public void accept(ItemStack stack) { screen.acceptTarget(stack); }
                };
                return List.of((Target<I>)target);
            }
            @Override public void onComplete() {}
        });
        registration.addGhostIngredientHandler(ProjectTableScreen.class,new IGhostIngredientHandler<ProjectTableScreen>() {
            @Override @SuppressWarnings("unchecked")
            public <I> List<Target<I>> getTargetsTyped(ProjectTableScreen screen, ITypedIngredient<I> ingredient, boolean start) {
                var area=screen.requestArea();
                if (area==null || ingredient.getItemStack().isEmpty()) return List.of();
                Target<ItemStack> target=new Target<>() {
                    public Rect2i getArea() { return area; }
                    public void accept(ItemStack stack) { screen.requestTarget(stack); }
                };
                return List.of((Target<I>)target);
            }
            @Override public void onComplete() {}
        });
    }
}
