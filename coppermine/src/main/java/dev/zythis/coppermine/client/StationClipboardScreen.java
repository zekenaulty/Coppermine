package dev.zythis.coppermine.client;

import static dev.zythis.coppermine.StationExplorerClipboard.*;

import dev.zythis.coppermine.ConduitPort;
import dev.zythis.coppermine.ProjectTableMenu;
import dev.zythis.coppermine.StationExplorer.Snapshot;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Review one existing rule. Only Apply submits settings, once, against the server's preview. */
final class StationClipboardScreen extends Screen {
    private static final int HEIGHT = 228;
    private static final int[] FIELDS = {PRIORITY, ROUTING, SELF_FEED, CONTROL};
    private final ProjectTableMenu menu;
    private final Snapshot page;
    private final int node, rule;
    private final Runnable resume;
    private final Button[] choices = new Button[FIELDS.length];
    private Button apply, cancel, back;
    private int left, top, wide, selected, waiting = -1;
    private Reply preview;
    private boolean submitted;
    private String result;

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.explorer.clipboard." + key, args);
    }

    StationClipboardScreen(ProjectTableMenu menu, Snapshot page, int node, int rule, Runnable resume) {
        super(text("title"));
        this.menu = menu;
        this.page = page;
        this.node = node;
        this.rule = rule;
        this.resume = resume;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    private Button button(String key, int x, int y, Runnable click) {
        return addRenderableWidget(StationUi.button(text(key), b -> click.run()).bounds(left + x, top + y, 60, 16)
                .tooltip(Tooltip.create(text(key + "_tip"))).build());
    }

    @Override protected void init() {
        wide = Math.min(width - 12, 380);
        left = (width - wide) / 2;
        top = (height - HEIGHT) / 2;
        choices[0] = button("priority", 10, 91, () -> toggle(PRIORITY));
        choices[1] = button("routing", 10, 110, () -> toggle(ROUTING));
        choices[2] = button("self_feed", 10, 129, () -> toggle(SELF_FEED));
        choices[3] = button("control", 10, 148, () -> toggle(CONTROL));
        cancel = button("cancel", 10, 202, this::onClose);
        back = button("back", 10, 202, this::onClose);
        apply = button("apply", wide - 70, 202, this::apply);
        if (waiting < 0) send(0, 0); // A resize must never request a second preview or repeat a write.
        updateButtons();
    }

    private void send(long token, int fields) {
        waiting = 0;
        menu.explorer.edits.clipboard.send(menu.containerId, page.view(), node, rule, token, fields);
    }

    private boolean editable() { return preview != null && !submitted && result == null; }

    private void updateButtons() {
        for (int i = 0; i < choices.length; i++) {
            choices[i].visible = preview != null;
            choices[i].active = editable() && (preview.selectable() & FIELDS[i]) != 0;
            StationUi.select(choices[i], (selected & FIELDS[i]) != 0);
        }
        cancel.visible = !submitted && result == null;
        back.visible = result != null;
        apply.visible = editable();
        apply.active = editable() && selected != 0;
    }

    private void toggle(int field) {
        if (!editable() || (preview.selectable() & field) == 0) return;
        selected ^= field;
        updateButtons();
    }

    private void apply() {
        if (!editable() || selected == 0 || !validMenu()) return;
        submitted = true;
        send(preview.token(), selected);
        updateButtons();
    }

    private boolean validMenu() {
        return minecraft.player != null && minecraft.player.containerMenu == menu && menu.showingSides()
                && menu.front() == page.request().front() && menu.getCarried().isEmpty();
    }

    @Override public void onClose() {
        if (validMenu()) {
            if (submitted && result == null) return;
            if (editable()) send(preview.token(), 0);
            else if (!submitted && (result == null || "timeout".equals(result))) send(CANCEL_PENDING, 0);
        }
        minecraft.popGuiLayer();
        resume.run();
    }

    private boolean matches(Reply reply) {
        if (reply == null || reply.menuId() != menu.containerId || reply.view() != page.view()) return false;
        if (submitted) return reply.status() != Status.PREVIEW && reply.token() == preview.token();
        if (reply.status() == Status.PREVIEW) return reply.token() != 0;
        return reply.status() != Status.APPLIED && reply.token() == 0;
    }

    @Override public void tick() {
        if (!validMenu()) {
            onClose();
            return;
        }
        if (result != null || editable()) return;
        var reply = menu.explorer.edits.clipboard.received();
        if (!matches(reply)) {
            if (++waiting <= 100) return;
            result = submitted ? "unknown" : "timeout";
            preview = null;
        } else if (reply.status() == Status.PREVIEW) {
            preview = reply;
        } else {
            result = reply.status().name().toLowerCase(Locale.ROOT);
            if (reply.status() != Status.APPLIED) preview = null;
        }
        updateButtons();
    }

    private static Component channel(int channel) {
        return channel < 0 ? text("off") : Component.literal(ConduitPort.channelName(channel));
    }

    private static Component value(Settings settings, int field) {
        return switch (field) {
            case PRIORITY -> Component.literal(Integer.toString(settings.priority()));
            case ROUTING -> text(settings.roundRobin() ? "round_robin" : "nearest");
            case SELF_FEED -> text(settings.selfFeed() ? "on" : "off");
            case CONTROL -> Component.literal(settings.control().label());
            default -> throw new IllegalArgumentException();
        };
    }

    private void line(GuiGraphics g, Component label, int row, int color) {
        StationUi.line(g, font, label, left + 10, top + row, wide - 20, color);
    }

    private void comparison(GuiGraphics g) {
        int x = left + 86, column = (wide - 94) / 3;
        StationUi.panel(g, left + 6, top + 73, wide - 12, 95);
        line(g, text("setting"), 78, StationUi.PANEL_TEXT);
        StationUi.line(g, font, text(result == null ? "current" : "before"), x, top + 78, column, StationUi.PANEL_TEXT);
        StationUi.line(g, font, text("copied"), x + column, top + 78, column, StationUi.PANEL_TEXT);
        StationUi.line(g, font, text(result == null ? "proposed" : "saved"), x + 2 * column, top + 78,
                column, StationUi.SUCCESS);
        for (int i = 0; i < choices.length; i++) {
            int field = FIELDS[i], y = choices[i].getY() + 4;
            boolean checked = (selected & field) != 0;
            Component before = value(preview.before(), field), copied = value(preview.copied(), field);
            if (checked) g.drawString(font, "[x]", left + 71, y, StationUi.SUCCESS, false);
            StationUi.line(g, font, before, x, y, column - 2, StationUi.PANEL_TEXT);
            StationUi.line(g, font, copied, x + column, y, column - 2, StationUi.PANEL_TEXT);
            StationUi.line(g, font, checked ? copied : before, x + 2 * column, y, column - 2,
                    checked ? StationUi.SUCCESS : StationUi.PANEL_TEXT);
        }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0xb0000000);
        StationUi.rim(g, left, top, wide, HEIGHT);
        StationUi.cover(g, left + 3, top + 3, wide - 6, HEIGHT - 6);
        line(g, title, 9, StationUi.WARNING);
        var conduit = page.scene().nodes().get(node);
        var entry = conduit.rules().get(rule);
        var machine = page.scene().at(conduit.offset().relative(entry.arm()));
        line(g, text("machine", menu.pos().offset(machine.offset()).toShortString(), machine.model().getBlock().getName()),
                23, StationUi.PANEL_TEXT);
        line(g, text("connection", MachineItemSidePanel.direction(entry.arm()),
                MachineItemSidePanel.direction(entry.target())), 35, StationUi.PANEL_TEXT);
        line(g, text("rule", entry.domain().label(), entry.number() + 1), 47, StationUi.SUCCESS);
        line(g, text("channels", channel(entry.insert()), channel(entry.extract())), 59, StationUi.PANEL_TEXT);
        if (preview != null) comparison(g);
        String status = result != null ? result : submitted ? "saving" : preview == null ? "waiting" : "review";
        StationUi.status(g, font, text(status), left + 10, top + (preview == null ? 95 : 174), wide - 20, 2,
                "applied".equals(result) ? StationUi.SUCCESS : editable() ? StationUi.PANEL_TEXT : StationUi.WARNING);
        super.render(g, mx, my, partial);
    }
}
