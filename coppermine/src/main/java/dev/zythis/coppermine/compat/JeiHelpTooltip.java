package dev.zythis.coppermine.compat;

import java.util.List;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.recipe.transfer.IRecipeTransferError;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;

/** Use the same full-size wrapped directions on the recipe and Move Items. */
record JeiHelpTooltip(List<Component> lines) implements IRecipeTransferError {
    @Override public Type getType() { return Type.USER_FACING; }

    @Override public void getTooltip(ITooltipBuilder tooltip) {
        tooltip.add(Component.translatable("jei.tooltip.transfer"));
        add(tooltip, lines);
    }

    static void add(ITooltipBuilder tooltip, List<Component> lines) {
        var client = Minecraft.getInstance();
        int width = Math.min(260, client.getWindow().getGuiScaledWidth() / 2 - 18);
        for (var line : lines) tooltip.addAll(client.font.getSplitter().splitLines(line, width, Style.EMPTY));
    }
}
