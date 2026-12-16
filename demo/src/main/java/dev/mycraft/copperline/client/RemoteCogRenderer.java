package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.mycraft.copperline.RemoteCogBlock;
import dev.mycraft.copperline.RemoteCogEntity;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;

final class RemoteCogRenderer extends KineticBlockEntityRenderer<RemoteCogEntity> {
    RemoteCogRenderer(BlockEntityRendererProvider.Context context) { super(context); }

    @Override protected void renderSafe(RemoteCogEntity be, float partial, PoseStack pose, MultiBufferSource buffers,
                                        int light, int overlay) {
        Direction face = be.getBlockState().getValue(RemoteCogBlock.FACING);
        float angle = AnimationTickHolder.getRenderTime(be.getLevel()) * be.getSpeed() * .3f;
        float radians = (float)Math.toRadians(angle % 360 + getRotationOffsetForPosition(be, be.getBlockPos(), face.getAxis()));
        for (var side : new Direction[]{face, face.getOpposite()}) {
            var shaft = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, be.getBlockState(), side);
            kineticRotationTransform(shaft, be, face.getAxis(), radians, light).renderInto(pose, buffers.getBuffer(RenderType.solid()));
        }
        pose.pushPose();
        pose.translate(.5, .5, .5);
        pose.mulPose(face.getRotation());
        pose.scale(.88f, .88f, .88f);
        pose.translate(-.5, -.5, -.5);
        var gear = CachedBuffers.partial(AllPartialModels.SHAFTLESS_COGWHEEL, AllBlocks.COGWHEEL.getDefaultState());
        kineticRotationTransform(gear, be, Direction.Axis.Y, face.getAxisDirection().getStep() * radians, light)
                .renderInto(pose, buffers.getBuffer(RenderType.cutoutMipped()));
        pose.popPose();
    }
}
