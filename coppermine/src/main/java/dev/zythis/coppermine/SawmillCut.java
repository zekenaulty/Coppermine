package dev.zythis.coppermine;

import javax.annotation.Nullable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Orders for the automatic saw. The existing unflagged trial always means stripping.
 * Recognize the saw's actual result, leaving quantity and recipe selection to Create. */
enum SawmillCut {
    STRIP(Items.OAK_LOG, Items.STRIPPED_OAK_LOG),
    BOARDS(Items.STRIPPED_OAK_LOG, Items.OAK_PLANKS);

    private final Item input;
    private final Item output;

    SawmillCut(Item input, Item output) {
        this.input = input;
        this.output = output;
    }

    Item input() { return input; }
    Item output() { return output; }

    static SawmillCut forOrder(boolean boards) { return boards ? BOARDS : STRIP; }

    @Nullable
    static SawmillCut forFilter(Item selected) {
        if (selected == STRIP.output) return STRIP;
        if (selected == BOARDS.output) return BOARDS;
        return null;
    }

    @Nullable
    static Item observed(ItemStack feed, ItemStack result) {
        if (feed.isEmpty() || result.isEmpty()) return null;
        var cut = forFilter(result.getItem());
        return cut != null && feed.is(cut.input) ? cut.output : null;
    }
}
