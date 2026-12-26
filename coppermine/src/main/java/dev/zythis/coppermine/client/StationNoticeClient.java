package dev.zythis.coppermine.client;

import dev.zythis.coppermine.StationNotice;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.joml.Vector2i;

/** Shows a refused click's reason just above where the pointer was, clear of the item tooltip below it (#534). */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class StationNoticeClient {
    private static final long SHOWN_MS = 3000;
    private static final int WIDTH = 190, GAP = 20;
    private static int menuId = -1;
    private static StationNotice.Kind kind;
    private static long until;
    private static int x = -1, y;

    static { StationNotice.show = StationNoticeClient::show; }

    private StationNoticeClient() {}

    private static void show(int menu, StationNotice.Kind reason) {
        menuId = menu; kind = reason; until = Util.getMillis() + SHOWN_MS; x = -1;
    }

    @SubscribeEvent
    public static void render(ScreenEvent.Render.Post event) {
        if (kind == null) return;
        if (Util.getMillis() >= until || !(event.getScreen() instanceof AbstractContainerScreen<?> screen)
                || screen.getMenu().containerId != menuId) { kind = null; return; }
        if (x < 0) { x = event.getMouseX(); y = event.getMouseY(); }
        var font = Minecraft.getInstance().font;
        event.getGuiGraphics().renderTooltip(font, font.split(kind.text(), WIDTH),
            (width, height, mouseX, mouseY, w, h) -> new Vector2i(Math.clamp(mouseX - w / 2, 4, Math.max(4, width - w - 4)),
                mouseY - GAP - h < 4 ? Math.min(mouseY + GAP, Math.max(4, height - h - 4)) : mouseY - GAP - h), x, y);
    }
}
