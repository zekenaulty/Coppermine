package dev.mycraft.copperline.client;

import dev.mycraft.copperline.VillageSchematics;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class VillagePonder implements PonderPlugin {
    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PonderIndex.addPlugin(new VillagePonder()));
    }

    @Override public String getModId() { return "mycraft"; }

    @Override public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        for (var plan : VillageSchematics.plans())
            helper.addStoryBoard(ResourceLocation.fromNamespaceAndPath("mycraft", "survey_compass"), plan.template(),
                (scene, util) -> explain(scene, util, plan));
        for (var id : java.util.List.of("ore_mill", "ore_crusher", "wash_mill", "wash_crusher")) {
            var plan = VillageSchematics.get(id);
            var item = id.startsWith("wash") ? "hydraulic_washing_chamber" : "milling_column";
            helper.addStoryBoard(ResourceLocation.fromNamespaceAndPath("mycraft", item), plan.template(),
                (scene, util) -> explain(scene, util, plan));
        }
    }

    private static void explain(SceneBuilder scene, SceneBuildingUtil util, VillageSchematics.Plan plan) {
        String title = plan.title();
        var size = plan.size();
        scene.title(plan.id(), title);
        scene.configureBasePlate(0, 0, size.getX());
        scene.scaleSceneView(size.getY() > 10 ? .65f : .85f);
        scene.showBasePlate();
        scene.idle(15);
        int y = 1;
        while (y < size.getY()) {
            int top = Math.min(size.getY() - 1, y + 2);
            scene.world().showSection(util.select().fromTo(0, y, 0, size.getX() - 1, top, size.getZ() - 1), Direction.DOWN);
            scene.idle(12);
            y = top + 1;
        }
        for (var proof : plan.proof()) {
            var at = proof.offset();
            String text = switch (proof.stage()) {
                case "quarry" -> "The powered Cobble Crucible feeds this line.";
                case "milling" -> "The column mills cobble through successive stages. The crushing line stops here at gravel.";
                case "crushing" -> "The paired rolls separate mixed metal fines from gravel.";
                case "washing" -> "The filtered chute sends fines to the powered, water-filled washer.";
                case "smelting" -> "The fuel barrel feeds this kiln. Finished metal is retained in the barrel below.";
                case "workshop" -> "Assign a recipe and supply the powered golem's Project Table or refinery.";
                case "garden" -> "Plant and supply the pots so the Gardener can retain a harvest at its station.";
                default -> "Supply and power this workstation and complete a real production run.";
            };
            scene.overlay().showText(65).text(text).pointAt(Vec3.atCenterOf(at));
            scene.idle(72);
        }
        if (plan.dropoff() != null) {
            scene.overlay().showText(70).text("This barrel receives real cargo carried by a dispatched mobile golem.")
                .pointAt(Vec3.atCenterOf(plan.dropoff()));
            scene.idle(75);
        }
        scene.markAsFinished();
    }
}
