package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * A Storage Matrix, fed to a Project Table or Advanced Refinery (crouch-use) to deepen every drawer slot. Matrices
 * are consumed, so there is no limit to how many a table can take. Each tier is crafted from four of the one below
 * plus better parts, and adds six times as much: compressing pays a 1.5x bonus over feeding the four separately.
 */
public final class StorageMatrixItem extends Item {
    /** Stacks per slot added by tiers I to IV. */
    public static final int[] TIER_STACKS={4,24,144,864};
    public final int stacks;
    public StorageMatrixItem(int stacks){super(new Item.Properties());this.stacks=stacks;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
        super.appendHoverText(stack,context,lines,flag);
        lines.add(Component.translatable("item.mycraft.storage_matrix.adds",stacks).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.mycraft.storage_matrix.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
    /** The fewest matrix items whose stacks add up to {@code stacks} (largest tier first). */
    public static List<ItemStack> refund(long stacks){
        var out=new ArrayList<ItemStack>();var tiers=ProjectTableContent.MATRICES;
        for(int t=tiers.size()-1;t>=0&&stacks>0;t--){
            var item=tiers.get(t).get();long n=stacks/item.stacks;stacks-=n*item.stacks;
            while(n>0){int c=(int)Math.min(n,item.getDefaultMaxStackSize());out.add(new ItemStack(item,c));n-=c;}
        }
        return out;
    }
}
