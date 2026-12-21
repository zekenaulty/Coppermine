package dev.zythis.coppermine;

import java.util.Collections;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ResourceCompressionGameTests {
    private static CraftingInput grid(ItemStack sample) {
        return CraftingInput.of(3, 3, Collections.nCopies(9, sample));
    }

    private static void craft(GameTestHelper h, CraftingInput input, ItemStack expected) {
        var level = h.getLevel();
        var matches = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(matches.size() == 1, "Expected one route from " + input.getItem(0) + " to " + expected
                + ", got " + matches.stream().map(RecipeHolder::id).toList());
        var holder = matches.getFirst();
        if (holder.id().getPath().startsWith("compression/pack/"))
            h.assertTrue(!com.simibubi.create.AllRecipeTypes.CAN_BE_AUTOMATED.test(holder),
                    "Create can consume process inputs for " + holder.id());
        var recipe = holder.value();
        h.assertTrue(ItemStack.matches(recipe.assemble(input, level.registryAccess()), expected)
                && recipe.getRemainingItems(input).stream().allMatch(ItemStack::isEmpty),
                "Wrong quantity or extra remainder making " + expected);
    }

    @GameTest(template = "test_room")
    public static void everyResourceCompressionStepHasOneReversibleRecipe(GameTestHelper h) {
        int families = 0;
        for (var item : BuiltInRegistries.ITEM) {
            var sample = item.getDefaultInstance();
            var packed = ResourceCompression.compress(sample);
            if (packed.isEmpty()) continue;
            var opened = ResourceCompression.expand(packed);
            h.assertTrue(packed.getCount() == 1 && ItemStack.matches(opened, sample.copyWithCount(9)),
                    "Compression does not conserve " + sample);
            craft(h, grid(sample), packed);
            craft(h, CraftingInput.of(1, 1, List.of(packed)), opened);
            if (!ResourceCompression.compress(packed).isEmpty()) continue;
            families++;
            // Walk back down nine custom rungs, before any vanilla nugget, ingot or block routes.
            var current = packed;
            for (int tier = 9; tier > 0; tier--) {
                var id = BuiltInRegistries.ITEM.getKey(current.getItem());
                h.assertTrue(current.getItem() instanceof BlockItem && id.getPath().endsWith("_" + tier),
                        "Broken tier " + tier + " under " + packed);
                var state = ((BlockItem) current.getItem()).getBlock().defaultBlockState();
                var drops = Block.getDrops(state, h.getLevel(), h.absolutePos(new BlockPos(2, 2, 2)), null);
                h.assertTrue(state.is(BlockTags.MINEABLE_WITH_PICKAXE) && drops.size() == 1
                        && ItemStack.matches(drops.getFirst(), current), "Broken harvest route for " + id);
                current = ResourceCompression.expand(current).copyWithCount(1);
            }
        }
        h.assertTrue(families >= 87, "Missing resource families, found " + families);
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void compressionKeepsNamedGoodsAndExistingStorageRoutes(GameTestHelper h) {
        var dirt = new ItemStack(Items.DIRT, 9);
        var compressed = ResourceCompression.compress(dirt);
        h.assertTrue(dirt.getCount() == 9 && compressed.is(BuiltInRegistries.ITEM.get(Copperline.id("compressed_dirt_1"))),
                "Quoting a block consumed payment or returned the wrong tier");
        var manager = h.getLevel().getRecipeManager();
        dirt.set(DataComponents.CUSTOM_NAME, Component.literal("My soil"));
        h.assertTrue(ResourceCompression.compress(dirt).isEmpty()
                && manager.getRecipeFor(RecipeType.CRAFTING, grid(dirt), h.getLevel()).isEmpty(), "Lost a custom name");
        compressed.set(DataComponents.CUSTOM_NAME, Component.literal("My crate"));
        h.assertTrue(ResourceCompression.expand(compressed).isEmpty()
                && manager.getRecipeFor(RecipeType.CRAFTING, CraftingInput.of(1, 1, List.of(compressed)), h.getLevel()).isEmpty(),
                "Unpacked a personalized block");
        h.assertTrue(ResourceCompression.compress(new ItemStack(Items.COAL)).is(Items.COAL_BLOCK)
                && ResourceCompression.compress(new ItemStack(Items.REDSTONE)).is(Items.REDSTONE_BLOCK)
                && ResourceCompression.compress(new ItemStack(Items.LAPIS_LAZULI)).is(Items.LAPIS_BLOCK)
                && ResourceCompression.compress(new ItemStack(Items.IRON_NUGGET)).is(Items.IRON_INGOT),
                "Replaced a native storage route");
        craft(h, CraftingInput.of(2, 2, Collections.nCopies(4, new ItemStack(Items.AMETHYST_SHARD))), new ItemStack(Items.AMETHYST_BLOCK));
        craft(h, CraftingInput.of(2, 2, Collections.nCopies(4, new ItemStack(Items.GLOWSTONE_DUST))), new ItemStack(Items.GLOWSTONE));
        h.succeed();
    }
}
