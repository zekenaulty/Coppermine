package dev.mycraft.copperline;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/** One persistent pistol and only the core-metal units it needs, available in any crafting grid without XP. */
public final class PistolRepairRecipe extends CustomRecipe {
    public PistolRepairRecipe(CraftingBookCategory category){super(category);}
    private record Found(ItemStack pistol,int copper){}
    private static Found find(CraftingInput input){
        ItemStack pistol=ItemStack.EMPTY;int copper=0;
        for(var stack:input.items())if(FlintlockPistol.is(stack)){
            if(!pistol.isEmpty())return null;
            pistol=stack;
        }
        if(pistol.isEmpty())return null;
        var metal=PistolProgression.coreItem(pistol);
        for(var stack:input.items()){
            if(stack.isEmpty()||stack==pistol)continue;
            if(stack.is(metal))copper++;
            else return null;
        }
        return !pistol.isEmpty()&&pistol.isDamaged()&&copper>0&&copper<=PistolProgression.repairUnits(pistol)
                ?new Found(pistol,copper):null;
    }
    @Override public boolean matches(CraftingInput input,Level level){return find(input)!=null;}
    @Override public ItemStack assemble(CraftingInput input,HolderLookup.Provider registries){
        var found=find(input);return found==null?ItemStack.EMPTY:PistolProgression.repair(found.pistol(),found.copper());
    }
    @Override public boolean canCraftInDimensions(int width,int height){return width*height>=2;}
    @Override public RecipeSerializer<?> getSerializer(){return FlintlockContent.REPAIR.get();}
}
