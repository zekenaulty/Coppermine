package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mycraft.copperline.CopperlineConduitBlock;
import dev.mycraft.copperline.CopperlineConduitEntity;
import dev.mycraft.copperline.SolarThermalContent;
import dev.mycraft.copperline.OmniTool;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Render the original north-facing gear about its axle, in the world and in the port map. */
final class ConduitCogRenderer implements BlockEntityRenderer<CopperlineConduitEntity> {
    static final ModelResourceLocation MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("mycraft", "block/copperline_conduit_extract_port"));
    static final ModelResourceLocation AXLE_PLATE = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("mycraft", "block/conduit_axle_plate"));
    private static final Direction[] SIDES = Direction.values();

    @Override
    public void render(CopperlineConduitEntity conduit, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        if (conduit.facade() != null) return; // A Cover Tool cover hides the cogs, plates and face marks.
        draw(conduit, partial, pose, buffers, light, overlay, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        var mc = Minecraft.getInstance();
        if (mc.player != null && mc.hitResult instanceof BlockHitResult hit && hit.getBlockPos().equals(conduit.getBlockPos())
                && OmniTool.is(mc.player.getMainHandItem())) markFaces(conduit, pose, buffers);
    }

    /** Show exposed routes only while inspecting this conduit. Never draw through the covering block. */
    private static void markFaces(CopperlineConduitEntity conduit, PoseStack pose, MultiBufferSource buffers) {
        var level = conduit.getLevel();
        if (level == null) return;
        for (var arm : SIDES) {
            var target = conduit.getBlockPos().relative(arm);
            if (conduit.isSideClosed(arm) || !level.hasChunkAt(target) || level.isEmptyBlock(target)
                    || level.getBlockState(target).getBlock() instanceof CopperlineConduitBlock) continue;
            for (var face : SIDES) {
                if (face == arm.getOpposite()) continue;
                var outside = target.relative(face);
                if (!level.hasChunkAt(outside) || !level.isEmptyBlock(outside)) continue;
                int flow = conduit.faceFlow(arm, face);
                if (flow == 0) continue;
                pose.pushPose();
                pose.translate(.5 + arm.getStepX(), .5 + arm.getStepY(), .5 + arm.getStepZ());
                pose.mulPose(face.getRotation());
                var lines = buffers.getBuffer(RenderType.lines());
                if ((flow & 1) != 0) LevelRenderer.renderLineBox(pose, lines, -.36, .502, -.36, .36, .506, .36, 1f, .74f, .26f, 1f);
                if ((flow & 2) != 0) LevelRenderer.renderLineBox(pose, lines, -.29, .502, -.29, .29, .506, .29, .47f, 1f, .87f, 1f);
                pose.popPose();
            }
        }
    }

    static void draw(CopperlineConduitEntity conduit, float partial, PoseStack pose,
                     MultiBufferSource buffers, int light, int overlay, Vec3 camera) {
        var state = conduit.getBlockState();
        if (!(state.getBlock() instanceof CopperlineConduitBlock)) return;
        // Reuse the standard conduit bake. Duplicating 31,250 multipart states exhausts a 4 GiB client.
        if (state.is(SolarThermalContent.REMOTE.get())) {
            var shell = SolarThermalContent.CONDUIT.get().withPropertiesOf(state);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(shell, pose, buffers, light, overlay);
        }
        var sleeve = ConduitRails.sleeveAxis(conduit);
        float rotation = ConduitRails.rotation(conduit);
        ConduitRails.draw(conduit, partial, pose, buffers, light, overlay, sleeve == null, rotation);
        // Only the straight sleeve carries the small item gears. Junction covers and the
        // large endpoint extraction cogs are attached to fixed world-facing sockets.
        Quaternionf spin = rotation == 0 || sleeve != conduit.shaftAxis() ? null : switch (sleeve) {
            case X -> Axis.XP.rotation(rotation);
            case Y -> Axis.YP.rotation(rotation);
            case Z -> Axis.ZP.rotation(rotation);
        };
        float angle = conduit.itemGearAngle(partial);
        var mc = Minecraft.getInstance();
        var renderer = mc.getBlockRenderer().getModelRenderer();
        for (var side : SIDES) {
            var link = state.getValue(CopperlineConduitBlock.ARM_BY_DIR.get(side));
            if (link != CopperlineConduitBlock.Link.NONE && link != CopperlineConduitBlock.Link.EXTRACT) continue;
            // A rear pair seen through glass would overlap the near pair and hide the cargo.
            // The port map uses an orthographic projection instead of the world camera.
            if (link == CopperlineConduitBlock.Link.NONE) {
                var pos = conduit.getBlockPos();
                var n = new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ());
                if (spin != null) n.rotate(spin);
                double facing = camera == null ? pose.last().normal().transform(n).z
                        : (camera.x - pos.getX() - .5) * n.x
                        + (camera.y - pos.getY() - .5) * n.y
                        + (camera.z - pos.getZ() - .5) * n.z;
                if (facing <= 0) continue;
            }
            pose.pushPose();
            pose.translate(.5, .5, .5);
            if (link == CopperlineConduitBlock.Link.NONE && spin != null) pose.mulPose(spin);
            switch (side) {
                case EAST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
                case WEST -> pose.mulPose(Axis.YP.rotationDegrees(90));
                case SOUTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
                case UP -> pose.mulPose(Axis.XP.rotationDegrees(90));
                case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(-90));
            }
            if (link == CopperlineConduitBlock.Link.NONE) {
                float radius = sleeve == null ? ConduitRails.HUB_RADIUS :
                        sleeve == side.getAxis() ? CopperlineConduitBlock.ITEM_RADIUS / 16 : ConduitRails.RADIUS;
                // Mount and gears share the same local axis and visibility in either casing.
                pose.translate(0, 0, -radius);
                pose.scale(.8f, .8f, .8f);
                pose.translate(0, 0, CopperlineConduitBlock.ITEM_RADIUS / 16);
                pose.mulPose(Axis.ZP.rotationDegrees(30));
                pose.pushPose();
                pose.translate(-.5, -.5, -.5);
                renderer.renderModel(pose.last(), buffers.getBuffer(RenderType.solid()), state,
                        mc.getModelManager().getModel(AXLE_PLATE), 1, 1, 1, light, overlay);
                pose.popPose();
                // Eight teeth, 1.84 pixels between axles, second wheel half a tooth out of phase.
                for (int sign = -1; sign <= 1; sign += 2) {
                    MachineDetailClient.cog(pose, buffers, light, sign * .92, 0, -3.15,
                            .115f, sign * angle + (sign > 0 ? 22.5f : 0), Direction.Axis.Z);
                }
            } else {
                pose.mulPose(Axis.ZP.rotationDegrees(conduit.cogAngle(side, partial)));
                pose.translate(-.5, -.5, -.5);
                renderer.renderModel(pose.last(), buffers.getBuffer(RenderType.solid()), state, mc.getModelManager().getModel(MODEL), 1, 1, 1, light, overlay);
            }
            pose.popPose();
        }
    }
}
