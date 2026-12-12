package dev.mycraft.copperline.client;

import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;

/**
 * Shared benchhand silhouette and replaceable trade fittings. Geometry is kept separate from animation so
 * all five workers use the same joints, material passes and attachment points. Model -Y is up, -Z is front.
 * Paint identifies a family; the silhouette of the fitted mechanism identifies its trade without color.
 */
final class ClockworkGolemModel {
    private ClockworkGolemModel() {}

    static LayerDefinition createLayer() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        for (int side : new int[]{-1, 1}) {
            float x = side < 0 ? -6f : 3f;
            root.addOrReplaceChild(side < 0 ? "tread_r" : "tread_l", CubeListBuilder.create()
                    .texOffs(0, 48).addBox(x, -8f, -5f, 3f, 3f, 10f)
                    .texOffs(52, 48).addBox(side < 0 ? x - 1f : x + 3f, -8f, -4.5f, 1f, 2f, 2f)
                    .texOffs(52, 48).addBox(side < 0 ? x - 1f : x + 3f, -8f, 2.5f, 1f, 2f, 2f), PartPose.ZERO);
        }
        root.addOrReplaceChild("hip", steel().addBox(-2.5f, -10f, -2f, 5f, 3f, 4f)
                .addBox(-5f, -8.5f, -.5f, 10f, 1f, 1f), PartPose.ZERO);
        var hipGear = gear(root, "hip_gear", 1.55f, .65f, PartPose.offset(0, -8.5f, -2.6f));
        var torso = root.addOrReplaceChild("torso", CubeListBuilder.create().texOffs(32, 0)
                .addBox(-3.5f, -6f, -2.5f, 7f, 6f, 5f), PartPose.offset(0, -10f, 0));
        torso.addOrReplaceChild("plate", metal()
                .addBox(-2.5f, -5f, -3f, 5f, .85f, .7f)
                .addBox(-2.5f, -1.9f, -3f, 5f, .85f, .7f), PartPose.ZERO);
        var mechanism = torso.addOrReplaceChild("mechanism", metal()
                .addBox(-.5f, -6.7f, 2.65f, 1f, 7.6f, 1f)
                .addBox(-5.1f, -5.6f, 2.6f, 10.2f, .8f, .8f), PartPose.ZERO);
        gear(mechanism, "back_cog", 2.5f, .85f, PartPose.offset(0, -3f, 3.2f));
        gear(mechanism, "counter_cog", 1.45f, .75f, PartPose.offset(3.75f, -1.65f, 3.25f));
        gear(mechanism, "chest_cog", 1.35f, .55f, PartPose.offset(0, -3f, -3.65f));
        torso.addOrReplaceChild("drive_guards", steel()
                .addBox(-3.15f, -6.4f, 2.65f, .6f, 7f, .65f)
                .addBox(2.55f, -6.4f, 2.65f, .6f, 7f, .65f), PartPose.ZERO);

