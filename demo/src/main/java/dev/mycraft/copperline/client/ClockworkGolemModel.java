package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mycraft.copperline.client.BenchGolemRenderer.Role;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.util.Mth;

/** A single baked chassis, fitted for each trade. A renderer shares this rig between its docked workers. */
final class ClockworkGolemModel {
    final ModelPart root;
    final Set<ModelPart> paint, brass, eyes;
    private final ModelPart torso, neck, head, coupling, train, pinion, flywheel, ram, pressStock, spindle, dial;
    private final ModelPart rotor, rotorBlades;
    private final Arm left, right;
    private final Optic leftEye, rightEye;
    private final Map<Role,List<ModelPart>> fittings = new EnumMap<>(Role.class);

    ClockworkGolemModel(ModelPart root) {
        this.root = root;
        torso = root.getChild("torso");
        rotor = torso.getChild("companion_rotor");
        rotorBlades = rotor.getChild("rotor_blades");
        rotor.visible = false;
        torso.getChild("companion_cannon").visible=false;
        neck = torso.getChild("neck");
        head = neck.getChild("head");
        coupling = root.getChild("coupling");
        var movement = torso.getChild("brass");
        train = movement.getChild("train").getChild("wheel");
        pinion = movement.getChild("pinion").getChild("wheel");
        left = new Arm(torso.getChild("shoulder_l"));
        right = new Arm(torso.getChild("shoulder_r"));
        leftEye = new Optic(head.getChild("optics_l"));
        rightEye = new Optic(head.getChild("optics_r"));
        flywheel = torso.getChild("role_press").getChild("brass").getChild("flywheel").getChild("wheel");
        ram = right.wrist.getChild("role_press").getChild("ram");
        pressStock = right.wrist.getChild("role_press").getChild("stock");
        spindle = right.wrist.getChild("role_mixer").getChild("spindle");
        dial = torso.getChild("role_artisan").getChild("brass").getChild("dial");
        List<ModelPart> parts = root.getAllParts().toList();
        paint = material(parts,"paint");
        brass = material(parts,"brass");
        eyes = material(parts,"eye");
        for (var role : Role.values()) {
            String name = "role_"+role.name().toLowerCase(Locale.ROOT);
            fittings.put(role, parts.stream().filter(p -> p.hasChild(name)).map(p -> p.getChild(name)).toList());
        }
    }

    static LayerDefinition createLayer() {
        var mesh = new MeshDefinition();
        BenchhandFrame.build(mesh.getRoot());
        return LayerDefinition.create(mesh,64,64);
    }

    private static Set<ModelPart> material(List<ModelPart> parts,String name) {
        var result = new HashSet<ModelPart>();
        for (var part : parts) {
            if (part.hasChild(name)) part.getChild(name).getAllParts().forEach(result::add);
        }
        return Set.copyOf(result);
    }

