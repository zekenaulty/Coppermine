package dev.zythis.coppermine;

import static net.minecraft.world.item.Items.BRICK;
import static net.minecraft.world.item.Items.STONE;
import static net.minecraft.world.item.Items.STONE_BRICKS;

import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

/** K1. Compare the Coordinator's item-type target with exact, spendable masonry and paid worker output. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CrewAccountingGameTests {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String BATCH = "crew_accounting";
    private static final BlockPos BENCH = new BlockPos(4, 3, 4);

    static final class Crew {
        final ProjectTableEntity table;
        final ArtisanGolemEntity worker;
        final ServerLevel level;
        final ItemStack bricks = new ItemStack(STONE_BRICKS);
        final ItemStack stone = new ItemStack(STONE);
        final ResourceLocation recipe;

        Crew(ProjectTableEntity table, ArtisanGolemEntity worker) {
            this.table = table;
            this.worker = worker;
            level = (ServerLevel) table.getLevel();
            var craft = WorkshopPlanner.producersFor(level, STONE_BRICKS).stream()
                .filter(p -> p.kind() == WorkshopPlanner.Kind.CRAFT && p.inputs().size() == 4
                    && p.inputs().stream().allMatch(i -> i.test(stone))
                    && p.outputs().size() == 1 && ItemStack.matches(p.outputs().getFirst(), new ItemStack(STONE_BRICKS, 4)))
                .findFirst().orElseThrow();
            recipe = craft.id();
        }

        void put(ItemStack item, int count) {
            StorageMatrixGameTests.room(table, item, count);
            while (count > 0) {
                int batch = Math.min(count, item.getMaxStackSize());
                require(table.depositDrawer(-1, item.copyWithCount(batch), false).isEmpty(), "drawer rejected " + item);
                count -= batch;
            }
        }

        long start(int stock, int keep, int target, int input) {
            require(table.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "coordinator");
            put(bricks, stock);
            if (keep > 0) require(table.setReserveStacks(bricks, keep), "reserve");
            put(stone, input);
            long id = table.coordinator().add(level, bricks, recipe, true, target, 0);
            require(id > 0, "order rejected");
            return id;
        }

        void takeFour() {
            for (int slot = ProjectTableEntity.GRID; slot < table.getContainerSize(); slot++) {
                if (!ItemStack.isSameItemSameComponents(table.drawerPreview(slot), bricks)) continue;
                require(ItemStack.matches(table.withdrawAutomated(slot, 4, false), new ItemStack(STONE_BRICKS, 4)),
                    "four plain bricks unavailable");
                return;
            }
            throw new IllegalStateException("no plain bricks");
        }

        WorkshopCoordinator.OrderView order() {
            var rows = table.coordinator().orders(table);
            require(rows.size() == 1, "expected one order");
            return rows.getFirst();
        }

        long paid() { return ProductionSettings.pending(table, level, bricks); }

        void check(String phase, int target, int all, int plain, int available, int pending, int input, long delivered) {
            var row = order();
            var key = BuiltInRegistries.ITEM.getKey(STONE_BRICKS);
            long leased = table.activeWorkerLeases().stream().mapToLong(l -> l.pending().getOrDefault(key, 0L)).sum();
            long deficit = new ProductionSettings(ProductionPolicy.KEEP_STOCK, target).deficit(table, level, bricks);
            LOG.info("K1CREW {} target={} type={} plain={} floor={} free={} pending={} worker={} lease={} stone={} batches={} status={}",
                phase, row.quantity(), row.stock(), table.physicalSupply(bricks), table.protectedUnits(bricks),
                table.availableSupply(bricks), row.pending(), worker.pendingUnits(bricks), leased, table.physicalSupply(stone),
                worker.batches(), row.status());
            require(row.keepStock() && !row.once() && row.recipe().equals(recipe) && row.quantity() == target
                && row.stock() == all && row.pending() == pending && paid() == pending
                && leased == pending && worker.pendingUnits(bricks) == pending
                && table.physicalSupply(bricks) == plain && table.availableSupply(bricks) == available
                && deficit == Math.max(0, target - all - pending)
                && table.physicalSupply(stone) == input && worker.batches() == delivered, phase + " accounting");
        }

        private static void require(boolean ok, String message) {
            if (!ok) throw new IllegalStateException(message);
        }
    }

    private static Crew station(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, BENCH);
        return new Crew(table, ArtisanGolemGameTests.artisan(h, table, Direction.NORTH));
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 450)
    public static void paidFourCountOnceAfterReloadWithAnotherKitInStock(GameTestHelper h) {
        var c = station(h);
        long id = c.start(2048, 0, 2048, 8);
        var motor = c.worker.getBlockPos().south();
        var reg = c.level.registryAccess();
        h.startSequence().thenIdle(35).thenExecute(() -> {
            c.check("full", 2048, 2048, 2048, 2048, 0, 8, 0);
            c.takeFour();
            c.check("withdrawn", 2048, 2044, 2044, 2044, 0, 8, 0);
        }).thenWaitUntil(() -> h.assertTrue(c.paid() == 4, "waiting for payment"))
          .thenExecute(() -> {
              c.level.removeBlock(motor, false);
              c.check("paid", 2048, 2044, 2044, 2044, 4, 4, 0);
              var workerId = c.worker.workerId();
              var job = c.worker.stationJob();
              var shelf = c.table.saveCustomOnly(reg);
              var worker = c.worker.saveCustomOnly(reg);
              c.table.loadCustomOnly(shelf, reg);
              c.worker.loadCustomOnly(worker, reg);
              h.assertTrue(c.worker.workerId().equals(workerId) && c.order().id() == id && job != null
                  && c.worker.stationJob() != null && c.worker.stationJob().station().equals(job.station())
                  && c.worker.stationJob().orderId() == id, "lost paid job");
          }).thenIdle(35).thenExecute(() -> {
              c.check("reloaded", 2048, 2044, 2044, 2044, 4, 4, 0);
              RollCrusherGameTests.motor(c.level, motor, Direction.NORTH, 256);
          }).thenWaitUntil(() -> h.assertTrue(c.worker.batches() == 1, "waiting for delivery"))
          .thenIdle(65).thenExecute(() -> c.check("delivered", 2048, 2048, 2048, 2048, 0, 4, 1)).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 450)
    public static void protectedTargetNeedsNoRefillAndOnlyTheExcessCanLeave(GameTestHelper h) {
        var c = station(h);
        long id = c.start(64, 1, 64, 4);
        h.startSequence().thenIdle(45).thenExecute(() -> {
            c.check("protected", 64, 64, 64, 0, 0, 4, 0);
            h.assertTrue(c.order().status().equals("Stock satisfied") && c.table.protectedUnits(c.bricks) == 64
                && c.table.withdrawAutomated(ProjectTableEntity.GRID, 1, false).isEmpty(), "spent reserve");
            h.assertTrue(c.table.coordinator().edit(c.level, id, c.bricks, c.recipe, true, 68, 0), "raise target");
        }).thenWaitUntil(() -> h.assertTrue(c.paid() == 4, "unpaid refill"))
          .thenExecute(() -> c.check("protected-paid", 68, 64, 64, 0, 4, 0, 0))
          .thenWaitUntil(() -> h.assertTrue(c.worker.batches() == 1, "waiting for four"))
          .thenExecute(() -> {
              c.check("above-floor", 68, 68, 68, 4, 0, 0, 1);
              c.takeFour();
          }).thenIdle(40).thenExecute(() -> {
              c.check("only-floor", 68, 64, 64, 0, 0, 0, 1);
              h.assertTrue(c.table.withdrawAutomated(ProjectTableEntity.GRID, 1, false).isEmpty(), "floor changed");
          }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 450)
    public static void reservedIngredientCannotPayUntilFourMoreArrive(GameTestHelper h) {
        var c = station(h);
        c.start(64, 1, 68, 64);
        h.assertTrue(c.table.setReserveStacks(c.stone, 1), "stone reserve");
        h.startSequence().thenIdle(50).thenExecute(() -> {
            c.check("reserved-input", 68, 64, 64, 0, 0, 64, 0);
            h.assertTrue(c.table.availableSupply(c.stone) == 0, "stone spendable");
            c.put(c.stone, 4);
        }).thenWaitUntil(() -> h.assertTrue(c.worker.batches() == 1, "no refill"))
          .thenIdle(40).thenExecute(() -> {
              c.check("input-kept", 68, 68, 68, 4, 0, 64, 1);
              h.assertTrue(c.table.availableSupply(c.stone) == 0, "stone reserve lost");
          }).thenSucceed();
    }

    private static final class Path {
        final Crew crew;
        final ServerPlayer owner;
        final List<BlockPos> missing;

        Path(GameTestHelper h, Crew crew) {
            this.crew = crew;
            var level = crew.level;
            var ground = h.absolutePos(new BlockPos(13, 3, 9));
            owner = VillageBoardGameTests.viewer(level, "Mason");
            CommissionRewardGameTests.login(owner);
            owner.setPos(ground.getX() + .5, ground.getY() + 1, ground.getZ() - 1.5);
            level.addNewPlayer(owner);
            var family = VillageBlueprint.WALK;
            var cells = family.cells(ground.above(), Direction.SOUTH);
            missing = cells.stream().filter(c -> c.symbol() == 'F').skip(6).limit(4).map(c -> c.pos()).toList();
            h.assertTrue(missing.size() == 4, "need four pavers");
            for (var c : cells)
                level.setBlockAndUpdate(c.pos(), missing.contains(c.pos()) ? Blocks.AIR.defaultBlockState() : c.sample(false));
            var ticket = new CompoundTag();
            ticket.putString("Design", family.name());
            var paper = Blueprints.print(owner, ticket, family.title, false);
            Copperline.child(VillageCommissions.ledger(owner), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
            h.assertTrue(Blueprints.place(owner, paper, ground, Direction.SOUTH), "path not anchored");
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.PAPER));
            owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(BRICK));
            crew.worker.assignConstruction(owner);
            h.assertTrue(crew.worker.hasPersonalOrder() && crew.table.canOpen(owner), "Artisan or table access");
        }

        int laid() { return (int) missing.stream().filter(p -> crew.level.getBlockState(p).is(Blocks.STONE_BRICKS)).count(); }

        void finish(GameTestHelper h) {
            h.assertTrue(laid() == 4 && crew.table.protectedUnits(crew.bricks) == 64
                && crew.table.availableSupply(crew.bricks) == 0, "pavers or reserve lost");
            crew.level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
            LOG.info("K1CREW placed={} protected={} personal=true", laid(), crew.table.protectedUnits(crew.bricks));
            h.succeed();
        }
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 600)
    public static void loneBuilderWaitsUntilTheStandingOrderIsPaused(GameTestHelper h) {
        var c = station(h);
        long id = c.start(64, 1, 68, 4);
        var path = new Path(h, c);
        h.startSequence().thenIdle(65).thenExecute(() -> {
            c.check("lone", 68, 64, 64, 0, 0, 4, 0);
            LOG.info("K1CREW builder={}", c.worker.status());
            h.assertTrue(path.laid() == 0 && c.table.coordinator().crew(c.table).equals(List.of(c.worker))
                && c.worker.status().contains("pause"), "missing remedy");
            h.assertTrue(c.table.coordinator().pause(id, true), "could not pause");
        }).thenWaitUntil(() -> h.assertTrue(c.paid() == 4, "waiting for site craft " + c.worker.status()))
          .thenExecute(() -> {
              c.check("site-paid", 68, 64, 64, 0, 4, 0, 0);
              h.assertTrue(c.worker.stationJob() == null && c.order().paused() && path.laid() == 0,
                  "site batch attributed to the paused job");
          }).thenWaitUntil(() -> h.assertTrue(path.laid() == 4, "missing pavers " + c.worker.status()))
          .thenIdle(35).thenExecute(() -> {
              c.check("laid", 68, 64, 64, 0, 0, 0, 1);
              h.assertTrue(c.order().paused() && c.order().id() == id, "standing order changed");
          }).thenExecute(() -> path.finish(h));
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 600)
    public static void incompatibleBricksSatisfyTypeTargetButCannotPave(GameTestHelper h) {
        var c = station(h);
        c.start(64, 1, 68, 0);
        var named = new ItemStack(STONE_BRICKS);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Display masonry"));
        c.put(named, 4);
        c.table.setItem(0, new ItemStack(STONE_BRICKS, 4));
        var disguised = new ItemStack(STONE);
        disguised.set(DataComponents.CUSTOM_NAME, Component.literal("Display stone"));
        c.put(disguised, 4);
        var path = new Path(h, c);
        h.startSequence().thenIdle(65).thenExecute(() -> {
            c.check("incompatible", 68, 68, 64, 0, 0, 0, 0);
            LOG.info("K1CREW incompatible builder={}", c.worker.status());
            h.assertTrue(path.laid() == 0 && c.order().status().equals("Stock satisfied")
                && c.table.availableSupply(named) == 4 && c.table.physicalSupply(disguised) == 4, "used incompatible stock");
            c.put(c.stone, 4);
        }).thenWaitUntil(() -> h.assertTrue(c.paid() == 4, "waiting for plain payment " + c.worker.status()))
          .thenExecute(() -> c.check("plain-paid", 68, 68, 64, 0, 4, 0, 0))
          .thenWaitUntil(() -> h.assertTrue(path.laid() == 4, "waiting for plain bricks " + c.worker.status()))
          .thenIdle(35).thenExecute(() -> {
              c.check("components-kept", 68, 68, 64, 0, 0, 0, 1);
              h.assertTrue(c.table.physicalSupply(named) == 4 && c.table.physicalSupply(disguised) == 4
                  && ItemStack.matches(c.table.getItem(0), new ItemStack(STONE_BRICKS, 4)), "lost exhibit or grid");
          }).thenExecute(() -> path.finish(h));
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 600)
    public static void aPartnerPaysWhileTheStandingOrderStaysActive(GameTestHelper h) {
        var c = station(h);
        long id = c.start(64, 1, 68, 4);
        var path = new Path(h, c);
        h.runAtTickTime(65, () -> {
            c.check("await-partner", 68, 64, 64, 0, 0, 4, 0);
            h.assertTrue(path.laid() == 0 && c.worker.status().contains("partner"), "expected a producer shortage");
            var producer = new Crew(c.table, ArtisanGolemGameTests.artisan(h, c.table, Direction.WEST));
            h.startSequence().thenWaitUntil(() -> h.assertTrue(producer.paid() == 4, "no partner payment"))
                .thenExecute(() -> {
                    producer.check("partner-paid", 68, 64, 64, 0, 4, 0, 0);
                    var job = producer.worker.stationJob();
                    h.assertTrue(job != null && job.orderId() == id && !c.order().paused()
                        && c.worker.pendingUnits(c.bricks) == 0 && c.worker.stationJob() == null
                        && path.laid() == 0, "wrong payer or premature placement");
                }).thenWaitUntil(() -> h.assertTrue(path.laid() == 4, "waiting for the original builder"))
                .thenIdle(50).thenExecute(() -> {
                    producer.check("partner-laid", 68, 64, 64, 0, 0, 0, 1);
                    h.assertTrue(c.worker.batches() == 0 && c.order().id() == id && !c.order().paused(),
                        "duplicate supply or changed order");
                    path.finish(h);
                });
        });
    }
}
