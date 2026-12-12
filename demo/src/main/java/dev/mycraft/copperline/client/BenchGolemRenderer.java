package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.AllItems;
import dev.mycraft.copperline.*;
import java.util.List;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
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
 * its own tools and trade fittings. Exposed drive gears, countershafts and arm linkages share a brass material;
 * the five fitted silhouettes remain recognizable without their paint. Eyes glow and brows lift while it works.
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
    private final Set<ModelPart> accents,eyes,clockwork,decorated;
    private final ModelPart counterCog,chestCog,hipGear,elbowL,elbowR,loupe,pressRams,mixerSpindle,artisanDial;
    private final Map<Role,ModelPart> fittings=new EnumMap<>(Role.class);
    private final List<ModelPart> all;

    public BenchGolemRenderer(BlockEntityRendererProvider.Context ctx){
        items=ctx.getItemRenderer();
        root=ctx.bakeLayer(LAYER);
        torso=root.getChild("torso");neck=torso.getChild("neck");head=neck.getChild("head");
        browL=head.getChild("brow_l");browR=head.getChild("brow_r");
        var mechanism=torso.getChild("mechanism");
        backCog=mechanism.getChild("back_cog");counterCog=mechanism.getChild("counter_cog");
        chestCog=mechanism.getChild("chest_cog");hipGear=root.getChild("hip_gear");
        loupe=head.getChild("assembly_loupe");
        shoulderL=torso.getChild("shoulder_l");shoulderR=torso.getChild("shoulder_r");
        upperL=shoulderL.getChild("upper");upperR=shoulderR.getChild("upper");
        foreL=upperL.getChild("fore");foreR=upperR.getChild("fore");
        elbowL=upperL.getChild("elbow_cog");elbowR=upperR.getChild("elbow_cog");
        accents=new HashSet<>(Set.of(torso.getChild("plate"),browL,browR,shoulderL.getChild("pad"),shoulderR.getChild("pad")));
        clockwork=new HashSet<>();
        include(clockwork,mechanism,hipGear,loupe,neck.getChild("neck_rods"),
                upperL.getChild("link_rods"),upperR.getChild("link_rods"),elbowL,elbowR,
                foreL.getChild("piston"),foreR.getChild("piston"));
        for(var role:Role.values()){
            var fitting=torso.getChild("role_"+role.name().toLowerCase(Locale.ROOT));
            fittings.put(role,fitting);
            include(accents,fitting.getChild("paint"));
            include(clockwork,fitting.getChild("brass"));
        }
        pressRams=fittings.get(Role.PRESS).getChild("brass").getChild("rams");
        mixerSpindle=fittings.get(Role.MIXER).getChild("brass").getChild("spindle");
        artisanDial=fittings.get(Role.ARTISAN).getChild("brass").getChild("dial");
        eyes=Set.of(head.getChild("pupil_l"),head.getChild("pupil_r"));
        decorated=new HashSet<>(clockwork);decorated.addAll(accents);decorated.addAll(eyes);
        all=root.getAllParts().toList();
    }

    public static LayerDefinition createBodyLayer(){return ClockworkGolemModel.createLayer();}

    private static void include(Set<ModelPart> material,ModelPart... roots){
        for(var part:roots)part.getAllParts().forEach(material::add);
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
        // Gear direction follows the live shaft; work gestures still follow the actual job.
        float drive=rad((time*g.getSpeed()*0.14f)%360f);
        backCog.zRot=drive;counterCog.zRot=-drive*(2.5f/1.45f);
        chestCog.zRot=-drive;hipGear.zRot=drive*.5f;
        elbowL.zRot=-foreL.xRot;elbowR.zRot=-foreR.xRot;
        for(var entry:fittings.entrySet())entry.getValue().visible=entry.getKey()==role;
        loupe.visible=role==Role.ASSEMBLY;
        pressRams.y=lean*(.5f+.5f*wave)*.7f;
        mixerSpindle.yRot=drive*1.6f;artisanDial.zRot=-drive*.75f;

        pose.pushPose();
        pose.translate(0.5,0.0,0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()+180f)); // -Z faces the workstation
        pose.pushPose();
        pose.scale(-1f,-1f,1f);
        pass(pose,buffers,decorated,true,light,0xFFFFFFFF);          // white body, steel joints, treads
        pass(pose,buffers,clockwork,false,light,0xFFD4AA5E);         // exposed brass gears, axles and piston rods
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
            case GARDENER->right&&g instanceof GardenerGolemEntity gardener&&!gardener.activeTool().isEmpty()
                    ?gardener.activeTool():new ItemStack(right?Items.IRON_HOE:Items.BONE_MEAL);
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
