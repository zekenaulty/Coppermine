package dev.mycraft.copperline.client;

import net.minecraft.client.model.geom.builders.PartDefinition;
import static dev.mycraft.copperline.client.BenchhandFrame.*;

/** Tool cassettes attach to the same shoulder rail, back carrier, optic or wrist on every frame. */
final class BenchhandFittings {
    private BenchhandFittings() {}

    static void build(PartDefinition torso) {
        var head = torso.getChild("neck").getChild("head");
        var wrist = torso.getChild("shoulder_r").getChild("upper").getChild("fore").getChild("wrist");
        assembly(torso, head);
        mixer(torso, wrist);
        press(torso, wrist);
        artisan(torso);
        gardener(torso);
    }

    private static void assembly(PartDefinition torso, PartDefinition head) {
        // A hinged inspection loupe hangs from the left optic rather than hovering in front of it.
        var loupe = joint(head.getChild("optics_l"),"role_assembly",0,0,-1.36f);
        fixed(loupe,"brass",alloy()
                .addBox(-1.03f,-1.04f,-.25f,2.06f,.23f,.28f)
                .addBox(-1.03f,.81f,-.25f,2.06f,.23f,.28f)
                .addBox(-1.04f,-.81f,-.25f,.23f,1.62f,.28f)
                .addBox(.81f,-.81f,-.25f,.23f,1.62f,.28f)
                .addBox(1.02f,-.16f,-.12f,.41f,.32f,1.45f));
        var toolRack=part(torso,"role_assembly",steel()
                .addBox(-2.74f,-3.40f,1.46f,1.27f,2.38f,1.13f),0,0,0);
        fixed(toolRack,"paint",alloy().addBox(-2.86f,-1.69f,1.41f,1.5f,.54f,1.28f));
        fixed(toolRack,"brass",alloy().addBox(-2.50f,-5.37f,1.74f,.32f,2.95f,.38f)
                .addBox(-2.75f,-5.54f,1.68f,.81f,.29f,.52f)
                .addBox(-1.91f,-4.65f,1.79f,.26f,2.16f,.30f));
    }

    private static void mixer(PartDefinition torso, PartDefinition wrist) {
        var mixer=joint(torso,"role_mixer",2.47f,-3.08f,1.63f);
        fixed(mixer,"paint",alloy().addBox(-.89f,-.98f,-.69f,1.78f,3.20f,1.54f));
        fixed(mixer,"brass",alloy().addBox(-.95f,-1.16f,-.73f,1.90f,.34f,1.63f)
                .addBox(-.95f,1.90f,-.73f,1.90f,.34f,1.63f)
                .addBox(-.51f,-1.68f,-.09f,1.02f,.52f,.7f)
                .addBox(.62f,-1.48f,.30f,.32f,2.98f,.34f));
        var cuff=part(wrist,"role_mixer",steel().addBox(-.88f,-.47f,-.60f,1.76f,.67f,1.20f),0,0,0);
        var spindle=joint(cuff,"spindle",0,.58f,0);
        var whisk=fixed(spindle,"brass",alloy().addBox(-.19f,0,-.19f,.38f,2.07f,.38f)
                .addBox(-.34f,1.90f,-.34f,.68f,.35f,.68f));
        for(int i=0;i<3;i++){
            var loop=tilted(whisk,"wire_"+i,alloy().addBox(-.12f,3.48f,-.22f,.24f,.30f,.44f),0,0,0,0,2*PI*i/3,0);
            tilted(loop,"spread",alloy().addBox(-.10f,0,-.12f,.20f,1.12f,.24f),0,2,0,0,0,-.54f);
            tilted(loop,"return",alloy().addBox(-.10f,0,-.12f,.20f,.99f,.24f),.55f,2.91f,0,0,0,.59f);
        }
    }

