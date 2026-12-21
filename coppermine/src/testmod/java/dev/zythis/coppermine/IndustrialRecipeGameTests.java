package dev.zythis.coppermine;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.basin.BasinRecipe;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;

import static dev.zythis.coppermine.MillingGradeGameTests.count;
import static dev.zythis.coppermine.RenewableQuarryGameTests.put;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class IndustrialRecipeGameTests {
    private static Item part(String path) {
        return BuiltInRegistries.ITEM.getOptional(Copperline.id(path)).orElseThrow();
    }

    private static CraftingInput sample(CraftingRecipe recipe) {
        var cells = new ArrayList<ItemStack>();
        for (var ingredient : recipe.getIngredients())
            cells.add(ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0].copyWithCount(1));
        var body = recipe instanceof IntegrationPlan plan ? plan.shape() : recipe;
        if (body instanceof ShapedRecipe shape)
            return CraftingInput.of(shape.getWidth(), shape.getHeight(), cells);
        while (cells.size() < 9) cells.add(ItemStack.EMPTY);
        return CraftingInput.ofPositioned(3, 3, cells).input();
    }

    /** Check the chosen inputs against the rest of this pack, including other mods and Project Table plans. */
    private static void checkCraft(GameTestHelper h, String mode, Map<ResourceLocation, CraftingRecipe> changes,
                                   ResourceLocation id, CraftingRecipe recipe) {
        var level = h.getLevel();
        var manager = level.getRecipeManager();
        var input = sample(recipe);
        var name = mode + " " + id;
        h.assertTrue(recipe.matches(input, level) && ItemStack.matches(recipe.assemble(input, level.registryAccess()),
                recipe.getResultItem(level.registryAccess())), name + " did not produce its listed stack");
        var overlaps = new ArrayList<ResourceLocation>();
        for (var type : List.of(RecipeType.CRAFTING, IntegrationContent.PLANS.get()))
            for (var other : manager.getRecipesFor(type, input, level))
                if (!other.id().equals(id) && !changes.containsKey(other.id())) overlaps.add(other.id());
        changes.forEach((key, other) -> {
            if (!key.equals(id) && other.matches(input, level)) overlaps.add(key);
        });
        h.assertTrue(overlaps.isEmpty(), name + " inputs also make " + overlaps);
    }

    @GameTest(template = "test_room")
    public static void industrialOverlaysUseLiveSerializersTagsAndReceipts(GameTestHelper h) throws IOException {
        var level = h.getLevel();
        var resources = level.getServer().getResourceManager();
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (var mode : List.of("easy", "expert", "extreme")) {
            var changes = new HashMap<ResourceLocation, CraftingRecipe>();
            String folder = "industrial_profiles/" + mode;
            var files = resources.listResources(folder, file -> file.getNamespace().equals("coppermine")
                    && file.getPath().endsWith(".json"));
            for (var entry : files.entrySet()) {
                var path = entry.getKey().getPath();
                var id = ResourceLocation.parse(path.substring(folder.length() + 1, path.length() - 5).replaceFirst("/", ":"));
                var base = level.getRecipeManager().byKey(id).orElseThrow().value();
                try (var reader = entry.getValue().openAsReader()) {
                    var parsed = Recipe.CODEC.parse(ops, JsonParser.parseReader(reader)).getOrThrow();
                    h.assertTrue(parsed instanceof CraftingRecipe && parsed.getSerializer() == base.getSerializer()
                            && ItemStack.matches(parsed.getResultItem(level.registryAccess()), base.getResultItem(level.registryAccess())),
                            mode + " changed serializer, product or yield for " + id);
                    if (parsed instanceof IntegrationPlan plan) {
                        var original = (IntegrationPlan) base;
                        h.assertTrue(original.receipt().equals(plan.receipt()), mode + " changed the receipt for " + id);
                        if (!(mode.equals("easy") && id.equals(Copperline.id("integration/refinery_works"))))
                            h.assertTrue(plan.requires().equals(original.requires()), mode + " changed lessons for " + id);
                    }
                    changes.put(id, (CraftingRecipe) parsed);
                }
            }
            h.assertTrue(changes.size() >= (mode.equals("easy") ? 16 : 22), "Missing " + mode + " overlays");
            changes.forEach((id, recipe) -> checkCraft(h, mode, changes, id, recipe));
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void frameRegulatorAndBushingLinesUseOrdinaryMachines(GameTestHelper h) {
        for (String name : List.of("pressure_frame", "thermal_regulator", "frame_bank", "regulator_bank")) {
            var id = Copperline.id("industry/" + name);
            var recipe = (CraftingRecipe) h.getLevel().getRecipeManager().byKey(id).orElseThrow().value();
            checkCraft(h, "common", Map.of(), id, recipe);
        }
        OreAssayMachineGameTests.route(h, AllRecipeTypes.CUTTING, part("pressure_frame"),
                "coppermine:industry/mill_bushing", 200, new OreAssayMachineGameTests.Out(part("mill_bushing"), 8, 1));
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 250)
    public static void oneFiberSiftOfSandPaysForOneColdPressedSeal(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos, AllBlocks.BASIN.getDefaultState());
        var basin = (BasinBlockEntity) level.getBlockEntity(pos);
        var head = pos.above(2);
        level.setBlockAndUpdate(head, AllBlocks.MECHANICAL_PRESS.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        RollCrusherGameTests.motor(level, head.west(), Direction.EAST, 128);
        var recipe = level.getRecipeManager().byKey(Copperline.id("industry/ceramic_seal")).orElseThrow().value();
        var sift = (SiftingRecipe) level.getRecipeManager().byKey(Copperline.id("sifting/fiber_mesh_from_sand")).orElseThrow().value();
        IItemHandler in = basin.getInputInventory();
        IItemHandler out = basin.getOutputInventory();
        for (var stack : sift.roll(level.random)) put(h, in, stack, stack.getCount());
        h.assertTrue(BasinRecipe.match(basin, recipe), "unheated press refused the products of a Fiber sand sift");
        h.succeedWhen(() -> h.assertTrue(count(out).equals(Map.of(part("ceramic_seal"), 1)) && count(in).isEmpty(),
                "expected one seal, got " + count(out) + " with " + count(in) + " left"));
    }
}
