package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Personal, witnessed field notes. Shared encounter state and cache claims belong to SurveyVault. */
public final class DungeonProgress {
    static final String HOLD = "underworks/hold", RETURNED = "underworks/return_hold";
    static final String BEARING = "underworks/bearing", ENTERED = "underworks/entered";
    static final String SIGNAL = "underworks/signal", CONQUERED = "underworks/conquered";
    static final int ENTRY = 1, SOLVED = 2, CLEARED = 4;
    private DungeonProgress() {}

    private static boolean eligible(ServerPlayer player) {
        return player.isAlive() && !player.isCreative() && !player.isSpectator() && !(player instanceof FakePlayer);
    }

    /** Persistent site identity includes its dimension, even when two seals have the same coordinates. */
    static boolean remember(CompoundTag atlas, String dimension, BlockPos seal, int event) {
        String counter = switch (event) {
            case ENTRY -> "VaultsEntered";
            case SOLVED -> "MechanismsSolved";
            case CLEARED -> "VaultsConquered";
            default -> throw new IllegalArgumentException("Unknown dungeon observation " + event);
        };
        var sites = Copperline.child(Copperline.child(atlas, "DungeonSites"), dimension);
        String key = Long.toString(seal.asLong());
        int facts = sites.getInt(key);
        if ((facts & event) != 0) return false;
        sites.putInt(key, facts | event);
        atlas.putLong(counter, atlas.getLong(counter) + 1);
        return true;
    }

    /** Called only after travel has actually reached the team's claimed Hold. */
    static void arrived(ServerPlayer player) {
        if (eligible(player) && player.level().dimension() == DungeonContent.WORLD) Copperline.record(player, HOLD);
    }

    /** Called only after a Hearthstone has successfully returned its user. */
    static void returned(ServerPlayer player) {
        if (eligible(player) && player.level().dimension() == DungeonContent.WORLD) {
            arrived(player);
            Copperline.record(player, RETURNED);
        }
    }

    /** A compass bearing is useful navigation, but never claims that its predicted site was discovered. */
    static void bearing(ServerPlayer player) {
        if (eligible(player)) Copperline.record(player, BEARING);
    }

    public static void entered(ServerPlayer player, BlockPos seal, String title) {
        if (!eligible(player)) return;
        remember(ExplorationSkill.atlas(player), player.level().dimension().location().toString(), seal, ENTRY);
        // Surface survey structures already award their own arrival at the persisted structure center.
        // The dungeon generator has no such starts: an actual seal entry supplies its missing discovery.
        if (player.serverLevel().getChunkSource().getGenerator() instanceof DungeonGenerator)
            ExplorationSkill.discover(player, ExplorationSites.Type.DUNGEON, seal, title);
        Copperline.record(player, ENTERED);
    }

    public static void signal(ServerPlayer player, BlockPos seal) {
        if (!eligible(player)) return;
        boolean first = remember(ExplorationSkill.atlas(player), player.level().dimension().location().toString(), seal, SOLVED);
        Copperline.record(player, SIGNAL);
        if (first) Copperline.say(player, "Mechanism understood. Your field journal records the working signal.");
    }

    public static void conquered(ServerPlayer player, BlockPos seal, String title) {
        if (!eligible(player)) return;
        boolean first = remember(ExplorationSkill.atlas(player), player.level().dimension().location().toString(), seal, CLEARED);
        Copperline.record(player, CONQUERED);
        if (first) Copperline.say(player, title + " is conquered. Its guardians stay defeated; use the cache to claim its shared contents.");
    }

    static String summary(ServerPlayer player) {
        var atlas = ExplorationSkill.atlas(player);
        return " Vault notes: " + atlas.getLong("VaultsEntered") + " entered, "
            + atlas.getLong("MechanismsSolved") + " mechanisms understood, "
            + atlas.getLong("VaultsConquered") + " conquered.";
    }
}
