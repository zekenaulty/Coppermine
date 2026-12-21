package dev.zythis.coppermine.client;

import dev.zythis.coppermine.VillageSchematics;
import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.scene.SceneBuilder;
import net.createmod.ponder.api.scene.SceneBuildingUtil;
import net.createmod.ponder.api.scene.Selection;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class VillagePonder implements PonderPlugin {
    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> PonderIndex.addPlugin(new VillagePonder()));
    }

    @Override public String getModId() { return "coppermine"; }

    @Override public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
        for (var plan : VillageSchematics.plans())
            helper.addStoryBoard(ResourceLocation.fromNamespaceAndPath("coppermine", "survey_compass"), plan.template(),
                (scene, util) -> explain(scene, util, plan));
        for (var id : java.util.List.of("ore_mill", "ore_crusher", "wash_mill", "wash_crusher")) {
            var plan = VillageSchematics.get(id);
            var item = id.startsWith("wash") ? "hydraulic_washing_chamber" : "milling_column";
            helper.addStoryBoard(ResourceLocation.fromNamespaceAndPath("coppermine", item), plan.template(),
                (scene, util) -> explain(scene, util, plan));
        }
        // A works building is also its specialist's job site lesson.
        for (var entry : java.util.Map.of("sawbench", "lumber_mill", "dressers_buddle", "dressing_works").entrySet()) {
            var plan = VillageSchematics.get(entry.getValue());
            helper.addStoryBoard(ResourceLocation.fromNamespaceAndPath("coppermine", entry.getKey()), plan.template(),
                (scene, util) -> explain(scene, util, plan));
        }
    }

    private static void explain(SceneBuilder scene, SceneBuildingUtil util, VillageSchematics.Plan plan) {
        String title = plan.title();
        var size = plan.size();
        scene.title(plan.id(), title);
        scene.configureBasePlate(0, 0, Math.max(size.getX(), size.getZ()));
        boolean works = plan.district().equals("works");
        scene.scaleSceneView(works ? .5f : size.getY() > 10 ? .65f : .85f);
        scene.showBasePlate();
        scene.idle(15);
        int y = 1;
        while (y < size.getY()) {
            int top = Math.min(size.getY() - 1, y + 2);
            scene.world().showSection(util.select().fromTo(0, y, 0, size.getX() - 1, top, size.getZ() - 1), Direction.DOWN);
            scene.idle(12);
            y = top + 1;
        }
        // Show the finished architecture first, then expose the real processing
        // line. The new walls must not conceal the blocks the lesson points to.
        scene.idle(30);
        Selection shell = null;
        int roofBase = plan.district().equals("dungeon") ? 3 : size.getY() - 5;
        for (var cell : plan.cells()) {
            var at = cell.offset();
            String block = cell.block().getPath();
            if (at.getY() == 0 || !cell.block().getNamespace().equals("minecraft")
                    || block.equals("air") || block.equals("hopper") || block.equals("barrel")) continue;
            // A works building lifts its roof, upper walls and front, so its whole line shows.
            if (works ? at.getY() >= 5 || at.getX() == 0 || at.getX() == size.getX() - 1 || at.getZ() <= 3
                        || at.getZ() == size.getZ() - 1
                    : at.getY() >= roofBase || at.getX() == 0 || at.getX() == size.getX() - 1
                    || at.getZ() == 1 || at.getZ() == size.getZ() - 2) {
                var part = util.select().position(at);
                shell = shell == null ? part : shell.add(part);
            }
        }
        if (shell != null) scene.world().hideSection(shell, Direction.UP);
        scene.idle(20);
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
                case "sawing" -> "The barker shaves the pot's logs. Its conduit shelves 32 and sends the rest to this plank saw.";
                case "grinding" -> "Three millstones grind generated cobblestone to sand, gravel and then iron fines.";
                case "sluicing" -> "The fan blows through the water onto this depot. The conduit takes only washed grain off it.";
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
        scene.idle(25);
        if (shell != null) scene.world().showSection(shell, Direction.DOWN);
        scene.idle(20);
        scene.markAsFinished();
    }
}
