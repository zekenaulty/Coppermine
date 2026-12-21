package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Physical drawer-depth upgrades, ordered by the preceding matrix in their crafting recipe. */
public final class StorageMatrixItem extends Item {
    static final int[] TIER_STACKS={4,24,144,864,5_184,31_104,186_624,1_119_744,6_718_464};
    static int sockets(int tier){return tier<4?4:2;}

    /** Added stacks per slot once all grades below the given tier are filled. */
    static int threshold(int tier){
        int stacks=0;
        for(int i=0;i<tier;i++)stacks+=sockets(i)*TIER_STACKS[i];
        return stacks;
    }
    static final int MAX_ADDED_STACKS=threshold(TIER_STACKS.length);

    public final int tier,stacks;
    public StorageMatrixItem(int tier){super(new Item.Properties());this.tier=tier;this.stacks=TIER_STACKS[tier];}

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag){
        super.appendHoverText(stack,context,lines,flag);
        lines.add(Component.translatable("item.coppermine.storage_matrix.adds",String.format(java.util.Locale.ROOT,"%,d",stacks))
                .withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("item.coppermine.storage_matrix.hint",tier+1,TIER_STACKS.length,sockets(tier))
                .withStyle(ChatFormatting.DARK_GRAY));
        if(tier>0)lines.add(Component.translatable("item.coppermine.storage_matrix.prerequisite",
                ProjectTableContent.MATRICES.get(tier-1).get().getDescription()).withStyle(ChatFormatting.DARK_GRAY));
    }

    /**
     * Old saves only record an aggregate. Use exactly the four denominations available to the old refund system.
     * Bound a single interaction even for an extreme old or externally edited save. The next reset pays the rest.
     */
    static long refundLegacy(long stacks,List<ItemStack> refund){
        int budget=32;
        for(int i=3;i>=0;i--){
            var matrix=ProjectTableContent.MATRICES.get(i).get();
            while(stacks>=matrix.stacks && budget>0){
                int count=(int)Math.min(stacks/matrix.stacks,matrix.getDefaultMaxStackSize());
                refund.add(new ItemStack(matrix,count));
                stacks-=(long)count*matrix.stacks;
                budget--;
            }
        }
        return stacks;
    }
}
