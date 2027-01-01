package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ConduitDomain;
import dev.zythis.coppermine.ConduitPort;
import dev.zythis.coppermine.ProjectTableMenu;
import dev.zythis.coppermine.StationExplorer.Snapshot;
import dev.zythis.coppermine.StationExplorerSupply;
import dev.zythis.coppermine.StationUpgradeOrder.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import static dev.zythis.coppermine.StationUpgradeOrder.Operation.*;
import static dev.zythis.coppermine.StationUpgradeOrder.State.*;

/** Review a frozen list of physical keys without replacing the placed station menu. */
final class StationUpgradeScreen extends Screen {
    private static final int TOP = 77, STEP = 16;
    private final ProjectTableMenu menu;
    private final Snapshot page;
    private final StationExplorerSupply.Report reading;
    private final Runnable resume;
    private final List<Button> rows = new ArrayList<>();
    private Button install, recover, scene, network, clear, view, consent, previous, next, action, edit, back;
    private List<Group> groups = List.of();
    private boolean totals;
    private int otherFirst;
    private int left, wide, bottom, first, ticks, last, available, room;
    private boolean buying = true, partial, stopping;
    private long selected, eligible, visible;
    private Report index, quote, update, lastReply;
    private Request pending;
    private State error;
    private boolean timedOut;

