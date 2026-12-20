package dev.mycraft.copperline.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.PartDefinition;

/** Dimensions are in model pixels, with -Y up and -Z toward the workbench. */
final class BenchhandFrame {
    static final float PI = (float) Math.PI;
    static final float UPPER_LENGTH = 3.45f;
    static final float FORE_LENGTH = 3.15f;

    private BenchhandFrame() {}

    /** The top of the brows in torso space: neck -3.94, head -2.28, lens -1.13, brow -0.94, plate -0.34. */
    private static final float BROW_TOP = -3.94f - 2.28f - 1.13f - .94f - .34f;
    static CubeListBuilder steel() { return CubeListBuilder.create().texOffs(32, 48); }
    static CubeListBuilder enamel() { return CubeListBuilder.create().texOffs(32, 0); }
    static CubeListBuilder alloy() { return CubeListBuilder.create().texOffs(0, 0); }
    private static CubeListBuilder rubber() { return CubeListBuilder.create().texOffs(0, 48); }
    private static CubeListBuilder glass() { return CubeListBuilder.create().texOffs(16, 24); }

    static PartDefinition part(PartDefinition parent, String name, CubeListBuilder cubes, float x, float y, float z) {
        return parent.addOrReplaceChild(name, cubes, PartPose.offset(x, y, z));
    }

    static PartDefinition joint(PartDefinition parent, String name, float x, float y, float z) {
        return part(parent, name, CubeListBuilder.create(), x, y, z);
    }

    static PartDefinition fixed(PartDefinition parent, String name, CubeListBuilder cubes) {
        return parent.addOrReplaceChild(name, cubes, PartPose.ZERO);
    }

    static PartDefinition tilted(PartDefinition parent, String name, CubeListBuilder cubes,
                                 float x, float y, float z, float pitch, float yaw, float roll) {
        return parent.addOrReplaceChild(name, cubes, PartPose.offsetAndRotation(x, y, z, pitch, yaw, roll));
    }

    /** Flat octagonal faces with a clean perimeter even with the Minecraft cuboid baker. */
    static CubeListBuilder disc(CubeListBuilder b, float r, float z, float depth) {
        float corner = r * .42f;
        b.addBox(-r, -corner, z, 2*r, 2*corner, depth);
        b.addBox(-r*.84f, -r*.77f, z, r*1.68f, r*.77f-corner, depth)
                .addBox(-r*.84f, corner, z, r*1.68f, r*.77f-corner, depth);
        return b.addBox(-r*.55f, -r, z, r*1.1f, r*.23f, depth)
                .addBox(-r*.55f, r*.77f, z, r*1.1f, r*.23f, depth);
    }

    /** Spin belongs to the child on its local Z axle, after orienting the bearing. */
    static PartDefinition gear(PartDefinition parent, String name, float x, float y, float z,
                               float pitchRadius, int teeth, float depth, float yaw) {
        var bearing = tilted(parent, name, CubeListBuilder.create(), x, y, z, 0, yaw, 0);
        float hub = pitchRadius * .23f;
        var wheel = fixed(bearing, "wheel", alloy()
                .addBox(-hub, -hub, -depth*.66f, 2*hub, 2*hub, depth*1.32f)
                .addBox(-pitchRadius*.77f, -hub*.55f, -depth*.44f, pitchRadius*1.54f, hub*1.1f, depth*.88f)
                .addBox(-hub*.55f, -pitchRadius*.77f, -depth*.44f, hub*1.1f, pitchRadius*1.54f, depth*.88f));
        float halfAngle = PI / teeth;
        float rim = pitchRadius * .84f;
        float width = 2 * rim * (float) Math.tan(halfAngle);
        float toothWidth = pitchRadius * halfAngle * .88f;
        for (int tooth = 0; tooth < teeth; tooth++) {
            tilted(wheel, "segment_" + tooth, alloy()
                    .addBox(-width/2, rim*.76f, -depth/2, width, rim*.24f, depth)
                    .addBox(-toothWidth/2, rim, -depth/2, toothWidth, pitchRadius*1.09f-rim, depth),
                    0, 0, 0, 0, 0, 2*halfAngle*tooth);
        }
        return wheel;
    }

