package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #387: the Hub teaches and gives readings, but nothing there grants progression. A GameTest world is not a Hub world,
 * so these cover the parts that do not need one. {@code ServerClaimHubGameTests} checks the actual Hub when its review
 * flag is set.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HubDemonstrationGameTests {
    private static final BlockPos ORIGIN = new BlockPos(0, WorldStarts.START_Y, 0);

    /** The campus is exactly the chunk columns the server claims for the exchange, at every height. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void theHubCampusIsTheClaimedExchangeAndNothingElse(GameTestHelper h) {
        var level = h.getLevel();
        var claimed = ServerClaims.footprint(level, ServerClaims.hubBounds());
        h.assertTrue(!claimed.isEmpty(), "the Hub claim has no footprint");
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
        for (var chunk : claimed) {
            var pos = chunk.chunkPos();
            minX = Math.min(minX, pos.x); maxX = Math.max(maxX, pos.x); minZ = Math.min(minZ, pos.z); maxZ = Math.max(maxZ, pos.z);
            for (int y : new int[]{-64, WorldStarts.START_Y, 319})
                h.assertTrue(HubContent.campus(new BlockPos(pos.getMinBlockX(), y, pos.getMinBlockZ()))
                        && HubContent.campus(new BlockPos(pos.getMaxBlockX(), y, pos.getMaxBlockZ())),
                        "claimed Hub chunk " + pos + " at y " + y + " was outside the campus");
        }
        for (int x = minX - 1; x <= maxX + 1; x++) for (int z = minZ - 1; z <= maxZ + 1; z++) {
            boolean inside = x >= minX && x <= maxX && z >= minZ && z <= maxZ;
            if (inside) continue;
            h.assertTrue(!HubContent.campus(new BlockPos(x * 16 + 8, WorldStarts.START_Y, z * 16 + 8)),
                    "the unclaimed chunk " + x + ", " + z + " beside the Hub counted as the campus");
        }
        for (var exhibit : List.of(HubBuilder.WHEEL, HubBuilder.GAUGE, HubBuilder.MILLSTONE, HubBuilder.SOLAR_RECEIVER,
                HubBuilder.COBBLE, HubBuilder.ASSAY_TABLE, HubBuilder.SHOWCASE_KILN))
            h.assertTrue(HubContent.campus(ORIGIN.offset(exhibit)), "the Hub exhibit at " + exhibit + " is outside the campus");
        h.assertTrue(!HubContent.campus(new BlockPos(1000, WorldStarts.START_Y, -1000)), "a distant build counted as the Hub");
        // Work in an ordinary world is never a Hub exhibit, even at the origin.
        h.assertTrue(!HubContent.isHub(level) && !HubContent.exhibit(level, ORIGIN) && !HubContent.exhibit(level, h.absolutePos(BlockPos.ZERO)),
                "an ordinary world counted as the Hub");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void ordinaryAndHomeWorldsStillChartThePlazaCoordinates(GameTestHelper h) {
        var sky = h.getLevel().getServer().getLevel(HubContent.Home.SKY.dimension);
        h.assertTrue(sky != null, "Missing Sky home world");
        for (var level : List.of(h.getLevel(), sky)) {
            var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "HomeSurveyor"));
            player.setPos(.5, WorldStarts.START_Y, .5);
            ExplorationSkill.arrived(new PlayerEvent.PlayerLoggedInEvent(player));
            long from = SectionPos.asLong(player.blockPosition());
            player.setPos(-.5, WorldStarts.START_Y, .5);
            ExplorationSkill.moved(new EntityEvent.EnteringSection(player, from, SectionPos.asLong(player.blockPosition())));
            h.assertTrue(ExplorationSkill.atlas(player).getLong("Charted") == 2,
                    "Login or section entry missed travel in " + level.dimension().location());
            ExplorationSkill.arrived(new PlayerEvent.PlayerLoggedInEvent(player));
            h.assertTrue(ExplorationSkill.atlas(player).getLong("Charted") == 2
                    && SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == 8,
                    "Reconnect miscounted travel in " + level.dimension().location());
        }
        h.succeed();
    }

    /**
     * A Kindled receiver or hearth credits its owner and the owner's teammates without being inspected. Unrelated
     * bystanders and unowned builds credit no one.
     */
    @GameTest(template = "test_room", timeoutTicks = 20, batch = "hub_demonstration_party")
    public static void solarCreditGoesToTheOwnerAndTeammatesNotBystanders(GameTestHelper h) throws Exception {
        var level = h.getLevel();
        var owner = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "SunOwner"));
        var mate = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "SunMate"));
        var stranger = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "SunPasser"));
        for (var p : List.of(owner, mate, stranger)) CommissionRewardGameTests.login(p);
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        teams.createParty(owner, "Sun-" + owner.getUUID().toString().substring(0, 8)).join(mate);
        var receiver = h.absolutePos(new BlockPos(3, 2, 3));
        try {
            var id = owner.getUUID();
            h.assertTrue(SolarThermalContent.passiveWitness(owner, id, level, receiver), "the owner was not credited");
            h.assertTrue(SolarThermalContent.passiveWitness(mate, id, level, receiver), "the owner's teammate was not credited");
            h.assertTrue(!SolarThermalContent.passiveWitness(stranger, id, level, receiver), "an unrelated bystander was credited");
            h.assertTrue(!SolarThermalContent.passiveWitness(owner, null, level, receiver)
                    && !SolarThermalContent.passiveWitness(null, id, level, receiver), "an unowned build or a missing player was credited");
            h.assertTrue(!SolarThermalContent.passiveWitness(stranger, mate.getUUID(), level, receiver),
                    "a stranger was credited through a teammate's build");
        } finally {
            for (var p : List.of(owner, mate, stranger)) teams.playerLoggedOut(p);
        }
        h.succeed();
    }
}
