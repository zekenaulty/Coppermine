package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Purchased player passives. Lifetime practice remains authoritative; allocations never lower an earned rank. */
public final class SkillTrees {
    public static final long UNPAYABLE = Long.MAX_VALUE;
    private static final String STORAGE = "SkillTrees";
    private static final int FORMAT = 1;

    public enum Skill {
        MINING("mining", "Mining", "Mine natural stone and ore, sift in a stream, or complete mining commissions.", "Mining"),
        HARVEST("harvest", "Harvesting", "Harvest trees, ripe crops and wild plants, or complete harvest commissions.", "Harvest"),
        BUILDING("building", "Building & Crafting", "Craft useful recipes, build structures and machines, and complete workshop commissions.", "Building"),
        EXPLORATION("exploration", "Exploration", "Chart different chunks and survey new sites. Each chunk earns 4 skill XP; each site earns 16.", "TravelAtlas"),
        COMBAT("combat", "Monster Fighting", "Land confirmed attacks against hostile monsters. Allied creatures and players grant no practice.", "Combat"),
        SWORDSMANSHIP("swordsmanship", "Swordsmanship", "Attack hostile monsters with a sword in the main hand. Ranged damage never trains a held sword.", "Swordsmanship"),
        MARKSMANSHIP("marksmanship", "Marksmanship", "Hit hostile monsters with bow/crossbow arrows or flintlock shots. The skill follows you between weapons.", "Marksmanship"),
        DEFENSE("defense", "Defense", "Take actual health damage from any source. Each point earns 2 Defense XP; fractions accumulate. Equipped Clockwork armor learns alongside you.", "Defense");

        private final String id, title, description, ledger;
        Skill(String id, String title, String description, String ledger) {
            this.id = id; this.title = title; this.description = description; this.ledger = ledger;
        }
        public String id() { return id; }
        public String title() { return title; }
        public String description() { return description; }
        public String ledger() { return ledger; }
        public static Optional<Skill> byId(String id) {
            if (id == null) return Optional.empty();
            for (var skill : values()) if (skill.id.equals(id)) return Optional.of(skill);
            return Optional.empty();
        }
    }

    /** Values use gameplay units: 0.05 is five percent, while 0.5 health is a quarter of a heart. */
    public enum Unit { PERCENT, BLOCKS, HEALTH, ARMOR, TOUGHNESS }
    public record Requirement(String nodeId, int rank) {}

    /** Wayfarer's existing movement value anchors four benefits with the same diminishing-return curve. */
    public enum ExplorationBenefit {
        MOVEMENT("Movement", 1, Unit.PERCENT),
        LANDING("Safe fall", 20, Unit.BLOCKS),
        SWIMMING("Swimming", 1.5, Unit.PERCENT),
        SURVEY("Survey XP", 6, Unit.PERCENT);

        private final String label;
        private final double factor;
        private final Unit unit;
        ExplorationBenefit(String label, double factor, Unit unit) { this.label = label; this.factor = factor; this.unit = unit; }
        public double apply(double mastery) { return factor * mastery; }
    }
    public record Benefit(String label, double value, Unit unit) {
        public String formatted() { return format(value, unit); }
    }

