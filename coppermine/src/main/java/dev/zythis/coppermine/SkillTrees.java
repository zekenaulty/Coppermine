package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Purchased player passives. Discipline practice remains authoritative; General perks spend vanilla XP. */
public final class SkillTrees {
    public static final long UNPAYABLE = Long.MAX_VALUE;
    private static final String STORAGE = "SkillTrees";
    private static final int FORMAT = 2;

    public enum Skill {
        MINING("mining", "Mining", "Mine natural stone and ore, sift in a stream, or complete mining commissions.", "Mining"),
        HARVEST("harvest", "Harvesting", "Harvest trees, ripe crops and wild plants, reel in successful fishing catches, or complete harvest commissions.", "Harvest"),
        BUILDING("building", "Building & Crafting", "Craft useful recipes, build structures and machines, and complete workshop commissions.", "Building"),
        EXPLORATION("exploration", "Exploration", "Chart different chunks and survey new sites. Each chunk earns 4 skill XP; each site earns 16.", "TravelAtlas"),
        COMBAT("combat", "Monster Fighting", "Land confirmed attacks against hostile monsters. Allied creatures and players grant no practice.", "Combat"),
        SWORDSMANSHIP("swordsmanship", "Swordsmanship", "Attack hostile monsters in melee with a sword or an Omni-Tool fitted with Clockwork Blade in your main hand.", "Swordsmanship"),
        MARKSMANSHIP("marksmanship", "Marksmanship", "Hit hostile monsters with bow/crossbow arrows or flintlock shots. The skill follows you between weapons.", "Marksmanship"),
        DEFENSE("defense", "Defense", "Take actual health damage from any source. Each point earns 2 Defense XP; fractions accumulate. Hostile hits always train; above Easy, non-hostile hazards share a refilling allowance. Equipped Clockwork armor learns alongside you.", "Defense"),
        GENERAL("general", "General", "Spend Minecraft experience points on permanent everyday perks. Each learned perk can be switched off and on.", "");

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
    public enum Unit { PERCENT, BLOCKS, HEALTH, ARMOR, TOUGHNESS, REWARDS, TOGGLE }
    public record Requirement(String nodeId, int rank) {}
    /** Acquisition is sent separately: a paid milestone can still await its material's introduction. */
    public record RewardMilestone(int rank, int tradeRank, String reward, String requirement, boolean unlocked) {}
    private static final int[] DISCOVERY_RANKS = {5, 15, 25, 40};
    private static final String[] MINING_REWARDS = {"2 Quartz Chips", "2 Luminous Grit", "2 Lapis Concentrate", "2 Tin Fines"};
    private static final String[] MINING_REQUIREMENTS = {"Obtain Quartz Chips", "Obtain Luminous Grit", "Obtain Lapis Concentrate", "Obtain Tin Ingot"};
    private static final String[] MINING_FACTS = {"assay/first_quartz_chips", "assay/first_luminous_grit", "assay/first_lapis_concentrate", "shop/discovered/coppermine/tin_ingot"};
    private static final String[] HARVEST_REWARDS = {"2 Bone Meal", "1 Flax Seed", "1 Honeycomb", "1 Moss Block"};
    private static final String[] HARVEST_REQUIREMENTS = {"Fieldwork or fishing", "Complete the village growing beds; fieldwork", "Overworld timber", "Overworld timber, fieldwork or fishing"};

