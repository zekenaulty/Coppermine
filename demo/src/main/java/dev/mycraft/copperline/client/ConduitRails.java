package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mycraft.copperline.CopperlineConduitBlock;
import dev.mycraft.copperline.CopperlineConduitEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

/** Two narrow strips meet at each existing 4.8-pixel casing corner. Opposite arms share one span. */
final class ConduitRails {
    private static final ResourceLocation METAL = ResourceLocation.withDefaultNamespace("block/white_concrete");
    private static final Direction[] AXES = {Direction.SOUTH, Direction.EAST, Direction.UP};

    static void draw(CopperlineConduitEntity be, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var metal = atlas.apply(METAL);
        var liquid = metal;
        int tint = 0x32baff;
        if (be.fluidLight() > 0) {
            var ext = IClientFluidTypeExtensions.of(be.displayedFluid());
            if (ext.getStillTexture() != null) liquid = atlas.apply(ext.getStillTexture());
            tint = ext.getTintColor();
        }
        var out = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        for (var axis : AXES) {
            boolean positive = CopperlineConduitBlock.connected(state, axis);
            boolean negative = CopperlineConduitBlock.connected(state, axis.getOpposite());
            if (!positive && !negative) continue;
            pose.pushPose();
            pose.translate(.5, .5, .5);
            if (axis == Direction.EAST) pose.mulPose(Axis.YP.rotationDegrees(90));
            if (axis == Direction.UP) pose.mulPose(Axis.XP.rotationDegrees(-90));
            float start = negative ? -.5f : -.15f, end = positive ? .5f : .15f;
            float edge = .1508f + axis.getAxis().ordinal() * .0006f;
            strip(pose.last(), out, metal, start, end, -edge, edge, 0xff941b, be.heatLight(), light, overlay);
            strip(pose.last(), out, metal, start, end, edge, edge, 0x42ffbb, be.energyLight(), light, overlay);
            strip(pose.last(), out, liquid, start, end, -edge, -edge, tint, be.fluidLight(), light, overlay);
            strip(pose.last(), out, metal, start, end, edge, -edge, 0xff243c, be.signalLight(), light, overlay);
            pose.popPose();
        }
    }

    private static void strip(PoseStack.Pose pose, VertexConsumer out, TextureAtlasSprite sprite, float start, float end,
                              float x, float y, int tint, int power, int light, int overlay) {
        float brightness = power == 0 ? .49f : .69f + power / 48f;
        int color = 0xff000000 | (int)((tint >> 16 & 255) * brightness) << 16
                | (int)((tint >> 8 & 255) * brightness) << 8 | (int)((tint & 255) * brightness);
        int glow = Math.max(light & 255, power * 16) | (light & 0xffff0000);
        for (int face = 0; face < 2; face++) {
            for (int vertex = 0; vertex < 4; vertex++) {
                boolean inner = vertex == 1 || vertex == 2;
                float u = inner && face == 0 ? .79f*x : x;
                float v = inner && face == 1 ? .79f*y : y;
                out.addVertex(pose, u, v, vertex < 2 ? start : end).setColor(color)
                        .setUv(inner ? sprite.getU1() : sprite.getU0(), vertex < 2 ? sprite.getV0() : sprite.getV1())
                        .setOverlay(overlay).setLight(glow)
                        .setNormal(pose, face == 1 ? Math.signum(x) : 0, face == 0 ? Math.signum(y) : 0, 0);
            }
        }
    }
}
