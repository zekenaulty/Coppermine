package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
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

/** Fixed corner channels around a hollow Create-sized rotor. Dimensions are in blocks. */
final class ConduitRails {
    private static final ResourceLocation ENERGY = pipe("energy"), SIGNAL = pipe("signal"),
            HEAT = pipe("heat"), FLUID = pipe("fluid");
    private static final ResourceLocation WHITE = ResourceLocation.withDefaultNamespace("block/white_concrete");
    private static final ResourceLocation MAGMA = ResourceLocation.withDefaultNamespace("block/magma");
    private static final Direction[] AXES = {Direction.SOUTH, Direction.EAST, Direction.UP};
    private static final ResourceLocation SHAFT = pipe("shaft"),
            RIM = pipe("forged"), HUB = pipe("copper"), CLEAR_HUB = pipe("window");
    // A square of half-width 2 sweeps sqrt(8) pixels. Both the windows and the
    // diagonal channels (3.125 + 1.375) / sqrt(2) clear all four corners.
    private static final float CORE = 2f / 16, EDGE = .125f / 16, SOCKET = 2.875f / 16;
    static final float RADIUS = 3.125f / 16, SHOULDER = 1.375f / 16, HUB_RADIUS = CopperlineConduitBlock.BUNDLE_RADIUS / 16f;
    private static final float STOP = CopperlineConduitBlock.ITEM_RADIUS / 16f;
    private static final float STRAP = .5f / 16f;
    private static final float DIAGONAL = .70710678f;
    private static final Direction[] SIDES = Direction.values();

    /** Bare blocks use the inventory orientation. A multi-axis junction has no single sleeve. */
    static Direction.Axis sleeveAxis(CopperlineConduitEntity be) {
        Direction.Axis sleeve = null;
        var state = be.getBlockState();
        for (var axis : AXES) {
            if (!CopperlineConduitBlock.connected(state, axis)
                    && !CopperlineConduitBlock.connected(state, axis.getOpposite())) continue;
            if (sleeve != null) return null;
            sleeve = axis.getAxis();
        }
        return sleeve == null ? Direction.Axis.X : sleeve;
    }

    static float rotation(CopperlineConduitEntity be) {
        var axis = be.shaftAxis();
        return axis == null || be.getSpeed() == 0 ? 0
                : KineticBlockEntityRenderer.getAngleForBe(be, be.getBlockPos(), axis);
    }

    private static ResourceLocation pipe(String name) {
        return ResourceLocation.fromNamespaceAndPath("mycraft", "block/conduit_" + name);
    }

