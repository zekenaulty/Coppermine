package dev.zythis.coppermine;

import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@EventBusSubscriber(modid = "coppermine")
public final class FreezeLine {
    @SubscribeEvent
    static void started(ServerStartedEvent event) {
        var server = event.getServer();
        if (server.isDedicatedServer() && server.overworld().getSeed() == 484239
                && Files.isRegularFile(Path.of(".mcbotty-disposable"))
                && Files.isRegularFile(Path.of("line-disposable-ok"))
                && Files.isRegularFile(Path.of("resume-frozen"))) {
            server.tickRateManager().setFrozen(true);
            System.out.println("FREEZE638 " + server.overworld().getGameTime());
        }
    }
}
