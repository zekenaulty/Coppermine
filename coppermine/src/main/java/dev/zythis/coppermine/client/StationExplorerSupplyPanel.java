package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ConduitPort;
import dev.zythis.coppermine.StationExplorer.Scene;
import dev.zythis.coppermine.StationExplorerSupply.Focus;
import dev.zythis.coppermine.StationExplorerSupply.Report;
import dev.zythis.coppermine.StationExplorerSupply.Row;
import dev.zythis.coppermine.StationExplorerSupply.Status;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/** One opt-in reading. Never carry a count over to another rule, page or observation window. */
final class StationExplorerSupplyPanel {
    final Focus focus;
    private Report report;
    private int lastRead;
    int index;
    boolean counts;

    StationExplorerSupplyPanel(Focus focus, int ticks) {
        this.focus = focus;
        lastRead = ticks;
    }

    int size() { return report == null ? 0 : report.sources().size(); }
    boolean ready() { return report != null; }
    void nextSource() { if (size() > 0) index = (index + 1) % size(); }

    boolean update(Report next, int menuId, long cursor, int ticks) {
        if (next != null && next != report && next.menuId() == menuId && next.cursor() == cursor
                && focus.equals(next.focus())) {
            if (next.status() == Status.CHANGED) return false;
            // A permission boundary can change outside the visible scene. Do not keep showing
            // a source or its history after losing coverage, even if the scene didn't change.
            if (report != null && report.status() == Status.AVAILABLE) {
                if ((!report.partial() && next.partial()) || size() != next.sources().size()) return false;
                for (int i = 0; i < size(); i++) {
                    if (!sameSource(report.sources().get(i), next.sources().get(i))) return false;
                }
            }
            report = next;
            lastRead = ticks;
        }
        return ticks - lastRead <= 60;
    }

