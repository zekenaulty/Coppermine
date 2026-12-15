package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.mycraft.copperline.CompoundGearboxBlock;
import dev.mycraft.copperline.CompoundGearboxContent;
import dev.mycraft.copperline.CompoundGearboxEntity;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** A visible compound train driven exclusively by the network's actual shaft speeds. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class CompoundGearboxClient {
    private CompoundGearboxClient() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CompoundGearboxContent.ENTITY.get(), Renderer::new);
    }

    public static final class Renderer extends KineticBlockEntityRenderer<CompoundGearboxEntity> {
        public Renderer(BlockEntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public int getViewDistance() {
            return 32;
        }

        @Override
        protected void renderSafe(CompoundGearboxEntity gearbox, float partialTicks, PoseStack pose,
                                  MultiBufferSource buffers, int light, int overlay) {
            var state = gearbox.getBlockState();
            Direction high = state.getValue(CompoundGearboxBlock.FACING);
            Direction low = high.getOpposite();
            float time = AnimationTickHolder.getRenderTime(gearbox.getLevel());
            for (Direction face : new Direction[]{low, high}) {
                // Keep the native connection at the block boundary, but stop the
                // spindle inside its bearing instead of through the offset cogs.
                pose.pushPose();
                pose.translate(.5 + face.getStepX() * 5d / 16,
                    .5 + face.getStepY() * 5d / 16, .5 + face.getStepZ() * 5d / 16);
                pose.scale(face.getAxis() == Direction.Axis.X ? .375f : 1,
                    face.getAxis() == Direction.Axis.Y ? .375f : 1,
                    face.getAxis() == Direction.Axis.Z ? .375f : 1);
                pose.translate(-.5, -.5, -.5);
                float angle = time * gearbox.shaftSpeed(face) * .3f;
                float offset = getRotationOffsetForPosition(gearbox, gearbox.getBlockPos(), face.getAxis());
                var shaft = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, face);
                kineticRotationTransform(shaft, gearbox, face.getAxis(),
                    (angle % 360 + offset) * (float) Math.PI / 180, light)
                    .renderInto(pose, buffers.getBuffer(RenderType.solid()));
                pose.popPose();
            }

            pose.pushPose();
            orient(pose, high);
            int stages = gearbox.gearbox().stages();
            // In model coordinates the positive Z axis points to LOW. Reverse the
            // local sign when orienting that axis against the world-positive axis.
            float rpm = gearbox.shaftSpeed(low) * -high.getAxisDirection().getStep();
            float phase = 0;
            for (int stage = 0; stage < stages; stage++) {
                double z = 13 - (stage + .5) * 10 / stages;
                double driverX = stage % 2 == 0 ? 5.14 : 10.86;
                double pinionX = stage % 2 == 0 ? 10.86 : 5.14;
                float angle = time * rpm * .3f + phase;
                gear(AllPartialModels.SHAFTLESS_LARGE_COGWHEEL, pose, buffers, light,
                    driverX, z, angle);
                gear(AllPartialModels.SHAFTLESS_COGWHEEL, pose, buffers, light,
                    pinionX, z, 22.5f - 2 * angle);
                // Each pinion and the next stage's large wheel share a compound
                // axle. Their phase and speed remain continuous through the train.
                rpm *= -2;
                phase = 22.5f - 2 * phase;
            }
            pose.popPose();
        }

        private static void orient(PoseStack pose, Direction high) {
            pose.translate(.5, .5, .5);
            switch (high) {
                case EAST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
                case SOUTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
                case WEST -> pose.mulPose(Axis.YP.rotationDegrees(90));
                case UP -> pose.mulPose(Axis.XP.rotationDegrees(90));
                case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(-90));
                default -> { }
            }
            pose.translate(-.5, -.5, -.5);
        }

        private static void gear(PartialModel model, PoseStack pose, MultiBufferSource buffers,
                                 int light, double x, double z, float degrees) {
            pose.pushPose();
            pose.translate(x / 16, .5, z / 16);
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.mulPose(Axis.YP.rotationDegrees(degrees % 360));
            pose.scale(.26f, .26f, .26f);
            pose.translate(-.5, -.5, -.5);
            CachedBuffers.partial(model, AllBlocks.COGWHEEL.getDefaultState()).light(light)
                .renderInto(pose, buffers.getBuffer(RenderType.cutoutMipped()));
            pose.popPose();
        }
    }
}
