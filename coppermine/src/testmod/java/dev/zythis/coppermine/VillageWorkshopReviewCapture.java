package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.file.Files;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Native render-target captures, enabled only in an explicitly selected disposable review session. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class VillageWorkshopReviewCapture {
    private static String last = "", nonce = "", action = "";
    private static int settle, remaining;
    private VillageWorkshopReviewCapture() {}

    private static boolean inReview(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        return mc.player != null && server != null && server.isSingleplayer() && !server.isDedicatedServer()
            && server.isSingleplayerOwner(mc.player.getGameProfile())
            && VillageWorkshopPlayReview.WORLD_NAME.equals(server.getWorldData().getLevelName());
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("copperline.villageWorkshopReview")) return;
        var mc = Minecraft.getInstance();
        try {
            var request = mc.gameDirectory.toPath().resolve("village-workshop-review.request");
            if (Files.isRegularFile(request) && Files.size(request) < 128) {
                String text = Files.readString(request).strip();
                if (!text.equals(last) && text.matches("[a-zA-Z0-9_-]{1,48} (bootstrap|display|view[0-9]{1,3}(back)?|capture|ponder|title|state)")) {
                    last = text;
                    var parts = text.split(" "); nonce = parts[0]; action = parts[1]; remaining = 2400;
                    settle = action.startsWith("view") && (VillageWorkshopPlayReview.TOWNS || VillageWorkshopPlayReview.WARDS) ? 145 : 55;
                    if (VillageWorkshopPlayReview.ASTRA && action.equals("capture")) settle=12;
                    if (VillageWorkshopPlayReview.ASTRA && action.startsWith("view")) settle=35;
                    if (action.equals("bootstrap")) bootstrap(mc);
                    else if (!inReview(mc)) { receipt(mc, "rejected: exact review world required"); nonce = ""; }
                    else if (action.equals("title")) { mc.level.disconnect(); mc.disconnect(new TitleScreen()); }
                    else if (action.equals("display")) mc.player.connection.sendCommand("village_workshop_review display");
                    else if (action.equals("ponder")) {
                        var ponder = net.createmod.ponder.foundation.ui.PonderUI.of(
                            ResourceLocation.fromNamespaceAndPath("coppermine", "milling_column"));
                        mc.options.hideGui = false;
                        mc.setScreen(ponder);
                        ponder.seekToTime(200);
                        settle = 5;
                    }
                    else if (action.startsWith("view")) {
                        int index = Integer.parseInt(action.substring(4).replace("back", ""));
                        if (index >= VillageWorkshopPlayReview.TEMPLATES.size())
                            throw new IllegalArgumentException("Unknown workshop fixture " + index);
                        mc.setScreen(null);
                        mc.options.hideGui = true;
                        mc.player.connection.sendCommand(VillageWorkshopPlayReview.ASTRA ? VillageWorkshopPlayReview.TEMPLATES.get(index) : "village_workshop_review view " + index
                            + (action.endsWith("back") ? " back" : ""));
                    }
                }
            }
            if (!nonce.isEmpty()) {
                boolean ready = action.equals("title") ? mc.player == null && mc.getSingleplayerServer() == null
                    && mc.screen instanceof TitleScreen : inReview(mc);
                if (ready && --settle <= 0) { receipt(mc, "ready"); nonce = ""; }
                else if (--remaining <= 0) { receipt(mc, "timed out"); nonce = ""; }
            }
        } catch (IOException | RuntimeException error) {
            if (!nonce.isEmpty()) {
                try { receipt(mc, "failed: " + error.getMessage()); } catch (IOException ignored) { }
                nonce = "";
            }
        }
    }

    private static void bootstrap(Minecraft mc) throws IOException {
        if (inReview(mc)) return;
        if (mc.player != null || mc.getSingleplayerServer() != null || !(mc.screen instanceof TitleScreen))
            throw new IllegalStateException("Bootstrap requires the title screen.");
        var name = VillageWorkshopPlayReview.WORLD_NAME;
        var save = mc.gameDirectory.toPath().resolve("saves").resolve(name);
        if (Files.isSymbolicLink(save)) throw new IOException("Review save cannot be a symbolic link.");
        if (Files.exists(save)) {
            if (!name.equals(NbtIo.readCompressed(save.resolve("level.dat"), NbtAccounter.create(16 * 1024 * 1024))
                    .getCompound("Data").getString("LevelName"))) throw new IOException("Unrecognized existing save.");
            mc.createWorldOpenFlows().openWorld(name, () -> mc.setScreen(new TitleScreen()));
        } else {
            var settings = new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel(name, settings, new WorldOptions(20261214L, VillageWorkshopPlayReview.SURVEY, false),
                registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(
                    VillageWorkshopPlayReview.SURVEY ? net.minecraft.resources.ResourceKey.create(
                        Registries.WORLD_PRESET, Copperline.id(System.getProperty("coppermine.landfall","hub"))) : WorldPresets.FLAT)
                    .value().createWorldDimensions(), mc.screen);
        }
    }

    private static void receipt(Minecraft mc, String status) throws IOException {
        var result = new JsonObject();
        result.addProperty("status", status); result.addProperty("action", action);
        result.addProperty("source", System.getProperty("copperline.reviewSource", "working tree"));
        result.addProperty("screen", mc.screen == null ? "world" : mc.screen.getClass().getSimpleName());
        if (mc.player != null) {
            result.addProperty("x", mc.player.getX()); result.addProperty("y", mc.player.getY()); result.addProperty("z", mc.player.getZ());
            result.addProperty("yaw", mc.player.getYRot()); result.addProperty("pitch", mc.player.getXRot());
        }
        if ((action.equals("capture") || action.equals("ponder")) && inReview(mc)) {
            String filename = "village-workshop-" + nonce + ".png";
            result.addProperty("screenshot", "screenshots/" + filename);
            Screenshot.grab(mc.gameDirectory, filename, mc.getMainRenderTarget(), component -> { });
        }
        Files.writeString(mc.gameDirectory.toPath().resolve("village-workshop-review." + nonce + ".json"),
            new GsonBuilder().setPrettyPrinting().create().toJson(result));
    }
}
