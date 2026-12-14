package dev.mycraft.copperline.client;

import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.OrientedRotatingVisual;
import dev.engine_room.flywheel.lib.model.Models;
import dev.engine_room.flywheel.lib.visualization.SimpleBlockEntityVisualizer;
import dev.mycraft.copperline.PowerContent;
import dev.mycraft.copperline.PowerGeneratorEntity;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.SuperByteBuffer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** A generator turns a half shaft out of its bottom, drawn like a Create motor's. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class PowerClient {
    private PowerClient() {}

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> SimpleBlockEntityVisualizer.builder(PowerContent.GENERATOR_ENTITY.get())
                .factory((ctx, be, partialTick) -> new OrientedRotatingVisual<>(ctx, be, partialTick, Direction.SOUTH, Direction.DOWN,
                        Models.partial(AllPartialModels.SHAFT_HALF)))
                .skipVanillaRender(be -> false).apply());
    }

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(PowerContent.GENERATOR_ENTITY.get(), GeneratorRenderer::new);
    }

    static final class GeneratorRenderer extends KineticBlockEntityRenderer<PowerGeneratorEntity> {
        GeneratorRenderer(BlockEntityRendererProvider.Context context) { super(context); }
        @Override protected SuperByteBuffer getRotatedModel(PowerGeneratorEntity be, BlockState state) {
            return CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, Direction.DOWN);
        }
    }
}