    /** Wayfarer's existing movement value anchors four benefits with the same diminishing-return curve. */
    public enum ExplorationBenefit {
        MOVEMENT("Movement", 1, Unit.PERCENT),
        LANDING("Safe fall", 20, Unit.BLOCKS),
        SWIMMING("Swimming", 1.5, Unit.PERCENT),
        SURVEY("New-site vanilla XP", 6, Unit.PERCENT);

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
            if (id.equals(HeartProgress.STRENGTH)) return Math.min(safe, HeartProgress.MAX_TIER);
            return mastery() ? amount * safe / (safe + 20.0) : amount * Math.min(maxRank, safe);
        }
        /** The next purchase has no negative/overflowed price, even for a malformed or enormous saved rank. */
        public long nextCost(int rank) {
            if (rank < 0 || rank == Integer.MAX_VALUE || (!mastery() && rank >= maxRank)) return UNPAYABLE;
            if (id.equals(HeartProgress.STRENGTH) && rank >= HeartProgress.MAX_TIER) return UNPAYABLE;
            if (skill == Skill.GENERAL) return GeneralSkills.cost(this, rank);
            long next = (long)rank + 1;
            if (optionalDiscovery(this)) return 256L * next * next;
            if (!mastery()) return (tier == 0 ? 24L : 64L) * next;
            if (next > Long.MAX_VALUE / next) return UNPAYABLE;
            long squared = next * next;
            return squared > Long.MAX_VALUE / 128L ? UNPAYABLE : 128L * squared;
        }
        public String formattedValue(int rank) {
            if (unit == Unit.TOGGLE && skill != Skill.GENERAL) return rank > 0 ? "Learned" : "Not learned";
            return format(value(rank), unit);
        }
        public String formatValue(int rank) { return formattedValue(rank); }
        public String formatEffect(double value) { return format(value, unit); }
        public List<Benefit> benefits(int rank) {
            if (id.equals("exploration_trailcraft_mastery")) return List.of(
                new Benefit("Movement", value(rank), Unit.PERCENT), new Benefit("Swimming", 1.5 * value(rank), Unit.PERCENT));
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
    public static boolean optionalDiscovery(Node node) {
        return node != null && (node.id().equals("mining_discoveries") || node.id().equals("harvest_discoveries"));
    }
    public static boolean sideTalent(Node node) {
        return node != null && node.skill() != Skill.GENERAL && node.column() == 3;
    }
    /** Pure catalog helpers are safe in an unconnected client menu and include the whole forty-rank trade. */
    public static int tradeRank(long earned) {
        int rank = 1;
        while (rank < TradeRanks.START.length && earned >= TradeRanks.START[rank]) rank++;
        return rank;
    }
    public static int tradeMaxRank() { return TradeRanks.START.length; }
    public static int miningRank(long earned) { return tradeRank(earned); }
    public static int miningMaxRank() { return tradeMaxRank(); }
    public static List<RewardMilestone> rewardMilestones(Node node, int purchasedRank, long earned) {
        if (!optionalDiscovery(node)) return List.of();
        boolean mining = node.skill() == Skill.MINING;
        var rewards = mining ? MINING_REWARDS : HARVEST_REWARDS;
        var requirements = mining ? MINING_REQUIREMENTS : HARVEST_REQUIREMENTS;
        var result = new ArrayList<RewardMilestone>();
        for (int i = 0; i < DISCOVERY_RANKS.length; i++) result.add(new RewardMilestone(i + 1, DISCOVERY_RANKS[i],
            rewards[i], requirements[i], purchasedRank > i && tradeRank(earned) >= DISCOVERY_RANKS[i]));
        return List.copyOf(result);
    }
    /** Material eligibility alone; combine with rewardMilestones for paid rank and lifetime practice. */
    public static int discoveryMask(ServerPlayer player, Skill skill) {
        if (player == null) return 0;
        if (skill == Skill.HARVEST) return 0b1101 | (Copperline.has(player, "village/garden") ? 0b0010 : 0);
        if (skill != Skill.MINING) return 0;
        int mask = 0;
        for (int i = 0; i < MINING_FACTS.length; i++) if (Copperline.has(player, MINING_FACTS[i])) mask |= 1 << i;
        return mask;
    }
    /** Server reward pool excludes future milestones and unintroduced materials even if a save is malformed. */
    static int activeDiscoveries(ServerPlayer player, Skill skill) {
        String id = skill == Skill.MINING ? "mining_discoveries" : skill == Skill.HARVEST ? "harvest_discoveries" : "";
        var node = BY_ID.get(id);
        if (node == null || !eligible(player)) return 0;
        int mask = discoveryMask(player, skill), active = 0;
        for (var milestone : rewardMilestones(node, rank(player, node), earned(player, skill)))
            if (milestone.unlocked()) active |= mask & (1 << (milestone.rank() - 1));
        return active;
    }
    /** One additive roll, then one equally weighted eligible type. A closed pool consumes no randomness. */
    static int rollDiscovery(RandomSource random, int mask) {
        mask &= 0b1111;
        if (mask == 0 || random.nextInt(4) != 0) return -1;
        int selected = random.nextInt(Integer.bitCount(mask));
        for (int i = 0; i < 4; i++) if ((mask & (1 << i)) != 0 && selected-- == 0) return i;
        return -1;
    }

    private static List<Node> catalog() {
        var nodes = new ArrayList<Node>();
        branch(nodes, Skill.MINING,
            "mining_rhythm", "Quarry Rhythm", "Faster block breaking while using a pickaxe.", .05, Unit.PERCENT,
            "mining_prospector", "Prospector", "Adds percentage points to mineral-pocket chance during eligible mining or hand-sifting.", .02, Unit.PERCENT,
            "mining_deep_work", "Deep Work", "Adds percentage points to underwater mining speed; the ordinary underwater rate is 20%.", .10, Unit.PERCENT,
            "mining_rich_seams", "Rich Seams", "More materials from mineral pockets. Rare single-item draws, block drops and stream flecks stay fixed.", .10, Unit.PERCENT,
            "mining_mastery", "Quarry Mastery", "More materials from mineral pockets and mesh hand-sifting, including flecks. Rare single draws stay at one; smaller gains per rank.", .50, Unit.PERCENT);
        branch(nodes, Skill.HARVEST,
            "harvest_rhythm", "Woodland Rhythm", "Faster block breaking while using an axe.", .05, Unit.PERCENT,
            "harvest_gleaner", "Gleaner", "Adds percentage points to harvest-find chance on eligible harvests.", .02, Unit.PERCENT,
            "harvest_fieldwork", "Timbercraft", "More materials from timber harvest finds.", .20, Unit.PERCENT,
            "harvest_bounty", "Field Bounty", "More materials from crop, forage, shearing and fishing finds.", .20, Unit.PERCENT,
            "harvest_mastery", "Woodland Mastery", "More materials from timber, crop, forage, shearing and fishing finds, with smaller gains at every rank.", .40, Unit.PERCENT);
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
            HeartProgress.STRENGTH, "Heart Strength", "Each tier adds 1 HP to each of your 30 hearts. Buying a tier does not heal you.", 1.0, Unit.HEALTH);
        branch(nodes, Skill.SWORDSMANSHIP,
            "sword_edge", "Tempered Edge", "Additional melee damage against hostile monsters when attacking with a sword or bladed Omni-Tool in the main hand.", .03, Unit.PERCENT,
            "sword_guard", "Sword Guard", "Less damage from hostile monsters while holding a sword or bladed Omni-Tool in the main hand.", .03, Unit.PERCENT,
            "sword_precision", "Measured Strike", "Additional 90%-charged melee damage against hostile monsters with a sword or bladed Omni-Tool in the main hand.", .05, Unit.PERCENT,
            "sword_tempo", "Sword Tempo", "Additional attack speed while holding a sword or bladed Omni-Tool in the main hand.", .04, Unit.PERCENT,
            "sword_mastery", "Swordmaster's Reach", "Additional entity reach while holding a sword or bladed Omni-Tool in the main hand; smaller gains per rank.", .50, Unit.BLOCKS);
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
            "defense_upkeep", "Careful Maintenance", "Less durability wear on Clockwork armor and accessories. Combines with Service Lining; repairs use the active core metal.", .05, Unit.PERCENT,
            "defense_mastery", "Bulwark Mastery", "Additional toughness while wearing usable Clockwork armor, with smaller gains at every rank.", 2.0, Unit.TOUGHNESS);
        // Append only: the original forty purchase IDs, saved allocations and prices remain unchanged.
        mastery(nodes, Skill.MINING, "mining_prospecting_mastery", "Prospecting Mastery",
            "Adds percentage points to eligible mineral-pocket chance, including hand-sifting. Smaller gains at every rank.", "mining_rich_seams", .20, Unit.PERCENT);
        mastery(nodes, Skill.MINING, "mining_streamcraft_mastery", "Streamcraft Mastery",
            "More materials from paid personal mesh sifting, including guaranteed materials, pockets and stream flecks. Smaller gains at every rank.", "mining_deep_work", .20, Unit.PERCENT);
        mastery(nodes, Skill.HARVEST, "harvest_forester_mastery", "Forester's Mastery",
            "Adds percentage points to timber-find chance on eligible logs and mushroom caps. Smaller gains at every rank.", "harvest_fieldwork", .20, Unit.PERCENT);
        mastery(nodes, Skill.HARVEST, "harvest_fieldkeeper_mastery", "Fieldkeeper's Mastery",
            "Adds percentage points to crop, forage, shearing and fishing find chance. Smaller gains at every rank.", "harvest_bounty", .20, Unit.PERCENT);
        mastery(nodes, Skill.BUILDING, "building_workshop_mastery", "Workshop Mastery",
            "Adds percentage points to dividend chance when crafting or applying workshop upgrades. Placement dividends are unchanged. Smaller gains at every rank.", "building_reserve", .20, Unit.PERCENT);
        mastery(nodes, Skill.BUILDING, "building_scaffold_mastery", "Scaffold Mastery",
            "Additional block interaction reach while holding a placeable block in either hand. Smaller gains at every rank.", "building_reach", 1.0, Unit.BLOCKS);
        mastery(nodes, Skill.EXPLORATION, "exploration_cartography_mastery", "Cartographer's Mastery",
            "More vanilla XP from each previously undiscovered site. Skill practice is unchanged. Smaller gains at every rank.", "exploration_survey", .60, Unit.PERCENT);
        mastery(nodes, Skill.EXPLORATION, "exploration_trailcraft_mastery", "Trailcraft Mastery",
            "Improves movement and swimming together, with smaller gains at every rank.", "exploration_swimming", .10, Unit.PERCENT);
        mastery(nodes, Skill.COMBAT, "combat_finisher_mastery", "Finisher's Mastery",
            "Additional damage against hostile monsters at or below 35% health. Shares the existing total damage limit; smaller gains at every rank.", "combat_execution", .15, Unit.PERCENT);
        mastery(nodes, Skill.COMBAT, "combat_endurance_mastery", "Battle Endurance",
            "Less damage from hostile monsters, within the existing shared 50% reduction limit. Smaller gains at every rank.", "combat_recovery", .10, Unit.PERCENT);
        mastery(nodes, Skill.SWORDSMANSHIP, "sword_precision_mastery", "Precision Mastery",
            "Additional 90%-charged damage with a sword or bladed Omni-Tool against hostile monsters. Shares the total damage limit; smaller gains per rank.", "sword_precision", .15, Unit.PERCENT);
        mastery(nodes, Skill.SWORDSMANSHIP, "sword_tempo_mastery", "Tempo Mastery",
            "Additional attack speed while holding a sword or bladed Omni-Tool in the main hand. Smaller gains at every rank.", "sword_tempo", .12, Unit.PERCENT);
        side(nodes, Skill.MINING, "mining_discoveries", "Mineral Discoveries",
            "Optional new pocket specimens. Each successful pocket has one separate 25% chance to add a known, unlocked specimen. Four ranks open at Mining levels 5, 15, 25 and 40; first obtain each material. Never required for another mastery.",
            "mining_deep_work", "mining_rich_seams", 4, 1, Unit.REWARDS);
        side(nodes, Skill.HARVEST, "harvest_discoveries", "Harvest Discoveries",
            "Optional new harvest supplies. Each successful eligible find has one separate 25% chance to add an unlocked supply suited to that activity. Four ranks open at Harvesting levels 5, 15, 25 and 40. Never required for another mastery.",
            "harvest_fieldwork", "harvest_bounty", 4, 1, Unit.REWARDS);
        side(nodes, Skill.COMBAT, "combat_critical_instinct", "Critical Instinct",
            "Adds a chance for a fully charged melee attack against a hostile monster to become a normal 1.5x critical hit. Requires at least 90% charge; never stacks an extra critical on an existing one. Five ranks cap the chance at 10%.",
            "combat_execution", "combat_recovery", 5, .02, Unit.PERCENT);
        // Append only: General uses its own currency policy, leaving all fifty-five discipline IDs intact.
        general(nodes, "general_breath", "Long Breath", "25% longer underwater air supply per rank. Works with Respiration.",
            0, 0, 3, List.of(), .25, Unit.PERCENT);
        general(nodes, "general_water_breathing", "Water Breathing", "Breathe underwater indefinitely while this perk is enabled.",
            1, 0, 1, List.of(new Requirement("general_breath", 3)), 1, Unit.TOGGLE);
        general(nodes, "general_clear_water", "Clear Water", "See 35% farther through underwater fog per rank.",
            2, 0, 2, List.of(), .35, Unit.PERCENT);
        general(nodes, "general_conditioning", "Conditioning", "5% less hunger exhaustion from sprinting, sprint-jumping and swimming per rank.",
            0, 2, 3, List.of(), .05, Unit.PERCENT);
        general(nodes, "general_gentle_steps", "Gentle Steps", "Your jumps no longer trample farmland.",
            0, 1, 1, List.of(), 1, Unit.TOGGLE);
        general(nodes, "general_quick_meal", "Quick Meal", "Food takes 10% less time to eat per rank. Nutrition and saturation stay the same.",
            1, 2, 3, List.of(), .10, Unit.PERCENT);
        nodes.add(new Node(nodes.size(), HeartProgress.COUNT, Skill.COMBAT, "Extra Hearts",
            "Gain one whole heart per rank. Ranks 10 and 20 complete the second and third rows. Buying hearts does not heal you.",
            1, 2, 0, HeartProgress.EXTRA, 0, List.of(), 2, Unit.HEALTH));

