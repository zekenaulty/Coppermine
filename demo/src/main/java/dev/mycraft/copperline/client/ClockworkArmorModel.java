package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.mycraft.copperline.ArmorAppearance;
import java.util.List;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

/**
 * A fitted mechanical suit, articulated by Minecraft's actual armor pose. The empty humanoid anchors
 * carry a faceplate, chest movement, pauldrons, articulated plates and boots; no iron-armor cuboids remain.
 * Fixed surfaces, core-metal accents and small lamps use separate passes through one compact UV atlas.
 */
public final class ClockworkArmorModel extends HumanoidModel<LivingEntity> {
    private static final int FRAME = 0, PLATE = 1, BRASS = 2, CORE = 3, GLOW = 4, SEAL = 5, VENT = 6, DARK = 7;
    private static final List<String> PASSES = List.of("fixed", "core", "lamps");
    private static final List<String> STAGES = List.of("base", "tier_1", "tier_2", "tier_3", "tier_4",
        "laminate_1", "laminate_2", "laminate_3", "lining_1", "lining_2", "lining_3",
        "damper_1", "damper_2", "damper_3", "worn");
    private final List<Surface> surfaces;
    private final List<ModelPart> gears, pistons;
    private ArmorAppearance.State appearance = new ArmorAppearance.State(0, 0, 0, 0, false);
    private int metalColor = 0xffcf8055;

    private record Surface(ModelPart scope, EquipmentSlot slot, ModelPart fixed, ModelPart core, ModelPart lamps) {
        Surface(ModelPart scope, EquipmentSlot slot) {
            this(scope, slot, scope.getChild("fixed"), scope.getChild("core"), scope.getChild("lamps"));
        }
        List<ModelPart> passes() { return List.of(fixed, core, lamps); }
    }

    public ClockworkArmorModel(ModelPart root) {
        super(root);
        surfaces = List.of(new Surface(head.getChild("helmet"), EquipmentSlot.HEAD),
            new Surface(body.getChild("chest"), EquipmentSlot.CHEST), new Surface(body.getChild("waist"), EquipmentSlot.LEGS),
            new Surface(rightArm.getChild("arm"), EquipmentSlot.CHEST), new Surface(leftArm.getChild("arm"), EquipmentSlot.CHEST),
            new Surface(rightLeg.getChild("thigh"), EquipmentSlot.LEGS), new Surface(leftLeg.getChild("thigh"), EquipmentSlot.LEGS),
            new Surface(rightLeg.getChild("boot"), EquipmentSlot.FEET), new Surface(leftLeg.getChild("boot"), EquipmentSlot.FEET));
        gears = List.of(node(body, "chest/fixed/base/chest_drive/rotor"),
            node(rightArm, "arm/fixed/base/shoulder_drive/rotor"), node(leftArm, "arm/fixed/base/shoulder_drive/rotor"),
            node(head, "helmet/fixed/tier_2/temple_drive/rotor"));
        pistons = List.of(node(rightArm, "arm/fixed/tier_2/slider"), node(leftArm, "arm/fixed/tier_2/slider"),
            node(rightLeg, "boot/fixed/tier_2/slider"), node(leftLeg, "boot/fixed/tier_2/slider"));
    }

    private static ModelPart node(ModelPart root, String path) {
        for (var name : path.split("/")) root = root.getChild(name);
        return root;
    }

    public void configure(ItemStack stack, EquipmentSlot slot) {
        appearance = ArmorAppearance.of(stack);
        metalColor = ArmorAppearance.coreColor(stack);
        for (var surface : surfaces) {
            surface.scope.visible = surface.slot == slot;
            for (var pass : surface.passes()) {
                pass.visible = true;
                pass.getChild("base").visible = true;
                for (int stage = 1; stage <= 4; stage++) pass.getChild("tier_" + stage).visible = appearance.tier() >= stage;
                for (int fitting = 1; fitting <= 3; fitting++) {
                    pass.getChild("laminate_" + fitting).visible = appearance.laminate() >= fitting;
                    pass.getChild("lining_" + fitting).visible = appearance.lining() >= fitting;
                    pass.getChild("damper_" + fitting).visible = appearance.damper() >= fitting;
                }
                pass.getChild("worn").visible = appearance.worn();
            }
        }
    }

