package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** JEI can see the table viewer's knowledge, but only the terms of a shop offer.
 * Never infer personal credit from a team card, an ingredient or a shop reveal. */
public final class JeiGuidance {
    private JeiGuidance() {}

    public static MutableComponent text(String key, Object... args) {
        return Component.translatable("jei.coppermine.guide." + key, args);
    }

    /** A null mask means browsing outside a Project Table. Show requirements without judging the viewer. */
    public static List<IntegrationPlan.Mastery> steps(IntegrationPlan recipe, Integer known) {
        return known == null ? recipe.requires() : recipe.requires().stream().filter(m -> !m.in(known)).toList();
    }

    public static Component name(IntegrationPlan.Mastery lesson) {
        return switch (lesson) {
            case CRUSHER_GRIT, QUARRY_FINES -> lesson.description();
            default -> text("name." + lesson.getSerializedName());
        };
    }

    public static List<Component> instructions(List<IntegrationPlan.Mastery> steps, boolean atTable) {
        var lines = new ArrayList<Component>();
        for (var step : steps) {
            lines.add(text(atTable ? "locked" : "requires", name(step)).withStyle(ChatFormatting.GOLD));
            fact(lines, step.advancement);
        }
        if (!steps.isEmpty()) lines.add(text("retry").withStyle(ChatFormatting.GREEN));
        return lines;
    }

    private static void fact(List<Component> lines, String path) {
        String key = path.replace('/', '.');
        if (path.equals(HydraulicCommission.GEARED) || path.equals(HydraulicCommission.HEAVY)) {
            lines.add(text("do." + key, CompactWaterMillEntity.outputRpm(false)));
        } else {
            lines.add(text("do." + key));
        }
        // The sheet check has no visible advancement or matching quest. Give the actual work in place.
        if (!path.equals(WorksCredit.PRESSING)) {
            lines.add(text("route", Component.keybind("key.ftbquests.quests"), text("book." + key))
                    .withStyle(ChatFormatting.AQUA));
            // These cards are hidden behind earlier tasks. The task reveals the page, not the recipe.
            if (path.equals(HydraulicCommission.GEARED) || path.equals(HydraulicCommission.HEAVY) || path.equals(GearTrain.LESSON)) {
                lines.add(text("wheel_page").withStyle(ChatFormatting.YELLOW));
            } else if (path.equals(Copperline.RETURN_FREIGHT)) {
                lines.add(text("return_page").withStyle(ChatFormatting.YELLOW));
            }
        }
    }

    /** Mirror the alternatives and conjunctions from the same stock entry as Offer.denial. */
    public static List<Component> shelf(int index, IndustrialProfile profile) {
        var offer = MiningShop.STOCK.get(index);
        var terms = offer.prices().get(profile);
        var lines = new ArrayList<Component>();
        lines.add(Component.literal(offer.shelf().label + " · " + profile.id()));
        if (!terms.sold()) {
            lines.add(Component.translatableWithFallback("jei.coppermine.guide.factory", "Factory only on %s", profile.id()));
            lines.add(text("make"));
            return lines;
        }
        lines.add(Component.literal(terms.price() + " XP"));
        lines.add(Component.literal("/coppermine shop " + offer.shelf().commandName()));
        if (offer.unlock().isEmpty() && terms.units() == 0) {
            lines.add(Component.translatable("jei.coppermine.supply_shelf.open"));
            return lines;
        }
        lines.add(text("shop"));
        if (terms.units() > 0) lines.add(text("produce", terms.units(), profile.id()));
        boolean first = true;
        for (var alternative : offer.unlock()) {
            if (!first) lines.add(text("or").withStyle(ChatFormatting.GOLD));
            first = false;
            for (var condition : alternative) {
                String[] parts = condition.split(":", 2);
                switch (parts[0]) {
                    case "fact" -> {
                        if (parts[1].equals(MiningShop.stockFact(offer))) lines.add(text("stock"));
                        else fact(lines, parts[1]);
                    }
                    case "obtained" -> lines.add(text("obtain"));
                    default -> lines.add(text(parts[0], parts[1]));
                }
            }
        }
        return lines;
    }
}
