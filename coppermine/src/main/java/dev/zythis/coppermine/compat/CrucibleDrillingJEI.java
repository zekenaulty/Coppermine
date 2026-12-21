package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.CrucibleCore;
import dev.zythis.coppermine.FirstLavaContent;
import java.util.Arrays;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.IRecipeCatalystRegistration;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Displays Cobble Crucible stone generation modes and swappable Crucible Core upgrades in JEI. */
@JeiPlugin
public final class CrucibleDrillingJEI implements IModPlugin {
    public static final RecipeType<CrucibleCore> TYPE = RecipeType.create("coppermine", "crucible_drilling", CrucibleCore.class);

    @Override
    public ResourceLocation getPluginUid() {
        return ResourceLocation.fromNamespaceAndPath("coppermine", "crucible_drilling");
    }

    @Override
    public void registerCategories(IRecipeCategoryRegistration r) {
        r.addRecipeCategories(new Category(r.getJeiHelpers().getGuiHelper()));
    }

    @Override
    public void registerRecipes(IRecipeRegistration r) {
        r.addRecipes(TYPE, Arrays.asList(CrucibleCore.values()));
    }

    @Override
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r) {
        r.addRecipeCatalysts(TYPE, FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get());
    }

    private static final class Category implements IRecipeCategory<CrucibleCore> {
        private final IDrawable icon;
        private final IDrawable arrow;

        Category(IGuiHelper gui) {
            icon = gui.createDrawableItemStack(new ItemStack(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get()));
            arrow = gui.getRecipeArrow();
        }

        @Override
        public RecipeType<CrucibleCore> getRecipeType() {
            return TYPE;
        }

        @Override
        public Component getTitle() {
            return Component.translatable("jei.coppermine.crucible_drilling");
        }

        @Override
        public IDrawable getIcon() {
            return icon;
        }

        @Override
        public int getWidth() {
            return 166;
        }

        @Override
        public int getHeight() {
            return 60;
        }

        @Override
        public void setRecipe(IRecipeLayoutBuilder layout, CrucibleCore core, IFocusGroup focus) {
            layout.addSlot(RecipeIngredientRole.CATALYST, 10, 22)
                    .addItemStack(new ItemStack(FirstLavaContent.COBBLE_CRUCIBLE_ITEM.get()))
                    .setStandardSlotBackground();
            ItemStack coreItem = core.coreStack();
            if (!coreItem.isEmpty()) {
                layout.addSlot(RecipeIngredientRole.CATALYST, 44, 22)
                        .addItemStack(coreItem)
                        .setStandardSlotBackground();
            }
            layout.addSlot(RecipeIngredientRole.OUTPUT, 128, 22)
                    .addItemStack(new ItemStack(core.product()))
                    .setStandardSlotBackground();
        }

        @Override
        public void draw(CrucibleCore core, IRecipeSlotsView slots, GuiGraphics g, double mx, double my) {
            var font = Minecraft.getInstance().font;
            String header = core == CrucibleCore.NONE ? "Bare Cobble Crucible" : "Fitted Crucible Core";
            g.drawString(font, header, 8, 5, 0xff3b3932, false);
            if (core == CrucibleCore.NONE) {
                g.drawString(font, "(No core)", 38, 27, 0xff6b675e, false);
            }
            arrow.draw(g, 88, 22);
            double secsAt64 = (core.workRequired() / 64.0) / 20.0;
            g.drawString(font, String.format(java.util.Locale.ROOT, "%.1fs @ 64 RPM · 4 SU/RPM", secsAt64),
                    8, 46, 0xff413b2c, false);
        }
    }
}