    /** Keep all native limb poses; only exposed mechanism parts move relative to their armor plates. */
    public void animate(float age, float swing, float amount) {
        float movement = appearance.worn() ? 0 : age * .035f + swing * Math.min(.18f, amount * .12f);
        for (int i = 0; i < gears.size(); i++) gears.get(i).zRot = movement * (i % 2 == 0 ? 1 : -1.6f);
        for (int i = 0; i < pistons.size(); i++)
            pistons.get(i).y = appearance.worn() ? 0 : Mth.sin(swing + i * Mth.PI) * Math.min(.32f, amount * .22f);
    }

    @Override public void renderToBuffer(PoseStack poses, VertexConsumer vertices, int light, int overlay, int color) {
        for (int pass = 0; pass < 3; pass++) {
            for (var surface : surfaces) {
                surface.fixed.visible = pass == 0;
                surface.core.visible = pass == 1;
                surface.lamps.visible = pass == 2;
            }
            int tint = pass == 1 ? FastColor.ARGB32.multiply(color, metalColor)
                : pass == 2 && appearance.worn() ? FastColor.ARGB32.multiply(color, 0xff555b58) : color;
            super.renderToBuffer(poses, vertices, pass == 2 && !appearance.worn() ? LightTexture.FULL_BRIGHT : light, overlay, tint);
        }
        for (var surface : surfaces) for (var pass : surface.passes()) pass.visible = true;
    }

    public static LayerDefinition createLayer() {
        var mesh = new MeshDefinition(); var root = mesh.getRoot();
        var head = empty(root, "head", PartPose.ZERO);
        empty(root, "hat", PartPose.ZERO);
        var body = empty(root, "body", PartPose.ZERO);
        var rightArm = empty(root, "right_arm", PartPose.offset(-5, 2, 0));
        var leftArm = empty(root, "left_arm", PartPose.offset(5, 2, 0));
        var rightLeg = empty(root, "right_leg", PartPose.offset(-1.9f, 12, 0));
        var leftLeg = empty(root, "left_leg", PartPose.offset(1.9f, 12, 0));
        helmet(scope(head, "helmet")); chest(scope(body, "chest")); waist(scope(body, "waist"));
        arm(scope(rightArm, "arm"), false); arm(scope(leftArm, "arm"), true);
        leg(scope(rightLeg, "thigh"), false); leg(scope(leftLeg, "thigh"), true);
        boot(scope(rightLeg, "boot"), false); boot(scope(leftLeg, "boot"), true);
        return LayerDefinition.create(mesh, 128, 128);
    }