    private static boolean sameSource(Row a, Row b) {
        return a.offset().equals(b.offset()) && a.arm() == b.arm() && a.target() == b.target()
                && a.number() == b.number() && a.channel() == b.channel();
    }

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.explorer.supply." + key, args);
    }

    private static Component side(Direction direction) {
        return Component.translatable("gui.coppermine.machine_sides.short." + direction.getName());
    }

    void render(GuiGraphics g, Font font, Scene scene, BlockPos station, int x, int y, int width,
                int height, int cardX, int cardWidth) {
        var conduit = scene.nodes().get(focus.node());
        var input = conduit.rules().get(focus.rule());
        var receiver = scene.at(conduit.offset().relative(input.arm()));
        var right = new Sheet(g, font, cardX + 5, y, cardWidth - 10, height);
        right.line(text("receiver"), 6, StationUi.WARNING);
        right.line(receiver.model().getBlock().getName(), 18, StationUi.PANEL_TEXT);
        right.position(station.offset(receiver.offset()), 29);
        right.line(text("face", side(input.arm().getOpposite())), 41, StationUi.PANEL_TEXT);
        right.line(text("rule", input.number() + 1, side(input.target())), 53, StationUi.PANEL_TEXT);
        right.line(text("to", ConduitPort.channelName(input.insert())), 65, StationUi.WARNING);
        var left = new Sheet(g, font, x + 6, y, width - 12, height);
        if (size() == 0) {
            String state = report == null ? "waiting" : switch (report.status()) {
                case BUSY -> "busy";
                case INACTIVE, CHANGED -> "inactive";
                case AVAILABLE -> "none";
            };
            left.line(text(state), 7, StationUi.WARNING);
            left.hint(state, 23);
            right.line(text("unmeasured"), height - 87, StationUi.PANEL_TEXT);
        } else {
            long total = 0;
            for (var row : report.sources()) total += row.accepted();
            right.line(text("delivered"), height - 98, StationUi.SUCCESS);
            right.line(text(total == 1 ? "item" : "items", total), height - 86, StationUi.PANEL_TEXT);
            right.line(text(report.complete() ? "done" : "reading", report.ticks()), height - 73, StationUi.PANEL_TEXT);
            right.bar(height - 60, report.ticks() / 100.0);
            var row = report.sources().get(index);
            if (counts) left.counters(row);
            else left.source(station, row, input.insert(), report.complete());
        }
        if (report != null && report.status() == Status.AVAILABLE) {
            right.line(text(report.partial() ? "partial" : "scope"), height - 16,
                    report.partial() ? StationUi.WARNING : StationUi.SUCCESS);
        }
    }

    /** A source's budget includes other receivers. Silence alone never identifies a bottleneck. */
    private static String finding(Row r, int input, boolean complete) {
        if (r.channel() != input) return "mismatch";
        if (r.pulses() == 0) return "quiet";
        boolean full = complete && r.pulses() >= 2 && r.fullPulses() == r.pulses() && r.limit() > 0
                && (long) r.accepted() + r.elsewhere() == r.limit();
        // An input can reject a byproduct and still take every available unit of the budget.
        if (full && r.elsewhere() == 0) return "limit";
        // A fallback receiver can consume a full batch after this input refused it.
        if (r.receiverExcluded() > 0) return "receiver_filter";
        if (r.refused() > 0) return "refused";
        if (full) return "shared_limit";
        if (r.deferred() > 0) return "deferred";
        if (r.signalBlocked() > 0) return "signal";
        if (r.excluded() > 0) return "source_filter";
        if (r.unavailable() > 0) return "unavailable";
        if (r.empty() > 0) return "empty";
        if (r.noRoute() > 0) return "route";
        if (r.elsewhere() > 0) return "shared";
        return r.accepted() > 0 ? "arrived" : "unknown";
    }

    private record Sheet(GuiGraphics g, Font font, int x, int y, int width, int height) {
        void line(Component label, int at, int color) {
            StationUi.line(g, font, label, x, y + at, width, color);
        }

        void hint(String key, int at) {
            StationUi.status(g, font, text(key + "_tip"), x, y + at, width, 4, StationUi.PANEL_TEXT);
        }

        void position(BlockPos pos, int at) {
            String value = pos.toShortString();
            if (font.width(value) > width) value = value.replace(" ", "");
            float scale = Math.min(1f, (float) width / font.width(value));
            g.pose().pushPose();
            g.pose().translate(x, y + at, 0);
            g.pose().scale(scale, scale, 1);
            g.drawString(font, value, 0, 0, StationUi.PANEL_TEXT, false);
            g.pose().popPose();
        }

        void amount(String key, Object value, int at) {
            String digits = value.toString();
            int left = width - font.width(digits);
            StationUi.line(g, font, text(key), x, y + at, left - 4, StationUi.PANEL_TEXT);
            g.drawString(font, digits, x + left, y + at, StationUi.SUCCESS, false);
        }

        void bar(int at, double fraction) {
            StationUi.progress(g, x, y + at, width, 4, fraction, StationUi.SUCCESS);
        }

        void source(BlockPos station, Row row, int input, boolean complete) {
            line(text("conduit"), 6, StationUi.WARNING);
            position(station.offset(row.offset()), 18);
            line(text("arm", side(row.arm()), side(row.target()), row.number() + 1), 30, StationUi.PANEL_TEXT);
            line(text("from", ConduitPort.channelName(row.channel())), 42, StationUi.WARNING);
            String key = finding(row, input, complete);
            int gap = (height - 178) / 3;
            line(text(key), 56 + gap, key.equals("arrived") ? StationUi.SUCCESS : StationUi.WARNING);
            hint(key, 69 + gap);
            amount("here", row.accepted(), height - 65);
            amount("others", row.elsewhere(), height - 53);
            amount("full", row.fullPulses() + "/" + row.pulses(), height - 41);
            long used = (long) row.accepted() + row.elsewhere();
            amount("used", row.limit() == 0 ? "—" : used + "/" + row.limit(), height - 29);
            if (row.limit() > 0) bar(height - 15, (double) used / row.limit());
        }

        void counters(Row row) {
            int step = (height - 17) / 15;
            amount("pulls", row.pulses(), 6);
            amount("blocked", row.signalBlocked(), 6 + step);
            amount("skipped", row.deferred(), 6 + 2 * step);
            amount("handler", row.unavailable(), 6 + 3 * step);
            amount("no_input", row.empty(), 6 + 4 * step);
            amount("filter", row.excluded(), 6 + 5 * step);
            amount("no_route", row.noRoute(), 6 + 6 * step);
            line(text("item_counts"), 6 + 7 * step, StationUi.WARNING);
            amount("offered", row.offered(), 6 + 8 * step);
            amount("tried", row.attempted(), 6 + 9 * step);
            amount("here", row.accepted(), 6 + 10 * step);
            amount("others", row.elsewhere(), 6 + 11 * step);
            line(text("offers"), 6 + 12 * step, StationUi.WARNING);
            amount("filter", row.receiverExcluded(), 6 + 13 * step);
            amount("declined", row.refused(), 6 + 14 * step);
        }
    }
}
