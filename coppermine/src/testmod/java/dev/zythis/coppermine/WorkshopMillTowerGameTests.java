package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Run the high dry line, retain its actual fines and extend it downward without replacing a machine. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopMillTowerGameTests {
    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 3600)
    public static void oreTowerAddsWashingBelowItsRunningThreePassMill(GameTestHelper h) {
        trial(h, Direction.EAST, false);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 3600)
    public static void crusherTowerAddsWashingBelowItsRunningRolls(GameTestHelper h) {
        trial(h, Direction.NORTH, true);
    }

    private static void extend(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan) {
        var level = h.getLevel();
        var cells = plan.plan().oriented(lot.forward());
        for (var cell : cells) {
            var at = lot.ground().offset(cell.offset());
            h.assertTrue(lot.bounds().isInside(at), "tower outside its lot at " + at);
            if (cell.matches(level, at) || cell.symbol() == 'U' || cell.symbol() == 'f') continue;
            h.assertTrue(level.getBlockState(at).isAir(), "upgrade would displace a block at " + at);
            level.setBlockAndUpdate(at, cell.sample());
            if (level.getBlockEntity(at) instanceof CompactWaterMillEntity drive)
                h.assertTrue(drive.setSelectedRpm(64), "cannot commission tower drive at " + at);
        }
        for (var cell : cells) if (cell.symbol() == 'U') {
            var at = lot.ground().offset(cell.offset());
            if (level.getBlockState(at).isAir()) level.setBlockAndUpdate(at, cell.sample());
        }
    }

    private static void producing(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan, Map<String, Long> baseline) {
        var level = h.getLevel();
        h.assertTrue(plan.ready(level, lot), "waiting for the complete mill and service ladder");
        String fault = WorkshopMillTower.check(level, lot, plan.branch().equals("crusher"), plan.stage() == 5);
        h.assertTrue(fault.isEmpty(), fault);
        for (var proof : plan.proofs()) {
            var machine = level.getBlockEntity(proof.at(lot));
            h.assertTrue(VillageSchematics.completed(machine, proof.activity()) > baseline.getOrDefault(proof.activity(), 0L),
                "waiting for fresh " + proof.activity() + " at " + proof.at(lot));
        }
    }

    private static ItemStack fines(String metal) {
        return new ItemStack(BuiltInRegistries.ITEM.get(Copperline.id(metal + "_fines")));
    }

    private static void trial(GameTestHelper h, Direction facing, boolean crushing) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(VillageBlueprint.MILL_HOUSE, h.absolutePos(new BlockPos(11, 1, 12)), facing);
        var dry = WorkshopPlan.of(VillageBlueprint.MILL_HOUSE, 4, crushing ? "crusher" : "ore");
        var wet = WorkshopPlan.of(VillageBlueprint.MILL_HOUSE, 5, dry.branch());
        var baseline = new HashMap<String, Long>();
        extend(h, lot, dry);
        var mill = (MillstoneBlockEntity) level.getBlockEntity(lot.local(1, 2, 2));
        var column = (MillingColumnEntity) level.getBlockEntity(lot.local(5, 11, 5));
        var staging = (BarrelBlockEntity) level.getBlockEntity(lot.local(5, 7, 5));
        if (crushing) column.setOrder(MillingColumnEntity.GRAVEL);
        staging.setItem(26, new ItemStack(Items.DIAMOND, 3));
        h.startSequence()
            .thenWaitUntil(() -> {
                producing(h, lot, dry, baseline);
                h.assertTrue(MillTrial.powered(mill, lot), "the original wheel must still drive the millstone");
                h.assertTrue(staging.countItem(fines("iron").getItem()) > 0, "no iron fines reached the staging barrel");
            })
            .thenExecute(() -> {
                for (var proof : dry.proofs())
                    baseline.put(proof.activity(), VillageSchematics.completed(level.getBlockEntity(proof.at(lot)), proof.activity()));
                column.setOrder(crushing ? 3 : MillingColumnEntity.GRAVEL);
                h.assertFalse(WorkshopMillTower.check(level, lot, crushing, false).isEmpty(), "wrong branch setting accepted");
                column.setOrder(crushing ? MillingColumnEntity.GRAVEL : 3);
                extend(h, lot, wet);
                h.assertTrue(staging == level.getBlockEntity(lot.local(5, 7, 5)) && staging.countItem(fines("iron").getItem()) > 0,
                    "extension lost the dry line's product");
                var washer = (HydraulicWashingChamberEntity) level.getBlockEntity(lot.local(5, 5, 5));
                var chute = (PrecisionExtractorEntity) level.getBlockEntity(lot.local(5, 6, 5));
                washer.tank().fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE);
                chute.policy.ghosts[0] = fines("iron");
                if (crushing) {
                    chute.policy.ghosts[1] = fines("copper");
                    chute.policy.ghosts[2] = fines("zinc");
                }
                chute.policy.amount = 8;
                chute.changed();
                var fuel = (BarrelBlockEntity) level.getBlockEntity(lot.local(6, 4, 5));
                fuel.setItem(0, new ItemStack(Items.CHARCOAL, 8));
            })
            .thenWaitUntil(() -> {
                producing(h, lot, wet, baseline);
                var output = (BarrelBlockEntity) level.getBlockEntity(lot.local(5, 1, 5));
                h.assertTrue(output.countItem(Items.IRON_NUGGET) > 0, "no smelted metal reached the final barrel");
            })
            .thenExecute(() -> {
                h.assertTrue(MillTrial.powered(mill, lot) && level.getBlockEntity(lot.local(5, 11, 5)) == column
                    && staging.countItem(Items.DIAMOND) == 3, "extension changed the drive, column or retained cargo");
                var chute = (PrecisionExtractorEntity) level.getBlockEntity(lot.local(5, 6, 5));
                chute.policy.ghosts[0] = ItemStack.EMPTY;
                h.assertFalse(WorkshopMillTower.check(level, lot, crushing, true).isEmpty(), "missing filter accepted");
                h.assertTrue(level.getBlockState(lot.local(4, 13, 6)).is(Blocks.LADDER), "top ladder broke");
                level.setBlockAndUpdate(lot.local(5, 13, 6), Blocks.STONE.defaultBlockState());
                h.assertFalse(wet.ready(level, lot), "blocked landing passed inspection");
            }).thenSucceed();
    }
}
