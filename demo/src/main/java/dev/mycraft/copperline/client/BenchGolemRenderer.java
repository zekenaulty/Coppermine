package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllItems;
import dev.mycraft.copperline.*;
import java.util.List;
import java.util.Set;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Every bench golem as a little tread-footed robot: two tread pods, a boxy chest, a thin neck and a wide head with
 * two lens eyes under tilting brows, and two-jointed arms with grippers. Each kind wears its own color and holds
 * its own tools, so it is clear at a glance which golem is working. Eyes glow and brows lift while it works.
 *
 * <p>Model space follows vanilla: scale(-1,-1,1), so model -Y is up and -Z is the front, toward the workstation.
 */
public final class BenchGolemRenderer<T extends AbstractMechanicalGolemEntity> implements BlockEntityRenderer<T> {
    public static final ModelLayerLocation LAYER=new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("mycraft","bench_golem"),"main");
    private static final ResourceLocation TEXTURE=ResourceLocation.fromNamespaceAndPath("mycraft","textures/entity/bench_golem.png");

    /** Each golem's paint and the tools it carries. */
    enum Role{
        ASSEMBLY(0xFFD9A441),MIXER(0xFF4FB3A9),PRESS(0xFFC0503A),ARTISAN(0xFF9A6BD1),GARDENER(0xFF6DB34A);
        final int color;
        Role(int color){this.color=color;}
    }
    static Role role(AbstractMechanicalGolemEntity g){
        if(g instanceof ProcessGolemEntity p)return p.mixer()?Role.MIXER:Role.PRESS;
        if(g instanceof ArtisanGolemEntity)return Role.ARTISAN;
        if(g instanceof GardenerGolemEntity)return Role.GARDENER;
        return Role.ASSEMBLY;
    }

    private final ItemRenderer items;
    private final ModelPart root,torso,neck,head,browL,browR,backCog,shoulderL,shoulderR,upperL,upperR,foreL,foreR;
    private final Set<ModelPart> accents,eyes;
    private final List<ModelPart> all;

    public BenchGolemRenderer(BlockEntityRendererProvider.Context ctx){
        items=ctx.getItemRenderer();
        root=ctx.bakeLayer(LAYER);
        torso=root.getChild("torso");neck=torso.getChild("neck");head=neck.getChild("head");
        browL=head.getChild("brow_l");browR=head.getChild("brow_r");backCog=torso.getChild("back_cog");
        shoulderL=torso.getChild("shoulder_l");shoulderR=torso.getChild("shoulder_r");
        upperL=shoulderL.getChild("upper");upperR=shoulderR.getChild("upper");
        foreL=upperL.getChild("fore");foreR=upperR.getChild("fore");
        accents=Set.of(torso.getChild("plate"),browL,browR,backCog,shoulderL.getChild("pad"),shoulderR.getChild("pad"));
        eyes=Set.of(head.getChild("pupil_l"),head.getChild("pupil_r"));
        all=root.getAllParts().toList();
    }

    public static LayerDefinition createBodyLayer(){
        var mesh=new MeshDefinition();var r=mesh.getRoot();
        // Tread pods on the pedestal (its top is model y -5), with a wheel at each end.
        for(int side:new int[]{-1,1}){
            float x=side<0?-6f:3f;
            r.addOrReplaceChild(side<0?"tread_r":"tread_l",CubeListBuilder.create()
                .texOffs(0,48).addBox(x,-8f,-5f,3f,3f,10f)
                .texOffs(52,48).addBox(side<0?x-1f:x+3f,-8f,-4.5f,1f,2f,2f)
                .texOffs(52,48).addBox(side<0?x-1f:x+3f,-8f,2.5f,1f,2f,2f),PartPose.ZERO);
        }
        r.addOrReplaceChild("hip",CubeListBuilder.create().texOffs(32,48).addBox(-2.5f,-10f,-2f,5f,3f,4f),PartPose.ZERO);
        var torso=r.addOrReplaceChild("torso",CubeListBuilder.create().texOffs(32,0).addBox(-3.5f,-6f,-2.5f,7f,6f,5f),PartPose.offset(0f,-10f,0f));
        torso.addOrReplaceChild("plate",CubeListBuilder.create().texOffs(0,0).addBox(-2.5f,-5f,-3f,5f,3f,1f),PartPose.ZERO);
        torso.addOrReplaceChild("back_cog",CubeListBuilder.create().texOffs(0,16).addBox(-2f,-2f,0f,4f,4f,1f),PartPose.offset(0f,-3f,2.5f));
        var neck=torso.addOrReplaceChild("neck",CubeListBuilder.create().texOffs(52,56).addBox(-0.5f,-4f,-0.5f,1f,4f,1f),PartPose.offset(0f,-6f,0f));
        var head=neck.addOrReplaceChild("head",CubeListBuilder.create()
            .texOffs(32,24).addBox(-4f,-3f,-1.5f,8f,3f,3f)
            .texOffs(16,24).addBox(-3.5f,-2.5f,-4.5f,2f,2f,3f)   // left lens barrel
            .texOffs(16,24).addBox(1.5f,-2.5f,-4.5f,2f,2f,3f),   // right lens barrel
            PartPose.offset(0f,-4f,0f));
        head.addOrReplaceChild("pupil_l",CubeListBuilder.create().texOffs(0,24).addBox(-3f,-2f,-4.7f,1f,1f,1f),PartPose.ZERO);
        head.addOrReplaceChild("pupil_r",CubeListBuilder.create().texOffs(0,24).addBox(2f,-2f,-4.7f,1f,1f,1f),PartPose.ZERO);
        head.addOrReplaceChild("brow_l",CubeListBuilder.create().texOffs(0,8).addBox(-1.5f,-1f,-0.5f,3f,1f,1f),PartPose.offset(-2.5f,-3f,-3.5f));
        head.addOrReplaceChild("brow_r",CubeListBuilder.create().texOffs(0,8).addBox(-1.5f,-1f,-0.5f,3f,1f,1f),PartPose.offset(2.5f,-3f,-3.5f));
        for(int side:new int[]{-1,1}){
            var shoulder=torso.addOrReplaceChild(side<0?"shoulder_r":"shoulder_l",CubeListBuilder.create(),PartPose.offset(side*4.5f,-5f,0f));
            shoulder.addOrReplaceChild("pad",CubeListBuilder.create().texOffs(0,12).addBox(-1f,-1f,-1f,2f,2f,2f),PartPose.ZERO);
            var upper=shoulder.addOrReplaceChild("upper",CubeListBuilder.create().texOffs(40,56).addBox(-1f,0f,-1f,2f,4f,2f),PartPose.offset(0f,1f,0f));
            var fore=upper.addOrReplaceChild("fore",CubeListBuilder.create().texOffs(32,56).addBox(-1f,0f,-1f,2f,4f,2f),PartPose.offset(0f,4f,0f));
            fore.addOrReplaceChild("grip",CubeListBuilder.create()
                .texOffs(48,56).addBox(-1f,0f,-0.5f,1f,2f,1f)
                .texOffs(48,56).addBox(0f,0f,-0.5f,1f,2f,1f),PartPose.offset(0f,4f,0f));
        }
        return LayerDefinition.create(mesh,64,64);
    }

    private static float rad(float deg){return deg*Mth.DEG_TO_RAD;}
    private void pose(T g,Role role,float lean,float wave,float cos,float time,int tableDy){
        // Torso leans over the bench while working; the head looks down at the work, or looks around when idle.
        float leanDeg=switch(tableDy){case -1->24f;case 1->8f;default->16f;};
        torso.xRot=rad(leanDeg*lean+2f*lean*Math.abs(wave));
        torso.yRot=rad(lean*3f*cos);
        head.xRot=rad(lean*(14f-4f*wave));
        head.yRot=rad((1-lean)*22f*Mth.sin(time*0.025f)+lean*-6f*cos);
        // Brows lift and tilt in when busy (an eager face), and settle flat when idle.
        browL.zRot=rad(lean*14f);browR.zRot=rad(-lean*14f);
        browL.y=browR.y=-3f-lean*0.8f;
        // Idle: arms bent forward, grippers up, the classic "ready" pose.
        float upL=-15f,upR=-15f,foL=-50f,foR=-50f,yawL=0,yawR=0,rollR=0;
        if(lean>0.01f)switch(role){
            case PRESS->{ // a two-handed hammer slam with the mace
                float slam=(float)Math.pow(Math.max(0f,wave),2.0);
                upL=upR=-150f+95f*slam;foL=foR=-10f;
            }
            case MIXER->{ // stir with the rod; hold the bowl steady
                upR=-70f;foR=-35f;rollR=18f*cos;yawR=14f*wave;
                upL=-55f;foL=-55f;
            }
            case GARDENER->{ // chop the hoe down into the pot; offer bone meal
                float chop=(float)Math.pow(Math.max(0f,cos),1.5);
                upR=-140f+95f*chop;foR=-15f;
                upL=-45f;foL=-45f;
            }
            default->{ // assembly and artisan: alternating reach and fit
                upR=-80f+22f*wave;foR=-30f;yawR=10f-8f*cos;
                upL=-70f-10f*cos;foL=-40f;yawL=-10f;
            }
        }
        upperL.xRot=rad(Mth.lerp(lean,-15f,upL));upperR.xRot=rad(Mth.lerp(lean,-15f,upR));
        foreL.xRot=rad(Mth.lerp(lean,-50f,foL));foreR.xRot=rad(Mth.lerp(lean,-50f,foR));
        upperL.yRot=rad(lean*yawL);upperR.yRot=rad(lean*yawR);upperR.zRot=rad(lean*rollR);
    }
    /** Draw only {@code show}'s own boxes (children still positioned), in one color and light. */
    private void pass(PoseStack pose,MultiBufferSource buffers,Set<ModelPart> show,boolean invert,int light,int color){
        for(var p:all)p.skipDraw=invert==show.contains(p);
        root.render(pose,buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE)),light,OverlayTexture.NO_OVERLAY,color);
        for(var p:all)p.skipDraw=false;
    }

    @Override public void render(T g,float dt,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        var state=g.getBlockState();
        Direction facing=state.getValue(AbstractMechanicalGolemBlock.FACING);
        boolean active=state.getValue(AbstractMechanicalGolemBlock.ACTIVE);
        var role=role(g);
        float time=(g.getLevel()!=null?g.getLevel().getGameTime():0L)+dt;
        float phase=g.animPhase(dt),lean=g.leanAmount(dt);
        float wave=Mth.sin(phase*Mth.TWO_PI),cos=Mth.cos(phase*Mth.TWO_PI);
        int tableDy=g.hasLinkedWorkstation()?g.workstationVerticalOffset():0;
        pose(g,role,lean,wave,cos,time,tableDy);
        backCog.zRot=rad((time*Math.abs(g.getSpeed())*0.14f)%360f);

        pose.pushPose();
        pose.translate(0.5,0.0,0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()+180f)); // -Z faces the workstation
        pose.pushPose();
        pose.scale(-1f,-1f,1f);
        var accentOrEyes=new java.util.HashSet<>(accents);accentOrEyes.addAll(eyes);
        pass(pose,buffers,accentOrEyes,true,light,0xFFFFFFFF);          // white body, steel joints, treads
        pass(pose,buffers,accents,false,light,role.color);               // this golem's paint
        pass(pose,buffers,eyes,false,active?LightTexture.FULL_BRIGHT:light,active?0xFFFFFFFF:0xFF6F8F96); // eyes glow while working
        heldItem(g,pose,buffers,light,role,true);
        heldItem(g,pose,buffers,light,role,false);
        pose.popPose();
        workpiece(g,pose,buffers,light,facing,tableDy,active,wave);
        pose.popPose();
    }

    private ItemStack tool(T g,Role role,boolean right){
        return switch(role){
            case ASSEMBLY->right?AllItems.WRENCH.asStack():g.committedStepItem();
            case MIXER->new ItemStack(right?Items.BLAZE_ROD:Items.BOWL);
            case PRESS->right?new ItemStack(Items.MACE):ItemStack.EMPTY;
            case ARTISAN->g instanceof ArtisanGolemEntity a?(right?a.fittedTool():a.target()):ItemStack.EMPTY;
            case GARDENER->new ItemStack(right?Items.IRON_HOE:Items.BONE_MEAL);
        };
    }
    /** Render a tool in a gripper, the way vanilla puts items in a humanoid's hand. */
    private void heldItem(T g,PoseStack pose,MultiBufferSource buffers,int light,Role role,boolean right){
        var stack=tool(g,role,right);if(stack.isEmpty()||g.getLevel()==null)return;
        pose.pushPose();
        root.translateAndRotate(pose);torso.translateAndRotate(pose);
        var shoulder=right?shoulderR:shoulderL;var upper=right?upperR:upperL;var fore=right?foreR:foreL;
        shoulder.translateAndRotate(pose);upper.translateAndRotate(pose);fore.translateAndRotate(pose);
        pose.mulPose(Axis.XP.rotationDegrees(-90f));
        pose.mulPose(Axis.YP.rotationDegrees(180f));
        pose.translate((right?1f:-1f)/16f,0.0625f,-0.3125f);
        pose.scale(0.62f,0.62f,0.62f);
        items.renderStatic(null,stack,right?ItemDisplayContext.THIRD_PERSON_RIGHT_HAND:ItemDisplayContext.THIRD_PERSON_LEFT_HAND,!right,
                pose,buffers,g.getLevel(),light,OverlayTexture.NO_OVERLAY,right?7:8);
        pose.popPose();
    }
    /** The piece being worked, laid on the bench in front. */
    private void workpiece(T g,PoseStack pose,MultiBufferSource buffers,int light,Direction facing,int tableDy,boolean active,float wave){
        var piece=g.activeWorkpiece();
        if(!g.hasLinkedWorkstation()||piece.isEmpty()||g.getLevel()==null)return;
        int tableLight=light;
        var front=g.getBlockPos().relative(facing).offset(0,tableDy,0);
        if(g.getLevel().isLoaded(front.above()))tableLight=LevelRenderer.getLightColor(g.getLevel(),front.above());
        pose.pushPose();
        // Benchhands sharing a refinery work separate edges of it.
        pose.translate(0.0,1.02+tableDy,g instanceof ProcessGolemEntity?-0.70:-0.92);
        pose.mulPose(Axis.XP.rotationDegrees(90f));
        pose.mulPose(Axis.ZP.rotationDegrees((g.completedSteps()*45f)%360f));
        pose.scale(0.52f,0.52f,0.52f);
        items.renderStatic(piece,ItemDisplayContext.FIXED,tableLight,OverlayTexture.NO_OVERLAY,pose,buffers,g.getLevel(),0);
        pose.popPose();
    }
    @Override public boolean shouldRenderOffScreen(T g){return true;}
}
