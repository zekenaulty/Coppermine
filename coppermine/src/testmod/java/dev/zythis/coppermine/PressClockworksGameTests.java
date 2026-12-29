package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

/** Count only delivered goods. Neither simulated rate nor a finished stroke pays a customer. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PressClockworksGameTests {
    private static final Logger LOG = LogUtils.getLogger();
    private static final VillageBlueprint HOUSE = VillageBlueprint.PRESS_HOUSE;
    private static final int RPM = 256;
    private static final int ORDERS = 8;

    static final class Shop {
        final GameTestHelper h;
        final ServerLevel level;
        final WorkshopLot lot;
        final KineticBlockEntity press;
        WorkshopPlan plan;

        Shop(GameTestHelper h, BlockPos start, Direction facing) {
            this.h = h;
            level = h.getLevel();
            lot = WorkshopLot.of(HOUSE, h.absolutePos(start), facing);
            var bill = new TreeMap<String, Integer>();
            for (var part : HOUSE.cells(lot.ground().above(), facing)) {
                var state = part.sample(false);
                if (state.isAir()) continue;
                level.setBlockAndUpdate(part.pos(), state);
                bill.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), 1, Integer::sum);
            }
            press = (KineticBlockEntity) at(1, 3, 2);
            if (facing == Direction.NORTH) LOG.info("CLOCK784 starter {}", bill);
        }

        BlockEntity at(int r, int y, int d) { return level.getBlockEntity(lot.local(r, y, d)); }

        void grow(int stage) {
            plan = WorkshopPlan.of(HOUSE, stage, stage == 2 ? "water" : stage == 3 ? "automatic" : "forge");
            fit(plan.plan());
        }

        void fit(ConstructionPlan layout) {
            var bill = new TreeMap<String, Integer>();
            for (var part : layout.oriented(lot.forward()).stream()
                    .sorted(Comparator.comparingInt(c -> c.symbol() == 'U' ? 20 : c.offset().getY())).toList()) {
                var pos = lot.ground().offset(part.offset());
                if (part.symbol() == 'f' || part.matches(level, pos)) continue;
                h.assertTrue(level.isEmptyBlock(pos) || (pos.equals(lot.drive(HOUSE))
                    && AllBlocks.HAND_CRANK.has(level.getBlockState(pos))), "would displace " + pos);
                level.setBlockAndUpdate(pos, part.sample());
                bill.merge(BuiltInRegistries.BLOCK.getKey(part.sample().getBlock()).getPath(), 1, Integer::sum);
                if (level.getBlockEntity(pos) instanceof CompactWaterMillEntity motor)
                    h.assertTrue(motor.setSelectedRpm(RPM), "cannot set dock drive");
            }
            if (lot.forward() == Direction.NORTH) LOG.info("CLOCK784 add {} {}", layout.title(), bill);
        }

        // Staged registration only. Use the real structure, power network and worker leases.
        void register() {
            var builder = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
            builder.setGameMode(GameType.SURVIVAL);
            var ticket = new CompoundTag();
            UUID id = UUID.randomUUID();
            Copperline.child(ticket, Blueprints.PAPER).putUUID("BuildingId", id);
            lot.record(builder, HOUSE, ticket, "");
            var record = VillageCommissions.Villages.in(level).workshop(id);
            record.putString("Branch", plan.branch());
            record.putInt("Stage", plan.stage());
        }

        void ready() {
            String problem = WorkshopTrial.check(level, lot, plan, false);
            h.assertTrue(problem.isEmpty(), "tier " + plan.stage() + ": " + problem);
            h.assertTrue(press == at(1, 3, 2) && Math.abs(press.getSpeed()) == 8, "original press lost");
        }

        Crew crew() {
            return new Crew((ProjectTableEntity) at(0, 1, 6), (ProcessGolemEntity) at(0, 1, 7),
                (AssemblyGolemEntity) at(-1, 1, 6));
        }
    }

    private record Crew(ProjectTableEntity table, ProcessGolemEntity press, AssemblyGolemEntity hand) {
        void ready(GameTestHelper h, boolean local) {
            for (var worker : List.of(press, hand))
                h.assertTrue(Math.abs(worker.getSpeed()) == RPM && !worker.isOverStressed()
                    && worker.hasLinkedWorkstation() && WorkshopSpecialists.active(worker) == local,
                    "check crew at " + worker.getBlockPos());
        }

        void put(Item type, int count) {
            if (!table.depositDrawer(-1, new ItemStack(type, count), false).isEmpty())
                throw new IllegalStateException("drawer refused " + type);
        }

        void order(GameTestHelper h, Item pressed, Item assembled, int count) {
            press.select(new ItemStack(pressed), null);
            h.assertTrue(hand.applyPlayerTargetSelection(null, new ItemStack(assembled), null), "unknown sequence");
            var policy = new ProductionSettings(ProductionPolicy.CRAFT_COUNT, count);
            press.configureProduction(policy);
            hand.configureProduction(policy);
        }

        int stress() { return Math.round(RPM * (press.calculateStressApplied() + hand.calculateStressApplied())); }
    }

    private static BlockEntity dock(GameTestHelper h, ProjectTableEntity table, Direction side) {
        var level = h.getLevel();
        var pos = table.getBlockPos().relative(side);
        var block = side == Direction.SOUTH ? ProcessGolemContent.PRESS.get() : GolemContent.ASSEMBLY_GOLEM.get();
        level.setBlockAndUpdate(pos, block.defaultBlockState()
            .setValue(AbstractMechanicalGolemBlock.FACING, side.getOpposite()));
        level.setBlockAndUpdate(pos.relative(side), WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_AXIS, side.getAxis()));
        var motor = (CompactWaterMillEntity) level.getBlockEntity(pos.relative(side));
        h.assertTrue(motor.setSelectedRpm(RPM), "cannot drive refinery worker");
        return level.getBlockEntity(pos);
    }

    private static final class Pair {
        final GameTestHelper h;
        final Shop lot;
        final AdvancedRefineryEntity plant;
        final Crew local, control;
        long start;

        Pair(GameTestHelper h) {
            this.h = h;
            lot = new Shop(h, new BlockPos(12, 4, 12), Direction.EAST);
            lot.grow(5);
            lot.register();
            local = lot.crew();
            plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), RPM);
            plant.cobbleEnabled = plant.deepslateEnabled = plant.andesiteEnabled = false;
            plant.refiningEnabled = true;
            for (int credit : new int[]{1, 2, 4, 8, 8, 8})
                h.assertTrue(plant.fitCogCore(credit), "missing cog core");
            var table = plant.table();
            control = new Crew(table, (ProcessGolemEntity) dock(h, table, Direction.SOUTH),
                (AssemblyGolemEntity) dock(h, table, Direction.EAST));
        }

        void ready() {
            lot.ready();
            local.ready(h, true);
            control.ready(h, false);
            h.assertTrue(plant.driveMultiplier() == 32 && Math.abs(plant.getSpeed()) == RPM && !plant.isOverStressed()
                && plant.water.getFluidAmount() == 1000 && plant.lava.getFluidAmount() == 1000, "plant not maxed");
            h.assertTrue(local.stress() == control.stress(), "unmatched crews");
        }

        long elapsed() { return h.getTick() - start; }
    }

    @GameTest(template = "works_lot", batch = "press_clockworks", timeoutTicks = 800)
    public static void clockworksDeliverTrackAndSheetsAgainstFullRefinery(GameTestHelper h) {
        var pair = new Pair(h);
        Item track = item("create:track"), sheet = AllItems.COPPER_SHEET.get();
        class Order {
            final Crew c;
            long finish;
            int tracks, sheets;
            Order(Crew c) { this.c = c; }
            void start() {
                c.put(Items.SMOOTH_STONE_SLAB, ORDERS);
                c.put(Items.IRON_NUGGET, 2 * ORDERS);
                c.put(Items.COPPER_INGOT, ORDERS);
                c.order(h, sheet, track, ORDERS);
            }
            void sample(boolean snapshot) {
                int t = c.table.countItem(track), s = c.table.countItem(sheet);
                if (snapshot) { tracks = t; sheets = s; }
                if (finish == 0 && t == ORDERS && s == ORDERS) finish = pair.elapsed();
            }
            void verify() {
                h.assertTrue(c.table.countItem(track) == ORDERS && c.table.countItem(sheet) == ORDERS
                    && c.press.batches() == ORDERS && c.hand.batchesCompleted() == ORDERS
                    && c.hand.pendingOutput().isEmpty() && c.hand.activeWorkpiece().isEmpty()
                    && c.table.countItem(Items.COPPER_INGOT) == 0 && c.table.countItem(Items.SMOOTH_STONE_SLAB) == 0
                    && c.table.countItem(Items.IRON_NUGGET) == 0, "unbalanced paid order");
            }
        }
        var shop = new Order(pair.local);
        var refinery = new Order(pair.control);
        h.startSequence().thenWaitUntil(pair::ready).thenExecute(() -> {
            pair.start = h.getTick();
            shop.start();
            refinery.start();
        }).thenWaitUntil(() -> {
            boolean snapshot = shop.finish == 0;
            shop.sample(snapshot);
            refinery.sample(snapshot);
            h.assertTrue(shop.finish > 0 && refinery.finish > 0, "waiting for track and sheets");
        }).thenIdle(30).thenExecute(() -> {
            pair.ready();
            shop.verify();
            refinery.verify();
            LOG.info("CLOCK784 track={} sheets={} ticks={} control_track={} control_sheets={} control_ticks={} crew_SU={} plant_SU={}",
                shop.tracks, shop.sheets, shop.finish, refinery.tracks, refinery.sheets, refinery.finish,
                pair.local.stress(), pair.plant.networkLoad());
            h.assertTrue(shop.finish < refinery.finish && refinery.tracks < ORDERS, "no delivered advantage");
        }).thenSucceed();
    }

    // Deliver each roll into its own bin. Salvage can itself be a sheet or a cog, so
    // multiple attempts in one uncollected stockpile would not have an equal bill.
    @GameTest(template = "works_lot", batch = "press_clockworks", timeoutTicks = 1800)
    public static void clockworksAndRefinerySpendTheSameEightGoldCharges(GameTestHelper h) {
        var pair = new Pair(h);
        Item mechanism = AllItems.PRECISION_MECHANISM.get();
        var recipe = SequencedAssemblyHelper.findRecipesForProduct(h.getLevel(), mechanism).getFirst();
        h.assertTrue(SequencedAssemblyHelper.totalSteps(recipe.value()) == 15, "check the parts bill");
        class Orders {
            final Crew c;
            final List<ItemStack> bin = new ArrayList<>();
            final List<Long> times = new ArrayList<>();
            Orders(Crew c) { this.c = c; }

            void begin() {
                c.put(Items.GOLD_INGOT, 1);
                c.put(AllBlocks.COGWHEEL.asItem(), 5);
                c.put(AllBlocks.LARGE_COGWHEEL.asItem(), 5);
                c.put(Items.IRON_NUGGET, 5);
                if (bin.isEmpty()) c.order(h, AllItems.GOLDEN_SHEET.get(), mechanism, ORDERS);
            }

            void collect() {
                if (c.hand.batchesCompleted() == bin.size()) return;
                h.assertTrue(c.press.batches() == bin.size() + 1 && c.hand.batchesCompleted() == c.press.batches()
                    && c.hand.pendingOutput().isEmpty() && c.hand.activeWorkpiece().isEmpty(), "unmatched delivery");
                int slot = -1;
                for (int i = ProjectTableEntity.GRID; i < c.table.getContainerSize(); i++) {
                    if (c.table.drawerCount(i) == 0) continue;
                    h.assertTrue(slot < 0 && c.table.drawerCount(i) == 1, "extra stock after payment");
                    slot = i;
                }
                h.assertTrue(slot >= 0, "missing delivery");
                var result = c.table.withdrawDrawer(slot, 1, false);
                h.assertTrue(recipe.value().resultPool.stream().anyMatch(r -> ItemStack.matches(result, r.getStack())),
                    "unexpected roll " + result);
                bin.add(result);
                times.add(pair.elapsed());
                if (bin.size() < ORDERS) begin();
            }

            long usable(int rolls) { return bin.stream().limit(rolls).filter(s -> s.is(mechanism)).count(); }
            void report(String side) {
                h.assertTrue(c.press.batches() == ORDERS && c.hand.batchesCompleted() == ORDERS
                    && c.table.isEmpty(), "extra charge or delayed output");
                LOG.info("CLOCK784 {} ticks={} usable={} rolls={}", side, times, usable(ORDERS),
                    bin.stream().map(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).getPath()).toList());
            }
        }
        var shop = new Orders(pair.local);
        var refinery = new Orders(pair.control);
        h.startSequence().thenWaitUntil(pair::ready).thenExecute(() -> {
            pair.start = h.getTick();
            shop.begin();
            refinery.begin();
        }).thenWaitUntil(() -> {
            shop.collect();
            refinery.collect();
            h.assertTrue(shop.bin.size() == ORDERS && refinery.bin.size() == ORDERS,
                "waiting for equal bills " + shop.bin.size() + "/" + refinery.bin.size());
        }).thenIdle(20).thenExecute(() -> {
            pair.ready();
            shop.report("Clockworks");
            refinery.report("refinery");
            long cut = shop.times.getLast();
            int paid = (int) refinery.times.stream().filter(time -> time <= cut).count();
            LOG.info("CLOCK784 cutoff={} control_rolls={} control_usable={}", cut, paid, refinery.usable(paid));
            h.assertTrue(paid < ORDERS, "no throughput gain"); // No probabilistic yield assertion.
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "press_clockworks", timeoutTicks = 1100)
    public static void aPaidStrokeWaitsForPowerPartsAndSpaceBesideAnIndependentPress(GameTestHelper h) {
        var a = new Shop(h, new BlockPos(8, 2, 3), Direction.SOUTH);
        var b = new Shop(h, new BlockPos(17, 2, 3), Direction.SOUTH);
        a.grow(5);
        b.grow(2);
        a.register();
        b.register();
        var c = a.crew();
        var other = (DepotBlockEntity) b.at(1, 1, 2);
        var motor = a.lot.local(-2, 1, 6);
        var saved = a.level.getBlockState(motor);
        var track = item("create:track");
        var blockers = new ArrayList<ItemStack>();
        class Pause {
            int progress;
            long start;
            void paid() {
                h.assertTrue(c.hand.completedSteps() == 0 && c.hand.stepProgress() == progress
                    && c.hand.committedStepItem().is(Items.IRON_NUGGET)
                    && !c.hand.activeWorkpiece().isEmpty() && c.table.isEmpty(), "paid part or work changed");
            }
        }
        var pause = new Pause();
        h.startSequence().thenWaitUntil(() -> {
            a.ready();
            b.ready();
            c.ready(h, true);
        }).thenExecute(() -> {
            c.put(Items.SMOOTH_STONE_SLAB, 1);
            c.put(Items.IRON_NUGGET, 1);
            h.assertTrue(c.hand.applyPlayerTargetSelection(null, new ItemStack(track), null), "no track recipe");
            pause.start = h.getTick();
        }).thenWaitUntil(() -> h.assertTrue(c.hand.stepProgress() > 0, "first stroke not paid"))
          .thenExecute(() -> {
              pause.progress = c.hand.stepProgress();
              pause.paid();
              a.level.removeBlock(motor, false);
              other.setHeldItem(new ItemStack(Items.COPPER_INGOT));
          }).thenIdle(30).thenExecute(() -> {
              h.assertTrue(c.hand.status() == AssemblyGolemEntity.Status.NO_POWER
                  && !WorkshopSpecialists.active(c.press), "bonus on broken dock");
              pause.paid();
              a.level.setBlockAndUpdate(motor, saved);
              h.assertTrue(((CompactWaterMillEntity) a.level.getBlockEntity(motor)).setSelectedRpm(RPM), "restart");
          }).thenWaitUntil(() -> h.assertTrue(c.hand.status() == AssemblyGolemEntity.Status.MISSING_STEP,
              "did not stop at missing part"))
          .thenIdle(30).thenExecute(() -> {
              h.assertTrue(c.hand.completedSteps() == 1 && c.hand.committedStepItem().isEmpty()
                  && !c.hand.activeWorkpiece().isEmpty() && c.table.isEmpty(), "short order changed");
              c.put(Items.IRON_NUGGET, 1);
          }).thenWaitUntil(() -> h.assertTrue(c.hand.completedSteps() == 1 && c.hand.stepProgress() > 0,
              "second step not paid"))
          .thenExecute(() -> {
              for (int i = 0; i < c.table.drawerSlots(); i++) {
                  var book = new ItemStack(Items.BOOK);
                  book.set(DataComponents.CUSTOM_NAME, Component.literal("Held " + i));
                  blockers.add(book.copy());
                  h.assertTrue(c.table.depositDrawer(-1, book, false).isEmpty(), "fill failed");
              }
          }).thenWaitUntil(() -> h.assertTrue(c.hand.status() == AssemblyGolemEntity.Status.OUTPUT_FULL,
              "missing backpressure"))
          .thenIdle(30).thenExecute(() -> {
              h.assertTrue(c.hand.pendingOutput().is(track) && c.hand.pendingOutput().getCount() == 1
                  && c.hand.batchesCompleted() == 0 && c.table.countItem(track) == 0, "credited undelivered track");
              for (int i = 0; i < blockers.size(); i++)
                  h.assertTrue(ItemStack.matches(blockers.get(i), c.table.withdrawDrawer(ProjectTableEntity.GRID + i, 1, false)),
                      "lost blocker " + i);
          }).thenWaitUntil(() -> h.assertTrue(c.hand.batchesCompleted() == 1, "missing delivery"))
          .thenExecute(() -> LOG.info("CLOCK784 interrupted_track={} ticks blockers={}", h.getTick() - pause.start, blockers.size()))
          .thenWaitUntil(() -> h.assertTrue(other.getHeldItem().is(AllItems.COPPER_SHEET.get()), "second press stalled"))
          .thenIdle(30).thenExecute(() -> {
              a.ready();
              b.ready();
              c.ready(h, true);
              h.assertTrue(c.table.countItem(track) == 1 && c.hand.batchesCompleted() == 1
                  && c.hand.pendingOutput().isEmpty() && c.hand.activeWorkpiece().isEmpty()
                  && c.table.countItem(Items.SMOOTH_STONE_SLAB) == 0 && c.table.countItem(Items.IRON_NUGGET) == 0
                  && other == b.at(1, 1, 2) && other.getHeldItem().getCount() == 1 && b.at(0, 1, 7) == null,
                  "lost or duplicated work across lots");
          }).thenSucceed();
    }
}
