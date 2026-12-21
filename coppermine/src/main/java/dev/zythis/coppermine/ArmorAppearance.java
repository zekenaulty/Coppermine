package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** A read-only projection of the same armor item, shared by its icon and articulated worn model. */
public final class ArmorAppearance {
    private static final State NONE = new State(-1, 0, 0, 0, false);
    private static final List<ResourceLocation> TEXTURES = java.util.stream.IntStream.range(0, 5)
        .mapToObj(tier -> ResourceLocation.fromNamespaceAndPath("coppermine", "textures/models/armor/clockwork_" + tier + ".png"))
        .toList();

    private ArmorAppearance() {}

    public record State(int tier, int laminate, int lining, int damper, boolean worn) {
        public List<String> parts() {
            if (tier < 0) return List.of();
            var parts = new ArrayList<String>(5);
            parts.add("base_" + tier);
            if (laminate > 0) parts.add("laminate_" + laminate);
            if (lining > 0) parts.add("lining_" + lining);
            if (damper > 0) parts.add("damper_" + damper);
            if (worn) parts.add("worn");
            return List.copyOf(parts);
        }
    }

    /** JEI and untouched creative stacks are safe to inspect: no identity or component is generated here. */
    public static State of(ItemStack stack) {
        if (stack == null || !(stack.getItem() instanceof EquipmentContent.Armor)) return NONE;
        return new State(EquipmentProgress.visualTier(stack),
            Math.clamp(EquipmentProgress.fitted(stack, "laminate"), 0, 3),
            Math.clamp(EquipmentProgress.fitted(stack, "lining"), 0, 3),
            Math.clamp(EquipmentProgress.fitted(stack, "damper"), 0, 3), EquipmentProgress.worn(stack));
    }

    public static int coreColor(ItemStack stack) {
        return 0xff000000 | EquipmentProgress.coreMaterial(stack).color();
    }

    public static ResourceLocation texture(ItemStack stack) {
        return TEXTURES.get(Math.clamp(of(stack).tier(), 0, 4));
    }
}
