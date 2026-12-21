package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class LeatherGameTests {
    private static CraftingInput grid(Item... items) {
        var slots = new ArrayList<ItemStack>();
        for (Item item : items) slots.add(new ItemStack(item));
        while (slots.size() < 9) slots.add(ItemStack.EMPTY);
        return CraftingInput.of(3, 3, slots);
    }

    private static void prepares(GameTestHelper h, String recipe, CraftingInput input) {
        var level = h.getLevel();
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(match.isPresent() && match.get().id().equals(Copperline.id(recipe)), "Missing preparation recipe " + recipe);
        var out = match.orElseThrow().value().assemble(input, level.registryAccess());
        h.assertTrue(out.is(ExpeditionContent.UNCURED_LEATHER.get()) && out.getCount() == 1, "Expected exactly one uncured leather");
    }

    private static void rejects(GameTestHelper h, CraftingInput input) {
        var level = h.getLevel();
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(match.isEmpty() || !match.get().value().assemble(input, level.registryAccess())
                .is(ExpeditionContent.UNCURED_LEATHER.get()), "Incomplete preparation yielded uncured leather");
    }

    @GameTest(template="test_room")
    public static void bothLeatherPreparationsUseRealRecipes(GameTestHelper h) {
        var flax = ExpeditionContent.FIBRE.get();
        prepares(h, "uncured_leather_from_flax", grid(flax, flax, flax, flax, Items.DRIED_KELP));
        prepares(h, "uncured_leather_from_flesh", grid(Items.ROTTEN_FLESH, Items.ROTTEN_FLESH, Items.ROTTEN_FLESH, Items.ROTTEN_FLESH));
        rejects(h, grid(flax, flax, flax, flax));
        rejects(h, grid(flax, flax, flax, Items.DRIED_KELP));
        rejects(h, grid(flax, flax, flax, flax, Items.KELP));
        rejects(h, grid(Items.ROTTEN_FLESH, Items.ROTTEN_FLESH, Items.ROTTEN_FLESH));
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=520)
    public static void furnaceCuresTwoLeatherForABelt(GameTestHelper h) {
        var level = h.getLevel();
        var raw = new ItemStack(ExpeditionContent.UNCURED_LEATHER.get(), 2);
        var input = new SingleRecipeInput(raw);
        var match = level.getRecipeManager().getRecipeFor(RecipeType.SMELTING, input, level).orElseThrow();
        h.assertTrue(match.id().equals(Copperline.id("smelting/cured_leather")), "Missing ordinary furnace recipe");
        var out = match.value().assemble(input, level.registryAccess());
        h.assertTrue(out.is(Items.LEATHER) && out.getCount() == 1, "Curing must produce one vanilla leather per input");
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos, Blocks.FURNACE.defaultBlockState());
        var furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(pos);
        furnace.setItem(0, raw);
        furnace.setItem(1, new ItemStack(Items.COAL));
        h.runAtTickTime(20, () -> h.assertTrue(furnace.getItem(2).isEmpty(), "Curing bypassed cooking time"));
        h.runAtTickTime(450, () -> {
            h.assertTrue(furnace.getItem(0).isEmpty() && furnace.getItem(2).is(Items.LEATHER)
                    && furnace.getItem(2).getCount() == 2, "Two uncured sheets did not produce exactly two leather");
            var beltInput = CraftingInput.of(3, 3, List.of(
                new ItemStack(Items.LEATHER), new ItemStack(Items.STRING), new ItemStack(Items.LEATHER),
                new ItemStack(Items.COPPER_INGOT), ItemStack.EMPTY, new ItemStack(Items.COPPER_INGOT),
                ItemStack.EMPTY, new ItemStack(Items.COPPER_INGOT), ItemStack.EMPTY));
            var belt = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, beltInput, level).orElseThrow();
            h.assertTrue(belt.id().equals(Copperline.id("work_belt")), "Cured vanilla leather cannot make the Work Belt");
            h.succeed();
        });
    }
}
