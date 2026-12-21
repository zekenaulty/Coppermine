package dev.zythis.coppermine.compat;

import dev.zythis.coppermine.*;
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

/** Handfuls and powered charges share loaded recipes, with their actual feed and payment shown separately. */
@JeiPlugin
public final class SiftingJEI implements IModPlugin {
    private static final RecipeType<SiftingRecipe> TYPE=RecipeType.create("coppermine","refinery_sifting",SiftingRecipe.class);
    private static final RecipeType<SiftingRecipe> HAND_TYPE=RecipeType.create("coppermine","hand_sifting",SiftingRecipe.class);
    public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("coppermine","refinery_meshes");}
    public void registerCategories(IRecipeCategoryRegistration r){
        var gui=r.getJeiHelpers().getGuiHelper();r.addRecipeCategories(new Page(gui,false),new Page(gui,true));
    }
    public void registerRecipes(IRecipeRegistration r){
        for(var mesh:RefineryMesh.values())if(mesh!=RefineryMesh.NONE)
            r.addItemStackInfo(mesh.sample(),Component.translatable("jei.coppermine.sifting.by_hand"));
        var level=Minecraft.getInstance().level;
        if(level==null)return;
        var recipes=level.getRecipeManager().getAllRecipesFor(IntegrationContent.SIFTING.get()).stream()
                .map(net.minecraft.world.item.crafting.RecipeHolder::value)
                .filter(recipe->RefineryMesh.of(new ItemStack(recipe.mesh()))!=RefineryMesh.NONE).toList();
        // The powered refinery mills its cobble to gravel. Sand/cobble hand assays do not invent a machine route.
        r.addRecipes(TYPE,recipes.stream().filter(recipe->recipe.input()==Items.GRAVEL).toList());
        r.addRecipes(HAND_TYPE,recipes.stream().filter(recipe->recipe.input()==Items.COBBLESTONE||recipe.input()==Items.SAND||recipe.input()==Items.GRAVEL).toList());
    }
    public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        r.addRecipeCatalysts(TYPE,RefinerContent.QUARRY_REFINERY.get().asItem(),AdvancedWorksContent.REFINERY_ITEM.get());
        for(var mesh:RefineryMesh.values())if(mesh!=RefineryMesh.NONE)r.addRecipeCatalysts(HAND_TYPE,mesh.sample().getItem());
    }
    private static final class Page implements IRecipeCategory<SiftingRecipe>{
        private static final int COLUMNS=4,SPACING_X=40,SPACING_Y=32,OUTPUT_Y=54;
        private final IDrawable icon;
        private final boolean hand;
        Page(IGuiHelper gui,boolean hand){
            this.hand=hand;icon=gui.createDrawableItemStack(hand?RefineryMesh.FIBER.sample():new ItemStack(RefinerContent.QUARRY_REFINERY.get()));
        }
        public RecipeType<SiftingRecipe> getRecipeType(){return hand?HAND_TYPE:TYPE;}
        public Component getTitle(){return Component.translatable(hand?"jei.coppermine.hand_sifting":"jei.coppermine.refinery_sifting");}
        public IDrawable getIcon(){return icon;}
        public int getWidth(){return 166;}
        public int getHeight(){return OUTPUT_Y+Math.ceilDiv(SiftingRecipe.MAX_RESULTS,COLUMNS)*SPACING_Y;}
        public void setRecipe(IRecipeLayoutBuilder layout,SiftingRecipe r,IFocusGroup focus){
            slot(layout,RecipeIngredientRole.INPUT,4,16,new ItemStack(hand?r.input():Items.COBBLESTONE,hand?4:1));
            if(!hand)slot(layout,RecipeIngredientRole.RENDER_ONLY,52,16,new ItemStack(r.input()));
            slot(layout,RecipeIngredientRole.CATALYST,112,16,new ItemStack(r.mesh()));
            for(int i=0;i<r.results().size();i++)
                slot(layout,RecipeIngredientRole.OUTPUT,11+i%COLUMNS*SPACING_X,OUTPUT_Y+i/COLUMNS*SPACING_Y,r.results().get(i).stack());
        }
        private static void slot(IRecipeLayoutBuilder b,RecipeIngredientRole role,int x,int y,ItemStack item){b.addSlot(role,x,y).addItemStack(item).setStandardSlotBackground();}
        public void draw(SiftingRecipe r,IRecipeSlotsView slots,GuiGraphics g,double mx,double my){
            var font=Minecraft.getInstance().font;
            g.drawString(font,Component.translatable("jei.coppermine.sifting.feed"),3,4,0xff3b3932,false);
            if(hand)g.drawString(font,Component.translatable("jei.coppermine.sifting.handful"),48,20,0xff3b3932,false);
            else g.drawString(font,Component.translatable("jei.coppermine.sifting.internal"),50,4,0xff3b3932,false);
            g.drawString(font,Component.translatable(hand?"jei.coppermine.sifting.hand_mesh":"jei.coppermine.sifting.mesh"),110,4,0xff3b3932,false);
            g.drawString(font,Component.translatable(hand?"jei.coppermine.sifting.hand_output":"jei.coppermine.sifting.output"),3,39,0xff3b3932,false);
            for(int i=0;i<r.results().size();i++){
                String chance=r.results().get(i).chance()+"%";
                g.drawString(font,chance,19+i%COLUMNS*SPACING_X-font.width(chance)/2,OUTPUT_Y+18+i/COLUMNS*SPACING_Y,0xff413b2c,false);
            }
        }
    }
}
