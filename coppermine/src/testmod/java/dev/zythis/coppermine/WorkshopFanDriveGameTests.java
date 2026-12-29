package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.ArrayList;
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
        var level = h.getLevel();
        boolean hot = family == VillageBlueprint.BLAST_HOUSE;
        String stage = hot ? "blasting" : "sluicing";
        var input = hot ? Items.SAND : BuiltInRegistries.ITEM.getOptional(Copperline.id("iron_fines")).orElseThrow();
        var result = hot ? Items.GLASS : BuiltInRegistries.ITEM.getOptional(Copperline.id("washed_iron_grain")).orElseThrow();
        var plan = WorkshopPlan.of(family, 2, "water");
        var houses = new ArrayList<House>();
        for (var facing : Direction.Plane.HORIZONTAL) {
            int n = houses.size();
            var center = h.absolutePos(new BlockPos(6 + 11 * (n % 2), 1, 6 + 14 * (n / 2)));
            var corner = center.relative(facing, -4).relative(facing.getClockWise(), -2);
            var lot = WorkshopLot.of(family, corner, facing);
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
            level.setBlockAndUpdate(lot.local(5, 1, 5), Blocks.WATER.defaultBlockState());
            houses.add(new House(lot, fan, depot));
        }

        var first = houses.getFirst();
        var wheel = first.lot.local(5, 2, 5);
        var original = level.getBlockState(wheel);
        h.startSequence()
            .thenWaitUntil(() -> {
                for (var house : houses) {
                    var toward = house.lot.forward().getCounterClockWise();
                    h.assertTrue(plan.ready(level, house.lot) && WorkshopFanDrive.safe(level, house.lot, family)
                        && house.fan.getSpeed() == 8 * toward.getAxisDirection().getStep(),
                        "wrong current for " + house.lot.forward() + " at " + house.fan.getSpeed() + " RPM");
                    var network = house.fan.getOrCreateNetwork();
                    h.assertTrue(level.getBlockEntity(house.lot.local(5, 2, 5)) instanceof WaterWheelBlockEntity motor
                        && HydraulicCommission.waterDriven(motor) && network.sources.size() == 1
                        && network.sources.containsKey(motor) && network.getActualCapacityOf(motor) == 256
                        && house.fan.calculateStressApplied() * 8 == 16, "expected a local wheel and 16 SU of fan load");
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
                    level.setBlockAndUpdate(guard, old);
                }
                level.removeBlock(wheel, false);
            })
            .thenWaitUntil(() -> {
                h.assertTrue(first.fan.getSpeed() == 0 && !WorkshopFanDrive.safe(level, first.lot, family),
                    "stopped drive still signs");
                for (int i = 1; i < houses.size(); i++)
                    h.assertTrue(WorkshopFanDrive.safe(level, houses.get(i).lot, family), "neighbor lost its drive");
            })
            .thenExecute(() -> level.setBlockAndUpdate(wheel, original))
            .thenWaitUntil(() -> h.assertTrue(WorkshopFanDrive.safe(level, first.lot, family), "drive failed to restart"))
            .thenExecute(() -> {
                if (hot) checkTimber(h, first.lot);
                h.assertTrue(VillageSchematics.completed(first.depot, stage) == 1 && first.depot.getHeldItem().is(result),
                    "restart reused a receipt or lost the output");
            })
            .thenSucceed();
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
