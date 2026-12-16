package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mycraft.copperline.RedAlloyWireBlock;
import dev.mycraft.copperline.RedAlloyWireEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.state.BlockState;

/** Follow the multipart ribbon on every support plane, stopping short of the brass terminals. */
final class WireCoverRenderer implements BlockEntityRenderer<RedAlloyWireEntity> {
    private static final Direction[] SIDES = Direction.values();
    private final BlockState[] wool = new BlockState[16];

    WireCoverRenderer() {
        for (var color : DyeColor.values())
            wool[color.getId()] = BuiltInRegistries.BLOCK.get(
                    ResourceLocation.withDefaultNamespace(color.getName() + "_wool")).defaultBlockState();
    }

    @Override public void render(RedAlloyWireEntity wire, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        if (wire.cover() == null) return;
        var material = wool[wire.cover().getId()];
        var state = wire.getBlockState();
        for (var face : SIDES) {
            if (!RedAlloyWireBlock.hasFace(state, face)) continue;
            var normal = face.getAxis();
            float height = face.getAxisDirection().getStep() * 7.25f + 8;
            for (var arm : SIDES) {
                if (arm.getAxis() == normal) continue;
                var link = state.getValue(RedAlloyWireBlock.LINKS.get(arm));
                if (link == RedAlloyWireBlock.WireLink.NONE && !RedAlloyWireBlock.hasFace(state, arm)) continue;
                float end = link == RedAlloyWireBlock.WireLink.NODE ? 5.8f : 8;
                float start = RedAlloyWireBlock.isLinked(state, face) ? 2.5f : 1.5f;
                draw(material, face, height, arm, start, end, pose, buffers, light, overlay);
            }
            // Lift the center swatch above the copper pad on support-side terminals.
            if (RedAlloyWireBlock.isLinked(state, face)) height -= face.getAxisDirection().getStep() * .75f;
            draw(material, face, height, normal == Direction.Axis.X ? Direction.UP : Direction.EAST,
                    -1.5f, 1.5f, pose, buffers, light, overlay);
        }
    }

    private static void draw(BlockState material, Direction face, float height, Direction arm,
                             float start, float end, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var n = face.getAxis();
        var a = arm.getAxis();
        float offset = (start + end) / 2;
        float length = end - start;
        pose.pushPose();
        pose.translate((n == Direction.Axis.X ? height : 8 + arm.getStepX() * offset) / 16,
                       (n == Direction.Axis.Y ? height : 8 + arm.getStepY() * offset) / 16,
                       (n == Direction.Axis.Z ? height : 8 + arm.getStepZ() * offset) / 16);
        pose.scale((n == Direction.Axis.X ? 1.5f : a == Direction.Axis.X ? length : 3) / 16,
                   (n == Direction.Axis.Y ? 1.5f : a == Direction.Axis.Y ? length : 3) / 16,
                   (n == Direction.Axis.Z ? 1.5f : a == Direction.Axis.Z ? length : 3) / 16);
        pose.translate(-.5f, -.5f, -.5f);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(material, pose, buffers, light, overlay);
        pose.popPose();
    }
}