    static void draw(CopperlineConduitEntity be, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay,
                     boolean junction, float angle) {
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
        boolean clear = state.getValue(CopperlineConduitBlock.TRANSPARENT);
        var body = atlas.apply(SHAFT);
        var rim = atlas.apply(RIM);
        // A bounded, shared clock keeps neighboring sections in phase, even far into a save.
        float time = be.getLevel() == null ? 0 : (be.getLevel().getGameTime() % 2400) + partial;
        var out = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
        boolean bare = true;
        for (var side : SIDES) if (CopperlineConduitBlock.connected(state, side)) bare = false;
        // A fixed bearing at a bend or tee separates the moving axis from stationary side taps.
        if (junction) {
            var face = atlas.apply(clear ? CLEAR_HUB : HUB);
            for (var side : SIDES) {
                pose.pushPose();
                pose.translate(.5, .5, .5);
                pose.mulPose(side.getRotation());
                pose.mulPose(Axis.XP.rotationDegrees(-90));
                var hub = new Span(pose.last(), out, 0, HUB_RADIUS, light, overlay, white);
                if (CopperlineConduitBlock.connected(state, side)) hub.bearing(rim);
                else {
                    hub.cap(face, HUB_RADIUS, 1, HUB_RADIUS);
                    if (clear) hub.lip(rim, HUB_RADIUS + .001f, 1, 0, STRAP, HUB_RADIUS, STRAP, -HUB_RADIUS);
                }
                pose.popPose();
            }
        }
        for (var axis : AXES) {
            boolean positive = CopperlineConduitBlock.connected(state, axis);
            boolean negative = CopperlineConduitBlock.connected(state, axis.getOpposite());
            if (!positive && !negative && !(bare && axis == Direction.EAST)) continue;
            pose.pushPose();
            pose.translate(.5, .5, .5);
            if (axis == Direction.EAST) pose.mulPose(Axis.YP.rotationDegrees(90));
            if (axis == Direction.UP) pose.mulPose(Axis.XP.rotationDegrees(-90));
            boolean drive = be.shaftAxis() == axis.getAxis();

            // On a straight run the two halves share a continuous UV and a single set of faces.
            for (int sign = -1; sign <= 1; sign += 2) {
                if (!junction && sign > 0) break;
                if (junction && !(sign < 0 ? negative : positive)) continue;
                float start = junction && sign > 0 ? HUB_RADIUS : negative ? -.5f : -STOP;
                float end = junction && sign < 0 ? -HUB_RADIUS : positive ? .5f : STOP;
                var span = new Span(pose.last(), out, start, end, light, overlay, white);
                // Channel animation is longitudinal. Never rotate the fluid, FE, signal or heat.
                span.frame(rim);
                if (!junction) span.sleeve(rim, .001f, -STRAP, STRAP, 0xff80b0a3);
                span.channel(1, 1, energy, be.energyLight());
                span.channel(-1, 1, signal, be.signalLight());
                span.channel(1, -1, fluid, be.fluidLight());
                span.channel(-1, -1, heat, be.heatLight());
                if (be.energyLight() > 0) span.charge(time, be.energyLight());
                if (be.signalLight() > 0) span.meter(be.signalLight());
                if (be.heatLight() > 0) span.embers(time, be.heatLight(), atlas.apply(MAGMA));
                if (liquid != null) {
                    if (start < 0 && negative) span.current(liquid, tint, start, Math.min(0, end), -be.fluidDirection(axis.getOpposite()), time);
                    if (end > 0 && positive) span.current(liquid, tint, Math.max(0, start), end, be.fluidDirection(axis), time);
                }
                pose.pushPose();
                if (drive && angle != 0) pose.mulPose(Axis.ZP.rotation(angle));
                var rotor = new Span(pose.last(), out, start, end, light, overlay, white);
                rotor.tube(body, clear);
                if (!negative && !junction) rotor.socket(rim, -1);
                if (!positive && !junction) rotor.socket(rim, 1);
                pose.popPose();
                if (!junction) {
                    if (!negative) span.endRim(rim, -1);
                    if (!positive) span.endRim(rim, 1);
                }
                if (start == -.5f) span.fitting(state.getValue(CopperlineConduitBlock.ARM_BY_DIR.get(axis.getOpposite())), -1);
                if (end == .5f) span.fitting(state.getValue(CopperlineConduitBlock.ARM_BY_DIR.get(axis)), 1);
                if (drive) {
                    if (end > 0 && positive && be.shaftOpen(axis)) span.collar(.451f, .016f, 0xffffbd5b);
                    if (start < 0 && negative && be.shaftOpen(axis.getOpposite())) span.collar(-.451f, .016f, 0xffffbd5b);
                }
                if (be.cover() != null) {
                    int color = be.cover().getTextureDiffuseColor() | 0xff000000;
                    if (positive && end > 0) span.collar(.32f, .041f, color);
                    if (negative && start < 0) span.collar(-.32f, .041f, color);
                    if (bare) span.collar(0, .041f, color);
                }
            }
            pose.popPose();
        }
    }

