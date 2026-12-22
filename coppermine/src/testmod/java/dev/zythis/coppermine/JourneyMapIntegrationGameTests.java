package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Verifies JourneyMap coexists with FTB Chunks and FTB Teams on the server and loads Coppermine's
 * fair-play global server defaults (#394). Uses reflection so the main build carries no compile-time
 * dependency on JourneyMap.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class JourneyMapIntegrationGameTests {
    private JourneyMapIntegrationGameTests() {}

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void journeyMapCoexistsWithFtbChunksAndLoadsFairPlayServerConfig(GameTestHelper h) throws Exception {
        h.assertTrue(ModList.get().isLoaded("journeymap"), "journeymap mod is not loaded");
        h.assertTrue(ModList.get().isLoaded("commonnetworking"), "commonnetworking (JarInJar) is not loaded");
        h.assertTrue(ModList.get().isLoaded("ftbchunks"), "ftbchunks mod is not loaded");
        h.assertTrue(ModList.get().isLoaded("ftbteams"), "ftbteams mod is not loaded");
        h.assertTrue(FTBChunksAPI.api().isManagerLoaded(), "FTB Chunks manager is not loaded");
        h.assertTrue(FTBTeamsAPI.api().isManagerLoaded(), "FTB Teams manager is not loaded");

        var pmClass = Class.forName("journeymap.common.properties.PropertiesManager");
        var manager = pmClass.getMethod("getInstance").invoke(null);
        var props = pmClass.getMethod("getGlobalProperties").invoke(manager);

        assertProp(h, props, "caveMapping", "ALL");
        assertProp(h, props, "surfaceMapping", "ALL");
        assertProp(h, props, "minimapEnabled", true);
        assertProp(h, props, "caveRenderRange", 2);
        assertProp(h, props, "surfaceRenderRange", 0);
        assertProp(h, props, "mobRadarEnabled", false);
        assertProp(h, props, "seeUndergroundPlayers", "NONE");
        assertProp(h, props, "teleport", "OPS");
        assertProp(h, props, "radarLateralDistance", 96);
        assertProp(h, props, "radarVerticalDistance", 32);
        assertProp(h, props, "allowDeathPoints", true);
        assertProp(h, props, "allowWaypoints", true);

        h.succeed();
    }

    private static void assertProp(GameTestHelper h, Object props, String fieldName, Object expected) throws Exception {
        Object field = props.getClass().getField(fieldName).get(props);
        Object raw = field.getClass().getMethod("get").invoke(field);
        Object actual = raw instanceof Enum<?> e ? e.name() : raw;
        h.assertTrue(expected.equals(actual),
                "JourneyMap server property " + fieldName + " expected " + expected + " but was " + actual);
    }
}
