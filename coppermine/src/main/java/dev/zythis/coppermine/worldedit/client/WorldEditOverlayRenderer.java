package dev.zythis.coppermine.worldedit.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zythis.coppermine.worldedit.common.WorldEditConstants;
import dev.zythis.coppermine.worldedit.common.selection.ConvexSelection;
import dev.zythis.coppermine.worldedit.common.selection.CuboidSelection;
import dev.zythis.coppermine.worldedit.common.selection.PolySelection;
import dev.zythis.coppermine.worldedit.common.selection.SelectionMode;
import dev.zythis.coppermine.worldedit.common.selection.SelectionState;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.opengl.GL11;

/** Selection box and markers, the looked-at block outline and the 16-block grid, drawn through terrain. */
@EventBusSubscriber(modid = WorldEditConstants.MODID, value = Dist.CLIENT)
public final class WorldEditOverlayRenderer {
    private static final float ALPHA = 0.9f;
    private static final float[] BOX = {0.2f, 0.9f, 0.2f};
    private static final float[] POS1 = {0.1f, 0.8f, 0.1f};
    private static final float[] POS2 = {0.9f, 0.2f, 0.2f};
    private static final float[] POLY = {0.9f, 0.85f, 0.2f};
    private static final float[] POLY_EDGE = {0.2f, 0.8f, 0.9f};
    private static final float[] CONVEX = {0.95f, 0.55f, 0.2f};
    private static final float[] CONVEX_EDGE = {0.95f, 0.75f, 0.2f};
    private static final float[] LOOK = {0.0f, 0.0f, 0.0f};
    private static final float[] GRID = {0.2f, 0.6f, 0.9f};
    private static final int GRID_SIZE = 16;
    private static final int GRID_CELLS = 4;

