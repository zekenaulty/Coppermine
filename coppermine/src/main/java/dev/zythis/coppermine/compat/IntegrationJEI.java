package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.*;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.transfer.*;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import java.util.List;
import java.util.Optional;

@JeiPlugin
public final class IntegrationJEI implements IModPlugin {
    public static final RecipeType<IntegrationPlan> TYPE=RecipeType.create("coppermine","integration",IntegrationPlan.class);
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("coppermine","integration_plans");}
    @Override public void registerCategories(IRecipeCategoryRegistration registration){
        registration.addRecipeCategories(new Category(registration.getJeiHelpers().getGuiHelper()));
    }
    @Override public void registerRecipes(IRecipeRegistration registration){
        var level=Minecraft.getInstance().level;
        if(level!=null) registration.addRecipes(TYPE,level.getRecipeManager().getAllRecipesFor(IntegrationContent.PLANS.get()).stream()
                .map(r->(IntegrationPlan)r.value()).toList());
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration registration){
        registration.addRecipeCatalysts(TYPE,ProjectTableContent.ITEM.get());
    }
    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration){
        var helper=registration.getTransferHelper();
        registration.addRecipeTransferHandler(new IRecipeTransferInfo<ProjectTableMenu,IntegrationPlan>(){
            public Class<ProjectTableMenu> getContainerClass(){return ProjectTableMenu.class;}
            public Optional<MenuType<ProjectTableMenu>> getMenuType(){return Optional.of(ProjectTableContent.MENU.get());}
            public RecipeType<IntegrationPlan> getRecipeType(){return TYPE;}
            public boolean canHandle(ProjectTableMenu menu,IntegrationPlan recipe){return !menu.showingSides()&&!menu.isPinned()&&recipe.missing(menu.mastery())==0;}
            public IRecipeTransferError getHandlingError(ProjectTableMenu menu,IntegrationPlan recipe){
                if(menu.showingSides())return helper.createUserErrorWithTooltip(Component.translatable("gui.coppermine.project_table.sides_for_jei"));
                if(menu.isPinned())return helper.createUserErrorWithTooltip(Component.translatable("gui.coppermine.project_table.unpin_for_jei"));
                var missing = JeiGuidance.steps(recipe, menu.mastery());
                if (missing.isEmpty()) return helper.createUserErrorWithTooltip(Component.translatable("integration.coppermine.workbench"));
                return new JeiHelpTooltip(JeiGuidance.instructions(missing, true));
            }
            public List<Slot> getRecipeSlots(ProjectTableMenu menu,IntegrationPlan recipe){return List.copyOf(menu.slots.subList(1,10));}
            public List<Slot> getInventorySlots(ProjectTableMenu menu,IntegrationPlan recipe){return menu.transferInventorySlots();}
        });
    }
    private static final class Category implements IRecipeCategory<IntegrationPlan>{
        private final IDrawable icon,arrow;
        Category(IGuiHelper gui){icon=gui.createDrawableItemStack(new ItemStack(ProjectTableContent.ITEM.get()));arrow=gui.getRecipeArrow();}
        public RecipeType<IntegrationPlan> getRecipeType(){return TYPE;}
        public Component getTitle(){return Component.translatable("integration.coppermine.title");}
        public IDrawable getIcon(){return icon;}
        public int getWidth(){return 174;} public int getHeight(){return 126;}
        public void setRecipe(IRecipeLayoutBuilder layout,IntegrationPlan plan,IFocusGroup focuses){
            var shape=plan.shape();
            for(int y=0;y<3;y++)for(int x=0;x<3;x++){
                var ingredient=x<shape.getWidth()&&y<shape.getHeight()?shape.getIngredients().get(y*shape.getWidth()+x):Ingredient.EMPTY;
                layout.addSlot(RecipeIngredientRole.INPUT,11+18*x,21+18*y).addIngredients(ingredient).setStandardSlotBackground();
            }
            var level=Minecraft.getInstance().level;
            if(level!=null)layout.addSlot(RecipeIngredientRole.OUTPUT,112,39).addItemStack(plan.getResultItem(level.registryAccess())).setStandardSlotBackground();
        }
        private static Integer knowledge() {
            var player = Minecraft.getInstance().player;
            return player != null && player.containerMenu instanceof ProjectTableMenu table ? table.mastery() : null;
        }
        @Override public void getTooltip(ITooltipBuilder tooltip, IntegrationPlan plan, IRecipeSlotsView slots, double x, double y) {
            if (y < 77) return;
            var known = knowledge();
            JeiHelpTooltip.add(tooltip, JeiGuidance.instructions(JeiGuidance.steps(plan, known), known != null));
            JeiHelpTooltip.add(tooltip, plan.assemblyHints());
        }
        public void draw(IntegrationPlan plan,IRecipeSlotsView slots,GuiGraphics gg,double mx,double my){
            var font=Minecraft.getInstance().font;
            gg.drawString(font,Component.translatable("integration.coppermine.workbench"),5,3,0xff3a3026,false);
            arrow.draw(gg,75,39);
            int y=77;
            var lines=new java.util.ArrayList<Component>();
            if (!plan.requires().isEmpty()) {
                var known = knowledge();
                var steps = JeiGuidance.steps(plan, known);
                if (steps.isEmpty()) lines.add(JeiGuidance.text("ready"));
                else {
                    lines.add(JeiGuidance.text(known == null ? "browse" : "missing"));
                    for (var step : steps) lines.add(JeiGuidance.name(step));
                }
            }
            var hints = plan.assemblyHints();
            if (hints.stream().anyMatch(hint -> font.width(hint) > getWidth() - 10)) {
                lines.add(JeiGuidance.text("assembly"));
            } else {
                lines.addAll(hints);
            }
            for (var text : lines) {
                if (y + font.lineHeight > getHeight()) break;
                var label = font.width(text) <= getWidth() - 10 ? text : JeiGuidance.text("details");
                gg.drawString(font, label, 5, y, 0xff3a3026, false);
                y += 10;
            }
        }
    }
}
