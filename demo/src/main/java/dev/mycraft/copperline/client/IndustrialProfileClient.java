package dev.mycraft.copperline.client;

import dev.mycraft.copperline.IndustrialProfile;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class IndustrialProfileClient {
    private IndustrialProfileClient() {}
    @SubscribeEvent static void logout(ClientPlayerNetworkEvent.LoggingOut event) { IndustrialProfile.disconnect(); }
}
