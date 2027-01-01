package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.WASH_HOUSE;
import static dev.zythis.coppermine.WashHouseJobs.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Construction and stock are staged. Only the real fan and installed ports can move or wash this stock. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashOrderGameTests {
    static void front(GameTestHelper h, WorkshopLot lot) {
        var plan = WorkshopPlan.of(VillageBlueprint.WASH_HOUSE, 3, "automatic");
        var job = plan.routes().jobs().installed(h.getLevel(), lot, 3).getFirst();
        for (var target : job.targets()) PressingHouseGameTests.configure(h.getLevel(), target);
    }

    static boolean idle(GameTestHelper h, WorkshopLot lot) {
        var level = h.getLevel();
        for (int depth : new int[]{1, 3})
            if (!(level.getBlockEntity(lot.local(1, 1, depth)) instanceof CopperlineConduitEntity node)
                    || node.hasPrecisionWork()) return false;
        return !WashOrderGuide.plateBusy(level, lot.local(1, 1, 2), lot.forward().getOpposite());
    }

    static final class Line {
        final GameTestHelper h;
        final WorkshopLot lot;
        final WorkshopPlan plan;
        final BarrelBlockEntity source, street, side, relief;
        final DepotBlockEntity plate;

        Line(GameTestHelper h, int tier, Direction forward) {
            this(h, tier, forward, new BlockPos(12, 1, 12));
        }

        Line(GameTestHelper h, int tier, Direction forward, BlockPos corner) {
            this.h = h;
            lot = WorkshopLot.of(WASH_HOUSE, h.absolutePos(corner), forward);
            plan = WorkshopPlan.of(WASH_HOUSE, tier, tier == 2 ? "water" : tier == 3 ? "automatic" : "assay");
            WorkshopPortsGameTests.fit(h, lot, plan);
            source = bin(1, 1, 4);
            street = bin(1, 1, 0);
            side = bin(0, 1, 1);
            relief = tier >= 3 ? bin(0, 2, 1) : null;
            plate = (DepotBlockEntity) h.getLevel().getBlockEntity(lot.local(1, 1, 2));
        }

        BarrelBlockEntity bin(int r, int y, int d) {
            return (BarrelBlockEntity) h.getLevel().getBlockEntity(lot.local(r, y, d));
        }

        void preset(String key) {
            var job = plan.routes().jobs().installed(h.getLevel(), lot, plan.stage()).stream()
                .filter(j -> j.key().equals(key)).findFirst().orElseThrow();
            for (var target : job.targets()) PressingHouseGameTests.configure(h.getLevel(), target);
        }

        void safe() {
            h.assertTrue(WorkshopFanDrive.safe(h.getLevel(), lot, WASH_HOUSE), "water, drive, stop or airflow");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, AABB.of(lot.bounds())).isEmpty(), "loose goods");
        }
    }

    @GameTest(template = "works_lot", batch = "wash_orders", timeoutTicks = 800)
    public static void onlyTierThreeClearsTheSameFullSideCatch(GameTestHelper h) {
        var basic = new Line(h, 2, Direction.NORTH, new BlockPos(5, 1, 12));
        var upgraded = new Line(h, 3, Direction.NORTH, new BlockPos(14, 1, 12));
        h.assertFalse(basic.lot.bounds().intersects(upgraded.lot.bounds()), "shared lot");
        var lower = new WashCommissionGameTests.Site(basic);
        var upper = new WashCommissionGameTests.Site(upgraded);
        h.startSequence().thenIdle(90).thenExecute(() -> {
            for (var site : List.of(lower, upper)) {
                var line = site.line;
                line.safe();
                site.teach(false);
                site.job("mixed_fines");
                for (int slot = 0; slot < 27; slot++) line.side.setItem(slot, new ItemStack(Items.STONE, 64));
                // Same staged secondary product. The real split decides where it can go.
                line.plate.setHeldItem(new ItemStack(Items.FLINT, 8));
            }
        }).thenIdle(65).thenExecute(() -> {
            var wait = WashOrderGuide.read(lower.view()).waitReason();
            h.assertTrue(basic.plate.getHeldItem().getCount() == 8 && wait.contains("Flint") && wait.contains("side catch"),
                "missing pressure cue " + wait);
            h.assertTrue(upgraded.plate.getHeldItem().isEmpty() && upgraded.relief.countItem(Items.FLINT) == 8
                && WashOrderGuide.read(upper.view()).waitReason().isEmpty(), "missing relief");
            h.assertTrue(basic.side.removeItemNoUpdate(0).getCount() == 64, "full bin control");
        }).thenWaitUntil(() -> h.assertTrue(basic.side.countItem(Items.FLINT) == 8, "II did not resume"))
            .thenIdle(45).thenExecute(() -> {
                basic.safe();
                upgraded.safe();
                h.assertTrue(basic.plate.getHeldItem().isEmpty() && basic.side.countItem(Items.STONE) == 1664
                    && upgraded.side.countItem(Items.STONE) == 1728 && upgraded.relief.countItem(Items.FLINT) == 8
                    && basic.street.isEmpty() && upgraded.street.isEmpty(), "altered primary or wrong exit");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_orders", timeoutTicks = 1900)
    public static void mixedWashKeepsRawAndWetGoodsApartWithOneBinFull(GameTestHelper h) {
        var line = new Line(h, 3, Direction.EAST);
        line.preset("mixed_piles");
        var metal = item("iron_fines_pile");
        var wet = item("washed_iron_grain_pile");
        var zinc = item("zinc_fines_pile");
        var grains = item("washed_zinc_grain_pile");
        var reject = item("tin_fines");
        var spare = line.relief;
        for (int i = 0; i < 27; i++) line.side.setItem(i, new ItemStack(Items.STONE, 64));
        h.onEachTick(() -> {
            for (Item stock : List.of(metal, zinc, Items.GRAVEL, Items.SAND, Items.STICK))
                h.assertTrue(line.street.countItem(stock) == 0 && spare.countItem(stock) == 0, "raw bypass " + stock);
        });
        h.startSequence().thenIdle(90).thenExecute(() -> {
            line.safe();
            line.source.setItem(0, new ItemStack(Items.GRAVEL, 32));
            line.source.setItem(1, new ItemStack(Items.SAND, 32));
            line.source.setItem(2, new ItemStack(zinc, 16));
            line.source.setItem(3, new ItemStack(Items.STICK));
            line.source.setItem(4, new ItemStack(reject, 3));
            line.source.setItem(5, new ItemStack(metal, 4));
        }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(wet) == 8 && line.street.countItem(grains) == 32,
            "missing wet output, plate " + line.plate.getHeldItem())).thenIdle(60).thenExecute(() -> {
            line.safe();
            h.assertTrue(line.source.countItem(Items.STICK) == 1 && line.source.countItem(reject) == 3
                && line.side.countItem(Items.STONE) == 1728 && line.plate.getHeldItem().isEmpty(), "altered stock or stalled plate");
            for (var stack : WashHouseJobs.find("mixed_piles").sides())
                h.assertTrue(line.street.countItem(stack.getItem()) == 0, "caught at street " + stack);
            LogUtils.getLogger().info("WASH971 mixed 32 Zn + 8 Fe. Relief flint={} clay={} tin={} gold={} iron={} powder={}",
                spare.countItem(Items.FLINT), spare.countItem(Items.CLAY_BALL), spare.countItem(reject),
                spare.countItem(item("gold_fines")), spare.countItem(Items.IRON_NUGGET), spare.countItem(Items.GUNPOWDER));
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_orders", timeoutTicks = 900)
    public static void flourUsesTheSameStationWithoutMovingAnyMetal(GameTestHelper h) {
        var line = new Line(h, 2, Direction.NORTH);
        line.preset("wash_dough");
        var ticket = new net.minecraft.nbt.CompoundTag();
        var ore = item("iron_fines");
        h.startSequence().thenIdle(90).thenExecute(() -> {
            line.safe();
            var issue = WorkshopTrial.check(h.getLevel(), line.lot, line.plan, true);
            h.assertTrue(issue.isEmpty(), issue);
            WorkshopTrial.arm(h.getLevel(), line.lot, line.plan, ticket);
            line.source.setItem(0, new ItemStack(ore, 4));
            line.source.setItem(1, AllItems.WHEAT_FLOUR.asStack(5));
        }).thenWaitUntil(() -> h.assertTrue(line.street.countItem(AllItems.DOUGH.get()) == 5, "dough missing"))
            .thenIdle(60).thenExecute(() -> {
                line.safe();
                var wait = WorkshopTrial.remaining(h.getLevel(), line.lot, line.plan, ticket);
                h.assertTrue(wait.isEmpty(), "dough receipt " + wait);
                h.assertTrue(line.plate.getPersistentData().getInt(FanCommission.KEY) == 0, "dough earned a metal proof");
                h.assertTrue(line.source.countItem(ore) == 4 && line.street.countItem(AllItems.DOUGH.get()) == 5
                    && line.source.countItem(AllItems.WHEAT_FLOUR.get()) == 0 && line.side.isEmpty(), "wrong wash");
            }).thenSucceed();
    }
}
