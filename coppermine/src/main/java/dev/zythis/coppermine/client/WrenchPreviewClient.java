package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.zythis.coppermine.CompoundGearboxBlock;
import dev.zythis.coppermine.CopperlineConduitBlock;
import dev.zythis.coppermine.OmniTool;
import dev.zythis.coppermine.OmniWrench;
import dev.zythis.coppermine.WrenchPermission;
import dev.zythis.coppermine.WrenchPreviewState;
import dev.zythis.coppermine.WrenchTurn;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The wrench's aim preview (#400). While a turn is armed (explicit Wrench mode, or Ctrl held in any mode), the face under
 * the crosshair shows its 3x3 grid, the region you're on, curved arrows for the turn and a translucent ghost of the
 * result. The unfitted tool applies the same {@link OmniWrench#preview} plan on the server.
 * A Create machine that keeps Create's own wrench shows the whole face and the result Create's turn will give. Crouching
 * steps through directions or takes a machine apart instead, so it shows nothing.
 */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class WrenchPreviewClient {
    private WrenchPreviewClient() {}

    private static final float GHOST_ALPHA = .55f;
    private static final int TURNS = 0x6FE08A, UNCHANGED = 0xE8B34A, REFUSED = 0xE0544A, GRID = 0xFFFFFF;
    /** Arrows swing outside the block so its own faces never hide them. */
    private static final double SWING_RADIUS = .82, FACE_RADIUS = .27, LIFT = .004;

    /**
     * What a plain click would do: a region's turn ({@code plan} set), or Create's own turn of the whole face ({@code plan}
     * null). {@code result} is the state the click places, settled against the neighbours.
     */
    private record Aim(BlockPos pos, WrenchTurn.Basis basis, WrenchTurn.Plan plan, WrenchTurn.Outcome outcome, BlockState result) {}

    /** The turn a plain click would make right now, or null when no turn is armed or the block points nowhere. */
    static Aim aim(Minecraft mc, LocalPlayer player) {
        var tool = player.getMainHandItem();
        if (!OmniTool.is(tool) || OmniTool.broken(tool) || player.isShiftKeyDown()) return null;
        if (OmniTool.mode(tool) != OmniTool.Mode.WRENCH && !OmniWrench.ctrlDown(player)) return null;
        if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return null;
        var pos = hit.getBlockPos();
        var state = mc.level.getBlockState(pos);
        if (state.getBlock() instanceof CopperlineConduitBlock) return null;
        var face = hit.getDirection();
        var turn = OmniWrench.preview(state, mc.level, pos, face, hit.getLocation(), player.getDirection(),
            !OmniTool.has(tool, OmniTool.Function.ENGINEERING));
        return turn == null ? null : new Aim(pos, WrenchTurn.Basis.of(face, player.getDirection()),
            turn.region(), turn.outcome(), turn.result());
    }

    private static final WrenchPreviewState PERMISSION = new WrenchPreviewState();

    private static Aim visibleAim(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.screen != null || mc.options.hideGui
                || !mc.player.isAlive() || mc.player.isSpectator()) return null;
        return aim(mc, mc.player);
    }

    private static WrenchPreviewState.Target target(Minecraft mc, Aim aim) {
        return aim == null ? null : WrenchPreviewState.Target.capture(mc.player, aim.pos(), aim.basis(),
            aim.plan() == null ? null : aim.plan().region(), aim.result());
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        var ask = PERMISSION.poll(target(mc, visibleAim(mc)), Util.getMillis());
        if (ask != null) PacketDistributor.sendToServer(ask);
    }

    public static void receive(WrenchPermission.Reply reply) {
        PERMISSION.receive(reply, Util.getMillis());
    }

    @SubscribeEvent static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        PERMISSION.clear();
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void use(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel().isClientSide) PERMISSION.clear();
    }

    /** Label the preview's ends, never the current connections or an unconfirmed turn. */
    @SubscribeEvent static void ends(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !(mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof CompoundGearboxBlock gearbox)) return;
        var aim = visibleAim(mc);
        if (aim == null || aim.outcome() != WrenchTurn.Outcome.TURNED
                || PERMISSION.observe(target(mc, aim), Util.getMillis()) != WrenchPreviewState.Access.ALLOWED) return;
        var high = gearbox.highSpeedFace(aim.result());
        var label = Component.translatable("hud.coppermine.omni_tool.gearbox", high.getAxis().name(),
            Component.translatable("gui.coppermine.machine_sides.direction." + high.getOpposite().getName()),
            Component.translatable("gui.coppermine.machine_sides.direction." + high.getName()));
        var gui = event.getGuiGraphics();
        int x = gui.guiWidth() / 2, y = gui.guiHeight() / 2 + 24;
        int halfWidth = mc.font.width(label) / 2 + 4;
        gui.fill(x - halfWidth, y - 3, x + halfWidth, y + mc.font.lineHeight + 2, 0xCE101014);
        gui.drawCenteredString(mc.font, label, x, y, 0xFF000000 | TURNS);
    }

    @SubscribeEvent static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        var aim = visibleAim(mc);
        var access = PERMISSION.observe(target(mc, aim), Util.getMillis());
        if (aim == null) return;
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        if (access == WrenchPreviewState.Access.ALLOWED && aim.outcome() == WrenchTurn.Outcome.TURNED
                && aim.result().getRenderShape() == RenderShape.MODEL) {
            var type = Sheets.translucentCullBlockSheet();
            ghost(mc, pose, new FadedVertexConsumer(buffers.getBuffer(type), GHOST_ALPHA), aim, type);
            buffers.endBatch(type);
        }
        int color = switch (access) {
            case UNKNOWN -> GRID;
            case DENIED -> REFUSED;
            case ALLOWED -> switch (aim.outcome()) {
                case TURNED -> TURNS;
                case UNCHANGED -> UNCHANGED;
                default -> REFUSED;
            };
        };
        var lines = buffers.getBuffer(RenderType.lines());
        if (aim.plan() != null) {
            grid(lines, pose.last(), aim.pos(), aim.plan(), color);
            arrows(lines, pose.last(), aim.pos(), aim.plan(), color);
        } else {
            // Create's own wrench turns the same way wherever the face is clicked, so the whole face lights.
            square(lines, pose.last(), face(aim.pos(), aim.basis()), unit(aim.basis().right()), unit(aim.basis().up()), .5 - .01, color);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }

    /** The result, drawn a hair larger than the block so it lies over it rather than fighting it. */
    private static void ghost(Minecraft mc, PoseStack pose, VertexConsumer ghost, Aim aim, RenderType type) {
        var state = aim.result();
        var pos = aim.pos();
        int tint = mc.getBlockColors().getColor(state, mc.level, pos, 0);
        float red = tint == -1 ? 1 : (tint >> 16 & 0xFF) / 255f, green = tint == -1 ? 1 : (tint >> 8 & 0xFF) / 255f,
            blue = tint == -1 ? 1 : (tint & 0xFF) / 255f;
        var dispatcher = mc.getBlockRenderer();
        pose.pushPose();
        pose.translate(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        pose.scale(1.012f, 1.012f, 1.012f);
        pose.translate(-.5, -.5, -.5);
        // The block's own cell is dark inside a solid block, so the ghost borrows the light in front of the clicked face.
        int light = LevelRenderer.getLightColor(mc.level, pos.relative(aim.basis().normal()));
        dispatcher.getModelRenderer().renderModel(pose.last(), ghost, state, dispatcher.getBlockModel(state), red, green, blue,
            light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
        pose.popPose();
    }

    /** The face's 3x3 grid, faint, with the region under the crosshair outlined in the outcome's colour. */
    private static void grid(VertexConsumer lines, PoseStack.Pose pose, BlockPos pos, WrenchTurn.Plan plan, int color) {
        var b = plan.basis();
        Vec3 r = unit(b.right()), u = unit(b.up());
        Vec3 face = face(pos, b);
        for (double cut : new double[]{-1 / 6d, 1 / 6d}) {
            line(lines, pose, face.add(r.scale(cut)).add(u.scale(-.5)), face.add(r.scale(cut)).add(u.scale(.5)), GRID, .35f);
            line(lines, pose, face.add(u.scale(cut)).add(r.scale(-.5)), face.add(u.scale(cut)).add(r.scale(.5)), GRID, .35f);
        }
        var region = plan.region();
        Vec3 centre = face.add(r.scale((region.column - 1) / 3d)).add(u.scale((1 - region.row) / 3d));
        square(lines, pose, centre, r, u, 1 / 6d - .01, color);
    }

    /** The middle of the clicked face, lifted off it so the lines aren't lost in the block's own surface. */
    private static Vec3 face(BlockPos pos, WrenchTurn.Basis basis) {
        return Vec3.atCenterOf(pos).add(unit(basis.normal()).scale(.5 + LIFT));
    }

    private static void square(VertexConsumer lines, PoseStack.Pose pose, Vec3 centre, Vec3 r, Vec3 u, double half, int color) {
        Vec3 a = centre.add(r.scale(-half)).add(u.scale(half)), c = centre.add(r.scale(half)).add(u.scale(half)),
            d = centre.add(r.scale(half)).add(u.scale(-half)), e = centre.add(r.scale(-half)).add(u.scale(-half));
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
    record FadedVertexConsumer(VertexConsumer delegate, float alpha) implements VertexConsumer {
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