    private record Span(PoseStack.Pose pose, VertexConsumer out, float start, float end,
                        int light, int overlay, TextureAtlasSprite white) {
        private void fitting(CopperlineConduitBlock.Link link, int sign) {
            // Keep extraction legible without putting a gear across the cargo opening.
            collar(sign * .48f, .016f, link == CopperlineConduitBlock.Link.EXTRACT ? 0xffffae46 : 0xff366760);
            if (link == CopperlineConduitBlock.Link.EXTRACT) collar(sign * .438f, .009f, 0xffffae46);
        }

        private void frame(TextureAtlasSprite rim) {
            for (int i = 0; i < 4; i++) {
                wall(rim, i, -SHOULDER, -SHOULDER + EDGE, RADIUS, 0xffffffff);
                wall(rim, i, SHOULDER - EDGE, SHOULDER, RADIUS, 0xffffffff);
            }
        }

        private void tube(TextureAtlasSprite body, boolean clear) {
            for (int i = 0; i < 4; i++) {
                if (clear) {
                    wall(body, i, -CORE, -CORE + EDGE, CORE, 0xffffffff);
                    wall(body, i, CORE - EDGE, CORE, CORE, 0xffffffff);
                } else {
                    wall(body, i, -CORE, CORE, CORE, 0xffffffff);
                    // One continuous brass helix per block. Clip each face at the
                    // actual span boundaries so short arms never overhang.
                    float origin = -.5f + i * .25f;
                    float width = .0375f;
                    stripe(i, origin, origin + .25f - width, -CORE, width, width);
                    stripe(i, origin + .25f - width, origin + .25f, CORE - width, width, 0);
                    float previous = i == 0 ? .5f : origin;
                    stripe(i, previous - width, previous, -CORE, 0, width);
                }
            }
        }

        private void stripe(int i, float low, float high, float x, float first, float last) {
            float a = Math.max(start, low), b = Math.min(end, high);
            if (b <= a) return;
            float left = first == 0 ? 0 : 1;
            float right = last == 0 ? 0 : 1;
            float r = CORE + .00045f;
            side(i, x + left*(a-low), r, a, 0, 0, white, 0xffffc779);
            side(i, x + first + right*(a-low), r, a, 1, 0, white, 0xffffc779);
            side(i, x + first + right*(b-low), r, b, 1, 1, white, 0xffffc779);
            side(i, x + left*(b-low), r, b, 0, 1, white, 0xffffc779);
        }

        private void wall(TextureAtlasSprite sprite, int i, float x, float u, float r, int color) {
            side(i,x,r,start,0,start+.5f,sprite,color);
            side(i,u,r,start,1,start+.5f,sprite,color);
            side(i,u,r,end,1,end+.5f,sprite,color);
            side(i,x,r,end,0,end+.5f,sprite,color);
        }

        private void side(int i, float x, float r, float z, float u, float v, TextureAtlasSprite sprite, int color) {
            int nx = i == 1 ? 1 : i == 3 ? -1 : 0;
            int ny = i == 0 ? 1 : i == 2 ? -1 : 0;
            vertex(x*ny + r*nx, r*ny - x*nx, z, sprite.getU(u), sprite.getV(v), nx,ny,0,color,light);
        }

        private void sleeve(TextureAtlasSprite sprite, float lift, float a, float b, int color) {
            float r = RADIUS + lift;
            quad(sprite, -SHOULDER, r, SHOULDER, r, 0, 1, color, light, a, b, a+.5f, b+.5f);
            quad(sprite, r, SHOULDER, r, -SHOULDER, 1, 0, color, light, a, b, a+.5f, b+.5f);
            quad(sprite, SHOULDER, -r, -SHOULDER, -r, 0, -1, color, light, a, b, a+.5f, b+.5f);
            quad(sprite, -r, -SHOULDER, -r, SHOULDER, -1, 0, color, light, a, b, a+.5f, b+.5f);
        }

        private void collar(float center, float radius, int color) {
            float a = center - radius, b = center + radius;
            sleeve(white, .005f, a, b, color);
            for (int sx = -1; sx <= 1; sx += 2) for (int sy = -1; sy <= 1; sy += 2)
                strip(sx, sy, white, a, b, 0, 0, 1, color, light, .005f);
        }

        private void channel(int sx, int sy, TextureAtlasSprite sprite, int power) {
            int glow = Math.max(light & 255, power * 16) | (light & 0xffff0000);
            int shade = power == 0 ? 201 : 216 + power * 39 / 15;
            strip(sx, sy, sprite, start, end, 0, start + .5f, end + .5f, 0xff000000 | shade * 0x010101, glow, 0);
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

        // An inset on the single bevel face, with a sub-pixel depth offset for live readings.
        private void strip(int sx, int sy, TextureAtlasSprite sprite, float a, float b, float margin,
                           float v0, float v1, int color, int glow, float lift) {
            float lo = SHOULDER + margin * DIAGONAL, hi = RADIUS + lift - margin * DIAGONAL;
            quad(sprite, lo*sx, hi*sy, hi*sx, lo*sy, DIAGONAL*sx, DIAGONAL*sy, color, glow, a, b, v0, v1);
        }

        private void quad(TextureAtlasSprite sprite, float x, float y, float u, float v,
                          float nx, float ny, int color, int glow, float a, float b, float v0, float v1) {
            float top = sprite.getV(v0), bottom = sprite.getV(v1);
            vertex(x,y,a, sprite.getU0(),top, nx,ny,0, color,glow);
            vertex(u,v,a, sprite.getU1(),top, nx,ny,0, color,glow);
            vertex(u,v,b, sprite.getU1(),bottom, nx,ny,0, color,glow);
            vertex(x,y,b, sprite.getU0(),bottom, nx,ny,0, color,glow);
        }

        // The housing stays fixed. A square-keyed bronze bush spins inside the octagonal rim.
        private void bearing(TextureAtlasSprite rim) {
            for (int i = 0; i < 4; i++)
                lip(rim, HUB_RADIUS, 1, i, HUB_RADIUS, HUB_RADIUS, SOCKET, SOCKET);
        }

        // A 16-sided bearing leaves room for the diagonal of the square shaft.
        // The stationary bezel sits just in front of the moving disc. Its slight
        // radial overlap covers the scalloped gap at every rotation angle.
        private static final float SIN_22 = .38268343f, COS_22 = .92387953f;

        private void socket(TextureAtlasSprite rim, int sign) {
            float z = sign * STOP, r = 2.95f / 16, inner = CORE - EDGE;
            for (int i = 0; i < 4; i++) {
                for (int side = -1; side <= 1; side += 2) {
                    point(rim,z,sign,i,0,r,0,0);
                    point(rim,z,sign,i,side*r*SIN_22,r*COS_22,.5f,0);
                    point(rim,z,sign,i,side*inner*.5f,inner,.5f,1);
                    point(rim,z,sign,i,0,inner,0,1);
                    point(rim,z,sign,i,side*r*SIN_22,r*COS_22,.5f,0);
                    point(rim,z,sign,i,side*r*DIAGONAL,r*DIAGONAL,1,0);
                    point(rim,z,sign,i,side*inner,inner,1,1);
                    point(rim,z,sign,i,side*inner*.5f,inner,.5f,1);
                }
            }
        }

        private void endRim(TextureAtlasSprite rim, int sign) {
            float z = sign * (STOP + .00075f), corner = SOCKET * DIAGONAL;
            for (int i = 0; i < 4; i++) {
                for (int side = -1; side <= 1; side += 2) {
                    point(rim,z,sign,i,0,RADIUS,0,0);
                    point(rim,z,sign,i,side*SHOULDER,RADIUS,.5f,0);
                    point(rim,z,sign,i,side*SOCKET*SIN_22,SOCKET*COS_22,.5f,1);
                    point(rim,z,sign,i,0,SOCKET,0,1);
                    float mid = (RADIUS + SHOULDER) / 2;
                    point(rim,z,sign,i,side*SHOULDER,RADIUS,.5f,0);
                    point(rim,z,sign,i,side*mid,mid,1,0);
                    point(rim,z,sign,i,side*corner,corner,1,1);
                    point(rim,z,sign,i,side*SOCKET*SIN_22,SOCKET*COS_22,.5f,1);
                }
            }
        }

        private void lip(TextureAtlasSprite sprite, float z, int sign, int i, float width, float height, float x, float y) {
            point(sprite, z, sign, i, -width, height, 0, 0);
            point(sprite, z, sign, i, width, height, 1, 0);
            point(sprite, z, sign, i, x, y, 1, 1);
            point(sprite, z, sign, i, -x, y, 0, 1);
        }

        private void point(TextureAtlasSprite sprite, float z, int sign, int i, float x, float y, float u, float v) {
            float px = switch(i) { case 0 -> x; case 1 -> y; case 2 -> -x; default -> -y; };
            float py = switch(i) { case 0 -> y; case 1 -> -x; case 2 -> -y; default -> x; };
            vertex(px, py, z, sprite.getU(u), sprite.getV(v), 0, 0, sign, 0xffffffff, light);
        }

        private void cap(TextureAtlasSprite sprite, float z, int nz, float r) {
            lip(sprite, z, nz, 0, r, r, r, -r);
        }

        private void vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz, int color, int glow) {
            out.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay)
                    .setLight(glow).setNormal(pose, nx, ny, nz);
        }
    }
}
