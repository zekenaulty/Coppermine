package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;

/** Covers a conduit with the building block held in the other hand. See {@link ConduitFacade}. */
public final class CoverToolItem extends Item {
    public CoverToolItem(Properties properties) { super(properties); }

    /** Only conduits respond. Elsewhere the tool fails, so the block in the other hand is not placed by mistake. */
    @Override public InteractionResult useOn(UseOnContext context) {
        return ConduitFacade.use(context);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.coppermine.cover_tool.hint").withStyle(ChatFormatting.GRAY));
    }
}
