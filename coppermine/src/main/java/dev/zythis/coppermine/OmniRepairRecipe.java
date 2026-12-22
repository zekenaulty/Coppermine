package dev.zythis.coppermine;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * Mend an Omni-Tool in any crafting grid (a crafting table, the inventory, a Project Table): the tool and one or more
 * of its core material. Each unit restores a fixed share of durability ({@link CopperlineConfig#repairPerUnit}); the
 * recipe only matches when every piece is needed. A storage block can still mend more than the tool lacks, so what it
 * doesn't spend comes back (#379): whole ingots in the block's slot, nuggets in the tool's. The tool keeps everything
 * else: its identity, experience, investments, enchantments and name.
 */
public final class OmniRepairRecipe extends CustomRecipe {
    public OmniRepairRecipe(CraftingBookCategory category){super(category);}

    /** The tool and the units of its core material in {@code in}, or null when they do not make a repair. */
    private static Found find(CraftingInput in){
        ItemStack tool=ItemStack.EMPTY;int units=0,smallest=Integer.MAX_VALUE,toolSlot=-1,blockSlot=-1;
        for(int i=0;i<in.size();i++){
            var s=in.getItem(i);if(s.isEmpty())continue;
            if(OmniTool.is(s)){if(!tool.isEmpty())return null;tool=s;toolSlot=i;}
        }
        if(tool.isEmpty()||!tool.isDamaged())return null;
        for(int i=0;i<in.size();i++){
            var s=in.getItem(i);if(s.isEmpty()||s==tool)continue;
            int value=OmniTool.repairValue(tool,s);
            if(value==0)return null;
            units+=value;
            smallest=Math.min(smallest,value);
            if(value==OmniTool.BLOCK_REPAIR_VALUE)blockSlot=i;
        }
        return units>0&&OmniTool.repairPoints(tool,units-smallest)<tool.getDamageValue()?new Found(tool,units,toolSlot,blockSlot):null;
    }
    private record Found(ItemStack tool,int units,int toolSlot,int blockSlot){}

    @Override public boolean matches(CraftingInput in,Level level){return find(in)!=null;}
    @Override public ItemStack assemble(CraftingInput in,HolderLookup.Provider registries){
        var f=find(in);return f==null?ItemStack.EMPTY:OmniTool.repairByValue(f.tool(),f.units());
    }
    /**
     * What the repair doesn't spend comes back (#379): a storage block's spare ingots stay in its slot, and the nuggets left
     * over from a block or an ingot take the tool's slot, which the repair always empties. Nuggets are spent whole.
     */
    @Override public NonNullList<ItemStack> getRemainingItems(CraftingInput in){
        var left=super.getRemainingItems(in);
        var f=find(in);
        if(f==null)return left;
        int spare=f.units()-OmniTool.repairNeed(f.tool());
        if(spare<=0)return left;
        var ingot=OmniTool.core(f.tool());
        var nugget=Metalwork.nugget(ingot);
        if(spare>=9&&f.blockSlot()>=0)left.set(f.blockSlot(),new ItemStack(ingot,spare/9));
        if(spare%9>0&&nugget!=null)left.set(f.toolSlot(),new ItemStack(nugget,spare%9));
        return left;
    }
    @Override public boolean canCraftInDimensions(int w,int h){return w*h>=2;}
    @Override public RecipeSerializer<?> getSerializer(){return ToolmakingContent.REPAIR.get();}
}
