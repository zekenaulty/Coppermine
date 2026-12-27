package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SteamReserveGameTests {
    private static final String BATCH = "steam_reserve";
    private static final BlockPos AT = new BlockPos(2, 2, 2);

    private static InsulatedThermalCellEntity install(GameTestHelper h, boolean reinforced) {
        h.setBlock(AT, (reinforced ? SolarThermalContent.REINFORCED_CELL : SolarThermalContent.THERMAL_CELL).get());
        return (InsulatedThermalCellEntity) h.getBlockEntity(AT);
    }

    private static FluidStack water(int amount) {
        return new FluidStack(Fluids.WATER, amount);
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void aPartialBatchCannotSpendHeatOrLoseFeed(GameTestHelper h) {
        var cell = install(h, true);
        var reserve = new SteamReserve(cell);
        var marked = water(400);
        marked.set(DataComponents.CUSTOM_NAME, Component.literal("Test carrier"));
        h.assertTrue(reserve.fill(marked, EXECUTE) == 0
                && reserve.fill(new FluidStack(Fluids.LAVA, 400), EXECUTE) == 0
                && reserve.fill(water(9000), SIMULATE) == 8000 && reserve.water() == 0, "foreign water or paid probe");
        cell.setStoredJoules(12_000);
        for (int n : new int[]{49, 149, 399}) {
            reserve.fill(water(n - reserve.water()), EXECUTE);
            var tier = n == 49 ? SMOULDERING : n == 149 ? KINDLED : SEETHING;
            h.assertTrue(reserve.charge(tier, EXECUTE) == 0 && reserve.water() == n
                    && cell.storedJoules() == 12_000 && reserve.steam() == 0, "short by one at " + n);
            reserve.fill(water(1), EXECUTE);
            h.assertTrue(reserve.charge(tier, SIMULATE) == n + 1 && reserve.steam() == 0
                    && cell.storedJoules() == 12_000 && reserve.water() == n + 1, "quote at " + (n + 1));
        }
        cell.setStoredJoules(11_999);
        h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 0 && cell.storedJoules() == 11_999, "short one joule");
        cell.insertJoules(1);
        h.setBlock(AT.above(), Blocks.REDSTONE_BLOCK);
        h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 0, "held cell was used");
        h.setBlock(AT.above(), Blocks.AIR);
        h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 400 && reserve.water() == 0
                && reserve.steam() == 400 && cell.storedJoules() == 0, "full batch did not settle");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 65)
    public static void oneCartridgePaysOnlyOnceThroughAnIsolatedCell(GameTestHelper h) {
        var cell = install(h, false);
        h.setBlock(AT.east(), SolarThermalContent.CONDUIT.get());
        h.setBlock(AT.east(2), CompactReactorContent.BLOCK.get());
        var core = (CompactReactorEntity) h.getBlockEntity(AT.east(2));
        core.port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get()), false);
        var reserve = new SteamReserve(cell);
        reserve.fill(water(1_000), EXECUTE);
        core.setEnabled(true);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(cell.storedJoules() > 0, "awaiting a real charge"))
                .thenExecute(() -> {
                    core.setEnabled(false);
                    h.assertTrue(cell.storedJoules() == 12_000 && core.remaining() == 11_988_000
                            && core.port.getStackInSlot(1).getCount() == 1, "expected one 24 kW delivery");
                    h.assertTrue(reserve.charge(KINDLED, EXECUTE) == 0, "second tap on a connected cell");
                    h.setBlock(AT.east(), Blocks.AIR);
                }).thenIdle(10).thenExecute(() -> {
                    long available = cell.storedJoules();
                    h.assertTrue(available == 12_000 - cell.standbyLossJoules(), "unexpected idle balance " + available);
                    h.assertTrue(reserve.charge(SEETHING, SIMULATE) == 0, "normal cell exceeded its rating");
                    h.assertTrue(reserve.charge(KINDLED, EXECUTE) == 150, "no Kindled batch");
                    SolarThermalNetwork.inspect(h.getLevel(), cell.getBlockPos());
                    h.assertTrue(reserve.charge(KINDLED, EXECUTE) == 0 && cell.storedJoules() == available - 4500
                            && reserve.water() == 850 && reserve.steam() == 150, "double debit on inspection");
                    var drive = SteamTrialDrive.place(h.getLevel(), h.absolutePos(AT.south(2)));
                    h.assertTrue(reserve.supply(500, drive::fill) == 150 && reserve.steam() == 0, "transfer lost stock");
                    drive.arm(true);
                }).thenIdle(12).thenExecute(() -> {
                    var drive = (SteamTrialDrive.Drive) h.getBlockEntity(AT.south(2));
                    h.assertTrue(drive.spent() == 140 && drive.remaining() == 10 && drive.getGeneratedSpeed() == 0,
                            "incomplete tick was spent or generated motion");
                    h.assertTrue(core.remaining() == 11_988_000 && core.xp() == 0 && reserve.water() == 850,
                            "isolated drive opened or completed fuel");
                    drive.arm(false);
                }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 270)
    public static void twentyBatchesStopAtOneTankAndResumeAfterExactSpace(GameTestHelper h) {
        var cell = install(h, true);
        var reserve = new SteamReserve(cell);
        cell.setStoredJoules(300_000);
        h.assertTrue(reserve.fill(water(9_000), EXECUTE) == 8_000, "inlet overfilled");
        var sequence = h.startSequence();
        for (int i = 1; i <= 20; ++i) {
            int expected = 400 * i;
            sequence.thenIdle(10).thenExecute(() -> {
                long before = cell.storedJoules();
                h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 400 && reserve.steam() == expected
                        && reserve.water() == 8_000 - expected && before - cell.storedJoules() == 12_000,
                        "wrong thermal or water debit at " + expected);
            });
        }
        sequence.thenIdle(10).thenExecute(() -> {
            reserve.fill(water(1_000), EXECUTE);
            long before = cell.storedJoules();
            h.assertTrue(reserve.charge(SMOULDERING, EXECUTE) == 0 && reserve.steam() == 8_000,
                    "full outlet still charging");
            h.assertTrue(reserve.supply(8_000, offered -> 0) == 0 && reserve.steam() == 8_000,
                    "late refusal lost output");
            h.assertTrue(reserve.supply(200, offered -> 149) == 149 && reserve.charge(KINDLED, EXECUTE) == 0
                    && reserve.water() == 1_000 && cell.storedJoules() == before, "partial receipt opened a full batch");
            // A smaller batch would fit now. Only the transfer guard can refuse it during payment.
            h.assertTrue(reserve.charge(SMOULDERING, SIMULATE) == 50, "missing headroom for the nested attempt");
            h.assertTrue(reserve.supply(1, offered -> {
                h.assertTrue(reserve.supply(500, n -> n) == 0 && reserve.charge(SMOULDERING, EXECUTE) == 0
                        && reserve.fill(water(1), EXECUTE) == 0, "nested transfer, payment or fill");
                return offered;
            }) == 1 && reserve.charge(KINDLED, EXECUTE) == 150
                    && reserve.steam() == 8_000 && reserve.water() == 850 && cell.storedJoules() == before - 4500,
                    "exact headroom did not restart");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void replacingTheCellRetiresTheOldHeatSource(GameTestHelper h) {
        var cell = install(h, false);
        cell.setStoredJoules(24_000);
        var reserve = new SteamReserve(cell);
        reserve.fill(water(1_000), EXECUTE);
        h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 0 && reserve.charge(SMOULDERING, SIMULATE) == 50,
                "cell discharge rate ignored");
        h.setBlock(AT, Blocks.AIR);
        var replacement = install(h, false);
        replacement.setStoredJoules(24_000);
        h.assertTrue(reserve.charge(SMOULDERING, EXECUTE) == 0 && reserve.water() == 1_000 && reserve.steam() == 0
                && replacement.storedJoules() == 24_000, "stale link charged a replacement cell");
        h.succeed();
    }
}
