package dev.zythis.coppermine;

import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The two actual saw operations. The unflagged legacy order uses the oak stripping example. */
enum SawmillCut {
    STRIP, BOARDS;

    record Stock(Item raw, Item stripped, Item boards, int yield) {
        Stock(Item raw, Item stripped, Item boards) { this(raw, stripped, boards, 6); }
    }

    // Each group fits one exact conduit filter. Never classify lumber from a broad tag or by name.
    enum Feed {
        LOG("log", "Logs",
            new Stock(Items.OAK_LOG, Items.STRIPPED_OAK_LOG, Items.OAK_PLANKS),
            new Stock(Items.SPRUCE_LOG, Items.STRIPPED_SPRUCE_LOG, Items.SPRUCE_PLANKS),
            new Stock(Items.BIRCH_LOG, Items.STRIPPED_BIRCH_LOG, Items.BIRCH_PLANKS),
            new Stock(Items.JUNGLE_LOG, Items.STRIPPED_JUNGLE_LOG, Items.JUNGLE_PLANKS),
            new Stock(Items.ACACIA_LOG, Items.STRIPPED_ACACIA_LOG, Items.ACACIA_PLANKS),
            new Stock(Items.DARK_OAK_LOG, Items.STRIPPED_DARK_OAK_LOG, Items.DARK_OAK_PLANKS),
            new Stock(Items.MANGROVE_LOG, Items.STRIPPED_MANGROVE_LOG, Items.MANGROVE_PLANKS),
            new Stock(Items.CHERRY_LOG, Items.STRIPPED_CHERRY_LOG, Items.CHERRY_PLANKS)),
        WOOD("wood", "Wood",
            new Stock(Items.OAK_WOOD, Items.STRIPPED_OAK_WOOD, Items.OAK_PLANKS),
            new Stock(Items.SPRUCE_WOOD, Items.STRIPPED_SPRUCE_WOOD, Items.SPRUCE_PLANKS),
            new Stock(Items.BIRCH_WOOD, Items.STRIPPED_BIRCH_WOOD, Items.BIRCH_PLANKS),
            new Stock(Items.JUNGLE_WOOD, Items.STRIPPED_JUNGLE_WOOD, Items.JUNGLE_PLANKS),
            new Stock(Items.ACACIA_WOOD, Items.STRIPPED_ACACIA_WOOD, Items.ACACIA_PLANKS),
            new Stock(Items.DARK_OAK_WOOD, Items.STRIPPED_DARK_OAK_WOOD, Items.DARK_OAK_PLANKS),
            new Stock(Items.MANGROVE_WOOD, Items.STRIPPED_MANGROVE_WOOD, Items.MANGROVE_PLANKS),
            new Stock(Items.CHERRY_WOOD, Items.STRIPPED_CHERRY_WOOD, Items.CHERRY_PLANKS)),
        NETHER("nether", "Stems & hyphae",
            new Stock(Items.CRIMSON_STEM, Items.STRIPPED_CRIMSON_STEM, Items.CRIMSON_PLANKS),
            new Stock(Items.WARPED_STEM, Items.STRIPPED_WARPED_STEM, Items.WARPED_PLANKS),
            new Stock(Items.CRIMSON_HYPHAE, Items.STRIPPED_CRIMSON_HYPHAE, Items.CRIMSON_PLANKS),
            new Stock(Items.WARPED_HYPHAE, Items.STRIPPED_WARPED_HYPHAE, Items.WARPED_PLANKS)),
        BAMBOO("bamboo", "Bamboo blocks",
            new Stock(Items.BAMBOO_BLOCK, Items.STRIPPED_BAMBOO_BLOCK, Items.BAMBOO_PLANKS, 3));

        final String key, title;
        final List<Stock> stocks;

        Feed(String key, String title, Stock... stocks) {
            this.key = key;
            this.title = title;
            this.stocks = List.of(stocks);
        }
    }

    Item input() { return this == STRIP ? Items.OAK_LOG : Items.STRIPPED_OAK_LOG; }
    Item output() { return this == STRIP ? Items.STRIPPED_OAK_LOG : Items.OAK_PLANKS; }

    static SawmillCut forOrder(boolean boards) { return boards ? BOARDS : STRIP; }

    @Nullable
    static SawmillCut forFilter(Item selected) {
        for (var feed : Feed.values()) for (var stock : feed.stocks) {
            if (selected == stock.stripped) return STRIP;
            if (selected == stock.boards) return BOARDS;
        }
        return null;
    }

    @Nullable
    static Item observed(ItemStack feed, ItemStack result) {
        if (feed.isEmpty() || result.isEmpty()) return null;
        for (var group : Feed.values()) for (var stock : group.stocks) {
            if (feed.is(stock.raw) && result.is(stock.stripped)
                    || feed.is(stock.stripped) && result.is(stock.boards)) return result.getItem();
        }
        return null;
    }
}
