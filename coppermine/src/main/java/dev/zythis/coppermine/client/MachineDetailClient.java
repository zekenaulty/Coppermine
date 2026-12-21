package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import com.simibubi.create.content.kinetics.base.IRotate;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import com.simibubi.create.content.kinetics.base.ShaftRenderer;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.zythis.coppermine.*;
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
@EventBusSubscriber(modid="coppermine",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class MachineDetailClient {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(RefinerContent.COLUMN_ENTITY.get(),c->new DetailRenderer<>(c,Kind.COLUMN));
        e.registerBlockEntityRenderer(RefinerContent.CRUSHER_ENTITY.get(),c->new DetailRenderer<>(c,Kind.CRUSHER));
        e.registerBlockEntityRenderer(RefinerContent.REFINERY_ENTITY.get(),c->new DetailRenderer<>(c,Kind.REFINERY));
        e.registerBlockEntityRenderer(FanModuleContent.WASHING_ENTITY.get(),c->new DetailRenderer<>(c,Kind.WASHER));
        e.registerBlockEntityRenderer(FanModuleContent.THERMAL_ENTITY.get(),c->new DetailRenderer<>(c,Kind.THERMAL));
        e.registerBlockEntityRenderer(FirstLavaContent.COBBLE_CRUCIBLE_ENTITY.get(),c->new DetailRenderer<>(c,Kind.DRILL));
        e.registerBlockEntityRenderer(FirstLavaContent.LAVA_WELL_ENTITY.get(),c->new DetailRenderer<>(c,Kind.WELL));
        e.registerBlockEntityRenderer(AdvancedWorksContent.REFINERY_ENTITY.get(),c->new DetailRenderer<>(c,Kind.ADVANCED));
    }
    enum Kind { COLUMN,CRUSHER,REFINERY,WASHER,THERMAL,DRILL,WELL,ADVANCED }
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
    // Use the block's own connectivity in world coordinates, including handed crusher halves.
    // Bring the end grain just proud of the cast bearing so its face cannot z-fight the rim.
    private static final Direction[] FACES = Direction.values();

    private static void driveEnds(KineticBlockEntity be, PoseStack pose, MultiBufferSource buffers, int light) {
        var state = be.getBlockState();
        if (!(state.getBlock() instanceof IRotate drive)) return;
        for (var face : FACES) {
            if (!drive.hasShaftTowards(be.getLevel(), be.getBlockPos(), state, face)) continue;
            pose.pushPose();
            double clearance = 0.16 / 16;
            pose.translate(face.getStepX() * clearance, face.getStepY() * clearance, face.getStepZ() * clearance);
            var shaft = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, state, face);
            float radians = KineticBlockEntityRenderer.getAngleForBe(be, be.getBlockPos(), face.getAxis());
            KineticBlockEntityRenderer.kineticRotationTransform(shaft, be, face.getAxis(), radians, light)
                .renderInto(pose, buffers.getBuffer(RenderType.solid()));
            pose.popPose();
        }
    }

    // Small solid pieces use model-pixel coordinates and the same cached vertex buffer on every frame.
    private static void bar(Block material, PoseStack pose, MultiBufferSource buffers, int light,
                            double x, double y, double z, double width, double height, double depth) {
        pose.pushPose();
        pose.translate(x / 16, y / 16, z / 16);
        pose.scale((float) width / 16, (float) height / 16, (float) depth / 16);
        CachedBuffers.block(material.defaultBlockState()).light(light).renderInto(pose, buffers.getBuffer(RenderType.solid()));
        pose.popPose();
    }

    private static void wellDrill(PoseStack pose, MultiBufferSource buffers, int light, float angle) {
        // The eccentric pin slides horizontally in the yoke. Its vertical travel drives the cutter.
        double phase = Math.toRadians(angle);
        double pinX = 8 + 1.45 * Math.cos(phase);
        double pinY = 10.5 + 1.45 * Math.sin(phase);
        cog(pose, buffers, light, 8, 10.5, 2.65, .42f, angle, Direction.Axis.Z);
        bar(Blocks.IRON_BLOCK, pose, buffers, light, 7.45, pinY - 5, 1.58, 1.1, 4.7, 1.1);
        bar(Blocks.POLISHED_DEEPSLATE, pose, buffers, light, 7, pinY - 5.7, 1.35, 2, 1.1, 1.65);
        bar(Blocks.CUT_COPPER, pose, buffers, light, 5.5, pinY - .7, 1.35, 5, .45, .6);
        bar(Blocks.CUT_COPPER, pose, buffers, light, 5.5, pinY + .25, 1.35, 5, .45, .6);
        bar(Blocks.IRON_BLOCK, pose, buffers, light, pinX - .34, pinY - .32, 1.22, .68, .64, 1.1);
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
            driveEnds(be, pose, buffers, light);
            var dir=state.hasProperty(BlockStateProperties.HORIZONTAL_FACING)?state.getValue(BlockStateProperties.HORIZONTAL_FACING):Direction.NORTH;
            pose.pushPose();facing(pose,dir);
            switch(kind){
                case COLUMN->{
                    cog(pose,buffers,light,0,5.3,3.85,.27f,a,Direction.Axis.X);
                    cog(pose,buffers,light,0,9.9,3.85,.27f,-a,Direction.Axis.X);
                }
                case CRUSHER->{
                    // The gears sit on the visible drum axles. Older crusher halves each contain one roll.
                    boolean paired = state.getValue(RollCrusherBlock.INTEGRATED);
                    double x = paired ? 4.55 : (state.getValue(RollCrusherBlock.RIGHT) ? 11 : 5);
                    double y = paired ? 11.85 : 12.1;
                    part(AllPartialModels.SHAFTLESS_LARGE_COGWHEEL,pose,buffers,light,
                        x,y,.72,.25f,a,Direction.Axis.Z);
                    if (paired) part(AllPartialModels.SHAFTLESS_LARGE_COGWHEEL,pose,buffers,light,
                        11.45,y,.72,.25f,11.25f-a,Direction.Axis.Z);
                    cog(pose,buffers,light,x,y-5.5,.72,.25f,22.5f-2*a,Direction.Axis.Z);
                }
                case REFINERY->{
                    cog(pose,buffers,light,.5,7.3,3.7,.265f,a,Direction.Axis.X);
                    cog(pose,buffers,light,.5,11.54,3.7,.265f,22.5f-a,Direction.Axis.X);
                    cog(pose,buffers,light,15.5,5.7,3.7,.265f,-a,Direction.Axis.X);
                    // The 16-tooth bull wheel drives two 8-tooth pinions. Half a tooth
                    // of phase on the first pinion puts a gap opposite the bull's tooth.
                    part(AllPartialModels.SHAFTLESS_LARGE_COGWHEEL,pose,buffers,light,
                        5.7,9.5,15.33,.30f,a,Direction.Axis.Z);
                    cog(pose,buffers,light,12.3,9.5,15.33,.30f,22.5f-2*a,Direction.Axis.Z);
                    cog(pose,buffers,light,12.3,4.7,15.33,.30f,2*a,Direction.Axis.Z);
                }
                case WASHER,THERMAL->{
                    // A guarded fan behind the service-side grille, distinct from the fluid coupling.
                    if(kind==Kind.WASHER){
                        for(float x:new float[]{5.3f,10.7f})for(float y:new float[]{5.3f,10.7f})
                            part(AllPartialModels.ENCASED_FAN_INNER,pose,buffers,light,x,y,15.4,.22f,a,Direction.Axis.Z);
                    }else part(AllPartialModels.ENCASED_FAN_INNER,pose,buffers,light,8,8,15.4,.42f,a,Direction.Axis.Z);
                    cog(pose,buffers,light,3,4.2,15.5,.20f,-a,Direction.Axis.Z);
                }
                case WELL -> {
                    wellDrill(pose, buffers, light, a);
                    float fill = ((LavaWellEntity) be).lava() / (float) LavaWellEntity.TANK;
                    if (fill > 0) bar(Blocks.MAGMA_BLOCK, pose, buffers, light, 2.8, 2.3, .42, 2.4, 3.1 * fill, .28);
                }
                case ADVANCED -> {
                    var tank = ((AdvancedRefineryEntity) be).lava;
                    float fill = tank.getFluidAmount() / (float) tank.getCapacity();
                    if (fill > 0) bar(Blocks.MAGMA_BLOCK, pose, buffers, light, 11, 7.75, 1.52, 2.4, 3.8 * fill, .4);
                    cog(pose,buffers,light,3.5,3.7,.1,.23f,a,Direction.Axis.Z);
                    cog(pose,buffers,light,7.4,3.7,.1,.23f,-a,Direction.Axis.Z);
                    part(AllPartialModels.MILLSTONE_COG,pose,buffers,light,5.5,9.5,8,.42f,a,Direction.Axis.Y);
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
