package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static net.minecraft.world.item.Items.*;

import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** One assignment. No fixture calls into production, placement, or the workshop's transfer loop. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BuilderManufacturingGameTests {
    private static final String BATCH = "builder_manufacturing";

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void stationTableBuildsFromResources(GameTestHelper h) {
        build(h, false, false, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void stationRefineryBuildsFromResources(GameTestHelper h) {
        build(h, false, false, true);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileTableBuildsFromResources(GameTestHelper h) {
        build(h, false, true, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileRefineryBuildsFromResources(GameTestHelper h) {
        build(h, false, true, true);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void stationTableUpgradesFromResources(GameTestHelper h) {
        build(h, true, false, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void stationRefineryUpgradesFromResources(GameTestHelper h) {
        build(h, true, false, true);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileTableUpgradesFromResources(GameTestHelper h) {
        build(h, true, true, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileRefineryUpgradesFromResources(GameTestHelper h) {
        build(h, true, true, true);
    }

    private static void build(GameTestHelper h, boolean upgrade, boolean mobile, boolean refinery) {
        String label = (upgrade ? "Up" : "New") + (mobile ? "Mobile" : "Fixed") + (refinery ? "Ref" : "Tab");
        var s = new WorkshopBuilderGameTests.Site(h, label, VillageBlueprint.SAWMILL, "timber", 5,
            mobile ? Direction.NORTH : Direction.SOUTH, mobile, false,
            new BlockPos(11, 1, mobile ? 16 : 8), new BlockPos(18, 2, 10), refinery);
        var drawer = s.drawer;
        if (upgrade) s.standing();
        var shaft = item("create:shaft");
        var cog = item("create:cogwheel");
        h.startSequence().thenIdle(40).thenExecute(() -> {
            if (upgrade) s.upgrade();
            else s.anchor();
            h.assertTrue(s.owed == (upgrade ? 11 : 177) && s.already == (upgrade ? 166 : 0), "survey " + s.owed);
            var raw = new LinkedHashMap<>(s.bill);
            if (upgrade) {
                h.assertTrue(raw.remove(DARK_OAK_PLANKS) == 5, "upgrade planks");
                raw.put(DARK_OAK_LOG, 2);
                if (refinery) {
                    h.assertTrue(raw.remove(GLASS) == 1, "upgrade glass");
                    raw.put(SAND, 12);
                }
            } else {
                h.assertTrue(raw.remove(shaft) == 2 && raw.remove(cog) == 2, "shaft and cog deficits");
                raw.put(item("create:andesite_alloy"), 2);
                raw.merge(OAK_PLANKS, 2, Integer::sum);
            }
            if (raw.size() > 20) h.assertTrue(drawer.installDrawer(new ItemStack(ProjectTableContent.BARREL_DRAWER.get())), "drawer");
            raw.forEach((part,n) -> {
                int max = part.getDefaultMaxStackSize();
                for (int left = n; left > 0; left -= max)
                    AdvancedWorksGameTests.put(drawer, BuiltInRegistries.ITEM.getKey(part).toString(), Math.min(left, max));
            });
            h.assertTrue(drawer.coordinator().size() == 0 && s.worker.batches() == 0, "prior work");
            s.assign();
        }).thenWaitUntil(s::built).thenExecute(() -> {
            var expected = new LinkedHashMap<Item, Integer>();
            expected.put(upgrade ? DARK_OAK_PLANKS : shaft, upgrade ? 3 : 4);
            if (refinery && upgrade) expected.put(SAND, 11);
            if (s.bill.containsKey(WATER_BUCKET)) expected.put(BUCKET, s.bill.get(WATER_BUCKET));
            var actual = new LinkedHashMap<Item, Integer>();
            for (var e : drawer.spendableGroups()) actual.merge(e.getKey().getItem(), e.getValue().intValue(), Integer::sum);
            h.assertTrue(actual.equals(expected), "remaining " + actual + " expected " + expected);
            h.assertTrue(drawer.coordinator().size() == 0 && s.worker.batches() == (upgrade ? 2 : 3), "batches " + s.worker.batches());
            s.standing.forEach((at, entity) -> h.assertTrue(s.level.getBlockEntity(at) == entity, "replaced " + at));
            s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(2, 1, 0)));
            int dials = s.commission();
            LogUtils.getLogger().info("BUILDER_MADE {} already {} placed {} ticks {} batches {} left {} dials {}",
                label, s.already, s.owed, s.level.getGameTime() - s.began, s.worker.batches(), actual, dials);
        }).thenWaitUntil(s::running).thenExecute(() -> {
            if (!upgrade) Blueprints.refresh(s.player, s.plot);
            var setup = WorkshopService.inspect(s.player, s.id);
            h.assertTrue(setup != null, "missing service");
            long pastes = setup.line.nodes.stream().filter(n -> !n.ready()).count();
            s.register();
            s.job("log_boards");
            h.assertTrue(s.boards() == 0 && s.barrel(0).isEmpty(), "prior output or input");
            s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(2, 1, -2)));
            s.barrel(0).setItem(0, new ItemStack(OAK_LOG));
            LogUtils.getLogger().info("BUILDER_PASTES {} {}", label, pastes);
        }).thenWaitUntil(() -> h.assertTrue(s.boards() == 6 && s.barrel(0).isEmpty(), "boards " + s.boards()))
            .thenExecute(() -> {
                LogUtils.getLogger().info("BUILDER_OUTPUT {} barrel {} total {} ticks {}", label,
                    s.barrel(5).countItem(OAK_PLANKS), s.boards(), s.level.getGameTime() - s.began);
                s.finish();
            });
    }
}
