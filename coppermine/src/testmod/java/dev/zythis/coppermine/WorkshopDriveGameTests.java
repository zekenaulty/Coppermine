package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/** Run each native recipe at four compass bearings, retaining the hand shop's original machine. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopDriveGameTests {
    private record Shop(WorkshopLot lot, KineticBlockEntity machine, CompoundTag ticket) {
        void start(GameTestHelper h, VillageBlueprint family) {
            var level = h.getLevel();
            var plan = WorkshopPlan.of(family, 2, "water");
            var error = WorkshopTrial.check(level, lot, plan, true);
            h.assertTrue(error.isEmpty(), family + " cannot test " + error);
            WorkshopTrial.arm(level, lot, plan, ticket);
            var receipt = plan.proofs().getFirst();
            WorkshopTrial.produced(level.getBlockEntity(receipt.at(lot)), receipt.activity(), Items.FLINT);
            h.assertFalse(WorkshopTrial.remaining(level, lot, plan, ticket).isEmpty(), "unrelated recipe counted");
        }

        void verify(GameTestHelper h, VillageBlueprint family) {
            var plan = WorkshopPlan.of(family, 2, "water");
            var wait = WorkshopTrial.remaining(h.getLevel(), lot, plan, ticket);
            h.assertTrue(wait.isEmpty(), family + " missing sample " + wait);
        }
    }

    private static Shop build(GameTestHelper h, VillageBlueprint family, int x, int z, Direction facing) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(x, 1, z)), facing);
        for (var cell : family.cells(lot.ground().above(), facing))
            level.setBlockAndUpdate(cell.pos(), cell.sample(false));
        var pos = lot.local(1, family == VillageBlueprint.SAWMILL ? 1 : 3, 2);
        var machine = (KineticBlockEntity) level.getBlockEntity(pos);
        h.assertTrue(machine != null, "missing starter machine " + facing);
        var cells = WorkshopPlan.of(family, 2, "water").plan().oriented(facing);
        for (var cell : cells) {
            var at = lot.ground().offset(cell.offset());
            h.assertTrue(lot.bounds().isInside(at), "drive left its lot at " + at);
            if (cell.symbol() == 'U' || cell.symbol() == 'f' || cell.matches(level, at)) continue;
            h.assertTrue(level.getBlockState(at).isAir() || at.equals(lot.drive(family)), "unexpected replacement at " + at);
            level.setBlockAndUpdate(at, cell.sample());
        }
        // Only supply the bucket. The wheel has to turn on its own current.
        for (var cell : cells) if (cell.symbol() == 'U')
            level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        return new Shop(lot, machine, new CompoundTag());
    }

    private static List<Shop> fourShops(GameTestHelper h, VillageBlueprint family) {
        return List.of(build(h, family, 7, 2, Direction.SOUTH), build(h, family, 15, 10, Direction.NORTH),
            build(h, family, 1, 16, Direction.EAST), build(h, family, 21, 20, Direction.WEST));
    }

    private static void running(GameTestHelper h, List<Shop> shops, VillageBlueprint family, int rpm, int load) {
        var level = h.getLevel();
        var plan = WorkshopPlan.of(family, 2, "water");
        for (var shop : shops) {
            var lot = shop.lot();
            var machine = shop.machine();
            h.assertTrue(level.getBlockEntity(machine.getBlockPos()) == machine && plan.ready(level, lot),
                "waiting for intact " + family + " facing " + lot.forward());
            h.assertTrue(HydraulicCommission.running(machine) && machine.isSpeedRequirementFulfilled()
                && Math.abs(machine.getSpeed()) == rpm && machine.calculateStressApplied() * rpm == load,
                family + " facing " + lot.forward() + " expected " + rpm + " RPM, got " + machine.getSpeed());
            var at = family == VillageBlueprint.MIX_HOUSE ? lot.local(4, 2, 7) : lot.local(5, 2, 2);
            var network = machine.getOrCreateNetwork();
            h.assertTrue(level.getBlockEntity(at) instanceof WaterWheelBlockEntity wheel
                && HydraulicCommission.waterDriven(wheel) && network.sources.size() == 1
                && network.sources.containsKey(wheel) && network.getActualCapacityOf(wheel) == 256,
                "unexpected power source for " + family + " facing " + lot.forward());
        }
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 800)
    public static void pressUsesTheUpperShaftAndOriginalDepot(GameTestHelper h) {
        var family = VillageBlueprint.PRESS_HOUSE;
        var shops = fourShops(h, family);
        h.startSequence().thenWaitUntil(() -> running(h, shops, family, 8, 64))
            .thenExecute(() -> {
                for (var shop : shops) {
                    shop.start(h, family);
                    var depot = (DepotBlockEntity) h.getLevel().getBlockEntity(shop.lot().local(1, 1, 2));
                    depot.setHeldItem(new ItemStack(Items.COPPER_INGOT));
                }
            }).thenWaitUntil(() -> {
                for (var shop : shops) {
                    shop.verify(h, family);
                    var depot = (DepotBlockEntity) h.getLevel().getBlockEntity(shop.lot().local(1, 1, 2));
                    var result = depot.getHeldItem();
                    h.assertTrue(result.is(CopperlineGameTests.sheet()) && result.getCount() == 1,
                        "waiting for pressed copper facing " + shop.lot().forward());
                }
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 800)
    public static void twinDiagonalGearPairsReachTheMixersWorkingSpeed(GameTestHelper h) {
        var family = VillageBlueprint.MIX_HOUSE;
        var shops = fourShops(h, family);
        h.startSequence().thenWaitUntil(() -> running(h, shops, family, 32, 128))
            .thenExecute(() -> {
                for (var shop : shops) {
                    shop.start(h, family);
                    var basin = (BasinBlockEntity) h.getLevel().getBlockEntity(shop.lot().local(1, 1, 2));
                    for (var item : List.of(Items.SAND, Items.GRAVEL, Items.CLAY_BALL))
                        h.assertTrue(ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), new ItemStack(item), false)
                            .isEmpty(), "basin rejected " + item);
                }
            }).thenWaitUntil(() -> {
                for (var shop : shops) {
                    shop.verify(h, family);
                    var basin = (BasinBlockEntity) h.getLevel().getBlockEntity(shop.lot().local(1, 1, 2));
                    h.assertTrue(OreAssayMachineGameTests.count(basin.getOutputInventory(), Items.DIRT) == 2,
                        "waiting for two dirt facing " + shop.lot().forward());
                }
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 800)
    public static void gearedMixerChecksTheActualMeshAndHeatFreeBatch(GameTestHelper h) {
        var family = VillageBlueprint.MIX_HOUSE;
        var shop = build(h, family, 10, 8, Direction.SOUTH);
        var hub = shop.lot.local(4, 2, 7);
        h.getLevel().setBlockAndUpdate(hub, WaterMillContent.ADVANCED_HEAVY.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z));
        var mill = (CompactWaterMillEntity) h.getLevel().getBlockEntity(hub);
        h.assertTrue(mill.setSelectedRpm(4), "cannot set low gear");
        var basin = (BasinBlockEntity) h.getLevel().getBlockEntity(shop.lot.local(1, 1, 2));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(Math.abs(shop.machine.getSpeed()) == 16
            && WorkshopDrive.issue(h.getLevel(), shop.lot, family).contains("32 RPM"), "underspeed accepted"))
            .thenExecute(() -> {
                mill.setSelectedRpm(8);
                h.getLevel().setBlockAndUpdate(shop.lot.local(4, 2, 5), ShiftTransmissionContent.INVERTED_GEARBOX.get()
                    .defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
                h.getLevel().setBlockAndUpdate(shop.lot.local(4, 2, 6), CompoundGearboxContent.TIERS.getFirst().get()
                    .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));
            }).thenWaitUntil(() -> h.assertTrue(Math.abs(shop.machine.getSpeed()) == 64, "mixer stopped"))
            .thenExecute(() -> {
                shop.start(h, family);
                for (var item : List.of(Items.SAND, Items.GRAVEL, Items.CLAY_BALL))
                    h.assertTrue(ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), new ItemStack(item), false)
                        .isEmpty(), "basin rejected " + item);
            }).thenWaitUntil(() -> {
                shop.verify(h, family);
                h.assertTrue(OreAssayMachineGameTests.count(basin.getOutputInventory(), Items.DIRT) == 2, "missing dirt");
            }).thenSucceed();
    }

    // Four simultaneous buyers and receivers need eight shipment windows.
    // Keep this out of the batch that already probes the other workshops.
    @GameTest(template = "works_lot", batch = "sawmill_build", timeoutTicks = 800)
    public static void sawDeliversTheCutToTheRearInAllRotations(GameTestHelper h) {
        saws(h, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 800)
    public static void gearedSawsStillDeliverAtTheRear(GameTestHelper h) {
        saws(h, true);
    }

    private static void saws(GameTestHelper h, boolean geared) {
        var family = VillageBlueprint.SAWMILL;
        var shops = fourShops(h, family);
        if (geared) for (var shop : shops) {
            var lot = shop.lot();
            var high = lot.forward().getCounterClockWise();
            var hub = lot.local(5, 2, 2);
            h.getLevel().setBlockAndUpdate(hub, WaterMillContent.ADVANCED_HEAVY.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, high.getAxis()));
            var mill = (CompactWaterMillEntity) h.getLevel().getBlockEntity(hub);
            h.assertTrue(mill.setSelectedRpm(16), "cannot set saw speed");
            mill.setReversed(high.getAxisDirection().getStep() > 0);
            h.getLevel().setBlockAndUpdate(lot.local(2, 1, 2), CompoundGearboxContent.TIERS.getFirst().get()
                .defaultBlockState().setValue(BlockStateProperties.FACING, high));
        }
        h.startSequence().thenWaitUntil(() -> {
            if (!geared) running(h, shops, family, 8, 32);
            else for (var shop : shops) {
                String issue = WorkshopDrive.issue(h.getLevel(), shop.lot, family);
                h.assertTrue(issue.isEmpty() && Math.abs(shop.machine.getSpeed()) == 32, shop.lot.forward() + " " + issue);
            }
        })
            .thenExecute(() -> {
                for (var shop : shops) {
                    SawmillOrdersGameTests.configureStrip(h, shop.lot, WorkshopPlan.of(family, 2, "water"));
                    shop.start(h, family);
                    var saw = (SawBlockEntity) shop.machine();
                    h.assertTrue(saw.getItemMovementVec().dot(Vec3.atLowerCornerOf(shop.lot().forward().getNormal())) > 0,
                        "saw ejects toward the entrance facing " + shop.lot().forward());
                    var hub = (KineticBlockEntity) h.getLevel().getBlockEntity(shop.lot.local(5, 2, 2));
                    String guide = WorkshopDrive.direction(h.getLevel(), shop.lot, WorkshopPlan.of(family, 2, "water"));
                    h.assertTrue(guide.contains(hub.getSpeed() > 0 ? "positive" : "negative")
                        && guide.contains("Cut " + shop.lot.forward().getName()), guide);
                    var input = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, saw.getBlockPos(), Direction.UP);
                    h.assertTrue(input != null && input.insertItem(0, new ItemStack(Items.OAK_LOG), true).isEmpty(),
                        "saw rejected the oak log");
                    var feed = (net.minecraft.world.Container) h.getLevel().getBlockEntity(shop.lot.local(1, 1, 0));
                    feed.setItem(0, new ItemStack(Items.OAK_LOG));
                }
            }).thenWaitUntil(() -> {
                for (var shop : shops) {
                    shop.verify(h, family);
                    var depot = (DepotBlockEntity) h.getLevel().getBlockEntity(shop.lot().local(1, 1, 3));
                    var goods = (net.minecraft.world.Container) h.getLevel().getBlockEntity(shop.lot.local(1, 1, 5));
                    h.assertTrue(depot.getHeldItem().isEmpty() && goods.countItem(Items.STRIPPED_OAK_LOG) == 1
                        && VillageSchematics.completed(shop.machine(), "sawing") == 1,
                        "waiting for a stripped log through the rear Depot facing " + shop.lot().forward());
                }
            }).thenExecute(() -> {
                for (var shop : shops)
                    WorkshopTrial.clear(h.getLevel(), shop.lot, WorkshopPlan.of(family, 2, "water"), shop.ticket);
            }).thenSucceed();
    }
}
