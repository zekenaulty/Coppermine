package dev.mycraft.copperline;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.crafter.MechanicalCraftingRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * The Advanced Refinery's crafting grid. It works Create's own {@code create:mechanical_crafting} recipes (so new large
 * recipes are written the way Create writes them) as long as the recipe fits the grid, and ordinary crafting-table
 * recipes too. The grid is stored nine cells wide whatever its size: cell {@code row * 9 + col}.
 */
public final class GridCrafting {
    private GridCrafting(){}
    public static final int MAX=9, CELLS=MAX*MAX;
    /** Work per filled cell: a crafter passing one item along. A small recipe costs at least a crafting table's craft. */
    static final float CELL_WORK=256;
    static float work(int cells){return Math.max(WorkshopPlanner.CRAFT_WORK,cells*CELL_WORK);}
    /** The grid side a mechanical crafting recipe needs; 0 for anything else. */
    static int size(Recipe<?> r){return r instanceof MechanicalCraftingRecipe m?Math.max(m.getWidth(),m.getHeight()):0;}
    /** Crafters for a grid of side {@code n}. */
    public static int crafters(int n){return n*n;}

    /** What one craft of the grid makes: the result, what the ingredients leave behind, and the cells it used. */
    public record Match(RecipeHolder<?> recipe,ItemStack result,List<ItemStack> remainders,int cells){}

    /** The recipe the grid's top-left {@code side} by {@code side} cells make, or null. */
    public static Match find(Level level,IItemHandler grid,int side){
        int minR=MAX,minC=MAX,maxR=-1,maxC=-1,cells=0;
        for(int r=0;r<side;r++)for(int c=0;c<side;c++)if(!grid.getStackInSlot(r*MAX+c).isEmpty()){
            minR=Math.min(minR,r);maxR=Math.max(maxR,r);minC=Math.min(minC,c);maxC=Math.max(maxC,c);cells++;
        }
        if(cells==0)return null;
        int w=maxC-minC+1,h=maxR-minR+1;
        var items=new ArrayList<ItemStack>(w*h);
        for(int r=0;r<h;r++)for(int c=0;c<w;c++)items.add(grid.getStackInSlot((minR+r)*MAX+minC+c));
        for(var holder:level.getRecipeManager().getAllRecipesFor(AllRecipeTypes.MECHANICAL_CRAFTING.<CraftingInput,MechanicalCraftingRecipe>getType())){
            var m=holder.value();if(m.getWidth()!=w||m.getHeight()!=h)continue;
            if(!fits(m,items,w,h,false)&&!(m.acceptsMirrored()&&fits(m,items,w,h,true)))continue;
            var remainders=new ArrayList<ItemStack>();
            for(var s:items)if(!s.isEmpty()&&s.hasCraftingRemainingItem())remainders.add(s.getCraftingRemainingItem());
            return new Match(holder,m.getResultItem(level.registryAccess()).copy(),remainders,cells);
        }
        if(w>3||h>3)return null;
        var input=CraftingInput.of(w,h,items);
        var found=level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,input,level).orElse(null);
        if(found==null)return null;
        var result=found.value().assemble(input,level.registryAccess());if(result.isEmpty())return null;
        var remainders=new ArrayList<ItemStack>();for(var s:found.value().getRemainingItems(input))if(!s.isEmpty())remainders.add(s);
        return new Match(found,result,remainders,cells);
    }
    private static boolean fits(ShapedRecipe r,List<ItemStack> items,int w,int h,boolean mirrored){
        var ins=r.getIngredients();
        for(int row=0;row<h;row++)for(int col=0;col<w;col++){
            var in=ins.get(row*w+(mirrored?w-1-col:col));var s=items.get(row*w+col);
            if(in.isEmpty()?!s.isEmpty():!in.test(s))return false;
        }
        return true;
    }
}
