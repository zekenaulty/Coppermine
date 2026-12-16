package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mycraft.copperline.CopperlineConduitBlock;
import dev.mycraft.copperline.CopperlineConduitEntity;
import dev.mycraft.copperline.SolarThermalContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;

/** Render the original north-facing gear about its axle, in the world and in the port map. */
final class ConduitCogRenderer implements BlockEntityRenderer<CopperlineConduitEntity> {
    static final ModelResourceLocation MODEL = ModelResourceLocation.standalone(
            ResourceLocation.fromNamespaceAndPath("mycraft", "block/copperline_conduit_extract_port"));
    private static final Direction[] SIDES = Direction.values();

    @Override
    public void render(CopperlineConduitEntity conduit, float partial, PoseStack pose,
                       MultiBufferSource buffers, int light, int overlay) {
        draw(conduit, partial, pose, buffers, light, overlay);
    }

    static void draw(CopperlineConduitEntity conduit, float partial, PoseStack pose,
                     MultiBufferSource buffers, int light, int overlay) {
        var state = conduit.getBlockState();
        if (!(state.getBlock() instanceof CopperlineConduitBlock)) return;
        // Reuse the standard conduit bake. Duplicating 31,250 multipart states exhausts a 4 GiB client.
        if (state.is(SolarThermalContent.REMOTE.get())) {
            var shell = SolarThermalContent.CONDUIT.get().withPropertiesOf(state);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(shell, pose, buffers, light, overlay);
        }
        ConduitRails.draw(conduit, pose, buffers, light, overlay);
        for (var side : SIDES) {
            if (state.getValue(CopperlineConduitBlock.ARM_BY_DIR.get(side)) != CopperlineConduitBlock.Link.EXTRACT) continue;
            pose.pushPose();
            pose.translate(.5, .5, .5);
            switch (side) {
                case EAST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
                case WEST -> pose.mulPose(Axis.YP.rotationDegrees(90));
                case SOUTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
                case UP -> pose.mulPose(Axis.XP.rotationDegrees(90));
                case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(-90));
            }
            pose.mulPose(Axis.ZP.rotationDegrees(conduit.cogAngle(side, partial)));
            pose.translate(-.5, -.5, -.5);
            var mc = Minecraft.getInstance();
            mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.solid()),
                    state, mc.getModelManager().getModel(MODEL), 1, 1, 1, light, overlay);
            pose.popPose();
        }
    }
}
