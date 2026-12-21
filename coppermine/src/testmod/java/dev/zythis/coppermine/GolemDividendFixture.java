package dev.zythis.coppermine;

import net.minecraft.gametest.framework.GameTestServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Golem crafts roll random bench dividends (#259), which would land in the drawers that many golem GameTests count
 * exactly. The GameTest server turns them off; the {@code golem_dividends} batch turns them on for its own tests.
 */
@EventBusSubscriber(modid = "coppermine")
public final class GolemDividendFixture {
    private GolemDividendFixture() {}

    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        if (event.getServer() instanceof GameTestServer) CopperlineConfig.GOLEM_CRAFT_DIVIDENDS.set(false);
    }
}
