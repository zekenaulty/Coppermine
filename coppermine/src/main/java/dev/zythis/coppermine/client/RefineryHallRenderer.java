package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zythis.coppermine.AdvancedRefineryEntity;
import dev.zythis.coppermine.FoundryContent;
import dev.zythis.coppermine.FoundrySupportEntity;
import dev.zythis.coppermine.RefineryHall.Status;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The installed casting supports a long rear rail. The top of the compact plant stays open. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class RefineryHallRenderer implements BlockEntityRenderer<FoundrySupportEntity> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(FoundryContent.END.get(), context -> new RefineryHallRenderer());
    }

    @Override public AABB getRenderBoundingBox(FoundrySupportEntity end) {
        return new AABB(end.getBlockPos()).expandTowards(end.across().getStepX() * 4, 1, end.across().getStepZ() * 4)
                .inflate(1, 0, 1);
    }

    @Override public void render(FoundrySupportEntity end, float delta, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        if (!end.fitted() || end.hallStatus() == Status.LOOSE) return;
        var center = end.getBlockPos().relative(end.across(), 2);
        var level = end.getLevel();
        if (level == null || !level.hasChunkAt(center)
                || !(level.getBlockEntity(center) instanceof AdvancedRefineryEntity plant) || !plant.hallCoupled()) return;
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-end.across().getClockWise().toYRot()));
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        new Bench(pose, buffers, light).draw(end.hallStatus(), end.travel(delta));
        pose.popPose();
    }

    private record Bench(PoseStack pose, MultiBufferSource buffers, int light) {
        private static final Block IRON = Blocks.IRON_BLOCK, RAIL = Blocks.POLISHED_DEEPSLATE;
        private static final Block TRIM = Blocks.CUT_COPPER, JACKET = Blocks.COPPER_BLOCK;
        private static final int[] ENDS = {0, 64}, RIBS = {4, 18, 32, 46, 60};

        private void draw(Status status, float travel) {
            // Bearing saddles carry the same iron bed high enough for a shaft to pass underneath.
            bar(RAIL, 58, 12, -6, 12, 4, 12);
            for (int x : ENDS) {
                bar(TRIM, x-6, 16, -18, 12, 2, 22);
                bar(RAIL, x-4, 18, -8, 8, 8, 6);
                bar(IRON, x-3, 26, -8, 6, 1, 6);
            }
            bar(RAIL, -7, 18, -21, 78, 2, 12);
            bar(IRON, -7, 20, -21, 78, 1, 2);
            bar(IRON, -7, 20, -11, 78, 1, 2);
            for (int x : RIBS) {
                bar(TRIM, x-1, 17.8, -21.2, 2, 2.4, 12.4);
                bar(IRON, x-.5, 18.4, -8.8, 1, 1, .4);
            }

            // The spool rotates with the accepted forward stroke. A dark core leaves the return cutter.
            float drawn = Math.min(1, travel / .75f);
            float stroke = travel <= .75f ? drawn : (1 - travel) * 4;
            spool(drawn);
            bar(IRON, 5, 21, -18, 4, 8, 6);
            bar(TRIM, 4, 29, -19, 6, 1.5, 8);
            bar(RAIL, 4.9, 23, -12, 4.2, 3, 1);
            float head = 12 + 44 * stroke;
            if (travel > 0 && status != Status.HELD) {
                bar(JACKET, 9, 23, -16.4, head-9, 3, 3);
                if (travel > .75f) bar(RAIL, head, 23, -16.4, 57-head, 3, 3);
            }
            bar(RAIL, head-3, 21, -20, 6, 2, 10);
            bar(TRIM, head-2, 23, -18, 4, 5, 6);
            bar(IRON, head-2.5, 27, -18.5, 5, 2, 7);
            bar(IRON, head-1, 22, -12, 2, 4, 2);
            bar(TRIM, 58, 21, -18, 10, 6, 6);
            bar(IRON, 57, 26, -19, 12, 1, 8);

            // A held order is still inside the plant. Leave the exit tray visibly full until all 32 fit.
            if (status == Status.HELD) {
                for (int i = 0; i < 4; i++) {
                    bar(JACKET, 59+i*2.5, 27, -18, 2.2, 2.2, 9);
                    bar(RAIL, 59.35+i*2.5, 27.35, -9, 1.5, 1.5, .15);
                }
            }
            var flag = switch (status) {
                case COLD, SIGNAL, FRAME, DRIVE, RECIPE, FAULT -> Blocks.RED_CONCRETE;
                case HELD, STOCK -> Blocks.YELLOW_CONCRETE;
                case READY -> Blocks.LIME_CONCRETE;
                default -> Blocks.OXIDIZED_COPPER;
            };
            bar(flag, 62, 20, -2, 4, 4, 1);
        }

        private void spool(float turns) {
            pose.pushPose();
            pose.translate(-1, 25, -15);
            pose.mulPose(Axis.ZP.rotationDegrees(720 * turns));
            // Two crossed octagonal flanges and a bright strip leading into the die.
            for (int i = 0; i < 2; i++) {
                bar(IRON, -4.5, -4.5, -4, 9, 9, 1);
                bar(JACKET, -3.7, -3.7, -3, 7.4, 7.4, 6);
                bar(IRON, -4.5, -4.5, 3, 9, 9, 1);
                pose.mulPose(Axis.ZP.rotationDegrees(45));
            }
            bar(RAIL, -1.6, -1.6, 4, 3.2, 3.2, 1);
            bar(TRIM, -1, 1, 4.05, 2, 3, .5);
            pose.popPose();
        }

        private void bar(Block material, double x, double y, double z, double w, double h, double d) {
            pose.pushPose();
            pose.translate(x, y, z);
            pose.scale((float)w, (float)h, (float)d);
            CachedBuffers.block(material.defaultBlockState()).light(light).renderInto(pose, buffers.getBuffer(RenderType.solid()));
            pose.popPose();
        }
    }
}