    private WorldEditOverlayRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            return;
        }
        boolean selection = WorldEditClientState.isRenderEnabled();
        boolean look = WorldEditClientState.isLookRenderEnabled();
        boolean grid = WorldEditClientState.isGridRenderEnabled();
        if (!selection && !look && !grid) {
            return;
        }

        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(WorldEditRenderTypes.SEE_THROUGH_LINES);
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        if (selection) {
            renderSelection(pose, lines, WorldEditClientState.getSelection());
        }
        if (look && minecraft.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK) {
            box(pose, lines, new AABB(hit.getBlockPos()), LOOK);
        }
        if (grid) {
            renderGrid(pose, lines, minecraft.player.blockPosition());
        }
        pose.popPose();
        // The small point markers sit inside solid blocks. NO_DEPTH_TEST can
        // inherit terrain depth testing, so disable it for the actual draw.
        boolean depthWasEnabled = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        try {
            RenderSystem.disableDepthTest();
            buffers.endBatch(WorldEditRenderTypes.SEE_THROUGH_LINES);
        } finally {
            if (depthWasEnabled) {
                RenderSystem.enableDepthTest();
            } else {
                RenderSystem.disableDepthTest();
            }
        }
    }

    private static void renderSelection(PoseStack pose, VertexConsumer lines, SelectionState selection) {
        if (selection == null) {
            return;
        }
        if (selection.getMode() == SelectionMode.POLY) {
            PolySelection poly = selection.getPoly();
            renderOutline(pose, lines, poly.getPoints(), poly.getPoints(), poly.isClosed(), poly.isComplete(),
                    poly.isComplete() ? poly.getMin() : null, poly.isComplete() ? poly.getMax() : null, POLY, POLY_EDGE);
        } else if (selection.getMode() == SelectionMode.CONVEX) {
            ConvexSelection convex = selection.getConvex();
            List<BlockPos> hull = convex.getHullPoints();
            renderOutline(pose, lines, convex.getPoints(), hull, convex.isClosed() && hull.size() > 2, convex.isComplete(),
                    convex.isComplete() ? convex.getMin() : null, convex.isComplete() ? convex.getMax() : null,
                    CONVEX, CONVEX_EDGE);
        } else {
            renderCuboid(pose, lines, selection.getCuboid());
        }
    }

    private static void renderCuboid(PoseStack pose, VertexConsumer lines, CuboidSelection selection) {
        BlockPos pos1 = selection.getPos1();
        BlockPos pos2 = selection.getPos2();
        if (selection.isComplete()) {
            BlockPos min = selection.getMin();
            BlockPos max = selection.getMax();
            box(pose, lines, new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1), BOX);
        }
        if (pos1 != null) {
            box(pose, lines, marker(pos1, 0.2), POS1);
        }
        if (pos2 != null) {
            box(pose, lines, marker(pos2, 0.2), POS2);
        }
    }

    /** Point markers, then the edges between hull points at the floor and ceiling of a complete prism. */
    private static void renderOutline(PoseStack pose, VertexConsumer lines, List<BlockPos> points, List<BlockPos> edges,
                                      boolean closed, boolean complete, BlockPos min, BlockPos max,
                                      float[] pointColor, float[] edgeColor) {
        for (BlockPos point : points) {
            box(pose, lines, marker(point, 0.2), pointColor);
        }
        if (edges.size() < 2) {
            return;
        }
        int count = closed ? edges.size() : edges.size() - 1;
        for (int i = 0; i < count; i++) {
            BlockPos a = edges.get(i);
            BlockPos b = edges.get((i + 1) % edges.size());
            if (complete) {
                edge(pose, lines, a, b, min.getY(), edgeColor);
                edge(pose, lines, a, b, max.getY() + 1, edgeColor);
            } else {
                edge(pose, lines, a, b, a.getY() + 0.5, edgeColor);
            }
        }
        if (complete) {
            for (BlockPos corner : edges) {
                line(pose, lines, corner.getX() + 0.5, min.getY(), corner.getZ() + 0.5,
                        corner.getX() + 0.5, max.getY() + 1, corner.getZ() + 0.5, edgeColor);
            }
        }
    }

    private static void edge(PoseStack pose, VertexConsumer lines, BlockPos a, BlockPos b, double y, float[] color) {
        line(pose, lines, a.getX() + 0.5, y, a.getZ() + 0.5, b.getX() + 0.5, y, b.getZ() + 0.5, color);
    }

    private static void renderGrid(PoseStack pose, VertexConsumer lines, BlockPos player) {
        int baseX = Math.floorDiv(player.getX(), GRID_SIZE) * GRID_SIZE;
        int baseY = Math.floorDiv(player.getY(), GRID_SIZE) * GRID_SIZE;
        int baseZ = Math.floorDiv(player.getZ(), GRID_SIZE) * GRID_SIZE;
        int minX = baseX - GRID_CELLS * GRID_SIZE;
        int maxX = baseX + (GRID_CELLS + 1) * GRID_SIZE;
        int minZ = baseZ - GRID_CELLS * GRID_SIZE;
        int maxZ = baseZ + (GRID_CELLS + 1) * GRID_SIZE;
        for (int y : new int[] {baseY, baseY + GRID_SIZE}) {
            for (int x = minX; x <= maxX; x += GRID_SIZE) {
                line(pose, lines, x, y, minZ, x, y, maxZ, GRID);
            }
            for (int z = minZ; z <= maxZ; z += GRID_SIZE) {
                line(pose, lines, minX, y, z, maxX, y, z, GRID);
            }
        }
    }

    private static AABB marker(BlockPos pos, double size) {
        Vec3 center = Vec3.atCenterOf(pos);
        return new AABB(center.x - size, center.y - size, center.z - size, center.x + size, center.y + size, center.z + size);
    }

    private static void box(PoseStack pose, VertexConsumer lines, AABB box, float[] color) {
        LevelRenderer.renderLineBox(pose, lines, box, color[0], color[1], color[2], ALPHA);
    }

    private static void line(PoseStack pose, VertexConsumer lines, double x0, double y0, double z0,
                             double x1, double y1, double z1, float[] color) {
        float dx = (float) (x1 - x0);
        float dy = (float) (y1 - y0);
        float dz = (float) (z1 - z0);
        float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (length == 0) {
            return;
        }
        PoseStack.Pose last = pose.last();
        lines.addVertex(last, (float) x0, (float) y0, (float) z0).setColor(color[0], color[1], color[2], ALPHA)
                .setNormal(last, dx / length, dy / length, dz / length);
        lines.addVertex(last, (float) x1, (float) y1, (float) z1).setColor(color[0], color[1], color[2], ALPHA)
                .setNormal(last, dx / length, dy / length, dz / length);
    }
}
