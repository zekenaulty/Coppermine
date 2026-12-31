package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllPartialModels;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Create's separate kinetic meshes at rest. No block entity, animation or world lookup. */
final class BlueprintParts {
    private BlueprintParts() {}

    static void render(BlockState state, PoseStack pose, VertexConsumer ghost, boolean replace) {
        if (AllBlocks.COGWHEEL.has(state) || AllBlocks.LARGE_COGWHEEL.has(state)
                || AllBlocks.CRUSHING_WHEEL.has(state) || AllBlocks.SHAFT.has(state)) {
            part(CachedBuffers.block(state), pose, ghost, replace);
        } else if (AllBlocks.WATER_WHEEL.has(state)) {
            pose.pushPose();
            pose.translate(.5, .5, .5);
            pose.mulPose(state.getValue(BlockStateProperties.FACING).getRotation());
            pose.translate(-.5, -.5, -.5);
            part(CachedBuffers.partial(AllPartialModels.WATER_WHEEL, state), pose, ghost, replace);
            pose.popPose();
        } else if (AllBlocks.GEARBOX.has(state)) {
            for (var face : Direction.values())
                if (face.getAxis() != state.getValue(BlockStateProperties.AXIS))
                    part(CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, face), pose, ghost, replace);
        } else if (AllBlocks.HAND_CRANK.has(state)) {
            part(CachedBuffers.block(state), pose, ghost, replace);
            // HandCrankBlockEntity.getRenderedHandle uses the attachment face.
            var attachment = state.getValue(BlockStateProperties.FACING).getOpposite();
            part(CachedBuffers.partialFacing(AllPartialModels.HAND_CRANK_HANDLE, state, attachment), pose, ghost, replace);
        } else if (AllBlocks.MILLSTONE.has(state)) {
            part(CachedBuffers.partial(AllPartialModels.MILLSTONE_COG, state), pose, ghost, replace);
        } else if (AllBlocks.MECHANICAL_MIXER.has(state)) {
            part(CachedBuffers.partial(AllPartialModels.SHAFTLESS_COGWHEEL, state), pose, ghost, replace);
            pose.pushPose();
            pose.translate(0, -7 / 16f, 0); // MechanicalMixerBlockEntity.getRenderedHeadOffset at rest
            part(CachedBuffers.partial(AllPartialModels.MECHANICAL_MIXER_POLE, state), pose, ghost, replace);
            part(CachedBuffers.partial(AllPartialModels.MECHANICAL_MIXER_HEAD, state), pose, ghost, replace);
            pose.popPose();
        } else if (AllBlocks.MECHANICAL_PRESS.has(state)) {
            var facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
            var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, facing.getAxis());
            part(CachedBuffers.block(shaft), pose, ghost, replace);
            part(CachedBuffers.partialFacing(AllPartialModels.MECHANICAL_PRESS_HEAD, state, facing), pose, ghost, replace);
        }
    }

    private static void part(SuperByteBuffer part, PoseStack pose, VertexConsumer ghost, boolean replace) {
        part.color(replace ? 255 : 115, 219, replace ? 89 : 255, 255)
            .light(LightTexture.FULL_BRIGHT).renderInto(pose, ghost);
    }
}
