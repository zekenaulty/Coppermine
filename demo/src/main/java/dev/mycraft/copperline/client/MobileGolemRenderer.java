package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mycraft.copperline.CompanionGolem;
import dev.mycraft.copperline.MobileGolem;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** The same chassis, trade fittings, paint, eye mechanisms and driven arms as the seated worker. */
public final class MobileGolemRenderer<T extends MobileGolem> extends EntityRenderer<T> {
    private final ClockworkGolemModel model;
    private final BenchGolemRenderer.Part geometry;
    private final net.minecraft.client.renderer.entity.ItemRenderer items;
    public MobileGolemRenderer(EntityRendererProvider.Context ctx){super(ctx);items=ctx.getItemRenderer();model=new ClockworkGolemModel(ctx.bakeLayer(BenchGolemRenderer.LAYER));geometry=BenchGolemRenderer.Part.bake(model);shadowRadius=.26f;}
    @Override public ResourceLocation getTextureLocation(T golem){return ResourceLocation.fromNamespaceAndPath("mycraft","textures/entity/bench_golem.png");}
    @Override public void render(T golem,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        var role=switch(golem.role()){case "mixing"->BenchGolemRenderer.Role.MIXER;case "pressing"->BenchGolemRenderer.Role.PRESS;case "gardening"->BenchGolemRenderer.Role.GARDENER;case "sequenced_assembly"->BenchGolemRenderer.Role.ASSEMBLY;default->BenchGolemRenderer.Role.ARTISAN;};
        float time=golem.tickCount+partial;
        boolean flying=golem instanceof CompanionGolem companion && companion.rotorFlying();
        boolean moving=!flying && golem.getDeltaMovement().horizontalDistanceSqr()>.0001;
        // The companion runs on its own power (#288): its drive train turns and its eyes glow even when it stands idle.
        boolean powered=golem instanceof CompanionGolem;
        model.animate(role,0,Mth.sin(time*.3f),Mth.cos(time*.3f),time,0,moving||powered?time*.25f:0);
        if(golem instanceof CompanionGolem)model.companionSwing(golem.getAttackAnim(partial));
        model.companion(powered);
        model.power((golem.powerBits()&3)>0,(golem.powerBits()&4)>0);
        model.rotor(golem instanceof CompanionGolem companion && companion.rotorFitted(), flying, time);
        model.travel(-Mth.lerp(partial,golem.walkDistO,golem.walkDist)/.6f*16/.72f);
        pose.pushPose();pose.mulPose(Axis.YP.rotationDegrees(180-Mth.rotLerp(partial,golem.yBodyRotO,golem.yBodyRot)));
        pose.scale(-.72f, powered ? -.64f : -.72f, .72f);pose.translate(0,5f/16,0);
        geometry.draw(pose,buffers.getBuffer(BenchGolemRenderer.METAL),role.finish(golem.paint()),light,OverlayTexture.NO_OVERLAY,moving||powered);
        if(golem instanceof CompanionGolem companion&&!companion.renderedTool().isEmpty()){
            pose.pushPose();
            model.hand(pose,true);
            pose.mulPose(Axis.XP.rotationDegrees(-90));
            pose.mulPose(Axis.YP.rotationDegrees(180));
            pose.scale(.46f,.46f,.46f);
            items.renderStatic(companion.renderedTool(),net.minecraft.world.item.ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                    light,OverlayTexture.NO_OVERLAY,pose,buffers,golem.level(),7);
            pose.popPose();
        }
        pose.popPose();super.render(golem,yaw,partial,pose,buffers,light);
    }
}
