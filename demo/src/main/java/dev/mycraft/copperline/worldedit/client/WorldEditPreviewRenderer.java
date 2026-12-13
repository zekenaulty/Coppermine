package dev.mycraft.copperline.worldedit.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mycraft.copperline.worldedit.common.WorldEditConstants;
import dev.mycraft.copperline.worldedit.common.network.WorldEditPastePreviewPayload;

import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;

/** A half-transparent ghost of the pending paste, drawn with each block's own model and tint. */
@EventBusSubscriber(modid = WorldEditConstants.MODID, value = Dist.CLIENT)
public final class WorldEditPreviewRenderer {
    private static final float PREVIEW_ALPHA = 0.5F;

    private WorldEditPreviewRenderer() {
    }

    @SubscribeEvent
    public static void onRenderLevel(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || !WorldEditClientState.hasPreview()) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        List<WorldEditPastePreviewPayload.PreviewBlock> blocks = WorldEditClientState.getPreviewBlocks();
        if (minecraft.level == null || blocks.isEmpty()) {
            return;
        }

        PoseStack pose = event.getPoseStack();
        Vec3 camera = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        RenderType type = Sheets.translucentCullBlockSheet();
        VertexConsumer ghost = new AlphaVertexConsumer(buffers.getBuffer(type), PREVIEW_ALPHA);
        BlockRenderDispatcher dispatcher = minecraft.getBlockRenderer();
        BlockPos target = WorldEditClientState.getPreviewTarget();
        BlockPos pivot = WorldEditClientState.getPreviewPivot();

        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (WorldEditPastePreviewPayload.PreviewBlock block : blocks) {
            BlockState state = block.state();
            if (state.getRenderShape() != RenderShape.MODEL) {
                continue;
            }
            BlockPos worldPos = target.offset(block.offset()).subtract(pivot);
            int color = minecraft.getBlockColors().getColor(state, minecraft.level, worldPos, 0);
            float red = (color >> 16 & 0xFF) / 255.0F;
            float green = (color >> 8 & 0xFF) / 255.0F;
            float blue = (color & 0xFF) / 255.0F;
            pose.pushPose();
            pose.translate(worldPos.getX(), worldPos.getY(), worldPos.getZ());
            dispatcher.getModelRenderer().renderModel(pose.last(), ghost, state, dispatcher.getBlockModel(state),
                    red, green, blue, LevelRenderer.getLightColor(minecraft.level, worldPos), OverlayTexture.NO_OVERLAY,
                    ModelData.EMPTY, type);
            pose.popPose();
        }
        pose.popPose();
        buffers.endBatch(type);
    }

    /** Scales every vertex's alpha; the model renderer always writes opaque colors. */
    private record AlphaVertexConsumer(VertexConsumer delegate, float alpha) implements VertexConsumer {
        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            delegate.addVertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            delegate.setColor(red, green, blue, Mth.clamp(Math.round(alpha * this.alpha), 0, 255));
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            delegate.setUv(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            delegate.setUv1(u, v);
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            delegate.setUv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            delegate.setNormal(x, y, z);
            return this;
        }
    }
}
