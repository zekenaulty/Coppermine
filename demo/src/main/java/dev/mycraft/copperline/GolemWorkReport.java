package dev.mycraft.copperline;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

final class GolemWorkReport {
    private GolemWorkReport() {}

    static String ingredient(Ingredient ingredient) {
        var options = ingredient.getItems();
        if (options.length == 0) return "ingredient with no matching items";
        String first = options[0].getHoverName().getString();
        return options.length == 1 ? first : first + " or equivalent";
    }

    static String items(List<Ingredient> missing) {
        var quantities = new LinkedHashMap<String, Integer>();
        for (var ingredient : missing) quantities.merge(ingredient(ingredient), 1, Integer::sum);
        return quantities.entrySet().stream()
                .map(entry -> entry.getValue() + " × " + entry.getKey())
                .collect(Collectors.joining(", "));
    }

    static String fluid(SizedFluidIngredient need) {
        var options = need.getFluids();
        return options.length == 0 ? "recipe fluid" : options[0].getHoverName().getString();
    }

    static String duration(long ticks) {
        return seconds(Math.ceilDiv(Math.max(0, ticks), 20));
    }

    static String elapsed(long ticks) {
        return seconds(Math.max(0, ticks) / 20);
    }

    private static String seconds(long seconds) {
        return seconds < 60 ? seconds + "s" : seconds / 60 + "m " + seconds % 60 + "s";
    }
}