    private static PartDefinition empty(PartDefinition parent, String name, PartPose pose) {
        return parent.addOrReplaceChild(name, CubeListBuilder.create(), pose);
    }
    private static PartDefinition scope(PartDefinition parent, String name) {
        var scope = empty(parent, name, PartPose.ZERO);
        for (var nameOfPass : PASSES) {
            var pass = empty(scope, nameOfPass, PartPose.ZERO);
            for (var stage : STAGES) empty(pass, stage, PartPose.ZERO);
        }
        return scope;
    }
    private static PartDefinition at(PartDefinition scope, String pass, String stage) { return scope.getChild(pass).getChild(stage); }
    private static PartDefinition fixed(PartDefinition scope, String stage) { return at(scope, "fixed", stage); }
    private static PartDefinition solid(PartDefinition parent, String name, int surface, float... boxes) {
        return shape(parent, name, surface, PartPose.ZERO, boxes);
    }
    private static PartDefinition shape(PartDefinition parent, String name, int surface, PartPose pose, float... boxes) {
        var builder = CubeListBuilder.create().texOffs((surface % 2) * 64, (surface / 2) * 32);
        for (int i = 0; i < boxes.length; i += 6) builder.addBox(boxes[i], boxes[i+1], boxes[i+2], boxes[i+3], boxes[i+4], boxes[i+5]);
        return parent.addOrReplaceChild(name, builder, pose);
    }
    /**
     * Keep the outside of each leg substantial, but recess its inner plate edge.
     * Native leg anchors sit at ±1.9: structural faces meet there without overlap,
     * while the shallower plate edge exposes a narrow dark articulation groove.
     */
    private static PartDefinition legSolid(PartDefinition parent, String name, int surface, boolean left, float... boxes) {
        var builder = CubeListBuilder.create().texOffs((surface % 2) * 64, (surface / 2) * 32);
        float edge = surface == FRAME || surface == DARK ? 1.9f : 1.58f;
        for (int i = 0; i < boxes.length; i += 6) {
            float min = left ? Math.max(boxes[i], -edge) : boxes[i];
            float max = left ? boxes[i] + boxes[i+3] : Math.min(boxes[i] + boxes[i+3], edge);
            if (max > min) builder.addBox(min, boxes[i+1], boxes[i+2], max-min, boxes[i+4], boxes[i+5]);
        }
        return parent.addOrReplaceChild(name, builder, PartPose.ZERO);
    }
    private static void cog(PartDefinition parent, String name, float x, float y, float z, float radius, float side) {
        var axle = empty(parent, name, PartPose.offsetAndRotation(x, y, z, 0, side, 0));
        var rotor = empty(axle, "rotor", PartPose.ZERO);
        // Eight short tangential bars leave an open inspection ring. A solid
        // square hub would hide the teeth when the mechanism turns diagonally.
        for (int tooth = 0; tooth < 8; tooth++) {
            var angle = PartPose.rotation(0, 0, tooth*Mth.PI/4);
            shape(rotor, "rim_"+tooth, BRASS, angle,
                -radius*.37f, -radius*.82f, -.22f, radius*.74f, radius*.25f, .44f);
            shape(rotor, "tooth_"+tooth, BRASS, angle,
                -radius*.15f, -radius, -.22f, radius*.3f, radius*.34f, .44f);
        }
        solid(axle, "hub", FRAME, -.48f, -.48f, -.35f, .96f, .96f, .25f);
        solid(axle, "pin", CORE, -.20f, -.20f, -.43f, .40f, .40f, .22f);
    }

