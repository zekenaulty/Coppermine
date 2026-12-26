package dev.zythis.coppermine.client;

import com.mojang.math.Axis;
import dev.zythis.coppermine.ConduitDomain;
import dev.zythis.coppermine.ConduitPort;
import dev.zythis.coppermine.ProjectTableMenu;
import dev.zythis.coppermine.StationExplorer.*;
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
    private Button nextRule;
    private Scene scene = new Scene(List.of(), Stop.UNAVAILABLE);
    private Hit selected;
    private Request pending;
    private int ticks, sent, lastUpdate, cardX, viewW, viewH, sceneH, rule, drag = -1;
    private List<FormattedCharSequence> controls = List.of();
    private double startX, startY;
    private long lastClick;
    private boolean moved, waiting = true;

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
    @Override public void onClose() { minecraft.popGuiLayer(); }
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
        add(text("back"), text("back_tip"), width - LEFT - 45, 7, 45, this::onClose);
        add(Component.literal("<"), text("turn_left"), x, y, 18, () -> turn(-1));
        add(Component.literal(">"), text("turn_right"), x + 19, y, 18, () -> turn(1));
        add(Component.literal("-"), text("zoom_out"), x + 39, y, 18, () -> zoom(.8f));
        add(Component.literal("+"), text("zoom_in"), x + 58, y, 18, () -> zoom(1.25f));
        add(text("fit"), text("fit_tip"), x + 78, y, 34, this::home);
        add(text("focus"), text("focus_tip"), x + 114, y, 43, this::focus);
        add(Component.literal("<"), text("previous"), cardX, y, 20, () -> cycle(-1));
        add(Component.literal(">"), text("next"), cardX + CARD - 20, y, 20, () -> cycle(1));
        for (int i = 0; i < SIDES.length; i++) {
            Direction side = SIDES[i];
            faces[i] = add(shortName(side), MachineItemSidePanel.direction(side), cardX + 4 + 21 * i, TOP + 42,
                    20, () -> select(new Hit(selected.offset(), side)));
        }
        nextRule = add(text("rules"), text("rules_tip"), cardX + 5, TOP + 137, CARD - 10, () -> rule++);
        home();
        if (pending == null) refresh();
    }

    private void refresh() {
        sent = ticks;
        pending = menu.explorer.request(menu, branch);
        PacketDistributor.sendToServer(pending);
    }

    @Override public void tick() {
        if (minecraft.player == null || minecraft.player.containerMenu != menu || !menu.showingSides()
                || menu.front() != front || !menu.getCarried().isEmpty()) {
            onClose();
            return;
        }
        ticks++;
        var reply = menu.explorer.received();
        if (pending != null && reply != null && pending.equals(reply.request())) {
            pending = null;
            boolean fit = scene.nodes().isEmpty();
            scene = reply.scene();
            // Stagger viewers that collided on the global scan budget.
            if (scene.stop() == Stop.BUSY) sent += minecraft.player.getRandom().nextInt(10);
            lastUpdate = ticks;
            waiting = false;
            if (scene.at(selected.offset()) == null) {
                select(new Hit(BlockPos.ZERO.relative(branch), branch.getOpposite()));
                fit = true;
            }
            if (fit) home();
        }
        if (ticks - lastUpdate > 60) {
            scene = new Scene(List.of(), Stop.UNAVAILABLE);
            waiting = false;
        }
        if (ticks - sent >= (pending == null ? 20 : 60)) refresh();
    }

    private float centerX() { return LEFT + viewW / 2f; }
    private float centerY() { return TOP + sceneH / 2f; }
    private void home() { camera.home(scene, centerX(), centerY(), viewW - 12, sceneH - 8); }
    private void focus() { camera.focus(selected.offset(), centerX(), centerY(), Math.min(68, viewW / 3f)); }
    private void zoom(float factor) { camera.zoom(centerX(), centerY(), factor); }
    private void turn(int delta) { camera.orbit(selected.offset(), Mth.HALF_PI * delta, 0); }
    private void select(Hit hit) { selected = hit; rule = 0; }

    private void cycle(int delta) {
        if (scene.nodes().isEmpty()) return;
        int index = scene.nodes().indexOf(scene.at(selected.offset()));
        var node = scene.nodes().get(Math.floorMod(index + delta, scene.nodes().size()));
        Direction face = selected.side();
        for (var side : SIDES) if (connected(node, side)) { face = side; break; }
        select(new Hit(node.offset(), face));
        camera.focus(node.offset(), centerX(), centerY(), camera.scale());
    }

    private boolean inside(double x, double y) {
        return x >= LEFT && x < LEFT + viewW && y >= TOP && y < TOP + sceneH;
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
            case GLFW.GLFW_KEY_HOME -> home();
            case GLFW.GLFW_KEY_F -> focus();
            case GLFW.GLFW_KEY_LEFT_BRACKET -> cycle(-1);
            case GLFW.GLFW_KEY_RIGHT_BRACKET -> cycle(1);
            default -> { return super.keyPressed(key, scan, mods); }
        }
        return true;
    }

    private static Component shortName(Direction side) {
        return Component.translatable("gui.coppermine.machine_sides.short." + side.getName());
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        StationUi.rim(g, 3, 2, width - 6, height - 4);
        g.fill(6, 5, width - 6, height - 5, StationUi.EDGE);
        StationUi.line(g, font, text("branch", MachineItemSidePanel.direction(branch)),
                LEFT, 11, 128, StationUi.WARNING);
        var status = waiting ? text("waiting") : text(scene.stop().name().toLowerCase(Locale.ROOT));
        StationUi.line(g, font, status, LEFT + 130, 11, width - 201, StationUi.PANEL_TEXT);
        g.fill(LEFT, TOP, LEFT + viewW, TOP + viewH, 0xff122524);
        StationUi.panel(g, cardX, TOP, CARD, viewH);
        var node = scene.at(selected.offset());
        for (int i = 0; i < faces.length; i++) {
            faces[i].active = node != null;
            StationUi.select(faces[i], selected.side() == SIDES[i]);
        }
        nextRule.visible = false;
        if (node != null) {
            renderScene(g, mx, my);
            inspect(g, node);
        } else {
            StationUi.status(g, font, status, LEFT + 10, TOP + 12, viewW - 20, 4, StationUi.WARNING);
        }
        int y = TOP + sceneH + 2;
        for (var line : controls) {
            g.drawString(font, line, LEFT + 4, y, StationUi.SUCCESS, false);
            y += 10;
        }
        super.render(g, mx, my, partial);
    }

    @Override public void setTooltipForNextRenderPass(Tooltip tip, ClientTooltipPositioner position, boolean focused) {
        // Keep the native delay and keyboard behavior, but leave link details below the face strip readable.
        for (var face : faces) {
            if (face != null && tip == face.getTooltip()) {
                position = (w, h, x, y, tw, th) -> new Vector2i(Math.max(6, cardX - tw - 9),
                        Math.clamp(face.getY() + (face.getHeight() - th) / 2, 6, Math.max(6, h - th - 6)));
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
            // Fixed depth scale keeps even a 32-block span between the card and its labels.
            pose.scale(camera.scale(), -camera.scale(), 3);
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
            outline(g, new Hit(BlockPos.ZERO, branch), StationUi.COPPER);
            outline(g, selected, StationUi.WARNING);
            g.drawCenteredString(font, text("origin", shortName(branch)), Math.round(camera.x()),
                    Math.round(camera.y() - camera.scale() * .84f) - 9, StationUi.WARNING);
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
        var side = selected.side();
        var other = scene.at(node.offset().relative(side));
        var pos = menu.pos().offset(node.offset());
        line(g, node.model().getBlock().getName(), 6, StationUi.WARNING);
        line(g, Component.literal(pos.toShortString()), 17, StationUi.PANEL_TEXT);
        line(g, text("face", MachineItemSidePanel.direction(side)), 30, StationUi.SUCCESS);
        for (int i = 0; i < faces.length; i++) {
            if (connected(node, SIDES[i])) {
                int left = faces[i].getX();
                g.fill(left, TOP + 58, left + 20, TOP + 60, StationUi.WARNING);
            }
        }
        boolean linked = connected(node, side);
        line(g, linked ? other.model().getBlock().getName() : text(node.boundary(side) ? "boundary"
                : node.closed(side) ? "closed" : "no_link"), 65, StationUi.PANEL_TEXT);

        var conduit = node.kind() == Kind.CONDUIT ? node : other;
        Direction arm = conduit == node ? side : side.getOpposite();
        List<Rule> rules = !linked ? List.of() : conduit.rules().stream().filter(r -> r.arm() == arm).toList();
        if (!rules.isEmpty()) {
            int index = Math.floorMod(rule, rules.size());
            var entry = rules.get(index);
            line(g, text("rule", entry.domain().label(), entry.number() + 1), 80, StationUi.SUCCESS);
            line(g, text("target", MachineItemSidePanel.direction(entry.target())), 92, StationUi.PANEL_TEXT);
            flow(g, "insert", entry.domain(), entry.insert(), entry.inFilter(), 106, StationUi.WARNING);
            flow(g, "extract", entry.domain(), entry.extract(), entry.outFilter(), 119, 0xff78ffde);
            nextRule.visible = true;
            nextRule.active = rules.size() > 1;
            nextRule.setMessage(text("cycle", index + 1, rules.size(), conduit.clipped() ? "+" : ""));
        } else if (linked) {
            line(g, text(conduit.clipped() ? "more" : "no_rules"), 83, StationUi.SUCCESS);
        }
        line(g, text("readonly"), viewH - 16, StationUi.SUCCESS);
        g.drawCenteredString(font, text("node", scene.nodes().indexOf(node) + 1, scene.nodes().size()),
                x + (CARD - 10) / 2, height - 21, StationUi.PANEL_TEXT);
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
