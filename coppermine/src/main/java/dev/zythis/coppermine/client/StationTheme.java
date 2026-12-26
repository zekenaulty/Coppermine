package dev.zythis.coppermine.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.Reader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.slf4j.Logger;

/**
 * The station kit's text colours and the tooltip colours, from {@code assets/coppermine/station_theme.json}, so a
 * resource pack that restyles the kit's sprites can keep its labels readable. Colours are {@code "#rrggbb"} or
 * {@code "#aarrggbb"}; a missing key keeps the mod's default. Tooltips keep the game's colours unless the file has
 * a {@code tooltip} object, and a tooltip another mod has already recoloured is left alone.
 * <pre>{"text": {"ink": "#302e28", "muted": "#514638", "panel_text": "#fff0d3",
 *           "success": "#90c4a7", "warning": "#ffce79", "error": "#b84f3e"},
 *  "tooltip": {"background": "#f0100010", "border_start": "#505000ff", "border_end": "#5028007f"}}</pre>
 */
public final class StationTheme {
    static final int INK = 0xff302e28, MUTED = 0xff514638, PANEL_TEXT = 0xfffff0d3,
            SUCCESS = 0xff90c4a7, WARNING = 0xffffce79, ERROR = 0xffb84f3e;
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("coppermine", "station_theme.json");
    private static final Logger LOG = LogUtils.getLogger();
    private static int[] tooltip;
    private StationTheme() {}

    static void apply(ResourceManager resources) {
        int ink = INK, muted = MUTED, panelText = PANEL_TEXT, success = SUCCESS, warning = WARNING, error = ERROR;
        int[] colours = null;
        var resource = resources.getResource(FILE);
        if (resource.isPresent()) {
            try (Reader reader = resource.get().openAsReader()) {
                JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
                JsonObject text = root.has("text") ? root.getAsJsonObject("text") : new JsonObject();
                ink = colour(text, "ink", ink);
                muted = colour(text, "muted", muted);
                panelText = colour(text, "panel_text", panelText);
                success = colour(text, "success", success);
                warning = colour(text, "warning", warning);
                error = colour(text, "error", error);
                if (root.has("tooltip")) {
                    JsonObject tip = root.getAsJsonObject("tooltip");
                    colours = new int[]{colour(tip, "background", 0xf0100010), colour(tip, "border_start", 0x505000ff),
                            colour(tip, "border_end", 0x5028007f)};
                }
            } catch (Exception e) {
                LOG.warn("Ignoring {} from {}: {}", FILE, resource.get().sourcePackId(), e.toString());
                ink = INK; muted = MUTED; panelText = PANEL_TEXT; success = SUCCESS; warning = WARNING; error = ERROR;
                colours = null;
            }
        }
        StationUi.INK = ink;
        StationUi.MUTED = muted;
        StationUi.PANEL_TEXT = panelText;
        StationUi.SUCCESS = success;
        StationUi.WARNING = warning;
        StationUi.ERROR = error;
        tooltip = colours;
    }

    static int colour(JsonObject object, String key, int fallback) {
        JsonElement value = object.get(key);
        if (value == null) return fallback;
        String hex = value.getAsString().trim();
        if (!hex.matches("#([0-9a-fA-F]{6}|[0-9a-fA-F]{8})")) throw new IllegalArgumentException(key + ": " + hex);
        long parsed = Long.parseLong(hex.substring(1), 16);
        return (int) (hex.length() == 7 ? 0xff000000L | parsed : parsed);
    }

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Reload {
        @SubscribeEvent
        static void register(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) StationTheme::apply);
        }
    }

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
    static final class Tooltips {
        @SubscribeEvent(priority = EventPriority.LOW)
        static void colour(RenderTooltipEvent.Color event) {
            int[] colours = tooltip;
            if (colours == null || event.getBackgroundStart() != event.getOriginalBackgroundStart()
                    || event.getBackgroundEnd() != event.getOriginalBackgroundEnd()
                    || event.getBorderStart() != event.getOriginalBorderStart()
                    || event.getBorderEnd() != event.getOriginalBorderEnd()) return;
            event.setBackground(colours[0]);
            event.setBorderStart(colours[1]);
            event.setBorderEnd(colours[2]);
        }
    }
}