    /** Stable catalog indexes are the menu's bounded purchase button IDs. A maxRank of zero is repeatable. */
    public record Node(int index, String id, Skill skill, String name, String description, int tier,
                       int row, int column, int maxRank, long requiredEarned, List<Requirement> prerequisites,
                       double amount, Unit unit) {
        public Node { prerequisites = List.copyOf(prerequisites); }
        public boolean mastery() { return maxRank == 0; }
        public boolean repeatable() { return mastery(); }
        public double value(int rank) {
            int safe = Math.max(0, rank);
            return mastery() ? amount * safe / (safe + 20.0) : amount * Math.min(maxRank, safe);
        }
        /** The next purchase has no negative/overflowed price, even for a malformed or enormous saved rank. */
        public long nextCost(int rank) {
            if (rank < 0 || rank == Integer.MAX_VALUE || (!mastery() && rank >= maxRank)) return UNPAYABLE;
            long next = (long)rank + 1;
            if (!mastery()) return (tier == 0 ? 24L : 64L) * next;
            if (next > Long.MAX_VALUE / next) return UNPAYABLE;
            long squared = next * next;
            return squared > Long.MAX_VALUE / 128L ? UNPAYABLE : 128L * squared;
        }
        public String formattedValue(int rank) { return format(value(rank), unit); }
        public String formatValue(int rank) { return formattedValue(rank); }
        public String formatEffect(double value) { return format(value, unit); }
        public List<Benefit> benefits(int rank) {
            if (!id.equals("exploration_mastery")) return List.of(new Benefit("", value(rank), unit));
            return java.util.Arrays.stream(ExplorationBenefit.values())
                .map(effect -> new Benefit(effect.label, effect.apply(value(rank)), effect.unit)).toList();
        }
    }

    private static final List<Node> NODES = catalog();
    private static final Map<String, Node> BY_ID = NODES.stream().collect(Collectors.toUnmodifiableMap(Node::id, n -> n));
    private SkillTrees() {}

    public static void register(IEventBus bus) { SkillTreeMenu.register(bus); }
    public static List<Node> nodes() { return NODES; }
    public static List<Node> nodes(Skill skill) { return NODES.stream().filter(n -> n.skill() == skill).toList(); }
    public static Optional<Node> node(String id) { return Optional.ofNullable(id == null ? null : BY_ID.get(id)); }
    public static Node node(int index) { return NODES.get(index); }

