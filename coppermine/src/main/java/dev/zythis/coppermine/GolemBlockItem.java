package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;

class GolemBlockItem extends BlockItem {
    GolemBlockItem(Block block) {
        super(block, new Properties());
    }

    static boolean isIndividual(ItemStack stack) {
        return stack.has(DataComponents.CUSTOM_NAME) || stack.has(DataComponents.BASE_COLOR)
                || stack.has(FanModuleContent.CARGO.get());
    }

    @Override
    public int getMaxStackSize(ItemStack stack) {
        return isIndividual(stack) ? 1 : super.getMaxStackSize(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        super.appendHoverText(stack, context, lines, flags);
        var color = stack.get(DataComponents.BASE_COLOR);
        if (color != null) {
            lines.add(Component.translatable("coppermine.golem.paint_finish",
                    Component.translatable("color.minecraft." + color.getSerializedName())));
        }
        lines.add(Component.translatable("coppermine.golem.customize_hint").withStyle(ChatFormatting.GRAY));
    }
}
