package dev.zythis.coppermine;

import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PlanUnlockGameTests {
    private static ServerPlayer learner(GameTestHelper h) {
        var player = IntegratedKilnGameTests.actor(h, h.absolutePos(new BlockPos(3, 2, 3)));
        PlanUnlocks.baseline(player);
        return player;
    }

    private static Set<String> take(ServerPlayer player) {
        return PlanUnlocks.take(player).stream().map(item -> BuiltInRegistries.ITEM.getKey(item).getPath())
                .collect(Collectors.toSet());
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aGaugeReadingShowsOneGearboxRangeAndNeverRepeatsOnRecheck(GameTestHelper h) {
        var player = learner(h);
        Copperline.record(player, GearTrain.LESSON);
        var plans = PlanUnlocks.take(player);
        h.assertTrue(plans.size() == 6 && CompoundGearboxContent.TIERS.stream().allMatch(t -> plans.contains(t.get().asItem())),
                "gearbox alternatives were counted separately or a tier went missing");
        h.assertTrue(PlanUnlocks.notice(plans).getString().equals("New Project Table plans · Compound Gearbox (2×–64×)"),
                "the gearbox lesson should give one short destination and range");
        Copperline.record(player, GearTrain.LESSON);
        Copperline.record(player, Copperline.PRESS);
        IntegrationPlan.Mastery.earned(player);
        h.assertTrue(take(player).isEmpty(), "an already learned plan was announced twice");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void depotLessonsCoalesceAndOtherPlansWaitForTheFinalRequirement(GameTestHelper h) {
        var player = learner(h);
        var other = learner(h);
        Copperline.record(player, FanCommission.WET);
        Copperline.record(player, FanCommission.HOT);
        h.assertTrue(take(other).isEmpty(), "personal lessons leaked to another visitor");
        h.assertTrue(take(player).equals(Set.of("advanced_refinery", "hydraulic_washing_chamber")),
                "the two service marks must share one notice and the exchanger must wait for the kiln");
        h.assertTrue(take(player).isEmpty(), "a second notice was queued for the same action");
        Copperline.record(player, Copperline.KILN);
        h.assertTrue(take(player).equals(Set.of("electric_kiln_heater", "gardener_golem", "industrial_foundry", "integrated_kiln",
                        "kiln_liner", "lava_well", "thermal_exchanger")),
                "the kiln must announce exactly the newly usable plans, including both heaters");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void oldReceiptsAreSilentOnLoginAndLongListsStayInTheBook(GameTestHelper h) {
        var player = learner(h);
        Copperline.record(player, "hydraulics/made_compound_gearbox");
        Copperline.data(player).remove("FabricationKnowledge");
        PlanUnlocks.baseline(player);
        h.assertTrue(IntegrationPlan.Mastery.GEAR_TRAIN.in(IntegrationPlan.Mastery.earned(player)) && take(player).isEmpty(),
                "recovering old plans on login should preserve them without presenting a new lesson");
        Copperline.record(player, GearTrain.LESSON);
        h.assertTrue(take(player).isEmpty(), "confirming a previous maker's lesson replayed the notice");
        Copperline.record(player, SolarThermalContent.SOLAR_KINDLED);
        var plans = PlanUnlocks.take(player);
        h.assertTrue(plans.size() > 4 && PlanUnlocks.notice(plans).getString().endsWith("+ " + (plans.size() - 4) + " more · see quest book"),
                "a long list needs an accurate overflow count and a way to read it again");
        h.succeed();
    }
}
