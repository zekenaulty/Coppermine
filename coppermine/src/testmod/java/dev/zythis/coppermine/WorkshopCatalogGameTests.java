package dev.zythis.coppermine;

import dev.zythis.coppermine.WorkshopBuilderGameTests.Site;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Every drawing, from bare ground and over the tier below, with nothing placed by hand. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopCatalogGameTests {
    @GameTestGenerator
    public static List<TestFunction> builderCatalog() {
        var tests = new ArrayList<TestFunction>();
        for (var family : VillageBlueprint.values()) {
            if (family == VillageBlueprint.SAWMILL || !family.workshop()) continue;
            for (var route : family == VillageBlueprint.MILL_HOUSE ? List.of("ore", "crusher") : List.of(WorkshopPlan.specialty(family)))
                for (int stage = 1; stage <= 5; stage++) {
                    if (route.equals("crusher") && stage < 4) continue;
                    for (boolean mobile : new boolean[]{false, true}) {
                        tests.add(test(family, route, stage, mobile, false));
                        if (stage > 1) tests.add(test(family, route, stage, mobile, true));
                    }
                }
        }
        return tests;
    }

    private static TestFunction test(VillageBlueprint family, String route, int stage, boolean mobile, boolean upgrade) {
        String name = "builder_" + (upgrade ? "upgrades_" : "builds_") + family.name().toLowerCase(java.util.Locale.ROOT)
            + "_" + stage + "_" + route + (mobile ? "_mobile" : "_station");
        return new TestFunction("workshop_catalog", name, "coppermine:works_lot", mobile ? 24000 : 6000, 0, true,
            h -> run(h, family, route, stage, mobile, upgrade));
    }

    private static void run(GameTestHelper h, VillageBlueprint family, String route, int stage, boolean mobile, boolean upgrade) {
        var facing = mobile ? Direction.NORTH : Direction.SOUTH;
        var s = new Site(h, (upgrade ? "U" : "F") + family.ordinal() + route + stage + (mobile ? "M" : "S"), family, route, stage, facing, mobile);
        if (upgrade) s.standing(); else s.anchor();
        h.startSequence().thenIdle(upgrade ? 40 : 1).thenExecute(() -> {
            if (upgrade) s.upgrade();
            s.stock();
            s.assign();
        }).thenWaitUntil(s::built).thenExecute(() -> {
            s.paid((upgrade ? "upgrade " : "fresh ") + facing + (mobile ? " mobile" : " station"));
            s.level.removePlayerImmediately(s.player, Entity.RemovalReason.DISCARDED);
            h.succeed();
        });
    }
}
