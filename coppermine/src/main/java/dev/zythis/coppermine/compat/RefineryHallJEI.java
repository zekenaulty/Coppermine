package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.AdvancedWorksContent;
import dev.zythis.coppermine.FoundryContent;
import dev.zythis.coppermine.IndustrialProfile;
import dev.zythis.coppermine.RefineryHallBill;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.widgets.IRecipeExtrasBuilder;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** The Hall draws one lot from the workshop drawer. Installed parts stay in the world. */
@JeiPlugin
public final class RefineryHallJEI implements IModPlugin {
    private enum Lot { CONDUITS }
    private static final RecipeType<Lot> TYPE = RecipeType.create("coppermine", "refinery_hall", Lot.class);

    @Override public ResourceLocation getPluginUid() { return TYPE.getUid(); }

    @Override
    public void registerCategories(IRecipeCategoryRegistration registration) {
        var gui = registration.getJeiHelpers().getGuiHelper();
        var icon = gui.createDrawableItemStack(new ItemStack(FoundryContent.BEDPLATE.get()));
        registration.addRecipeCategories(new Category(icon));
    }

    @Override
    public void registerRecipes(IRecipeRegistration registration) {
        registration.addRecipes(TYPE, List.of(Lot.CONDUITS));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration registration) {
        registration.addRecipeCatalysts(TYPE, AdvancedWorksContent.REFINERY_ITEM.get(),
                FoundryContent.SUPPORT.get(), FoundryContent.BEDPLATE.get());
    }

    private record Category(IDrawable icon) implements IRecipeCategory<Lot> {
        @Override public RecipeType<Lot> getRecipeType() { return TYPE; }
        @Override public Component getTitle() { return Component.translatable("jei.coppermine.refinery_hall"); }
        @Override public IDrawable getIcon() { return icon; }
        @Override public int getWidth() { return 174; }
        @Override public int getHeight() { return 128; }

        private static Component label(String key, Object... args) {
            return Component.translatable("jei.coppermine.refinery_hall." + key, args);
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder layout, Lot lot, IFocusGroup focus) {
            // The server profile can arrive after plugin registration.
            var inputs = RefineryHallBill.inputs(IndustrialProfile.client());
            for (int i = 0; i < inputs.size(); i++) {
                layout.addInputSlot(5 + 20 * (i % 4), 16 + 20 * (i / 4))
                        .addItemStack(inputs.get(i)).setStandardSlotBackground();
            }
            layout.addOutputSlot(127, 19).addItemStack(RefineryHallBill.output()).setOutputSlotBackground()
                    .addRichTooltipCallback((slot, tooltip) -> {
                        tooltip.add(label("saving"));
                        tooltip.add(label("hold"));
                    });
            installed(layout, 89, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()));
            installed(layout, 115, new ItemStack(FoundryContent.SUPPORT.get(), 2));
            installed(layout, 141, new ItemStack(FoundryContent.BEDPLATE.get()));
        }

        private static void installed(IRecipeLayoutBuilder layout, int x, ItemStack stack) {
            layout.addSlot(RecipeIngredientRole.CATALYST, x, 60).addItemStack(stack).setStandardSlotBackground();
        }

        @Override
        public void createRecipeExtras(IRecipeExtrasBuilder extras, Lot lot, IFocusGroup focus) {
            extras.addText(label("drawer", IndustrialProfile.client().id()), 4, 3, getWidth() - 8, 10);
            extras.addRecipeArrow(90, 19);
            extras.addText(label("turns"), 97, 43, 76, 10).alignHorizontalCenter();
            extras.addText(label("install"), 4, 64, 80, 10);
            extras.addText(List.of(label("supports"), label("controls"), label("form"), label("draw")),
                    3, 83, getWidth() - 6, 43);
        }
    }
}