    private static List<Node> catalog() {
        var nodes = new ArrayList<Node>();
        branch(nodes, Skill.MINING,
            "mining_rhythm", "Quarry Rhythm", "Faster block breaking while using a pickaxe.", .05, Unit.PERCENT,
            "mining_prospector", "Prospector", "Adds percentage points to mineral-pocket chance during eligible mining or hand-sifting.", .02, Unit.PERCENT,
            "mining_deep_work", "Deep Work", "Adds percentage points to underwater mining speed; the ordinary underwater rate is 20%.", .10, Unit.PERCENT,
            "mining_rich_seams", "Rich Seams", "More materials from mineral pockets. Ordinary block drops and stream flecks are unchanged.", .10, Unit.PERCENT,
            "mining_mastery", "Quarry Mastery", "More materials from mineral pockets and hand-sifting with a mesh, including stream flecks. Smaller gains at every rank.", .50, Unit.PERCENT);
        branch(nodes, Skill.HARVEST,
            "harvest_rhythm", "Woodland Rhythm", "Faster block breaking while using an axe.", .05, Unit.PERCENT,
            "harvest_gleaner", "Gleaner", "Adds percentage points to harvest-find chance on eligible harvests.", .02, Unit.PERCENT,
            "harvest_fieldwork", "Timbercraft", "More materials from timber harvest finds.", .20, Unit.PERCENT,
            "harvest_bounty", "Field Bounty", "More materials from crop, forage and shearing finds.", .20, Unit.PERCENT,
            "harvest_mastery", "Woodland Mastery", "More materials from timber, crop, forage and shearing finds, with smaller gains at every rank.", .40, Unit.PERCENT);
        branch(nodes, Skill.BUILDING,
            "building_craft", "Workshop Insight", "Adds percentage points to dividend chance when crafting or applying workshop upgrades.", .02, Unit.PERCENT,
            "building_place", "Builder's Eye", "Adds percentage points to dividend chance when placing eligible blocks or machines.", .02, Unit.PERCENT,
            "building_reserve", "Workshop Reserve", "More materials from crafting and workshop dividends.", .10, Unit.PERCENT,
            "building_reach", "Scaffolder", "Additional block interaction reach while holding a placeable block in either hand.", .20, Unit.BLOCKS,
            "building_mastery", "Architect's Mastery", "More materials from all building and crafting dividends, with smaller gains at every rank.", .30, Unit.PERCENT);
        branch(nodes, Skill.EXPLORATION,
            "exploration_stride", "Trail Stride", "Additional movement speed while on foot.", .02, Unit.PERCENT,
            "exploration_landing", "Sure Footing", "Additional safe falling distance before fall damage begins.", .40, Unit.BLOCKS,
            "exploration_swimming", "River Crossing", "Additional swimming speed.", .05, Unit.PERCENT,
            "exploration_survey", "Field Survey", "More vanilla XP when surveying a previously undiscovered site. Skill XP is unchanged.", .20, Unit.PERCENT,
            "exploration_mastery", "Wayfarer's Mastery", "Improves movement, safe falling distance, swimming and new-site XP together, with smaller gains at every rank.", .10, Unit.PERCENT);
        branch(nodes, Skill.COMBAT,
            "combat_slayer", "Monster Slayer", "Additional player damage against hostile monsters. Five ranks cap this early damage path.", .03, Unit.PERCENT,
            "combat_guard", "Battle Guard", "Less damage from hostile monsters. Native shields, armor and protections still apply.", .03, Unit.PERCENT,
            "combat_execution", "Finishing Blow", "Additional damage against hostile monsters at or below 35% health.", .05, Unit.PERCENT,
            "combat_recovery", "Second Wind", "Restore health after personally killing a hostile monster, at most once every five seconds.", .50, Unit.HEALTH,
            "combat_mastery", "Veteran's Mastery", "Additional maximum health, with smaller gains at every rank. Allocating ranks never heals you.", 4.0, Unit.HEALTH);
        branch(nodes, Skill.SWORDSMANSHIP,
            "sword_edge", "Tempered Edge", "Additional melee damage against hostile monsters when attacking with a sword in the main hand.", .03, Unit.PERCENT,
            "sword_guard", "Sword Guard", "Less damage from hostile monsters while holding a sword in the main hand.", .03, Unit.PERCENT,
            "sword_precision", "Measured Strike", "Additional charged melee damage against hostile monsters with a sword in the main hand; requires at least 90% attack charge.", .05, Unit.PERCENT,
            "sword_tempo", "Sword Tempo", "Additional attack speed while holding a sword in the main hand.", .04, Unit.PERCENT,
            "sword_mastery", "Swordmaster's Reach", "Additional entity reach while holding a sword in the main hand, with smaller gains at every rank. Block reach is unchanged.", .50, Unit.BLOCKS);
        branch(nodes, Skill.MARKSMANSHIP,
            "marksmanship_ballistics", "Ballistics", "Additional damage against hostile monsters from bow/crossbow arrows and flintlock shots.", .03, Unit.PERCENT,
            "marksmanship_skirmisher", "Skirmisher", "Additional movement speed while holding a bow, crossbow or flintlock in either hand.", .02, Unit.PERCENT,
            "marksmanship_longshot", "Longshot", "Additional hostile damage from bow/crossbow arrows and flintlock shots when impact is at least 12 blocks from the launch position.", .06, Unit.PERCENT,
            "marksmanship_opening", "Opening Shot", "Additional damage from bow/crossbow arrows and flintlock shots against hostile monsters at or above 90% health.", .06, Unit.PERCENT,
            "marksmanship_mastery", "Marksman's Mastery", "Further hostile damage from bow/crossbow arrows and flintlock shots, with smaller gains at every rank. Benefits are captured at launch.", .10, Unit.PERCENT);
        branch(nodes, Skill.DEFENSE,
            "defense_guard", "Steady Guard", "Less damage from hostile monsters. Adds to Battle Guard and Sword Guard, within their shared 50% limit.", .02, Unit.PERCENT,
            "defense_bracing", "Bracing", "Additional resistance to knockback. Works alongside armor and Impact Dampers.", .04, Unit.PERCENT,
            "defense_armor", "Plated Poise", "Additional armor while wearing at least one usable piece of Clockwork armor. Worn-out equipment does not activate this passive.", .50, Unit.ARMOR,
            "defense_upkeep", "Careful Maintenance", "Less durability wear on Clockwork armor and accessories. Combines with Service Lining; repairs still use copper.", .05, Unit.PERCENT,
            "defense_mastery", "Bulwark Mastery", "Additional toughness while wearing usable Clockwork armor, with smaller gains at every rank.", 2.0, Unit.TOUGHNESS);
        return List.copyOf(nodes);
    }