    static void build(PartDefinition root) {
        for (int side : new int[]{-1, 1}) track(root, side);

        // The pedestal's turntable ends at y=5. A keyed rotating quill crosses the visible air gap.
        part(root, "dock_bearing", steel()
                .addBox(-1.42f,-.32f,-1.42f,2.84f,.38f,2.84f)
                .addBox(-2.1f,-3.41f,-1.75f,4.2f,.63f,3.5f)
                .addBox(-3.22f,-2.25f,-.45f,6.44f,.7f,.9f), 0,-5,0);
        var drive = joint(root, "coupling", 0,-5,0);
        fixed(drive, "brass", alloy().addBox(-.57f,-2.85f,-.57f,1.14f,2.86f,1.14f)
                .addBox(-.35f,-1.07f,-1.06f,.7f,.55f,2.12f)
                .addBox(-1.06f,-1.07f,-.35f,2.12f,.55f,.7f));
        part(root,"gearcase",enamel().addBox(-1.55f,-1.05f,-1.12f,3.1f,1.45f,2.24f),0,-8.24f,0);
        var spine = tilted(root, "lumbar", steel().addBox(-.6f,-3.68f,-.59f,1.2f,3.8f,1.18f),0,-8.8f,0,-.17f,0,0);
        fixed(spine,"brass",alloy().addBox(-1.15f,-3.37f,-.2f,.36f,3.41f,.4f)
                .addBox(.79f,-3.37f,-.2f,.36f,3.41f,.4f)
                .addBox(-1.23f,-1.22f,-.35f,.56f,1.22f,.7f).addBox(.67f,-1.22f,-.35f,.56f,1.22f,.7f));
        var torso = part(root, "torso", steel()
                .addBox(-1.90f,-3.9f,.93f,3.8f,3.7f,.55f)
                .addBox(-3.83f,-3.80f,-.41f,7.66f,.68f,.82f)
                .addBox(-2.18f,-3.3f,-.78f,.44f,2.85f,1.85f)
                .addBox(1.74f,-3.3f,-.78f,.44f,2.85f,1.85f),0,-12.09f,.56f);
        fixed(torso,"paint",alloy()
                .addBox(-2.26f,-4.02f,-1.44f,4.52f,.54f,2.55f)
                .addBox(-2.23f,-.53f,-1.45f,4.46f,.57f,2.47f));
        // A blackened bedplate is recessed behind the actual gear apertures.
        part(torso,"movement_plate",steel().addBox(-2.08f,-3.38f,-.43f,4.16f,2.83f,.37f),0,0,0);
        var gears = joint(torso,"brass",0,0,0);
        gear(gears,"train",-.8f,-2.00f,-.94f,1.20f,10,.46f,0);
        gear(gears,"pinion",1.12f,-2.00f,-.94f,.72f,6,.46f,0);
        // Two keyed side rails and the central retaining foot accept a removable power pack.
        var carrier = part(torso,"rear_cradle",steel().addBox(-1.78f,-2.95f,1.58f,.35f,2.75f,1.09f)
                .addBox(1.43f,-2.95f,1.58f,.35f,2.75f,1.09f)
                .addBox(-1.75f,-.55f,1.53f,3.5f,.47f,1.25f),0,0,0);
        fixed(carrier,"brass",alloy().addBox(-1.20f,-.84f,2.09f,.47f,.58f,.42f)
                .addBox(.73f,-.84f,2.09f,.47f,.58f,.42f));
        // The open bay has contact fingers and a ventilation grille between the two rails.
        var grille = steel();
        for (int rib=0; rib<3; rib++) {
            grille.addBox(-1.19f,-2.73f+rib*.49f,1.47f,2.38f,.25f,.24f);
        }
        fixed(carrier,"grille",grille);
        var battery=part(carrier,"battery_pack",steel().addBox(-1.2f,-2.65f,1.76f,2.4f,2.1f,1.2f),0,0,0);
        fixed(battery,"paint",alloy().addBox(-1.03f,-2.48f,2.92f,2.06f,1.75f,.18f));
        fixed(battery,"brass",alloy().addBox(-.7f,-2.8f,2.08f,.45f,.28f,.48f).addBox(.25f,-2.8f,2.08f,.45f,.28f,.48f));
        var engine=part(carrier,"engine_pack",steel().addBox(-1.45f,-.56f,1.72f,2.9f,1.3f,1.35f),0,0,0);
        fixed(engine,"brass",alloy().addBox(-1.25f,-.36f,3.03f,2.5f,.9f,.16f));
        gear(engine,"engine_wheel",0,.08f,3.22f,.52f,6,.24f,0);

        var cannon=part(torso,"companion_cannon",steel().addBox(-.65f,-.65f,-3.4f,1.3f,1.3f,3.8f),3,-4.1f,.2f);
        fixed(cannon,"brass",alloy().addBox(-.82f,-.82f,-2.3f,1.64f,1.64f,.4f)
                .addBox(-.82f,-.82f,-1.3f,1.64f,1.64f,.4f));
        fixed(cannon,"eye",glass().addBox(-.45f,-.45f,-3.55f,.9f,.9f,.2f));
        var bank=part(cannon,"heat_bank",steel().addBox(-.7f,-.7f,.4f,1.4f,1.4f,2.2f),0,0,0);
        for(int fin=0;fin<4;fin++)fixed(bank,"cooling_"+fin,alloy().addBox(-.9f,-.9f,.55f+fin*.5f,1.8f,1.8f,.2f));

        // The blade plane sits one world block (16 units at the renderer's 0.64 companion scale) above the brow, the golem's
        // highest point, so raised arms and the head never reach it. The mast is jointed in short sections so each
        // samples the same patch of the texture.
        float hub = BROW_TOP - 16 / .64f, base = -2.5f;
        int sections = 5;
        float length = (base - hub - .3f) / sections;
        var mast = steel().addBox(-1.05f,-2.9f,1.6f,2.1f,2.35f,1.35f);
        var collars = alloy();
        for (int i = 0; i < sections; i++) {
            float top = base - (i + 1) * length;
            mast.addBox(-.36f, top, 2.03f, .72f, length, .72f);
            collars.addBox(-.64f, top - .24f, 1.76f, 1.28f, .48f, 1.28f);
        }
        var rotor = part(torso, "companion_rotor", mast, 0, 0, 0);
        fixed(rotor,"brass",collars);
        var blades = part(rotor, "rotor_blades", steel()
                .addBox(-.64f,-.32f,-.64f,1.28f,.64f,1.28f)
                .addBox(-5.5f,-.15f,-.33f,11f,.3f,.66f)
                .addBox(-.33f,-.15f,-5.5f,.66f,.3f,11f),0,hub,2.39f);
        fixed(blades,"brass",alloy().addBox(-5.5f,-.16f,-.35f,1.3f,.33f,.7f)
                .addBox(4.2f,-.16f,-.35f,1.3f,.33f,.7f)
                .addBox(-.35f,-.16f,-5.5f,.7f,.33f,1.3f)
                .addBox(-.35f,-.16f,4.2f,.7f,.33f,1.3f));

        optics(torso);
        arm(torso,-1);
        arm(torso,1);
        BenchhandFittings.build(torso);
    }

