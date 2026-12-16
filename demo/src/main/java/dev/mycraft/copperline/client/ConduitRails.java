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
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;

/** Four square pipes straddle the edges of the original 4.8-pixel item casing. */
final class ConduitRails {
    private static final ResourceLocation ENERGY = pipe("energy"), SIGNAL = pipe("signal"),
            HEAT = pipe("heat"), FLUID = pipe("fluid");
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("block/white_concrete");
    private static final ResourceLocation MAGMA = ResourceLocation.withDefaultNamespace("block/magma");
    private static final Direction[] AXES = {Direction.SOUTH, Direction.EAST, Direction.UP};
    private static final float OUTER = CopperlineConduitBlock.BUNDLE_RADIUS / 16f;
    private static final float INNER = 2f / 16f;

    private static ResourceLocation pipe(String name) {
        return ResourceLocation.fromNamespaceAndPath("mycraft", "block/conduit_" + name);
    }

    static void draw(CopperlineConduitEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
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
        var white = atlas.apply(WHITE);
        // A bounded, shared clock keeps neighboring sections in phase, even far into a save.
        float time = be.getLevel() == null ? 0 : (be.getLevel().getGameTime() % 2400) + partial;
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
            var span = new Span(pose.last(), out, start, end, inset, light, overlay, white);
            span.pipe(1, 1, energy, be.energyLight());
            span.pipe(-1, 1, signal, be.signalLight());
            span.pipe(1, -1, fluid, be.fluidLight());
            span.pipe(-1, -1, heat, be.heatLight());
            // Opaque depth writes keep the narrow highlights in front of their longer backing strips.
            if (be.energyLight() > 0) span.charge(time, be.energyLight());
            if (be.signalLight() > 0) span.meter(be.signalLight());
            if (be.heatLight() > 0) span.embers(time, be.heatLight(), atlas.apply(MAGMA));
            if (liquid != null) {
                if (negative) span.current(liquid, tint, start, 0, -be.fluidDirection(axis.getOpposite()), time);
                if (positive) span.current(liquid, tint, 0, end, be.fluidDirection(axis), time);
            }
            if (be.cover() != null) {
                int color = be.cover().getTextureDiffuseColor() | 0xff000000;
                if (positive) span.collar(.32f, color);
                if (negative) span.collar(-.32f, color);
                if (axes == 0) span.collar(0, color);
            }
            pose.popPose();
        }
    }

    private record Span(PoseStack.Pose pose, VertexConsumer out, float start, float end,
                        float inset, int light, int overlay, TextureAtlasSprite white) {
        // A short wrap at the shoulder keeps the gears, port tips and animated rails visible.
        void collar(float center, int color) {
            float r = OUTER + .006f;
            float a = center - .041f, b = center + .041f;
            quad(white, -r, r, r, r, 0, 1, color, light, a, b, 0, 1);
            quad(white, r, -r, -r, -r, 0, -1, color, light, a, b, 0, 1);
            quad(white, r, r, r, -r, 1, 0, color, light, a, b, 0, 1);
            quad(white, -r, -r, -r, r, -1, 0, color, light, a, b, 0, 1);
        }

        void pipe(int sx, int sy, TextureAtlasSprite sprite, int power) {
            float x0 = sx * (INNER + inset), x1 = sx * (OUTER - inset);
            float y0 = sy * (INNER + inset), y1 = sy * (OUTER - inset);
            int glow = Math.max(light & 255, power * 16) | (light & 0xffff0000);
            int shade = power == 0 ? 201 : 216 + power * 39 / 15;
            int color = 0xff000000 | shade * 0x010101;
            side(sprite, x0, y1, x1, y1, 0, sy, color, glow);
            side(sprite, x1, y1, x1, y0, sx, 0, color, glow);
            side(sprite, x1, y0, x0, y0, 0, -sy, color, glow);
            side(sprite, x0, y0, x0, y1, -sx, 0, color, glow);
            if (start > -.5f) cap(sprite, x0, y0, x1, y1, start, -1);
            if (end < .5f) cap(sprite, x0, y0, x1, y1, end, 1);
        }

        // Slide the actual fluid sprite. Split at the UV seam so it never samples a neighboring tile.
        private void current(TextureAtlasSprite liquid, int tint, float a, float b, int dir, float time) {
            if (dir == 0) return;
            float phase = dir * (time % 16) / 16;
            float v = Mth.frac(a - phase);
            float seam = Math.min(b, a + 1 - v);
            strip(1, -1, liquid, a, seam, .035f, v, Math.min(1, v + (seam - a)), tint | 0xff000000, light, .001f);
            if (seam < b) strip(1, -1, liquid, seam, b, .035f, 0, b - seam, tint | 0xff000000, light, .001f);
            // A short glint and trailing bubble keep even uniformly colored fluids legible.
            float head = Mth.frac(phase + .5f) - .5f;
            glint(a, b, head, .035f);
            glint(a, b, Mth.frac(head - dir * .09f + .5f) - .5f, .015f);
        }

        private void glint(float a, float b, float center, float radius) {
            band(1, -1, Math.max(a, center - radius), Math.min(b, center + radius), .044f, 0xff91dafa);
            band(1, -1, Math.max(a, center - radius * .55f), Math.min(b, center + radius * .55f),
                    radius > .02f ? .047f : .055f, 0xffdcffff);
        }

        // FE is a network reading. Twin pulses expand from the center without implying a route.
        private void charge(float time, int power) {
            float edge = (time % 12) / 24;
            float width = .025f + power * .003f;
            for (int sign = -1; sign <= 1; sign += 2) {
                float z = sign * edge;
                band(1, 1, z - width * 1.5f, z + width * 1.5f, .029f, 0xff18b3f4);
                band(1, 1, z - width * .74f, z + width * .74f, .042f, 0xff43deff);
                band(1, 1, z - width * .28f, z + width * .28f, .055f, 0xffedffff);
            }
        }

        // Five windows, each displaying three signal levels. Keep steady signals still.
        private void meter(int power) {
            float pitch = (end - start) / 5;
            band(-1, 1, start, end, .024f, 0xff300c21);
            for (int i = 0; i < 5 && power > 3 * i; i++) {
                float a = start + (i + .1f) * pitch;
                float width = .8f * pitch * Math.min(3, power - 3 * i) / 3;
                band(-1, 1, a, a + width, .038f, 0xffff1425);
                band(-1, 1, a + width * .1f, a + width * .9f, .056f, 0xffffa486);
            }
        }

        private void embers(float time, int power, TextureAtlasSprite magma) {
            float pitch = (end - start) / 4;
            for (int i = 0; i < 4; i++) {
                float pulse = .5f + .5f * Mth.sin(time * (Mth.TWO_PI / 60) + i * 1.8f);
                int green = 35 + power * 7 + (int) (pulse * 58);
                float a = start + (i + .06f) * pitch;
                strip(-1, -1, magma, a, a + .88f * pitch, .026f, 0, 1, 0xffffffff, 0xf000f0, .001f);
                float radius = (.09f + pulse * .12f + power * .009f) * pitch;
                float center = a + .44f * pitch;
                band(-1, -1, center - radius, center + radius, .058f - power * .0008f,
                        0xffff0000 | green << 8 | 12);
            }
        }

        private void band(int sx, int sy, float a, float b, float margin, int color) {
            a = Math.max(start, a);
            b = Math.min(end, b);
            if (b <= a) return;
            strip(sx, sy, white, a, b, margin, 0, 1, color, 0xf000f0, .002f + margin * .02f);
        }

        // Two outward faces, recessed between the existing metal edges.
        private void strip(int sx, int sy, TextureAtlasSprite sprite, float a, float b, float margin,
                           float v0, float v1, int color, int glow, float lift) {
            float lo = INNER + margin, hi = OUTER - margin, outer = OUTER - inset + lift;
            quad(sprite, lo*sx, outer*sy, hi*sx, outer*sy, 0, sy, color, glow, a, b, v0, v1);
            quad(sprite, outer*sx, lo*sy, outer*sx, hi*sy, sx, 0, color, glow, a, b, v0, v1);
        }

        private void side(TextureAtlasSprite sprite, float x, float y, float u, float v,
                          int nx, int ny, int color, int glow) {
            quad(sprite, x, y, u, v, nx, ny, color, glow, start, end, start + .5f, end + .5f);
        }

        private void quad(TextureAtlasSprite sprite, float x, float y, float u, float v,
                          int nx, int ny, int color, int glow, float a, float b, float v0, float v1) {
            float top = sprite.getV(v0), bottom = sprite.getV(v1);
            vertex(x,y,a, sprite.getU0(),top, nx,ny,0, color,glow);
            vertex(u,v,a, sprite.getU1(),top, nx,ny,0, color,glow);
            vertex(u,v,b, sprite.getU1(),bottom, nx,ny,0, color,glow);
            vertex(x,y,b, sprite.getU0(),bottom, nx,ny,0, color,glow);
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
