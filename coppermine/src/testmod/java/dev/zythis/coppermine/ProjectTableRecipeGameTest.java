package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class ProjectTableRecipeGameTest {
    @GameTest(template="test_room")
    public static void copperUnlocksAnEarlyMixedWoodWorkbench(GameTestHelper h) {
        var level = h.getLevel();
        var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "CabinetMaker"));
        var id = Copperline.id("project_table");
        var copper = new ItemStack(Items.COPPER_INGOT);
        var slots = new ArrayList<>(List.of(ItemStack.EMPTY, copper, ItemStack.EMPTY,
                new ItemStack(Items.BIRCH_PLANKS), new ItemStack(Items.CRAFTING_TABLE), new ItemStack(Items.OAK_PLANKS),
                ItemStack.EMPTY, new ItemStack(Items.BARREL), ItemStack.EMPTY));
        var input = CraftingInput.of(3, 3, slots);
        var found = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(found.isPresent() && found.get().id().equals(id), "The chart must produce the data-pack recipe.");
        var result = found.orElseThrow().value().assemble(input, level.registryAccess());
        h.assertTrue(result.is(ProjectTableContent.ITEM.get()) && result.getCount() == 1, "Expected one placeable Project Table.");
        h.assertTrue(ProjectTableContent.BLOCK.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_AXE), "Workbench axe tag missing.");
        h.assertTrue(!player.getRecipeBook().contains(id), "New test player already knows this recipe.");
        player.getInventory().setItem(0, copper.copy());
        CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), copper);
        h.assertTrue(player.getRecipeBook().contains(id), "Obtaining copper must unlock the vanilla recipe book entry.");
        h.assertTrue(!Copperline.has(player, "field/project_table"), "Recipe discovery alone must not complete the bench quest.");
        h.succeed();
    }
}