        // Keep the original 62 purchase IDs stable. General row/column locate each perk within a branch.
        general(nodes, "general_step", "High Step", "Step up one block on foot. Sneak for precision. Does not add height to Spring Anklets.",
            1, 1, 1, List.of(), 1, Unit.TOGGLE);
        general(nodes, "general_ladder", "Ladder Grip", "Hold Jump to climb ladders 25% faster. Sneak for a normal climb.",
            2, 1, 1, List.of(), 1, Unit.TOGGLE);
        general(nodes, "general_mobile_meal", "Trail Meal", "Keep half your movement input while eating food. Does not affect drinks or weapons.",
            2, 2, 1, List.of(new Requirement("general_quick_meal", 1)), 1, Unit.TOGGLE);
        general(nodes, "general_gather", "Gather", "Use /coppermine gather for your own recent block drops within 2, 3 or 4 blocks. Turn off your belt magnet first.",
            0, 3, 3, List.of(), 1, Unit.BLOCKS);
        general(nodes, "general_familiar", "Familiar", "Limit Gather to items matching stacks in your inventory or equipped belt. Switch off to gather all eligible drops.",
            1, 3, 1, List.of(new Requirement("general_gather", 1)), 1, Unit.TOGGLE);
        general(nodes, "general_trail", "Trail", "Use /coppermine trail within five minutes for a bearing to your last throw point.",
            0, 4, 1, List.of(), 1, Unit.TOGGLE);
        general(nodes, "general_wayback", "Wayback", "Use /coppermine trail mark here, then /coppermine trail back for a bearing to your saved spot.",
            1, 4, 1, List.of(), 1, Unit.TOGGLE);

