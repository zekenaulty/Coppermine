package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.zythis.coppermine.CopperlineConduitBlock;
import dev.zythis.coppermine.OmniTool;
import dev.zythis.coppermine.OmniWrench;
import dev.zythis.coppermine.WrenchTurn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * The wrench's aim preview (#400). While a turn is armed (explicit Wrench mode, or Ctrl held in any mode), the face under
 * the crosshair shows its 3x3 grid, the region you're on, curved arrows for the turn and a translucent ghost of the
 * result. All of it comes from {@link WrenchTurn#plan}, the same plan the server carries out, read without touching the world.
 * Crouching steps through directions instead, and Create machines keep Create's own wrench, so neither shows a preview.
 */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class WrenchPreviewClient {
    private WrenchPreviewClient() {}

    private static final float GHOST_ALPHA = .55f;
    private static final int TURNS = 0x6FE08A, UNCHANGED = 0xE8B34A, REFUSED = 0xE0544A, GRID = 0xFFFFFF;
    /** Arrows swing outside the block so its own faces never hide them. */
    private static final double SWING_RADIUS = .82, FACE_RADIUS = .27, LIFT = .004;

    private record Aim(BlockPos pos, WrenchTurn.Plan plan) {}

    /** The turn a plain click would make right now, or null when no turn is armed or the block points nowhere. */
    static Aim aim(Minecraft mc, LocalPlayer player) {
        var tool = player.getMainHandItem();
        if (!OmniTool.is(tool) || OmniTool.broken(tool) || player.isShiftKeyDown()) return null;
        if (OmniTool.mode(tool) != OmniTool.Mode.WRENCH && !OmniWrench.ctrlDown(player)) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        var pos = hit.getBlockPos();
        var state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof IWrenchable || state.getBlock() instanceof CopperlineConduitBlock) return null;
        var plan = WrenchTurn.plan(state, mc.level, pos, hit.getDirection(), hit.getLocation(), player.getDirection());
        return plan.outcome() == WrenchTurn.Outcome.NOT_DIRECTIONAL ? null : new Aim(pos, plan);
    }

    @SubscribeEvent static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui) return;
        var aim = aim(mc, mc.player);
        if (aim == null) return;
        var plan = aim.plan();
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        if (plan.outcome() == WrenchTurn.Outcome.TURNED && plan.result().getRenderShape() == RenderShape.MODEL) {
            var type = Sheets.translucentCullBlockSheet();
            ghost(mc, pose, new FadedVertexConsumer(buffers.getBuffer(type), GHOST_ALPHA), aim.pos(), plan, type);
            buffers.endBatch(type);
        }
        int color = switch (plan.outcome()) {
            case TURNED -> TURNS;
            case UNCHANGED -> UNCHANGED;
            default -> REFUSED;
        };
        var lines = buffers.getBuffer(RenderType.lines());
        grid(lines, pose.last(), aim.pos(), plan, color);
        arrows(lines, pose.last(), aim.pos(), plan, color);
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    /** The result, drawn a hair larger than the block so it lies over it rather than fighting it. */
    private static void ghost(Minecraft mc, PoseStack pose, VertexConsumer ghost, BlockPos pos, WrenchTurn.Plan plan, RenderType type) {
        // The server settles the turned block against its neighbours (a stair's corner, say) before placing it; so does the ghost.
        var state = Block.updateFromNeighbourShapes(plan.result(), mc.level, pos);
        int tint = mc.getBlockColors().getColor(state, mc.level, pos, 0);
        float red = tint == -1 ? 1 : (tint >> 16 & 0xFF) / 255f, green = tint == -1 ? 1 : (tint >> 8 & 0xFF) / 255f,
            blue = tint == -1 ? 1 : (tint & 0xFF) / 255f;
        var dispatcher = mc.getBlockRenderer();
        pose.pushPose();
        pose.translate(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        pose.scale(1.012f, 1.012f, 1.012f);
        pose.translate(-.5, -.5, -.5);
        // The block's own cell is dark inside a solid block, so the ghost borrows the light in front of the clicked face.
        int light = LevelRenderer.getLightColor(mc.level, pos.relative(plan.basis().normal()));
        dispatcher.getModelRenderer().renderModel(pose.last(), ghost, state, dispatcher.getBlockModel(state), red, green, blue,
            light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
        pose.popPose();
    }

    /** The face's 3x3 grid, faint, with the region under the crosshair outlined in the outcome's colour. */
    private static void grid(VertexConsumer lines, PoseStack.Pose pose, BlockPos pos, WrenchTurn.Plan plan, int color) {
        var b = plan.basis();
        Vec3 n = unit(b.normal()), r = unit(b.right()), u = unit(b.up());
        Vec3 face = Vec3.atCenterOf(pos).add(n.scale(.5 + LIFT));
        for (double cut : new double[]{-1 / 6d, 1 / 6d}) {
            line(lines, pose, face.add(r.scale(cut)).add(u.scale(-.5)), face.add(r.scale(cut)).add(u.scale(.5)), GRID, .35f);
            line(lines, pose, face.add(u.scale(cut)).add(r.scale(-.5)), face.add(u.scale(cut)).add(r.scale(.5)), GRID, .35f);
        }
        var region = plan.region();
        Vec3 centre = face.add(r.scale((region.column - 1) / 3d)).add(u.scale((1 - region.row) / 3d));
        double h = 1 / 6d - .01;
        Vec3 a = centre.add(r.scale(-h)).add(u.scale(h)), c = centre.add(r.scale(h)).add(u.scale(h)),
            d = centre.add(r.scale(h)).add(u.scale(-h)), e = centre.add(r.scale(-h)).add(u.scale(-h));
        line(lines, pose, a, c, color, .95f);
        line(lines, pose, c, d, color, .95f);
        line(lines, pose, d, e, color, .95f);
        line(lines, pose, e, a, color, .95f);
    }

    /**
     * Curved arrows for the turn. An edge region swings the clicked face toward where it goes; the centre circles clockwise
     * on the face; a corner shows its tip and its swing.
     */
    private static void arrows(VertexConsumer lines, PoseStack.Pose pose, BlockPos pos, WrenchTurn.Plan plan, int color) {
        var b = plan.basis();
        var region = plan.region();
        Vec3 middle = Vec3.atCenterOf(pos);
        if (region == WrenchTurn.Region.CENTER) {
            Vec3 face = middle.add(unit(b.normal()).scale(.5 + 2 * LIFT));
            arc(lines, pose, face, unit(b.up()), unit(b.right()), FACE_RADIUS, color);
            return;
        }
        Direction n = b.normal();
        if (region.row != 1) {
            var tip = WrenchTurn.turn(WrenchTurn.Region.values()[region.row * 3 + 1], b);
            arc(lines, pose, middle, unit(n), unit(tip.apply(n)), SWING_RADIUS, color);
        }
        if (region.column != 1) {
            var swing = WrenchTurn.turn(WrenchTurn.Region.values()[3 + region.column], b);
            arc(lines, pose, middle, unit(n), unit(swing.apply(n)), region.row != 1 ? SWING_RADIUS + .12 : SWING_RADIUS, color);
        }
    }

    /** A quarter arc from {@code from} to {@code to} (perpendicular unit vectors) about {@code centre}, with a head at the end. */
    private static void arc(VertexConsumer lines, PoseStack.Pose pose, Vec3 centre, Vec3 from, Vec3 to, double radius, int color) {
        int steps = 12;
        Vec3 last = centre.add(from.scale(radius));
        for (int i = 1; i <= steps; i++) {
            double t = Math.PI / 2 * i / steps;
            Vec3 next = centre.add(from.scale(radius * Math.cos(t))).add(to.scale(radius * Math.sin(t)));
            line(lines, pose, last, next, color, .95f);
            last = next;
        }
        // At the end the arc runs along -from; the head points that way, splayed in and out of the circle.
        double head = Math.min(.14, radius * .45);
        line(lines, pose, last, last.add(from.scale(head)).add(to.scale(head * .7)), color, .95f);
        line(lines, pose, last, last.add(from.scale(head)).add(to.scale(-head * .7)), color, .95f);
    }

    private static void line(VertexConsumer lines, PoseStack.Pose pose, Vec3 a, Vec3 b, int rgb, float alpha) {
        Vec3 n = b.subtract(a).normalize();
        float red = (rgb >> 16 & 0xFF) / 255f, green = (rgb >> 8 & 0xFF) / 255f, blue = (rgb & 0xFF) / 255f;
        lines.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(red, green, blue, alpha).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
        lines.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(red, green, blue, alpha).setNormal(pose, (float) n.x, (float) n.y, (float) n.z);
    }

    private static Vec3 unit(Direction d) { return Vec3.atLowerCornerOf(d.getNormal()); }

    /** Scales every vertex's alpha; the model renderer always writes opaque colours. */
    private record FadedVertexConsumer(VertexConsumer delegate, float alpha) implements VertexConsumer {
        @Override public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor(red, green, blue, Mth.clamp(Math.round(alpha * this.alpha), 0, 255));
            return this;
        }

        @Override public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}