    private static void branch(List<Node> nodes, Skill skill,
                               String rootA, String nameA, String descA, double amountA, Unit unitA,
                               String rootB, String nameB, String descB, double amountB, Unit unitB,
                               String advancedA, String nameC, String descC, double amountC, Unit unitC,
                               String advancedB, String nameD, String descD, double amountD, Unit unitD,
                               String mastery, String nameE, String descE, double amountE, Unit unitE) {
        add(nodes, rootA, skill, nameA, descA, 0, 0, 5, 0, List.of(), amountA, unitA);
        add(nodes, rootB, skill, nameB, descB, 0, 2, 5, 0, List.of(), amountB, unitB);
        add(nodes, advancedA, skill, nameC, descC, 1, 0, 3, 128, List.of(new Requirement(rootA, 2)), amountC, unitC);
        add(nodes, advancedB, skill, nameD, descD, 1, 2, 3, 128, List.of(new Requirement(rootB, 2)), amountD, unitD);
        add(nodes, mastery, skill, nameE, descE, 2, 1, 0, 1024,
            List.of(new Requirement(advancedA, 1), new Requirement(advancedB, 1)), amountE, unitE);
    }

    private static void add(List<Node> nodes, String id, Skill skill, String name, String description,
                            int tier, int column, int maxRank, long earned, List<Requirement> prerequisites,
                            double amount, Unit unit) {
        nodes.add(new Node(nodes.size(), id, skill, name, description, tier, tier, column,
            maxRank, earned, prerequisites, amount, unit));
    }

    private static CompoundTag allocation(ServerPlayer player, Skill skill) {
        return Copperline.child(Copperline.child(Copperline.data(player), STORAGE), skill.id());
    }
    private static CompoundTag readAllocation(ServerPlayer player, Skill skill) {
        return Copperline.data(player).getCompound(STORAGE).getCompound(skill.id());
    }
    public static long earned(ServerPlayer player, Skill skill) {
        var ledger = Copperline.data(player).getCompound(skill.ledger());
        if (skill != Skill.EXPLORATION) return Math.max(0, ledger.getLong("Marks"));
        return saturatedAdd(saturatedMultiply(ledger.getLong("Charted"), 4), saturatedMultiply(ledger.getLong("Discoveries"), 16));
    }
    public static long spent(ServerPlayer player, Skill skill) { return Math.max(0, readAllocation(player, skill).getLong("Spent")); }
    public static long available(ServerPlayer player, Skill skill) { return remaining(earned(player, skill), spent(player, skill)); }
    public static int rank(ServerPlayer player, String nodeId) {
        var node = nodeId == null ? null : BY_ID.get(nodeId);
        return node == null ? 0 : rank(player, node);
    }
    public static int rank(ServerPlayer player, Node node) {
        int saved = Math.max(0, readAllocation(player, node.skill()).getCompound("Ranks").getInt(node.id()));
        return node.mastery() ? saved : Math.min(saved, node.maxRank());
    }
    public static double value(ServerPlayer player, String nodeId) {
        var node = nodeId == null ? null : BY_ID.get(nodeId);
        return node == null ? 0 : node.value(rank(player, node));
    }
    public static double explorationMastery(ServerPlayer player, ExplorationBenefit benefit) {
        return benefit.apply(value(player, "exploration_mastery"));
    }
    public static long remaining(long earned, long spent) { return Math.max(0, Math.max(0, earned) - Math.max(0, spent)); }
    private static long saturatedMultiply(long value, int factor) {
        if (value <= 0) return 0;
        return value > Long.MAX_VALUE / factor ? Long.MAX_VALUE : value * factor;
    }
    private static long saturatedAdd(long first, long second) { return first > Long.MAX_VALUE - second ? Long.MAX_VALUE : first + second; }

