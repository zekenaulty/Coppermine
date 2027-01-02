package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zythis.coppermine.Blueprints;
import dev.zythis.coppermine.CrushingHouse;
import dev.zythis.coppermine.GardenStep;
import dev.zythis.coppermine.ConstructionPlan;
import dev.zythis.coppermine.WaterMillPlan;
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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Blocks;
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
    private record Work(ConstructionPlan.Cell cell, BlockPos pos, boolean replace, boolean blocked, boolean growing) {}
    private static CompoundTag current;
    private static ConstructionPlan plan;
    private static WaterMillPlan.DriveHints drives;
    private static Direction facing;
    private static List<ConstructionPlan.Cell> cells;
    private static List<BlockPos> beds = List.of();
    private static final List<Work> work = new ArrayList<>();
    private static BlockPos corner;
    private static AABB footprint;
    private static long scanned;
    private static String hint;
    private static WorkshopLot lot;
    private static boolean showing, unloaded;

    private BlueprintGuide() {}

    public static void receive(CompoundTag ticket) {
        current = ticket;
        drives = new WaterMillPlan.DriveHints(ticket);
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
        boolean upgrade = current.getBoolean("MillUpgrade");
        boolean moved = !origin.equals(corner) || direction != facing;
        if (direction != facing) {
            cells = plan.oriented(direction);
            beds = cells.stream().filter(c -> c.symbol() == 'O').map(ConstructionPlan.Cell::offset).toList();
            if (upgrade && current.getInt("Layer") >= 0)
                cells = cells.stream().filter(c -> c.offset().getY() == current.getInt("Layer")).toList();
        }
        facing = direction;
        corner = origin;
        long now = mc.level.getGameTime();
        if (moved || now < scanned || now - scanned >= 3) {
            scanned = now;
            unloaded = false;
            work.clear();
            boolean mill = upgrade && current.getString("Design").equalsIgnoreCase("mill_house");
            if (moved) {
                footprint = new AABB(origin);
                lot = WorkshopLot.preview(current, origin, direction);
            }
            for (var cell : cells) {
                var pos = origin.offset(cell.offset());
                if (moved) footprint = footprint.minmax(new AABB(pos));
                if (!mc.level.hasChunkAt(pos)) {
                    unloaded = true;
                    continue;
                }
                var drive = drives.at(mc.level, lot, pos);
                if (drive != null) {
                    if (!drive.ready()) work.add(new Work(cell, pos, drive.change(), drive.blocked(), false));
                    continue;
                }
                // Inspection historically accepts paving below a missing crop. Show the usable
                // soil instead, including on old sheets, and leave a tilled bed alone.
                if (cell.symbol() == 'O' ? GardenStep.prepared(mc.level, pos)
                        : upgrade ? cell.fitsWorkshop(mc.level, pos, mill)
                        : cell.matches(mc.level, pos)) continue;
                var state = mc.level.getBlockState(pos);
                boolean growing = cell.symbol() == 'C' && GardenStep.at(mc.level, pos.below()) == GardenStep.WAIT;
                boolean swap = upgrade && current.getInt("Target") <= 2
                    && WaterMillPlan.starterCrank(lot, pos, state, current.getString("Design"));
                boolean blocked = upgrade && !state.isAir() && !swap;
                work.add(new Work(cell, pos, upgrade ? swap
                    : !growing && !state.isAir() && !state.canBeReplaced() && !cell.needsCover(mc.level, pos), blocked, growing));
            }
        }
        if (upgrade && work.isEmpty()) {
            hint = unloaded ? "Move closer to check the rest of the workshop"
                : current.getInt("Layer") >= 0 ? "Layer clear · Change layers with Omni-Tool at machine"
                : "Built · Shift + right-click machine with Omni-Tool to check power";
            return true;
        }
        if (work.isEmpty() && anchored()) return false;
        var aimed = hit == null ? null : work.stream().filter(w -> w.pos.getX() == hit.getX() && w.pos.getZ() == hit.getZ())
            .min(java.util.Comparator.comparingInt(w -> Math.abs(w.pos.getY() - hit.getY()))).orElse(null);
        var focus = aimed == null && current.contains("PersonalMill") && work.size() == 1 ? work.getFirst() : aimed;
        var drive = focus == null ? null : drives.at(mc.level, lot, focus.pos);
        if (drive != null && !drive.ready()) {
            hint = "Y " + focus.pos.getY() + "   " + drive.text();
            return true;
        }
        String legend = upgrade ? "Blue · add    Gold · swap crank    Red · check"
            : "Blue · add    Gold · replace    Red · clear";
        if (drives.hasFittings()) legend = "Blue · add    Gold · change    Red · check";
        if (!beds.isEmpty() && hit != null && (focus == null || GardenStep.isBed(focus.cell.symbol()))) {
            for (var bed : beds) {
                var soil = corner.offset(bed);
                if (hit.getX() != soil.getX() || hit.getZ() != soil.getZ() || !mc.level.hasChunkAt(soil)) continue;
                hint = "Y " + soil.getY() + "   " + GardenStep.at(mc.level, soil).hint;
                return true;
            }
        }
        if (focus != null && CrushingHouse.automatic(focus.cell.symbol())) {
            String step = anchored() ? CrushingHouse.automaticGuide(focus.cell.symbol(), mc.level, focus.pos, facing)
                : focus.cell.guide(mc.level, focus.pos);
            hint = "Y " + focus.pos.getY() + "   " + step;
            return true;
        }
        if (focus != null && focus.cell.needsCover(mc.level, focus.pos)) {
            hint = focus.pos.toShortString() + " · " + focus.cell.guide(mc.level, focus.pos);
            return true;
        }
        hint = focus == null ? legend
            : "Y " + focus.pos.getY() + "   " + (focus.blocked ? "Check " + focus.cell.guide(mc.level, focus.pos)
                : focus.cell.clearance() ? "Clear passage"
                : (focus.replace ? "Replace with " : "Add ") + focus.cell.guide(mc.level, focus.pos));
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
        showing = !WorkshopPlanGuide.render(mc, event) && !mc.options.hideGui && locate(mc);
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
            if (w.blocked || w.growing) continue;
            var state = w.cell.sample();
            if (w.cell.clearance() || !event.getFrustum().isVisible(new AABB(w.pos))) continue;
            pose.pushPose();
            pose.translate(w.pos.getX() + .5, w.pos.getY() + .5, w.pos.getZ() + .5);
            pose.scale(1.009f, 1.009f, 1.009f);
            pose.translate(-.5, -.5, -.5);
            // Lift the tilled surface just above a full dirt or paving block.
            if (w.replace && state.is(Blocks.FARMLAND)) pose.translate(0, 1 / 16f, 0);
            if (state.is(Blocks.WATER) && state.getFluidState().isSource()) water(mc, pose, ghost);
            if (state.getRenderShape() == RenderShape.MODEL)
                renderer.getModelRenderer().renderModel(pose.last(), ghost, state, renderer.getBlockModel(state),
                    w.replace ? 1f : .45f, .86f, w.replace ? .35f : 1f, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
            BlueprintParts.render(state, pose, ghost, w.replace);
            pose.popPose();
        }
        buffers.endBatch(type);
        var lines = buffers.getBuffer(RenderType.lines());
        for (var w : work) {
            var box = new AABB(w.pos).inflate(.012);
            if (!event.getFrustum().isVisible(box)) continue;
            boolean clear = w.blocked || w.cell.clearance();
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

    // Fluid blocks have no baked block model. Mark the source without simulating flow.
    private static void water(Minecraft mc, PoseStack pose, VertexConsumer ghost) {
        var sprite = mc.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace("block/water_still"));
        for (int i = 0; i < 4; i++) {
            int x = i < 2 ? 0 : 1, z = i == 1 || i == 2 ? 1 : 0;
            ghost.addVertex(pose.last(), x, 1, z).setColor(55, 145, 255, 255).setUv(sprite.getU(x), sprite.getV(z))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT).setNormal(pose.last(), 0, 1, 0);
        }
    }

    @SubscribeEvent static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.screen != null || WorkshopPlanGuide.hud(mc, event.getGuiGraphics()) || !showing) return;
        var g = event.getGuiGraphics();
        String line = plan.title() + "  ·  " + facing.getName() + "  ·  "
            + (anchored() ? work.size() + " left" : "Use to anchor") + "  ·  Y " + corner.getY();
        if (current.getBoolean("MillUpgrade")) {
            int layer = current.getInt("Layer");
            line = plan.title() + "  ·  " + (layer < 0 ? "All layers" : "Layer " + layer + " at Y " + (corner.getY() + layer))
                + "  ·  " + work.size() + " left";
        } else if (lot != null) line += "  ·  Violet 9×9 ↑" + lot.height();
        int middle = g.guiWidth() / 2;
        // Keep the upgrade guide below the taller workshop tooltip, even as the crosshair
        // moves between the machine and its parts. Leave the centre clear for placement.
        int top = current.getBoolean("MillUpgrade") || current.contains("PersonalMill") ? Math.min(98, g.guiHeight() / 2 - 38) : 44;
        int width = Math.min(g.guiWidth() - 16, Math.max(mc.font.width(line), mc.font.width(hint)) + 16);
        g.fill(middle - width / 2, top, middle + width / 2, top + 28, 0xcf0d202d);
        g.drawCenteredString(mc.font, mc.font.plainSubstrByWidth(line, width - 8), middle, top + 4, 0xff99f4ed);
        g.drawCenteredString(mc.font, mc.font.plainSubstrByWidth(hint, width - 8), middle, top + 16, 0xffffda99);
    }
}
