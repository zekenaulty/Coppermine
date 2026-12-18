package dev.mycraft.copperline;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Which player skill-tree nodes a golem can use, and the fixed order it buys them in. Kept apart from the node catalog
 * ({@link SkillTrees}) so the policy can change without touching prices, caps or prerequisites.
 *
 * <p>A node is listed only when golem work has an authoritative path for its effect. Every other node is unavailable
 * to golems and never bought. Companion Cobbleforge strokes roll mineral pockets, Gardener Golem pot harvests roll
 * harvest finds and golem crafts roll bench dividends (#259), so their chance, yield and discovery nodes are listed.
 *
 * <p>Spending rule: in priority order, buy one rank of the first node the golem can buy now (cap, lifetime-XP gate,
 * prerequisites and price all pass); repeat until none can be bought. Unspent XP stays for later.
 */
final class GolemTalentPolicy {
    private static final Map<SkillTrees.Skill, List<String>> ORDER = new EnumMap<>(Map.of(
        SkillTrees.Skill.MINING, List.of("mining_rhythm", "mining_prospector", "mining_rich_seams", "mining_prospecting_mastery"),
        SkillTrees.Skill.HARVEST, List.of("harvest_rhythm", "harvest_gleaner", "harvest_bounty", "harvest_fieldwork",
            "harvest_discoveries", "harvest_mastery", "harvest_fieldkeeper_mastery", "harvest_forester_mastery"),
        SkillTrees.Skill.BUILDING, List.of("building_craft", "building_reserve", "building_workshop_mastery"),
        SkillTrees.Skill.COMBAT, List.of("combat_guard", "combat_slayer", "combat_execution"),
        SkillTrees.Skill.EXPLORATION, List.of("exploration_stride")));

    private GolemTalentPolicy() {}

    /** The nodes this tree's golems use, in purchase order. */
    static List<SkillTrees.Node> order(SkillTrees.Skill tree) {
        if (tree == null) return List.of();
        return ORDER.getOrDefault(tree, List.of()).stream().map(id -> SkillTrees.node(id).orElseThrow()).toList();
    }

    static boolean supported(SkillTrees.Node node) {
        return node != null && ORDER.getOrDefault(node.skill(), List.of()).contains(node.id());
    }

    /** Why {@code node} cannot be bought now, or empty when the policy would buy it. */
    static String reason(GolemSkills skills, SkillTrees.Node node) {
        if (!supported(node)) return "Not available to golems.";
        return SkillTrees.lockReason(node, skills::rank, skills.earned(node.skill()), skills.available(node.skill()));
    }

    /** The node the policy buys next in {@code tree}, or null when nothing is left to buy. */
    static SkillTrees.Node next(GolemSkills skills, SkillTrees.Skill tree) {
        for (var node : order(tree)) {
            int rank = skills.rank(node);
            if (node.mastery() || rank < node.maxRank()) return node;
        }
        return null;
    }

    /** Tree lines for a golem's detail view: practice, bought nodes with their active bonus, and what it buys next. */
    static List<String> describe(GolemSkills skills) {
        var lines = new java.util.ArrayList<String>();
        for (var tree : SkillTrees.Skill.values()) {
            var nodes = order(tree);
            long earned = skills.earned(tree);
            if (nodes.isEmpty() || earned == 0) continue;
            lines.add(tree.title() + " tree · " + earned + " XP earned · " + skills.available(tree) + " available · "
                    + skills.spent(tree) + " spent");
            for (var node : nodes) {
                int rank = skills.rank(node);
                if (rank > 0) lines.add("  " + node.name() + " " + rank + "/" + node.maxRank() + " · " + node.formattedValue(rank));
            }
            var next = next(skills, tree);
            if (next == null) lines.add("  Auto-buy: every golem node bought");
            else {
                String why = reason(skills, next);
                lines.add("  Auto-buy next: " + next.name() + " rank " + (skills.rank(next) + 1)
                        + (why.isEmpty() ? "" : " · " + why));
            }
        }
        if (!lines.isEmpty()) lines.add("Nodes without a golem use (placement, reach, underwater, fishing) are player-only.");
        return lines;
    }

    /** Buy what the golem can afford. Returns the number of ranks bought. */
    static int spend(GolemSkills skills, SkillTrees.Skill tree) {
        int bought = 0;
        boolean progress = true;
        while (progress && bought < 1024) {
            progress = false;
            for (var node : order(tree)) {
                if (!reason(skills, node).isEmpty()) continue;
                skills.buy(node, node.nextCost(skills.rank(node)));
                bought++;
                progress = true;
                break;
            }
        }
        return bought;
    }
}
