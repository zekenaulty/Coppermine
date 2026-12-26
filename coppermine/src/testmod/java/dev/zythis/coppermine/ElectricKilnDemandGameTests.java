package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.List;
import java.util.Locale;
import java.util.function.IntSupplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import org.slf4j.Logger;

/** All lines run in parallel. Only the ordinary world tick drives the sources and kiln. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ElectricKilnDemandGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String BATCH = "electric_kiln_demand";
    private static final BlockPos AT = new BlockPos(5, 2, 3);
    private static final int PRICE = 64;

    private enum Supply { GLOW_WIRE, TWIN_DIRECT, DYNAMO_CONDUIT, BATTERY_PAIRED }

    // Observe generation and the source buffer independently of the heater's debit.
    private static final class Meter {
        final IEnergyStorage store;
        final IntSupplier generation;
        int previous;

        Meter(IEnergyStorage store, IntSupplier generation) {
            this.store = store;
            this.generation = generation;
            previous = store.getEnergyStored();
        }

        int delivered() {
            int available = Math.min(store.getMaxEnergyStored(), previous + generation.getAsInt());
            previous = store.getEnergyStored();
            return available - previous;
        }
    }

    private static Meter glow(GameTestHelper h, BlockPos at) {
        h.setBlock(at, PowerContent.GLOWSTONE_GENERATORS.getFirst().get());
        var core = (PowerGeneratorEntity) h.getBlockEntity(at);
        return new Meter(core.port, core::lastOutput);
    }

    private static List<Meter> sources(GameTestHelper h, Supply supply) {
        return switch (supply) {
            case GLOW_WIRE -> {
                h.setBlock(AT.west().below(), Blocks.STONE);
                h.setBlock(AT.west(), LightingContent.WIRE.get());
                yield List.of(glow(h, AT.west(2)));
            }
            case TWIN_DIRECT -> List.of(glow(h, AT.west()), glow(h, AT.east()));
            case DYNAMO_CONDUIT -> {
                h.setBlock(AT.west(), SolarThermalContent.CONDUIT.get());
                h.setBlock(AT.west(2), WaterMillContent.DYNAMOS.get(WaterMillTier.ADVANCED_COMPACT.ordinal()).get());
                var dynamo = (CompactWaterMillEntity) h.getBlockEntity(AT.west(2));
                yield List.of(new Meter(dynamo.port, dynamo::lastFe));
            }
            case BATTERY_PAIRED -> {
                h.setBlock(AT.west(), SolarThermalContent.REMOTE.get());
                h.setBlock(AT.west(3), SolarThermalContent.REMOTE.get());
                RemotePair.connect(h.getLevel(), h.getBlockEntity(AT.west()), h.getBlockEntity(AT.west(3)), true);
                h.setBlock(AT.west(4), PowerContent.BATTERIES.get(1).get());
                var cell = (PowerBatteryEntity) h.getBlockEntity(AT.west(4));
                cell.setEnergy(cell.capacity());
                yield List.of(new Meter(cell.port, () -> 0));
            }
        };
    }

    private static ElectricKilnHeaterEntity place(GameTestHelper h, int initial) {
        h.setBlock(AT, PowerContent.HEATER.get());
        var heater = (ElectricKilnHeaterEntity) h.getBlockEntity(AT);
        if (initial > 0) {
            var charged = new ItemStack(PowerContent.HEATER.get());
            var tag = new CompoundTag();
            tag.putInt("StoredEnergy", initial);
            charged.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
            heater.applyComponentsFromItemStack(charged);
        }
        h.assertTrue(heater.energy() == initial, "heater did not start at the requested charge");
        return heater;
    }

    private static IntegratedKilnEntity kiln(GameTestHelper h) {
        var kiln = IntegratedKilnGameTests.kiln(h, AT.above());
        kiln.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        kiln.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.FUEL, 0), new ItemStack(Items.COAL));
        kiln.configure(MachineItemSides.Face.fromWorld(kiln.front(), Direction.EAST), MachineItemSides.Mode.OUTPUT);
        return kiln;
    }

    private static void checkFuel(GameTestHelper h, IntegratedKilnEntity kiln) {
        h.assertTrue(kiln.countItem(Items.COAL) == 1 && kiln.furnaceData(0) == 0
                && kiln.saveWithoutMetadata(h.getLevel().registryAccess()).getCompound("RecipesUsed").isEmpty(),
                "external heat spent coal or made furnace XP");
    }

    private static final class Trial {
        final GameTestHelper h;
        final ServerLevel level;
        final Supply supply;
        final int initial, products, target;
        final ElectricKilnHeaterEntity heater;
        final IntegratedKilnEntity kiln;
        final List<Meter> sources;
        final IItemHandler intake, outlet;
        final long start;
        final int[] demand = new int[FeNetwork.STEP];
        int previous, progress, accepted, cycles, delivered, ticks, first, stalled, single, peak, peakFive, rolling;
        int firstLimited, afterTwenty;

        Trial(GameTestHelper h, Supply supply, int initial, int products) {
            this.h = h;
            this.level = h.getLevel();
            this.supply = supply;
            this.initial = previous = initial;
            this.products = products;
            // At 120 FE/t a full heater masks the shortfall for almost 30 cycles.
            target = supply == Supply.TWIN_DIRECT || supply == Supply.DYNAMO_CONDUIT ? 33 : 21;
            heater = place(h, initial);
            kiln = kiln(h);
            if (products == 3776) h.assertTrue(kiln.installLiner(), "liner rejected");
            if (products == 24) {
                for (int i = 0; i < kiln.capacity(); i++) {
                    kiln.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.OUTPUT, i),
                            i == 0 ? new ItemStack(Items.GLASS, 40) : new ItemStack(Items.BRICKS, 64));
                }
            }
            intake = level.getCapability(Capabilities.ItemHandler.BLOCK, kiln.getBlockPos(), Direction.UP);
            outlet = level.getCapability(Capabilities.ItemHandler.BLOCK, kiln.getBlockPos(), Direction.EAST);
            sources = sources(h, supply);
            refill();
            start = level.getGameTime();
            h.onEachTick(this::read);
        }

        void refill() {
            // Only 24 spaces in the restricted case. Leave the 104 unprocessed sand in place.
            int fill = products == 24 && cycles == 0 ? 128 : products;
            for (int slot = 0; fill > 0; slot++, fill -= 64) {
                var packet = new ItemStack(Items.SAND, Math.min(64, fill));
                h.assertTrue(intake.insertItem(slot, packet, false).isEmpty(), "top port refused staged sand");
            }
        }

        void read() {
            if (level.getGameTime() == start) return;
            ticks++;
            int sent = 0;
            for (var source : sources) sent += source.delivered();
            accepted += sent;
            int charge = heater.energy();
            int spent = previous + sent - charge;
            previous = charge;
            boolean finished = outlet.getStackInSlot(0).getCount() > (products == 24 ? 40 : 0);
            int steps = kiln.fanProgress() - progress + (finished ? KilnFanHeat.ticks() : 0);
            if (firstLimited == 0 && steps < Math.min(2, KilnFanHeat.ticks() - progress)) firstLimited = ticks;
            progress = kiln.fanProgress();
            if (steps < 0 || steps > 2 || sent < 0 || spent != PRICE * steps || level.getGameTime() - start != ticks) {
                h.fail(supply + " tick " + ticks + " accepted " + sent + " FE, spent " + spent + " FE for " + steps + " units");
            }
            if (steps == 0) stalled++;
            if (steps == 1) single++;
            peak = Math.max(peak, spent);
            int slot = ticks % demand.length;
            rolling += spent - demand[slot];
            demand[slot] = spent;
            peakFive = Math.max(peakFive, rolling);
            if (!finished) return;

            if (++cycles == 1) first = ticks;
            if (cycles == 20) afterTwenty = charge;
            for (int i = 0, left = products; left > 0; i++, left -= 64) {
                int size = Math.min(64, left);
                var result = outlet.extractItem(i, size, false);
                h.assertTrue(result.is(Items.GLASS) && result.getCount() == size, "wrong east port delivery");
                delivered += result.getCount();
            }
            h.assertTrue(progress == 0 && kiln.countItem(Items.SAND) == (products == 24 ? 104 : 0)
                    && kiln.countItem(Items.GLASS) == (products == 24 ? 40 : 0), "cycle changed the material balance");
            if (cycles < target) refill();
            else finish();
        }

        void finish() {
            checkFuel(h, kiln);
            int cost = initial + accepted - heater.energy();
            int fastest = (KilnFanHeat.ticks() + 1) / 2;
            h.assertTrue(cost == cycles * KilnFanHeat.ticks() * PRICE && delivered == cycles * products
                    && peak == 128 && peakFive <= 640, "cycle charge, peak or product count changed");
            if (supply == Supply.DYNAMO_CONDUIT || supply == Supply.BATTERY_PAIRED) {
                h.assertTrue(peakFive == 640 && ticks - first == (cycles - 1) * fastest, "steady full-power route stalled after startup");
            } else {
                int rate = supply == Supply.TWIN_DIRECT ? 120 : 60;
                int floor = (cost - initial + rate - 1) / rate;
                h.assertTrue(ticks >= floor && ticks > fastest * cycles && ticks <= floor + 20,
                        "steady deficit expected " + floor + " ticks plus dispatch latency, took " + ticks);
            }
            LOGGER.info("ELECTRIC_KILN_DEMAND profile={} supply={} worldTicks={}..{} cycleUnits={} batch={} cycles={} "
                    + "firstTicks={} totalTicks={} idleTicks={} singleStepTicks={} initialFE={} acceptedFE={} finalFE={} "
                    + "paidFE={} peakFE={} peakFiveTicksFE={} firstLimitedTick={} after20FE={} duty={} "
                    + "products={} meanFEperTick={} FEperProduct={} productsPerMinuteAt20TPS={}",
                    IndustrialProfile.active(level.getServer()).id(), supply, start, level.getGameTime(), KilnFanHeat.ticks(),
                    products, cycles, first, ticks, stalled, single, initial, accepted, heater.energy(), cost, peak, peakFive,
                    firstLimited, afterTwenty, ratio(ticks - stalled, ticks), delivered, ratio(cost, ticks),
                    ratio(cost, delivered), ratio(1200 * delivered, ticks));
            h.succeed();
        }

        private static String ratio(int n, int d) { return String.format(Locale.ROOT, "%.3f", (double)n / d); }
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 3600)
    public static void oneCoreAcrossWireCountsPowerWaits(GameTestHelper h) {
        new Trial(h, Supply.GLOW_WIRE, 0, 64);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 2850)
    public static void twoDirectCoresStartEmptyAndMissThePeak(GameTestHelper h) {
        new Trial(h, Supply.TWIN_DIRECT, 0, 64);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 2850)
    public static void twoDirectCoresRunBeyondTheInitialHeaterReserve(GameTestHelper h) {
        new Trial(h, Supply.TWIN_DIRECT, 16_384, 64);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 2700)
    public static void advancedCompactDynamoSustainsAnElectricKilnThroughAConduit(GameTestHelper h) {
        new Trial(h, Supply.DYNAMO_CONDUIT, 0, 64);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 1750)
    public static void oneItemPerCyclePaysTheWholeHeaterBill(GameTestHelper h) {
        new Trial(h, Supply.BATTERY_PAIRED, 0, 1);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 1750)
    public static void onlyTwentyFourProductsFitAndTheOtherHundredAndFourStay(GameTestHelper h) {
        new Trial(h, Supply.BATTERY_PAIRED, 0, 24);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 1750)
    public static void oneStagedStackPerCycleUsesTheSameCharge(GameTestHelper h) {
        new Trial(h, Supply.BATTERY_PAIRED, 0, 64);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 1750)
    public static void fourStagedStacksPerCycleUseTheSameCharge(GameTestHelper h) {
        new Trial(h, Supply.BATTERY_PAIRED, 0, 256);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 1750)
    public static void aFullBaseBayCooksForOneCharge(GameTestHelper h) {
        new Trial(h, Supply.BATTERY_PAIRED, 0, 2048);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 1750)
    public static void aFullLinedBayCooksForOneCharge(GameTestHelper h) {
        new Trial(h, Supply.BATTERY_PAIRED, 0, 3776);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 220)
    public static void mixedElectricBatchLeavesLateCobbleForASecondPaidCycle(GameTestHelper h) {
        int cycle = PRICE * KilnFanHeat.ticks();
        var heater = place(h, 0);
        var kiln = kiln(h);
        h.setBlock(AT.west(), PowerContent.BATTERIES.getFirst().get());
        var cell = (PowerBatteryEntity) h.getBlockEntity(AT.west());
        cell.setEnergy(2 * cycle);
        for (int i = 0; i < 3; i++) KilnBatchGameTests.put(kiln, i, new ItemStack(Items.SAND, 64));
        KilnBatchGameTests.put(kiln, 5, new ItemStack(Items.KELP, 64));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(kiln.fanProgress() > 10, "waiting for electric progress"))
          .thenExecute(() -> {
              h.assertTrue(kiln.batchStacks() == 4 && kiln.batchItems() == 256, "incomplete batch snapshot");
              KilnBatchGameTests.put(kiln, 9, new ItemStack(Items.COBBLESTONE, 10));
          })
          .thenWaitUntil(() -> h.assertTrue(kiln.countItem(Items.GLASS) == 192 && kiln.countItem(Items.DRIED_KELP) == 64,
                  "waiting for the first mixed batch"))
          .thenExecute(() -> h.assertTrue(kiln.countItem(Items.SAND) == 0 && kiln.countItem(Items.KELP) == 0
                  && kiln.countItem(Items.COBBLESTONE) == 10 && kiln.countItem(Items.STONE) == 0
                  && cell.energy() + heater.energy() == cycle, "late charge or payment crossed the batch boundary"))
          .thenWaitUntil(() -> h.assertTrue(kiln.countItem(Items.STONE) == 10, "waiting for the second batch"))
          .thenExecute(() -> {
              checkFuel(h, kiln);
              h.assertTrue(kiln.countItem(Items.COBBLESTONE) == 0 && cell.energy() == 0 && heater.energy() == 0,
                      "late batch paid or delivered the wrong amount");
              LOGGER.info("ELECTRIC_KILN_MIXED cycles=2 ticks={} glass=192 driedKelp=64 stone=10 paidFE={}", h.getTick(), 2 * cycle);
          }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 3350)
    public static void exchangerBenchmarksTheSameStackAtOrdinaryFanSpeed(GameTestHelper h) {
        var rig = new ThermalExchangeGameTests.Rig(h);
        rig.kiln.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        rig.charge(1000);
        rig.fuel(Items.COAL, 1);
        rig.in(Items.SAND, 64);
        long[] first = {0};
        h.onEachTick(() -> {
            int made = rig.kiln.countItem(Items.GLASS);
            if (made == 0 || rig.kiln.countItem(Items.SAND) > 0) return;
            if (made == 64) first[0] = h.getTick();
            if (made < 21 * 64) {
                rig.in(Items.SAND, 64);
                return;
            }
            checkFuel(h, rig.kiln);
            h.assertTrue(made == 21 * 64 && h.getTick() - first[0] == 20L * KilnFanHeat.ticks()
                    && rig.exchanger.tank().getFluidAmount() == 1000, "exchanger timing or operating cost changed");
            LOGGER.info("ELECTRIC_KILN_CONTROL supply=EXCHANGER batch=64 cycles=21 firstTicks={} totalTicks={} products={} paidFE=0",
                    first[0], h.getTick(), made);
            h.succeed();
        });
    }
}