    private static void helmet(PartDefinition scope) {
        var base = fixed(scope, "base");
        solid(base, "shell", PLATE, -4.45f,-8.65f,-4.3f,8.9f,1.35f,8.8f,
            -4.5f,-7.3f,3.25f,9,6.8f,1.25f, -4.8f,-7.3f,-3.7f,1.25f,5.75f,7,
            3.55f,-7.3f,-3.7f,1.25f,5.75f,7);
        solid(base, "inner", FRAME, -3.7f,-7.4f,-4.95f,7.4f,6.6f,.75f,
            -4.7f,-2,-3.6f,1.2f,1.8f,6.8f,3.5f,-2,-3.6f,1.2f,1.8f,6.8f);
        solid(at(scope,"core","base"), "faceplate", CORE, -3.8f,-7.5f,-5.15f,7.6f,1.55f,1,
            -.8f,-5.55f,-5.42f,1.6f,2.8f,.8f,-2.65f,-2.6f,-5.14f,5.3f,1.5f,.8f);
        shape(at(scope,"core","base"),"cheek_left",CORE,PartPose.offsetAndRotation(-2.25f,-4.25f,-5.1f,0,0,-.14f),-1.25f,-.75f,-.1f,2.4f,1.9f,.7f);
        shape(at(scope,"core","base"),"cheek_right",CORE,PartPose.offsetAndRotation(2.25f,-4.25f,-5.1f,0,0,.14f),-1.15f,-.75f,-.1f,2.4f,1.9f,.7f);
        solid(base, "jaw", BRASS, -3.45f,-1.25f,-4.4f,6.9f,.7f,1.1f,
            -3.65f,-6.0f,-5.24f,2.85f,.28f,.3f,.8f,-6,-5.24f,2.85f,.28f,.3f);
        solid(at(scope,"lamps","base"),"eyes",GLOW,-3.3f,-5.7f,-5.3f,2.4f,.42f,.22f,
            .9f,-5.7f,-5.3f,2.4f,.42f,.22f);
        solid(base,"vents",VENT,-2.2f,-7.2f,4.5f,.55f,4.8f,.35f,-.9f,-7.2f,4.5f,.55f,4.8f,.35f,
            .35f,-7.2f,4.5f,.55f,4.8f,.35f,1.65f,-7.2f,4.5f,.55f,4.8f,.35f);
        solid(fixed(scope,"tier_1"),"brow_binding",BRASS,-4.05f,-7.8f,-5.26f,8.1f,.42f,.38f,
            -4.9f,-7.35f,-4,.32f,4.4f,1.2f,4.58f,-7.35f,-4,.32f,4.4f,1.2f);
        cog(fixed(scope,"tier_2"),"temple_drive",-4.98f,-4.5f,.25f,1.25f,-Mth.HALF_PI);
        solid(fixed(scope,"tier_2"),"crown_spine",FRAME,-.65f,-9.0f,-3.2f,1.3f,.4f,6.8f,
            4.65f,-5.8f,-.7f,.5f,2.4f,2.8f);
        solid(fixed(scope,"tier_3"),"cheek_guards",PLATE,-4,-3.9f,-4.8f,.7f,2.2f,1.1f,
            3.3f,-3.9f,-4.8f,.7f,2.2f,1.1f,-3.5f,-8.9f,-2.8f,.65f,.45f,6.7f,2.85f,-8.9f,-2.8f,.65f,.45f,6.7f);
        solid(fixed(scope,"tier_4"),"crown",BRASS,-.32f,-9.12f,-4.4f,.64f,.5f,8.9f,
            -4.25f,-7.65f,-5.5f,.8f,1.6f,.4f,3.45f,-7.65f,-5.5f,.8f,1.6f,.4f);
        solid(at(scope,"lamps","tier_4"),"crown_lamp",GLOW,-.18f,-8.77f,-4.55f,.36f,.36f,.2f);
        for(int i=1;i<=3;i++) {
            solid(fixed(scope,"laminate_"+i),"forehead_plate",PLATE,-2.6f,-8.7f-i*.15f,-1.5f,5.2f,.28f,1.3f);
            solid(fixed(scope,"lining_"+i),"neck_seal",SEAL,-3.7f,-.5f+i*.14f,-3.5f,7.4f,.2f,7.2f);
            solid(fixed(scope,"damper_"+i),"rear_spring",BRASS,-3.35f+i*.6f,-3.4f,4.62f,.35f,2.1f,.4f);
        }
        solid(fixed(scope,"worn"),"fractures",DARK,-2.9f,-7.5f,-5.25f,.23f,1.5f,.12f,
            -2.65f,-6.4f,-5.25f,.65f,.2f,.12f,1.45f,-2.6f,-5.24f,.22f,1.5f,.13f);
    }

