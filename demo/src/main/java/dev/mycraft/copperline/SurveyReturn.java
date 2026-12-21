package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

/** Reads the player's own survey ledger. Never locate a structure or load a target chunk. */
final class SurveyReturn {
    private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
    private SurveyReturn() {}

    static String bearing(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        int octant = Math.floorMod((int)Math.round(Math.atan2(dx, -dz) * 4 / Math.PI), 8);
        long distance = Math.round(Math.hypot(dx, dz));
        String direction = distance == 0 ? "Here" : COMPASS[octant] + " · " + distance + (distance == 1 ? " block" : " blocks");
        return direction + " · " + (dy == 0 ? "same height" : Math.abs(dy) + (dy > 0 ? " up" : " down"));
    }

    static int back(ServerPlayer player) {
        if (!PassiveSkillEffects.eligible(player) || SkillTrees.rank(player, "exploration_return") == 0) {
            Copperline.say(player, "Learn the Exploration return bearing talent first.");
            return 0;
        }
        var atlas = ExplorationSkill.atlas(player);
        var dimension = player.level().dimension().location().toString();
        var visits = atlas.getCompound("LastSurvey");
        long center = visits.getLong(dimension);
        if (!visits.contains(dimension, Tag.TAG_LONG)
            || !atlas.getCompound("Landmarks").getCompound(dimension).contains(Long.toString(center), Tag.TAG_STRING)) {
            Copperline.say(player, "Visit a survey site in this dimension first. Revisiting a known site works too.");
            return 0;
        }
        Copperline.say(player, "Last survey · " + bearing(player.blockPosition(), BlockPos.of(center)));
        return 1;
    }
}
