package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zythis.coppermine.ClockworkChopper;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.vehicle.Boat;

/** The oak hull uses Minecraft's boat mesh. The sealed engine, gearbox, articulated rotors and instruments sit on its gunwales. */
public final class ChopperRenderer extends EntityRenderer<ClockworkChopper> {
    static final ModelLayerLocation RIG=new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("coppermine","clockwork_chopper"),"flight_rig");
    private static final ResourceLocation METAL=ResourceLocation.fromNamespaceAndPath("coppermine","textures/entity/clockwork_chopper.png");
    private static final ResourceLocation OAK=ResourceLocation.withDefaultNamespace("textures/entity/boat/oak.png");
    private static final int BRASS=0,IRON=1,TEAL=2,SAIL=3,COPPER=4,TIMBER=5,GLASS=6,RUBBER=7;
    private final ModelPart hull,rig,rotor,tail,gear;

    ChopperRenderer(EntityRendererProvider.Context ctx){
        super(ctx);
        shadowRadius=.95f;
        hull=ctx.bakeLayer(ModelLayers.createBoatModelName(Boat.Type.OAK));
        hull.getChild("left_paddle").visible=false;
        hull.getChild("right_paddle").visible=false;
        hull.getChild("water_patch").visible=false;
        rig=ctx.bakeLayer(RIG);
        rotor=rig.getChild("lift_rotor");
        tail=rig.getChild("tail_rotor");
        gear=rig.getChild("flywheel");
    }
    private static CubeListBuilder box(int material,float x,float y,float z,float w,float h,float d){
        return CubeListBuilder.create().texOffs(0,material*32).addBox(x,y,z,w,h,d);
    }
    private static void fixed(PartDefinition p,String name,int material,float x,float y,float z,float w,float h,float d){
        p.addOrReplaceChild(name,box(material,x,y,z,w,h,d),PartPose.ZERO);
    }
    static LayerDefinition geometry(){
        var mesh=new MeshDefinition();
        var p=mesh.getRoot();
        fixed(p,"transom",TIMBER,-10,6,-10,20,2,7);
        fixed(p,"block",TEAL,-4,8,-11,8,7,8);
        fixed(p,"head",BRASS,-4.5f,14,-11.5f,9,1.6f,9);
        fixed(p,"gearbox",IRON,-2.5f,15,-10,5,3,5);
        fixed(p,"pilot_seat",TIMBER,-5,4,0,10,2,7);
        fixed(p,"seat_back",RUBBER,-4.5f,6,-.8f,9,4,1.5f);
        fixed(p,"instrument_board",BRASS,-4,7,9,8,3,2);
        fixed(p,"altimeter",GLASS,-3.1f,7.8f,8.5f,2.4f,1.6f,.6f);
        fixed(p,"governor",COPPER,.7f,8,8.5f,1,2,.8f);
        fixed(p,"prow_lamp",BRASS,-1.8f,6.8f,13.2f,3.6f,3.6f,2.6f);
        fixed(p,"lamp_lens",SAIL,-1.2f,7.4f,15.8f,2.4f,2.4f,.4f);
        for(int side:new int[]{-1,1}){
            float x=side*7;
            fixed(p,"jacket"+side,TEAL,x-2,8,-10,4,5,7);
            fixed(p,"front_strap"+side,BRASS,x-2.3f,7.8f,-5.4f,4.6f,5.4f,1);
            fixed(p,"rear_strap"+side,BRASS,x-2.3f,7.8f,-9.7f,4.6f,5.4f,1);
            fixed(p,"sight_glass"+side,GLASS,side*9.1f-.22f,9,-8.3f,.45f,2.5f,2.7f);
            fixed(p,"guard_top"+side,BRASS,side*9.3f-.3f,11.5f,-8.6f,.6f,.6f,3.2f);
            fixed(p,"guard_sill"+side,BRASS,side*9.3f-.3f,8.6f,-8.6f,.6f,.6f,3.2f);
            p.addOrReplaceChild("mast_stay"+side,box(IRON,-.55f,0,-.55f,1.1f,22,1.1f),
                PartPose.offsetAndRotation(side*8,8,-7,.23f,0,side*.31f));
            fixed(p,"landing_rail"+side,IRON,side*8-.65f,.2f,-9,1.3f,1.4f,20);
            for(int z:new int[]{-7,6}) fixed(p,"shoe"+side+"_"+z,BRASS,side*8-.85f,1,z,1.7f,3,2);
        }
        for(int i=0;i<4;i++) fixed(p,"vent"+i,BRASS,-2.8f,9+i*1.25f,-3.05f,5.6f,.45f,.8f);
        p.addOrReplaceChild("mast",box(IRON,-1,0,-1,2,23,2),PartPose.offsetAndRotation(0,16,-7,.31f,0,0));
        fixed(p,"mast_bearing",BRASS,-2,36,-2,4,2.2f,4);
        p.addOrReplaceChild("boom",box(IRON,-1.4f,-1.4f,-23,2.8f,2.8f,24),PartPose.offsetAndRotation(0,12,-7,.28f,0,0));
        p.addOrReplaceChild("tail_fin",box(TEAL,-.9f,0,-3,1.8f,8,5.5f),PartPose.offsetAndRotation(0,17,-28,-.21f,0,0));
        fixed(p,"tailplane",COPPER,-6,17.4f,-29,12,1,4);
        var duct=p.addOrReplaceChild("fan_duct",CubeListBuilder.create(),PartPose.offset(2,20,-29));
        for(int i=0;i<8;i++) duct.addOrReplaceChild("rim"+i,box(TEAL,-.6f,7.25f,-3.15f,1.9f,.9f,6.3f),
            PartPose.rotation(i*Mth.TWO_PI/8,0,0));
        var rotor=p.addOrReplaceChild("lift_rotor",box(BRASS,-2.6f,-1,-2.6f,5.2f,2.5f,5.2f),PartPose.offset(0,38.4f,0));
        for(int i=0;i<3;i++){
            var blade=rotor.addOrReplaceChild("blade"+i,box(IRON,-1.1f,0,1,2.2f,1.2f,24),
                PartPose.rotation(0,i*Mth.TWO_PI/3,.075f));
            fixed(blade,"sail",SAIL,-2.2f,-.15f,6,5.5f,.75f,18);
            fixed(blade,"tip",COPPER,-2.2f,-.15f,24,5.5f,.75f,2);
            fixed(blade,"binding",TIMBER,-2.3f,-.22f,13,5.7f,.95f,.8f);
        }
        var tail=p.addOrReplaceChild("tail_rotor",box(BRASS,-1.5f,-1.4f,-1.4f,3,2.8f,2.8f),PartPose.offset(2,20,-29));
        for(int i=0;i<3;i++) tail.addOrReplaceChild("vane"+i,box(SAIL,0,1,-1,.75f,6,2),
            PartPose.rotation(i*Mth.TWO_PI/3,0,0));
        var gear=p.addOrReplaceChild("flywheel",box(BRASS,-1,-2.8f,-2.8f,2,5.6f,5.6f),PartPose.offset(-4.6f,12,-6.5f));
        for(int i=0;i<8;i++)gear.addOrReplaceChild("tooth"+i,box(COPPER,-.95f,2.3f,-.6f,1.9f,1.1f,1.2f),
            PartPose.rotation(i*Mth.TWO_PI/8,0,0));
        return LayerDefinition.create(mesh,128,256);
    }
    @Override public void render(ClockworkChopper craft,float yaw,float partial,PoseStack pose,MultiBufferSource buffer,int light){
        super.render(craft,yaw,partial,pose,buffer,light);
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(-yaw));
        pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partial,craft.xRotO,craft.getXRot())));
        pose.pushPose();
        pose.translate(0,.375,0);
        pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(-1,-1,1);
        pose.mulPose(Axis.YP.rotationDegrees(90));
        hull.render(pose,buffer.getBuffer(RenderType.entityCutoutNoCull(OAK)),light,OverlayTexture.NO_OVERLAY);
        pose.popPose();
        float drive=craft.rotorAngle(partial)*Mth.DEG_TO_RAD;
        rotor.yRot=drive;
        tail.xRot=-drive*3;
        gear.xRot=-drive*2;
        rig.render(pose,buffer.getBuffer(RenderType.entityCutoutNoCull(METAL)),light,OverlayTexture.NO_OVERLAY);
        pose.popPose();
    }
    @Override public ResourceLocation getTextureLocation(ClockworkChopper craft){return METAL;}
}
