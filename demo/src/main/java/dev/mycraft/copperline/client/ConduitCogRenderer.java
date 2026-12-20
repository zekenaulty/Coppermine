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
import org.joml.Vector3f;

/** Render the original north-facing gear about its axle, in the world and in the port map. */
final class ConduitCogRenderer implements BlockEntityRenderer<CopperlineConduitEntity> {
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
        // The drive lives inside the frame. Only a side-mounted pair reports cargo.
        Direction.Axis mount = sleeve == Direction.Axis.Z ? Direction.Axis.X : Direction.Axis.Z;
        if (sleeve == null) {
            mount = null;
            for (var axis : Direction.Axis.values()) {
                var face = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
                if (!CopperlineConduitBlock.connected(state, face) && !CopperlineConduitBlock.connected(state, face.getOpposite()))
                    mount = axis;
            }
        }
        // Pass the exact visible mounting face to the glass renderer. An axis
        // alone would also leave an empty brass seat on the back of the glass.
        Direction visible = null;
        if (mount != null) {
            var positive = Direction.fromAxisAndDirection(mount, Direction.AxisDirection.POSITIVE);
            var n = new Vector3f(positive.getStepX(), positive.getStepY(), positive.getStepZ());
            double facing = camera == null ? pose.last().normal().transform(n).z
                    : camera.subtract(Vec3.atCenterOf(conduit.getBlockPos())).get(mount);
            if (facing != 0) visible = facing > 0 ? positive : positive.getOpposite();
        }
        ConduitRails.draw(conduit, partial, pose, buffers, light, overlay, sleeve == null, rotation,
                camera == null || camera.distanceToSqr(Vec3.atCenterOf(conduit.getBlockPos())) < 24 * 24, visible, camera);
        if (visible == null) return;
        float angle = conduit.itemGearAngle(partial);
        var mc = Minecraft.getInstance();
        var renderer = mc.getBlockRenderer().getModelRenderer();
        pose.pushPose();
        pose.translate(.5, .5, .5);
        switch (visible) {
            case EAST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
            case WEST -> pose.mulPose(Axis.YP.rotationDegrees(90));
            case SOUTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
            case UP -> pose.mulPose(Axis.XP.rotationDegrees(90));
            case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(-90));
        }
        pose.translate(0, 0, sleeve == null ? -ConduitJunction.RADIUS / 16 : -ConduitRails.RADIUS);
        pose.scale(.8f, .8f, .8f);
        pose.translate(0, 0, CopperlineConduitBlock.ITEM_RADIUS / 16);
        if (sleeve == Direction.Axis.Y) pose.mulPose(Axis.ZP.rotationDegrees(90));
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
        pose.popPose();
    }
}
