package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mycraft.copperline.EquipmentContent;
import dev.mycraft.copperline.FlightHarness;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Two skin variants each bake one lightweight wearable rig. The player's body owns its pose. */
public final class RotorHarnessLayer extends RenderLayer<AbstractClientPlayer,PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath("mycraft","textures/entity/bench_golem.png");
    private final ModelPart root,rotor,gear;
    RotorHarnessLayer(PlayerRenderer renderer){
        super(renderer);var mesh=new MeshDefinition();var body=mesh.getRoot();
        body.addOrReplaceChild("pack",CubeListBuilder.create().texOffs(0,0)
                .addBox(-3.6f,2,2.5f,7.2f,8,4).addBox(-4,3,2,1,6,1).addBox(3,3,2,1,6,1),PartPose.ZERO);
        body.addOrReplaceChild("straps",CubeListBuilder.create().texOffs(32,0)
                .addBox(-3.7f,0,-2.7f,1,10,.5f).addBox(2.7f,0,-2.7f,1,10,.5f)
                .addBox(-.65f,-11,4,1.3f,14,1.3f).addBox(-2,-3,3,4,2,3),PartPose.ZERO);
        body.addOrReplaceChild("radiator",CubeListBuilder.create().texOffs(24,24)
                .addBox(-3.1f,3,6.6f,.65f,5.8f,.45f).addBox(-1.8f,3,6.6f,.65f,5.8f,.45f)
                .addBox(2.25f,3,6.6f,.65f,5.8f,.45f).addBox(3.9f,3,3,.8f,6,2)
                .addBox(-4.7f,3,3,.8f,6,2),PartPose.ZERO);
        var top=body.addOrReplaceChild("rotor",CubeListBuilder.create().texOffs(32,16)
                .addBox(-1,-1,-1,2,2,2)
                .addBox(-13,-.25f,-1,12, .5f,2).addBox(1,-.25f,-1,12,.5f,2)
                .addBox(-12,-.18f,-2,8,.36f,4).addBox(4,-.18f,-2,8,.36f,4),PartPose.offset(0,-11.5f,4.6f));
        body.addOrReplaceChild("gear",CubeListBuilder.create().texOffs(16,16)
                .addBox(-2,-.55f,-.4f,4,1.1f,.8f).addBox(-.55f,-2,-.4f,1.1f,4,.8f)
                .addBox(-1.45f,-1.45f,-.4f,2.9f,2.9f,.8f),PartPose.offset(0,6,6.9f));
        root=LayerDefinition.create(mesh,64,64).bakeRoot();rotor=root.getChild("rotor");gear=root.getChild("gear");
    }
    @Override public void render(PoseStack pose,MultiBufferSource buffers,int light,AbstractClientPlayer player,
            float swing,float swingAmount,float dt,float age,float yaw,float pitch){
        var harness=EquipmentContent.accessory(player,EquipmentContent.HARNESS.get());
        if(player.isSpectator() || harness.isEmpty() || !EquipmentContent.renderHarness(player))return;
        int mode=FlightHarness.VISUALS.getOrDefault(player.getId(),-1);
        rotor.yRot=mode<0?0:age*(.65f+mode*.15f);
        gear.zRot=-rotor.yRot*2;
        pose.pushPose();getParentModel().body.translateAndRotate(pose);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),light,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,0xffd0a575);
        pose.popPose();
    }
}
