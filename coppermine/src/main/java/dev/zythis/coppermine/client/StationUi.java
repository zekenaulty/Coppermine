package dev.zythis.coppermine.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.zythis.coppermine.AbstractMechanicalGolemEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Copperline's small, pixel-aligned UI vocabulary. Screens own their menus and actions; this class only draws
 * them. Keep the vanilla 16 px item, 18 px slot pitch, keyboard focus, narration and tooltip behavior intact.
 * A fitted capability should reuse these primitives instead of inventing another panel/button/slot palette.
 *
 * <p>The rim, panels, slots, progress bars and buttons are GUI sprites under {@code coppermine:station/}, so a
 * resource pack can restyle them; the mod's own sprites reproduce the original flat fills pixel for pixel. The six
 * text and status colours come from {@code assets/coppermine/station_theme.json} (see {@link StationTheme}) and
 * change on a resource reload, so read them at draw time and never copy them into a constant.
 */
public final class StationUi {
    public static int INK = StationTheme.INK;
    public static int MUTED = StationTheme.MUTED;
    public static final int PAPER = 0xffd9d1bb;
    public static final int PAPER_LIGHT = 0xffeee6cf;
    public static final int EDGE = 0xff1b302e;
    public static final int PANEL = 0xff344e47;
    public static int PANEL_TEXT = StationTheme.PANEL_TEXT;
    public static final int COPPER = 0xffd98950;
    public static int SUCCESS = StationTheme.SUCCESS;
    public static int WARNING = StationTheme.WARNING;
    public static int ERROR = StationTheme.ERROR;
    private static final ResourceLocation FRAME = sprite("frame"), PANEL_SPRITE = sprite("panel"),
            SLOT = sprite("slot"), SLOT_DISABLED = sprite("slot_disabled"), GHOST_SLOT = sprite("ghost_slot"),
            PROGRESS_BACKGROUND = sprite("progress_background"), PROGRESS_FILL = sprite("progress_fill");
    private StationUi() {}

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath("coppermine", "station/" + name);
    }

    /** Blend like {@code fill} does, so the translucent panel sprite matches the fill it replaced. */
    private static void blit(GuiGraphics g, ResourceLocation sprite, int x, int y, int w, int h) {
        if (w <= 0 || h <= 0) return;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            g.blitSprite(sprite, x, y, w, h);
        } finally {
            RenderSystem.disableBlend();
        }
    }

    public static Component text(String key, String fallback, Object... args) {
        return Component.translatableWithFallback("gui.coppermine.station." + key, fallback, args);
    }

    static void frame(GuiGraphics g, int x, int y, int w, int h, StationArt art) {
        rim(g, x, y, w, h);
        art.draw(g, x + 3, y + 3, w - 6, h - 6);
        // Layer paper over the engraving, keeping dark labels readable even over iron shadows.
        g.setColor(1, 1, 1, 0.51f);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        try {
            StationArt.PARCHMENT.draw(g, x + 3, y + 3, w - 6, h - 6);
        } finally {
            RenderSystem.disableBlend();
            g.setColor(1, 1, 1, 1);
        }
        g.fill(x + 3, y + 3, x + w - 3, y + h - 3, 0xa0fff0cd);
        StationLoop.draw(g::fill, net.minecraft.Util.getMillis(), x + 1, y + 1, w - 2, h - 2, art.sparkColor(), false);
    }

    /** The riveted copper rim; anything drawn 3 px inside it covers its centre. */
    static void rim(GuiGraphics g, int x, int y, int w, int h) {
        blit(g, FRAME, x, y, w, h);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        blit(g, PANEL_SPRITE, x, y, w, h);
    }

    /** The coordinates are the item centre's top left, exactly the coordinates stored on a vanilla Slot. */
    public static void slot(GuiGraphics g, int x, int y) {
        slot(g, x, y, true);
    }

    public static void slot(GuiGraphics g, int x, int y, boolean enabled) {
        blit(g, enabled ? SLOT : SLOT_DISABLED, x - 1, y - 1, 18, 18);
    }

    /** Ghost choices are dark with opposed brass corners, so they are distinct without relying on colour. */
    public static void ghostSlot(GuiGraphics g, int x, int y) {
        blit(g, GHOST_SLOT, x - 1, y - 1, 18, 18);
    }

    /** The bar's colour carries information, so it tints the fill sprite (white in the mod's own copy). */
    public static void progress(GuiGraphics g, int x, int y, int width, int height, double fraction, int color) {
        blit(g, PROGRESS_BACKGROUND, x, y, width, height);
        if (!Double.isFinite(fraction)) return;
        int fill = (int)Math.round(Math.clamp(fraction, 0.0, 1.0) * width);
        if (fill <= 0) return;
        g.setColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
        try {
            blit(g, PROGRESS_FILL, x, y, fill, height);
        } finally {
            g.setColor(1, 1, 1, 1);
        }
    }

    // Keep the current page legible between the arrows even with three-digit page counts.
    static void pageLabel(GuiGraphics g, Font font, int page, int pages, int x, int y, int width, int color) {
        String label = pages == 0 ? "—" : (page + 1) + "/" + pages;
        if (font.width(label) > width) label = Integer.toString(page + 1);
        g.drawCenteredString(font, label, x, y, color);
    }

    /** Bound live status strings to their card; full explanations belong in the card's tooltip. */
    public static void line(GuiGraphics g, Font font, Component text, int x, int y, int width, int color) {
        String value = text.getString();
        if (font.width(value) > width) value = font.plainSubstrByWidth(value, Math.max(0, width - font.width("…"))) + "…";
        g.drawString(font, value, x, y, color, false);
    }

    public static void learningLine(GuiGraphics g, Font font, AbstractMechanicalGolemEntity golem,
                                    int x, int y, int width) {
        if (golem == null) return;
        String drive = Math.round(Math.abs(golem.workRpm())) + " RPM";
        int driveWidth = font.width(drive);
        line(g,font,golem.learningSummary(),x,y,width-driveWidth-8,SUCCESS);
        g.drawString(font,drive,x+width-driveWidth,y,PANEL_TEXT,false);
    }

    public static void learningTooltip(GuiGraphics g, Font font, AbstractMechanicalGolemEntity golem,
                                       int x, int y, int width, int mouseX, int mouseY) {
        if (golem!=null && mouseX>=x && mouseX<x+width && mouseY>=y-1 && mouseY<y+10)
            g.renderComponentTooltip(font,golem.learningDetails(),mouseX,mouseY);
    }

    /** Reserve a fixed amount of status space so a long missing-ingredient name cannot cover the controls. */
    public static void status(GuiGraphics g, Font font, Component text, int x, int y, int width, int rows, int color) {
        var lines=font.split(text,width);
        for(int i=0;i<Math.min(rows,lines.size());i++) g.drawString(font,lines.get(i),x,y+i*10,color,false);
    }

    public static void select(Button button, boolean selected) {
        if (button instanceof StationButton stationButton) stationButton.selected = selected;
    }

    public static Builder button(Component label, Button.OnPress action) {
        return new Builder(label, action);
    }

    /** A deliberately small builder matching the common native Button call sites. */
    public static final class Builder {
        private final Component label;
        private final Button.OnPress action;
        private int x, y, width = 80, height = 18;
        private Tooltip tooltip;
        private boolean primary;
        private Builder(Component label, Button.OnPress action) { this.label = label; this.action = action; }
        public Builder bounds(int x, int y, int width, int height) {
            this.x = x; this.y = y; this.width = width; this.height = height; return this;
        }
        public Builder tooltip(Tooltip tooltip) { this.tooltip = tooltip; return this; }
        public Builder primary() { primary = true; return this; }
        public StationButton build() {
            var button = new StationButton(x, y, width, height, label, action);
            button.primary = primary;
            if (tooltip != null) button.setTooltip(tooltip);
            button.setTooltipDelay(java.time.Duration.ofMillis(350));
            return button;
        }
    }

    private static final ResourceLocation[] BUTTONS = java.util.stream.Stream.of("button", "button_highlighted",
            "button_disabled", "button_primary", "button_primary_highlighted", "button_selected",
            "button_selected_highlighted", "button_selected_disabled").map(StationUi::sprite).toArray(ResourceLocation[]::new);

    public static class StationButton extends Button {
        private boolean selected, primary;
        public StationButton(int x, int y, int width, int height, Component label, OnPress action) {
            super(x, y, width, height, label, action, DEFAULT_NARRATION);
        }
        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            blit(g, BUTTONS[state()], getX(), getY(), getWidth(), getHeight());
            renderString(g, Minecraft.getInstance().font, active || selected ? PANEL_TEXT : MUTED);
        }

        /** Selected outranks disabled, which outranks primary; only an active button shows the cursor or focus. */
        private int state() {
            boolean lit = active && isHoveredOrFocused();
            if (selected) return !active ? 7 : lit ? 6 : 5;
            if (!active) return 2;
            if (primary) return lit ? 4 : 3;
            return lit ? 1 : 0;
        }
    }
}
