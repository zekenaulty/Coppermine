package dev.zythis.coppermine.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.zythis.coppermine.AbstractMechanicalGolemEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

/**
 * Copperline's small, pixel-aligned UI vocabulary. Screens own their menus and actions; this class only draws
 * them. Keep the vanilla 16 px item, 18 px slot pitch, keyboard focus, narration and tooltip behavior intact.
 * A fitted capability should reuse these primitives instead of inventing another panel/button/slot palette.
 */
public final class StationUi {
    public static final int INK = 0xff302e28;
    public static final int MUTED = 0xff514638;
    public static final int PAPER = 0xffd9d1bb;
    public static final int PAPER_LIGHT = 0xffeee6cf;
    public static final int EDGE = 0xff1b302e;
    public static final int PANEL = 0xff344e47;
    public static final int PANEL_TEXT = 0xfffff0d3;
    public static final int COPPER = 0xffd98950;
    public static final int SUCCESS = 0xff90c4a7;
    public static final int WARNING = 0xffffce79;
    public static final int ERROR = 0xffb84f3e;
    private StationUi() {}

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

    static void rim(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, 0xff904624);
        g.fill(x + 1, y + 1, x + w - 2, y + 2, 0xffffc279);
        g.fill(x + 1, y + 2, x + 2, y + h - 2, COPPER);
        g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xff49382c);
        rivet(g, x + 1, y + 1);
        rivet(g, x + w - 4, y + 1);
        rivet(g, x + 1, y + h - 4);
        rivet(g, x + w - 4, y + h - 4);
    }

    private static void rivet(GuiGraphics g, int x, int y) {
        g.fill(x, y, x + 3, y + 3, 0xff633720);
        g.fill(x, y, x + 2, y + 2, WARNING);
        g.fill(x, y, x + 1, y + 1, PAPER_LIGHT);
    }

    public static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, 0xe022403e);
        g.fill(x, y, x + w, y + 1, 0xff607c6d);
    }

    /** The coordinates are the item centre's top left, exactly the coordinates stored on a vanilla Slot. */
    public static void slot(GuiGraphics g, int x, int y) {
        slot(g, x, y, true);
    }

    public static void slot(GuiGraphics g, int x, int y, boolean enabled) {
        g.fill(x - 1, y - 1, x + 17, y + 17, enabled ? 0xff614638 : 0xff666a5c);
        g.fill(x, y, x + 16, y + 16, enabled ? 0xffaf9c7e : 0xff797d6b);
        g.fill(x, y + 16, x + 17, y + 17, enabled ? PAPER_LIGHT : 0xff969985);
        g.fill(x + 16, y, x + 17, y + 16, enabled ? PAPER_LIGHT : 0xff969985);
    }

    /** Ghost choices are dark with opposed brass corners, so they are distinct without relying on colour. */
    public static void ghostSlot(GuiGraphics g, int x, int y) {
        g.fill(x - 1, y - 1, x + 17, y + 17, 0xff253a33);
        for (int dy : new int[]{-1, 16}) {
            g.fill(x - 1, y + dy, x + 4, y + dy + 1, WARNING);
            g.fill(x + 12, y + dy, x + 17, y + dy + 1, WARNING);
        }
        for (int dx : new int[]{-1, 16}) {
            g.fill(x + dx, y - 1, x + dx + 1, y + 4, WARNING);
            g.fill(x + dx, y + 12, x + dx + 1, y + 17, WARNING);
        }
    }

    public static void progress(GuiGraphics g, int x, int y, int width, int height, double fraction, int color) {
        g.fill(x, y, x + width, y + height, 0xff22372f);
        if (!Double.isFinite(fraction)) return;
        int fill = (int)Math.round(Math.clamp(fraction, 0.0, 1.0) * width);
        if (fill > 0) g.fill(x, y, x + fill, y + height, color);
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

    public static class StationButton extends Button {
        private boolean selected, primary;
        public StationButton(int x, int y, int width, int height, Component label, OnPress action) {
            super(x, y, width, height, label, action, DEFAULT_NARRATION);
        }
        @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            boolean focus = active && isHoveredOrFocused();
            int fill = selected ? 0xff166357 : !active ? 0xffb6ae98 : primary ? 0xff3f6c5b : 0xff304e4d;
            g.fill(x, y, x + w, y + h, focus ? WARNING : EDGE);
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
            if (active) g.fill(x + 1, y + 1, x + w - 1, y + 2, focus ? PAPER_LIGHT : 0xffb98657);
            if (selected) {
                g.fill(x + 1, y + 2, x + 3, y + h - 2, WARNING);
                g.fill(x + 3, y + h - 2, x + w - 2, y + h - 1, WARNING);
            }
            renderString(g, Minecraft.getInstance().font, active || selected ? PANEL_TEXT : MUTED);
        }
    }
}
