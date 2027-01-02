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
        tests.add(ornate(false));
        tests.add(ornate(true));
        for (var family : VillageBlueprint.values()) if (family.workshop() && family != VillageBlueprint.SAWMILL) tests.add(delivery(family));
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

    /** One paid batch through a tier III shop the Builder made, then another after its blocks reload. */
    private static TestFunction delivery(VillageBlueprint family) {
        return new TestFunction("workshop_delivery", "builder_delivers_" + family.name().toLowerCase(java.util.Locale.ROOT),
            "coppermine:works_lot", 6000, 0, true, h -> {
                var s = new Site(h, "D" + family.ordinal(), family, WorkshopPlan.specialty(family), 3, Direction.SOUTH, false);
                boolean mill = family == VillageBlueprint.MILL_HOUSE;
                var supply = switch (family) {
                    case MILL_HOUSE -> s.lot.local(-1, 1, 2);
                    case PRESS_HOUSE -> s.lot.local(2, 1, 2);
                    default -> s.lot.local(1, 1, 4);
                };
                var goods = mill ? s.lot.local(3, 1, 2) : family == VillageBlueprint.PRESS_HOUSE ? supply : s.lot.local(1, 1, 0);
                var batch = switch (family) {
                    case MILL_HOUSE -> List.of(new ItemStack(Items.WHEAT));
                    case PRESS_HOUSE -> List.of(new ItemStack(Items.COPPER_INGOT));
                    case MIX_HOUSE -> List.of(new ItemStack(Items.SAND), new ItemStack(Items.GRAVEL), new ItemStack(Items.CLAY_BALL));
                    case WASH_HOUSE -> List.of(new ItemStack(AdvancedWorksGameTests.item("coppermine:iron_fines_pile")));
                    default -> List.of(new ItemStack(Items.SAND));
                };
                var product = switch (family) {
                    case MILL_HOUSE -> com.simibubi.create.AllItems.WHEAT_FLOUR.get();
                    case PRESS_HOUSE -> com.simibubi.create.AllItems.COPPER_SHEET.get();
                    case MIX_HOUSE -> Items.DIRT;
                    case WASH_HOUSE -> AdvancedWorksGameTests.item("coppermine:washed_iron_grain_pile");
                    default -> Items.GLASS;
                };
                int yield = switch (family) { case MIX_HOUSE, WASH_HOUSE -> 2; default -> 1; };
                Runnable feed = () -> {
                    for (int i = 0; i < batch.size(); i++) ((Container) s.level.getBlockEntity(supply)).setItem(20 + i, batch.get(i).copy());
                };
                int[] first = {0};
                java.util.function.IntSupplier held = () -> ((Container) s.level.getBlockEntity(goods)).countItem(product);
                s.anchor();
                s.stock();
                s.assign();
                h.startSequence().thenWaitUntil(s::built).thenExecute(() -> {
                    s.paid("delivery " + s.lot.forward() + " station");
                    s.commission();
                }).thenWaitUntil(s::running).thenExecute(() -> {
                    s.register();
                    if (mill || family == VillageBlueprint.BLAST_HOUSE) {
                        // The player's product filter on the outlet funnel.
                        var outlet = (PrecisionExtractorEntity) s.level.getBlockEntity(mill ? s.lot.local(2, 1, 2) : s.lot.local(1, 1, 1));
                        outlet.policy.ghosts[0] = new ItemStack(product);
                        outlet.changed();
                    }
                    if (family == VillageBlueprint.WASH_HOUSE && !WorkshopService.inspect(s.player, s.id).job.key().equals("mixed_piles")) s.job("mixed_piles");
                    feed.run();
                }).thenWaitUntil(() -> h.assertTrue(held.getAsInt() >= yield, "first batch delivered " + held.getAsInt()))
                .thenIdle(60).thenExecute(() -> {
                    first[0] = held.getAsInt();
                    h.assertTrue(mill ? first[0] <= 3 : first[0] == yield, "wrong first batch " + first[0]);
                    s.reload();
                    feed.run();
                }).thenWaitUntil(() -> h.assertTrue(held.getAsInt() >= first[0] + yield, "after reload delivered " + held.getAsInt()))
                .thenIdle(60).thenExecute(() -> {
                    h.assertTrue(mill ? held.getAsInt() <= first[0] + 3 : held.getAsInt() == first[0] + yield, "wrong second batch " + held.getAsInt());
                    com.mojang.logging.LogUtils.getLogger().info("WORKSHOP_DELIVERY {} tier 3 first {} total {} {}", family, first[0], held.getAsInt(), product);
                    s.level.removePlayerImmediately(s.player, Entity.RemovalReason.DISCARDED);
                    h.succeed();
                });
            });
    }

    /** Double slabs, clustered candles, a door and a waterlogged post each cost what the printed bill says. */
    private static TestFunction ornate(boolean mobile) {
        return new TestFunction("workshop_private", "builder_pays_for_stacked_decorations" + (mobile ? "_mobile" : "_station"),
            "coppermine:works_lot", mobile ? 24000 : 6000, 0, true, h -> {
                var facing = mobile ? Direction.NORTH : Direction.SOUTH;
                var s = new Site(h, "Ornate" + (mobile ? "M" : "S"), VillageBlueprint.MILL_HOUSE, "automatic", 3, facing, mobile);
                s.ornate = true;
                s.original();
                // Refuse each of these once. The stock holds no spares, so an unreturned item would stop the build.
                var refused = new java.util.HashSet<net.minecraft.world.level.block.state.BlockState>();
                Runnable[] releaseVeto = new Runnable[1];
                java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent> deny = e -> {
                    var state = e.getPlacedBlock();
                    if (e.getEntity() == s.player && (state.is(net.minecraft.world.level.block.Blocks.SMOOTH_STONE_SLAB)
                        || state.is(net.minecraft.world.level.block.Blocks.CANDLE) || state.is(net.minecraft.world.level.block.Blocks.OAK_DOOR)
                        || state.is(net.minecraft.world.level.block.Blocks.OAK_FENCE) && !state.getFluidState().isEmpty())
                        && refused.add(state)) e.setCanceled(true);
                };
                h.startSequence().thenWaitUntil(s::originalRuns).thenExecute(() -> {
                    s.copy();
                    s.priceOrnaments();
                    // One slab short. It must ask, never make two slabs from one.
                    s.bill.put(Items.SMOOTH_STONE_SLAB, 1);
                    s.stock();
                    net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, deny);
                    releaseVeto[0] = TestResources.listener(deny);
                    s.assign();
                }).thenWaitUntil(() -> h.assertTrue(s.worker.status().contains("1 more Smooth Stone Slab"), s.info()))
                .thenIdle(40).thenExecute(() -> {
                    h.assertTrue(s.count(Items.SMOOTH_STONE_SLAB) == 1, "spent a lone slab");
                    s.put(Items.SMOOTH_STONE_SLAB, 1);
                }).thenWaitUntil(s::built).thenExecute(() -> {
                    releaseVeto[0].run();
                    h.assertTrue(refused.size() == 4, "refused " + refused);
                    s.bill.put(Items.SMOOTH_STONE_SLAB, 2);
                    s.paid("private ornaments " + facing + (mobile ? " mobile" : " station"));
                    s.level.removePlayerImmediately(s.player, Entity.RemovalReason.DISCARDED);
                    h.succeed();
                });
            });
    }
}
