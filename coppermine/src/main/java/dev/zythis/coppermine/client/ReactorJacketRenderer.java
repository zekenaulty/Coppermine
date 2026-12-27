package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zythis.coppermine.CompactReactorBlock;
import dev.zythis.coppermine.CompactReactorContent;
import dev.zythis.coppermine.CompactReactorEntity;
import dev.zythis.coppermine.ReactorJacket.Side;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The visible clamp is a commissioning receipt. Only committed heat moves the sight glass. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class ReactorJacketRenderer implements BlockEntityRenderer<CompactReactorEntity> {
    @SubscribeEvent public static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CompactReactorContent.ENTITY.get(), ctx -> new ReactorJacketRenderer());
    }

    @Override public AABB getRenderBoundingBox(CompactReactorEntity reactor) {
        return new AABB(reactor.getBlockPos()).inflate(1, 1, 1);
    }

    @Override public void render(CompactReactorEntity reactor, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        var state = reactor.getBlockState();
        int banks = state.getValue(CompactReactorBlock.JACKET);
        var level = reactor.getLevel();
        if (banks == 0 || level == null) return;
        var center = reactor.getBlockPos();
        var front = reactor.front();
        boolean hot = state.getValue(BlockStateProperties.LIT);
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot()));
        pose.translate(-.5, 0, -.5);
        for (Side side : Side.values()) {
            if ((banks & (1 << side.ordinal())) == 0) continue;
            var pos = side.header(center, front);
            if (!level.hasChunkAt(pos)) continue;
            var header = level.getBlockState(pos);
            if (!header.is(CompactReactorContent.HEADER.get())
                    || !pos.relative(header.getValue(BlockStateProperties.HORIZONTAL_FACING)).equals(center)
                    || !level.getBlockState(pos.above()).is(CompactReactorContent.FIN.get())) continue;
            // Local south faces the service aisle. A brass latch bridges the seam at each fitted header.
            float x = side == Side.LEFT ? -8 : 24;
            box(Blocks.CUT_COPPER, (x + 8) / 2, 6, 15, 8, 4, 1.6F, pose, buffers, light, overlay);
            box(Blocks.GOLD_BLOCK, (x + 8) / 2, 7, 16, 3, 2, 1, pose, buffers, light, overlay);
            box(Blocks.POLISHED_BLACKSTONE, x, 9, 15, 4, 21, .6F, pose, buffers, light, overlay);
            if (hot) {
                box(Blocks.ORANGE_CONCRETE, x, 10, 15.3F, 2, 19, .5F, pose, buffers, LightTexture.FULL_BRIGHT, overlay);
                float rise = ((level.getGameTime() % 24) + partialTick) / 24F;
                box(Blocks.YELLOW_CONCRETE, x, 10 + 16 * rise, 15.6F, 2, 3, .3F, pose, buffers, LightTexture.FULL_BRIGHT, overlay);
            }
        }
        pose.popPose();
    }

    private static void box(Block block, float x, float y, float z, float w, float h, float d,
                            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate((x - w / 2) / 16, y / 16, z / 16);
        pose.scale(w / 16, h / 16, d / 16);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(block.defaultBlockState(), pose, buffers, light, overlay);
        pose.popPose();
    }
}
