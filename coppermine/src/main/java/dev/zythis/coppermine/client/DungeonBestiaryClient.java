package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zythis.coppermine.DungeonBestiary;
import dev.zythis.coppermine.EscapementColossus;
import net.minecraft.client.model.*;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.model.geom.builders.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Mob;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid="coppermine", value=Dist.CLIENT, bus=EventBusSubscriber.Bus.MOD)
public final class DungeonBestiaryClient {
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath("coppermine", path); }
    private static final ModelLayerLocation BOSS = new ModelLayerLocation(id("escapement_colossus"), "body");
    private static final ModelLayerLocation GOBLIN = new ModelLayerLocation(id("rivet_goblin"), "body");
    private static final ResourceLocation PALETTE = id("textures/entity/dungeon_bestiary.png");
    private static final int IRON=0, BRASS=1, COPPER=2, LENS=3, DARK=4, SKIN=5, HIDE=6, IVORY=7;

    @SubscribeEvent public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
        e.registerLayerDefinition(BOSS, DungeonBestiaryClient::colossus);
        e.registerLayerDefinition(GOBLIN, DungeonBestiaryClient::goblin);
    }

    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(DungeonBestiary.COLOSSUS.get(), ctx -> new RigRenderer<>(ctx, BOSS, true, 1.2f));
        e.registerEntityRenderer(DungeonBestiary.GOBLIN.get(), ctx -> new RigRenderer<>(ctx, GOBLIN, false, .37f));
        e.registerEntityRenderer(DungeonBestiary.AXEMAN.get(), ctx -> new VindicatorRenderer(ctx) {
            { addLayer(new Livery<>(this, "rivet_axeman")); }
        });
        e.registerEntityRenderer(DungeonBestiary.MARKSMAN.get(), ctx -> new PillagerRenderer(ctx) {
            { addLayer(new Livery<>(this, "ratchet_marksman")); }
        });
        e.registerEntityRenderer(DungeonBestiary.WARDEN.get(), ctx -> new IronGolemRenderer(ctx) {
            { addLayer(new Livery<>(this, "slag_warden")); }
        });
    }

    private static final class Livery<T extends Mob, M extends EntityModel<T>> extends RenderLayer<T,M> {
        private final ResourceLocation skin;
        Livery(RenderLayerParent<T,M> parent, String name) {
            super(parent);
            skin = id("textures/entity/" + name + ".png");
        }
        @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, T mob,
                float stride, float swing, float partial, float age, float yaw, float pitch) {
            if (!mob.isInvisible()) renderColoredCutoutModel(getParentModel(), skin, pose, buffers, light, mob, -1);
        }
    }

    private static final class RigRenderer<T extends Mob> extends MobRenderer<T, Rig<T>> {
        RigRenderer(EntityRendererProvider.Context ctx, ModelLayerLocation layer, boolean boss, float shadow) {
            super(ctx, new Rig<>(ctx.bakeLayer(layer), boss), shadow);
        }
        @Override public ResourceLocation getTextureLocation(T mob) { return PALETTE; }
    }
    private static final class Rig<T extends Mob> extends HierarchicalModel<T> {
        private final ModelPart root, head, leftArm, rightArm, leftLeg, rightLeg, gear;
        private final boolean boss;
        Rig(ModelPart root, boolean boss) {
            this.root = root; this.boss = boss;
            head = root.getChild("head"); leftArm = root.getChild("arm1"); rightArm = root.getChild("arm-1");
            leftLeg = root.getChild("leg1"); rightLeg = root.getChild("leg-1");
            gear = boss ? root.getChild("escapement") : null;
        }
        @Override public ModelPart root() { return root; }
        @Override public void setupAnim(T mob, float stride, float amount, float age, float yaw, float pitch) {
            head.yRot = Mth.clamp(yaw, -65, 65) * Mth.DEG_TO_RAD;
            head.xRot = Mth.clamp(pitch, -30, 30) * Mth.DEG_TO_RAD;
            float walk = Mth.cos(stride * (boss ? .52f : .91f)) * amount;
            leftLeg.xRot = walk * .85f; rightLeg.xRot = -leftLeg.xRot;
            rightArm.xRot = walk * .65f; leftArm.xRot = -rightArm.xRot;
            if (mob instanceof EscapementColossus colossus) {
                int stroke = colossus.stroke();
                if (stroke > 0) {
                    float lift = 1 - stroke / (float)EscapementColossus.WINDUP;
                    leftArm.xRot = rightArm.xRot = -.3f - 2.5f * Mth.sin(lift * Mth.HALF_PI);
                    head.xRot = -.22f * lift;
                } else if (stroke < 0) {
                    float recovery = -stroke / (float)EscapementColossus.RECOVERY;
                    leftArm.xRot = rightArm.xRot = -.62f * recovery;
                    head.xRot = .35f * recovery;
                }
                gear.zRot = age * .06f;
            } else {
                rightArm.xRot -= Mth.sin(attackTime * Mth.PI) * 1.65f;
                head.zRot = .06f * Mth.sin(age * .12f);
            }
        }
    }

    private static CubeListBuilder box(int material, float x, float y, float z, float w, float h, float d) {
        return CubeListBuilder.create().texOffs(0, material * 40).addBox(x, y, z, w, h, d);
    }
    private static void plate(PartDefinition p, String name, int mat, float x, float y, float z, float w, float h, float d) {
        p.addOrReplaceChild(name, box(mat,x,y,z,w,h,d), PartPose.ZERO);
    }
    private static PartDefinition pivot(PartDefinition p, String name, float x, float y, float z) {
        return p.addOrReplaceChild(name, CubeListBuilder.create(), PartPose.offset(x,y,z));
    }
    static LayerDefinition colossus() {
        var mesh = new MeshDefinition();
        var p = mesh.getRoot();
        plate(p,"hip_crosshead",DARK,-8,0,-4,16,6,8);
        plate(p,"boiler",IRON,-9,-18,-5,18,18,11);
        plate(p,"shoulder_axle",BRASS,-15,-18,-2,30,4,4);
        plate(p,"crown",COPPER,-10,-20,-6,20,3,13);
        plate(p,"apron",BRASS,-8,-2,-5.8f,16,2,12.6f);
        var g = pivot(p,"escapement",0,-9,-5.6f);
        plate(g,"wheel",BRASS,-3,-3,-1,6,6,1.5f);
        for (int i=0; i<8; i++)
            g.addOrReplaceChild("tooth"+i, box(COPPER,-1,-4.6f,-.9f,2,2,1.2f), PartPose.rotation(0,0,i*Mth.PI/4));
        plate(g,"arbor",DARK,-1,-1,-1.6f,2,2,1);
        var head = pivot(p,"head",0,-20,0);
        plate(head,"face",DARK,-5,-10,-4,10,10,8);
        plate(head,"visor",BRASS,-6,-9,-4.8f,12,3,9);
        plate(head,"cyclops",LENS,-3.5f,-6,-4.4f,7,2.4f,1);
        plate(head,"jaw",COPPER,-4,-2.6f,-4.4f,8,2,8);
        for (int s : new int[]{-1,1}) {
            plate(p,"chimney"+s,IRON,s*6-1.7f,-30,3,3.4f,13,3.4f);
            plate(p,"bell_lip"+s,BRASS,s*6-2.3f,-32,2.4f,4.6f,2.4f,4.6f);
            plate(p,"sightglass"+s,LENS,s*6-1,-14,-5.35f,2,7,.65f);
            var arm = pivot(p,"arm"+s,s*13,-16,0);
            plate(arm,"bearing",COPPER,-3.4f,-3.4f,-3.5f,6.8f,7,7);
            plate(arm,"connecting_rod",BRASS,-1.5f,3,-1.7f,3,9,3.4f);
            plate(arm,"hammer",IRON,-4,10,-4.4f,8,10,8.8f);
            plate(arm,"hammer_band",COPPER,-4.2f,12,-4.6f,8.4f,2,9.2f);
            plate(arm,"striking_face",DARK,-4.4f,19,-5,8.8f,2,10);
            var leg = pivot(p,"leg"+s,s*5.5f,4,0);
            plate(leg,"piston",BRASS,-2.5f,0,-2.5f,5,10,5);
            plate(leg,"greave",IRON,-3.5f,8,-3.4f,7,9,6.8f);
            plate(leg,"toe",DARK,-4.4f,16,-6.4f,8.8f,4,11);
            plate(leg,"toe_cap",COPPER,-4,15,-6,8,2,5);
        }
        return LayerDefinition.create(mesh, 128, 320);
    }

    static LayerDefinition goblin() {
        var mesh = new MeshDefinition();
        var p = mesh.getRoot();
        plate(p,"jacket",HIDE,-3.2f,12,-2.5f,6.4f,7,5);
        plate(p,"belt",DARK,-3.4f,17,-2.6f,6.8f,1.3f,5.2f);
        plate(p,"buckle",BRASS,-1,17,-3,2,1.5f,1);
        var head = pivot(p,"head",0,13,-.5f);
        plate(head,"muzzle",SKIN,-3.4f,-6,-3.2f,6.8f,6.6f,6);
        plate(head,"hard_hat",COPPER,-4,-7.7f,-3.5f,8,2.2f,6.8f);
        plate(head,"lamp_rim",DARK,-1.6f,-8,-4.1f,3.2f,3,1);
        plate(head,"lamp",LENS,-1,-7.5f,-4.4f,2,1.8f,.6f);
        plate(head,"nose",SKIN,-1,-3.3f,-4.4f,2,2.3f,1.8f);
        for (int s : new int[]{-1,1}) {
            head.addOrReplaceChild("ear"+s, box(SKIN,s<0?-3:0,-.8f,-.7f,3,1.8f,1.4f),
                PartPose.offsetAndRotation(s*3,-3.8f,0,0,0,-s*.34f));
            plate(head,"eye"+s,IVORY,s*1.75f-.7f,-4.6f,-3.4f,1.4f,1,.6f);
            plate(head,"tusk"+s,IVORY,s*2-.4f,-1.5f,-3.5f,.8f,1.4f,.6f);
            var arm = pivot(p,"arm"+s,s*3.6f,13,0);
            plate(arm,"arm",SKIN,-1.15f,0,-1.25f,2.3f,6.3f,2.5f);
            plate(arm,"cuff",COPPER,-1.3f,3.9f,-1.4f,2.6f,1.2f,2.8f);
            if (s<0) {
                plate(arm,"pry_bar",DARK,-.7f,5.3f,-5.2f,1.4f,1.3f,7);
                plate(arm,"claw",BRASS,-1.5f,4.1f,-5.6f,3,2,1.7f);
            }
            var leg = pivot(p,"leg"+s,s*1.7f,18,0);
            plate(leg,"trousers",HIDE,-1.35f,0,-1.4f,2.7f,4.5f,2.8f);
            plate(leg,"boot",DARK,-1.55f,4,-2.4f,3.1f,2,4);
        }
        return LayerDefinition.create(mesh, 128, 320);
    }
    private DungeonBestiaryClient() {}
}
