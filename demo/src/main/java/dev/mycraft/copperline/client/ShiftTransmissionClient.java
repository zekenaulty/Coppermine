package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.mycraft.copperline.*;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.Direction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class ShiftTransmissionClient {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){e.registerBlockEntityRenderer(ShiftTransmissionContent.ENTITY.get(),Renderer::new);}
    public static final class Renderer extends KineticBlockEntityRenderer<ShiftTransmissionEntity>{
        public Renderer(BlockEntityRendererProvider.Context c){super(c);}
        @Override protected void renderSafe(ShiftTransmissionEntity be,float dt,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            var s=be.getBlockState();
            for(var face:Direction.values()){
                if(!be.transmission().hasShaftTowards(be.getLevel(),be.getBlockPos(),s,face))continue;
                float offset=getRotationOffsetForPosition(be,be.getBlockPos(),face.getAxis());
                float degrees=(AnimationTickHolder.getRenderTime(be.getLevel())*be.getSpeed()*3/10)%360;
                float radians=(degrees*be.getRotationSpeedModifier(face)+offset)*(float)Math.PI/180;
                var shaft=CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF,s,face);
                kineticRotationTransform(shaft,be,face.getAxis(),radians,light).renderInto(pose,buffers.getBuffer(RenderType.solid()));
            }
            // Inspection gears on the closed cover. The original shaft render above is unchanged.
            pose.pushPose();pose.translate(.5,.5,.5);
            var axis=s.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS);
            if(axis==Direction.Axis.X)pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(90));
            if(axis==Direction.Axis.Z)pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(90));
            pose.translate(-.5,-.5,-.5);
            float a=AnimationTickHolder.getRenderTime(be.getLevel())*be.getSpeed()*3/10;
            MachineDetailClient.cog(pose,buffers,light,5.8,16.25,8,.24f,a,Direction.Axis.Y);
            MachineDetailClient.cog(pose,buffers,light,9.8,16.25,8,.24f,-a,Direction.Axis.Y);
            pose.popPose();
        }
    }
}
