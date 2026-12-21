package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DungeonProgressGameTests {
    @GameTest(template = "test_room")
    public static void vaultNotesSurviveReloadWithoutCrossingDimensionOrSiteBoundaries(GameTestHelper h) {
        var atlas = new CompoundTag();
        var seal = new BlockPos(-193, -31, 65);
        for (int event : new int[]{DungeonProgress.ENTRY, DungeonProgress.SOLVED, DungeonProgress.CLEARED}) {
            h.assertTrue(DungeonProgress.remember(atlas, "coppermine:dungeon", seal, event), "first event not recorded");
            h.assertTrue(!DungeonProgress.remember(atlas, "coppermine:dungeon", seal, event), "repeat event counted");
        }
        var saved = atlas.copy();
        h.assertTrue(!DungeonProgress.remember(saved, "coppermine:dungeon", seal, DungeonProgress.CLEARED),
            "reload forgot conquest");
        h.assertTrue(DungeonProgress.remember(saved, "coppermine:home_stone", seal, DungeonProgress.CLEARED),
            "identical coordinates in another dimension were mistaken for the same vault");
        h.assertTrue(DungeonProgress.remember(saved, "coppermine:dungeon", seal.above(16), DungeonProgress.ENTRY),
            "a different deck was mistaken for the same vault");
        h.assertTrue(saved.getLong("VaultsEntered") == 2 && saved.getLong("MechanismsSolved") == 1
            && saved.getLong("VaultsConquered") == 2, "independent observations changed unrelated counters");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void witnessedDungeonFactsKeepExistingSkillsAndDoNotDuplicateSurfaceSurveyRewards(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "VaultWitness"));
        var center = h.absolutePos(new BlockPos(3, 1, 3));
        var seal = center.offset(5, 1, 2);
        // The surface structure's persisted center already owns the discovery; entering its seal must not pay twice.
        ExplorationSkill.discover(player, ExplorationSites.Type.DUNGEON, center, "Test vault");
        int experience = player.totalExperience;
        for (int repeat = 0; repeat < 3; repeat++) {
            DungeonProgress.entered(player, seal, "Test vault");
            DungeonProgress.signal(player, seal);
            DungeonProgress.conquered(player, seal, "Test vault");
        }
        var atlas = ExplorationSkill.atlas(player);
        h.assertTrue(atlas.getLong("Discoveries") == 1 && atlas.getLong("VaultsEntered") == 1
            && atlas.getLong("MechanismsSolved") == 1 && atlas.getLong("VaultsConquered") == 1,
            "callbacks duplicated survey credit or encounter notes");
        h.assertTrue(player.totalExperience == experience && player.getInventory().isEmpty(),
            "a personal note minted experience or shared cache items");
        h.assertTrue(Copperline.has(player, DungeonProgress.ENTERED) && Copperline.has(player, DungeonProgress.SIGNAL)
            && Copperline.has(player, DungeonProgress.CONQUERED), "actual callbacks did not award witnessed quest facts");
        h.assertTrue(IntegrationPlan.Mastery.earned(player) == 0, "dungeon notes bypassed workshop mastery");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aBearingAndSpectatorInspectionDoNotConquerOrDiscoverAVault(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "VaultObserver"));
        var seal = h.absolutePos(new BlockPos(4, 1, 4));
        DungeonProgress.bearing(player);
        h.assertTrue(Copperline.has(player, DungeonProgress.BEARING)
            && !Copperline.has(player, DungeonProgress.ENTERED) && ExplorationSkill.atlas(player).getLong("Discoveries") == 0,
            "a predicted bearing was promoted into an actual discovery");
        player.setGameMode(GameType.SPECTATOR);
        DungeonProgress.entered(player, seal, "Unseen vault");
        DungeonProgress.signal(player, seal);
        DungeonProgress.conquered(player, seal, "Unseen vault");
        h.assertTrue(!Copperline.has(player, DungeonProgress.ENTERED) && !Copperline.has(player, DungeonProgress.SIGNAL)
            && !Copperline.has(player, DungeonProgress.CONQUERED)
            && ExplorationSkill.atlas(player).getLong("VaultsConquered") == 0,
            "spectator inspection earned survival progress");
        h.succeed();
    }
}
