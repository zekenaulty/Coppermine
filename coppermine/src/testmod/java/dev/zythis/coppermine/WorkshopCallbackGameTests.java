package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.WorkshopBenchmarkGameTests.shop;

import dev.zythis.coppermine.WorkshopBenchmarkGameTests.Shop;
import java.util.function.Consumer;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A machine turning on can cause its own workshop to change before its tick returns. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopCallbackGameTests {
    private static void removeHoodOnStart(Shop s, BlockEntity machine, BooleanProperty on, Runnable tick) {
        var level = s.h.getLevel();
        var hood = s.lot.local(1, 2, 2);
        var guard = level.getBlockState(hood);
        s.h.assertTrue(WorkshopSpecialists.active(machine) && !machine.getBlockState().getValue(on),
            "expected an idle machine in a complete smeltery");
        boolean[] fired = {false};
        Consumer<NeighborNotifyEvent> listener = event -> {
            if (fired[0] || event.getLevel() != level || !event.getPos().equals(machine.getBlockPos())
                    || level.getBlockEntity(event.getPos()) != machine || !event.getState().getValue(on)) return;
            fired[0] = true;
            level.setBlockAndUpdate(hood, Blocks.AIR.defaultBlockState());
        };
        // Register only for this one synchronous machine tick, including on assertion failure.
        NeoForge.EVENT_BUS.addListener(listener);
        try {
            tick.run();
            s.h.assertTrue(fired[0] && level.isEmptyBlock(hood) && !WorkshopSpecialists.active(machine),
                "the start notification must invalidate the specialist during this tick");
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
            if (fired[0]) level.setBlockAndUpdate(hood, guard);
        }
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void washerLosesSpecialistDuringActiveNotification(GameTestHelper h) {
        var s = shop(h, VillageBlueprint.BLAST_HOUSE, "smeltery");
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            s.feed(1);
            removeHoodOnStart(s, s.washer, FanModuleBlock.ACTIVE, s.washer::tick);
            var work = s.washer.workingStack();
            h.assertTrue(work.is(item("coppermine:iron_fines_pile")) && work.getCount() == 1
                    && s.washer.remainingExposures() >= HydraulicWashingChamberEntity.requiredExposures(1) - 4
                    && s.washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                    && VillageSchematics.completed(s.washer, "washing") == 0,
                "the unguarded washer spent more than one ordinary tick or released the charge");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void kilnLosesSpecialistDuringIgnitionNotification(GameTestHelper h) {
        var s = shop(h, VillageBlueprint.BLAST_HOUSE, "smeltery");
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            var kiln = s.kiln;
            var metal = item("coppermine:washed_iron_grain_pile");
            var fuel = new ItemStack(Items.CHARCOAL);
            int credit = fuel.getBurnTime(RecipeType.SMELTING);
            h.assertTrue(kiln.deposit(IntegratedKilnEntity.INTAKE, new ItemStack(metal, 8)) == 8
                    && kiln.deposit(IntegratedKilnEntity.FUEL, fuel) == 1, "failed to load kiln");
            removeHoodOnStart(s, kiln, AbstractFurnaceBlock.LIT,
                () -> IntegratedKilnEntity.tick(h.getLevel(), kiln.getBlockPos(), kiln.getBlockState(), kiln));
            int left = s.charcoal() * credit + kiln.furnaceData(0);
            h.assertTrue(kiln.countItem(metal) == 8 && kiln.furnaceData(2) <= 1
                    && left >= credit - 1 && left <= credit && VillageSchematics.completed(kiln, "smelting") == 0
                    && kiln.countItem(Items.IRON_INGOT) == 0 && s.collection.isEmpty() && s.output.isEmpty(),
                "the unguarded kiln took bulk heat, advanced extra work or released metal");
        }).thenSucceed();
    }

    /** One whole scheduled turn, including the arm's extra stage turns. */
    private static void turn(net.minecraft.server.level.ServerLevel world, CopperlineConduitEntity feeder, int time) {
        feeder.port(ConduitDomain.ITEM, Direction.UP).schedule.pull(world, feeder, Direction.UP, time);
        for (int i = 0; i < 5; i++)
            feeder.port(ConduitDomain.ITEM, Direction.UP).schedule.extra(world, feeder, Direction.UP, time + i);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void assayLosesStackFeedWhenACatchTurnsDuringBarrelDebit(GameTestHelper h) {
        var s = shop(h, VillageBlueprint.WASH_HOUSE, "assay");
        var world = h.getLevel();
        var upright = Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
        var metal = s.lot.local(2, 5, 6);
        world.setBlockAndUpdate(metal, upright);
        world.setBlockAndUpdate(s.lot.local(1, 5, 7), upright);
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            var top = s.lot.local(1, 7, 6);
            var feeder = (CopperlineConduitEntity) world.getBlockEntity(top.below());
            var fines = item("coppermine:iron_fines_pile");
            // Only this barrel reacts to its own debit, between the two legs of the transfer.
            var supply = new BarrelBlockEntity(top, world.getBlockState(top)) {
                boolean armed;
                @Override public void setChanged() {
                    super.setChanged();
                    if (!armed || !isEmpty()) return;
                    armed = false;
                    world.setBlockAndUpdate(metal, upright.setValue(BarrelBlock.FACING, Direction.NORTH));
                }
            };
            world.removeBlockEntity(top);
            world.setBlockEntity(supply);
            supply.setItem(0, new ItemStack(fines, 8));
            supply.armed = true;
            var pull = feeder.port(ConduitDomain.ITEM, Direction.UP);
            ConduitTransfer.items(world, feeder, Direction.UP, pull);
            var inlet = s.washer.itemPort(Direction.UP);
            h.assertTrue(!supply.armed && WorkshopSpecialists.active(s.washer)
                    && world.getBlockState(metal).getValue(BarrelBlock.FACING) == Direction.NORTH,
                "expected just the optional catch to turn on the supply debit");
            h.assertTrue(supply.countItem(fines) == 8 && inlet.getStackInSlot(0).isEmpty()
                    && s.washer.workingStack().isEmpty() && VillageSchematics.completed(s.washer, "washing") == 0,
                "rack turned during debit. Source=" + supply.countItem(fines) + " inlet=" + inlet.getStackInSlot(0).getCount());
            ConduitTransfer.items(world, feeder, Direction.UP, pull);
            h.assertTrue(supply.countItem(fines) == 7 && inlet.getStackInSlot(0).is(fines)
                    && inlet.getStackInSlot(0).getCount() == 1, "ordinary feed did not resume one at a time");
            // Four extraction stages buy no extra fallback feed, on a refused debit or on the next scheduled pull.
            pull.speed = ConduitPort.ITEM_RATES.length - 1;
            feeder.portsChanged();
            feeder.hardwareChanged(feeder.hardware().with(
                new ConduitHardware.Key(Direction.UP, ConduitDomain.ITEM, pull.extractChannel), 4));
            world.setBlockAndUpdate(metal, upright);
            supply.setItem(0, new ItemStack(fines, 8));
            supply.armed = true;
            turn(world, feeder, 0);
            int refused = supply.countItem(fines), caught = s.washer.itemPort(Direction.UP).getStackInSlot(0).getCount();
            turn(world, feeder, 5);
            int left = supply.countItem(fines), fed = s.washer.itemPort(Direction.UP).getStackInSlot(0).getCount();
            com.mojang.logging.LogUtils.getLogger().info("WASH_FALLBACK stages=4 refused source={} inlet={} retry source={} inlet={}",
                refused, caught, left, fed);
            h.assertTrue(!supply.armed && refused == 8 && caught == 1 && left == 7 && fed == 2,
                "stages multiplied the single feed. refused " + refused + "+" + caught + " retry " + left + "+" + fed);
            // With the rack upright again, the same four stages move commissioned bulk until the inlet is full.
            world.setBlockAndUpdate(metal, upright);
            turn(world, feeder, 10);
            int rest = supply.countItem(fines), whole = s.washer.itemPort(Direction.UP).getStackInSlot(0).getCount();
            supply.setItem(0, new ItemStack(fines, 64));
            supply.setItem(1, new ItemStack(fines, 64));
            turn(world, feeder, 15);
            int spare = supply.countItem(fines), full = s.washer.itemPort(Direction.UP).getStackInSlot(0).getCount();
            h.assertTrue(rest == 0 && whole == 9 && spare == 73 && full == 64,
                "complete rack lost bulk intake " + rest + "+" + whole + " then " + spare + "+" + full);
        }).thenSucceed();
    }
}