    private static void press(PartDefinition torso, PartDefinition wrist) {
        var press=joint(torso,"role_press",0,0,0);
        // A narrow inverted U carries the flywheel and counterweight behind the left shoulder.
        fixed(press,"paint",alloy().addBox(-3.02f,-4.62f,1.47f,5.9f,.60f,1.24f)
                .addBox(1.89f,-4.02f,1.47f,.90f,2.96f,1.24f));
        var assembly=fixed(press,"brass",alloy().addBox(2.06f,-1.05f,1.71f,.52f,1.15f,.69f));
        gear(assembly,"flywheel",-2.78f,-3.26f,2.41f,1.36f,10,.47f,0);
        var cuff=part(wrist,"role_press",steel().addBox(-.91f,-.48f,-.67f,1.82f,1.06f,1.34f),0,0,0);
        fixed(cuff,"paint",alloy().addBox(-1.02f,-.43f,-.75f,2.04f,.36f,1.50f));
        // The C-frame closes the ram's force path. Stock sits on the lower die even with a table above or below.
        fixed(cuff,"yoke",steel().addBox(.89f,-.39f,-.55f,.48f,4.12f,1.10f)
                .addBox(-.88f,3.47f,-.56f,1.93f,.38f,1.12f));
        fixed(cuff,"anvil",enamel().addBox(-1.02f,3.24f,-.73f,2.04f,.28f,1.46f));
        joint(cuff,"stock",0,3.12f,0);
        var ram=joint(cuff,"ram",0,.30f,0);
        fixed(ram,"brass",alloy().addBox(-.36f,0,-.36f,.72f,1.58f,.72f));
        fixed(ram,"die",steel().addBox(-1.12f,1.45f,-.80f,2.24f,.64f,1.60f)
                .texOffs(32,0).addBox(-.89f,2.09f,-.62f,1.78f,.23f,1.24f));
    }

    private static void artisan(PartDefinition torso) {
        // Measuring wheel, slide and twin caliper jaws mark a precision worker in silhouette.
        var rack=part(torso,"role_artisan",steel()
                .addBox(-2.68f,-4.48f,1.41f,.62f,4.21f,.71f)
                .addBox(-2.68f,-.72f,1.46f,2.10f,.42f,.67f),0,0,0);
        fixed(rack,"paint",alloy().addBox(-2.99f,-3.12f,1.30f,1.29f,1.02f,1.03f));
        var gauge=fixed(rack,"brass",alloy().addBox(-2.65f,-5.78f,1.55f,.35f,2.24f,.49f)
                .addBox(-2.34f,-5.78f,1.55f,1.12f,.34f,.49f)
                .addBox(-2.34f,-4.75f,1.55f,.98f,.30f,.49f));
        var dial=part(gauge,"dial",disc(alloy(),.88f,-.18f,.35f),-2.26f,-1.52f,2.32f);
        fixed(dial,"indicator",alloy().texOffs(32,48).addBox(-.10f,-.72f,.19f,.2f,.72f,.16f));
    }

    private static void gardener(PartDefinition torso) {
        var gardener=part(torso,"role_gardener",steel()
                .addBox(-3.06f,-3.49f,1.37f,1.86f,3.31f,1.71f)
                .addBox(1.84f,-1.68f,1.43f,1.32f,1.35f,1.09f),0,0,0);
        fixed(gardener,"paint",alloy().addBox(-3.18f,-3.56f,1.31f,2.10f,.45f,1.81f)
                .addBox(-3.18f,-.54f,1.31f,2.10f,.42f,1.81f)
                .addBox(1.70f,-1.83f,1.37f,1.6f,.36f,1.25f));
        var kit=fixed(gardener,"brass",alloy().addBox(-2.49f,-4.18f,1.89f,.74f,.64f,.65f)
                .addBox(-3.58f,-2.82f,1.92f,.25f,2.68f,.30f)
                .addBox(-3.58f,-.27f,1.89f,.62f,.33f,.36f));
        // The gardener carries a folding cultivator; its tines rise above the seed cup.
        part(kit,"fork",alloy().addBox(-.13f,-2.16f,-.13f,.26f,2.17f,.26f)
                .addBox(-.76f,-2.33f,-.16f,1.52f,.28f,.32f)
                .addBox(-.76f,-3.05f,-.14f,.21f,.73f,.28f)
                .addBox(-.11f,-3.05f,-.14f,.22f,.73f,.28f)
                .addBox(.55f,-3.05f,-.14f,.21f,.73f,.28f),2.46f,-1.57f,1.97f);
    }
}
