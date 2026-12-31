package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Four separate starter houses in one room. Let water find its own path and Create process the original Depot. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopFanDriveGameTests {
    private record House(WorkshopLot lot, EncasedFanBlockEntity fan, DepotBlockEntity depot) {}

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 900)
    public static void waterDrivenWashHousesPushThroughTheOriginalTrough(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 900)
    public static void waterDrivenBlastHousesKeepTheGuardWhenTheWheelStops(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE);
    }

    private static void run(GameTestHelper h, VillageBlueprint family) {
        run(h, family, null, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washWheelWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, null, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washCompactDirect(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.COMPACT, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washCompactWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.COMPACT, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washHeavyDirect(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.HEAVY, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washHeavyWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.HEAVY, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washAdvancedCompactDirect(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.ADVANCED_COMPACT, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washAdvancedCompactWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.ADVANCED_COMPACT, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washAdvancedHeavyDirect(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.ADVANCED_HEAVY, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washAdvancedHeavyWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.ADVANCED_HEAVY, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washIndustrialCompactDirect(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.INDUSTRIAL_COMPACT, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washIndustrialCompactWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.INDUSTRIAL_COMPACT, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washIndustrialHeavyDirect(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.INDUSTRIAL_HEAVY, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void washIndustrialHeavyWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.WASH_HOUSE, WaterMillTier.INDUSTRIAL_HEAVY, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastWheelWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, null, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastCompactDirect(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.COMPACT, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastCompactWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.COMPACT, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastHeavyDirect(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.HEAVY, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastHeavyWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.HEAVY, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastAdvancedCompactDirect(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.ADVANCED_COMPACT, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastAdvancedCompactWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.ADVANCED_COMPACT, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastAdvancedHeavyDirect(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.ADVANCED_HEAVY, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastAdvancedHeavyWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.ADVANCED_HEAVY, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastIndustrialCompactDirect(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.INDUSTRIAL_COMPACT, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastIndustrialCompactWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.INDUSTRIAL_COMPACT, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastIndustrialHeavyDirect(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.INDUSTRIAL_HEAVY, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_drives", timeoutTicks = 900)
    public static void blastIndustrialHeavyWithCompound(GameTestHelper h) {
        run(h, VillageBlueprint.BLAST_HOUSE, WaterMillTier.INDUSTRIAL_HEAVY, true);
    }

    private static void run(GameTestHelper h, VillageBlueprint family, WaterMillTier tier, boolean gear) {
        var level = h.getLevel();
        boolean hot = family == VillageBlueprint.BLAST_HOUSE;
        String stage = hot ? "blasting" : "sluicing";
        var input = hot ? Items.SAND : BuiltInRegistries.ITEM.getOptional(Copperline.id("iron_fines")).orElseThrow();
        var result = hot ? Items.GLASS : BuiltInRegistries.ITEM.getOptional(Copperline.id("washed_iron_grain")).orElseThrow();
        var plan = WorkshopPlan.of(family, 2, "water");
        var houses = new ArrayList<House>();
        for (var facing : Direction.Plane.HORIZONTAL) {
            var lot = site(h, family, facing, houses.size());
            var house = dry(h, lot, plan, input);
            var hub = lot.local(5, 2, 5);
            if (gear) level.setBlockAndUpdate(lot.local(5, 2, 4), CompoundGearboxContent.TIERS.getFirst().get()
                .defaultBlockState().setValue(BlockStateProperties.FACING, facing.getOpposite()));
            if (tier == null) {
                // An odd number of gear stages reverses the shaft. Reverse the existing trough.
                level.setBlockAndUpdate(lot.local(gear ? 4 : 5, 1, 5), Blocks.WATER.defaultBlockState());
            } else {
                level.setBlockAndUpdate(hub, WaterMillContent.MILLS.get(tier.ordinal()).get().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_AXIS, facing.getAxis()));
                var mill = (CompactWaterMillEntity) level.getBlockEntity(hub);
                h.assertTrue(mill.setSelectedRpm(16), "cannot select speed");
                if (tier.sealed) mill.setReversed((facing.getAxisDirection().getStep() < 0) != gear);
                else {
                    int depth = gear ? 6 : 4;
                    for (var wall : java.util.List.of(lot.local(5, 0, depth), lot.local(6, 1, depth),
                            lot.local(5, 1, gear ? 7 : 3), lot.local(4, 1, 5))) {
                        h.assertTrue(lot.bounds().isInside(wall) && level.isEmptyBlock(wall), "bank conflict " + wall);
                        level.setBlockAndUpdate(wall, Blocks.COBBLESTONE.defaultBlockState());
                    }
                    level.setBlockAndUpdate(lot.local(5, 1, depth), Blocks.WATER.defaultBlockState());
                }
            }
            houses.add(house);
        }

        var first = houses.getFirst();
        var wheel = first.lot.local(5, 2, 5);
        var original = level.getBlockState(wheel);
        int rpm = (tier == null ? 8 : 16) * (gear ? 2 : 1);
        h.startSequence()
            .thenWaitUntil(() -> {
                for (var house : houses) {
                    var toward = house.lot.forward().getCounterClockWise();
                    h.assertTrue(plan.ready(level, house.lot) && WorkshopFanDrive.safe(level, house.lot, family)
                        && house.fan.getSpeed() == rpm * toward.getAxisDirection().getStep()
                        && WorkshopDrive.issue(level, house.lot, family).isEmpty(),
                        "wrong current for " + house.lot.forward() + " at " + house.fan.getSpeed() + " RPM "
                            + plan.issue(level, house.lot) + " " + WorkshopDrive.issue(level, house.lot, family));
                    var hub = house.lot.local(5, 2, 5);
                    var source = (com.simibubi.create.content.kinetics.base.KineticBlockEntity) level.getBlockEntity(hub);
                    String guide = WorkshopDrive.direction(level, house.lot, plan);
                    h.assertTrue(guide.contains(source.getSpeed() > 0 ? "positive" : "negative")
                        && guide.contains("Blow " + toward.getName()), guide + " vs " + source.getSpeed());
                    if (hot) h.assertFalse(BlastHouse.hold(level, house.lot), "powered kiln interlock");
                    var network = house.fan.getOrCreateNetwork();
                    if (tier != null) {
                        var motor = (CompactWaterMillEntity) level.getBlockEntity(house.lot.local(5, 2, 5));
                        h.assertTrue(motor.driving() && network.sources.size() == 1 && network.sources.containsKey(motor)
                            && network.getActualCapacityOf(motor) == motor.availableBudget() && motor.selectedRpm() == 16
                            && house.fan.calculateStressApplied() * rpm == 2 * rpm, "wrong compact source or fan load");
                    } else h.assertTrue(level.getBlockEntity(house.lot.local(5, 2, 5)) instanceof WaterWheelBlockEntity motor
                        && HydraulicCommission.waterDriven(motor) && network.sources.size() == 1
                        && network.sources.containsKey(motor) && network.getActualCapacityOf(motor) == 256
                        && house.fan.calculateStressApplied() * rpm == 2 * rpm, "wrong wheel or fan load");
                }
            })
            .thenWaitUntil(() -> {
                for (var house : houses) {
                    var stack = house.depot.getHeldItem();
                    h.assertTrue(stack.is(result) && stack.getCount() == (hot ? 1 : 2)
                        && VillageSchematics.completed(house.depot, stage) == 1,
                        "expected one " + stage + " pass facing " + house.lot.forward() + ", saw " + stack);
                }
            })
            .thenExecute(() -> {
                for (var house : houses) {
                    if (hot) checkTimber(h, house.lot);
                    // Read the live guard before the cached current can rebuild.
                    var guard = hot ? house.depot.getBlockPos().above() : house.lot.local(2, 1, 3);
                    var old = level.getBlockState(guard);
                    level.removeBlock(guard, false);
                    h.assertFalse(WorkshopFanDrive.safe(level, house.lot, family), "missing hood or dam accepted");
                    if (hot) h.assertTrue(BlastHouse.hold(level, house.lot), "missing hood did not stop heat");
                    level.setBlockAndUpdate(guard, old);
                }
                if (tier != null) {
                    // Toggle the source without removing a configured part or changing the guard.
                    if (tier.sealed) reverse(h, wheel);
                    else level.setBlockAndUpdate(first.lot.local(5, 1, gear ? 6 : 4), Blocks.AIR.defaultBlockState());
                } else level.removeBlock(wheel, false);
            })
            .thenWaitUntil(() -> {
                if (tier != null && tier.sealed) {
                    String error = WorkshopTrial.check(level, first.lot, plan, false);
                    h.assertTrue(!WorkshopFanDrive.safe(level, first.lot, family) && error.contains("Reverse")
                        && error.contains(wheel.toShortString()), "reversed drive accepted " + error);
                } else h.assertTrue(first.fan.getSpeed() == 0 && !WorkshopFanDrive.safe(level, first.lot, family),
                    "stopped drive still signs");
                for (int i = 1; i < houses.size(); i++)
                    h.assertTrue(WorkshopFanDrive.safe(level, houses.get(i).lot, family), "neighbor lost its drive");
            })
            .thenExecute(() -> {
                if (tier == null) level.setBlockAndUpdate(wheel, original);
                else if (tier.sealed) reverse(h, wheel);
                else level.setBlockAndUpdate(first.lot.local(5, 1, gear ? 6 : 4), Blocks.WATER.defaultBlockState());
            })
            .thenWaitUntil(() -> h.assertTrue(WorkshopFanDrive.safe(level, first.lot, family), "drive failed to restart"))
            .thenExecute(() -> {
                if (hot) checkTimber(h, first.lot);
                h.assertTrue(VillageSchematics.completed(first.depot, stage) == 1 && first.depot.getHeldItem().is(result),
                    "restart reused a receipt or lost the output");
            })
            .thenSucceed();
    }

    private static WorkshopLot site(GameTestHelper h, VillageBlueprint family, Direction facing, int n) {
        var center = h.absolutePos(new BlockPos(6 + 11 * (n % 2), 1, 6 + 14 * (n / 2)));
        return WorkshopLot.of(family, center.relative(facing, -4).relative(facing.getClockWise(), -2), facing);
    }

    private static House dry(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan, Item input) {
        var level = h.getLevel();
        var family = plan.family();
        var corner = lot.ground();
        var facing = lot.forward();
        boolean hot = family == VillageBlueprint.BLAST_HOUSE;
        for (var cell : family.cells(corner.above(), facing)) level.setBlockAndUpdate(cell.pos(), cell.sample(false));
        var fan = (EncasedFanBlockEntity) level.getBlockEntity(lot.local(3, 1, 2));
        var depot = (DepotBlockEntity) level.getBlockEntity(lot.local(1, 1, 2));
        depot.setHeldItem(new ItemStack(input));
        for (var cell : plan.plan().oriented(facing)) {
            var pos = corner.offset(cell.offset());
            h.assertTrue(lot.bounds().isInside(pos), "drive exceeded the existing lot at " + pos);
            if (cell.matches(level, pos) || cell.sample().is(Blocks.WATER)) continue;
            h.assertTrue(level.isEmptyBlock(pos) || pos.equals(lot.drive(family)), "unexpected replacement at " + pos);
            level.setBlockAndUpdate(pos, cell.sample());
        }
        h.assertTrue(level.getBlockEntity(fan.getBlockPos()) == fan && level.getBlockEntity(depot.getBlockPos()) == depot
            && depot.getHeldItem().is(input) && !WorkshopFanDrive.safe(level, lot, family), "dry retrofit lost stock or ran");
        if (hot) {
            level.setBlockAndUpdate(lot.local(-1, 1, 2), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(lot.local(2, 5, 2), Blocks.OAK_PLANKS.defaultBlockState());
            checkTimber(h, lot);
        }
        return new House(lot, fan, depot);
    }

    @GameTest(template = "works_lot", batch = "workshop_turns", timeoutTicks = 700)
    public static void blastKeepsTheSpeedWhenTheTurnCorrectsTheAir(GameTestHelper h) {
        turns(h, VillageBlueprint.BLAST_HOUSE, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_turns", timeoutTicks = 700)
    public static void washKeepsTheSpeedWhenTheTurnCorrectsTheAir(GameTestHelper h) {
        turns(h, VillageBlueprint.WASH_HOUSE, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_turns", timeoutTicks = 700)
    public static void evenBlastDriveNeedsNoReversal(GameTestHelper h) {
        turns(h, VillageBlueprint.BLAST_HOUSE, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_shafts", timeoutTicks = 750)
    public static void poweredInvertedGearboxCorrectsTheStraightWashLine(GameTestHelper h) {
        straight(h, VillageBlueprint.WASH_HOUSE, true);
    }

    @GameTest(template = "works_lot", batch = "workshop_shafts", timeoutTicks = 750)
    public static void unpoweredInvertedGearshiftCorrectsTheStraightBlastLine(GameTestHelper h) {
        straight(h, VillageBlueprint.BLAST_HOUSE, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_shafts", timeoutTicks = 450)
    public static void straightGearboxDoesNotHideOverloadOrLostConnection(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.WASH_HOUSE;
        var plan = WorkshopPlan.of(family, 2, "water");
        var lot = site(h, family, Direction.SOUTH, 0);
        var house = dry(h, lot, plan, Items.FLINT);
        var shaft = lot.local(5, 2, 3);
        var speed = lot.local(5, 2, 4);
        level.setBlockAndUpdate(shaft, AllBlocks.GEARBOX.getDefaultState()
            .setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
        var installed = level.getBlockEntity(shaft);
        var cell = plan.oriented(lot).stream().filter(c -> lot.ground().offset(c.offset()).equals(shaft))
            .findFirst().orElseThrow();
        var turn = lot.local(5, 2, 2);
        // 8 × 32 RPM at 2 SU/RPM exceeds one ordinary wheel's 256 SU.
        level.setBlockAndUpdate(speed, CompoundGearboxContent.TIERS.get(4).get().defaultBlockState()
            .setValue(BlockStateProperties.FACING, Direction.NORTH));
        level.setBlockAndUpdate(lot.local(5, 1, 5), Blocks.WATER.defaultBlockState());
        h.startSequence().thenWaitUntil(() -> h.assertTrue(plan.ready(level, lot) && house.fan.isOverStressed()
                && WorkshopTrial.check(level, lot, plan, false).startsWith("Overloaded"), "missed overload"))
            .thenExecute(() -> level.removeBlock(speed, false))
            .thenWaitUntil(() -> h.assertTrue(house.fan.getSpeed() == 0 && plan.issue(level, lot).contains(speed.toShortString()),
                "missing connection accepted"))
            .thenExecute(() -> level.setBlockAndUpdate(speed, CompoundGearboxContent.TIERS.getFirst().get()
                .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH)))
            .thenWaitUntil(() -> workingTurn(h, List.of(house), plan, 16))
            .thenExecute(() -> {
                h.assertTrue(level.getBlockEntity(shaft) == installed, "repair replaced the other gearbox");
                level.removeBlock(turn, false);
                var input = (WaterWheelBlockEntity) level.getBlockEntity(lot.local(5, 2, 5));
                h.assertTrue(cell.matches(level, shaft) && WorkshopDrive.connectionIssue(level, shaft, cell, input)
                    .contains(turn.toShortString()), "powered input without the required output");
            }).thenSucceed();
    }

    private static void straight(GameTestHelper h, VillageBlueprint family, boolean box) {
        var level = h.getLevel();
        var plan = WorkshopPlan.of(family, 2, "water");
        var input = box ? BuiltInRegistries.ITEM.getOptional(Copperline.id("iron_fines")).orElseThrow() : Items.SAND;
        var result = box ? BuiltInRegistries.ITEM.getOptional(Copperline.id("washed_iron_grain")).orElseThrow() : Items.GLASS;
        var houses = new ArrayList<House>();
        for (var facing : Direction.Plane.HORIZONTAL) {
            var lot = site(h, family, facing, houses.size());
            houses.add(dry(h, lot, plan, input));
            level.setBlockAndUpdate(lot.local(5, 2, 4), CompoundGearboxContent.TIERS.getFirst().get()
                .defaultBlockState().setValue(BlockStateProperties.FACING, facing.getOpposite()));
            var pos = lot.local(5, 2, 3);
            var shift = (box ? ShiftTransmissionContent.INVERTED_GEARBOX : ShiftTransmissionContent.INVERTED).get();
            level.setBlockAndUpdate(pos, shift.defaultBlockState().setValue(BlockStateProperties.AXIS,
                box ? Direction.Axis.Y : facing.getAxis()));
            if (box) level.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(lot.local(5, 1, 5), Blocks.WATER.defaultBlockState());
        }
        h.startSequence().thenWaitUntil(() -> {
            for (var house : houses) {
                h.assertTrue(WorkshopFanDrive.safe(level, house.lot, family)
                    && house.depot.getHeldItem().is(result) && house.depot.getHeldItem().getCount() == (box ? 2 : 1)
                    && VillageSchematics.completed(house.depot, box ? "sluicing" : "blasting") == 1,
                    "waiting for real output " + house.lot.forward() + " " + house.fan.getSpeed());
            }
        }).thenExecute(() -> {
            workingTurn(h, houses, plan, 16);
            for (var house : houses) {
                var pos = house.lot.local(5, 2, 3);
                if (box) level.removeBlock(pos.above(), false);
                else level.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            }
        }).thenWaitUntil(() -> {
            for (var house : houses) {
                var lot = house.lot;
                var pos = lot.local(5, 2, 3);
                var issue = WorkshopTrial.check(level, lot, plan, false);
                var hint = WorkshopDrive.direction(level, lot, plan);
                var wheel = (WaterWheelBlockEntity) level.getBlockEntity(lot.local(5, 2, 5));
                h.assertTrue(plan.ready(level, lot) && issue.contains("Blow ") && issue.contains(pos.toShortString())
                    && issue.contains(box ? "Apply" : "Remove") && hint.contains(wheel.getSpeed() < 0 ? "positive" : "negative")
                    && !WorkshopFanDrive.safe(level, lot, family) && Math.abs(house.fan.getSpeed()) == 16,
                    "wrong flow should name the live shaft control " + issue + " " + hint);
                if (!box) h.assertTrue(BlastHouse.hold(level, lot), "kiln allowed reverse flow");
            }
        }).thenExecute(() -> {
            for (var house : houses) {
                var pos = house.lot.local(5, 3, 3);
                if (box) level.setBlockAndUpdate(pos, Blocks.REDSTONE_BLOCK.defaultBlockState());
                else level.removeBlock(pos, false);
            }
        }).thenWaitUntil(() -> workingTurn(h, houses, plan, 16)).thenSucceed();
    }

    // Leave the original water source untouched. Change only the corner, then its live signal.
    private static void turns(GameTestHelper h, VillageBlueprint family, boolean odd) {
        var level = h.getLevel();
        var plan = WorkshopPlan.of(family, 2, "water");
        boolean hot = family == VillageBlueprint.BLAST_HOUSE;
        var input = hot ? Items.SAND : BuiltInRegistries.ITEM.getOptional(Copperline.id("iron_fines")).orElseThrow();
        var result = hot ? Items.GLASS : BuiltInRegistries.ITEM.getOptional(Copperline.id("washed_iron_grain")).orElseThrow();
        var houses = new ArrayList<House>();
        for (var facing : Direction.Plane.HORIZONTAL) {
            var lot = site(h, family, facing, houses.size());
            houses.add(dry(h, lot, plan, input));
            level.setBlockAndUpdate(lot.local(5, 2, 4), CompoundGearboxContent.TIERS.get(odd ? 0 : 1).get()
                .defaultBlockState().setValue(BlockStateProperties.FACING, facing.getOpposite()));
            level.setBlockAndUpdate(lot.local(5, 1, 5), Blocks.WATER.defaultBlockState());
        }
        int rpm = odd ? 16 : 32;
        var seq = h.startSequence().thenWaitUntil(() -> {
            for (var house : houses) {
                var speed = rpm * house.lot.forward().getCounterClockWise().getAxisDirection().getStep();
                h.assertTrue(house.fan.getSpeed() == (odd ? -speed : speed)
                    && WorkshopFanDrive.safe(level, house.lot, family) != odd, "unexpected initial flow " + house.fan.getSpeed());
                if (odd) {
                    var problem = WorkshopTrial.check(level, house.lot, plan, false);
                    h.assertTrue(problem.contains("Blow " + house.lot.forward().getCounterClockWise().getName())
                        && problem.contains(house.lot.local(5, 2, 5).toShortString()), "reversed fan " + problem);
                }
            }
        });
        var inverted = ShiftTransmissionContent.INVERTED_GEARBOX.get();
        var normal = ShiftTransmissionContent.GEARBOX.get();
        var omni = ShiftTransmissionContent.OMNI_SHIFT.get();
        var fixed = ShiftTransmissionContent.OMNI.get();
        seq.thenExecute(() -> {
            for (var house : houses) {
                var pos = house.lot.local(5, 2, 2);
                level.setBlockAndUpdate(pos, inverted.defaultBlockState()
                    .setValue(BlockStateProperties.AXIS, house.lot.forward().getAxis()));
                var need = plan.issue(level, house.lot);
                h.assertTrue(need.contains(pos.toShortString()) && need.contains("X and Z"), "wrong face " + need);
                level.removeBlock(pos, false);
            }
        }).thenIdle(4).thenExecute(() -> {
            for (var house : houses) {
                var pos = house.lot.local(5, 2, 2);
                level.setBlockAndUpdate(pos, (odd ? inverted : fixed).defaultBlockState()
                    .setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
            }
        }).thenWaitUntil(() -> workingTurn(h, houses, plan, rpm))
            .thenWaitUntil(() -> {
                for (var house : houses) h.assertTrue(house.depot.getHeldItem().is(result)
                    && house.depot.getHeldItem().getCount() == (hot ? 1 : 2)
                    && VillageSchematics.completed(house.depot, hot ? "blasting" : "sluicing") == 1, "missing goods");
            });
        if (odd) {
            seq.thenExecute(() -> houses.forEach(x -> level.setBlockAndUpdate(x.lot.local(5, 3, 2),
                Blocks.REDSTONE_BLOCK.defaultBlockState()))).thenWaitUntil(() -> {
                for (var house : houses) {
                    var turn = house.lot.local(5, 2, 2);
                    String issue = WorkshopTrial.check(level, house.lot, plan, false);
                    h.assertTrue(level.getBlockState(turn).getValue(BlockStateProperties.POWERED)
                        && Math.abs(house.fan.getSpeed()) == rpm && !WorkshopFanDrive.safe(level, house.lot, family)
                        && issue.contains(turn.toShortString()) && issue.contains("signal"), "powered inversion " + issue);
                    if (hot) h.assertTrue(BlastHouse.hold(level, house.lot), "kiln ran backward");
                }
            }).thenExecute(() -> houses.forEach(x -> level.removeBlock(x.lot.local(5, 3, 2), false)))
                .thenWaitUntil(() -> workingTurn(h, houses, plan, rpm));
        }
        seq.thenExecute(() -> houses.forEach(x -> level.removeBlock(x.lot.local(5, 2, 2), false)))
            .thenIdle(4).thenExecute(() -> {
                for (int i = 0; i < houses.size(); i++) {
                    var pos = houses.get(i).lot.local(5, 2, 2);
                    level.setBlockAndUpdate(pos, (i % 2 == 0 ? normal : omni).defaultBlockState()
                        .setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
                    if (odd) level.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                }
            }).thenWaitUntil(() -> workingTurn(h, houses, plan, rpm)).thenSucceed();
    }

    private static void workingTurn(GameTestHelper h, List<House> houses, WorkshopPlan plan, int rpm) {
        var level = h.getLevel();
        for (var house : houses) {
            var lot = house.lot;
            var toward = lot.forward().getCounterClockWise();
            var turn = lot.local(5, 2, 2);
            String problem = WorkshopTrial.check(level, lot, plan, false);
            h.assertTrue(WorkshopFanDrive.safe(level, lot, plan.family())
                && house.fan.getSpeed() == rpm * toward.getAxisDirection().getStep() && problem.isEmpty(),
                lot.forward() + " at " + house.fan.getSpeed() + " RPM, safe="
                    + WorkshopFanDrive.safe(level, lot, plan.family()) + " " + problem);
            var source = (WaterWheelBlockEntity) level.getBlockEntity(lot.local(5, 2, 5));
            String guide = WorkshopDrive.direction(level, lot, plan);
            h.assertTrue(guide.contains(source.getSpeed() > 0 ? "positive" : "negative"), guide);
            var later = WorkshopPlan.of(plan.family(), 5, WorkshopPlan.specialty(plan.family()));
            var row = WaterMillPlan.survey(level, lot, later).stream().map(net.minecraft.nbt.CompoundTag.class::cast)
                .filter(c -> lot.local(c.getInt("X"), c.getInt("Y"), c.getInt("Z")).equals(turn)).findFirst().orElseThrow();
            h.assertTrue("keep".equals(row.getString("State")) && !row.contains("Item") && !row.contains("ItemKey"),
                "billed the gearbox again " + row);
        }
    }

    private static void reverse(GameTestHelper h, BlockPos wheel) {
        var mill = (CompactWaterMillEntity) h.getLevel().getBlockEntity(wheel);
        mill.setReversed(!mill.reversed());
    }

    private static void checkTimber(GameTestHelper h, WorkshopLot lot) {
        var level = h.getLevel();
        h.assertTrue(level.getBlockState(lot.local(-1, 1, 2)).is(Blocks.OAK_PLANKS)
            && level.getBlockState(lot.local(2, 5, 2)).is(Blocks.OAK_PLANKS), "wall or overhang damaged");
        for (var pos : BlockPos.betweenClosed(lot.local(-1, 0, 0), lot.local(6, 5, 6))) {
            if (level.getFluidState(pos).is(FluidTags.LAVA) || level.getBlockState(pos).is(BlockTags.FIRE))
                h.fail("uncontained heat at " + pos);
        }
    }
}