    private static void chest(PartDefinition scope) {
        var base = fixed(scope,"base");
        solid(base,"undersuit",FRAME,-4.25f,.1f,-2.35f,8.5f,10.6f,4.8f);
        solid(base,"breastplates",PLATE,-4.45f,.4f,-3.1f,3.65f,4.65f,1.2f,.8f,.4f,-3.1f,3.65f,4.65f,1.2f,
            -3.85f,.8f,2.15f,7.7f,8.9f,1.1f);
        solid(at(scope,"core","base"),"pectoral_edges",CORE,-4.1f,.55f,-3.22f,3.0f,.8f,.36f,
            1.1f,.55f,-3.22f,3.0f,.8f,.36f);
        solid(base,"collar",BRASS,-4.4f,-.42f,-2.7f,8.8f,.7f,5.4f,
            -3.8f,10.45f,-2.75f,7.6f,.6f,5.5f);
        solid(base,"ribs",PLATE,-3.35f,5.55f,-2.95f,6.7f,1.55f,.85f,
            -3.1f,7.4f,-2.88f,6.2f,1.35f,.78f,-2.85f,9.05f,-2.8f,5.7f,1.05f,.7f);
        solid(base,"rib_binding",BRASS,-3.4f,6.9f,-3.04f,6.8f,.22f,.25f,
            -3.15f,8.55f,-2.98f,6.3f,.22f,.25f);
        solid(base,"drive_socket",FRAME,-1.85f,2.25f,-3.65f,3.7f,3.7f,.75f);
        cog(base,"chest_drive",0,4.1f,-3.98f,1.8f,0);
        solid(at(scope,"lamps","base"),"mainspring_lens",GLOW,-.48f,3.62f,-4.48f,.96f,.96f,.24f);
        solid(base,"back_fins",VENT,-2.8f,1.8f,3.26f,.45f,5.8f,.35f,-1.5f,1.8f,3.26f,.45f,5.8f,.35f,
            -.2f,1.8f,3.26f,.45f,5.8f,.35f,1.1f,1.8f,3.26f,.45f,5.8f,.35f,2.4f,1.8f,3.26f,.45f,5.8f,.35f);
        solid(fixed(scope,"tier_1"),"chest_binding",BRASS,-4.5f,1.3f,-3.22f,.35f,3.65f,.32f,
            4.15f,1.3f,-3.22f,.35f,3.65f,.32f,-3.65f,1.25f,3.5f,7.3f,.4f,.3f);
        solid(fixed(scope,"tier_2"),"lateral_rods",VENT,-4.65f,4.3f,-1.8f,.45f,5.8f,.55f,
            4.2f,4.3f,-1.8f,.45f,5.8f,.55f);
        solid(at(scope,"core","tier_2"),"drive_stays",CORE,-4.8f,4.2f,-1.95f,.72f,.95f,.85f,
            4.08f,4.2f,-1.95f,.72f,.95f,.85f,-4.8f,9.05f,-1.95f,.72f,.8f,.85f,4.08f,9.05f,-1.95f,.72f,.8f,.85f);
        solid(fixed(scope,"tier_3"),"upper_shell",PLATE,-4.7f,-.2f,-2.7f,2.1f,1.3f,5.5f,
            2.6f,-.2f,-2.7f,2.1f,1.3f,5.5f);
        solid(fixed(scope,"tier_4"),"reactor_binding",BRASS,-2.1f,2.04f,-3.75f,4.2f,.3f,.3f,
            -2.1f,5.8f,-3.75f,4.2f,.3f,.3f,-2.1f,2.35f,-3.75f,.3f,3.45f,.3f,1.8f,2.35f,-3.75f,.3f,3.45f,.3f);
        solid(at(scope,"lamps","tier_4"),"clavicle_lamps",GLOW,-3.75f,1.56f,-3.28f,2.1f,.18f,.2f,
            1.65f,1.56f,-3.28f,2.1f,.18f,.2f);
        for(int i=1;i<=3;i++) {
            solid(fixed(scope,"laminate_"+i),"applied_plate",PLATE,-4.48f,1.2f+i*.85f,-3.3f-i*.08f,2.3f,.6f,.3f,
                2.18f,1.2f+i*.85f,-3.3f-i*.08f,2.3f,.6f,.3f);
            solid(fixed(scope,"lining_"+i),"rib_seal",SEAL,-3.5f,5.15f+i*1.8f,-2.92f,7,.22f,.35f);
            solid(fixed(scope,"damper_"+i),"shock_springs",BRASS,-4.85f,5.2f+i*.8f,-1.95f,.85f,.36f,.85f,
                4,5.2f+i*.8f,-1.95f,.85f,.36f,.85f);
        }
        solid(fixed(scope,"worn"),"fractures",DARK,-3.4f,2.1f,-3.24f,.22f,1.8f,.14f,
            -3.2f,3.5f,-3.24f,.8f,.22f,.14f,2.0f,7.45f,-3.05f,.22f,1.4f,.15f);
    }