    private static void track(PartDefinition root, int side) {
        var bogie = part(root,side < 0 ? "tread_r" : "tread_l",steel()
                .addBox(-.69f,-.47f,-2.52f,1.38f,.94f,5.04f),side*3.13f,-6.60f,0);
        fixed(bogie,"paint",alloy()
                .addBox(-.75f,-.82f,-2.0f,1.5f,.45f,4.0f));
        float radius = 1.42f, halfRun = 2.1f;
        float straight = halfRun*2, arc = PI*radius, length = 2*(straight+arc);
        int linkCount = 20;
        for (int i=0; i<linkCount; i++) {
            float s = i*length/linkCount;
            float y, z, angle;
            if(s<straight) { y=-radius; z=-halfRun+s; angle=0; }
            else if(s<straight+arc) {
                angle=(s-straight)/radius;
                y=-radius*(float)Math.cos(angle); z=halfRun+radius*(float)Math.sin(angle);
            } else if(s<2*straight+arc) { y=radius; z=halfRun-(s-straight-arc); angle=PI; }
            else {
                angle=PI+(s-2*straight-arc)/radius;
                y=-radius*(float)Math.cos(angle); z=-halfRun+radius*(float)Math.sin(angle);
            }
            tilted(bogie,"shoe_"+i,rubber()
                    .addBox(-.97f,-.18f,-.405f,1.94f,.38f,.81f)
                    .texOffs(32,48).addBox(-.85f,-.235f,-.14f,1.7f,.065f,.28f),
                    0,y,z,-angle,0,0);
        }
        for(int i=0;i<3;i++) {
            float r = i==1 ? .72f : 1.16f;
            var axle = tilted(bogie,"axle_"+i,CubeListBuilder.create(),
                    0,i==1 ? .37f : 0,(i-1)*halfRun,0,side*PI/2,0);
            var wheel = fixed(axle,"roller_"+i,disc(steel(),r,-.66f,1.32f));
            fixed(wheel,"brass",alloy().addBox(-r*.65f,-.13f,.66f,1.30f*r,.26f,.12f)
                    .addBox(-.17f,-.17f,.78f,.34f,.34f,.11f));
        }
    }

