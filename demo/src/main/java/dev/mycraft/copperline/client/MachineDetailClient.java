package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.mycraft.copperline.*;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Decorative rotating parts. This class reads existing state and never changes a kinetic network. */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class MachineDetailClient {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(RefinerContent.COLUMN_ENTITY.get(),c->new DetailRenderer<>(c,Kind.COLUMN));
        e.registerBlockEntityRenderer(RefinerContent.CRUSHER_ENTITY.get(),c->new DetailRenderer<>(c,Kind.CRUSHER));
        e.registerBlockEntityRenderer(RefinerContent.REFINERY_ENTITY.get(),c->new DetailRenderer<>(c,Kind.REFINERY));
        e.registerBlockEntityRenderer(FanModuleContent.WASHING_ENTITY.get(),c->new DetailRenderer<>(c,Kind.WASHER));
        e.registerBlockEntityRenderer(FanModuleContent.THERMAL_ENTITY.get(),c->new DetailRenderer<>(c,Kind.THERMAL));
        e.registerBlockEntityRenderer(FirstLavaContent.COBBLE_CRUCIBLE_ENTITY.get(),c->new DetailRenderer<>(c,Kind.DRILL));
        e.registerBlockEntityRenderer(FirstLavaContent.LAVA_WELL_ENTITY.get(),c->new DetailRenderer<>(c,Kind.DRILL));
    }
    enum Kind { COLUMN,CRUSHER,REFINERY,WASHER,THERMAL,DRILL }
    /** Native Create cog, placed in model-pixel coordinates. Its local rotation axis starts vertical. */
    public static void cog(PoseStack pose,MultiBufferSource buffers,int light,double x,double y,double z,float scale,float angle,Direction.Axis axis){
        part(AllPartialModels.SHAFTLESS_COGWHEEL,pose,buffers,light,x,y,z,scale,angle,axis);
    }
    private static void part(PartialModel model,PoseStack pose,MultiBufferSource buffers,int light,double x,double y,double z,float scale,float angle,Direction.Axis axis){
        pose.pushPose();pose.translate(x/16,y/16,z/16);
        if(model==AllPartialModels.ENCASED_FAN_INNER){
            if(axis==Direction.Axis.Y)pose.mulPose(Axis.XP.rotationDegrees(90));
            if(axis==Direction.Axis.X)pose.mulPose(Axis.YP.rotationDegrees(90));
            // Native fan blades have only a north face. Turn it outward on the rear service cover.
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.mulPose(Axis.ZP.rotationDegrees(angle));
        }else{
            if(axis==Direction.Axis.Z)pose.mulPose(Axis.XP.rotationDegrees(90));
            if(axis==Direction.Axis.X)pose.mulPose(Axis.ZP.rotationDegrees(90));
            pose.mulPose(Axis.YP.rotationDegrees(angle));
        }
        // Recess the fan spindle inside the case while leaving its blades in front of the backplate.
        pose.scale(scale,scale,model==AllPartialModels.ENCASED_FAN_INNER?scale*.2f:scale);pose.translate(-.5,-.5,-.5);
        CachedBuffers.partial(model,AllBlocks.COGWHEEL.getDefaultState()).light(light).renderInto(pose,buffers.getBuffer(RenderType.cutoutMipped()));
        pose.popPose();
    }
    private static float angle(KineticBlockEntity be){return AnimationTickHolder.getRenderTime(be.getLevel())*be.getSpeed()*3/10;}
    private static void facing(PoseStack pose,Direction d){pose.translate(.5,0,.5);pose.mulPose(Axis.YP.rotationDegrees(180-d.toYRot()));pose.translate(-.5,0,-.5);}
    public static final class MillRenderer extends ShaftRenderer<CompactWaterMillEntity>{
        public MillRenderer(BlockEntityRendererProvider.Context c){super(c);}
        @Override protected void renderSafe(CompactWaterMillEntity be,float dt,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            super.renderSafe(be,dt,pose,buffers,light,overlay);
            pose.pushPose();facing(pose,be.getBlockState().getValue(BlockStateProperties.HORIZONTAL_AXIS)==Direction.Axis.Z?Direction.NORTH:Direction.EAST);
            float a=angle(be);
            cog(pose,buffers,light,.75,9,6,.30f,a,Direction.Axis.X);
            cog(pose,buffers,light,.75,9,10.6,.27f,-a,Direction.Axis.X);
            pose.popPose();
        }
    }
    private static final class DetailRenderer<T extends KineticBlockEntity> implements BlockEntityRenderer<T>{
        private final Kind kind;
        DetailRenderer(BlockEntityRendererProvider.Context c,Kind kind){this.kind=kind;}
        @Override public int getViewDistance(){return 32;}
        @Override public void render(T be,float dt,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            var state=be.getBlockState();float a=angle(be);
            var dir=state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)?state.getValue(BlockStateProperties.HORIZONTAL_FACING):Direction.NORTH;
            pose.pushPose();facing(pose,dir);
            switch(kind){
                case COLUMN->{
                    cog(pose,buffers,light,0,5,7,.29f,a,Direction.Axis.X);
                    cog(pose,buffers,light,0,10,7,.29f,-a,Direction.Axis.X);
                }
                case CRUSHER->{
                    // The wide legacy halves and the integrated case retain their existing rolls.
                    cog(pose,buffers,light,5.2,5.4,-.1,.30f,a,Direction.Axis.Z);
                    cog(pose,buffers,light,10.5,5.4,-.1,.30f,-a,Direction.Axis.Z);
                }
                case REFINERY->{
                    cog(pose,buffers,light,0,8,8,.35f,a,Direction.Axis.X);
                    cog(pose,buffers,light,0,13,8,.25f,-a*1.4f,Direction.Axis.X);
                    cog(pose,buffers,light,16,5.8,8,.32f,-a,Direction.Axis.X);
                }
                case WASHER,THERMAL->{
                    // A guarded fan behind the service-side grille, distinct from the fluid coupling.
                    if(kind==Kind.WASHER){
                        for(float x:new float[]{5.3f,10.7f})for(float y:new float[]{5.3f,10.7f})
                            part(AllPartialModels.ENCASED_FAN_INNER,pose,buffers,light,x,y,15.4,.22f,a,Direction.Axis.Z);
                    }else part(AllPartialModels.ENCASED_FAN_INNER,pose,buffers,light,8,8,15.4,.42f,a,Direction.Axis.Z);
                    cog(pose,buffers,light,3,4.2,15.5,.20f,-a,Direction.Axis.Z);
                }
                case DRILL->{
                    cog(pose,buffers,light,6,15.9,8,.24f,a,Direction.Axis.Y);
                    cog(pose,buffers,light,10,15.9,8,.24f,-a,Direction.Axis.Y);
                }
            }
            pose.popPose();
        }
    }
}
