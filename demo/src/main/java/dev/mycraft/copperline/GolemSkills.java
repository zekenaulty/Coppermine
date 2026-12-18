package dev.mycraft.copperline;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.EnumMap;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.crafting.RecipeHolder;

/** A worker's own practice. It never modifies a player's skills or an equipped tool's experience. */
public final class GolemSkills {
    public enum Discipline {
        CRAFTING("Crafting"), MIXING("Mixing"), PRESSING("Pressing"), CUTTING("Cutting"),
        ASSEMBLY("Assembly"), WOODCUTTING("Woodcutting"), GARDENING("Gardening"),
        TOOLMAKING("Toolmaking"), SMELTING("Smelting"),
        SALVAGE("Salvage"), GUARDING("Guarding"), SCOUTING("Scouting"), MINING("Mining");

        private final String label;
        Discipline(String label) { this.label = label; }
        public String label() { return label; }
        public String id() { return name().toLowerCase(Locale.ROOT); }
        static Discipline read(String id, Discipline fallback) {
            for (var skill : values()) if (skill.id().equals(id)) return skill;
            return fallback;
        }
    }

    /** Increasing practice costs give diminishing returns; later levels give a smaller speed increase. */
    private static final long[] THRESHOLDS = {0, 30, 90, 220, 480, 960, 1800, 3200, 5400, 8800, 14000, 18000, 23000, 29000, 36000, 44000, 53000, 63000, 74000, 86000, 99000};
    public static final int MAX_LEVEL = THRESHOLDS.length - 1;
    private final EnumMap<Discipline, Long> experience = new EnumMap<>(Discipline.class);
    private final EnumMap<Discipline, Double> fractions = new EnumMap<>(Discipline.class);

    public long experience(Discipline skill) { return experience.getOrDefault(skill, 0L); }
    public int level(Discipline skill) { return levelFor(experience(skill)); }
    public static int levelFor(long experience) {
        int level = 0;
        while (level < MAX_LEVEL && experience >= THRESHOLDS[level + 1]) level++;
        return level;
    }
    public static long threshold(int level) { return THRESHOLDS[Math.clamp(level, 0, MAX_LEVEL)]; }
    public float speedBonus(Discipline skill) {
        int level = level(skill);
        float rate = CopperlineConfig.golemSkillSpeedPerLevel();
        float cap = CopperlineConfig.golemSkillMaxBonus();
        return Math.min(cap, Math.min(level, 10) * rate + Math.max(0, level - 10) * rate * .25f);
    }
    public boolean isEmpty() { return experience.isEmpty() && fractions.isEmpty(); }

    /** Called only after successful work. Fractional server rates accumulate deterministically across saves. */
    public boolean award(Discipline skill, long completedUnits) {
        if (skill == null || completedUnits <= 0) return false;
        double earned = completedUnits * CopperlineConfig.golemSkillXpRate() + fractions.getOrDefault(skill, 0.0);
        if (earned <= 0) return false;
        long whole = earned >= Long.MAX_VALUE ? Long.MAX_VALUE : (long) earned;
        double fraction = earned >= Long.MAX_VALUE ? 0 : earned - whole;
        if (fraction > 0) fractions.put(skill, fraction); else fractions.remove(skill);
        if (whole > 0) {
            long previous = experience(skill);
            experience.put(skill, previous > Long.MAX_VALUE - whole ? Long.MAX_VALUE : previous + whole);
        }
        return true;
    }

    public CompoundTag save() {
        var tag = new CompoundTag();
        for (var skill : Discipline.values()) {
            if (experience(skill) > 0) tag.putLong(skill.id(), experience(skill));
            double fraction = fractions.getOrDefault(skill, 0.0);
            if (fraction > 0) tag.putDouble(skill.id() + "_fraction", fraction);
        }
        return tag;
    }
    public void load(CompoundTag tag) {
        experience.clear(); fractions.clear();
        for (var skill : Discipline.values()) {
            long xp = Math.max(0, tag.getLong(skill.id()));
            if (xp > 0) experience.put(skill, xp);
            double fraction = tag.getDouble(skill.id() + "_fraction");
            if (Double.isFinite(fraction) && fraction > 0 && fraction < 1) fractions.put(skill, fraction);
        }
    }

    static Discipline forRecipe(RecipeHolder<?> holder) {
        if (holder == null) return Discipline.CRAFTING;
        var type = holder.value().getType();
        if (type == AllRecipeTypes.MIXING.getType()) return Discipline.MIXING;
        if (type == AllRecipeTypes.PRESSING.getType() || type == AllRecipeTypes.COMPACTING.getType()) return Discipline.PRESSING;
        if (type == AllRecipeTypes.CUTTING.getType()) return Discipline.CUTTING;
        var id = net.minecraft.core.registries.BuiltInRegistries.RECIPE_TYPE.getKey(type);
        if (holder.value() instanceof SequencedAssemblyRecipe || id != null && id.getNamespace().equals("create")
                && (id.getPath().equals("deploying") || id.getPath().equals("item_application"))) return Discipline.ASSEMBLY;
        return Discipline.CRAFTING;
    }
    static Discipline forProducer(WorkshopPlanner.Producer producer) {
        if (producer == null) return Discipline.CRAFTING;
        return switch (producer.kind()) {
            case STRIP -> Discipline.WOODCUTTING;
            case LAVA, SMELT -> Discipline.SMELTING;
            case ASSEMBLY -> Discipline.ASSEMBLY;
            case PROCESS -> forRecipe(producer.holder());
            default -> Discipline.CRAFTING;
        };
    }
    /** Assembly earns one unit per completed step, whether executed separately or as an Artisan batch. */
    static int workUnits(WorkshopPlanner.Producer producer) {
        return producer != null && producer.holder() != null && producer.holder().value() instanceof SequencedAssemblyRecipe assembly
                ? SequencedAssemblyHelper.totalSteps(assembly) : 1;
    }
}