    static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.upgrades." + key, args);
    }

    StationUpgradeScreen(ProjectTableMenu menu, Snapshot page, StationExplorerSupply.Report reading, Runnable resume) {
        super(text("title"));
        this.menu = menu;
        this.page = page;
        this.reading = reading;
        this.resume = resume;
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    private Button button(String key, int x, int y, int w, Runnable click) {
        return addRenderableWidget(StationUi.button(text(key), b -> click.run()).bounds(left + x, y, w, 16)
                .tooltip(Tooltip.create(text(key + "_tip"))).build());
    }

    @Override protected void init() {
        wide = Math.min(width - 18, 460);
        left = (width - wide) / 2;
        bottom = height - 24;
        back = button("back", wide - 45, 7, 45, this::onClose);
        install = button("install", 0, 26, 46, () -> mode(true));
        recover = button("recover", 48, 26, 52, () -> mode(false));
        scene = button("scene", 106, 26, 46, () -> group(visible));
        network = button("network", 154, 26, 60, () -> group(eligible));
        view = button("totals", 216, 26, 42, this::switchView);
        clear = button("clear", 260, 26, 42, () -> choose(0));
        consent = button("listed", wide - 74, 45, 74, () -> { partial = !partial; refresh(); });
        rows.clear();
        for (int row = 0; row < Math.max(1, (bottom - 52 - TOP) / STEP); row++) {
            int slot = row;
            rows.add(addRenderableWidget(StationUi.button(Component.empty(), b -> toggle(first + slot))
                    .bounds(left, TOP + slot * STEP, wide, STEP).build()));
        }
        first = Math.min(first / rows.size() * rows.size(), lastPage());
        previous = button("previous", 0, bottom, 22, () -> turn(-1));
        next = button("next", 78, bottom, 22, () -> turn(1));
        action = button("preview", wide - 83, bottom, 83, this::act);
        edit = button("edit", wide - 72, bottom, 72, () -> { quote = null; refresh(); });
        if (index == null && pending == null && error == null && !timedOut)
            send(SURVEY, page.cursor(), 0, false);
        refresh();
    }

    private int size() { return index == null ? 0 : totals ? groups.size() : index.survey().rows().size(); }
    private int lastPage() { return size() == 0 ? 0 : (size() - 1) / rows.size() * rows.size(); }
    private boolean live() { return pending != null && pending.operation() == CONFIRM; }
    private boolean editable() { return index != null && !timedOut && pending == null && quote == null && update == null; }

    private void switchView() {
        totals = !totals;
        int old = first;
        first = Math.min(otherFirst / rows.size() * rows.size(), lastPage());
        otherFirst = old;
        refresh();
    }

    private void mode(boolean install) {
        if (!editable() || install == buying) return;
        buying = install;
        choose(0);
        partial = false;
        count();
        refresh();
    }

    private void count() {
        groups = index.survey().groups(buying);
        eligible = visible = 0;
        for (int i = 0; i < index.survey().rows().size(); i++) {
            var row = index.survey().rows().get(i);
            if (!row.eligible(buying)) continue;
            eligible |= 1L << i;
            if (page.scene().at(row.offset()) != null) visible |= 1L << i;
        }
    }

    private void group(long mask) {
        if (!editable() || mask == 0) return;
        int row = Long.numberOfTrailingZeros(mask);
        if (totals) {
            otherFirst = row;
            row = 0;
            while (row < groups.size() && (groups.get(row).mask() & mask) == 0) row++;
        }
        first = Math.min(row / rows.size() * rows.size(), lastPage());
        choose(mask);
    }

    private void choose(long mask) {
        if (!editable()) return;
        selected = mask & eligible;
        error = null;
        refresh();
    }

    private void toggle(int i) {
        if (!editable() || i >= size()) return;
        long mask = totals ? groups.get(i).mask() : eligible & (1L << i);
        if (mask != 0) choose((selected & mask) == mask ? selected & ~mask : selected | mask);
    }

    private void turn(int pages) {
        first = Math.clamp(first + rows.size() * pages, 0, lastPage());
        refresh();
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || size() <= rows.size()) return super.mouseScrolled(x, y, horizontal, vertical);
        turn(vertical < 0 ? 1 : -1);
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key != GLFW.GLFW_KEY_PAGE_UP && key != GLFW.GLFW_KEY_PAGE_DOWN)
            return super.keyPressed(key, scan, mods);
        turn(key == GLFW.GLFW_KEY_PAGE_UP ? -1 : 1);
        return true;
    }

    private void act() {
        if (live()) stop();
        else if (quote != null && pending == null) send(CONFIRM, quote.token(), 0, false);
        else if (editable() && selected != 0 && (index.survey().complete() || partial))
            send(buying ? INSTALL : RECOVER, index.token(), selected, partial);
    }

    private void send(Operation operation, long token, long mask, boolean partial) {
        error = null;
        // Stop belongs to a single attempt. A refused confirmation may leave the
        // selection editable, and a later quote must have its own live Stop button.
        if (operation == CONFIRM) stopping = false;
        last = ticks;
        pending = menu.order.request(menu.containerId, operation, token, mask, partial);
        PacketDistributor.sendToServer(pending);
        refresh();
    }

    private void stop() {
        if (!live() || stopping) return;
        stopping = true;
        // Keep the serial. If the final exchange won the race, its receipt still belongs to us.
        PacketDistributor.sendToServer(menu.order.request(menu.containerId, STOP, pending.token(), 0, false));
        refresh();
    }

    @Override public void onClose() {
        if (live() && !timedOut) {
            stop();
            return;
        }
        minecraft.popGuiLayer();
        resume.run();
    }

    @Override public void tick() {
        if (minecraft.player == null || minecraft.player.containerMenu != menu || !menu.showingSides()
                || menu.front() != page.request().front() || !menu.getCarried().isEmpty()) {
            stop();
            minecraft.popGuiLayer();
            resume.run();
            return;
        }
        if (pending == null) return;
        ticks++;
        var response = menu.order.received();
        if (response == null || response == lastReply || response.serial() != pending.serial()) {
            if (!timedOut && ticks - last > 100) {
                stop();
                timedOut = true;
                refresh();
            }
            return;
        }
        last = ticks;
        lastReply = response;
        timedOut = false;
        if (response.state() == LIST) {
            index = response;
            count();
        } else if (response.state() == QUOTE && response.remaining() == Long.bitCount(selected)) {
            quote = response;
            setFocused(null);
        } else if (live() && response.token() == pending.token()) {
            update = response;
            quote = null;
        } else {
            error = response.state();
            quote = null;
            if (error != MISSING_STAGE && error != NO_SPACE && error != BUSY) index = null;
        }
        if (update == null && response.state() != BUSY) {
            available = response.available();
            room = response.room();
        }
        if (response.state() != WORKING) pending = null;
        refresh();
    }

    private void refresh() {
        boolean editMode = editable();
        boolean show = index != null && !live() && update == null && !timedOut;
        install.visible = recover.visible = network.visible = clear.visible = scene.visible = show;
        view.visible = show;
        view.setMessage(text(totals ? "keys" : "totals"));
        view.setTooltip(Tooltip.create(text(totals ? "keys_tip" : "totals_tip")));
        install.active = recover.active = editMode;
        network.active = editMode && index.survey().complete() && eligible != 0;
        scene.active = editMode && visible != 0;
        clear.active = editMode && selected != 0;
        StationUi.select(install, buying);
        StationUi.select(recover, !buying);
        consent.visible = show && !index.survey().complete();
        consent.active = editMode;
        StationUi.select(consent, partial);
        edit.visible = show && quote != null;
        action.visible = !timedOut && (show || live());
        action.active = live() ? !stopping : edit.visible || editMode && selected != 0
                && (index.survey().complete() || partial);
        String key = live() ? "stop" : edit.visible ? "confirm" : "preview";
        // A second click on Preview can only return to selection, never confirm payment.
        action.setX(left + wide - (edit.visible ? 170 : 83));
        action.setMessage(text(key));
        action.setTooltip(Tooltip.create(text(key + "_tip")));
        back.active = !live() || timedOut;
        previous.visible = next.visible = show && size() > rows.size();
        previous.active = first > 0;
        next.active = first < lastPage();
        for (int i = 0; i < rows.size(); i++) {
            var button = rows.get(i);
            int pos = first + i;
            button.visible = show && pos < size();
            if (button.visible) {
                if (totals) {
                    var group = groups.get(pos);
                    int chosen = group.selected(selected);
                    button.active = editMode && group.mask() != 0;
                    StationUi.select(button, chosen > 0);
                    var tip = Component.empty().append(text("group_tip", group.domain().label(), group.tier(),
                            chosen, group.eligible()));
                    if (button.active) tip.append(text(chosen == group.eligible() ? "remove_group" : "add_group"));
                    button.setTooltip(Tooltip.create(tip));
                    continue;
                }
                var row = index.survey().rows().get(pos);
                button.active = editMode && row.eligible(buying);
                StationUi.select(button, (selected & 1L << pos) != 0);
                var where = menu.pos().offset(row.offset());
                var tip = text("details", where.getX(), where.getY(), where.getZ(),
                        MachineItemSidePanel.direction(row.arm()), row.domain().label(), color(row),
                        row.tier(), status(row), text(row.configured() ? "configured" : "no_rule"), evidence(row));
                button.setTooltip(Tooltip.create(tip));
            }
        }
    }

    private static String color(Row row) {
        return row.color() < 0 ? "—" : ConduitPort.channelName(row.color());
    }

    private String finding(Row row) {
        if (reading == null) return null;
        var focus = reading.focus();
        int input = page.scene().nodes().get(focus.node()).rules().get(focus.rule()).insert();
        return row.finding(reading, input);
    }

    private Component evidence(Row row) {
        String key = finding(row);
        if ("mixed".equals(key)) return text("mixed_tip");
        return key == null ? text("unmeasured") : text("reading",
                Component.translatable("gui.coppermine.explorer.supply." + key));
    }

    private static Component status(Row row) {
        return text(!row.ordinary() ? "host" : row.active() && row.domain() != ConduitDomain.ITEM ? "items_only" : row.unknown() ? "signal" : row.active()
                ? row.eligible(true) ? "active" : "max" : row.tier() > 0 ? "dormant" : "inactive");
    }

    private void line(GuiGraphics g, Component message, int x, int y, int w, int color) {
        StationUi.line(g, font, message, left + x, y, w, color);
    }

    private void entry(GuiGraphics g, Row row, int i) {
        int y = TOP + (i - first) * STEP + 4;
        boolean chosen = (selected & 1L << i) != 0;
        boolean active = rows.get(i - first).active;
        int ink = StationUi.buttonInk(active, chosen);
        var offset = row.offset();
        var marker = chosen ? "x" : row.eligible(buying) ? "·" : "–";
        line(g, Component.literal(marker), 5, y, 9, chosen ? StationUi.WARNING : ink);
        line(g, text("xyz", offset.getX(), offset.getY(), offset.getZ()), 16, y, 64, ink);
        line(g, Component.translatable("gui.coppermine.machine_sides.short." + row.arm().getName()), 81, y, 23, ink);
        line(g, Component.literal(row.domain().label()), 105, y, 38, ink);
        line(g, Component.literal(color(row)), 144, y, 58, ink);
        String tier = chosen ? row.tier() + "→" + (row.tier() + (buying ? 1 : -1)) : String.valueOf(row.tier());
        line(g, Component.literal(tier), 205, y, 25, ink);
        var finding = finding(row);
        boolean full = "limit".equals(finding) || "shared_limit".equals(finding);
        var state = status(row);
        if (row.active() && row.ordinary() && !row.unknown()) {
            if (full) state = text("full");
            else if ("mixed".equals(finding)) state = text("mixed");
        }
        line(g, state, 233, y, wide - 237, (chosen || active) && full ? StationUi.WARNING : ink);
    }

    // Header and key counts share column boundaries at the minimum panel width of 302.
    private static final int[] COLUMNS = {4, 44, 66, 104, 136, 170, 213, 261, 300};

    private void columns(GuiGraphics g, int y, int ink, Component... cells) {
        for (int i = 0; i < cells.length; i++) {
            int x = COLUMNS[i] + (wide - 302) * i / cells.length;
            int end = COLUMNS[i + 1] + (wide - 302) * (i + 1) / cells.length;
            line(g, cells[i], x, y, end - x - 2, ink);
        }
    }

    private static Component number(int value) { return Component.literal(Integer.toString(value)); }

    private void groupEntry(GuiGraphics g, Group group, int i) {
        int chosen = group.selected(selected);
        int ink = StationUi.buttonInk(rows.get(i - first).active, chosen > 0);
        columns(g, TOP + (i - first) * STEP + 4, ink, Component.literal(group.domain().label()), number(group.tier()),
                number(group.eligible()), number(group.fitted()), number(group.active()), number(group.dormant()),
                number(group.excluded()), number(chosen));
    }

    private void list(GuiGraphics g) {
        var survey = index.survey();
        int active = 0, fitted = 0, dormant = 0;
        for (var group : groups) {
            active += group.active();
            fitted += group.fitted();
            dormant += group.dormant();
        }
        int keys = survey.rows().size();
        int allowed = Long.bitCount(eligible);
        int ink = StationUi.PANEL_TEXT;
        line(g, text("summary", keys, active, fitted, dormant), 2, 45, wide - (consent.visible ? 78 : 4), ink);
        line(g, text("coverage", survey.pipes(), allowed, keys - allowed), 2, 56, wide - (consent.visible ? 78 : 4), ink);
        if (totals) {
            columns(g, 67, StationUi.SUCCESS, text("type"), text("tier"), text("eligible"), text("fitted"),
                    text("active"), text("dormant"), text("excluded"), text("chosen"));
        } else {
            line(g, text("offset"), 16, 67, 64, StationUi.SUCCESS);
            line(g, text("arm"), 81, 67, 23, StationUi.SUCCESS);
            line(g, text("type"), 105, 67, 38, StationUi.SUCCESS);
            line(g, text("color"), 144, 67, 58, StationUi.SUCCESS);
            line(g, text("tier"), 205, 67, 25, StationUi.SUCCESS);
            line(g, text("state"), 233, 67, wide - 237, StationUi.SUCCESS);
        }
        if (size() == 0) line(g, text("empty"), 4, TOP + 8, wide - 8, StationUi.WARNING);
        if (previous.visible) StationUi.pageLabel(g, font, first / rows.size(), lastPage() / rows.size() + 1,
                left + 50, bottom + 4, 54, ink);
        if (consent.visible) {
            var missing = Component.empty();
            if (survey.limited()) missing.append(text("cap"));
            if (survey.unloaded()) missing.append(text("unloaded"));
            if (survey.hidden()) missing.append(text("hidden"));
            line(g, missing, 2, bottom - 51, wide - 4, StationUi.WARNING);
        } else if (reading != null) {
            line(g, text(reading.partial() ? "partial_read" : "last_read"), 2, bottom - 51, wide - 4, StationUi.SUCCESS);
        }
        int count = Long.bitCount(selected);
        line(g, text(buying ? "cost" : "returns", count, available, room), 2, bottom - 41, wide - 4,
                count > (buying ? available : room) ? StationUi.WARNING : ink);
        line(g, text("free"), 2, bottom - 31, wide - 4, StationUi.SUCCESS);
        line(g, text("demand"), 2, bottom - 21, wide - 4, StationUi.PANEL_TEXT);
        Component detail = error != null ? message(error) : pending != null ? text("waiting")
                : quote != null ? text("review", count) : text(totals ? "select_groups" : "select");
        line(g, detail, 2, bottom - 11, wide - 4, quote != null || error != null ? StationUi.WARNING : ink);
    }

    private static Component message(State state) {
        return text(state.name().toLowerCase(Locale.ROOT));
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partialTick) {
        StationUi.rim(g, left - 6, 2, wide + 12, height - 4);
        g.fill(left - 3, 5, left + wide + 3, height - 5, StationUi.EDGE);
        line(g, text("branch", MachineItemSidePanel.direction(page.request().branch())), 1, 11, 158, StationUi.PANEL_TEXT);
        boolean show = !timedOut && update == null && !live() && index != null;
        if (show) {
            boolean all = index.survey().complete();
            line(g, text(all ? "complete" : "partial"), 160, 11, wide - 209, all ? StationUi.SUCCESS : StationUi.WARNING);
            list(g);
        } else {
            var status = timedOut ? text("unknown") : update != null ? message(update.state())
                    : error != null ? message(error) : text("waiting");
            StationUi.status(g, font, status, left + 4, TOP, wide - 8, 3, StationUi.WARNING);
            if (update != null && !timedOut) {
                line(g, text("receipt", update.completed(), update.skipped(), update.remaining()),
                        4, TOP + 35, wide - 8, StationUi.PANEL_TEXT);
                line(g, text(buying ? "spent" : "returned", update.completed()),
                        4, TOP + 48, wide - 8, StationUi.SUCCESS);
            }
            if (!live() || timedOut) line(g, text("fresh"), 4, TOP + 68, wide - 8, StationUi.PANEL_TEXT);
        }
        super.render(g, mx, my, partialTick);
        if (show) for (int i = first; i < Math.min(size(), first + rows.size()); i++) {
            if (totals) groupEntry(g, groups.get(i), i);
            else entry(g, index.survey().rows().get(i), i);
        }
    }
}
