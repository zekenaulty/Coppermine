package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** #681. Only the steam source is a fixture. The Hall buys, turns and delivers on server ticks. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class SteamReserveHallGameTests {
    static final class Rig {
        final GameTestHelper h;
        final SteamTrialDrive.Drive drive;
        final AdvancedRefineryEntity plant;
        final ProjectTableEntity table;
        final ServerPlayer player;
        final RefineryHallMenu menu;
        final List<ItemStack> bill = RefineryHallBill.inputs(IndustrialProfile.NORMAL);
        long armed, start;
        int dryCost;

        Rig(GameTestHelper h) {
            this(h, new BlockPos(3, 2, 3), true);
        }

        Rig(GameTestHelper h, BlockPos at) { this(h, at, false); }

        private Rig(GameTestHelper h, BlockPos at, boolean ownDrive) {
            this.h = h;
            var level = h.getLevel();
            var pos = h.absolutePos(at);
            // Register the metering source before the consumer so the last paid tick reaches the Hall.
            drive = ownDrive ? SteamTrialDrive.place(level, pos.north()) : null;
            level.setBlockAndUpdate(pos.below(), SolarThermalContent.HEARTH.get().defaultBlockState());
            ((SolarHearthEntity) level.getBlockEntity(pos.below())).setCap(KINDLED);
            level.setBlockAndUpdate(pos, AdvancedWorksContent.REFINERY.get().defaultBlockState()
                    .setValue(DryRefinerBlock.FACING, Direction.SOUTH));
            plant = (AdvancedRefineryEntity) level.getBlockEntity(pos);
            table = plant.table();
            var frame = plant.hall.frame(level);
            for (var end : List.of(frame.left(), frame.right()))
                level.setBlockAndUpdate(end, FoundryContent.SUPPORT.get().defaultBlockState());
            player = IntegratedKilnGameTests.actor(h, pos);
            player.setGameMode(GameType.SURVIVAL);
            player.setShiftKeyDown(false);
            var hand = InteractionHand.MAIN_HAND;
            player.setItemInHand(hand, new ItemStack(FoundryContent.BEDPLATE.get()));
            var left = (FoundrySupportEntity) level.getBlockEntity(frame.left());
            h.assertTrue(left.install(player, hand) && player.getMainHandItem().isEmpty(), "bedplate not seated");
            menu = new RefineryHallMenu(1, player.getInventory(), plant,
                    (FoundrySupportEntity) level.getBlockEntity(frame.right()));
            player.containerMenu = menu;
            h.assertTrue(menu.profile() == IndustrialProfile.NORMAL && !plant.gridFitted()
                    && menu.clickMenuButton(player, RefineryHallMenu.FORM), "expected a bare Normal Hall");
        }

        void deposit(ItemStack stack) {
            h.assertTrue(table.depositDrawer(-1, stack, false).isEmpty(), "drawer rejected " + stack);
        }

        void stock(int bills, int conduits) {
            for (var part : bill)
                h.assertTrue(table.physicalSupply(part) == (long) bills * part.getCount(), "wrong debit for " + part);
            h.assertTrue(output() == conduits, "expected " + conduits + " conduits, found " + output());
        }

        void leave31Spaces() {
            var output = RefineryHallBill.output();
            for (int count : new int[]{64, 64, 64, 33}) deposit(output.copyWithCount(count));
            for (int i = 1; i < table.drawerSlots(); i++) {
                var filler = new ItemStack(Items.STICK);
                filler.set(DataComponents.CUSTOM_NAME, Component.literal("Row " + i));
                deposit(filler);
            }
        }

        void openLastSpace() {
            h.assertTrue(table.tryWithdrawMatching(s -> s.is(SolarThermalContent.CONDUIT.get().asItem()), 1).getCount() == 1,
                    "could not open the last space");
        }

        long output() { return table.physicalSupply(RefineryHallBill.output()); }

        CompoundTag paidJob() {
            var tag = new CompoundTag();
            plant.hall.job.save(tag, h.getLevel().registryAccess());
            return tag.getCompound("HallDraw");
        }

        GameTestSequence begin(int bills, int reserve) {
            for (int i = 0; i < bills; i++) for (var part : bill) deposit(part.copy());
            return h.startSequence().thenIdle(4).thenExecute(() -> {
                h.assertTrue(menu.rpm() == 0 && menu.dry() == 0 && drive.fill(800) == 800, "unpowered dry turn");
                armed = h.getTick();
                drive.arm(true);
            }).thenWaitUntil(() -> h.assertTrue(plant.hall.commissioned(), "waiting for the real dry turn"))
              .thenExecute(() -> {
                start = h.getTick();
                dryCost = drive.spent();
                stock(bills, 0);
                LogUtils.getLogger().info("STEAM_RESERVE_HALL dry_ticks={} dry_mB={} rpm={} load_SU={} capacity_SU={}",
                        start - armed, dryCost, plant.getSpeed(), plant.networkLoad(), plant.networkBudget());
                h.assertTrue(menu.hot() && Math.abs(plant.getSpeed()) == 64 && plant.networkBudget() == 16_384
                        && plant.networkLoad() == 4_736 && !menu.paid(), "wrong shaft, heat or load");
                // Account separately for commissioning. Only top up the balance already in the drive.
                int topUp = reserve - drive.remaining();
                h.assertTrue(dryCost == (start - armed) * 20 && drive.remaining() + dryCost == 800
                        && drive.fill(topUp) == topUp && drive.remaining() == reserve, "dry turn or reserve mismatch");
                h.assertTrue(menu.clickMenuButton(player, RefineryHallMenu.DRAW) && menu.paid(), "no paid draw");
                stock(bills - 1, 0);
            });
        }

        int spent() { return drive.spent() - dryCost; }
    }

    @GameTest(template = "test_room", batch = "steam_reserve_hall", timeoutTicks = 500)
    public static void oneFullReservePaysFiveNormalDraws(GameTestHelper h) {
        var rig = new Rig(h);
        var run = rig.begin(5, 8_000).thenExecute(() ->
                h.assertTrue(rig.menu.clickMenuButton(rig.player, RefineryHallMenu.REPEAT), "repeat refused"));
        for (int i = 1; i <= 5; i++) {
            int lot = i;
            run.thenWaitUntil(() -> h.assertTrue(rig.output() >= 32 * lot, "waiting for lot " + lot))
               .thenExecute(() -> {
                long elapsed = h.getTick() - rig.start;
                rig.stock(5 - lot, 32 * lot);
                LogUtils.getLogger().info("STEAM_RESERVE_HALL lot={} cold_ticks={} draw_ticks={} spent_mB={} drawer={}",
                        lot, h.getTick() - rig.armed, elapsed, rig.spent(), rig.output());
                h.assertTrue(!rig.menu.paid() && elapsed == 75 * lot + lot - 1 && rig.spent() == 20 * elapsed,
                        "expected 75 powered ticks per draw and one start tick between lots");
            });
        }
        run.thenWaitUntil(() -> h.assertTrue(rig.drive.remaining() == 0, "reserve still running"))
           .thenExecute(() -> {
            h.assertTrue(h.getTick() - rig.start == 400 && rig.spent() == 8_000, "idle ticks must also cost steam");
            LogUtils.getLogger().info("STEAM_RESERVE_HALL empty_ticks={} spent_mB={} drawer={}",
                    h.getTick() - rig.start, rig.spent(), rig.output());
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(!rig.menu.paid() && rig.plant.getSpeed() == 0 && rig.spent() == 8_000, "empty drive ran");
            rig.stock(0, 160);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "steam_reserve_hall", timeoutTicks = 180)
    public static void partialTickHoldsPaidTravelUntilExactRefill(GameTestHelper h) {
        var rig = new Rig(h);
        var held = new CompoundTag();
        // Keep a second bill in the drawer to catch accidental repayment on restart.
        rig.begin(2, 659).thenIdle(32).thenExecute(() -> {
            held.merge(rig.paidJob());
            h.assertTrue(held.getFloat("Travel") == 2_048 && rig.spent() == 640 && rig.drive.remaining() == 19,
                    "wrong travel at the last whole payment: " + held);
            rig.stock(1, 0);
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(rig.plant.getSpeed() == 0 && rig.menu.status() == RefineryHall.Status.DRIVE
                    && held.equals(rig.paidJob()) && rig.spent() == 640 && rig.drive.remaining() == 19,
                    "a partial payment moved or lost the paid lot");
            rig.stock(1, 0);
            LogUtils.getLogger().info("STEAM_RESERVE_HALL paused_ticks={} travel={} residue_mB={} spent_mB={}",
                    h.getTick() - rig.start - 32, held.getFloat("Travel"), rig.drive.remaining(), rig.spent());
            h.assertTrue(rig.drive.fill(841) == 841, "refill refused");
            rig.start = h.getTick();
        }).thenWaitUntil(() -> h.assertTrue(rig.output() > 0, "waiting for the resumed lot"))
          .thenExecute(() -> {
            h.assertTrue(h.getTick() - rig.start == 43 && !rig.menu.paid() && rig.drive.remaining() == 0
                    && rig.spent() == 1_500, "wrong remainder charged on restart");
            LogUtils.getLogger().info("STEAM_RESERVE_HALL resumed_ticks={} spent_mB={} drawer={}",
                    h.getTick() - rig.start, rig.spent(), rig.output());
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(!rig.menu.paid() && rig.plant.getSpeed() == 0 && rig.spent() == 1_500, "extra draw on empty");
            rig.stock(1, 32);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "steam_reserve_hall", timeoutTicks = 220)
    public static void fullDrawerWaitsForSpaceAndPowerToReleaseOnce(GameTestHelper h) {
        var rig = new Rig(h);
        rig.begin(1, 2_000).thenExecute(() -> {
            rig.leave31Spaces();
        }).thenIdle(75).thenExecute(() -> {
            h.assertTrue(rig.menu.ready() && rig.menu.status() == RefineryHall.Status.HELD, "31 spaces split the lot");
            rig.stock(0, 225);
        }).thenIdle(30).thenExecute(() -> {
            h.assertTrue(rig.plant.getSpeed() == 0 && rig.spent() == 2_000 && rig.menu.ready(), "blocked idle debit");
            rig.stock(0, 225);
            rig.openLastSpace();
        }).thenIdle(15).thenExecute(() -> {
            rig.stock(0, 224);
            h.assertTrue(rig.menu.ready() && rig.drive.fill(400) == 400, "lot released without a working drive");
            rig.start = h.getTick();
        }).thenWaitUntil(() -> h.assertTrue(!rig.menu.paid(), "waiting for the drawer retry"))
          .thenExecute(() -> {
            rig.stock(0, 256);
            h.assertTrue(h.getTick() - rig.start <= 10 && Math.abs(rig.plant.getSpeed()) == 64,
                    "held lot missed the first powered drawer retry");
            LogUtils.getLogger().info("STEAM_RESERVE_HALL release_ticks={} spent_mB={} drawer={}",
                    h.getTick() - rig.start, rig.spent(), rig.output());
        }).thenIdle(25).thenExecute(() -> {
            h.assertTrue(rig.spent() == 2_400 && !rig.menu.paid(), "unexpected charge or duplicate lot");
            rig.stock(0, 256);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "steam_reserve_hall", timeoutTicks = 180)
    public static void overloadBurnsIdleSteamWithoutTurningThePaidJob(GameTestHelper h) {
        var rig = new Rig(h);
        var held = new CompoundTag();
        var core = new ItemStack(AdvancedWorksContent.COG_CORES.get(2).get());
        core.set(DataComponents.CUSTOM_NAME, Component.literal("Return this precision core"));
        rig.begin(2, 4_000).thenIdle(12).thenExecute(() -> {
            held.merge(rig.paidJob());
            h.assertTrue(held.getFloat("Travel") == 768 && rig.spent() == 240 && rig.plant.fitCogCore(core),
                    "could not add the precision load to a paid job");
        }).thenIdle(20).thenExecute(() -> {
            rig.stock(1, 0);
            h.assertTrue(rig.plant.isOverStressed() && rig.plant.networkLoad() == 19_584
                    && rig.plant.networkBudget() == 16_384 && rig.plant.getSpeed() == 0
                    && rig.menu.status() == RefineryHall.Status.DRIVE && rig.drive.getGeneratedSpeed() == 64
                    && held.equals(rig.paidJob()) && rig.spent() == 640, "overload moved or erased the paid job");
            LogUtils.getLogger().info("STEAM_RESERVE_HALL overload_SU={} rpm={} held_travel={} spent_mB={}",
                    rig.plant.networkLoad(), rig.plant.getSpeed(), held.getFloat("Travel"), rig.spent());
            h.assertTrue(ItemStack.matches(core, rig.plant.removeCogCoreTier(2)), "lost the precision core");
        }).thenWaitUntil(() -> h.assertTrue(rig.output() > 0, "waiting for the unloaded shaft"))
          .thenExecute(() -> {
            rig.stock(1, 32);
            h.assertTrue(h.getTick() - rig.start == 95 && rig.spent() == 1_900 && !rig.menu.paid()
                    && rig.plant.networkLoad() == 4_736 && Math.abs(rig.plant.getSpeed()) == 64,
                    "expected exactly 75 working ticks plus the stall");
            rig.drive.arm(false);
        }).thenIdle(20).thenExecute(() -> {
            rig.stock(1, 32);
            h.assertTrue(rig.drive.remaining() == 2_100 && rig.plant.getSpeed() == 0, "shutoff spent the reserve");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "steam_reserve_hall", timeoutTicks = 720)
    public static void slowStartNeedsARealTopUpForTheLastPaidLot(GameTestHelper h) {
        var rig = new Rig(h);
        for (int i = 0; i < 5; ++i) for (var part : rig.bill) rig.deposit(part.copy());
        var at = new BlockPos(1, 2, 1);
        h.setBlock(at, SolarThermalContent.REINFORCED_CELL.get());
        var cell = (InsulatedThermalCellEntity) h.getBlockEntity(at);
        cell.setStoredJoules(300_000);
        var reserve = new SteamReserve(cell);
        h.assertTrue(reserve.fill(new FluidStack(Fluids.WATER, 8_000), EXECUTE) == 8_000, "missing feed");
        var run = h.startSequence();
        for (int i = 0; i < 20; ++i) run.thenIdle(10).thenExecute(() -> {
            long before = cell.storedJoules();
            h.assertTrue(reserve.charge(SEETHING, EXECUTE) == 400 && before - cell.storedJoules() == 12_000,
                    "failed to buy the working reserve");
        });
        var held = new CompoundTag();
        run.thenExecute(() -> {
            h.assertTrue(reserve.water() == 0 && reserve.supply(8_000, rig.drive::fill) == 8_000
                    && reserve.steam() == 0 && !rig.plant.hall.commissioned(), "unpaid starting stock");
            rig.armed = h.getTick();
            rig.drive.arm(true);
        }).thenWaitUntil(() -> h.assertTrue(rig.plant.hall.commissioned(), "waiting for a cold turn"))
          .thenIdle(5).thenExecute(() -> {
            rig.start = h.getTick();
            rig.stock(5, 0);
            h.assertTrue(rig.menu.clickMenuButton(rig.player, RefineryHallMenu.DRAW)
                    && rig.menu.clickMenuButton(rig.player, RefineryHallMenu.REPEAT), "repeat refused");
        }).thenWaitUntil(() -> h.assertTrue(rig.drive.remaining() == 0, "waiting for empty"))
          .thenExecute(() -> {
            rig.stock(0, 128);
            held.merge(rig.paidJob());
            h.assertTrue(h.getTick() - rig.armed == 400 && rig.drive.spent() == 8_000
                    && rig.menu.paid() && !rig.menu.ready() && held.getFloat("Travel") > 0, "missing fifth lot");
        }).thenIdle(20).thenExecute(() -> {
            int ticksLeft = (RefineryHallJob.LENGTH - (int)held.getFloat("Travel")) / 64;
            int missing = ticksLeft * 20;
            h.assertTrue(held.equals(rig.paidJob()) && rig.plant.getSpeed() == 0
                    && missing == (rig.start - rig.armed + 379 - 400) * 20, "travel drifted on empty");
            long before = cell.storedJoules();
            h.assertTrue(reserve.fill(new FluidStack(Fluids.WATER, 400), EXECUTE) == 400
                    && reserve.charge(SEETHING, EXECUTE) == 400 && before - cell.storedJoules() == 12_000
                    && reserve.supply(missing, rig.drive::fill) == missing, "short make-up payment");
            LogUtils.getLogger().info("STEAM_RESERVE_HALL delayed_start={} held_travel={} extra_mB={} bank_mB={} cell_J={}",
                    rig.start - rig.armed, held.getFloat("Travel"), missing, reserve.steam(), cell.storedJoules());
        }).thenWaitUntil(() -> h.assertTrue(rig.output() == 160, "waiting for final draw"))
          .thenIdle(15).thenExecute(() -> {
            rig.stock(0, 160);
            h.assertTrue(!rig.menu.paid() && rig.plant.getSpeed() == 0 && rig.drive.remaining() == 0
                    && rig.drive.spent() + reserve.steam() == 8_400 && reserve.water() == 0, "mismatched receipt");
        }).thenSucceed();
    }
}
