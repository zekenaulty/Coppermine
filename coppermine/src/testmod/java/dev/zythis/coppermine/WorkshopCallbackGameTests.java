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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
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
}
