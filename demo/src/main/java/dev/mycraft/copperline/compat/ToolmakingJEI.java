package dev.mycraft.copperline.compat;

import dev.mycraft.copperline.*;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.JeiPlugin;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.subtypes.ISubtypeInterpreter;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.RecipeType;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.registration.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Toolmaking: each head with each binding (and the handle) makes one tool. Tools are told apart by their parts. */
@JeiPlugin
public final class ToolmakingJEI implements IModPlugin {
    public record Assembly(ItemStack head,ItemStack handle,ItemStack binding,ItemStack tool){}
    public static final RecipeType<Assembly> TYPE=RecipeType.create("mycraft","toolmaking",Assembly.class);
    @Override public ResourceLocation getPluginUid(){return ResourceLocation.fromNamespaceAndPath("mycraft","toolmaking");}
    @Override public void registerItemSubtypes(ISubtypeRegistration r){
        ISubtypeInterpreter<ItemStack> parts=new ISubtypeInterpreter<>(){
            public Object getSubtypeData(ItemStack s,UidContext c){return ModularTools.parts(s);}
            public String getLegacyStringSubtypeInfo(ItemStack s,UidContext c){
                var p=ModularTools.parts(s);if(p==null)return "";
                return BuiltInRegistries.ITEM.getKey(p.head())+"+"+BuiltInRegistries.ITEM.getKey(p.handle())+"+"+BuiltInRegistries.ITEM.getKey(p.binding());
            }
        };
        for(var t:List.of(ToolmakingContent.PICKAXE.get(),ToolmakingContent.AXE.get(),ToolmakingContent.HOE.get()))r.registerSubtypeInterpreter(t,parts);
    }
    @Override public void registerCategories(IRecipeCategoryRegistration r){r.addRecipeCategories(new Page(r.getJeiHelpers().getGuiHelper()));}
    @Override public void registerRecipes(IRecipeRegistration r){
        var out=new ArrayList<Assembly>();
        for(var tool:ToolmakingContent.catalogue()){
            var p=ModularTools.parts(tool);
            out.add(new Assembly(new ItemStack(p.head()),new ItemStack(p.handle()),new ItemStack(p.binding()),tool));
        }
        r.addRecipes(TYPE,out);
        r.addItemStackInfo(new ItemStack(ToolmakingContent.MODULE.get()),Component.translatable("item.mycraft.toolmaking_module.hint"));
        r.addItemStackInfo(new ItemStack(GridCraftingContent.MODULE.get()),Component.translatable("item.mycraft.mechanical_crafting_module.info"));
    }
    @Override public void registerRecipeCatalysts(IRecipeCatalystRegistration r){
        r.addRecipeCatalysts(TYPE,ToolmakingContent.MODULE.get(),ArtisanGolemContent.ITEM.get());
        r.addRecipeCatalysts(mezz.jei.api.recipe.RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("create","cutting")),ArtisanGolemContent.ITEM.get());
        // The refinery's crafting grid works Create's mechanical crafting recipes that fit it.
        r.addRecipeCatalysts(mezz.jei.api.recipe.RecipeType.createRecipeHolderType(ResourceLocation.fromNamespaceAndPath("create","mechanical_crafting")),
            GridCraftingContent.MODULE.get(),AdvancedWorksContent.REFINERY_ITEM.get());
    }
    private static final class Page implements IRecipeCategory<Assembly>{
        final IDrawable icon;
        Page(mezz.jei.api.helpers.IGuiHelper gui){icon=gui.createDrawableItemStack(new ItemStack(ToolmakingContent.MODULE.get()));}
        public RecipeType<Assembly> getRecipeType(){return TYPE;}
        public Component getTitle(){return Component.translatable("jei.mycraft.toolmaking");}
        public IDrawable getIcon(){return icon;}
        public int getWidth(){return 120;}
        public int getHeight(){return 40;}
        public void setRecipe(IRecipeLayoutBuilder b,Assembly a,IFocusGroup f){
            b.addSlot(RecipeIngredientRole.INPUT,2,12).addItemStack(a.head()).setStandardSlotBackground();
            b.addSlot(RecipeIngredientRole.INPUT,22,12).addItemStack(a.handle()).setStandardSlotBackground();
            b.addSlot(RecipeIngredientRole.INPUT,42,12).addItemStack(a.binding()).setStandardSlotBackground();
            b.addSlot(RecipeIngredientRole.OUTPUT,96,12).addItemStack(a.tool()).setStandardSlotBackground();
        }
        public void draw(Assembly a,IRecipeSlotsView v,GuiGraphics g,double mx,double my){
            g.fill(68,18,88,22,0xff8b8b8b);g.fill(88,15,91,25,0xff8b8b8b);
            g.drawString(Minecraft.getInstance().font,Component.translatable("item.mycraft.toolmaking_module"),2,1,0xff404040,false);
        }
    }
}
