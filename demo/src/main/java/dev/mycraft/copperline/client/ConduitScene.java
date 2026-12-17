package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mycraft.copperline.ConduitMenu;
import dev.mycraft.copperline.CopperlineConduitEntity;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Exploded isometric view. Project the six axes once for both drawing and picking. */
final class ConduitScene {
    private static final Quaternionf VIEW = new Quaternionf().rotationX((float)Math.atan(1 / Math.sqrt(2)))
            .rotateY((float)-Math.PI / 4);
    private static final Direction[] SIDES = Direction.values();
    private final Quaternionf view = new Quaternionf(VIEW);
    private int focus = -1, turns;
    private final int cx, cy, radius, size;
    private final boolean small;
    private static final int[] SIGNS = {-1, 1};
    private final int[] dx = new int[6], dy = new int[6];

    ConduitScene(int cx, int cy, boolean small) {
        this.small = small;
        this.cx = cx;
        this.cy = cy;
        radius = small ? 26 : 52;
        size = small ? 12 : 26;
        project();
    }

    void focus(int face) {
        if (focus == face) return;
        boolean opening = focus < 0;
        focus = face;
        if (!opening && face >= 0) {
            // Keep the current view for visible faces. Reveal hidden faces with a quarter turn.
            var side = SIDES[face];
            if (side.getAxis().isHorizontal()) {
                var axis = new Vector3f(side.getStepX(), 0, side.getStepZ()).rotate(view);
                if (axis.z < 0) turns = Math.floorMod(turns + (axis.x > 0 ? -1 : 1), 4);
            }
            project();
            return;
        }
        turns = 0;
        if (face == Direction.WEST.ordinal()) turns = 1;
        if (face == Direction.NORTH.ordinal()) turns = 2;
        project();
    }

    void turn(int delta) {
        turns = Math.floorMod(turns + delta, 4);
        project();
    }

