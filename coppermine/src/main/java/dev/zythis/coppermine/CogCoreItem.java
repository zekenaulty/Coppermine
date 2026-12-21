package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** The credit is a gear-train rating; each machine decides how many it can actually drive. */
public final class CogCoreItem extends Item {
    private final int credits;
    public CogCoreItem(int credits) {
        super(new Item.Properties());
        this.credits = credits;
    }
    public int driveCredits() { return credits; }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        lines.add(Component.translatable("item.coppermine.cog_core.rating",credits).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.coppermine.cog_core.fit").withStyle(ChatFormatting.GRAY));
    }
}