        technique(nodes, Skill.HARVEST, "harvest_replant", "Second Sowing",
            "Use /coppermine harvest replant on to replant mature crops with one real seed. Crouch to skip.", "harvest_gleaner");
        technique(nodes, Skill.EXPLORATION, "exploration_return", "Survey Bearing",
            "Use /coppermine survey back to find the last site you actually surveyed in this dimension.", "exploration_stride");
        technique(nodes, Skill.COMBAT, "combat_outnumbered", "Watch Your Flanks",
            "A hostile hit warns you if at least three visible attackers within eight blocks target you. Five seconds between warnings.", "combat_guard");
        technique(nodes, Skill.SWORDSMANSHIP, "sword_riposte", "Riposte",
            "Block a hostile melee hit. Strike that attacker with a 90%-charged sword or bladed Omni-Tool within 1.5 seconds for extra knockback.", "sword_guard");
        technique(nodes, Skill.DEFENSE, "defense_deflect", "Deflection",
            "A hostile blow blocked in the first half second saves your shield from wear.", "defense_bracing");
        add(nodes, "marksmanship_conservation", Skill.MARKSMANSHIP, "Cartridge Care",
            "Each paid physical cartridge fired has a 5% chance per rank to return to storage. One roll per round, even for a shotgun. Excludes arrows and solar charge.",
            1, 3, 5, 128, List.of(new Requirement("marksmanship_ballistics", 2)), .05, Unit.PERCENT);
        return List.copyOf(nodes);
    }

