package dev.zythis.coppermine.client;

import com.mojang.math.Axis;
import dev.zythis.coppermine.ConduitDomain;
import dev.zythis.coppermine.ConduitPort;
import dev.zythis.coppermine.ProjectTableMenu;
import dev.zythis.coppermine.StationUpgradeOrder;
import dev.zythis.coppermine.StationExplorer.*;
import dev.zythis.coppermine.StationExplorerEdit.Apply;
import dev.zythis.coppermine.StationExplorerEdit.Field;
import dev.zythis.coppermine.StationExplorerSupply.Cancel;
import dev.zythis.coppermine.StationExplorerCamera;
import dev.zythis.coppermine.StationExplorerCamera.Hit;
import java.util.List;
import java.util.Locale;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector2i;
import org.joml.Vector3f;
import org.lwjgl.glfw.GLFW;

/** A layer over Item sides. The station menu, selected face and page stay open beneath it. */
final class StationExplorerScreen extends Screen {
    private static final int LEFT = 9, TOP = 28, CARD = 134;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST,
            Direction.UP, Direction.DOWN};
    private final StationExplorerCamera camera = new StationExplorerCamera();
    private final ProjectTableMenu menu;
    private final Direction branch, front;
    private final Button[] faces = new Button[6];
    private Button chooseEdge, follow, start;
    private Button nextRule, edit, to, from, priority, routing, routingMode, decrease, increase, apply, cancel;
    private Button supply, source, counts, again, settings, upgrades;
    private boolean ordering;
    private List<Button> cameraButtons;
    private StationExplorerSupplyPanel watch;
    private Snapshot snapshot;
    private Apply draft, submitted;
    private int submittedAt, noticeUntil;
    private String notice;
    private boolean refreshing;
    private Button clipboard;
    private boolean reviewing;
    private Scene scene = new Scene(List.of(), Stop.UNAVAILABLE);
    private Hit selected;
    private Request pending;
    private long cursor;
    private int edge = -1, via = -1;
    private int ticks, sent, lastSent, lastUpdate, cardX, viewW, viewH, sceneH, rule, drag = -1;
    private List<FormattedCharSequence> controls = List.of();
    private double startX, startY;
    private long lastClick;
    private boolean moved, pageDown, waiting = true;

    private static Component text(String key, Object... args) {
        return Component.translatable("gui.coppermine.explorer." + key, args);
    }

    StationExplorerScreen(ProjectTableMenu menu, Direction branch) {
        super(text("title"));
        this.menu = menu;
        this.branch = branch;
        front = menu.front();
        select(new Hit(BlockPos.ZERO.relative(branch), branch.getOpposite()));
    }

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        stopWatching();
        minecraft.popGuiLayer();
    }
    @Override public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    private Button add(Component label, Component tip, int x, int y, int w, Runnable action) {
        return addRenderableWidget(StationUi.button(label, b -> action.run()).bounds(x, y, w, 16)
                .tooltip(Tooltip.create(tip)).build());
    }

    @Override protected void init() {
        cardX = width - LEFT - CARD;
        viewW = cardX - LEFT - 5;
        viewH = height - TOP - 34;
        // At 320 px the gestures need two lines. Keep the same bounds for drawing and picking.
        controls = font.split(text("controls"), viewW - 8);
        sceneH = viewH - 4 - controls.size() * 10;
        int x = LEFT, y = height - 25;
        int back = width - LEFT - 45;
        chooseEdge = add(text("edge", 1, 1), text("edge_tip"), back - 149, 7, 65, this::nextEdge);
        follow = add(text("follow"), text("follow_tip"), back - 81, 7, 41, () -> travel(false));
        start = add(text("start"), text("start_tip"), back - 37, 7, 34, () -> travel(true));
        add(text("back"), text("back_tip"), back, 7, 45, this::onClose);
        cameraButtons = List.of(
                add(Component.literal("<"), text("turn_left"), x, y, 18, () -> turn(-1)),
                add(Component.literal(">"), text("turn_right"), x + 19, y, 18, () -> turn(1)),
                add(Component.literal("-"), text("zoom_out"), x + 39, y, 18, () -> zoom(.8f)),
                add(Component.literal("+"), text("zoom_in"), x + 58, y, 18, () -> zoom(1.25f)),
                add(text("fit"), text("fit_tip"), x + 78, y, 34, this::home),
                add(text("focus"), text("focus_tip"), x + 114, y, 43, this::focus));
        add(Component.literal("<"), text("previous"), cardX, y, 20, () -> cycle(-1));
        add(Component.literal(">"), text("next"), cardX + CARD - 20, y, 20, () -> cycle(1));
        clipboard = add(text("clipboard.open"), text("clipboard.open_tip"),
                cardX + 73, TOP + 26, 56, () -> beginEdit(true));
        clipboard.visible = false;
        for (int i = 0; i < SIDES.length; i++) {
            Direction side = SIDES[i];
            faces[i] = add(shortName(side), MachineItemSidePanel.direction(side), cardX + 4 + 21 * i, TOP + 42,
                    20, () -> select(new Hit(selected.offset(), side)));
        }
        int left = cardX + 5, right = left + 64;
        nextRule = add(text("rules"), text("rules_tip"), left, TOP + 137, 60, () -> {
            if (draft == null && watch == null) rule++;
        });
        edit = add(text("edit"), text("edit_tip"), right, TOP + 137, 60, () -> beginEdit(false));
        supply = add(text("supply"), text("supply_tip"), left + 84, TOP + 137, 40, this::observe);
        upgrades = add(StationUpgradeScreen.text("open"), StationUpgradeScreen.text("open_tip"),
                left, TOP + viewH - 19, CARD - 10, this::upgrades);
        source = add(text("sources"), text("source_tip"), x, y, 84, () -> {
            if (watch != null) watch.nextSource();
        });
        counts = add(text("counts"), text("counts_tip"), x + 88, y, 69, () -> {
            if (watch != null) watch.counts = !watch.counts;
        });
        settings = add(text("settings"), text("settings_tip"), left, TOP + viewH - 41, 60, this::stopWatching);
        again = add(text("again"), text("again_tip"), right, TOP + viewH - 41, 60, this::observe);
        to = add(text("to"), text("to_tip"), left, TOP + 80, 60, () -> chooseField(Field.TO));
        from = add(text("from"), text("from_tip"), right, TOP + 80, 60, () -> chooseField(Field.FROM));
        priority = add(text("priority"), text("priority_tip"), left + 72, TOP + 80, 52, () -> chooseField(Field.PRIORITY));
        priority.visible = false;
        // The clipboard slot is free during a direct edit. A full row fits either routing name.
        routing = add(text("clipboard.routing"), text("routing_tip"),
                cardX + 73, TOP + 26, 56, () -> chooseField(Field.ROUTING));
        routingMode = add(Component.empty(), text("switch_routing"), left, TOP + 115, CARD - 10, () -> adjust(1));
        routing.visible = routingMode.visible = false;
        decrease = add(Component.literal("-"), text("prev_color"), left, TOP + 115, 18, () -> adjust(-1));
        increase = add(Component.literal("+"), text("next_color"), left + 106, TOP + 115, 18, () -> adjust(1));
        cancel = add(text("cancel"), text("cancel_tip"), left, TOP + 137, 60, () -> draft = null);
        apply = add(text("apply"), text("apply_tip"), right, TOP + 137, 60, this::submit);
        if (draft != null) draftControls();
        home();
        if (ticks == 0 && pending == null) refresh();
    }

    private void upgrades() {
        if (!StationUpgradeOrder.enabled() || !canTravel() || ordering) return;
        var reading = menu.explorer.receivedSupply();
        if (watch == null || reading == null || !watch.focus.equals(reading.focus())
                || reading.cursor() != snapshot.cursor() || !reading.complete()) reading = null;
        // Accept the click even during a routine poll. The server rechecks the exact cursor.
        stopWatching();
        pending = null;
        ordering = true;
        minecraft.pushGuiLayer(new StationUpgradeScreen(menu, snapshot, reading, () -> {
            // A cursor can reopen a page, but its old edit token and observations are spent.
            ordering = false;
            pending = null;
            snapshot = null;
            scene = new Scene(List.of(), Stop.UNAVAILABLE);
            edge = drag = -1;
            notice = null;
            waiting = true;
        }));
    }

    private void refresh() {
        lastSent = sent = ticks;
        pending = menu.explorer.request(menu, branch, cursor, via, watch == null ? null : watch.focus);
        PacketDistributor.sendToServer(pending);
    }

    private boolean canTravel() {
        return snapshot != null && snapshot.cursor() != 0 && draft == null && submitted == null && !refreshing;
    }

    private void travel(boolean reset) {
        if (!canTravel() || (reset ? !scene.continued() : edge < 0)) return;
        stopWatching();
        // Abandon any in-flight read of the old page. Its indices are only meaningful on the
        // cursor we actually displayed. Wait out the same scan cooldown as a regular refresh.
        cursor = reset ? 0 : snapshot.cursor();
        via = reset ? -1 : edge;
        pending = null;
        snapshot = null;
        scene = new Scene(List.of(), Stop.UNAVAILABLE);
        edge = drag = -1;
        notice = null;
        waiting = true;
    }

    @Override public void tick() {
        if (ordering) return;
        if (minecraft.player == null || minecraft.player.containerMenu != menu || !menu.showingSides()
                || menu.front() != front || !menu.getCarried().isEmpty()) {
            onClose();
            return;
        }
        if (reviewing) return;
        ticks++;
        if (submitted != null) {
            var result = menu.explorer.edits.received();
            if (result != null && result.view() == submitted.view()) {
                notice(switch (result.verdict()) {
                    case APPLIED -> switch (submitted.field()) {
                        case TO, FROM -> "applied";
                        case PRIORITY -> "priority_saved";
                        case ROUTING -> "routing_saved";
                    };
                    case STALE -> "stale";
                    case DENIED -> "denied";
                    case BUSY -> "try_again";
                });
            } else if (ticks - submittedAt > 60) notice("unknown");
            else return;
            submitted = null;
            refreshing = true;
            // A scene already in flight predates the write. Respect the server's ten-tick scan interval.
            pending = null;
            sent = Math.max(sent, ticks - 10);
        }
        if (ticks - lastUpdate > 60 && !scene.nodes().isEmpty()) {
            // The pending read can still carry a renewed page cursor. Discard the counters
            // and require a fresh Supply click, but let the matching scene reply through.
            watch = null;
            // Expire the display and proposal even when a late reply arrives on this tick.
            // The opaque page cursor can still ask the server to recheck the entire path.
            if (draft != null || notice == null || ticks >= noticeUntil) notice("expired");
            snapshot = null;
            scene = new Scene(List.of(), Stop.UNAVAILABLE);
            edge = drag = -1;
            waiting = true;
        }
        var reply = menu.explorer.received();
        if (pending != null && reply != null && pending.equals(reply.request())) {
            pending = null;
            refreshing = false;
            if (draft != null && draft.view() != reply.view()) notice("stale");
            if (watch != null && (reply.cursor() != cursor || reply.scene().nodes().isEmpty())) {
                stopWatching();
                notice("watch_lost");
            }
            boolean fit = scene.nodes().isEmpty() && (cursor == 0 || via != -1);
            var pivot = edge < 0 ? null : scene.nodes().get(edge).offset();
            snapshot = reply;
            scene = reply.scene();
            if (scene.stop() == Stop.BUSY) {
                // No scan ran. Keep the requested pivot for a staggered retry, but never renew
                // the lifetime of the old view from a busy response.
                sent += minecraft.player.getRandom().nextInt(10);
            } else {
                if (cursor != 0 && reply.cursor() == 0 && scene.nodes().isEmpty()
                        && (notice == null || ticks >= noticeUntil)) notice("lost");
                cursor = reply.cursor();
                via = -1;
                lastUpdate = ticks;
            }
            waiting = false;
            edge = scene.exits() == 0 ? -1 : Integer.numberOfTrailingZeros(scene.exits());
            // Another machine may have appeared earlier in the list. Preserve the actual pivot.
            if (pivot != null) markEdge(pivot);
            if (!scene.nodes().isEmpty() && (fit || scene.at(selected.offset()) == null)) {
                if (scene.continued()) select(firstLink(scene.nodes().getFirst()));
                else select(new Hit(BlockPos.ZERO.relative(branch), branch.getOpposite()));
                home();
            }
        }
        // The report is a separate payload. It can arrive after its scene and between polls.
        if (watch != null && !watch.update(menu.explorer.receivedSupply(), menu.containerId, cursor, ticks)) {
            watch = null;
            notice("watch_lost");
        }
        // Lag can bunch two reads inside the scan cooldown. Keep the serial for late replies.
        // Retry the read at 20 ticks, then at most once per 60 ticks. Never resend an Apply.
        if (pending != null) {
            if (ticks - lastSent >= (lastSent == sent ? 20 : 60)) {
                lastSent = ticks;
                PacketDistributor.sendToServer(pending);
            }
        } else if (ticks - lastSent >= 10 && ticks - sent >= (refreshing || waiting ? 10 : 20)) refresh();
    }

    private void notice(String key) {
        draft = null;
        notice = key;
        noticeUntil = ticks + 80;
    }

    private record Connection(Node conduit, List<Rule> rules) {}

    private Connection connection(Node node) {
        Direction side = selected.side();
        var conduit = node.kind() == Kind.CONDUIT ? node : scene.at(node.offset().relative(side));
        Direction arm = conduit == node ? side : side.getOpposite();
        return new Connection(conduit, !connected(node, side) ? List.of()
                : conduit.rules().stream().filter(r -> r.arm() == arm).toList());
    }

    private void beginEdit(boolean useClipboard) {
        var node = scene.at(selected.offset());
        if (node == null || snapshot == null || draft != null || submitted != null || refreshing
                || watch != null || reviewing) return;
        var link = connection(node);
        if (link.rules.isEmpty()) return;
        var entry = link.rules.get(Math.floorMod(rule, link.rules.size()));
        int n = scene.nodes().indexOf(link.conduit), r = link.conduit.rules().indexOf(entry);
        if (!snapshot.canEdit(n, r)) return;
        notice = null;
        if (useClipboard) {
            if (!itemOrFluid(entry)) return;
            pending = null;
            drag = -1;
            reviewing = true;
            minecraft.pushGuiLayer(new StationClipboardScreen(menu, snapshot, n, r, () -> {
                // Keep the page cursor and selection, but require a new authoritative view even on Cancel.
                reviewing = false;
                pending = null;
                snapshot = null;
                scene = new Scene(List.of(), Stop.UNAVAILABLE);
                edge = drag = -1;
                waiting = true;
            }));
            return;
        }
        var field = entry.insert() < 0 ? Field.FROM : Field.TO;
        draft = new Apply(menu.containerId, snapshot.view(), n, r, field, current(entry, field));
        draftControls();
    }

    private static boolean itemOrFluid(Rule entry) {
        return entry.domain() == ConduitDomain.ITEM || entry.domain() == ConduitDomain.FLUID;
    }

    private static boolean supportsPriority(Rule entry) {
        return itemOrFluid(entry) && entry.insert() >= 0;
    }

    private static boolean acceptsItems(Rule entry) {
        return entry.domain() == ConduitDomain.ITEM && entry.insert() >= 0;
    }

    private void observe() {
        var node = scene.at(selected.offset());
        if (node == null || !canTravel()) return;
        var link = connection(node);
        if (link.rules.isEmpty()) return;
        var entry = link.rules.get(Math.floorMod(rule, link.rules.size()));
        if (!acceptsItems(entry)) return;
        int n = scene.nodes().indexOf(link.conduit), r = link.conduit.rules().indexOf(entry);
        stopWatching();
        watch = new StationExplorerSupplyPanel(menu.explorer.focus(n, r), ticks);
        // Retire a pending poll so it cannot retry the previous focus.
        pending = null;
        drag = -1;
        notice = null;
    }

    private void stopWatching() {
        if (watch == null) return;
        if (minecraft.player != null && minecraft.player.containerMenu == menu && cursor != 0)
            PacketDistributor.sendToServer(new Cancel(menu.containerId, cursor, watch.focus));
        watch = null;
        pending = null;
    }

    private Rule entry() { return scene.nodes().get(draft.node()).rules().get(draft.rule()); }

    private static int current(Rule entry, Field field) {
        return switch (field) {
            case TO -> entry.insert();
            case FROM -> entry.extract();
            case PRIORITY -> entry.priority();
            case ROUTING -> entry.roundRobin() ? 1 : 0;
        };
    }

    private Component valueName(int value) {
        return switch (draft.field()) {
            case TO, FROM -> Component.literal(ConduitPort.channelName(value));
            case PRIORITY -> Component.literal(value > 0 ? "+" + value : Integer.toString(value));
            case ROUTING -> text(value == 1 ? "clipboard.round_robin" : "clipboard.nearest");
        };
    }

    private void draftControls() {
        boolean showPriority = supportsPriority(entry());
        to.setWidth(showPriority ? 32 : 60);
        from.setX(to.getX() + (showPriority ? 34 : 64));
        from.setWidth(showPriority ? 36 : 60);
        boolean editingPriority = draft.field() == Field.PRIORITY;
        decrease.setTooltip(Tooltip.create(text(editingPriority ? "lower_priority" : "prev_color")));
        increase.setTooltip(Tooltip.create(text(editingPriority ? "raise_priority" : "next_color")));
    }

    private void chooseField(Field field) {
        if (draft == null) return;
        var entry = entry();
        int value = current(entry, field);
        boolean available = switch (field) {
            case TO, FROM -> value >= 0;
            case PRIORITY -> supportsPriority(entry);
            case ROUTING -> entry.supportsRouting();
        };
        if (!available) return;
        draft = new Apply(menu.containerId, draft.view(), draft.node(), draft.rule(), field, value);
        draftControls();
    }

    private void adjust(int delta) {
        if (draft == null) return;
        int value = switch (draft.field()) {
            case TO, FROM -> (draft.value() + delta) & 15;
            case PRIORITY -> Math.clamp(draft.value() + delta, ConduitPort.MIN_PRIORITY, ConduitPort.MAX_PRIORITY);
            case ROUTING -> 1 - draft.value();
        };
        draft = new Apply(menu.containerId, draft.view(), draft.node(), draft.rule(), draft.field(), value);
    }

    private void submit() {
        if (draft == null || snapshot == null || draft.view() != snapshot.view()
                || current(entry(), draft.field()) == draft.value()) return;
        submittedAt = ticks;
        submitted = draft;
        draft = null;
        PacketDistributor.sendToServer(submitted);
    }

    private float centerX() { return LEFT + viewW / 2f; }
    private float centerY() { return TOP + sceneH / 2f; }
    private void home() { camera.home(scene, centerX(), centerY(), viewW - 12, sceneH - 8); }
    private void focus() { camera.focus(selected.offset(), centerX(), centerY(), Math.min(68, viewW / 3f)); }
    private void zoom(float factor) { camera.zoom(centerX(), centerY(), factor); }
    private void turn(int delta) { camera.orbit(selected.offset(), Mth.HALF_PI * delta, 0); }
    private void select(Hit hit) {
        stopWatching();
        draft = null;
        selected = hit;
        rule = 0;
        markEdge(hit.offset());
    }

    private void markEdge(BlockPos offset) {
        for (int i = 0; i < scene.nodes().size(); i++) {
            if ((scene.exits() & 1 << i) != 0 && scene.nodes().get(i).offset().equals(offset)) {
                edge = i;
                return;
            }
        }
    }

    private void nextEdge() {
        if (!canTravel() || edge < 0) return;
        int count = scene.nodes().size();
        for (int i = 1; i < count; i++) {
            int index = (edge + i) % count;
            if ((scene.exits() & 1 << index) != 0) { edge = index; break; }
        }
        var node = scene.nodes().get(edge);
        select(firstLink(node));
        camera.focus(node.offset(), centerX(), centerY(), Math.max(18, camera.scale()));
    }

    private Hit firstLink(Node node) {
        for (var side : SIDES) if (connected(node, side)) return new Hit(node.offset(), side);
        return new Hit(node.offset(), branch.getOpposite());
    }

    private void cycle(int delta) {
        if (scene.nodes().isEmpty()) return;
        int index = scene.nodes().indexOf(scene.at(selected.offset()));
        var node = scene.nodes().get(Math.floorMod(index + delta, scene.nodes().size()));
        select(firstLink(node));
        camera.focus(node.offset(), centerX(), centerY(), camera.scale());
    }

    private boolean inside(double x, double y) {
        return watch == null && x >= LEFT && x < LEFT + viewW && y >= TOP && y < TOP + sceneH;
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!inside(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        camera.zoom((float)x, (float)y, (float)Math.pow(1.16, vertical));
        return true;
    }

    @Override public boolean mouseClicked(double x, double y, int button) {
        if (!inside(x, y) || button > 1) return super.mouseClicked(x, y, button);
        drag = button;
        moved = false;
        startX = x;
        startY = y;
        return true;
    }

    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        if (button != drag) return super.mouseDragged(x, y, button, dx, dy);
        if (!moved && Math.abs(x - startX) + Math.abs(y - startY) < 2) return true;
        moved = true;
        if (button == 0) camera.pan((float)dx, (float)dy);
        else camera.orbit(selected.offset(), (float)dx / 75, (float)dy / 75);
        return true;
    }

    @Override public boolean mouseReleased(double x, double y, int button) {
        if (button != drag) return super.mouseReleased(x, y, button);
        drag = -1;
        if (moved || button != 0 || !inside(x, y)) return true;
        var hit = camera.pick(scene, x, y);
        if (hit != null) {
            long now = Util.getMillis();
            boolean repeated = hit.offset().equals(selected.offset()) && now - lastClick < 300;
            select(hit);
            if (repeated) focus();
            lastClick = now;
        }
        return true;
    }

    @Override public boolean keyPressed(int key, int scan, int mods) {
        switch (key) {
            case GLFW.GLFW_KEY_HOME -> { if (watch == null) home(); }
            case GLFW.GLFW_KEY_F -> { if (watch == null) focus(); }
            case GLFW.GLFW_KEY_LEFT_BRACKET -> cycle(-1);
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> cycle(1);
            case GLFW.GLFW_KEY_PAGE_DOWN -> {
                if (!pageDown) {
                    if (hasShiftDown()) nextEdge(); else travel(false);
                    pageDown = true;
                }
            }
            case GLFW.GLFW_KEY_PAGE_UP -> travel(true);
            default -> { return super.keyPressed(key, scan, mods); }
        }
        return true;
    }

    @Override public boolean keyReleased(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_PAGE_DOWN) pageDown = false;
        return super.keyReleased(key, scan, mods);
    }

    private static Component shortName(Direction side) {
        return Component.translatable("gui.coppermine.machine_sides.short." + side.getName());
    }

    private void header(GuiGraphics g, Component status) {
        int count = Integer.bitCount(scene.exits());
        chooseEdge.visible = count > 1;
        if (chooseEdge.visible) {
            int before = scene.exits() & ((1 << edge) - 1);
            chooseEdge.setMessage(text("edge", Integer.bitCount(before) + 1, count));
        }
        follow.visible = count > 0;
        start.visible = scene.continued();
        chooseEdge.active = follow.active = start.active = canTravel();
        int end = (chooseEdge.visible ? chooseEdge.getX() : follow.visible ? follow.getX()
                : start.visible ? start.getX() : width - LEFT - 45) - 4;
        // On a narrow HUD with all three navigation buttons, give the coverage warning priority.
        int room = end - LEFT - font.width(status) - 6;
        var label = room >= 128 ? text("branch", MachineItemSidePanel.direction(branch)) : text("origin", shortName(branch));
        int left = LEFT;
        if (font.width(label) <= room) {
            StationUi.line(g, font, label, left, 11, room, StationUi.WARNING);
            left += room >= 128 ? 130 : font.width(label) + 6;
        }
        StationUi.line(g, font, status, left, 11, end - left, StationUi.PANEL_TEXT);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        StationUi.rim(g, 3, 2, width - 6, height - 4);
        g.fill(6, 5, width - 6, height - 5, StationUi.EDGE);
        var status = waiting ? text("waiting") : scene.continued() && scene.stop() == Stop.COMPLETE
                ? text("continued") : text(scene.stop().name().toLowerCase(Locale.ROOT));
        header(g, status);
        g.fill(LEFT, TOP, LEFT + viewW, TOP + viewH, 0xff122524);
        StationUi.panel(g, cardX, TOP, CARD, viewH);
        var node = scene.at(selected.offset());
        for (int i = 0; i < faces.length; i++) {
            faces[i].visible = draft == null && watch == null;
            faces[i].active = node != null;
            StationUi.select(faces[i], selected.side() == SIDES[i]);
        }
        nextRule.visible = edit.visible = supply.visible = clipboard.visible = false;
        for (var button : cameraButtons) button.visible = watch == null;
        source.visible = counts.visible = settings.visible = again.visible = watch != null;
        to.visible = from.visible = cancel.visible = apply.visible = draft != null;
        priority.visible = draft != null && supportsPriority(entry());
        routing.visible = draft != null && entry().supportsRouting();
        routingMode.visible = draft != null && draft.field() == Field.ROUTING;
        decrease.visible = increase.visible = draft != null && !routingMode.visible;
        if (node != null) {
            if (watch == null) renderScene(g, mx, my);
            inspect(g, node);
        } else {
            StationUi.status(g, font, status, LEFT + 10, TOP + 12, viewW - 20, 4, StationUi.WARNING);
        }
        upgrades.visible = StationUpgradeOrder.enabled() && !ordering && node != null && canTravel()
                && (notice == null || ticks >= noticeUntil);
        upgrades.setY(watch == null ? TOP + viewH - 19 : height - 25);
        upgrades.setX(cardX + (watch == null ? 5 : 23));
        upgrades.setWidth(CARD - (watch == null ? 10 : 46));
        if (submitted != null) line(g, text("saving"), viewH - 16, StationUi.WARNING);
        else if (notice != null && ticks < noticeUntil)
            line(g, text(notice), viewH - 16, switch (notice) {
                case "applied", "priority_saved", "routing_saved" -> StationUi.SUCCESS;
                default -> StationUi.WARNING;
            });
        else if (node != null && watch == null && !upgrades.visible) line(g, text(draft != null ? "proposal" : refreshing ? "waiting"
                : edit.visible ? "channel" : "readonly"), viewH - 16, StationUi.SUCCESS);
        int y = TOP + sceneH + 2;
        if (watch == null) for (var line : controls) {
            g.drawString(font, line, LEFT + 4, y, StationUi.SUCCESS, false);
            y += 10;
        }
        super.render(g, mx, my, partial);
    }

    @Override public void setTooltipForNextRenderPass(Tooltip tip, ClientTooltipPositioner position, boolean focused) {
        // Keep the native delay and keyboard behavior. Leave all settings and actions on the card readable.
        for (var child : children()) {
            if (child instanceof Button button && button.getX() >= cardX && button.getY() >= TOP
                    && button.getY() < TOP + viewH && tip == button.getTooltip()) {
                position = (w, h, x, y, tw, th) -> new Vector2i(Math.max(6, cardX - tw - 9),
                        Math.clamp(button.getY() + (button.getHeight() - th) / 2, 6, Math.max(6, h - th - 6)));
                break;
            }
        }
        super.setTooltipForNextRenderPass(tip, position, focused);
    }

    private void renderScene(GuiGraphics g, int mx, int my) {
        g.flush();
        g.enableScissor(LEFT, TOP, LEFT + viewW, TOP + sceneH);
        var pose = g.pose();
        pose.pushPose();
        try {
            pose.translate(camera.x(), camera.y(), 110);
            // Later pages are still station-relative. Keep even the farthest rotated model
            // between the background at 0 and the selection outlines at 220.
            int span = 32;
            for (var node : scene.nodes()) span = Math.max(span, node.offset().distManhattan(BlockPos.ZERO));
            pose.scale(camera.scale(), -camera.scale(), 96f / span);
            pose.mulPose(camera.view());
            var buffers = minecraft.renderBuffers().bufferSource();
            for (var node : scene.nodes()) {
                var p = node.offset();
                var state = node.model();
                // Never invoke a remote block entity renderer. Animated-only blocks use a solid placeholder.
                if (state.getRenderShape() != RenderShape.MODEL) state = Blocks.GRAY_CONCRETE.defaultBlockState();
                pose.pushPose();
                try {
                    pose.translate(p.getX() - .5, p.getY() - .5, p.getZ() - .5);
                    minecraft.getBlockRenderer().renderSingleBlock(state, pose, buffers,
                            LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                } finally {
                    pose.popPose();
                }
            }
            buffers.endBatch();
        } finally {
            pose.popPose();
            g.disableScissor();
        }

        g.enableScissor(LEFT, TOP, LEFT + viewW, TOP + sceneH);
        pose.pushPose();
        pose.translate(0, 0, 220);
        try {
            if (!scene.continued()) {
                outline(g, new Hit(BlockPos.ZERO, branch), StationUi.COPPER);
                marker(g, BlockPos.ZERO, text("origin", shortName(branch)), StationUi.WARNING);
            }
            if (edge >= 0) marker(g, scene.nodes().get(edge).offset(), text("marker"), StationUi.SUCCESS);
            outline(g, selected, StationUi.WARNING);
            var hover = inside(mx, my) && drag == -1 ? camera.pick(scene, mx, my) : null;
            if (hover != null && !hover.equals(selected)) outline(g, hover, StationUi.SUCCESS);
            var north = camera.view().transform(new Vector3f(0, 0, -1));
            int x = LEFT + 18, y = TOP + 19;
            g.drawCenteredString(font, shortName(Direction.NORTH), x + Math.round(12 * north.x),
                    y - Math.round(12 * north.y) - 4, StationUi.PANEL_TEXT);
            g.fill(x - 1, y - 1, x + 1, y + 1, StationUi.COPPER);
        } finally {
            pose.popPose();
            g.disableScissor();
        }
    }

    private void marker(GuiGraphics g, BlockPos pivot, Component label, int color) {
        var point = camera.project(new Vector3f(pivot.getX(), pivot.getY(), pivot.getZ()));
        if (!inside(point.x, point.y)) return;
        int half = (font.width(label) + 1) / 2 + 2;
        int x = Mth.clamp(Math.round(point.x), LEFT + half, LEFT + viewW - half);
        int y = Math.round(point.y - camera.scale() * .84f) - 9;
        if (y < TOP + 2) y = Math.round(point.y + camera.scale() * .84f);
        y = Math.min(y, TOP + sceneH - 11);
        g.fill(x - half, y - 1, x + half, y + 9, StationUi.EDGE);
        g.drawCenteredString(font, label, x, y, color);
    }

    private void outline(GuiGraphics g, Hit hit, int color) {
        var pos = hit.offset();
        int axis = hit.side().getAxis().ordinal();
        Vector3f start = null, previous = null;
        for (int i = 0; i <= 4; i++) {
            var corner = new Vector3f().setComponent(axis, .5f * hit.side().getAxisDirection().getStep())
                    .setComponent((axis + 1) % 3, i == 1 || i == 2 ? .5f : -.5f)
                    .setComponent((axis + 2) % 3, i == 2 || i == 3 ? .5f : -.5f);
            var point = i == 4 ? start : camera.project(corner.add(pos.getX(), pos.getY(), pos.getZ()));
            if (previous == null) start = point;
            else {
                float dx = point.x - previous.x, dy = point.y - previous.y;
                g.pose().pushPose();
                g.pose().translate(previous.x, previous.y, 0);
                g.pose().mulPose(Axis.ZP.rotation((float)Math.atan2(dy, dx)));
                g.fill(0, 0, (int)Math.ceil(Math.hypot(dx, dy)), 1, color);
                g.pose().popPose();
            }
            previous = point;
        }
    }

    private boolean connected(Node node, Direction side) {
        var other = scene.at(node.offset().relative(side));
        return other != null && (node.linked(side) || other.linked(side.getOpposite()));
    }

    private void inspect(GuiGraphics g, Node node) {
        int x = cardX + 5;
        if (watch == null || !StationUpgradeOrder.enabled())
            g.drawCenteredString(font, text("node", scene.nodes().indexOf(node) + 1, scene.nodes().size()),
                    x + (CARD - 10) / 2, height - 21, StationUi.PANEL_TEXT);
        if (watch != null) {
            source.active = watch.size() > 1;
            source.setMessage(watch.size() == 0 ? text("sources") : text("source", watch.index + 1, watch.size()));
            counts.active = watch.size() > 0;
            counts.setMessage(text(watch.counts ? "summary" : "counts"));
            again.active = watch.ready();
            watch.render(g, font, scene, menu.pos(), LEFT, TOP, viewW, viewH, cardX, CARD);
            return;
        }
        var side = selected.side();
        var other = scene.at(node.offset().relative(side));
        var pos = menu.pos().offset(node.offset());
        line(g, node.model().getBlock().getName(), 6, StationUi.WARNING);
        line(g, Component.literal(pos.toShortString()), 17, StationUi.PANEL_TEXT);
        if (draft != null) {
            face(g, side, routing.visible);
            line(g, other.model().getBlock().getName(), 42, StationUi.PANEL_TEXT);
            var entry = entry();
            line(g, text("rule", entry.domain().label(), entry.number() + 1), 55, StationUi.SUCCESS);
            line(g, text("target", MachineItemSidePanel.direction(entry.target())), 67, StationUi.PANEL_TEXT);
            to.active = entry.insert() >= 0;
            from.active = entry.extract() >= 0;
            StationUi.select(to, draft.field() == Field.TO);
            StationUi.select(from, draft.field() == Field.FROM);
            StationUi.select(priority, draft.field() == Field.PRIORITY);
            StationUi.select(routing, draft.field() == Field.ROUTING);
            decrease.active = draft.field() != Field.PRIORITY || draft.value() > ConduitPort.MIN_PRIORITY;
            increase.active = draft.field() != Field.PRIORITY || draft.value() < ConduitPort.MAX_PRIORITY;
            int now = current(entry, draft.field());
            apply.active = now != draft.value();
            line(g, text("current", valueName(now)), 101, StationUi.PANEL_TEXT);
            var proposal = text("new", valueName(draft.value()));
            if (routingMode.visible) routingMode.setMessage(proposal);
            else g.drawCenteredString(font, proposal, cardX + CARD / 2, TOP + 119, StationUi.WARNING);
            return;
        }
        for (int i = 0; i < faces.length; i++) {
            if (connected(node, SIDES[i])) {
                int left = faces[i].getX();
                g.fill(left, TOP + 58, left + 20, TOP + 60, StationUi.WARNING);
            }
        }
        boolean linked = connected(node, side);
        line(g, linked ? other.model().getBlock().getName() : text(node.boundary(side) ? "boundary"
                : node.closed(side) ? "closed" : "no_link"), 65, StationUi.PANEL_TEXT);

        var link = connection(node);
        var conduit = link.conduit;
        var rules = link.rules;
        if (!rules.isEmpty()) {
            int index = Math.floorMod(rule, rules.size());
            var entry = rules.get(index);
            line(g, text("rule", entry.domain().label(), entry.number() + 1), 80, StationUi.SUCCESS);
            line(g, text("target", MachineItemSidePanel.direction(entry.target())), 92, StationUi.PANEL_TEXT);
            flow(g, "insert", entry.domain(), entry.insert(), entry.inFilter(), 106, StationUi.WARNING);
            flow(g, "extract", entry.domain(), entry.extract(), entry.outFilter(), 119, 0xff78ffde);
            nextRule.visible = true;
            nextRule.active = rules.size() > 1;
            var cycle = text("cycle", index + 1, rules.size(), conduit.clipped() ? "+" : "");
            edit.visible = snapshot != null && snapshot.canEdit(scene.nodes().indexOf(conduit), conduit.rules().indexOf(entry));
            edit.active = edit.visible && submitted == null && !refreshing;
            clipboard.visible = edit.visible && itemOrFluid(entry);
            clipboard.active = edit.active && !reviewing;
            supply.visible = acceptsItems(entry) && snapshot != null && snapshot.cursor() != 0;
            supply.active = canTravel();
            // Keep Rule and Edit available on the smallest card, with Supply also visible to readers.
            int ruleWidth = edit.visible ? (supply.visible ? 52 : 60) : (supply.visible ? 82 : CARD - 10);
            edit.setX(x + (supply.visible ? 54 : 64));
            edit.setWidth(supply.visible ? 28 : 60);
            nextRule.setWidth(ruleWidth);
            nextRule.setMessage(font.width(cycle) <= ruleWidth - 4 ? cycle
                    : text("cycle_short", index + 1, rules.size(), conduit.clipped() ? "+" : ""));
        } else if (linked) {
            line(g, text(conduit.clipped() ? "more" : "no_rules"), 83, StationUi.SUCCESS);
        }
        face(g, side, clipboard.visible);
    }

    private void face(GuiGraphics g, Direction side, boolean compact) {
        if (compact)
            StationUi.line(g, font, text("clipboard.face", MachineItemSidePanel.direction(side)),
                    cardX + 5, TOP + 30, 66, StationUi.SUCCESS);
        else line(g, text("face", MachineItemSidePanel.direction(side)), 30, StationUi.SUCCESS);
    }

    private void flow(GuiGraphics g, String key, ConduitDomain domain, int channel, Filter filter, int y, int color) {
        var label = channel < 0 ? text("off") : domain == ConduitDomain.ENERGY ? text("on")
                : Component.literal(ConduitPort.channelName(channel));
        line(g, text(key, label, channel < 0 || filter == Filter.NONE ? "" : text(filter.name().toLowerCase(Locale.ROOT))), y, color);
    }

    private void line(GuiGraphics g, Component text, int y, int color) {
        StationUi.line(g, font, text, cardX + 5, TOP + y, CARD - 10, color);
    }
}