    /** Shared lock calculation gives the client the same precise prerequisite and price explanations as the server. */
    public static String lockReason(Node node, ToIntFunction<Node> ranks, long earned, long available) {
        int rank = ranks.applyAsInt(node);
        if (!node.mastery() && rank >= node.maxRank()) return "Maximum rank reached.";
        if (earned < node.requiredEarned())
            return "Requires " + node.requiredEarned() + " lifetime " + node.skill().title() + " XP (you have " + earned + ").";
        var missing = new ArrayList<String>();
        for (var requirement : node.prerequisites()) {
            var parent = BY_ID.get(requirement.nodeId());
            int current = ranks.applyAsInt(parent);
            if (current < requirement.rank()) missing.add(parent.name() + " rank " + requirement.rank() + " (you have " + current + ")");
        }
        if (!missing.isEmpty()) return "Requires " + String.join(" and ", missing) + ".";
        long cost = node.nextCost(rank);
        if (cost == UNPAYABLE) return "This rank exceeds the available XP storage range.";
        if (available < cost) return "Requires " + cost + " available " + node.skill().title() + " XP (you have " + available + ").";
        return "";
    }
    public static String lockReason(ServerPlayer player, Node node) {
        return lockReason(node, n -> rank(player, n), earned(player, node.skill()), available(player, node.skill()));
    }

    public record Result(boolean success, String message, long amount, int rank) {}
    private static boolean eligible(ServerPlayer player) {
        return player != null && !(player instanceof FakePlayer) && player.isAlive() && !player.isCreative() && !player.isSpectator();
    }
    public static Result purchase(ServerPlayer player, String nodeId) {
        var node = nodeId == null ? null : BY_ID.get(nodeId);
        if (node == null) return new Result(false, "Unknown passive.", 0, 0);
        if (!eligible(player)) return new Result(false, "Allocate skill XP while alive in Survival or Adventure.", 0, 0);
        String reason = lockReason(player, node);
        int before = rank(player, node);
        if (!reason.isEmpty()) return new Result(false, reason, 0, before);
        long cost = node.nextCost(before);
        var data = allocation(player, node.skill());
        data.putInt("Format", FORMAT);
        data.putLong("Spent", spent(player, node.skill()) + cost);
        Copperline.child(data, "Ranks").putInt(node.id(), before + 1);
        PassiveSkillEffects.refresh(player);
        return new Result(true, node.name() + " rank " + (before + 1) + " learned for " + cost + " " + node.skill().title() + " XP.", cost, before + 1);
    }
    /** Refunds the actual recorded expenditure rather than recomputing historical prices from the current catalog. */
    public static Result reset(ServerPlayer player, Skill skill) {
        if (skill == null || !eligible(player)) return new Result(false, "Reset a tree while alive in Survival or Adventure.", 0, 0);
        long refund = spent(player, skill);
        boolean hasRanks = !readAllocation(player, skill).getCompound("Ranks").isEmpty();
        if (refund == 0 && !hasRanks) return new Result(false, "This tree has no allocated ranks.", 0, 0);
        var data = allocation(player, skill);
        data.putInt("Format", FORMAT); data.putLong("Spent", 0); data.remove("Ranks");
        PassiveSkillEffects.refresh(player);
        return new Result(true, skill.title() + " reset. " + refund + " skill XP returned; lifetime practice is unchanged.", refund, 0);
    }
    public static String summary(ServerPlayer player, Skill skill) {
        return skill.title() + " · " + earned(player, skill) + " lifetime skill XP · " + available(player, skill)
            + " available · " + spent(player, skill) + " allocated";
    }
    public static String format(double value, Unit unit) {
        double amount = unit == Unit.PERCENT ? value * 100 : value;
        String text = String.format(Locale.ROOT, "%.2f", amount).replaceAll("0+$", "").replaceAll("\\.$", "");
        return "+" + text + switch (unit) {
            case PERCENT -> "%"; case BLOCKS -> " blocks"; case HEALTH -> " health";
            case ARMOR -> " armor"; case TOUGHNESS -> " toughness";
        };
    }
}