    private static void technique(List<Node> nodes, Skill skill, String id, String name, String description, String parent) {
        add(nodes, id, skill, name, description, 1, 3, 1, 128, List.of(new Requirement(parent, 2)), 1, Unit.TOGGLE);
    }

    private static void general(List<Node> nodes, String id, String name, String description,
                                int row, int column, int maxRank, List<Requirement> prerequisites,
                                double amount, Unit unit) {
        nodes.add(new Node(nodes.size(), id, Skill.GENERAL, name, description, prerequisites.isEmpty() ? 0 : 1,
            row, column, maxRank, 0, prerequisites, amount, unit));
    }

    private static void mastery(List<Node> nodes, Skill skill, String id, String name, String description,
                                String parent, double amount, Unit unit) {
        add(nodes, id, skill, name, description, 2, 1, 0, 1024, List.of(new Requirement(parent, 3)), amount, unit);
    }

    private static void side(List<Node> nodes, Skill skill, String id, String name, String description,
                             String parentA, String parentB, int ranks, double amount, Unit unit) {
        add(nodes, id, skill, name, description, 2, 3, ranks, 1024,
            List.of(new Requirement(parentA, 1), new Requirement(parentB, 1)), amount, unit);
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
        add(nodes, mastery, skill, nameE, descE, 2, 1, 0, skill == Skill.COMBAT ? 0 : 1024,
            skill == Skill.COMBAT ? List.of(new Requirement(HeartProgress.COUNT, HeartProgress.EXTRA))
                : List.of(new Requirement(advancedA, 1), new Requirement(advancedB, 1)), amountE, unitE);
    }

