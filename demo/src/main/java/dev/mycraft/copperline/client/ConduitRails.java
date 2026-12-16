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

/** Four square pipes straddle the edges of the original 4.8-pixel item casing. */
final class ConduitRails {
    private static final ResourceLocation ENERGY = pipe("energy"), SIGNAL = pipe("signal"),
            HEAT = pipe("heat"), FLUID = pipe("fluid");
    private static final Direction[] AXES = {Direction.SOUTH, Direction.EAST, Direction.UP};
    private static final float OUTER = CopperlineConduitBlock.BUNDLE_RADIUS / 16f;
    private static final float INNER = 2f / 16f;

    private static ResourceLocation pipe(String name) {
        return ResourceLocation.fromNamespaceAndPath("mycraft", "block/conduit_" + name);
    }

    static void draw(CopperlineConduitEntity be, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var state = be.getBlockState();
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        var energy = atlas.apply(ENERGY);
        var signal = atlas.apply(SIGNAL);
        var heat = atlas.apply(HEAT);
        var fluid = atlas.apply(FLUID);
        TextureAtlasSprite liquid = null;
        int tint = 0xffffff;
        if (be.fluidLight() > 0) {
            var ext = IClientFluidTypeExtensions.of(be.displayedFluid());
            if (ext.getStillTexture() != null) liquid = atlas.apply(ext.getStillTexture());
            tint = ext.getTintColor();
        }
        var out = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        int axes = 0;
        for (var axis : AXES) {
            if (CopperlineConduitBlock.connected(state, axis)
                    || CopperlineConduitBlock.connected(state, axis.getOpposite())) axes++;
        }
        // Stop flush with the original casing at dead ends. At bends, meet the perpendicular pipes.
        float stop = axes > 1 ? OUTER - .004f : CopperlineConduitBlock.ITEM_RADIUS / 16f + .0005f;
        for (var axis : AXES) {
            boolean positive = CopperlineConduitBlock.connected(state, axis);
            boolean negative = CopperlineConduitBlock.connected(state, axis.getOpposite());
            if (!positive && !negative && !(axes == 0 && axis == Direction.EAST)) continue;
            pose.pushPose();
            pose.translate(.5, .5, .5);
            if (axis == Direction.EAST) pose.mulPose(Axis.YP.rotationDegrees(90));
            if (axis == Direction.UP) pose.mulPose(Axis.XP.rotationDegrees(-90));
            // Opposite arms are a single extrusion. Offset perpendicular surfaces at bends.
            float inset = axis.getAxis().ordinal() * .00125f;
            float start = negative ? -.5f : -stop;
            float end = positive ? .5f : stop;
            var span = new Span(pose.last(), out, start, end, inset, light, overlay);
            span.pipe(1, 1, energy, be.energyLight(), null, 0);
            span.pipe(-1, 1, signal, be.signalLight(), null, 0);
            span.pipe(1, -1, fluid, be.fluidLight(), liquid, tint);
            span.pipe(-1, -1, heat, be.heatLight(), null, 0);
            pose.popPose();
        }
    }

    private record Span(PoseStack.Pose pose, VertexConsumer out, float start, float end,
                        float inset, int light, int overlay) {
        void pipe(int sx, int sy, TextureAtlasSprite sprite, int power, TextureAtlasSprite liquid, int tint) {
            float x0 = sx * (INNER + inset), x1 = sx * (OUTER - inset);
            float y0 = sy * (INNER + inset), y1 = sy * (OUTER - inset);
            int glow = Math.max(light & 255, power * 16) | (light & 0xffff0000);
            int shade = power == 0 ? 201 : 216 + power * 39 / 15;
            int color = 0xff000000 | shade * 0x010101;
            side(sprite, x0, y1, x1, y1, 0, sy, color, glow);
            side(sprite, x1, y1, x1, y0, sx, 0, color, glow);
            side(sprite, x1, y0, x0, y0, 0, -sy, color, glow);
            side(sprite, x0, y0, x0, y1, -sx, 0, color, glow);
            if (liquid != null) {
                float a = INNER + .034f, b = OUTER - .034f;
                float x = x1 + sx * .0005f, y = y1 + sy * .0005f;
                side(liquid, a*sx, y, b*sx, y, 0, sy, tint | 0xff000000, glow);
                side(liquid, x, a*sy, x, b*sy, sx, 0, tint | 0xff000000, glow);
            }
            if (start > -.5f) cap(sprite, x0, y0, x1, y1, start, -1);
            if (end < .5f) cap(sprite, x0, y0, x1, y1, end, 1);
        }

        private void side(TextureAtlasSprite sprite, float x, float y, float u, float v,
                          int nx, int ny, int color, int glow) {
            float top = sprite.getV(start + .5f), bottom = sprite.getV(end + .5f);
            vertex(x,y,start, sprite.getU0(),top, nx,ny,0, color,glow);
            vertex(u,v,start, sprite.getU1(),top, nx,ny,0, color,glow);
            vertex(u,v,end, sprite.getU1(),bottom, nx,ny,0, color,glow);
            vertex(x,y,end, sprite.getU0(),bottom, nx,ny,0, color,glow);
        }

        private void cap(TextureAtlasSprite sprite, float x, float y, float u, float v, float z, int nz) {
            int color = 0xff898f9b;
            vertex(x,y,z, sprite.getU0(),sprite.getV0(), 0,0,nz, color,light);
            vertex(u,y,z, sprite.getU1(),sprite.getV0(), 0,0,nz, color,light);
            vertex(u,v,z, sprite.getU1(),sprite.getV1(), 0,0,nz, color,light);
            vertex(x,v,z, sprite.getU0(),sprite.getV1(), 0,0,nz, color,light);
        }

        private void vertex(float x, float y, float z, float u, float v, int nx, int ny, int nz, int color, int glow) {
            out.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay)
                    .setLight(glow).setNormal(pose, nx, ny, nz);
        }
    }
}
