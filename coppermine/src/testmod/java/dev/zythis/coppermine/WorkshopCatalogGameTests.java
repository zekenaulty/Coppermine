package dev.zythis.coppermine;

import dev.zythis.coppermine.WorkshopBuilderGameTests.Site;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
        for (boolean mobile : new boolean[]{false, true}) {
            // Older Milling Houses keep their raised stone through every upgrade.
            for (int stage = 2; stage <= 5; stage++) for (var route : stage < 4 ? List.of("ore") : List.of("ore", "crusher"))
                tests.add(raised(route, stage, mobile));
            tests.add(crushing(mobile));
        }
        // A private design printed a quarter turn from the shop it was drawn from.
        for (var family : VillageBlueprint.values()) if (family.workshop()) {
            tests.add(personal(family, WorkshopPlan.specialty(family), 1, false));
            tests.add(personal(family, WorkshopPlan.specialty(family), 5, family.ordinal() % 2 == 0));
        }
        tests.add(personal(VillageBlueprint.MILL_HOUSE, "crusher", 5, true));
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
        finish(s, (upgrade ? "upgrade " : "fresh ") + facing + (mobile ? " mobile" : " station"), upgrade);
    }

    private static void finish(Site s, String label, boolean upgrade) {
        var h = s.h;
        if (upgrade) s.standing(); else s.anchor();
        h.startSequence().thenIdle(upgrade ? 40 : 1).thenExecute(() -> {
            if (upgrade) s.upgrade();
            s.stock();
            s.assign();
        }).thenWaitUntil(s::built).thenExecute(() -> {
            s.paid(label);
            if (s.plan == null) return;
            s.commission();
            s.prepare(s.lot, s.cells(s.stage));
        }).thenWaitUntil(() -> { if (s.plan != null) s.running(); }).thenExecute(() -> {
            if (s.plan == null) h.assertTrue(s.record().getInt("Stage") == 1, "starter did not register");
            else s.register();
            s.level.removePlayerImmediately(s.player, Entity.RemovalReason.DISCARDED);
            h.succeed();
        });
    }

    private static TestFunction raised(String route, int stage, boolean mobile) {
        return new TestFunction("workshop_catalog", "builder_upgrades_raised_mill_" + stage + "_" + route + (mobile ? "_mobile" : "_station"),
            "coppermine:works_lot", mobile ? 24000 : 6000, 0, true, h -> {
                var facing = mobile ? Direction.NORTH : Direction.SOUTH;
                finish(new Site(h, "R" + route + stage + (mobile ? "M" : "S"), VillageBlueprint.MILL_HOUSE, route, stage, facing, mobile, false),
                    "raised upgrade " + facing + (mobile ? " mobile" : " station"), true);
            });
    }

    private static TestFunction personal(VillageBlueprint family, String route, int stage, boolean mobile) {
        String name = "builder_copies_private_" + family.name().toLowerCase(java.util.Locale.ROOT) + "_" + stage + "_" + route;
        return new TestFunction("workshop_private", name, "coppermine:works_lot", mobile ? 24000 : 6000, 0, true, h -> {
            var facing = mobile ? Direction.NORTH : Direction.SOUTH;
            var s = new Site(h, "P" + family.ordinal() + route + stage, family, route, stage, facing, mobile);
            s.original();
            h.startSequence().thenWaitUntil(s::originalRuns).thenExecute(() -> {
                s.copy();
                s.stock();
                s.assign();
            }).thenWaitUntil(s::built).thenExecute(() -> {
                s.paid("private " + facing + (mobile ? " mobile" : " station"));
                if (s.plan == null) return;
                s.commission();
                s.prepare(s.lot, s.cells(s.stage));
            }).thenWaitUntil(() -> { if (s.plan != null) s.running(); }).thenExecute(() -> {
                if (s.plan == null) {
                    Blueprints.refresh(s.player, s.plot);
                    h.assertTrue(s.record().getInt("Stage") == 1, "starter did not register");
                } else s.register();
                s.level.removePlayerImmediately(s.player, Entity.RemovalReason.DISCARDED);
                h.succeed();
            });
        });
    }

    /** The water-wheel Crushing House has one tier. Run gravel through the finished wheels. */
    private static TestFunction crushing(boolean mobile) {
        return new TestFunction("workshop_catalog", "builder_builds_crushing_house" + (mobile ? "_mobile" : "_station"),
            "coppermine:works_lot", mobile ? 24000 : 6000, 0, true, h -> {
                var facing = mobile ? Direction.NORTH : Direction.SOUTH;
                var s = new Site(h, "Wheel" + (mobile ? "M" : "S"), VillageBlueprint.WHEEL_HOUSE, "water", 1, facing, mobile);
                s.anchor();
                s.stock();
                s.assign();
                h.startSequence().thenWaitUntil(s::built).thenExecute(() -> {
                    s.paid("fresh " + facing + (mobile ? " mobile" : " station"));
                    Blueprints.refresh(s.player, s.plot);
                    h.assertTrue(s.record().getString("Family").equals("WHEEL_HOUSE"), "not registered");
                    ((Container) s.level.getBlockEntity(s.lot.local(2, 4, 2))).setItem(0, new ItemStack(Items.GRAVEL));
                }).thenWaitUntil(() -> {
                    var barrel = (Container) s.level.getBlockEntity(s.lot.local(2, 1, 2));
                    for (var product : List.of("iron_fines", "copper_fines", "zinc_fines", "clay_dust"))
                        h.assertTrue(barrel.countItem(AdvancedWorksGameTests.item("coppermine:" + product)) == 1, "waiting for " + product);
                }).thenExecute(() -> {
                    s.level.removePlayerImmediately(s.player, Entity.RemovalReason.DISCARDED);
                    h.succeed();
                });
            });
    }
}