    private static void add(List<Node> nodes, String id, Skill skill, String name, String description,
                            int tier, int column, int maxRank, long earned, List<Requirement> prerequisites,
                            double amount, Unit unit) {
        nodes.add(new Node(nodes.size(), id, skill, name, description, tier, tier, column,
            maxRank, earned, prerequisites, amount, unit));
    }

    static CompoundTag allocation(ServerPlayer player, Skill skill) {
        return Copperline.child(Copperline.child(Copperline.data(player), STORAGE), skill.id());
    }
    static CompoundTag readAllocation(ServerPlayer player, Skill skill) {
        var data = Copperline.data(player).getCompound(STORAGE).getCompound(skill.id());
        if (skill == Skill.COMBAT) HeartProgress.migrate(data);
        return data;
    }
    public static long earned(ServerPlayer player, Skill skill) {
        if (skill == Skill.GENERAL) return 0;
        var ledger = Copperline.data(player).getCompound(skill.ledger());
        if (skill != Skill.EXPLORATION) return Math.max(0, ledger.getLong("Marks"));
        return saturatedAdd(saturatedMultiply(ledger.getLong("Charted"), 4), saturatedMultiply(ledger.getLong("Discoveries"), 16));
    }
    public static long spent(ServerPlayer player, Skill skill) { return Math.max(0, readAllocation(player, skill).getLong("Spent")); }
    public static long available(ServerPlayer player, Skill skill) {
        return skill == Skill.GENERAL ? MiningShop.points(player) : remaining(earned(player, skill), spent(player, skill));
    }
    public static int rank(ServerPlayer player, String nodeId) {
        var node = nodeId == null ? null : BY_ID.get(nodeId);
        return node == null ? 0 : rank(player, node);
    }
    public static int rank(ServerPlayer player, Node node) {
        int saved = Math.max(0, readAllocation(player, node.skill()).getCompound("Ranks").getInt(node.id()));
        if (node.id().equals(HeartProgress.STRENGTH)) return Math.min(saved, HeartProgress.MAX_TIER);
        return node.mastery() ? saved : Math.min(saved, node.maxRank());
    }
    public static double value(ServerPlayer player, String nodeId) {
        var node = nodeId == null ? null : BY_ID.get(nodeId);
        return node == null || node.skill() == Skill.GENERAL && !GeneralSkills.enabled(player, nodeId)
            ? 0 : node.value(rank(player, node));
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
        if (optionalDiscovery(node) && tradeRank(earned) < DISCOVERY_RANKS[rank])
            return "Requires " + node.skill().title() + " level " + DISCOVERY_RANKS[rank]
                + " (you are level " + tradeRank(earned) + ").";
        long cost = node.nextCost(rank);
        if (node.id().equals(HeartProgress.STRENGTH) && rank >= HeartProgress.MAX_TIER) return "Maximum health limit reached.";
        if (cost == UNPAYABLE) return "This rank exceeds the available XP storage range.";
        if (available < cost) return node.skill() == Skill.GENERAL
            ? "Requires " + cost + " Minecraft XP (you have " + available + ")."
            : "Requires " + cost + " available " + node.skill().title() + " XP (you have " + available + ").";
        return "";
    }
    public static String lockReason(ServerPlayer player, Node node) {
        String reason = lockReason(node, n -> rank(player, n), earned(player, node.skill()), available(player, node.skill()));
        if (!reason.isEmpty() || !HeartProgress.isHeart(node)) return reason;
        return HeartProgress.limit(player, node, rank(player, HeartProgress.COUNT), rank(player, HeartProgress.STRENGTH));
    }

