package dev.zythis.coppermine.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.zythis.coppermine.incident.BasinWatch;
import java.util.function.Consumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

/** Local controls only. No key logging, command, chat message or client/server packet. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class IncidentKeys {
    private static final KeyMapping WATCH = key("watch_basin", GLFW.GLFW_KEY_F10);
    private static final KeyMapping MARK = key("mark_incident", GLFW.GLFW_KEY_F9);

    private static KeyMapping key(String name, int code) {
        return new KeyMapping("key.coppermine." + name, KeyConflictContext.IN_GAME,
                InputConstants.Type.KEYSYM, code, "key.categories.coppermine.incidents");
    }

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    public static final class Registration {
        @SubscribeEvent public static void keys(RegisterKeyMappingsEvent event) {
            event.register(WATCH);
            event.register(MARK);
        }
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        boolean toggle = WATCH.consumeClick();
        boolean mark = MARK.consumeClick();
        if (!toggle && !mark) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.screen != null || !mc.isWindowActive()) return;
        var server = mc.getSingleplayerServer();
        if (server == null || server.isPublished()) {
            inform(mc, "private");
            return;
        }
        Consumer<String> feedback = message -> mc.execute(() -> {
            if (mc.player != null && mc.getSingleplayerServer() == server) inform(mc, message);
        });
        if (toggle) {
            var target = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                    ? hit.getBlockPos() : null;
            var folder = mc.gameDirectory.toPath().resolve("incidents");
            server.execute(() -> BasinWatch.toggle(server, target, folder, feedback));
        } else {
            long clientTick = mc.level.getGameTime();
            server.execute(() -> BasinWatch.mark(server, clientTick, feedback));
        }
    }

    private static void inform(Minecraft mc, String message) {
        String[] fields = message.split(" ", 2);
        var argument = switch (fields[0]) {
            case "watching" -> MARK.getTranslatedKeyMessage();
            case "inactive" -> WATCH.getTranslatedKeyMessage();
            default -> Component.literal(fields.length == 2 ? fields[1] : "");
        };
        mc.player.displayClientMessage(Component.translatable("incident.coppermine." + fields[0], argument), true);
    }
}
