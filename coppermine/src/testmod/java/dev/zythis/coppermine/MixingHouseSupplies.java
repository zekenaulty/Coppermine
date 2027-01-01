package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.equipment.sandPaper.SandPaperPolishingRecipe;
import com.simibubi.create.content.processing.recipe.StandardProcessingRecipe;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.phys.Vec3;

/** Profile-specific recipe replay, separate from elapsed machine time. The lot supplies brass and the rolls supply grit. */
final class MixingHouseSupplies {
    private final GameTestHelper h;

    MixingHouseSupplies(GameTestHelper h) { this.h = h; }

    private ItemStack craft(int width, Item expected, ItemStack... grid) {
        var level = h.getLevel();
        var input = CraftingInput.of(width, grid.length / width, List.of(grid));
        var match = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level);
        h.assertTrue(match.isPresent(), "missing " + expected + " recipe for " + input.items());
        var recipe = match.orElseThrow();
        var result = recipe.value().assemble(input, level.registryAccess());
        h.assertTrue(result.is(expected), recipe.id() + " gave " + result);
        return result;
    }

    private ItemStack four(String stock, Item product) {
        var part = new ItemStack(item("coppermine:" + stock));
        var made = craft(2, product, part, part, part, part);
        h.assertTrue(made.getCount() == 1, "changed four-to-one yield " + product);
        return made;
    }

    private ItemStack sheet(String metal, ItemStack ingot) {
        var id = net.minecraft.resources.ResourceLocation.parse("create:pressing/" + metal + "_ingot");
        var recipe = (StandardProcessingRecipe<?>) h.getLevel().getRecipeManager().byKey(id).orElseThrow().value();
        h.assertTrue(recipe.getIngredients().size() == 1 && recipe.getIngredients().getFirst().test(ingot),
            "wrong press charge " + ingot);
        var output = recipe.getRollableResults().getFirst();
        h.assertTrue(output.getChance() == 1 && output.getStack().getCount() == 1, "changed sheet yield");
        return output.getStack().copy();
    }

    // Replay the registered crafting patterns separately from the running machine.
    void firstMixer() {
        var alloy = AllItems.ANDESITE_ALLOY.asStack();
        var plate = sheet("iron", new ItemStack(Items.IRON_INGOT));
        var whisk = craft(3, item("create:whisk"), ItemStack.EMPTY, alloy, ItemStack.EMPTY,
            plate, alloy, plate, plate, plate, plate);
        var mixer = craft(1, AllBlocks.MECHANICAL_MIXER.asItem(), AllBlocks.COGWHEEL.asStack(),
            AllBlocks.ANDESITE_CASING.asStack(), whisk);
        h.assertTrue(whisk.getCount() == 1 && mixer.getCount() == 1, "changed first Mixer yield");
    }

    ItemStack hearth() {
        var copper = sheet("copper", new ItemStack(Items.COPPER_INGOT));
        var iron = new ItemStack(Items.IRON_INGOT);
        var glass = new ItemStack(Items.GLASS);
        var alloy = AllItems.ANDESITE_ALLOY.asStack();
        var stone = new ItemStack(Items.SMOOTH_STONE);
        var dust = four("luminous_grit", Items.GLOWSTONE_DUST);
        var core = craft(3, item("coppermine:glowstone_core"), copper, dust, copper, dust, glass, dust, copper, dust, copper);
        var cell = craft(3, item("coppermine:insulated_thermal_cell"),
            stone, copper, stone, copper, new ItemStack(Items.COPPER_BLOCK), copper, stone, alloy, stone);
        var profile = IndustrialProfile.active(h.getLevel().getServer());
        var furnace = new ItemStack(Items.FURNACE);
        var simple = profile == IndustrialProfile.EASY;
        var left = switch (profile) {
            case EASY -> new ItemStack(Items.COPPER_INGOT);
            case NORMAL -> copper;
            case EXPERT -> new ItemStack(item("coppermine:pressure_frame"));
            case EXTREME -> new ItemStack(item("coppermine:frame_bank"));
        };
        var right = switch (profile) {
            case EASY, NORMAL -> left;
            case EXPERT, EXTREME -> new ItemStack(item("coppermine:thermal_regulator"));
        };
        var receiver = SolarThermalContent.SOLAR_RECEIVER.get().asItem();
        var base = simple ? new ItemStack(Items.STONE) : stone;
        var socket = simple
            ? craft(3, receiver, ItemStack.EMPTY, glass, ItemStack.EMPTY, iron, furnace, ItemStack.EMPTY, base, left, base)
            : craft(3, receiver, iron, glass, iron, left, furnace, right, base, copper, base);
        var corner = simple ? ItemStack.EMPTY : alloy;
        var panels = craft(3, item("coppermine:solar_thermal_panel"),
            glass, glass, glass, left, AllItems.ZINC_INGOT.asStack(), right, corner, iron, corner);
        h.assertTrue(panels.getCount() == 3, "two panel crafts must cover one hearth");
        var p = panels.copyWithCount(1);
        return craft(3, SolarThermalContent.HEARTH.get().asItem(), p, core, p, p, socket, p, p, cell, p);
    }

    record Pair(List<ItemStack> goods, int surplusGrit) {}

    Pair nextPair(ItemStack brass, int grit, boolean fitting) {
        h.assertTrue(brass.is(AllItems.BRASS_INGOT.get()) && brass.getCount() == 3, "three delivered brass required");
        var level = h.getLevel();
        var sift = (SiftingRecipe) level.getRecipeManager().byKey(Copperline.id("sifting/fiber_mesh_from_sand"))
            .orElseThrow().value();
        int tubeCount = fitting ? 1 : 5;
        int rinses = 2 * (tubeCount + 2); // one quartz per tube and comparator
        int chips = 0;
        for (int rinse = 0; rinse < rinses; rinse++)
            for (var stack : sift.roll(level.random)) if (stack.is(item("coppermine:quartz_chips"))) chips += stack.getCount();
        h.assertTrue(chips == 2 * rinses, "expected two chips per paid rinse");
        var quartz = new ArrayList<ItemStack>();
        for (int i = 0; i < chips / 4; i++) quartz.add(four("quartz_chips", Items.QUARTZ));
        var dust = new ArrayList<ItemStack>();
        for (int i = 0; i < 8 * tubeCount + 6; i++) {
            h.assertTrue(grit >= 4, "insufficient delivered grit");
            grit -= 4;
            dust.add(four("redstone_grit", Items.REDSTONE));
        }
        var paper = craft(2, AllItems.SAND_PAPER.get(), new ItemStack(Items.PAPER), new ItemStack(Items.SAND));
        h.assertTrue(paper.getMaxDamage() >= 5, "need another sheet of sandpaper");
        var tubes = new ArrayList<ItemStack>();
        for (int i = 0; i < tubeCount; i++) {
            var grid = new ArrayList<ItemStack>();
            for (int j = 0; j < 8; j++) grid.add(dust.removeLast());
            grid.add(quartz.removeLast());
            var rose = craft(3, AllItems.ROSE_QUARTZ.get(), grid.toArray(ItemStack[]::new));
            var polished = SandPaperPolishingRecipe.applyPolish(level, Vec3.ZERO, rose, paper);
            tubes.add(craft(1, AllItems.ELECTRON_TUBE.get(), polished, sheet("iron", new ItemStack(Items.IRON_INGOT))));
        }
        var funnels = craft(1, AllBlocks.BRASS_FUNNEL.asItem(), tubes.removeLast(), brass.split(1),
            new ItemStack(Items.DRIED_KELP));
        var goods = new ArrayList<ItemStack>();
        var stone = new ItemStack(Items.STONE);
        for (int i = 0; i < 2; i++) {
            var torches = new ArrayList<ItemStack>();
            for (int j = 0; j < 3; j++)
                torches.add(craft(1, Items.REDSTONE_TORCH, dust.removeLast(), new ItemStack(Items.STICK)));
            var comparator = craft(3, Items.COMPARATOR, ItemStack.EMPTY, torches.get(0), ItemStack.EMPTY,
                torches.get(1), quartz.removeLast(), torches.get(2), stone, stone, stone);
            if (fitting) {
                goods.add(funnels.split(1));
                goods.add(sheet("brass", brass.split(1)));
                goods.add(comparator);
                continue;
            }
            var port = craft(3, PrecisionContent.FUNNEL_ITEM.get(), ItemStack.EMPTY, funnels.split(1), ItemStack.EMPTY,
                tubes.removeLast(), sheet("brass", brass.split(1)), tubes.removeLast(), ItemStack.EMPTY, comparator, ItemStack.EMPTY);
            h.assertTrue(port.getCount() == 1, "incorrect port yield");
            goods.add(port);
        }
        h.assertTrue(dust.isEmpty() && quartz.isEmpty() && tubes.isEmpty() && funnels.isEmpty() && brass.isEmpty(),
            "second pair did not balance");
        return new Pair(goods, grit);
    }
}
