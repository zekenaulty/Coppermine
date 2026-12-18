package dev.mycraft.copperline;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import java.util.EnumMap;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.crafting.RecipeHolder;

/**
 * A worker's own practice. It never modifies a player's skills or an equipped tool's experience.
 *
 * <p>Practice also funds the player skill trees: each discipline feeds one tree ({@link #tree}), and the golem buys that
 * tree's nodes with its own XP under {@link GolemTalentPolicy}, using the player catalog's prices, caps and prerequisites.
 */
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
        /** The player skill tree this practice funds, or null. */
        public SkillTrees.Skill tree() { return GolemSkills.tree(this); }
        static Discipline read(String id, Discipline fallback) {
            for (var skill : values()) if (skill.id().equals(id)) return skill;
            return fallback;
        }
    }

    /** Increasing practice costs give diminishing returns; later levels give a smaller speed increase. */
    private static final long[] THRESHOLDS = {0, 30, 90, 220, 480, 960, 1800, 3200, 5400, 8800, 14000, 18000, 23000, 29000, 36000, 44000, 53000, 63000, 74000, 86000, 99000};
    public static final int MAX_LEVEL = THRESHOLDS.length - 1;
    /** The save key of bought tree nodes, beside the discipline keys. */
    static final String TALENTS = "talents";
    /**
     * The save key of reward ledgers (#259), beside the discipline keys: per trade, whether a find has turned up and the
     * current dry streak, as a player's own ledger keeps them. Inheritance does not merge them; an heir starts its own.
     */
    static final String LEDGERS = "ledgers";
    private final EnumMap<Discipline, Long> experience = new EnumMap<>(Discipline.class);
    private final EnumMap<Discipline, Double> fractions = new EnumMap<>(Discipline.class);
    private final EnumMap<SkillTrees.Skill, Long> spent = new EnumMap<>(SkillTrees.Skill.class);
    private final java.util.TreeMap<String, Integer> ranks = new java.util.TreeMap<>();
    private final java.util.TreeMap<String, Ledger> ledgers = new java.util.TreeMap<>();

    /** One trade's find state. A find resets the dry streak; the first find also lengthens later guarantees. */
    record Ledger(boolean found, int dry) {
        static final Ledger NEW = new Ledger(false, 0);
    }
    Ledger ledger(String trade) { return ledgers.getOrDefault(trade, Ledger.NEW); }
    /** Record a finished roll. Called only once its work, and any find, has been stored. */
    void record(String trade, Ledger ledger) {
        if (ledger == null || ledger.equals(Ledger.NEW)) ledgers.remove(trade);
        else ledgers.put(trade, new Ledger(ledger.found(), Math.max(0, ledger.dry())));
    }

    static SkillTrees.Skill tree(Discipline skill) {
        return switch (skill) {
            case MINING -> SkillTrees.Skill.MINING;
            case WOODCUTTING, GARDENING -> SkillTrees.Skill.HARVEST;
            case CRAFTING, MIXING, PRESSING, CUTTING, ASSEMBLY, SMELTING, TOOLMAKING -> SkillTrees.Skill.BUILDING;
            case GUARDING -> SkillTrees.Skill.COMBAT;
            case SCOUTING -> SkillTrees.Skill.EXPLORATION;
            case SALVAGE -> null;
        };
    }
    /** Lifetime practice in every discipline that funds {@code tree}. */
    public long earned(SkillTrees.Skill tree) {
        long total = 0;
        for (var skill : Discipline.values()) {
            if (tree(skill) != tree) continue;
            long xp = experience(skill);
            total = total > Long.MAX_VALUE - xp ? Long.MAX_VALUE : total + xp;
        }
        return total;
    }
    public long spent(SkillTrees.Skill tree) { return spent.getOrDefault(tree, 0L); }
    public long available(SkillTrees.Skill tree) { return SkillTrees.remaining(earned(tree), spent(tree)); }
    public int rank(SkillTrees.Node node) {
        if (node == null) return 0;
        int saved = Math.max(0, ranks.getOrDefault(node.id(), 0));
        return node.mastery() ? saved : Math.min(saved, node.maxRank());
    }
    /** The active value of a bought node, in the catalog's units (0.05 is five percent). */
    public double talent(String nodeId) {
        var node = SkillTrees.node(nodeId).orElse(null);
        return node == null || !GolemTalentPolicy.supported(node) ? 0 : node.value(rank(node));
    }
    void buy(SkillTrees.Node node, long cost) {
        var tree = node.skill();
        long before = spent(tree);
        spent.put(tree, before > Long.MAX_VALUE - cost ? Long.MAX_VALUE : before + cost);
        ranks.put(node.id(), rank(node) + 1);
    }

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
    public boolean isEmpty() { return experience.isEmpty() && fractions.isEmpty() && ledgers.isEmpty(); }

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
            GolemTalentPolicy.spend(this, tree(skill));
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
        if (!ranks.isEmpty()) {
            var talents = new CompoundTag();
            var paid = new CompoundTag();
            spent.forEach((tree, amount) -> { if (amount > 0) paid.putLong(tree.id(), amount); });
            var bought = new CompoundTag();
            ranks.forEach(bought::putInt);
            talents.put("Spent", paid);
            talents.put("Ranks", bought);
            tag.put(TALENTS, talents);
        }
        if (!ledgers.isEmpty()) {
            var books = new CompoundTag();
            ledgers.forEach((trade, ledger) -> {
                var book = new CompoundTag();
                if (ledger.found()) book.putBoolean("Found", true);
                if (ledger.dry() > 0) book.putInt("Dry", ledger.dry());
                books.put(trade, book);
            });
            tag.put(LEDGERS, books);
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
        spent.clear(); ranks.clear();
        var talents = tag.getCompound(TALENTS);
        for (var tree : SkillTrees.Skill.values()) {
            long amount = talents.getCompound("Spent").getLong(tree.id());
            if (amount > 0) spent.put(tree, amount);
        }
        var bought = talents.getCompound("Ranks");
        for (var id : bought.getAllKeys()) {
            var node = SkillTrees.node(id).orElse(null);
            if (node != null && GolemTalentPolicy.supported(node) && bought.getInt(id) > 0) ranks.put(id, bought.getInt(id));
        }
        ledgers.clear();
        var books = tag.getCompound(LEDGERS);
        for (var trade : books.getAllKeys()) {
            var book = books.getCompound(trade);
            record(trade, new Ledger(book.getBoolean("Found"), book.getInt("Dry")));
        }
        // Practice saved before trees existed, or merged from inherited golems, buys its nodes now.
        for (var tree : SkillTrees.Skill.values()) GolemTalentPolicy.spend(this, tree);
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
