package dev.zythis.coppermine.client;

import dev.zythis.coppermine.AbstractMechanicalGolemEntity;
import dev.zythis.coppermine.GolemSkills;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import java.util.ArrayList;
import java.util.List;

/**
 * One progression readout for a station screen's artwork plate (#140). The plate shows the kind's colour, the level
 * and a bar toward the next level; the hover tooltip carries the detail. The kind keeps a station's practice apart
 * from a worker's; a station tooltip lists the viewer's own skills in a separate section. Screens build this from values their menu already syncs, on the container tick, so
 * nothing is recalculated per frame or per grid change.
 */
public record StationProgress(Kind kind, int level, int maxLevel, long into, long span, Component headline,
                              List<Component> details) {
    public enum Kind {
        STATION(0xffd98950, ChatFormatting.GOLD), WORKER(0xff78ffde, ChatFormatting.AQUA);
        final int colour; final ChatFormatting style;
        Kind(int colour, ChatFormatting style) { this.colour = colour; this.style = style; }
        Component label() { return text("kind." + name().toLowerCase(java.util.Locale.ROOT)); }
    }

    static MutableComponent text(String key, Object... args) { return Component.translatable("gui.coppermine.progress." + key, args); }

    boolean maxed() { return level >= maxLevel; }
    float fraction() { return maxed() || span <= 0 ? 1f : Math.clamp((float) into / span, 0f, 1f); }

    /** A ribbon across the bottom of the plate. The plate's own frame and art are already drawn. */
    void draw(GuiGraphics g, Font font, int x, int y, int size) {
        int left = x + 3, right = x + size - 3, top = y + size - 17;
        g.fill(left, top, right, y + size - 3, 0xd8142d2b);
        g.fill(left, top, right, top + 1, kind.colour);
        var badge = text("badge", level);
        g.drawString(font, badge, left + 2, top + 3, StationUi.PANEL_TEXT, false);
        var tail = maxed() ? text("max") : Component.literal(Math.round(fraction() * 100) + "%");
        // On a small plate the two would read as one number. The bar and the tooltip still show the progress (#484).
        if (font.width(badge) + font.width(tail) + 4 <= right - left - 4)
            g.drawString(font, tail, right - 2 - font.width(tail), top + 3, kind.colour, false);
        int bar = y + size - 6;
        g.fill(left + 2, bar, right - 2, bar + 2, 0xff2a3f3b);
        g.fill(left + 2, bar, left + 2 + Math.round((right - left - 4) * fraction()), bar + 2, kind.colour);
    }

    List<Component> tooltip() {
        var lines = new ArrayList<Component>();
        lines.add(headline.copy().withStyle(kind.style));
        lines.add(text("kind_line", kind.label(), maxed() ? text("level_max", level)
                : text("level_next", level, into, span, level + 1)).withStyle(ChatFormatting.GRAY));
        lines.addAll(details);
        return lines;
    }

    /** A golem's practice in the discipline it is working now, with its full learning detail. */
    static StationProgress worker(AbstractMechanicalGolemEntity golem) {
        if (golem == null) return null;
        var skill = golem.currentDiscipline();
        int level = golem.skillLevel(skill);
        long base = GolemSkills.threshold(level), next = GolemSkills.threshold(level + 1);
        return new StationProgress(Kind.WORKER, level, GolemSkills.MAX_LEVEL, golem.skillExperience(skill) - base,
                next - base, text("worker_headline", golem.getName(), skill.label()), golem.learningDetails());
    }
}
