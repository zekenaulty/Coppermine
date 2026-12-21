package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class OfflineHomeRespawnGameTests {
    private static OfflineHomeRespawns reload(OfflineHomeRespawns data, GameTestHelper h) {
        var registries = h.getLevel().registryAccess();
        return OfflineHomeRespawns.load(data.save(new CompoundTag(), registries), registries);
    }

    @GameTest(template = "test_room", batch = "offline_home_party")
    public static void offlinePartyBedFollowsMoveAndRevertAcrossLogin(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var server = level.getServer();
        var leader = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "HomeLead"));
        var mate = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "HomeMate"));
        CommissionRewardGameTests.login(leader);
        CommissionRewardGameTests.login(mate);
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        var party = teams.createParty(leader, "Home-" + leader.getUUID().toString().substring(0,8));
        party.join(mate);
        var owner = party.getId();
        var home = h.absolutePos(new BlockPos(3, 2, 3));
        var target = home.above(12);
        HubContent.Registry.of(server).register(owner, HubContent.Home.WILDS, home);
        mate.setRespawnPosition(level.dimension(), home.east(), 44, false, false);
        leader.setRespawnPosition(level.dimension(), home, 33, true, false);
        teams.playerLoggedOut(mate);
        // Fixture players are absent from the server's online list even after FTB login.
        try {
            var result = HomeRelocation.move(level, owner, home, home, home.east(), target, null);
            h.assertTrue(result.isEmpty(), "move refused: " + result);
            h.assertTrue(home.east().equals(mate.getRespawnPosition()), "offline player was edited directly");
            var saved = reload(OfflineHomeRespawns.of(server), h);
            saved.apply(mate, owner);
            h.assertTrue(target.east().equals(mate.getRespawnPosition()) && !mate.isRespawnForced()
                    && mate.getRespawnAngle() == 44, "saved party bed did not follow its block");
            mate.setRespawnPosition(level.dimension(), home.east(), 44, false, false);
            saved.apply(mate, owner);
            h.assertTrue(home.east().equals(mate.getRespawnPosition()), "consumed shift was repeated");
            OfflineHomeRespawns.login(new PlayerEvent.PlayerLoggedInEvent(leader));
            h.assertTrue(target.equals(leader.getRespawnPosition()) && leader.isRespawnForced()
                    && leader.getRespawnAngle() == 33, "forced home did not follow on login");

            result = HomeRelocation.revert(level, owner);
            h.assertTrue(result.isEmpty(), "revert refused: " + result);
            // The leader received the forward move and now needs its inverse. The mate
            // stayed offline in the actual saved data, so the two updates must cancel.
            OfflineHomeRespawns.login(new PlayerEvent.PlayerLoggedInEvent(leader));
            h.assertTrue(home.equals(leader.getRespawnPosition()), "offline revert did not restore forced spawn");
            h.assertTrue(OfflineHomeRespawns.of(server).save(new CompoundTag(), level.registryAccess())
                    .getList("Players", 10).stream().noneMatch(tag -> ((CompoundTag) tag).getUUID("Player").equals(mate.getUUID())),
                    "move and revert left a pending shift for an offline teammate");
        } finally {
            teams.playerLoggedOut(leader);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void offlineRespawnChecksOwnerWorldAndVolume(GameTestHelper h) {
        var player = RollCrusherGameTests.actor(h.getLevel());
        var id = player.getUUID();
        var owner = UUID.randomUUID();
        var start = h.absolutePos(new BlockPos(2, 2, 2));
        var move = new OfflineHomeRespawns.Shift(Level.OVERWORLD, start, start.above(2), new BlockPos(64, 3, 0));
        var data = new OfflineHomeRespawns();
        player.setRespawnPosition(Level.OVERWORLD, start, 18, false, false);
        var prepared = data.stage(Set.of(id), owner, move);
        data.apply(player, owner);
        h.assertTrue(start.equals(player.getRespawnPosition()), "an uncommitted move changed the bed");
        prepared.commit();
        data.stage(Set.of(id), owner, move.inverse());
        reload(data, h).apply(player, owner);
        h.assertTrue(start.offset(move.offset()).equals(player.getRespawnPosition()), "an uncommitted undo lost a bed shift");
        player.setRespawnPosition(Level.OVERWORLD, start, 18, false, false);
        data.apply(player, UUID.randomUUID());
        data.apply(player, owner);
        h.assertTrue(start.equals(player.getRespawnPosition()), "former member carried a stale move");
        player.setRespawnPosition(Level.NETHER, start, 43, false, false);
        data.stage(Set.of(id), owner, move).commit();
        data.apply(player, owner);
        h.assertTrue(start.equals(player.getRespawnPosition()) && player.getRespawnDimension() == Level.NETHER,
                "matching coordinates in another dimension were moved");
        player.setRespawnPosition(Level.OVERWORLD, start.above(3), 90, false, false);
        data.stage(Set.of(id), owner, move).commit();
        data.apply(player, owner);
        h.assertTrue(start.above(3).equals(player.getRespawnPosition()), "binding outside the moved volume shifted");
        player.setRespawnPosition(Level.OVERWORLD, start, 0, true, false);
        for (int i = 0; i <= OfflineHomeRespawns.LIMIT; ++i) data.stage(Set.of(id), owner, move).commit();
        reload(data, h).apply(player, owner);
        h.assertTrue(start.equals(player.getRespawnPosition()), "a truncated history relocated a player");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void cancelledOfflineBedChangeRetriesOnlyTheOriginalBed(GameTestHelper h) {
        var player = RollCrusherGameTests.actor(h.getLevel());
        var id = player.getUUID();
        var home = h.absolutePos(new BlockPos(3, 2, 3));
        var data = new OfflineHomeRespawns();
        var offset = new BlockPos(160, 10, 0);
        var next = home.offset(offset);
        data.stage(Set.of(id), id, new OfflineHomeRespawns.Shift(Level.OVERWORLD, home, home.east(), offset)).commit();
        data.stage(Set.of(id), id, new OfflineHomeRespawns.Shift(Level.OVERWORLD, next, next.east(), offset)).commit();
        player.setRespawnPosition(Level.OVERWORLD, home, 73, false, false);
        Consumer<PlayerSetSpawnEvent> veto = event -> {
            if (event.getEntity() == player) event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, veto);
        try {
            data.apply(player, id);
            h.assertTrue(home.equals(player.getRespawnPosition()), "ignored a cancelled bed shift");
        } finally {
            NeoForge.EVENT_BUS.unregister(veto);
        }
        reload(data, h).apply(player, id);
        h.assertTrue(next.offset(offset).equals(player.getRespawnPosition()), "cancelled shift lost its retry");
        player.setRespawnPosition(Level.OVERWORLD, home.east(), 50, false, false);
        data.apply(player, id);
        h.assertTrue(home.east().equals(player.getRespawnPosition()), "retry replaced a newly chosen bed");
        h.succeed();
    }
}