    void animate(Role role,float lean,float wave,float cos,float time,int tableDy,float driveRadians) {
        for (var entry : fittings.entrySet()) {
            for (var fitting : entry.getValue()) fitting.visible = entry.getKey()==role;
        }
        boolean socketTool = role==Role.MIXER || role==Role.PRESS;
        right.innerJaw.visible = right.outerJaw.visible = !socketTool;

        float gaze = Mth.sin(time*.034f);
        float breathing = Mth.sin(time*.063f);
        float inclination = tableDy<0 ? 10f : tableDy>0 ? 1f : 5f;
        torso.xRot = degrees(Mth.lerp(lean,2.5f,inclination+2f*wave));
        torso.yRot = degrees(lean*3.2f*cos);
        neck.xRot = degrees(Mth.lerp(lean,-9f+breathing*1.6f,5f));
        head.yRot = degrees(Mth.lerp(lean,15f*gaze,6f*cos));
        head.xRot = degrees(Mth.lerp(lean,4f*breathing,9f-4f*wave));
        head.zRot = degrees(Mth.lerp(lean,3.2f*Mth.sin(time*.023f),2f*cos));
        // The eyelids are visors pivoted on the lens housings. They close together, look and cant independently.
        float blink = Math.max(0,1f-Math.abs(time%103f-96f)/2f);
        leftEye.aim(gaze, lean, blink, wave, 1);
        rightEye.aim(gaze, lean, blink, wave, -1);

        // The chassis stays locked to the turntable. Only this keyed quill and the driven train spin.
        coupling.yRot = driveRadians;
        train.zRot = driveRadians - Mth.HALF_PI;
        pinion.zRot = -driveRadians*(10f/6f) + Mth.HALF_PI + Mth.PI/6f;
        flywheel.zRot = driveRadians;
        spindle.yRot = -driveRadians*2f;
        dial.zRot = degrees(-28f + lean*(25f+16f*wave));
        left.drive(driveRadians);
        right.drive(-driveRadians);

        // Work is brought into the dock. Fold the elbows inward across the chest, clear of a full-height table.
        float lift = tableDy*3f;
        left.extend(lean*.45f);
        right.extend(lean*.50f);
        float slam = Math.max(0,wave);
        slam *= slam;
        ram.y = -.24f + lean*slam*1.04f;
        switch (role) {
            case PRESS -> {
                float upper = -52f+4f*slam-lift, elbow = -100f+2f*slam;
                right.pose(lean,upper,elbow,63f,0,-upper-elbow-inclination,0,0);
                left.pose(lean,-38f-lift,-104f,-65f,0,40f,0,5f);
            }
            case MIXER -> {
                // Keep the whisk pointing down as the elbow circles over the bowl.
                float upper = -99f+4f*wave-lift, elbow = -64f+4f*cos;
                right.pose(lean,upper,elbow,64f+4f*cos,2f*wave,
                        -upper-elbow-inclination,0,0);
                left.pose(lean,-37f-lift,-100f,-56f,0,105f,0,5f);
            }
            case GARDENER -> {
                float chop = Math.max(0,cos);
                right.pose(lean,-62f+18f*chop-lift,-93f+5f*chop,65f,0,20f*wave,0,7f);
                left.pose(lean,-40f-lift,-95f,-59f,0,39f,0,9f);
            }
            case ARTISAN -> {
                right.pose(lean,-53f+6f*wave-lift,-100f,63f+3f*cos,0,19f,11f*wave,6f);
                left.pose(lean,-38f-lift,-98f,-58f,0,38f,0,6f);
            }
            case ASSEMBLY -> {
                right.pose(lean,-26f+20f*wave-lift,-117f-8f*wave,66f-5f*cos,0,20f,16f*cos,6f);
                left.pose(lean,-13f-4f*cos-lift,-117f,-59f,0,38f,0,10f+5f*wave);
            }
        }
        // Heavy tooling hangs vertically when parked, within the front edge of the dock.
        if (socketTool) right.wrist.xRot+=degrees(57f*(1f-lean));
    }

    /** Apply exactly the same bones as the gripper render. The origin is now between its fingertips. */
    void travel(float phase){
        for(String side:new String[]{"tread_l","tread_r"}){
            var tread=root.getChild(side);
            float radius=1.42f,run=4.2f,arc=Mth.PI*radius,total=2*(run+arc);
            for(int i=0;i<20;i++){
                var shoe=tread.getChild("shoe_"+i);float s=((i*total/20+phase)%total+total)%total,angle;
                if(s<run){shoe.y=-radius;shoe.z=-run/2+s;angle=0;}
                else if(s<run+arc){angle=(s-run)/radius;shoe.y=-radius*Mth.cos(angle);shoe.z=run/2+radius*Mth.sin(angle);}
                else if(s<2*run+arc){shoe.y=radius;shoe.z=run/2-(s-run-arc);angle=Mth.PI;}
                else{angle=Mth.PI+(s-2*run-arc)/radius;shoe.y=-radius*Mth.cos(angle);shoe.z=-run/2+radius*Mth.sin(angle);}
                shoe.xRot=-angle;
            }
            for(int i=0;i<3;i++)tread.getChild("axle_"+i).getChild("roller_"+i).zRot=phase/(i==1?.72f:1.16f)*(side.equals("tread_l")?1:-1);
        }
    }
    void power(boolean battery,boolean engine){
        var cradle=torso.getChild("rear_cradle");cradle.getChild("battery_pack").visible=battery;cradle.getChild("engine_pack").visible=engine;
    }

