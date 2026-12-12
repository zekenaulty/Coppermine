package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.*;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;

/** Show the server's current sifting rolls, including the real cobble intake and reusable mesh. */
@JeiPlugin
public final class SiftingJEI implements IModPlugin {
    private static final RecipeType<SiftingRecipe> TYPE=RecipeType.create("mycraft","refinery_sifting",SiftingRecipe.class);
    public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("mycraft","refinery_meshes");}
    public void registerCategories(IRecipeCategoryRegistration r){r.addRecipeCategories(new Page(r.getJeiHelpers().getGuiHelper()));}
    public void registerRecipes(IRecipeRegistration r){
        r.addItemStackInfo(new ItemStack(RefinerContent.FIBER_MESH.get()),Component.translatable("jei.mycraft.sifting.by_hand"));
        var l=Minecraft.getInstance().level;
        if(l!=null)r.addRecipes(TYPE,l.getRecipeManager().getAllRecipesFor(IntegrationContent.SIFTING.get()).stream()
                .map(net.minecraft.world.item.crafting.RecipeHolder::value).toList());
    }
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r){r.addRecipeCatalysts(TYPE,RefinerContent.QUARRY_REFINERY.get().asItem(),AdvancedWorksContent.REFINERY_ITEM.get());}
    private static final class Page implements IRecipeCategory<SiftingRecipe>{
        final IDrawable icon;
        Page(IGuiHelper gui){icon=gui.createDrawableItemStack(new ItemStack(RefinerContent.QUARRY_REFINERY.get()));}
        public RecipeType<SiftingRecipe> getRecipeType(){return TYPE;}
        public Component getTitle(){return Component.translatable("jei.mycraft.refinery_sifting");}
        public IDrawable getIcon(){return icon;}
        public int getWidth(){return 166;}
        public int getHeight(){return 92;}
        public void setRecipe(IRecipeLayoutBuilder layout,SiftingRecipe r,IFocusGroup focus){
            slot(layout,RecipeIngredientRole.INPUT,4,16,new ItemStack(Items.COBBLESTONE));
            slot(layout,RecipeIngredientRole.RENDER_ONLY,52,16,new ItemStack(r.input()));
            slot(layout,RecipeIngredientRole.CATALYST,112,16,new ItemStack(r.mesh()));
            for(int i=0;i<r.results().size();i++)slot(layout,RecipeIngredientRole.OUTPUT,4+i%3*55,50+i/3*22,r.results().get(i).stack());
        }
        private static void slot(IRecipeLayoutBuilder b,RecipeIngredientRole role,int x,int y,ItemStack item){b.addSlot(role,x,y).addItemStack(item).setStandardSlotBackground();}
        public void draw(SiftingRecipe r,IRecipeSlotsView slots,GuiGraphics g,double mx,double my){
            var font=Minecraft.getInstance().font;
            g.drawString(font,Component.translatable("jei.mycraft.sifting.feed"),3,4,0xff3b3932,false);
            g.drawString(font,Component.translatable("jei.mycraft.sifting.internal"),50,4,0xff3b3932,false);
            g.drawString(font,Component.translatable("jei.mycraft.sifting.mesh"),110,4,0xff3b3932,false);
            g.drawString(font,Component.translatable("jei.mycraft.sifting.output"),3,37,0xff3b3932,false);
            for(int i=0;i<r.results().size();i++)g.drawString(font,r.results().get(i).chance()+"%",23+i%3*55,55+i/3*22,0xff413b2c,false);
        }
    }
}