        var neck = torso.addOrReplaceChild("neck", steel().addBox(-.5f, -4f, -.5f, 1f, 4f, 1f), PartPose.offset(0, -6f, 0));
        neck.addOrReplaceChild("neck_rods", metal()
                .addBox(-1.65f, -3.65f, .4f, .55f, 3.7f, .55f)
                .addBox(1.1f, -3.65f, .4f, .55f, 3.7f, .55f)
                .addBox(-1.9f, -1f, .15f, .95f, 1.2f, 1f)
                .addBox(.95f, -1f, .15f, .95f, 1.2f, 1f), PartPose.ZERO);
        var head = neck.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(32, 24).addBox(-4f, -3f, -1.5f, 8f, 3f, 3f)
                .texOffs(16, 24).addBox(-3.5f, -2.5f, -4.5f, 2f, 2f, 3f)
                .texOffs(16, 24).addBox(1.5f, -2.5f, -4.5f, 2f, 2f, 3f), PartPose.offset(0, -4f, 0));
        head.addOrReplaceChild("pupil_l", CubeListBuilder.create().texOffs(0, 24).addBox(-3f, -2f, -4.7f, 1f, 1f, 1f), PartPose.ZERO);
        head.addOrReplaceChild("pupil_r", CubeListBuilder.create().texOffs(0, 24).addBox(2f, -2f, -4.7f, 1f, 1f, 1f), PartPose.ZERO);
        head.addOrReplaceChild("brow_l", metal().addBox(-1.5f, -1f, -.5f, 3f, 1f, 1f), PartPose.offset(-2.5f, -3f, -3.5f));
        head.addOrReplaceChild("brow_r", metal().addBox(-1.5f, -1f, -.5f, 3f, 1f, 1f), PartPose.offset(2.5f, -3f, -3.5f));
        head.addOrReplaceChild("assembly_loupe", metal()
                .addBox(-4.05f, -3.05f, -4.9f, 3.1f, .45f, .65f)
                .addBox(-4.05f, -.4f, -4.9f, 3.1f, .45f, .65f)
                .addBox(-4.05f, -2.6f, -4.9f, .45f, 2.2f, .65f)
                .addBox(-1.4f, -2.6f, -4.9f, .45f, 2.2f, .65f), PartPose.ZERO);

        for (int side : new int[]{-1, 1}) arm(torso, side);
        press(torso);
        mixer(torso);
        assembly(torso);
        artisan(torso);
        gardener(torso);
        return LayerDefinition.create(mesh, 64, 64);
    }

    private static CubeListBuilder metal() { return CubeListBuilder.create().texOffs(0, 0); }
    private static CubeListBuilder steel() { return CubeListBuilder.create().texOffs(32, 48); }

    /** Eight separate teeth, a cross-spoke body and a proud axle; the parent rotates as one rigid gear. */
    private static PartDefinition gear(PartDefinition parent, String name, float radius, float depth, PartPose pose) {
        var g = parent.addOrReplaceChild(name, metal()
                .addBox(-radius + .35f, -.65f, -depth / 2, radius * 2 - .7f, 1.3f, depth)
                .addBox(-.65f, -radius + .35f, -depth / 2, 1.3f, radius * 2 - .7f, depth)
                .addBox(-.6f, -.6f, -depth / 2 - .25f, 1.2f, 1.2f, depth + .5f), pose);
        for (int tooth = 0; tooth < 8; tooth++) {
            g.addOrReplaceChild("tooth_" + tooth, metal()
                    .addBox(-.48f, radius - .7f, -depth / 2, .96f, .9f, depth),
                    PartPose.offsetAndRotation(0, 0, 0, 0, 0, (float) (tooth * Math.PI / 4)));
        }
        return g;
    }

    private static void arm(PartDefinition torso, int side) {
        var shoulder = torso.addOrReplaceChild(side < 0 ? "shoulder_r" : "shoulder_l", CubeListBuilder.create(), PartPose.offset(side * 4.5f, -5f, 0));
        shoulder.addOrReplaceChild("pad", metal().addBox(-1f, -1f, -1f, 2f, 2f, 2f), PartPose.ZERO);
        var upper = shoulder.addOrReplaceChild("upper", steel().addBox(-.8f, 0, -.8f, 1.6f, 4f, 1.6f), PartPose.offset(0, 1f, 0));
        upper.addOrReplaceChild("link_rods", metal()
                .addBox(-1.4f, .1f, -.35f, .4f, 3.8f, .7f)
                .addBox(1f, .1f, -.35f, .4f, 3.8f, .7f), PartPose.ZERO);
        gear(upper, "elbow_cog", 1.15f, .55f,
                PartPose.offsetAndRotation(side * 1.25f, 4f, 0, 0, (float) (Math.PI / 2), 0));
        var fore = upper.addOrReplaceChild("fore", steel().addBox(-.8f, 0, -.8f, 1.6f, 4f, 1.6f), PartPose.offset(0, 4f, 0));
        fore.addOrReplaceChild("piston", metal()
                .addBox(-.75f, .15f, .75f, 1.5f, 1.65f, 1f)
                .addBox(-.25f, 1.8f, .95f, .5f, 2.25f, .5f), PartPose.ZERO);
        fore.addOrReplaceChild("grip", steel()
                .addBox(-1.15f, 0, -.6f, .8f, 2f, 1.2f)
                .addBox(.35f, 0, -.6f, .8f, 2f, 1.2f), PartPose.offset(0, 4f, 0));
    }

    private static PartDefinition role(PartDefinition torso, String name) {
        return torso.addOrReplaceChild("role_" + name, CubeListBuilder.create(), PartPose.ZERO);
    }

    private static void press(PartDefinition torso) {
        var role = role(torso, "press");
        role.addOrReplaceChild("paint", metal()
                .addBox(-5.6f, -7.1f, 1.1f, 11.2f, 1.5f, 1.5f)
                .addBox(-5.65f, -5.6f, 1.15f, 2f, 3.8f, 2f)
                .addBox(3.65f, -5.6f, 1.15f, 2f, 3.8f, 2f), PartPose.ZERO);
        var brass = role.addOrReplaceChild("brass", metal()
                .addBox(-5.8f, -5.8f, .95f, 2.3f, .65f, 2.4f)
                .addBox(3.5f, -5.8f, .95f, 2.3f, .65f, 2.4f), PartPose.ZERO);
        brass.addOrReplaceChild("rams", metal()
                .addBox(-5.05f, -2.1f, 1.7f, .8f, 3f, .8f)
                .addBox(4.25f, -2.1f, 1.7f, .8f, 3f, .8f)
                .addBox(-5.45f, .65f, 1.3f, 1.6f, .65f, 1.6f)
                .addBox(3.85f, .65f, 1.3f, 1.6f, .65f, 1.6f), PartPose.ZERO);
    }

    private static void mixer(PartDefinition torso) {
        var role = role(torso, "mixer");
        role.addOrReplaceChild("paint", metal().addBox(3.6f, -5.7f, 2.1f, 3f, 4.8f, 3f), PartPose.ZERO);
        var brass = role.addOrReplaceChild("brass", metal()
                .addBox(3.35f, -5.9f, 1.85f, 3.5f, .65f, 3.5f)
                .addBox(3.35f, -1.45f, 1.85f, 3.5f, .65f, 3.5f)
                .addBox(4.7f, -7.5f, 3.2f, .8f, 2f, .8f), PartPose.ZERO);
        brass.addOrReplaceChild("spindle", metal()
                .addBox(-.35f, -1.6f, -.35f, .7f, 3.5f, .7f)
                .addBox(-1.8f, -.8f, -.3f, 3.6f, .55f, .6f)
                .addBox(-.3f, -.8f, -1.8f, .6f, .55f, 3.6f), PartPose.offset(5.1f, -7.3f, 3.6f));
    }

    private static void assembly(PartDefinition torso) {
        var role = role(torso, "assembly");
        role.addOrReplaceChild("paint", metal().addBox(-5f, -6f, 2.7f, 2f, 4.2f, 1.5f), PartPose.ZERO);
        role.addOrReplaceChild("brass", metal()
                .addBox(-4.6f, -8.6f, 3f, .6f, 6.5f, .6f)
                .addBox(-3.8f, -7.5f, 3f, .45f, 5.4f, .45f)
                .addBox(-5.5f, -8.9f, 2.8f, 2.4f, .5f, 1f)
                .addBox(3.55f, -4.5f, -2.4f, .7f, 3f, .7f), PartPose.ZERO);
    }

    private static void artisan(PartDefinition torso) {
        var role = role(torso, "artisan");
        role.addOrReplaceChild("paint", metal()
                .addBox(-4.8f, -4.9f, 3.6f, 9.6f, 1.25f, 1.25f)
                .addBox(-5.2f, -2.4f, 2.5f, 1.8f, 2.5f, 2f), PartPose.ZERO);
        var brass = role.addOrReplaceChild("brass", metal()
                .addBox(-4.3f, -7.8f, 3.9f, .6f, 4.2f, .6f)
                .addBox(-2.95f, -8.5f, 3.9f, .6f, 4.9f, .6f)
                .addBox(3.5f, -7.2f, 3.9f, .6f, 3.6f, .6f)
                .addBox(-4.8f, -8.2f, 3.5f, 1.6f, .5f, 1.4f)
                .addBox(-3.4f, -8.7f, 3.5f, 1.5f, .5f, 1.4f), PartPose.ZERO);
        gear(brass, "dial", 1.6f, .6f, PartPose.offset(-4.4f, -1f, 3.9f));
    }

    private static void gardener(PartDefinition torso) {
        var role = role(torso, "gardener");
        role.addOrReplaceChild("paint", metal()
                .addBox(-6.1f, -5.6f, 2.2f, 2.7f, 5.3f, 3f)
                .addBox(3.55f, -3.3f, 2.3f, 2.7f, 2.8f, 2.9f), PartPose.ZERO);
        role.addOrReplaceChild("brass", metal()
                .addBox(-6.25f, -5.8f, 2.05f, 3f, .6f, 3.3f)
                .addBox(-6.25f, -.8f, 2.05f, 3f, .6f, 3.3f)
                .addBox(-5.1f, -6.5f, 3.2f, .8f, .8f, .8f)
                .addBox(-6.7f, -4.8f, 3.35f, .65f, 4.4f, .65f)
                .addBox(-6.7f, -.8f, 1.5f, .65f, .65f, 2.5f)
                .addBox(3.35f, -3.65f, 2.1f, 3.1f, .55f, 3.3f)
                .addBox(4.6f, -6.6f, 3.25f, .55f, 3.5f, .55f)
                .addBox(3.8f, -7.1f, 3.25f, 2.2f, .55f, .55f), PartPose.ZERO);
    }
}
