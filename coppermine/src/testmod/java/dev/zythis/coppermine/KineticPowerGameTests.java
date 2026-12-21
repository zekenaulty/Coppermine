package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.base.RotatedPillarKineticBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** FE generators also turn shafts, and water dynamos make FE beside their rotation. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class KineticPowerGameTests {
    private static void shaftBelow(GameTestHelper h, BlockPos local) {
        h.setBlock(local, AllBlocks.SHAFT.get().defaultBlockState().setValue(RotatedPillarKineticBlock.AXIS, Direction.Axis.Y));
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void aGlowstoneCoreGeneratorTurnsTheShaftBelowIt(GameTestHelper h) {
        shaftBelow(h, new BlockPos(3, 1, 3));
        h.setBlock(new BlockPos(3, 2, 3), PowerContent.GLOWSTONE_GENERATORS.get(1).get());
        var gen = (PowerGeneratorEntity) h.getBlockEntity(new BlockPos(3, 2, 3));
        h.succeedWhen(() -> {
            var shaft = (KineticBlockEntity) h.getBlockEntity(new BlockPos(3, 1, 3));
            h.assertTrue(Math.abs(shaft.getSpeed()) == PowerGeneratorEntity.RPM, "the shaft turns at " + shaft.getSpeed());
            int su = PowerContent.GLOWSTONE_FE * 4 * PowerGeneratorEntity.SU_PER_FE;
            h.assertTrue(gen.rotationSu() == su && Math.round(gen.calculateAddedStressCapacity() * PowerGeneratorEntity.RPM) == su,
                    "capacity " + gen.rotationSu() + " expected " + su);
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aRoofedSolarGeneratorTurnsNothing(GameTestHelper h) {
        shaftBelow(h, new BlockPos(3, 1, 3));
        h.setBlock(new BlockPos(3, 2, 3), PowerContent.SOLAR_GENERATORS.get(0).get());
        h.setBlock(new BlockPos(3, 4, 3), net.minecraft.world.level.block.Blocks.STONE);
        h.runAfterDelay(40, () -> {
            var shaft = (KineticBlockEntity) h.getBlockEntity(new BlockPos(3, 1, 3));
            h.assertTrue(shaft.getSpeed() == 0, "a dark panel turned the shaft at " + shaft.getSpeed());
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void aSealedWaterDynamoTurnsAndChargesABattery(GameTestHelper h) {
        var tier = WaterMillTier.ADVANCED_COMPACT;
        var block = WaterMillContent.DYNAMOS.get(tier.ordinal()).get();
        h.assertTrue(block.dynamo && block.tier == tier, "the dynamo list is out of tier order");
        h.setBlock(new BlockPos(3, 1, 3), block.defaultBlockState().setValue(CompactWaterMillBlock.HORIZONTAL_AXIS, Direction.Axis.Z));
        h.setBlock(new BlockPos(4, 1, 3), PowerContent.BATTERIES.get(0).get());
        var mill = (CompactWaterMillEntity) h.getBlockEntity(new BlockPos(3, 1, 3));
        var cell = (PowerBatteryEntity) h.getBlockEntity(new BlockPos(4, 1, 3));
        h.succeedWhen(() -> {
            h.assertTrue(mill.getSpeed() != 0, "the dynamo is not turning");
            int fe = CompactWaterMillEntity.fePerTick(tier);
            h.assertTrue(fe == 128 && mill.lastFe() == fe, "dynamo makes " + mill.lastFe() + " FE/t, expected 128");
            h.assertTrue(cell.energy() >= fe * 20, "the battery holds only " + cell.energy());
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aPlainMillMakesNoPowerAndRefineryRacksRefuseDynamos(GameTestHelper h) {
        h.setBlock(new BlockPos(3, 1, 3), WaterMillContent.ADVANCED_COMPACT.get());
        var mill = (CompactWaterMillEntity) h.getBlockEntity(new BlockPos(3, 1, 3));
        h.assertTrue(!mill.dynamo() && h.getLevel().getCapability(net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK,
                h.absolutePos(new BlockPos(3, 1, 3)), Direction.EAST) == null, "a plain mill offered FE");
        h.assertTrue(RefineryEngines.tier(new ItemStack(WaterMillContent.DYNAMOS.get(2).get())) < 0, "a refinery rack took a dynamo as a plain mill");
        h.assertTrue(RefineryEngines.tier(new ItemStack(WaterMillContent.ADVANCED_COMPACT.get())) >= 0, "a refinery rack refused a plain mill");
        h.succeed();
    }
}
