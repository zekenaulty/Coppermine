package dev.mycraft.copperline.client;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.StationChannels;
import dev.mycraft.copperline.StationChannelsMenu;
import dev.mycraft.copperline.StationSignals;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Channels view (#171). Six face tabs show which faces reach a conduit network. The grid shows the selected face's
 * sixteen channels: lit when the network carries the channel, a gold corner when this station drives it. Below it,
 * the selected channel's levels, the built-in signal bound to it (#162) and its label.
 */
public final class StationChannelsScreen extends StationInventoryScreen<StationChannelsMenu> {
    private static final Face[] TABS = {Face.FRONT, Face.BACK, Face.LEFT, Face.RIGHT, Face.TOP, Face.BOTTOM};
    private static final int TAB_X = 8, TAB_Y = 21, TAB_W = 36, TAB_H = 14;
    private static final int GRID_X = 8, GRID_Y = 38, CELL_W = 54, CELL_H = 15;
    private StationNavigation rail;
    @Override protected StationNavigation navigation() { return rail; }
    private EditBox labelBox;
    private Button saveLabel, signalButton, operateButton, periodDown, periodUp;
    private Face face = Face.FRONT;
    private int channel, shownEndpoint = -1;
    private String shownLabel;

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.mycraft.station_channels." + key, args);
    }
    private static Component colour(int channel) {
        return Component.translatable("color.minecraft." + DyeColor.byId(channel).getName());
    }

    public StationChannelsScreen(StationChannelsMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = 236;
        imageHeight = 246;
        inventoryLabelX = 38;
        inventoryLabelY = 152;
    }

    private void send(int action) {
        if (minecraft != null && minecraft.gameMode != null)
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, action);
    }

    @Override
    protected void init() {
        super.init();
        positionStationInventory();
        initStationInventory();
        rail = StationNavigation.forStation(leftPos - StationNavigation.WIDTH - StationNavigation.GAP, topPos,
            this::addRenderableWidget, () -> menu.getCarried().isEmpty(), menu.navigation(), this::send);
        signalButton = addRenderableWidget(StationUi.button(text("signal_none"), b -> cycle(1)).bounds(leftPos + 9, topPos + 116, 112, 14).build());
        operateButton = addRenderableWidget(StationUi.button(text("operate.press"), b -> PacketDistributor.sendToServer(
            new StationChannelsMenu.Operate(menu.containerId, endpoint()))).bounds(leftPos + 126, topPos + 116, 60, 14).build());
        periodDown = addRenderableWidget(StationUi.button(Component.literal("-"), b -> adjustPeriod(-1)).bounds(leftPos + 126, topPos + 116, 14, 14).build());
        periodUp = addRenderableWidget(StationUi.button(Component.literal("+"), b -> adjustPeriod(1)).bounds(leftPos + 172, topPos + 116, 14, 14).build());
        labelBox = addRenderableWidget(new EditBox(font, leftPos + 9, topPos + 134, 150, 12, text("label_field")));
        labelBox.setMaxLength(StationChannels.LABEL_LENGTH);
        labelBox.setHint(text("label_hint"));
        saveLabel = addRenderableWidget(StationUi.button(text("save"), b -> commit()).bounds(leftPos + 163, topPos + 133, 66, 14).build());
        shownEndpoint = -1;
        sync();
    }

    private int endpoint() { return StationChannels.index(face, channel); }

    private void commit() {
        var typed = labelBox.getValue();
        if (typed.strip().equals(menu.label(face, channel))) return;
        PacketDistributor.sendToServer(new StationChannelsMenu.Label(menu.containerId, endpoint(), typed));
        labelBox.setFocused(false);
        setFocused(null);
    }

    /** What is on an endpoint as a {@link StationChannelsMenu.Bind} code: a signal's id, a control's or an input's code, or -1. */
    private int codeAt(int endpoint) {
        var role = menu.signal(endpoint);
        if (role != null) return role.ordinal();
        var control = menu.control(endpoint);
        if (control != null) return control.code();
        var in = menu.input(endpoint);
        return in == null ? -1 : in.code();
    }
    /** The control on the selected endpoint, by its output or one of its inputs, or null. */
    private StationChannelsMenu.ControlView part() {
        var control = menu.control(endpoint());
        if (control != null) return control;
        var in = menu.input(endpoint());
        return in == null ? null : in.control();
    }
    /** The timed part on the selected endpoint, by its output or an input, or null. */
    private StationChannelsMenu.ControlView timer() {
        var part = part();
        return part != null && part.timed() ? part : null;
    }
    /** Steps the selected part's period: finer below a second, coarser above. Shift steps ten times as far. */
    private void adjustPeriod(int direction) {
        var timer = timer();
        if (timer == null) return;
        int period = timer.period();
        int step = period < 20 || period == 20 && direction < 0 ? 1 : period < 200 || period == 200 && direction < 0 ? 5
            : period < 1200 || period == 1200 && direction < 0 ? 20 : 200;
        if (hasShiftDown()) step *= 10;
        int next = Math.clamp(period + direction * step, dev.mycraft.copperline.StationControls.MIN_PERIOD, dev.mycraft.copperline.StationControls.MAX_PERIOD);
        if (next != period) PacketDistributor.sendToServer(new StationChannelsMenu.Configure(menu.containerId, endpoint(), next));
    }
    /** A period as ticks under a second, then seconds, then minutes. */
    static String period(int ticks) {
        if (ticks < 20) return ticks + "t";
        if (ticks < 1200) return ticks % 20 == 0 ? ticks / 20 + "s" : String.format(java.util.Locale.ROOT, "%.1fs", ticks / 20f);
        int seconds = ticks / 20;
        return seconds % 60 == 0 ? seconds / 60 + "m" : seconds / 60 + "m" + seconds % 60 + "s";
    }

    /** Steps the selected endpoint through nothing, the built-in signals this station offers and its installed controls. */
    private void cycle(int step) {
        var codes = new ArrayList<Integer>();
        codes.add(-1);
        for (var role : StationSignals.Role.values()) if (menu.offers(role)) codes.add(role.ordinal());
        for (var control : menu.controls()) codes.add(control.code());
        for (var control : menu.controls()) for (int slot = 0; slot < control.kind().inputs; slot++) codes.add(control.inputCode(slot));
        int at = codes.indexOf(codeAt(endpoint()));
        PacketDistributor.sendToServer(new StationChannelsMenu.Bind(menu.containerId, endpoint(), codes.get(Math.floorMod(at + step, codes.size()))));
    }

    private static Component controlName(StationChannelsMenu.ControlView control) {
        return text("control." + control.kind().key(), control.number());
    }
    /** The lang key of one input: a timer's hold, a latch's set or reset, or another part's input. */
    private static String inputKey(StationChannelsMenu.InputView in) {
        return "control." + switch (in.control().kind()) {
            case TIMER -> "timer_hold";
            case LATCH -> in.slot() == 0 ? "latch_set" : "latch_reset";
            default -> in.control().kind().key() + "_in";
        };
    }
    private static Component inputName(StationChannelsMenu.InputView in) {
        return text(inputKey(in), in.control().number());
    }
    /** The short name shown on a cell that has no label. */
    private Component shortName(int endpoint) {
        var role = menu.signal(endpoint);
        if (role != null) return text("role." + role.key());
        var control = menu.control(endpoint);
        if (control != null) return controlName(control);
        var in = menu.input(endpoint);
        return in == null ? null : inputName(in);
    }
    private Component signalName(int endpoint) {
        var role = menu.signal(endpoint);
        if (role != null) return text(role.input ? "signal_in" : "signal_out", text("role." + role.key()));
        var control = menu.control(endpoint);
        if (control != null) return text("signal_control", controlName(control));
        var in = menu.input(endpoint);
        return in == null ? text("signal_none") : text("signal_in", inputName(in));
    }

    private void sync() {
        rail.sync();
        signalButton.setMessage(signalName(endpoint()));
        var control = menu.control(endpoint());
        var timer = timer();
        operateButton.visible = control != null && control.kind().operable();
        periodDown.visible = periodUp.visible = timer != null;
        if (timer != null) {
            periodDown.active = timer.period() > dev.mycraft.copperline.StationControls.MIN_PERIOD;
            periodUp.active = timer.period() < dev.mycraft.copperline.StationControls.MAX_PERIOD;
        }
        if (operateButton.visible) {
            var kind = control.kind();
            boolean button = kind == dev.mycraft.copperline.StationControls.Kind.BUTTON;
            operateButton.setMessage(text(button ? "operate.press" : kind != dev.mycraft.copperline.StationControls.Kind.LEVER ? "operate.flip"
                : control.on() ? "operate.off" : "operate.on"));
            operateButton.active = !button || !control.on();
        }
        // Keep what the player is typing; follow the selection and the server's label otherwise.
        var label = menu.label(face, channel);
        if (shownEndpoint != endpoint() || !labelBox.isFocused() && !label.equals(shownLabel)) {
            shownEndpoint = endpoint();
            shownLabel = label;
            labelBox.setValue(label);
        }
        saveLabel.active = !labelBox.getValue().strip().equals(label);
    }

    @Override protected void containerTick() { super.containerTick(); sync(); }
    @Override public List<Rect2i> capabilityAreas() {
        return withStationInventoryArea(rail == null ? List.of() : rail.areas());
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (labelBox != null && labelBox.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) { commit(); return true; }
            if (key != GLFW.GLFW_KEY_ESCAPE && (labelBox.keyPressed(key, scan, mods) || labelBox.canConsumeInput())) return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 1 && signalButton.isMouseOver(x, y)) {
            signalButton.playDownSound(minecraft.getSoundManager());
            cycle(-1);
            return true;
        }
        if (button == 0) {
            int tab = tabAt(x, y), cell = cellAt(x, y);
            if (tab >= 0 || cell >= 0) {
                if (tab >= 0) face = TABS[tab];
                if (cell >= 0) channel = cell;
                labelBox.setFocused(false);
                setFocused(null);
                sync();
                return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }

    private int tabAt(double x, double y) {
        for (int i = 0; i < TABS.length; i++) {
            int tx = leftPos + TAB_X + i * (TAB_W + 1), ty = topPos + TAB_Y;
            if (x >= tx && x < tx + TAB_W && y >= ty && y < ty + TAB_H) return i;
        }
        return -1;
    }

    private int cellAt(double x, double y) {
        double dx = x - leftPos - GRID_X, dy = y - topPos - GRID_Y;
        if (dx < 0 || dy < 0) return -1;
        int col = (int) (dx / (CELL_W + 1)), row = (int) (dy / (CELL_H + 1));
        if (col > 3 || row > 3 || dx - col * (CELL_W + 1) >= CELL_W || dy - row * (CELL_H + 1) >= CELL_H) return -1;
        return row * 4 + col;
    }

    @Override
    protected void renderBg(GuiGraphics g, float dt, int mx, int my) {
        sync();
        stationFrame(g, StationArt.PORTS);
        rail.render(g, font);
        StationUi.panel(g, leftPos + 5, topPos + 19, 226, 130);
        for (int i = 0; i < TABS.length; i++) {
            var tab = TABS[i];
            int tx = leftPos + TAB_X + i * (TAB_W + 1), ty = topPos + TAB_Y;
            g.fill(tx, ty, tx + TAB_W, ty + TAB_H, tab == face ? 0xff226559 : 0xff142d2b);
            g.renderOutline(tx, ty, TAB_W, TAB_H, tab == face ? StationUi.WARNING : 0xff52776c);
            g.fill(tx + 2, ty + TAB_H - 3, tx + TAB_W - 2, ty + TAB_H - 1, menu.linked(tab) ? StationUi.SUCCESS : 0xff4a4a44);
        }
        boolean linked = menu.linked(face);
        for (int ch = 0; ch < 16; ch++) {
            int cx = leftPos + GRID_X + ch % 4 * (CELL_W + 1), cy = topPos + GRID_Y + ch / 4 * (CELL_H + 1);
            int driven = menu.driven(face, ch), seen = menu.observed(face, ch);
            boolean on = Math.max(driven, seen) > 0;
            g.fill(cx, cy, cx + CELL_W, cy + CELL_H, on ? 0xff2f5642 : 0xff142d2b);
            g.renderOutline(cx, cy, CELL_W, CELL_H, ch == channel ? StationUi.WARNING : 0xff52776c);
            int dye = DyeColor.byId(ch).getTextureDiffuseColor() | 0xff000000;
            g.fill(cx + 3, cy + 3, cx + 12, cy + 12, linked ? dye : dye & 0x60ffffff);
            g.renderOutline(cx + 2, cy + 2, 11, 11, on ? 0xffff4a3a : 0xff3a3a36);
            if (driven > 0) {
                g.hLine(cx + CELL_W - 6, cx + CELL_W - 2, cy + 1, StationUi.WARNING);
                g.vLine(cx + CELL_W - 2, cy + 1, cy + 6, StationUi.WARNING);
            }
            // A foot under the name: blue for an input, copper for a station output, green for an installed control.
            int at = StationChannels.index(face, ch);
            var signal = menu.signal(at);
            int foot = signal != null ? signal.input ? 0xff6fb7e0 : StationUi.COPPER : menu.control(at) != null ? StationUi.SUCCESS
                : menu.input(at) != null ? 0xff6fb7e0 : 0;
            if (foot != 0) g.fill(cx + 15, cy + CELL_H - 2, cx + CELL_W - 2, cy + CELL_H - 1, foot);
        }
        for (var slot : menu.slots) {
            if (slot.isActive() && !isStationInventorySlot(slot)) StationUi.slot(g, leftPos + slot.x, topPos + slot.y);
        }
        renderStationInventory(g);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mx, int my) {
        StationUi.line(g, font, text("heading"), 7, 6, 60, StationUi.INK);
        for (int i = 0; i < TABS.length; i++)
            g.drawCenteredString(font, MachineItemSidePanel.faceName(TABS[i]), TAB_X + i * (TAB_W + 1) + TAB_W / 2, TAB_Y + 2,
                TABS[i] == face ? StationUi.WARNING : StationUi.PANEL_TEXT);
        boolean linked = menu.linked(face);
        for (int ch = 0; ch < 16; ch++) {
            int cx = GRID_X + ch % 4 * (CELL_W + 1), cy = GRID_Y + ch / 4 * (CELL_H + 1);
            var label = menu.label(face, ch);
            var named = shortName(StationChannels.index(face, ch));
            Component name = !label.isEmpty() ? Component.literal(label) : named != null ? named : colour(ch);
            StationUi.line(g, font, name, cx + 15, cy + 3, CELL_W - 18,
                !linked ? 0xff8fa39a : label.isEmpty() ? StationUi.PANEL_TEXT : StationUi.WARNING);
        }
        Component status = !linked ? text("unlinked", MachineItemSidePanel.faceName(face))
            : text("status", colour(channel), menu.observed(face, channel), menu.driven(face, channel));
        StationUi.line(g, font, status, 9, 104, 218, linked ? StationUi.PANEL_TEXT : StationUi.WARNING);
        var timer = timer();
        var control = part();
        if (control != null) {
            if (timer != null) g.drawCenteredString(font, period(timer.period()), 156, 119, StationUi.PANEL_TEXT);
            boolean held = timer != null && timer.held();
            StationUi.line(g, font, text(held ? "short_held" : control.on() ? "short_on" : "short_off"), 191, 119, 36,
                held ? StationUi.WARNING : control.on() ? StationUi.SUCCESS : StationUi.PANEL_TEXT);
        } else StationUi.line(g, font, signalState(), 126, 119, 101, StationUi.PANEL_TEXT);
    }

    /** Beside the signal button: the selected signal's state, or where the pause reads from. */
    private Component signalState() {
        var role = menu.signal(endpoint());
        if (role == StationSignals.Role.PAUSE) return text(menu.paused() ? "state_pausing" : "state_clear");
        if (role != null) return text(menu.lit(role) ? "state_on" : "state_off");
        int pause = menu.endpoint(StationSignals.Role.PAUSE);
        return pause == StationSignals.UNBOUND ? text("pause_block")
            : text("pause_at", MachineItemSidePanel.faceName(StationChannels.face(pause)), colour(pause & 15));
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float dt) {
        super.render(g, mx, my, dt);
        renderTooltip(g, mx, my);
        var lines = new ArrayList<Component>();
        int tab = tabAt(mx, my), cell = cellAt(mx, my);
        if (tab >= 0) {
            var f = TABS[tab];
            lines.add(MachineItemSidePanel.faceName(f));
            lines.add(text(menu.linked(f) ? "tab_linked" : "tab_unlinked"));
        } else if (cell >= 0) {
            var label = menu.label(face, cell);
            lines.add(label.isEmpty() ? colour(cell) : Component.literal(label).append(" · ").append(colour(cell)));
            int at = StationChannels.index(face, cell);
            if (codeAt(at) != -1) lines.add(text("cell_signal", signalName(at)));
            if (!menu.linked(face)) lines.add(text("unlinked", MachineItemSidePanel.faceName(face)));
            else {
                int driven = menu.driven(face, cell), seen = menu.observed(face, cell);
                lines.add(text("network", Math.max(driven, seen)));
                lines.add(text("observed", seen));
                lines.add(text("driven", driven));
            }
            lines.add(text("select"));
        } else if (signalButton.isMouseOver(mx, my)) {
            var signal = menu.signal(endpoint());
            var control = menu.control(endpoint());
            var in = menu.input(endpoint());
            lines.add(signalName(endpoint()));
            lines.add(signal != null ? text("role." + signal.key() + ".tip")
                : control != null ? text("control." + control.kind().key() + ".tip")
                : in != null ? text(inputKey(in) + ".tip", in.control().number()) : text("signal_tip"));
            lines.add(text("signal_cycle"));
            if (menu.controls().isEmpty()) lines.add(text("controls_hint"));
        } else if (operateButton.visible && operateButton.isMouseOver(mx, my)) {
            lines.add(text("operate_tip"));
        } else if (periodDown.visible && (periodDown.isMouseOver(mx, my) || periodUp.isMouseOver(mx, my))) {
            var t = timer();
            if (t != null) lines.add(text(switch (t.kind()) { case EXTENDER -> "period_extend"; case REPEATER -> "period_delay"; default -> "period"; },
                period(t.period()), t.period()));
            lines.add(text("period_tip"));
        } else if (saveLabel.isMouseOver(mx, my)) lines.add(text("save_tip"));
        if (!lines.isEmpty()) g.renderComponentTooltip(font, lines, mx, my);
    }
}