    void rotor(boolean fitted, boolean flying, float time) {
        rotor.visible = fitted;
        rotorBlades.yRot = flying ? time * .76f : Mth.PI / 4;
    }
    void companion(boolean visible){torso.getChild("companion_cannon").visible=visible;}
    void hand(PoseStack pose, boolean rightHand) {
        root.translateAndRotate(pose);
        torso.translateAndRotate(pose);
        (rightHand ? right : left).socketPose(pose);
    }
    /**
     * The companion's hammer blow (#288), over one swing: the arm rises and cocks the wrist, strikes down through its
     * rest pose at the impact, and settles back. Mining strokes start each blow so that the impact meets the work.
     */
    void companionSwing(float progress){
        if(progress<=0)return;
        float impact=(dev.mycraft.copperline.CompanionGolem.IMPACT_TICKS-1f)/dev.mycraft.copperline.CompanionGolem.SWING_TICKS;
        float windup=impact*.72f,raise,strike;
        if(progress<windup){raise=ease(progress/windup);strike=0;}
        else if(progress<impact){float t=(progress-windup)/(impact-windup);raise=1-t;strike=t*t;}
        else{raise=0;strike=1-ease((progress-impact)/(1-impact));}
        right.upper.xRot+=degrees(-72*raise+24*strike);
        right.fore.xRot+=degrees(-30*raise+18*strike);
        right.wrist.xRot+=degrees(34*raise-40*strike);
        torso.yRot+=degrees(-7*raise+13*strike);
        torso.xRot+=degrees(-3*raise+6*strike);
    }
    private static float ease(float t){t=Mth.clamp(t,0,1);return t*t*(3-2*t);}

    void workpiece(PoseStack pose, Role role) {
        if (role == Role.PRESS) {
            root.translateAndRotate(pose);
            torso.translateAndRotate(pose);
            right.wristPose(pose);
            pressStock.translateAndRotate(pose);
        } else {
            hand(pose, false);
            if (role == Role.MIXER) pose.translate(0, -.09, 0);
        }
    }

    private static float degrees(float value) { return value * Mth.DEG_TO_RAD; }

    private static final class Optic {
        final ModelPart iris, brow;
        Optic(ModelPart lens) {
            iris=lens.getChild("iris");
            brow=lens.getChild("brow");
        }
        void aim(float gaze,float lean,float blink,float wave,int side) {
            iris.x=Mth.lerp(lean,.20f*gaze,-.08f*side);
            iris.y=lean*(.10f+.045f*wave);
            brow.xRot=degrees(2f+64f*blink);
            brow.zRot=degrees(side*(3f+lean*6f));
        }
    }

    private static final class Arm {
        final ModelPart shoulder, upper, fore, wrist, slider, innerJaw, outerJaw, socket;
        final ModelPart shoulderGear, elbowGear;
        Arm(ModelPart shoulder) {
            this.shoulder=shoulder;
            upper=shoulder.getChild("upper");
            fore=upper.getChild("fore");
            shoulderGear=upper.getChild("brass").getChild("shoulder_servo").getChild("wheel");
            elbowGear=fore.getChild("brass").getChild("elbow_servo").getChild("wheel");
            wrist=fore.getChild("wrist");
            slider=fore.getChild("slider");
            innerJaw=wrist.getChild("jaw_r");
            outerJaw=wrist.getChild("jaw_l");
            socket=wrist.getChild("socket");
        }
        void drive(float angle) {
            // Bearing yaw already aligns local Z with the arm's axle. The 8-tooth and 6-tooth
            // servo wheels share a drive, with the smaller wheel turning faster in reverse.
            shoulderGear.zRot=angle;
            elbowGear.zRot=-angle*(8f/6f);
        }
        void extend(float length) {
            wrist.y=BenchhandFrame.FORE_LENGTH+length;
            slider.yScale=1f+length/.40f;
        }
        void pose(float lean,float armPitch,float elbow,float yaw,float bank,float wristPitch,float twist,float spread) {
            shoulder.yRot=degrees(-Mth.lerp(lean,Math.copySign(49f,yaw),yaw));
            shoulder.zRot=degrees(lean*bank);
            upper.xRot=degrees(Mth.lerp(lean,-15f,armPitch));
            fore.xRot=degrees(Mth.lerp(lean,-52f,elbow));
            wrist.xRot=degrees(Mth.lerp(lean,8f,wristPitch));
            wrist.yRot=degrees(lean*twist);
            innerJaw.zRot=degrees(Mth.lerp(lean,9f,spread));
            outerJaw.zRot=-innerJaw.zRot;
        }
        void socketPose(PoseStack pose) {
            wristPose(pose);
            socket.translateAndRotate(pose);
        }
        void wristPose(PoseStack pose) {
            shoulder.translateAndRotate(pose);
            upper.translateAndRotate(pose);
            fore.translateAndRotate(pose);
            wrist.translateAndRotate(pose);
        }
    }
}