    private void project() {
        float pitch = (float)Math.atan(1 / Math.sqrt(2));
        view.rotationX(focus == Direction.DOWN.ordinal() ? -pitch : pitch)
                .rotateY((float)(Math.PI * (turns * .5 - .25)));
        for (Direction side : SIDES) {
            Vector3f axis = new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ()).rotate(view);
            if (focus >= 0) {
                int i = side.ordinal();
                dx[i] = Math.round(Math.signum(axis.x) * (small ? 52 : 54));
                dy[i] = Math.round(-Math.signum(axis.y) * (dx[i] == 0 ? (small ? 29 : 62) : (small ? 16 : 32)));
                continue;
            }
            float scale = radius / (float)Math.hypot(axis.x, axis.y);
            // Leave room for the compact compass labels alongside each model.
            dx[side.ordinal()] = small ? Math.round(Math.signum(axis.x) * 29) : Math.round(axis.x * scale);
            dy[side.ordinal()] = Math.round(-axis.y * scale);
        }
    }

    int pick(double x, double y) {
        if (focus >= 0) {
            for (int i = 0; i < 6; i++)
                if (Math.abs(cx + dx[i] - x) <= 20 && Math.abs(cy + dy[i] - y) <= 7) return i;
            // Intersect an orthographic ray with the local unit cube. The nearest face wins.
            float scale = small ? 30 : 62;
            var origin = view.transformInverse(new Vector3f((float)(x-cx)/scale, (float)(cy-y)/scale, 0));
            var ray = view.transformInverse(new Vector3f(0, 0, 1));
            float nearest = Float.POSITIVE_INFINITY;
            int hit = -1;
            for (var side : SIDES) {
                int axis = side.getAxis().ordinal();
                int sign = side.getAxisDirection().getStep();
                if (ray.get(axis)*sign <= 0) continue;
                float t = (sign*.5f-origin.get(axis))/ray.get(axis);
                if (t >= nearest) continue;
                nearest = t;
                hit = side.ordinal();
            }
            if (hit < 0) return -1;
            origin.fma(nearest, ray).absolute();
            return Math.max(origin.x, Math.max(origin.y, origin.z)) <= .501f ? hit : -1;
        }
        for (int i = 0; i < 6; i++) {
            if (Math.abs(cy + dy[i] - y) > size * .8) continue;
            if (Math.abs(cx + dx[i] - x) <= size * .8) return i;
            if (small && Math.abs(cy + dy[i] - y) <= 5) {
                int start = labelX(i);
                if (x >= start && x < start + Minecraft.getInstance().font.width(ConduitScreen.FACES[i])) return i;
            }
        }
        return -1;
    }

    private int labelX(int i) {
        int offset = dx[i] < 0 ? -13 - Minecraft.getInstance().font.width(ConduitScreen.FACES[i]) : 13;
        return cx + dx[i] + offset;
    }

    void draw(GuiGraphics g, ConduitMenu menu, int hover, String target, String status) {
        var mc = Minecraft.getInstance();
        var level = menu.conduit.getLevel();
        if (level == null) return;
        int x = cx - 80, y = cy - 118;
        int half = small ? 38 : 78;
        if (!small) {
            StationUi.rim(g, x, y, 160, 238);
            StationArt.PORTS.draw(g, x + 3, y + 3, 154, 37);
            StationLoop.draw(g::fill, Util.getMillis(), x + 3, y + 3, 154, 37, StationArt.PORTS.sparkColor(), true);
            g.fill(x + 64, y + 12, x + 157, y + 29, 0xec172e2b);
            g.drawCenteredString(mc.font, focus < 0 ? "Port map" : "Block faces", x + 110, y + 17, StationUi.PANEL_TEXT);
            g.fill(x + 3, y + 196, x + 157, y + 235, StationUi.PANEL);
            StationUi.line(g, mc.font, Component.literal(target), x + 9, y + 200, 142, StationUi.WARNING);
            if (focus < 0 && !menu.hasTarget())
                StationUi.line(g, mc.font, Component.literal(status), x + 9, y + 216, 142, StationUi.PANEL_TEXT);
        }
        g.enableScissor(cx - 77, cy - half, cx + 77, cy + half);
        g.fillGradient(cx - 77, cy - half, cx + 77, cy + half, 0xff112526, 0xff21403d);
        for (int a = -72; a <= 72; a += 12) {
            for (int b = -half; b < half; b += 12) g.fill(cx+a, cy+b, cx+a+1, cy+b+1, 0xff486159);
        }
        if (focus >= 0) {
            drawTarget(g, menu, hover);
            g.disableScissor();
            return;
        }
        for (int i = 0; i < 6; i++) {
            for (int step = 0; step < radius; step += 3)
                dot(g, i, step, 1, i == menu.face ? StationUi.COPPER : 0xff557068);
        }
        g.flush();
        var buffers = mc.renderBuffers().bufferSource();
        for (var side : SIDES) {
            int i = side.ordinal();
            var pos = menu.pos.relative(side);
            BlockState block = level.hasChunkAt(pos) ? level.getBlockState(pos) : null;
            int px = cx + dx[i], py = cy + dy[i];
            if (block != null && block.getRenderShape() != RenderShape.INVISIBLE) {
                model(g.pose(), block, px, py, size, buffers, level.getBlockEntity(pos) instanceof CopperlineConduitEntity conduit ? conduit : null);
            } else {
                g.renderOutline(px-size/2, py-size/2, size, size, 0xff587b72);
                g.drawCenteredString(mc.font, ConduitScreen.FACES[i].substring(0, 1), px, py-4, StationUi.SUCCESS);
            }
        }
        model(g.pose(), menu.conduit.getBlockState(), cx, cy, size * 1.35f, buffers, menu.conduit);
        buffers.endBatch();
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        for (int i = 0; i < 6; i++) {
            int px = cx + dx[i], py = cy + dy[i];
            if (i == menu.face || i == hover) {
                int r = small ? 10 : 21;
                int color = i == hover ? StationUi.PAPER_LIGHT : StationUi.WARNING;
                for (int sx : SIGNS) for (int sy : SIGNS) {
                    int u = px + sx*r, v = py + sy*r;
                    g.hLine(u, u - sx*5, v, color);
                    g.vLine(u, v - sy*6, v, color);
                }
            }
        }
        // Show the configured directions, independently of network throughput.
        var port = menu.port();
        if (!menu.conduit.isSideClosed(menu.side())) {
            int step = radius / 5 + (int)(Util.getMillis() % 1100 * radius / 2200);
            if (port.insert) dot(g, menu.face, step, 2, StationUi.WARNING);
            if (port.extract && !ConduitScreen.inputPaused(port)) dot(g, menu.face, radius - step, 2, 0xff78ffde);
        }
        if (small) {
            for (int i = 0; i < 6; i++) {
                int color = i == menu.face ? StationUi.WARNING : StationUi.PANEL_TEXT;
                g.drawString(mc.font, ConduitScreen.FACES[i], labelX(i),
                        cy + dy[i] - 4, color, false);
            }
        }
        g.pose().popPose();
        g.disableScissor();
    }

    /**
     * One block drawn as the port map draws its neighbours, for other adjacency views such as a station's Item sides
     * (#159). Flushes pending GUI geometry first, as the map does.
     */
    static void miniature(GuiGraphics g, BlockState state, int x, int y, float scale) {
        g.flush();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x, y, 100);
        pose.scale(scale, -scale, scale);
        pose.mulPose(VIEW);
        pose.translate(-.5, -.5, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        pose.popPose();
        buffers.endBatch();
    }

    private void dot(GuiGraphics g, int side, int distance, int r, int color) {
        int x = cx + dx[side]*distance/radius, y = cy + dy[side]*distance/radius;
        g.fill(x-r, y-r, x+r, y+r, color);
    }

    private void drawTarget(GuiGraphics g, ConduitMenu menu, int hover) {
        var mc = Minecraft.getInstance();
        var at = menu.pos.relative(menu.side());
        var level = menu.conduit.getLevel();
        int scale = small ? 30 : 62;
        g.flush();
        var buffers = mc.renderBuffers().bufferSource();
        if (level.hasChunkAt(at)) model(g.pose(), level.getBlockState(at), cx, cy, scale, buffers, null);
        buffers.endBatch();
        g.pose().pushPose();
        g.pose().translate(0, 0, 210);
        outline(g, SIDES[focus], scale, StationUi.WARNING);
        if (hover >= 0 && hover != focus) outline(g, SIDES[hover], scale, StationUi.PAPER_LIGHT);
        for (var face : SIDES) {
            int i = face.ordinal(), x = cx + dx[i], y = cy + dy[i];
            boolean active = menu.conduit.configured(menu.domain(), menu.side(), face);
            int ink = i == focus ? StationUi.WARNING : active ? 0xff87ffe3 : StationUi.PANEL_TEXT;
            g.fill(x-20, y-7, x+20, y+7, i == focus ? 0xff226559 : 0xff142d2b);
            g.renderOutline(x-20, y-7, 40, 14, i == hover ? StationUi.PAPER_LIGHT : active || i == focus ? ink : 0xff52776c);
            g.drawCenteredString(mc.font, ConduitScreen.FACES[i], x, y-4, ink);
        }
        g.pose().popPose();
    }

    private void outline(GuiGraphics g, Direction face, int scale, int colour) {
        int axis = face.getAxis().ordinal();
        var normal = new Vector3f(face.getStepX(), face.getStepY(), face.getStepZ());
        boolean hidden = new Vector3f(normal).rotate(view).z < 0;
        var v = new Vector3f();
        for (int sign : SIGNS) for (int edge = 1; edge <= 2; edge++) {
            for (int i = 0; i <= scale; i += hidden ? 4 : 1) {
                v.set(normal).setComponent((axis+edge)%3, sign).setComponent((axis+3-edge)%3, 2f*i/scale-1);
                v.mul(scale*.5f).rotate(view);
                int x = cx + Math.round(v.x), y = cy - Math.round(v.y);
                g.fill(x-1, y-1, x+1, y+1, colour);
            }
        }
    }

    private void model(PoseStack pose, BlockState state, int x, int y, float scale,
                              net.minecraft.client.renderer.MultiBufferSource buffers, CopperlineConduitEntity conduit) {
        pose.pushPose();
        pose.translate(x, y, 100);
        pose.scale(scale, -scale, scale);
        pose.mulPose(view);
        pose.translate(-.5, -.5, -.5);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state, pose, buffers,
                LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        if (conduit != null) ConduitCogRenderer.draw(conduit, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false),
                pose, buffers, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, null);
        pose.popPose();
    }
}
