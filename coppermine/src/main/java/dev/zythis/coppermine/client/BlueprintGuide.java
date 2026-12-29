package dev.zythis.coppermine.client;

import dev.zythis.coppermine.Blueprints;
import dev.zythis.coppermine.ConstructionPlan;
import dev.zythis.coppermine.WorkshopLot;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/** The world is the progress bar. Read loaded client cells only and never place preview blocks. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class BlueprintGuide {
    private record Work(ConstructionPlan.Cell cell, BlockPos pos, boolean replace) {}
    private static CompoundTag current;
    private static ConstructionPlan plan;
    private static Direction facing;
    private static List<ConstructionPlan.Cell> cells;
    private static final List<Work> work = new ArrayList<>();
    private static BlockPos corner;
    private static AABB footprint;
    private static long scanned;
    private static String hint;
    private static WorkshopLot lot;
    private static boolean showing;

    private BlueprintGuide() {}

    public static void receive(CompoundTag ticket) {
        current = ticket;
        lot = null;
        corner = null;
        facing = null;
        showing = false;
        work.clear();
        var level = Minecraft.getInstance().level;
        plan = ticket.isEmpty() || level == null ? null : ConstructionPlan.read(level, ticket);
    }

    @SubscribeEvent static void logout(ClientPlayerNetworkEvent.LoggingOut event) { receive(new CompoundTag()); }

    private static boolean anchored() { return current.contains("Ground"); }

    private static boolean locate(Minecraft mc) {
        if (plan == null || mc.level == null || mc.player == null || mc.player.isSpectator()
                || !current.getString("Dimension").equals(mc.level.dimension().location().toString())) return false;
        var hit = mc.hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK ? h.getBlockPos() : null;
        var id = current.getUUID("Copy");
        if (!anchored() && (hit == null || !id.equals(Blueprints.copy(mc.player.getMainHandItem(), mc.player.getUUID()))
                && !id.equals(Blueprints.copy(mc.player.getOffhandItem(), mc.player.getUUID())))) return false;
        var origin = anchored() ? BlockPos.of(current.getLong("Ground")) : hit;
        if (!origin.closerThan(mc.player.blockPosition(), 96) || !mc.level.hasChunkAt(origin)) return false;
        var direction = anchored() ? Direction.byName(current.getString("Facing")) : mc.player.getDirection();
        boolean moved = !origin.equals(corner) || direction != facing;
        if (direction != facing) cells = plan.oriented(direction);
        facing = direction;
        corner = origin;
        long now = mc.level.getGameTime();
        if (moved || now < scanned || now - scanned >= 3) {
            scanned = now;
            work.clear();
            if (moved) {
                footprint = new AABB(origin);
                lot = WorkshopLot.preview(current.getString("Design"), origin, direction);
            }
            for (var cell : cells) {
                var pos = origin.offset(cell.offset());
                if (moved) footprint = footprint.minmax(new AABB(pos));
                if (!mc.level.hasChunkAt(pos) || cell.matches(mc.level, pos)) continue;
                var state = mc.level.getBlockState(pos);
                work.add(new Work(cell, pos, !state.isAir() && !state.canBeReplaced()));
            }
        }
        if (work.isEmpty() && anchored()) return false;
        var focus = hit == null ? null : work.stream().filter(w -> w.pos.getX() == hit.getX() && w.pos.getZ() == hit.getZ())
            .min(java.util.Comparator.comparingInt(w -> Math.abs(w.pos.getY() - hit.getY()))).orElse(null);
        hint = focus == null ? "Blue · add    Gold · replace    Red · clear"
            : "Y " + focus.pos.getY() + "   " + (focus.cell.clearance() ? "Clear passage"
                : (focus.replace ? "Replace with " : "Add ") + focus.cell.label(mc.level.dimensionType().ultraWarm()));
        if (focus != null && focus.pos.getY() >= corner.getY()) {
            int below = work.stream().filter(w -> w.pos.getX() == focus.pos.getX() && w.pos.getZ() == focus.pos.getZ())
                .mapToInt(w -> w.pos.getY()).min().orElse(corner.getY());
            if (below < corner.getY()) hint += "   ·   Dig to Y " + below;
        }
        return true;
    }

    @SubscribeEvent static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        showing = locate(mc);
        if (!showing) return;
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        var type = Sheets.translucentCullBlockSheet();
        var ghost = new WrenchPreviewClient.FadedVertexConsumer(buffers.getBuffer(type), .55f);
        var renderer = mc.getBlockRenderer();
        for (var w : work) {
            var state = w.cell.sample();
            if (state.getRenderShape() != RenderShape.MODEL || !event.getFrustum().isVisible(new AABB(w.pos))) continue;
            pose.pushPose();
            pose.translate(w.pos.getX() + .5, w.pos.getY() + .5, w.pos.getZ() + .5);
            pose.scale(1.009f, 1.009f, 1.009f);
            pose.translate(-.5, -.5, -.5);
            renderer.getModelRenderer().renderModel(pose.last(), ghost, state, renderer.getBlockModel(state),
                w.replace ? 1f : .45f, .86f, w.replace ? .35f : 1f, LightTexture.FULL_BRIGHT,
                OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
            pose.popPose();
        }
        buffers.endBatch(type);
        var lines = buffers.getBuffer(RenderType.lines());
        for (var w : work) {
            var box = new AABB(w.pos).inflate(.012);
            if (!event.getFrustum().isVisible(box)) continue;
            boolean clear = w.cell.clearance();
            LevelRenderer.renderLineBox(pose, lines, box, clear || w.replace ? 1 : .16f,
                clear ? .18f : .78f, clear || w.replace ? .12f : 1f, .78f);
            if (w.pos.getY() < corner.getY()) {
                var surface = w.pos.atY(corner.getY() + 1);
                LevelRenderer.renderLineBox(pose, lines, new AABB(surface).deflate(.34, 0, .34)
                    .contract(0, .93, 0), 1, .65f, .14f, .9f);
            }
        }
        double y = corner.getY() + 1.035;
        LevelRenderer.renderLineBox(pose, lines, new AABB(footprint.minX, y, footprint.minZ, footprint.maxX, y + .025, footprint.maxZ),
            .18f, .91f, .89f, .9f);
        if (lot != null) {
            var area = AABB.of(lot.bounds());
            LevelRenderer.renderLineBox(pose, lines, area, .81f, .48f, .97f, .55f);
            LevelRenderer.renderLineBox(pose, lines,
                new AABB(area.minX - .08, y, area.minZ - .08, area.maxX + .08, y + .06, area.maxZ + .08),
                .91f, .59f, 1f, .95f);
        }
        LevelRenderer.renderLineBox(pose, lines, new AABB(corner).inflate(.03), 1, .88f, .44f, 1);
        for (int i = 0; i < 4; i++) {
            var arrow = new AABB(corner.above()).deflate(.33 + .04 * i, 0, .33 + .04 * i)
                .contract(0, .92, 0).move(i * .38 * facing.getStepX(), .07, i * .38 * facing.getStepZ());
            LevelRenderer.renderLineBox(pose, lines, arrow, .5f, 1, .72f, 1);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    @SubscribeEvent static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (!showing || mc.options.hideGui || mc.screen != null) return;
        var g = event.getGuiGraphics();
        String line = plan.title() + "  ·  " + facing.getName() + "  ·  "
            + (anchored() ? work.size() + " left" : "Use to anchor") + "  ·  Y " + corner.getY();
        if (lot != null) line += "  ·  Violet 9×9 ↑" + lot.height();
        int middle = g.guiWidth() / 2;
        // Reserve the top centre for the pack's block identification tooltip.
        int top = 44;
        int width = Math.min(g.guiWidth() - 16, Math.max(mc.font.width(line), mc.font.width(hint)) + 16);
        g.fill(middle - width / 2, top, middle + width / 2, top + 28, 0xcf0d202d);
        g.drawCenteredString(mc.font, mc.font.plainSubstrByWidth(line, width - 8), middle, top + 4, 0xff99f4ed);
        g.drawCenteredString(mc.font, mc.font.plainSubstrByWidth(hint, width - 8), middle, top + 16, 0xffffda99);
    }
}