    public record Result(boolean success, String message, long amount, int rank) {}
    private static boolean eligible(ServerPlayer player) {
        return player != null && !(player instanceof FakePlayer) && player.isAlive() && !player.isCreative() && !player.isSpectator();
    }
    public static Result purchase(ServerPlayer player, String nodeId) {
        var node = nodeId == null ? null : BY_ID.get(nodeId);
        if (node == null) return new Result(false, "Unknown passive.", 0, 0);
        if (!eligible(player)) return new Result(false, node.skill() == Skill.GENERAL
            ? "Learn General perks while alive in Survival or Adventure."
            : "Allocate skill XP while alive in Survival or Adventure.", 0, 0);
        String reason = lockReason(player, node);
        int before = rank(player, node);
        if (!reason.isEmpty()) return new Result(false, reason, 0, before);
        long cost = node.nextCost(before);
        if (node.skill() == Skill.GENERAL && !MiningShop.spendPoints(player, Math.toIntExact(cost), 0))
            return new Result(false, "Not enough spendable Minecraft XP.", 0, before);
        var data = allocation(player, node.skill());
        data.putInt("Format", FORMAT);
        data.putLong("Spent", saturatedAdd(spent(player, node.skill()), cost));
        Copperline.child(data, "Ranks").putInt(node.id(), before + 1);
        if (node.skill() == Skill.GENERAL) GeneralSkills.refresh(player); else PassiveSkillEffects.refresh(player);
        String currency = node.skill() == Skill.GENERAL ? "Minecraft" : node.skill().title();
        return new Result(true, node.name() + " rank " + (before + 1) + " learned for " + cost + " " + currency + " XP.", cost, before + 1);
    }
    /** Refunds the actual recorded expenditure rather than recomputing historical prices from the current catalog. */
    public static Result reset(ServerPlayer player, Skill skill) {
        if (skill == null || !eligible(player)) return new Result(false, "Reset a tree while alive in Survival or Adventure.", 0, 0);
        if (skill == Skill.GENERAL)
            return new Result(false, "General purchases are permanent. Switch individual perks off or on instead.", 0, 0);
        long refund = spent(player, skill);
        boolean hasRanks = !readAllocation(player, skill).getCompound("Ranks").isEmpty();
        if (refund == 0 && !hasRanks) return new Result(false, "This tree has no allocated ranks.", 0, 0);
        var data = allocation(player, skill);
        data.putInt("Format", FORMAT); data.putLong("Spent", 0); data.remove("Ranks");
        data.remove("Replant"); data.remove("SpecimenFocus");
        PassiveSkillEffects.refresh(player);
        return new Result(true, skill.title() + " reset. " + refund + " skill XP returned; lifetime practice is unchanged.", refund, 0);
    }
    public static String summary(ServerPlayer player, Skill skill) {
        if (skill == Skill.GENERAL) return "General · " + available(player, skill) + " Minecraft XP available · "
            + spent(player, skill) + " XP spent · permanent purchases";
        return skill.title() + " · " + earned(player, skill) + " lifetime skill XP · " + available(player, skill)
            + " available · " + spent(player, skill) + " allocated";
    }
    public static String format(double value, Unit unit) {
        if (unit == Unit.TOGGLE) return value > 0 ? "Enabled" : "Disabled";
        double amount = unit == Unit.PERCENT ? value * 100 : value;
        String text = String.format(Locale.ROOT, "%.2f", amount).replaceAll("0+$", "").replaceAll("\\.$", "");
        return "+" + text + switch (unit) {
            case PERCENT -> "%"; case BLOCKS -> " blocks"; case HEALTH -> " health";
            case ARMOR -> " armor"; case TOUGHNESS -> " toughness";
            case REWARDS -> amount == 1 ? " reward type" : " reward types";
            case TOGGLE -> "";
        };
    }
}
