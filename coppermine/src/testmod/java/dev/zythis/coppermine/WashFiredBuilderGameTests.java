package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashFiredBuilderGameTests {
    private record Kit(String name, boolean mobile, boolean refinery, boolean makeBarrel) {}
    private static final Kit STOCKED = new Kit("Kit", false, false, false);

    @GameTest(template = "works_lot", batch = "wash_builder", timeoutTicks = 4000)
    public static void stockedBuilderInstallsBothDrivesOnPrintedWashV(GameTestHelper h) {
        build(h, false, STOCKED);
    }

    @GameTest(template = "works_lot", batch = "wash_builder", timeoutTicks = 2000)
    public static void stockedBuilderPreservesTheWorkingWetReceiver(GameTestHelper h) {
        build(h, true, STOCKED);
    }

    @GameTestGenerator
    public static List<TestFunction> missingBarrel() {
        var tests = new ArrayList<TestFunction>();
        for (boolean mobile : List.of(false, true)) for (boolean refinery : List.of(false, true)) {
            var kit = new Kit((mobile ? "Fly" : "Fix") + (refinery ? "Ref" : "Tab"), mobile, refinery, true);
            for (boolean upgrade : List.of(false, true)) {
                String name = "wash_barrel_" + (upgrade ? "upgrade_" : "print_") + (mobile ? "mobile_" : "station_")
                    + (refinery ? "refinery" : "table");
                tests.add(new TestFunction("wash_barrel", name, "coppermine:works_lot", mobile ? 30000 : 5000, 0, true,
                    h -> build(h, upgrade, kit)));
            }
        }
        return tests;
    }

    private static void book(WorkshopBuilderGameTests.Site s) {
        s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(2, 1, 0)));
        s.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
    }

    private static void water(WorkshopBuilderGameTests.Site s) {
        var chamber = (HydraulicWashingChamberEntity) s.level.getBlockEntity(s.lot.local(1, 5, 6));
        s.h.assertTrue(chamber.fluidPort(s.lot.forward().getOpposite())
            .fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 1000, "water face");
    }

    private static void quote(WorkshopBuilderGameTests.Site s, boolean upgrade) {
        var h = s.h;
        var quoted = new TreeMap<String, Integer>();
        if (upgrade) {
            book(s);
            var menu = MillUpgrade.open(s.player, WorkshopPlan.anchor(s.lot, s.family), s.route);
            var status = menu.getString("Status");
            h.assertTrue(status.contains("128 SU") && status.contains("charcoal") && status.contains("dough")
                && status.contains("water") && status.contains("lava") && status.contains("street barrel"),
                "missing upgrade guidance " + status);
            var rows = menu.getList("Cells", 10);
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.getCompound(i);
                if ("keep".equals(row.getString("State")) || row.getString("Item").isEmpty()) continue;
                h.assertTrue("add".equals(row.getString("State")), "unexpected swap or obstruction " + row);
                quoted.merge(row.getString("Item"), 1, Integer::sum);
            }
            s.upgrade();
        } else {
            s.anchor();
            var key = new WorkshopPrint(s.family, 5, s.route).key();
            var print = SchematicShelf.catalog(s.player).getList("Rows", 10).stream()
                .map(CompoundTag.class::cast).filter(row -> key.equals(row.getString("Key"))).findFirst().orElseThrow();
            var materials = print.getList("Materials", 8);
            String notes = materials.toString();
            h.assertTrue(print.getString("Lock").isEmpty() && notes.contains("water bucket for the washer")
                && notes.contains("lava") && notes.contains("charcoal") && notes.contains("128 SU")
                && notes.contains("dough") && notes.contains("street barrel"), "missing print guidance " + notes);
            for (var line : materials) {
                var parts = line.getAsString().split(" × ", 2);
                if (parts.length == 2) quoted.merge(parts[1], Integer.parseInt(parts[0]), Integer::sum);
            }
        }
        h.assertTrue(s.owed == (upgrade ? 15 : 211) && quoted.values().stream().mapToInt(Integer::intValue).sum() == s.owed,
            "wrong net bill " + quoted + " for " + s.owed);
        // Resolve the printed material choices to the samples stocked by this fixture.
        var expected = new TreeMap<String, Integer>();
        quoted.forEach((label, n) -> expected.merge(switch (label) {
            case "Floor block" -> Blocks.STONE_BRICKS.getName().getString();
            case "Full support post", "Solid block" -> Blocks.COBBLESTONE.getName().getString();
            case "Roof block" -> Blocks.SPRUCE_SLAB.getName().getString();
            case "Water bucket" -> new ItemStack(Items.WATER_BUCKET).getHoverName().getString();
            default -> label;
        }, n, Integer::sum));
        var needed = new TreeMap<String, Integer>();
        s.bill.forEach((item, n) -> needed.merge(new ItemStack(item).getHoverName().getString(), n, Integer::sum));
        h.assertTrue(needed.size() == s.bill.size() && expected.equals(needed),
            "quote " + expected + " differs from physical demand " + needed);
    }

    private static void supply(WorkshopBuilderGameTests.Site s, Kit kit) {
        var stock = new LinkedHashMap<>(s.bill);
        if (kit.makeBarrel) {
            stock.compute(Items.BARREL, (item, n) -> n == 1 ? null : n - 1);
            stock.put(Items.OAK_PLANKS, 6);
            stock.put(Items.OAK_SLAB, 2);
        }
        if (stock.size() > 20) s.h.assertTrue(s.drawer.installDrawer(new ItemStack(ProjectTableContent.BARREL_DRAWER.get())), "drawer");
        stock.forEach(s::put);
        stock.forEach((item, qty) -> s.h.assertTrue(s.count(item) == qty, "wrong starting stock " + item));
        s.h.assertTrue(s.count(Items.BARREL) == s.bill.get(Items.BARREL) - (kit.makeBarrel ? 1 : 0)
            && s.worker.batches() == 0 && s.drawer.coordinator().size() == 0, "unexpected prior supply or order");
    }

    private static void assign(WorkshopBuilderGameTests.Site s) {
        var at = s.worker.getBlockPos();
        var player = s.player;
        player.setPos(Vec3.atBottomCenterOf(at.east(2)));
        player.setShiftKeyDown(false); // The board viewer starts crouched. Use paper normally.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.PAPER));
        var hit = new BlockHitResult(Vec3.atCenterOf(at).add(.5, 0, 0), Direction.EAST, at, false);
        var result = player.gameMode.useItemOn(player, s.level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        s.h.assertTrue(result.consumesAction() && s.worker.buildOrder() != null, "paper assignment " + result);
        s.began = s.level.getGameTime();
    }

    private static void settled(WorkshopBuilderGameTests.Site s, Kit kit) {
        var station = s.worker.resolveWorkstation();
        s.h.assertTrue(station != null && station.drawer(s.level) == s.drawer
            && ProductionSettings.pending(station, s.level, new ItemStack(Items.BARREL)) == 0
            && s.worker.batches() == (kit.makeBarrel ? 1 : 0) && s.drawer.coordinator().size() == 0,
            "wrong number of batches or outstanding barrel " + s.info());
        s.h.assertTrue(s.count(Items.BARREL) == 0 && s.count(Items.OAK_PLANKS) == 0 && s.count(Items.OAK_SLAB) == 0
            && s.level.getBlockState(s.lot.local(2, 3, 5)).is(Blocks.BARREL), "missing fuel barrel or excess supplies");
    }

    /** Stage access, a prepared site and supplies. Only the assigned Artisan installs the outstanding parts. */
    private static void build(GameTestHelper h, boolean upgrade, Kit kit) {
        var facing = kit.mobile || upgrade ? Direction.NORTH : Direction.SOUTH;
        var s = new WorkshopBuilderGameTests.Site(h, (upgrade ? "WashUp" : "WashNew") + kit.name, VillageBlueprint.WASH_HOUSE,
            "assay", 5, facing, kit.mobile, false, new BlockPos(11, 1, facing == Direction.SOUTH ? 8 : 16),
            new BlockPos(18, 2, 10), kit.refinery);
        var out = s.lot.local(1, 4, 5);
        if (upgrade) {
            s.standing();
            water(s);
        }
        h.startSequence().thenIdle(60).thenExecute(() -> {
            if (upgrade) {
                WorkshopCommission.supply(s.player, WorkshopService.inspect(s.player, s.id), false);
                WashCommissionGameTests.commission(h, s.player, s.id, false);
                ((BarrelBlockEntity) s.level.getBlockEntity(out)).setItem(23, new ItemStack(Items.DIAMOND, 2));
            }
            quote(s, upgrade);
            h.assertTrue(s.already == (upgrade ? 196 : 0) && s.bill.get(Items.BARREL) == (upgrade ? 1 : 9), "wrong starting lot");
            supply(s, kit);
            assign(s);
        }).thenWaitUntil(s::built).thenExecute(() -> {
            s.paid(upgrade ? "Wash upgrade" : "Wash print");
            settled(s, kit);
            int dials = s.commission();
            LogUtils.getLogger().info("WASH_BUILD kit={} upgrade={} parts={} ticks={} batches={} dials={}",
                kit.name, upgrade, s.owed, s.level.getGameTime() - s.began, s.worker.batches(), dials);
            if (upgrade) return;
            water(s);
            var heat = (ThermalExchangeEntity) s.level.getBlockEntity(s.lot.local(1, 2, 6));
            h.assertTrue(heat.fluidPort(s.lot.forward().getOpposite())
                .fill(new FluidStack(Fluids.LAVA, 1000), FluidAction.EXECUTE) == 1000, "lava face");
        }).thenWaitUntil(s::running).thenExecute(() -> {
            if (upgrade) {
                book(s);
                MillUpgrade.open(s.player, WorkshopPlan.anchor(s.lot, s.family), s.route);
                WashCommissionGameTests.commission(h, s.player, s.id, true);
                s.choose(21);
            } else s.register();
            h.assertTrue(s.record().getInt("Stage") == 5, "unfinished");
            s.job("wash_piles");
            if (upgrade) {
                var fuel = (BarrelBlockEntity) s.level.getBlockEntity(s.lot.local(2, 3, 5));
                fuel.setItem(0, new ItemStack(Items.CHARCOAL));
            }
            var top = (BarrelBlockEntity) s.level.getBlockEntity(s.lot.local(1, 7, 6));
            top.setItem(0, new ItemStack(WashHouseJobs.item("iron_fines_pile")));
        }).thenWaitUntil(() -> h.assertTrue(((BarrelBlockEntity) s.level.getBlockEntity(out)).countItem(Items.IRON_INGOT) == 3,
            "no fired delivery")).thenIdle(60).thenExecute(() -> {
            var bin = (BarrelBlockEntity) s.level.getBlockEntity(out);
            h.assertTrue(bin.countItem(Items.DIAMOND) == (upgrade ? 2 : 0) && bin.countItem(Items.IRON_INGOT) == 3,
                "stock changed after delivery");
            var heat = (ThermalExchangeEntity) s.level.getBlockEntity(s.lot.local(1, 2, 6));
            var drive = (CompactWaterMillEntity) s.level.getBlockEntity(s.lot.local(0, 2, 6));
            var kiln = (IntegratedKilnEntity) s.level.getBlockEntity(s.lot.local(1, 3, 6));
            var fuel = (BarrelBlockEntity) s.level.getBlockEntity(s.lot.local(2, 3, 5));
            h.assertTrue(fuel.isEmpty() && heat.tank().getFluidAmount() == (upgrade ? 0 : 1000)
                && (kiln.furnaceData(0) > 0) == upgrade && drive.networkDemand() == 128
                && VillageSchematics.completed(kiln, "smelting") == 3, "wrong heat, drive load or fired quantity");
            settled(s, kit);
            LogUtils.getLogger().info("WASH_PAID kit={} upgrade={} already={} positions={} ingots=3 lava={} burn={} held={}",
                kit.name, upgrade, s.already, s.owed, heat.tank().getFluidAmount(), kiln.furnaceData(0),
                bin.countItem(Items.DIAMOND));
            s.finish();
        });
    }
}