    private static void arm(PartDefinition scope, boolean left) {
        float center=left?1:-1, outward=left?1:-1;
        var base=fixed(scope,"base");
        solid(base,"sleeve",FRAME,center-2.2f,-1.5f,-2.2f,4.4f,11.7f,4.4f);
        solid(base,"pauldron",PLATE,center-2.65f,-2.65f,-2.7f,5.3f,2.5f,5.4f,
            center-2.4f,0,-2.5f,4.8f,2.1f,5);
        solid(base,"upper_plate",PLATE,center-2.2f,2.4f,-2.5f,4.4f,2.1f,.8f);
        solid(base,"elbow_hinge",VENT,center-2.3f,4.8f,-2.3f,4.6f,1.3f,4.6f);
        solid(base,"vambrace",PLATE,center-2.45f,6.1f,-2.55f,4.9f,3.4f,5.1f);
        solid(at(scope,"core","base"),"knuckle_caps",CORE,center-2.3f,9.15f,-2.6f,4.6f,1.9f,5.0f);
        solid(base,"cuff",BRASS,center-2.5f,8.7f,-2.64f,5,.42f,5.28f);
        cog(base,"shoulder_drive",center+outward*2.7f,-.1f,0,1.36f,outward*Mth.HALF_PI);
        solid(at(scope,"lamps","base"),"wrist_lamp",GLOW,center-.9f,7.4f,-2.7f,1.8f,.32f,.2f);
        solid(fixed(scope,"tier_1"),"shoulder_rim",BRASS,center-2.75f,-2.8f,-2.8f,5.5f,.36f,5.6f);
        solid(fixed(scope,"tier_2"),"piston",VENT,center-.3f,1.6f,2.4f,.6f,6.8f,.55f);
        solid(fixed(scope,"tier_2"),"slider",BRASS,center-.62f,5.75f,2.4f,1.24f,1.9f,.9f);
        solid(fixed(scope,"tier_3"),"shoulder_cap",PLATE,center-2.9f,-3.45f,-2.9f,5.8f,.75f,5.8f);
        solid(fixed(scope,"tier_4"),"forearm_ribs",BRASS,center-2.62f,6.25f,-2.4f,.32f,2.2f,4.8f,
            center+2.3f,6.25f,-2.4f,.32f,2.2f,4.8f);
        solid(at(scope,"lamps","tier_4"),"pauldron_lamp",GLOW,center-1.5f,-2.3f,-2.82f,3,.2f,.2f);
        for(int i=1;i<=3;i++) {
            solid(fixed(scope,"laminate_"+i),"shoulder_plate",PLATE,center-2.5f,-2.65f-i*.2f,-1.4f,5,.25f,.9f);
            solid(fixed(scope,"lining_"+i),"cuff_seal",SEAL,center-2.4f,10.4f+i*.12f,-2.55f,4.8f,.16f,5.1f);
            solid(fixed(scope,"damper_"+i),"spring",BRASS,center-.78f,2.5f+i*.65f,2.48f,1.56f,.3f,.92f);
        }
        solid(fixed(scope,"worn"),"fracture",DARK,center-1.4f,6.2f,-2.69f,.2f,2.4f,.14f);
    }

    private static void waist(PartDefinition scope) {
        solid(fixed(scope,"base"),"waist",FRAME,-4.25f,10.7f,-2.45f,8.5f,1.65f,4.9f);
        solid(at(scope,"core","base"),"fauld",CORE,-3.8f,11.1f,-2.8f,3.2f,1.3f,.7f,.6f,11.1f,-2.8f,3.2f,1.3f,.7f);
        solid(fixed(scope,"tier_1"),"binding",BRASS,-4.35f,10.65f,-2.55f,8.7f,.3f,5.1f);
    }

    private static void leg(PartDefinition scope, boolean left) {
        var base=fixed(scope,"base");
        legSolid(base,"gaiter",FRAME,left,-2.12f,.2f,-2.12f,4.24f,7.5f,4.24f);
        legSolid(base,"inner_joint",DARK,left,left?-1.9f:1.58f,.25f,-2.16f,.32f,7.35f,4.32f);
        legSolid(base,"thigh_plates",PLATE,left,-2.25f,.8f,-2.6f,4.5f,4.65f,.85f,
            -2.15f,.8f,1.9f,4.3f,4.2f,.6f);
        legSolid(base,"knee_housing",FRAME,left,-2.35f,5.6f,-2.7f,4.7f,2.1f,1.2f);
        legSolid(base,"knee_joint",DARK,left,left?-1.9f:1.58f,5.6f,-2.74f,.32f,2.1f,.18f);
        legSolid(at(scope,"core","base"),"knee_plate",CORE,left,-1.9f,5.8f,-3.05f,3.8f,1.65f,.7f);
        legSolid(base,"knee_axle",BRASS,left,-.35f,6.25f,-3.25f,.7f,.7f,.35f);
        legSolid(fixed(scope,"tier_1"),"thigh_binding",BRASS,left,-2.3f,1.05f,-2.65f,4.6f,.35f,.3f);
        legSolid(fixed(scope,"tier_2"),"side_drive",VENT,left,left?2.12f:-2.57f,1.3f,-1.3f,.45f,4.2f,.65f);
        legSolid(fixed(scope,"tier_3"),"knee_cover",PLATE,left,-2.35f,5.45f,-2.95f,4.7f,.45f,1.1f);
        legSolid(fixed(scope,"tier_4"),"inner_rail",BRASS,left,left?-1.55f:1.2f,1.55f,-2.7f,.35f,3.1f,.35f);
        legSolid(at(scope,"lamps","tier_4"),"knee_lamp",GLOW,left,-1.1f,6.05f,-3.19f,2.2f,.18f,.2f);
        for(int i=1;i<=3;i++) {
            legSolid(fixed(scope,"laminate_"+i),"thigh_laminate",PLATE,left,-1.8f,1.5f+i*.75f,-2.65f-i*.07f,3.6f,.5f,.25f);
            legSolid(fixed(scope,"lining_"+i),"joint_seal",SEAL,left,-2.22f,5.1f+i*.13f,-2.3f,4.44f,.16f,4.6f);
            legSolid(fixed(scope,"damper_"+i),"hip_spring",BRASS,left,left?2.0f:-2.6f,1.8f+i*.6f,-1.46f,.6f,.3f,.95f);
        }
        legSolid(fixed(scope,"worn"),"fracture",DARK,left,.8f,1.8f,-2.72f,.23f,2.5f,.12f);
    }

