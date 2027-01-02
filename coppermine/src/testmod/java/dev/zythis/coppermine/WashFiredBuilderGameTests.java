package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.TreeMap;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashFiredBuilderGameTests {
    @GameTest(template = "works_lot", batch = "wash_builder", timeoutTicks = 4000)
    public static void stockedBuilderInstallsBothDrivesOnPrintedWashV(GameTestHelper h) {
        build(h, false);
    }

    @GameTest(template = "works_lot", batch = "wash_builder", timeoutTicks = 2000)
    public static void stockedBuilderPreservesTheWorkingWetReceiver(GameTestHelper h) {
        build(h, true);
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

    /** Stage the learned tier or finished IV and stock the exact bill. The worker places all outstanding parts. */
    private static void build(GameTestHelper h, boolean upgrade) {
        var s = new WorkshopBuilderGameTests.Site(h, upgrade ? "WashAdd" : "WashNew", VillageBlueprint.WASH_HOUSE,
            "assay", 5, upgrade ? Direction.NORTH : Direction.SOUTH, false);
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
            s.stock();
            s.bill.forEach((item, qty) -> h.assertTrue(s.count(item) == qty, "wrong starting stock " + item));
            s.assign();
        }).thenWaitUntil(s::built).thenExecute(() -> {
            s.paid(upgrade ? "Wash upgrade" : "Wash print");
            s.commission();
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
            LogUtils.getLogger().info("WASH_PAID upgrade={} already={} positions={} ingots=3 lava={} burn={} held={}",
                upgrade, s.already, s.owed, heat.tank().getFluidAmount(), kiln.furnaceData(0),
                bin.countItem(Items.DIAMOND));
            s.finish();
        });
    }
}
