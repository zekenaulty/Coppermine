package dev.zythis.coppermine;

import static net.minecraft.world.item.Items.STONE_BRICKS;

import com.mojang.logging.LogUtils;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Change the destination or the player’s instructions only after a real four-brick pickup. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CourierPickupGameTests {
    private static final String BATCH = "courier_pickup";
    private static final BlockPos RECEIVER = new BlockPos(4, 3, 13);

    private static final class Trip {
        final GameTestHelper h;
        final ServerLevel level;
        final String name;
        final CrewAccountingGameTests.Crew crew;
        final CrewAccountingGameTests.Path path;
        final ArtisanGolemEntity producer, courier;
        final GolemMobility route;
        final GolemMobility.Port linked;
        final BlockPos brake;
        final long orderId;
        final ExpeditionPreview preview;
        int supplied, handLaid, stoneAdded;
        ItemStack named = ItemStack.EMPTY;
        boolean manual;
        long undoBeforePickup;
        boolean sawPayment;
        UUID firstTrip;
        String previous = "";

        Trip(GameTestHelper h, String name) {
            this.h = h;
            this.name = name;
            level = h.getLevel();
            for (var p : BlockPos.betweenClosed(1, 2, 1, 19, 2, 16)) h.setBlock(p, Blocks.STONE);
            var home = WorkshopPlanningGameTests.table(h, new BlockPos(4, 3, 4));
            var receiver = WorkshopPlanningGameTests.table(h, RECEIVER);
            crew = new CrewAccountingGameTests.Crew(home, ArtisanGolemGameTests.artisan(h, home, Direction.EAST));
            producer = ArtisanGolemGameTests.artisan(h, home, Direction.WEST);
            path = new CrewAccountingGameTests.Path(h, crew);
            path.owner.setPos(Vec3.atBottomCenterOf(home.getBlockPos().north(2)));
            path.owner.getInventory().selected = 2;
            path.owner.setShiftKeyDown(false);
            brake = crew.worker.getBlockPos().north();
            level.setBlockAndUpdate(brake, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
            var dock = home.getBlockPos().south();
            level.setBlockAndUpdate(dock, ArtisanGolemContent.BLOCK.get().defaultBlockState()
                    .setValue(AbstractMechanicalGolemBlock.FACING, Direction.SOUTH));
            courier = (ArtisanGolemEntity) level.getBlockEntity(dock);
            route = courier.mobility;
            var cell = new ItemStack(EquipmentContent.CELL.get());
            DriveBattery.receive(cell, 24000);
            route.fittings.setStackInSlot(0, cell);
            h.assertTrue(route.register(path.owner, receiver.getBlockPos(), Direction.NORTH), "link refused");
            linked = route.ports().getFirst();
            h.assertTrue(linked.receiver() != null && linked.current(level) && route.table() == home, "wrong endpoint");
            route.sample(crew.bricks);
            route.nextMode();
            h.assertTrue(home.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "coordinator");
            crew.put(crew.bricks, 64);
            h.assertTrue(home.setReserveStacks(crew.bricks, 1), "reserve");
            edit(CoordinatorMenu.Action.SAVE, 0);
            orderId = crew.order().id();
            preview = new ExpeditionPreview(orderId);
            audit();
        }

        void edit(CoordinatorMenu.Action action, long id) {
            var player = path.owner;
            var menu = new CoordinatorMenu(4, player.getInventory(), crew.table.getBlockPos(), crew.table);
            player.containerMenu = menu;
            menu.apply(player, new CoordinatorMenu.Edit(4, action, id, crew.bricks, crew.recipe, true, 68));
            player.containerMenu = player.inventoryMenu;
        }

        void lever(boolean paused) {
            var p = path.owner;
            p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(brake), Direction.UP, brake, false));
            h.assertTrue(crew.worker.isPausedByRedstone() == paused && !producer.isPausedByRedstone(), "builder brake");
        }

        void usePaper() {
            var p = path.owner;
            var target = crew.worker.getBlockPos();
            p.getInventory().selected = 0;
            h.assertTrue(p.getMainHandItem().is(net.minecraft.world.item.Items.PAPER), "missing assignment paper");
            p.gameMode.useItemOn(p, level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(target), Direction.UP, target, false));
            p.getInventory().selected = 2;
        }

        void button(int action) {
            var p = path.owner;
            var menu = new GolemMobilityMenu(3, p.getInventory(), courier.getBlockPos());
            p.containerMenu = menu;
            h.assertTrue(menu.clickMenuButton(p, action), "route action rejected " + action);
            p.containerMenu = p.inventoryMenu;
        }

        ProjectTableEntity live() {
            return (ProjectTableEntity) level.getBlockEntity(linked.pos());
        }

        void supply(int n) {
            var table = live();
            for (int left = n; left > 0; left -= 64)
                h.assertTrue(table.depositDrawer(-1, crew.bricks.copyWithCount(Math.min(64, left)), false).isEmpty(),
                        "fixture receiver overflow");
            supplied += n;
        }

        void audit() {
            var home = crew.table;
            var row = crew.order();
            var cargo = route.cargo();
            long source = home.physicalSupply(crew.bricks), raw = home.physicalSupply(crew.stone);
            var receiver = live();
            long received = receiver.physicalSupply(crew.bricks);
            int laid = path.laid();
            var state = raw + "/" + source + "/" + row.pending() + "/" + cargo.getCount() + "/" + received
                    + "/" + laid + " " + route.phase();
            if (!state.equals(previous)) {
                LogUtils.getLogger().info("K2_PICKUP {} t={} stone/home/pending/cargo/live/path={} DU={}",
                        name, h.getTick(), state, route.charge());
                previous = state;
            }
            if (row.pending() == 4 && producer.pendingUnits(crew.bricks) == 4) sawPayment = true;
            h.assertTrue(row.id() == orderId && row.keepStock() && row.quantity() == 68 && row.stock() == source
                    && home.protectedUnits(crew.bricks) == 64 && source >= 64 && home.availableSupply(crew.bricks) == source - 64
                    && home.countItem(STONE_BRICKS) == source && receiver.countItem(STONE_BRICKS) == received + named.getCount()
                    && (named.isEmpty() || receiver.physicalSupply(named) == named.getCount())
                    && (cargo.isEmpty() || ItemStack.isSameItemSameComponents(cargo, crew.bricks))
                    && raw + source + row.pending() + cargo.getCount() + received + laid == 64L + stoneAdded + supplied + handLaid,
                    name + " ledger " + state);
            if (!manual) h.assertTrue(!route.enabled(), name + " silently enabled ordinary delivery");
            if (route.away()) h.assertTrue(laid == handLaid && source == 64, name + " spent before redocking " + state);
        }

        MobileGolem walker() {
            var state = courier.saveCustomOnly(level.registryAccess()).getCompound("Mobility");
            return (MobileGolem) level.getEntity(state.getUUID("Mobile"));
        }

        void supplyKit() {
            stoneAdded += 4;
            crew.put(crew.stone, 4);
            audit();
        }

        CompoundTag view() {
            return preview.read(path.owner, crew.table, crew.table.coordinator().orders(crew.table));
        }

        void preferReceiver() {
            long token = view().getLong("Choice");
            h.assertTrue(token != 0 && preview.choose(path.owner, crew.table, token, false), "one-time choice refused");
            var selected = view();
            undoBeforePickup = selected.getLong("Choice");
            h.assertTrue(selected.getBoolean("PreferPort") && undoBeforePickup != 0 && !route.enabled()
                    && !route.away() && crew.table.physicalSupply(crew.bricks) == 64 && crew.paid() == 0,
                    "choice moved stock, started a job or changed ordinary delivery");
        }

        void manualControls() {
            manual = true;
            lever(true);
            button(1);
            h.assertTrue(route.enabled(), "manual Deliver off");
        }

        void releaseBuilder() {
            if (manual) lever(false);
            h.assertTrue(!crew.worker.isPausedByRedstone() && route.enabled() == manual, "unexpected hardware change");
        }

        GameTestSequence pickup() {
            return pickup(this::preferReceiver);
        }

        GameTestSequence pickup(Runnable choose) {
            h.onEachTick(this::audit);
            return h.startSequence().thenIdle(35).thenExecute(() -> {
                var view = view();
                h.assertTrue(!crew.worker.isPausedByRedstone() && view.getBoolean("Paving") && !route.enabled()
                        && route.mode() == GolemMobility.Mode.DELIVER && !route.away() && live().isEmpty()
                        && view.getInt("Pavers") == 4 && view.getLong("Free") == 0 && crew.paid() == 0
                        && view.contains("Send") && view.contains("Pave"), "opening state " + view);
                choose.run();
                supplyKit();
            }).thenWaitUntil(() -> h.assertTrue(route.phase() == GolemMobility.Phase.OUTBOUND
                    && walker().position().distanceToSqr(route.home()) > 1, "waiting for pickup " + route.status()))
                    .thenExecute(() -> {
                        var body = walker();
                        firstTrip = body.trip();
                        var plot = Blueprints.active(VillageCommissions.ledger(path.owner));
                        var saved = courier.saveCustomOnly(level.registryAccess()).getCompound("Mobility");
                        var refund = saved.getCompound("ReturnTo");
                        var sender = new GolemMobility.Port(BlockPos.of(refund.getLong("Pos")),
                                Direction.byName(refund.getString("Face")), refund.getUUID("Receiver"));
                        h.assertTrue(sender.current(level) && sender.pos().equals(crew.table.getBlockPos())
                                && saved.getCompound("Destination").getUUID("Receiver").equals(linked.receiver())
                                && crew.worker.buildOrder().assignedTo(path.owner, crew.table, plot),
                                "wrong return installation, receiver or path");
                        h.assertTrue(sawPayment && route.owns(body) && body.pathAttempts() > 0 && linked.current(level)
                                && ItemStack.matches(route.cargo(), crew.bricks.copyWithCount(4)) && crew.paid() == 0
                                && path.laid() == 0 && live().isEmpty(), "missing paid walking trip");
                        if (!manual) h.assertTrue(!preview.choose(path.owner, crew.table, undoBeforePickup, true),
                                "stale Undo accepted for a paid trip");
                        var view = view();
                        h.assertTrue(view.getBoolean("SingleTrip") == !manual && !view.getBoolean("PreferPort")
                                && view.getLong("Choice") == 0 && !view.contains("Send") && !view.contains("Pave") && view.getLong("Free") == 0
                                && view.getString("Port").contains("cargo 4"), "offered paid bricks again " + view);
                    });
        }

        void reloadTrip() {
            var regs = level.registryAccess();
            var data = courier.saveCustomOnly(regs);
            var old = walker();
            var entity = old.saveWithoutId(new CompoundTag());
            old.discard();
            courier.loadCustomOnly(data, regs);
            var fresh = MobileGolemContent.TYPE.get().create(level);
            fresh.load(entity);
            h.assertTrue(level.addFreshEntity(fresh) && walker() == fresh && route.owns(fresh)
                    && firstTrip.equals(fresh.trip()) && view().getBoolean("SingleTrip")
                    && ItemStack.matches(route.cargo(), crew.bricks.copyWithCount(4)), "reloaded the wrong trip");
        }

        void finish(GameTestSequence seq, int returned, int laid) {
            seq.thenWaitUntil(() -> h.assertTrue(route.phase() == GolemMobility.Phase.RETURNING, "waiting for turn"))
                    .thenExecute(() -> {
                        audit();
                        h.assertTrue(route.owns(walker()) && walker().trip().equals(firstTrip)
                                && route.cargo().getCount() == returned && live().physicalSupply(crew.bricks) == supplied + 4 - returned,
                                name + " wrong load turning back");
                    }).thenWaitUntil(() -> h.assertTrue(!route.away() && path.laid() == laid, "waiting for refund and paving"));
            nextLoad(seq, 4 - returned, laid);
        }

        // The choice runs later on the server, so read the mode at the second supply.
        boolean repeat(int sent) {
            return manual && sent == 4;
        }

        void nextLoad(GameTestSequence seq, int sent, int laid) {
            // Brake the builder again only for a successful manual delivery, to isolate repeat behavior.
            seq.thenIdle(85).thenExecute(() -> {
                checkEnd(1, supplied + sent, laid);
                var view = view();
                LogUtils.getLogger().info("K2_PICKUP {} next port=[{}] enabled={} current={}",
                        name, view.getString("Port"), route.enabled(), route.ports().getFirst().current(level));
                if (repeat(sent)) lever(true);
                if (!manual) h.assertTrue(!view.getBoolean("PreferPort") && !view.getBoolean("SingleTrip")
                        && !view.getBoolean("Sending"), "choice survived after return");
                supplyKit();
            }).thenWaitUntil(() -> h.assertTrue(crew.paid() == 4, "waiting for new production payment"))
                    .thenWaitUntil(() -> h.assertTrue(!route.away() && crew.paid() == 0 && path.laid() == (repeat(sent) ? 0 : 4)
                            && live().physicalSupply(crew.bricks) == supplied + sent + (repeat(sent) ? 4 : 0),
                            "waiting for second batch " + previous))
                    .thenIdle(85).thenExecute(() -> {
                        checkEnd(2, supplied + sent + (repeat(sent) ? 4 : 0), repeat(sent) ? 0 : 4);
                        level.removePlayerImmediately(path.owner, Entity.RemovalReason.DISCARDED);
                        h.succeed();
                    });
        }

        void checkEnd(int batches, int received, int laid) {
            audit();
            var ground = new AABB(crew.table.getBlockPos()).minmax(new AABB(linked.pos()));
            for (var gap : path.missing) {
                ground = ground.minmax(new AABB(gap));
                h.assertTrue(level.isEmptyBlock(gap) || level.getBlockState(gap).is(Blocks.STONE_BRICKS),
                        "wrong block in a path cell");
            }
            h.assertTrue(!route.away() && route.cargo().isEmpty() && producer.batches() + crew.worker.batches() + courier.batches() == batches
                    && crew.paid() == 0 && (manual || !route.enabled()) && crew.table.physicalSupply(crew.stone) == 0
                    && crew.table.physicalSupply(crew.bricks) == 64L + stoneAdded + supplied + handLaid - received - laid
                    && live().physicalSupply(crew.bricks) == received && path.laid() == laid
                    && level.getEntitiesOfClass(ItemEntity.class, ground.inflate(1.5), e -> e.getItem().is(STONE_BRICKS)).isEmpty(),
                    name + " unstable outcome");
            LogUtils.getLogger().info("K2_PICKUP {} batches={} stable=85 live={} path={} supplied={} hand={} free={} enabled={} named={}",
                    name, batches, received, laid, supplied, handLaid, crew.table.availableSupply(crew.bricks),
                    route.enabled(), named.getCount());
        }
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void activeBuilderAfterPickupCannotSeizeDelivery(GameTestHelper h) {
        var t = new Trip(h, "once");
        t.finish(t.pickup().thenExecute(t::releaseBuilder), 0, 0);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void fullAfterPickupReturnsFourForPaving(GameTestHelper h) {
        var t = new Trip(h, "full");
        t.finish(t.pickup().thenExecute(() -> {
            t.supply(256);
            t.releaseBuilder();
        }), 4, 4);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void twoHelpedBricksLeaveOnlyTwoToDeliverAfterReload(GameTestHelper h) {
        var t = new Trip(h, "help-two");
        t.finish(t.pickup().thenExecute(() -> {
            t.supply(2);
            t.reloadTrip();
            t.releaseBuilder();
        }), 2, 2);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void fourHelpedBricksReleaseTheEntireLoadToPaving(GameTestHelper h) {
        var t = new Trip(h, "help-four");
        t.finish(t.pickup().thenExecute(() -> {
            t.supply(4);
            t.releaseBuilder();
        }), 4, 4);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void namedBricksAtArrivalDoNotSatisfyPlainDemand(GameTestHelper h) {
        var t = new Trip(h, "named");
        t.finish(t.pickup().thenExecute(() -> {
            t.named = t.crew.bricks.copyWithCount(4);
            t.named.set(DataComponents.CUSTOM_NAME, Component.literal("Engraved"));
            h.assertTrue(t.live().depositDrawer(-1, t.named.copy(), false).isEmpty(), "named deposit refused");
            t.releaseBuilder();
        }), 0, 0);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void newInstallationCannotClaimItsPredecessorsBricks(GameTestHelper h) {
        var t = new Trip(h, "replaced");
        t.finish(t.pickup().thenExecute(() -> {
            var old = t.live();
            t.level.removeBlock(t.linked.pos(), false);
            var fresh = WorkshopPlanningGameTests.table(h, RECEIVER);
            var now = GolemMobility.Port.link(t.level, t.linked.pos(), t.linked.face());
            h.assertTrue(old.isRemoved() && fresh == t.live() && now.current(t.level) && !t.linked.current(t.level)
                    && !now.receiver().equals(t.linked.receiver()), "fresh installation needs distinct identity");
            t.releaseBuilder();
        }), 4, 4);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void lockRevokesAccessWithoutChangingIdentity(GameTestHelper h) {
        var t = new Trip(h, "revoked");
        t.finish(t.pickup().thenExecute(() -> {
            var regs = t.level.registryAccess();
            var tag = t.live().saveCustomOnly(regs);
            new LockCode("K2 key").addToTag(tag);
            t.live().loadCustomOnly(tag, regs);
            h.assertTrue(t.linked.current(t.level) && !t.route.allowed(t.linked.pos()), "expected same locked table");
            t.releaseBuilder();
        }), 4, 4);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void coldSavedLinkCannotLoadItsChunkToSpend(GameTestHelper h) {
        var t = new Trip(h, "cold");
        // The player keeps the room loaded. Stage the two saved positions in a genuinely absent chunk.
        var cold = t.linked.pos().offset(4096, 0, 0);
        Runnable checkCold = () -> h.assertTrue(!t.level.hasChunkAt(cold)
                && t.level.getChunkSource().getChunkNow(cold.getX() >> 4, cold.getZ() >> 4) == null, "chunk warmed");
        t.finish(t.pickup().thenExecute(() -> {
            checkCold.run();
            var regs = t.level.registryAccess();
            var saved = t.courier.saveCustomOnly(regs);
            var state = saved.getCompound("Mobility");
            state.getCompound("Destination").putLong("Pos", cold.asLong());
            state.getList("Ports", Tag.TAG_COMPOUND).getCompound(0).putLong("Pos", cold.asLong());
            t.courier.loadCustomOnly(saved, regs);
            var port = t.route.ports().getFirst();
            h.assertTrue(port.pos().equals(cold) && port.receiver().equals(t.linked.receiver())
                    && !port.current(t.level) && !t.route.allowed(cold), "unknown port admitted");
            h.onEachTick(checkCold);
            t.releaseBuilder();
        }), 4, 4);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void playerPavesOneThenRecallsTheSingleDelivery(GameTestHelper h) {
        var t = new Trip(h, "help-cancel");
        t.finish(t.pickup().thenExecute(() -> {
            var p = t.path.owner;
            var start = p.position();
            var gap = t.path.missing.getFirst();
            p.setPos(Vec3.atBottomCenterOf(gap.north(2).above()));
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(STONE_BRICKS));
            p.gameMode.useItemOn(p, t.level, p.getMainHandItem(), InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atBottomCenterOf(gap), Direction.UP, gap.below(), false));
            h.assertTrue(p.getMainHandItem().isEmpty() && t.path.laid() == 1, "hand placement did not spend one");
            t.handLaid = 1;
            p.setPos(start);
            t.releaseBuilder();
            t.route.recall();
            h.assertTrue(!t.route.enabled(), "route still on");
        }), 4, 4);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void manualDeliveryRemainsIndependentOfReceiverKeepOrder(GameTestHelper h) {
        var t = new Trip(h, "help-receiver");
        var table = t.live();
        h.assertTrue(table.installModule(new ItemStack(CoordinatorContent.MODULE.get()))
                && table.coordinator().add(t.level, t.crew.bricks, t.crew.recipe, true, 4, 0) > 0, "receiver Keep 4");
        t.finish(t.pickup(t::manualControls).thenExecute(() -> {
            long before = table.revision();
            t.supply(4);
            var row = table.coordinator().orders(table).getFirst();
            h.assertTrue(before != table.revision() && row.stock() == row.quantity() && row.pending() == 0
                    && t.linked.current(t.level), "receiver needs four more");
            t.releaseBuilder();
        }), 0, 0);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 700)
    public static void recallAloneAllowsANewTripFromTheSameRefund(GameTestHelper h) {
        var t = new Trip(h, "recall");
        var seq = t.pickup(t::manualControls).thenExecute(() -> {
            t.button(3);
            h.assertTrue(t.route.enabled() && t.route.phase() == GolemMobility.Phase.RETURNING
                    && t.route.cargo().getCount() == 4, "one recall must retain the load and route");
        }).thenWaitUntil(() -> h.assertTrue(!t.route.away(), "waiting for recall refund"))
                .thenExecute(() -> h.assertTrue(t.crew.table.availableSupply(t.crew.bricks) == 4
                        && t.live().isEmpty() && t.route.cargo().isEmpty(), "wrong recall refund"))
                .thenWaitUntil(() -> h.assertTrue(t.route.phase() == GolemMobility.Phase.OUTBOUND, "waiting for retry"))
                .thenExecute(() -> {
                    h.assertTrue(t.route.owns(t.walker()) && !t.walker().trip().equals(t.firstTrip)
                            && t.route.cargo().getCount() == 4, "retry must have its own identity");
                    t.releaseBuilder();
                }).thenWaitUntil(() -> h.assertTrue(!t.route.away(), "retry still away"));
        t.nextLoad(seq, 4, 0);
    }

    @GameTest(batch = BATCH, template = "works_lot", timeoutTicks = 800)
    public static void cancellingBothJobsAfterPartialArrivalPreservesOnlyTheRemainder(GameTestHelper h) {
        var t = new Trip(h, "late-off");
        var original = t.crew.worker.buildOrder();
        var seq = t.pickup(t::manualControls).thenExecute(() -> {
            t.supply(254);
            t.releaseBuilder();
        }).thenWaitUntil(() -> h.assertTrue(t.route.phase() == GolemMobility.Phase.RETURNING, "waiting for partial"))
                .thenExecute(() -> {
                    h.assertTrue(t.live().physicalSupply(t.crew.bricks) == 256 && t.route.cargo().getCount() == 2,
                            "expected two delivered and two held");
                    t.usePaper();
                    t.button(1);
                    var regs = t.level.registryAccess();
                    t.courier.loadCustomOnly(t.courier.saveCustomOnly(regs), regs);
                    h.assertTrue(!t.route.enabled() && t.route.owns(t.walker()) && t.walker().trip().equals(t.firstTrip)
                            && t.route.cargo().getCount() == 2 && t.crew.worker.buildOrder() == null, "late cancellation");
                }).thenWaitUntil(() -> h.assertTrue(!t.route.away(), "waiting for two to come home"))
                .thenIdle(85).thenExecute(() -> {
                    t.checkEnd(1, 256, 0);
                    var plot = Blueprints.active(VillageCommissions.ledger(t.path.owner));
                    h.assertTrue(!original.current(plot) && t.crew.table.availableSupply(t.crew.bricks) == 2,
                            "cancelled assignment spent the refund");
                    // The former builder can pick up an unpaid Keep job while the courier comes home.
                    // Try the player's paper first. Pause only if the station has taken that worker.
                    var worker = t.crew.worker;
                    boolean shared = worker.stationJob() != null;
                    t.usePaper();
                    boolean retry = worker.buildOrder() == null;
                    LogUtils.getLogger().info("K2_PICKUP late-off paper shared={} paid={} retry={} status=[{}]",
                            shared, worker.dispatchPaid(), retry, worker.status());
                    if (retry) {
                        h.assertTrue(shared && !worker.dispatchPaid() && worker.stationJob() != null
                                && worker.stationJob().orderId() == t.orderId,
                                "paper refused without an unpaid station assignment");
                        t.edit(CoordinatorMenu.Action.PAUSE, t.orderId);
                        h.assertTrue(t.crew.order().paused(), "could not pause Keep");
                    }
                }).thenWaitUntil(() -> h.assertTrue(t.crew.worker.stationJob() == null, "waiting for Keep to release worker"))
                .thenExecute(() -> {
                    boolean paused = t.crew.order().paused();
                    if (paused) t.usePaper();
                    var plot = Blueprints.active(VillageCommissions.ledger(t.path.owner));
                    var replacement = t.crew.worker.buildOrder();
                    h.assertTrue(replacement != null && replacement.assignedTo(t.path.owner, t.crew.table, plot)
                            && !original.current(plot) && original.copy().equals(replacement.copy()),
                            "reassignment must change the token for the same blueprint");
                    if (paused) t.edit(CoordinatorMenu.Action.RESUME, t.orderId);
                    h.assertTrue(!t.crew.order().paused() && t.crew.table.availableSupply(t.crew.bricks) == 2,
                            "reassignment consumed the refund or left Keep paused");
                    LogUtils.getLogger().info("K2_PICKUP late-off reassigned=true resumed={} free=2", paused);
                }).thenWaitUntil(() -> h.assertTrue(t.path.laid() == 2, "waiting for reassigned builder"));
        t.nextLoad(seq, 2, 2);
    }
}
