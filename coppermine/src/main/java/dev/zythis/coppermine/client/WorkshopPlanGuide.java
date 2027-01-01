package dev.zythis.coppermine.client;

import dev.zythis.coppermine.WorkshopCommission;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector4f;

/** Hints from the issued plan only. The service menu remains the route to a covered port. */
final class WorkshopPlanGuide {
    private WorkshopPlanGuide() {}

    private enum Mark {
        READY("+ Set", 0xff82e8ac), PENDING("? Pending", 0xffffc461),
        MISSING("! Missing", 0xffff8278), CHANGED("* Changed", 0xff81c7ff);

        final String text;
        final int color;
        Mark(String text, int color) { this.text = text; this.color = color; }
    }

    private static Mark mark(CompoundTag row) {
        return switch (row.getString("State")) {
            case "ready" -> Mark.READY;
            case "missing" -> Mark.MISSING;
            case "changed" -> Mark.CHANGED;
            default -> Mark.PENDING;
        };
    }

    static String state(CompoundTag row) { return mark(row).text; }

    // Short, read-only locator from Service. Never use a preview as authority to paste.
    private record Locator(CompoundTag shop, int until) {}
    private static Locator locator;
    private record Sign(float x, float y, Mark mark) {}
    private static final List<Sign> signs = new ArrayList<>();

    static void locate(Minecraft mc, CompoundTag service, CompoundTag entry) {
        if (mc.player == null || mc.level == null || !mc.level.dimension().location().toString().equals(service.getString("Dimension"))) return;
        var snapshot = service.copy();
        var target = new ListTag();
        target.add(entry.copy());
        snapshot.put("Targets", target);
        locator = new Locator(snapshot, mc.player.tickCount + 160);
    }

    private static CompoundTag held(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.player.isSpectator() || mc.options.hideGui) return null;
        var plan = WorkshopCommission.guide(mc.player.getMainHandItem());
        if (plan.isEmpty()) plan = WorkshopCommission.guide(mc.player.getOffhandItem());
        if (locator != null) {
            int left = locator.until - mc.player.tickCount;
            if (left > 0 && left <= 160 && mc.screen == null && (plan.isEmpty() || !mc.options.keyShift.isDown()) &&
                    mc.level.dimension().location().toString().equals(locator.shop.getString("Dimension")))
                return locator.shop;
            locator = null;
        }
        return mc.level.dimension().location().toString().equals(plan.getString("Dimension")) ? plan : null;
    }

    private static CompoundTag focus(Minecraft mc, CompoundTag plan) {
        var rows = plan.getList("Targets", Tag.TAG_COMPOUND);
        if (locator != null) return rows.getCompound(0);
        BlockPos aim = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
            ? hit.getBlockPos() : null;
        CompoundTag first = null;
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i);
            if (aim != null && aim.asLong() == row.getLong("Pos")) return row;
            if (mark(row) != Mark.READY && (first == null || !first.getBoolean("CanPaste") && row.getBoolean("CanPaste")))
                first = row;
        }
        return first;
    }

    static boolean render(Minecraft mc, RenderLevelStageEvent event) {
        signs.clear();
        var plan = held(mc);
        if (plan == null) return false;
        var rows = plan.getList("Targets", Tag.TAG_COMPOUND);
        var focused = focus(mc, plan);
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var type = RenderType.lines();
        boolean all = locator == null && mc.options.keyShift.isDown();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (int i = 0; i < rows.size(); i++) {
            var row = rows.getCompound(i);
            var status = mark(row);
            if (all ? status == Mark.READY : !row.equals(focused)) continue;
            var at = BlockPos.of(row.getLong("Pos"));
            if (!at.closerThan(mc.player.blockPosition(), 96) || !mc.level.hasChunkAt(at)) continue;
            var box = new AABB(at).inflate(.02);
            if (!event.getFrustum().isVisible(box)) continue;
            int c = status.color;
            LevelRenderer.renderLineBox(pose, buffers.getBuffer(type), box,
                ((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f, .95f);
            // Project only server-listed targets. Covers still occlude the actual model and outline.
            var point = new Vector4f((float) (at.getX() + .5 - camera.x), (float) (at.getY() + .5 - camera.y),
                (float) (at.getZ() + .5 - camera.z), 1);
            point.mul(event.getModelViewMatrix()).mul(event.getProjectionMatrix());
            if (point.w > 0 && Math.abs(point.x) < point.w && Math.abs(point.y) < point.w)
                signs.add(new Sign(point.x / point.w, point.y / point.w, status));
        }
        pose.popPose();
        buffers.endBatch(type);
        return true;
    }

    static boolean hud(Minecraft mc, GuiGraphics g) {
        var plan = held(mc);
        if (plan == null) return false;
        for (var sign : signs) {
            int x = Math.round((1 + sign.x) * g.guiWidth() / 2);
            int y = Math.round((1 - sign.y) * g.guiHeight() / 2);
            // Leave the crosshair uncovered.
            if (Math.abs(x - g.guiWidth() / 2) < 12 && Math.abs(y - g.guiHeight() / 2) < 12)
                x = g.guiWidth() / 2 + 13;
            g.fill(x - 5, y - 5, x + 5, y + 6, 0xe0102832);
            g.drawCenteredString(mc.font, sign.mark.text.substring(0, 1), x, y - 4, sign.mark.color);
        }
        var row = focus(mc, plan);
        // Leave room at the right for the pack's minimap, even at 320×240.
        int width = Math.min(g.guiWidth() - 92, 328);
        int left = Math.min((g.guiWidth() - width) / 2, g.guiWidth() - width - 86);
        int top = Math.min(g.guiHeight() / 2 - 79, 74);
        g.fill(left, top, left + width, top + 48, 0xe0102832);
        String heading = plan.getString("Family") + " " + plan.getInt("Stage") + " · " +
            plan.getInt("Configured") + "/" + plan.getInt("Total") + " · " + plan.getString("Job");
        String route = row == null ? plan.getString("Next") :
            state(row) + " · " + row.getString("Purpose") + " → " + row.getString("Destination");
        String next = "Shift · pending   Use in air · Service";
        if (row != null) {
            var pos = BlockPos.of(row.getLong("Pos"));
            boolean aimed = mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && pos.equals(hit.getBlockPos());
            String action = locator != null ? "Marker · Back to Service"
                : aimed && row.getBoolean("CanPaste") ? "Use here · Shift pending"
                : "Use in air · Shift pending";
            next = pos.toShortString() + " · " + action;
        }
        StationUi.line(g, mc.font, Component.literal(heading), left + 6, top + 4, width - 12, StationUi.PANEL_TEXT);
        StationUi.status(g, mc.font, Component.literal(route), left + 6, top + 15, width - 12, 2,
            row == null ? Mark.READY.color : mark(row).color);
        StationUi.line(g, mc.font, Component.literal(next), left + 6, top + 36, width - 12, StationUi.PANEL_TEXT);
        return true;
    }
}
