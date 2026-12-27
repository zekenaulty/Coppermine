package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zythis.coppermine.FoundryContent;
import dev.zythis.coppermine.FoundryEntity;
import dev.zythis.coppermine.FoundryScene;
import dev.zythis.coppermine.FoundryScene.Stage;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The upper layer is the existing swept volume. +X goes to the outlet and +Z faces the operator. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class FoundryRenderer implements BlockEntityRenderer<FoundryEntity> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(FoundryContent.ENTITY.get(), context -> new FoundryRenderer());
    }

    @Override public AABB getRenderBoundingBox(FoundryEntity foundry) {
        return new AABB(foundry.getBlockPos()).inflate(2, 1, 2);
    }

    @Override public void render(FoundryEntity foundry, float partialTick, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        var scene = foundry.scene();
        if (scene.stage() == Stage.LOOSE) return;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-foundry.front().toYRot()));
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        new Works(pose, buffers, light).draw(scene, foundry.tip(partialTick));
        pose.popPose();
    }

    private record Works(PoseStack pose, MultiBufferSource buffers, int light) {
        private static final Block IRON = Blocks.IRON_BLOCK, STEEL = Blocks.POLISHED_DEEPSLATE;
        private static final Block BAND = Blocks.COPPER_BLOCK, EDGE = Blocks.CUT_COPPER, LINING = Blocks.MUD_BRICKS;
        private static final ResourceLocation METAL = ResourceLocation.withDefaultNamespace("block/lava_still");
        private static final float AXLE_X = 4.5f, AXLE_Y = 25.6f, RADIUS = 5.4f, DEPTH = 6;
        private static final int[] SEATS = {-32, 32}, STANDS = {-35, -12}, POSTS = {28, 36},
                STOPS = {4, 37}, CLAMPS = {6, 18, 33};
        private static final float[] UPRIGHTS = {-6.3f, 5.35f};

        private void draw(FoundryScene s, float tipped) {
            frame(s);
            // Keep the casting clear of the pot's entire swing. The lip projects forward over the bed.
            pose.pushPose();
            pose.translate(0, 0, -4);
            feed(s);
            crucible(s, tipped);
            pose.popPose();
            pose.pushPose();
            pose.translate(0, 0, 4);
            bed(s, tipped);
            pose.popPose();
        }

        /** The bearing, stop arm and two dissimilar service ends arrive together on Form. */
        private void frame(FoundryScene s) {
            for (int end : SEATS) {
                bar(STEEL, end - 7, 12, -7, 14, 4, 14);
                bar(BAND, end - 7.4, 14, -7.4, 14.8, 1.6, 14.8);
                bar(STEEL, end - 6, 16, -7, 12, .55, 28);
                bar(EDGE, end - 5, 16.55, 17, 10, .9, 4);
                bar(IRON, end - 4, 17.45, 18, 1.5, .55, 1.5);
                bar(IRON, end + 2.5, 17.45, 18, 1.5, .55, 1.5);
            }
            bar(STEEL, -38, 16, -5, 76, 1, 8);
            bar(BAND, -38, 16, 3, 76, .8, .8);
            bar(STEEL, -2, 17, -8, 12, 10, 3.5);
            bar(EDGE, -2.5, 26, -8.5, 13, 2, 4);
            bar(IRON, AXLE_X - 1.5, AXLE_Y - 1.5, -12, 3, 3, 8.4);
            // Create's cog helper takes pixel coordinates and internally changes the scale.
            pose.pushPose();
            pose.scale(16, 16, 16);
            float angle = 360 * (s.dryTurn() + 2 * s.tipped());
            MachineDetailClient.cog(pose, buffers, light, AXLE_X, AXLE_Y, -9, .77f, angle, Direction.Axis.Z);
            pose.popPose();
            bar(STEEL, -7, 16, 5, 3, 1, 7);
            bar(STEEL, -7, 17, 9, 3, 3, 3);
            bar(STEEL, -7.3, 19, 8.7, 3.6, 1.6, 3.6);
            // A dropped red stop arm is distinct from an empty or cooled machine, even in silhouette.
            pose.pushPose();
            pose.translate(-5.5, 20, 12.4);
            pose.mulPose(Axis.ZP.rotationDegrees(s.stopped() ? 0 : -68));
            bar(s.stopped() ? Blocks.RED_CONCRETE : BAND, -7, -.8, 0, 8, 1.6, .9);
            bar(IRON, -6.5, -.95, -.1, 1.2, 1.9, 1.1);
            bar(STEEL, -.6, -.6, .9, 1.2, 1.2, .55);
            pose.popPose();
        }

        private void feed(FoundryScene s) {
            // A gravity rack. Each group of sixteen paid deliveries advances the queue by one place.
            for (int x : STANDS) {
                bar(STEEL, x, 17, -2, 3, 10, 9);
                bar(EDGE, x - .5, 18, -2.5, 4, 4, 10);
                bar(IRON, x + .8, 19.25, 7.5, 1.4, 1.4, .65);
            }
            // The rack advances four pitches per revolution. The drive holds when there is no paid heat.
            bar(STEEL, -32, 20, .5, 20, 2, 3);
            bar(IRON, -23, 19.5, 1, 3, 3, 6.5);
            pose.pushPose();
            pose.scale(16, 16, 16);
            MachineDetailClient.cog(pose, buffers, light, -21.5, 21, 6, .53f, -360 * s.melted(), Direction.Axis.Z);
            pose.popPose();
            pose.pushPose();
            pose.translate(-3, 26, 0);
            pose.mulPose(Axis.ZP.rotationDegrees(-3));
            // Keep the nose left of the pot's entire swing (4.5 - hypot(6.3, 7) ≈ -4.92).
            double length = 32.5;
            bar(STEEL, -35, -2, -.5, length, 2, 9);
            bar(BAND, -35, -1.1, 8.5, length, 1.7, .8);
            bar(BAND, -35, -1.1, -1.3, length, 1.7, .8);
            bar(EDGE, -35, 0, -1.2, 1.5, 2.4, 10.4);
            int count = s.stage() == Stage.MELTING ? 4 - s.deliveries() / 16 : s.iron();
            float advance = s.stage() == Stage.MELTING ? s.deliveries() % 16 / 16f : 0;
            for (int i = 0; i < count; i++) {
                double slide = (i == 0 ? 11 : 6.5) * Math.min(1, advance * 1.6);
                double dip = i == 0 ? Math.max(0, (advance - .5) * 2) : 0;
                double side = 4.25 * (1 - dip * .85);
                bar(IRON, -7 - i * 6.5 + slide - side / 2, .05 - dip * 4, 4 - side / 2, side, side, side);
            }
            pose.popPose();
        }

        /**
         * The pot pivots on its rim. Find the angle which leaves the paid share behind the lip.
         * The horizontal free surface first cuts both walls, then the floor and the outlet wall.
         * In the latter case the remaining cross section is a triangle.
         */
        private void crucible(FoundryScene s, float tipped) {
            float fraction = 0, angle = 0;
            if (s.stage() == Stage.MELTING) fraction = s.melted();
            else if (s.stage() == Stage.TIPPING) {
                fraction = 1 - tipped;
                angle = tilt(fraction);
            } else if (s.stage() == Stage.COOLING) angle = Mth.HALF_PI * s.reservoir();
            else if (s.stage() == Stage.EMPTY && s.dryTurn() < 1)
                angle = .55f * Mth.sin(s.dryTurn() * Mth.PI);
            pose.pushPose();
            pose.translate(AXLE_X, AXLE_Y, 0);
            pose.mulPose(Axis.ZP.rotation(-angle));
            bar(STEEL, -6.3, -7, .4, 12.6, 1, 8.9);
            bar(LINING, -6.3, -6, .4, 12.6, 6, 1);
            bar(LINING, -6.3, -6, 1.4, .9, 6, 7);
            bar(LINING, 5.4, -6, 1.4, .9, 6, 7);
            // Inspection slit between the bottom shoe and the retaining band.
            bar(BAND, -6.35, -6.8, 8.4, 12.7, 1.5, 1.2);
            bar(BAND, -6.35, -.75, 8.4, 12.7, .95, 1.2);
            for (float x : UPRIGHTS) {
                bar(STEEL, x, -5.3, 8.4, .95, 4.55, .9);
                bar(IRON, x, -6.65, 9.6, .95, .95, .4);
            }
            bar(STEEL, 4.4, -.55, 9.6, 1.55, .65, 5.4);
            if (fraction > 0) pool(fraction, angle);
            if (s.pouring()) hot(4.65, .1, 8.25, 1.1, .3, 6.75);
            pose.popPose();
            if (s.pouring() && tipped > 0) {
                double x = AXLE_X + RADIUS * Math.cos(angle);
                double y = AXLE_Y - RADIUS * Math.sin(angle);
                hot(x - .6, 17, 14, 1.25, y - 16.75, 1.4);
            }
        }

        private static float tilt(float fraction) {
            double slope = DEPTH / (2 * RADIUS);
            return (float) Math.atan(fraction >= .5f ? 2 * slope * (1 - fraction) : slope / (2 * fraction));
        }

        private void pool(float fraction, float angle) {
            float left = angle == 0 ? -RADIUS : RADIUS - 2 * RADIUS * Math.min(1, 2 * fraction);
            float low = angle == 0 ? DEPTH * (fraction - 1) : -DEPTH * Math.min(1, 2 * (1 - fraction));
            float high = angle == 0 ? low : 0;
            var texture = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(METAL);
            // Visible front section and the surface. Coordinates are in pot space before the tilt.
            vertex(texture, left, -DEPTH, 8.35f, 0, 1);
            vertex(texture, RADIUS, -DEPTH, 8.35f, 1, 1);
            vertex(texture, RADIUS, high, 8.35f, 1, 0);
            vertex(texture, left, low, 8.35f, 0, 0);
            vertex(texture, left, low, 8.35f, 0, 1);
            vertex(texture, RADIUS, high, 8.35f, 1, 1);
            vertex(texture, RADIUS, high, 1.4f, 1, 0);
            vertex(texture, left, low, 1.4f, 0, 0);
        }

        private void vertex(TextureAtlasSprite sprite, float x, float y, float z, float u, float v) {
            var p = pose.last();
            buffers.getBuffer(RenderType.solid()).addVertex(p, x, y, z).setColor(-1)
                    .setUv(sprite.getU(u), sprite.getV(v)).setLight(LightTexture.FULL_BRIGHT).setNormal(p, 0, 1, 0);
        }

        private void bed(FoundryScene s, float tipped) {
            // The rear tank feeds from the far end. Its blue sight glass falls only on serviced ticks.
            bar(STEEL, 28, 17, -7, 10, 1, 8);
            bar(EDGE, 28, 18, -7, 10, 10, 2);
            for (int x : POSTS) bar(BAND, x, 18, -5, 2, 10, 6);
            bar(STEEL, 27.5, 28, -7.5, 11, 1, 9);
            bar(IRON, 30, 18, -4.8, 6, 10, 1);
            if (s.water() > 0) bar(Blocks.LIGHT_BLUE_CONCRETE, 30, 18, -3.8, 6, 10 * s.reservoir(), 4.5);
            for (int y = 20; y < 28; y += 2) bar(IRON, 35, y, .75, 2.5, .42, .4);
            bar(BAND, 23, 25, -4, 5, 2, 2);
            bar(BAND, 22, 23, -4, 2, 4, 10);
            if (s.status() == FoundryEntity.Status.QUENCH)
                bar(Blocks.LIGHT_BLUE_CONCRETE, 22.4, 18.5, 4.4, 1.2, 4.5, 1.2);
            bar(STEEL, 4, 16, 3.05, 34, .6, 9);
            if (!s.mold() && s.stage() != Stage.READY) return;
            if (s.mold()) {
                bar(LINING, 4, 16.6, 2.5, 34, 2.9, 1);
                bar(LINING, 4, 16.6, 11, 34, 1.1, 1.4);
                for (int x : STOPS) bar(EDGE, x, 16.6, 3.5, 1, 2.8, 7.5);
            }
            if (s.stage() == Stage.TIPPING && tipped > 0) hot(5, 16.65, 3.5, 32, 2.7 * tipped, 7.5);
            if (s.stage() == Stage.COOLING) {
                double cold = 32 * (1 - s.reservoir());
                if (cold > 0) bar(STEEL, 5, 16.65, 3.5, cold, 2.7, 7.5);
                hot(5 + cold, 16.65, 3.5, 32 - cold, 2.7, 7.5);
            }
            if (s.stage() == Stage.READY) {
                bar(STEEL, 5, 17.85, 3.5, 32, 2.9, 7.5);
                for (int x : CLAMPS) {
                    bar(IRON, x, 20.75, 4.5, 3, .7, 5.5);
                    bar(BAND, x, 18.25, 11, 3, 2, .5);
                }
                bar(BAND, 36.5, 20.75, 5, 1.5, 3, 5);
                bar(IRON, 36, 23.75, 4, 3, 1, 7);
            }
        }

        private void hot(double x, double y, double z, double w, double h, double d) {
            block(Blocks.SHROOMLIGHT, LightTexture.FULL_BRIGHT, x, y, z, w, h, d);
            // Keep the same incandescent surface from the sight glass through the lip to the mold.
            var texture = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(METAL);
            float left = (float) x, right = (float) (x + w), top = (float) (y + h), front = (float) (z + d + .01);
            vertex(texture, left, (float) y, front, 0, 1);
            vertex(texture, right, (float) y, front, 1, 1);
            vertex(texture, right, top, front, 1, 0);
            vertex(texture, left, top, front, 0, 0);
        }

        private void bar(Block material, double x, double y, double z, double w, double h, double d) {
            block(material, light, x, y, z, w, h, d);
        }

        private void block(Block material, int packed, double x, double y, double z, double w, double h, double d) {
            pose.pushPose();
            pose.translate(x, y, z);
            pose.scale((float) w, (float) h, (float) d);
            CachedBuffers.block(material.defaultBlockState()).light(packed)
                    .renderInto(pose, buffers.getBuffer(RenderType.solid()));
            pose.popPose();
        }
    }
}