    private static void optics(PartDefinition torso) {
        var neck = part(torso,"neck",steel().addBox(-.52f,-2.46f,-.47f,1.04f,2.50f,.94f),0,-3.94f,0);
        fixed(neck,"brass",alloy().addBox(-1.06f,-2.35f,-.20f,.36f,2.4f,.4f)
                .addBox(.70f,-2.35f,-.20f,.36f,2.4f,.4f));
        var head = part(neck,"head",steel().addBox(-2.72f,-1.69f,-.64f,5.44f,1.49f,1.77f),0,-2.28f,-.25f);
        fixed(head,"paint",alloy().addBox(-2.81f,-2.02f,-.99f,5.62f,.45f,2.07f));
        fixed(head,"bridge",enamel().addBox(-.39f,-1.44f,-1.40f,.78f,.63f,.81f)
                .addBox(-1.39f,-.57f,1.13f,2.78f,.33f,.20f));
        for(int side : new int[]{-1,1}) {
            var lens = part(head,side<0?"optics_r":"optics_l",disc(enamel(),1.25f,-.91f,1.47f),
                    side*1.51f,-1.13f,-.95f);
            fixed(lens,"bezel",disc(steel(),1.09f,-1.13f,.23f));
            fixed(lens,"glass",disc(glass(),.85f,-1.24f,.12f));
            var iris = joint(lens,"iris",0,0,-1.27f);
            fixed(iris,"eye",CubeListBuilder.create().texOffs(0,24)
                    .addBox(-.36f,-.39f,-.10f,.72f,.78f,.10f));
            fixed(iris,"catchlight",enamel().addBox(-.44f,-.49f,-.115f,.25f,.24f,.10f));
            var brow = joint(lens,"brow",0,-.94f,-.18f);
            fixed(brow,"paint",alloy().addBox(-1.22f,-.34f,-1.34f,2.44f,.36f,1.66f));
        }
    }

    private static void arm(PartDefinition torso, int side) {
        var shoulder = part(torso,side<0?"shoulder_r":"shoulder_l",steel()
                .addBox(-.74f,-.48f,-.48f,1.48f,.96f,.96f),side*3.31f,-3.44f,0);
        var cap = tilted(shoulder,"fairing",enamel().addBox(-.78f,-1.04f,-.75f,1.56f,.40f,1.62f),
                0,0,0,0,0,side*.12f);
        fixed(cap,"paint",alloy().addBox(-.67f,-.91f,-.82f,1.34f,.20f,.14f));
        var upper = part(shoulder,"upper",steel().addBox(-.43f,.33f,-.57f,.86f,UPPER_LENGTH-.48f,.46f)
                .addBox(-.43f,.36f,.26f,.86f,UPPER_LENGTH-.50f,.38f),0,0,0);
        var armBrass = fixed(upper,"brass",alloy()
                .addBox(-.18f,.44f,-.09f,.36f,UPPER_LENGTH-.75f,.36f));
        gear(armBrass,"shoulder_servo",side*.82f,0,0,.84f,8,.31f,side*PI/2);
        var fore = part(upper,"fore",steel().addBox(-.47f,-.43f,-.43f,.94f,.86f,.86f)
                .addBox(-.31f,.30f,-.36f,.62f,FORE_LENGTH-.47f,.72f),0,UPPER_LENGTH,0);
        fixed(fore,"paint",alloy().addBox(-.50f,.68f,-.54f,1f,1.20f,1.05f));
        var elbowBrass = fixed(fore,"brass",alloy().addBox(-.21f,1.87f,.37f,.42f,1.19f,.40f));
        gear(elbowBrass,"elbow_servo",side*.61f,0,0,.67f,6,.29f,side*PI/2);
        var slider = joint(fore,"slider",0,FORE_LENGTH-.40f,0);
        fixed(slider,"brass",alloy().addBox(-.21f,0,-.20f,.42f,.4f,.40f));
        var wrist = part(fore,"wrist",steel().addBox(-.54f,-.10f,-.47f,1.08f,.76f,.94f),0,FORE_LENGTH,0);
        for(int finger : new int[]{-1,1}) {
            var jaw=part(wrist,finger<0?"jaw_r":"jaw_l",steel()
                    .addBox(-.16f,-.10f,-.39f,.32f,1.13f,.78f),finger*.58f,.32f,0);
            float toe = finger<0 ? -.15f : -.40f;
            fixed(jaw,"brass",alloy().addBox(toe,.90f,-.36f,.55f,.33f,.72f));
        }
        joint(wrist,"socket",0,1.13f,0);
    }
}