    private static void boot(PartDefinition scope, boolean left) {
        var base=fixed(scope,"base");
        legSolid(base,"shin",FRAME,left,-2.23f,7.45f,-2.3f,4.46f,3.8f,4.6f);
        legSolid(base,"inner_joint",DARK,left,left?-1.9f:1.58f,7.45f,-2.35f,.32f,2.9f,4.7f,
            left?-1.9f:1.58f,10.35f,-3.15f,.32f,1.4f,5.4f);
        legSolid(base,"shin_plate",PLATE,left,-2.45f,7.65f,-2.8f,4.9f,2.7f,.95f);
        legSolid(base,"shoe",PLATE,left,-2.5f,10.35f,-3.35f,5,1.45f,5.9f);
        legSolid(base,"sole",DARK,left,-2.55f,11.7f,-3.45f,5.1f,.65f,6.05f);
        legSolid(at(scope,"core","base"),"toe",CORE,left,-2.35f,10.55f,-3.6f,4.7f,1.0f,1.5f);
        legSolid(base,"cuff",BRASS,left,-2.5f,7.35f,-2.55f,5,.35f,5.1f);
        legSolid(fixed(scope,"tier_1"),"heel_strap",BRASS,left,-2.6f,10.6f,1.8f,5.2f,.45f,1.0f);
        legSolid(fixed(scope,"tier_2"),"rod",VENT,left,left?2.3f:-2.75f,7.8f,.6f,.45f,3.7f,.55f);
        legSolid(fixed(scope,"tier_2"),"slider",BRASS,left,left?2.15f:-2.9f,9.05f,.48f,.75f,1.4f,.85f);
        legSolid(fixed(scope,"tier_3"),"instep_plate",PLATE,left,-2.25f,9.95f,-3.1f,4.5f,.55f,2.8f);
        legSolid(fixed(scope,"tier_4"),"toe_binding",BRASS,left,-2.5f,11.35f,-3.7f,5,.32f,.35f);
        legSolid(at(scope,"lamps","tier_4"),"shin_lamp",GLOW,left,-.22f,8.1f,-2.94f,.44f,1.4f,.2f);
        for(int i=1;i<=3;i++) {
            legSolid(fixed(scope,"laminate_"+i),"shin_laminate",PLATE,left,-1.8f,7.6f+i*.65f,-2.89f-i*.06f,3.6f,.4f,.22f);
            legSolid(fixed(scope,"lining_"+i),"ankle_seal",SEAL,left,-2.32f,7.1f+i*.1f,-2.35f,4.64f,.14f,4.7f);
            legSolid(fixed(scope,"damper_"+i),"ankle_spring",BRASS,left,left?2.1f:-2.9f,8.2f+i*.55f,.42f,.8f,.25f,.95f);
        }
        legSolid(fixed(scope,"worn"),"fracture",DARK,left,-1.3f,10.6f,-3.72f,.2f,1.2f,.15f);
    }
}
