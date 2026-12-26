package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class FoundryRecipeGameTests {
    private static Item part(String path) {
        return BuiltInRegistries.ITEM.getOptional(Copperline.id(path)).orElseThrow();
    }

    private static CraftingInput grid(Item... parts) {
        return CraftingInput.of(3, parts.length / 3, Arrays.stream(parts).map(ItemStack::new).toList());
    }

    private static void ordinary(GameTestHelper h, CraftingInput input, ItemStack expected) {
        var level = h.getLevel();
        var recipes = level.getRecipeManager().getRecipesFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(recipes.size() == 1 && ItemStack.matches(expected,
                recipes.getFirst().value().assemble(input, level.registryAccess())), "Expected one recipe for " + expected);
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void supportsAndMoldUseOrdinaryStockButTheBedplateHasNoCraft(GameTestHelper h) {
        ordinary(h, grid(Items.IRON_BLOCK, AllBlocks.SHAFT.asItem(), Items.IRON_BLOCK),
                new ItemStack(FoundryContent.SUPPORT.get(), 2));
        ordinary(h, grid(Items.BRICK, Items.SAND, Items.BRICK, Items.SAND, AllItems.IRON_SHEET.get(),
                Items.SAND, Items.BRICK, Items.SAND, Items.BRICK), new ItemStack(FoundryContent.MOLD.get()));
        var level = h.getLevel();
        for (var type : List.of(RecipeType.CRAFTING, IntegrationContent.PLANS.get())) {
            for (var holder : level.getRecipeManager().getAllRecipesFor(type)) {
                h.assertTrue(!holder.value().getResultItem(level.registryAccess()).is(FoundryContent.BEDPLATE.get()),
                        "A craft bypassed the pour: " + holder.id());
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void onlyTheKilnLessonAndEmptyPartsAreNeededAtTheProjectTable(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var frame = part("pressure_frame");
        var shaft = AllBlocks.SHAFT.asItem();
        var liner = IntegrationContent.LINER.get();
        var input = grid(frame, part("thermal_regulator"), frame, shaft, part("casting_bench"), shaft,
                liner, AllBlocks.BASIN.asItem(), liner);
        h.assertTrue(h.getLevel().getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, h.getLevel()).isEmpty(),
                "Ordinary crafting bypassed kiln mastery");
        for (int i = 0; i < 9; i++) b.table.setItem(i, input.getItem(i).copy());
        var locked = b.open(b.p);
        b.normal(locked, b.p);
        h.assertTrue(locked.getCarried().isEmpty() && locked.missingMastery() == IntegrationPlan.Mastery.KILN.bit,
                "A new player needs exactly the kiln trial");
        for (int i = 0; i < 9; i++) b.slot(i, input.getItem(i));

        Copperline.record(b.p, Copperline.KILN);
        var menu = b.open(b.p);
        var basin = input.getItem(7).copy();
        basin.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.IRON_BLOCK))));
        b.table.setItem(7, basin.copy());
        b.normal(menu, b.p);
        h.assertTrue(menu.getCarried().isEmpty() && !Copperline.has(b.p, "integration/made_industrial_foundry"),
                "A loaded basin must block even a previously valid preview");
        b.slot(7, basin);
        b.table.setItem(7, input.getItem(7).copy());
        b.sync(menu);
        b.normal(menu, b.p);
        b.cursor(menu, FoundryContent.FOUNDRY.get().asItem(), 1);
        h.assertTrue(b.table.isEmpty() && Copperline.has(b.p, "integration/made_industrial_foundry"),
                "Nine ordinary parts and kiln mastery must make one controller and its receipt");
        h.succeed();
    }
}
