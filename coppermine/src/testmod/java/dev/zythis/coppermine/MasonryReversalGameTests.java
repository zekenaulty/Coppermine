package dev.zythis.coppermine;

import static net.minecraft.world.item.Items.BRICK;
import static net.minecraft.world.item.Items.PAPER;
import static net.minecraft.world.item.Items.STONE;
import static net.minecraft.world.item.Items.STONE_BRICKS;

import com.mojang.logging.LogUtils;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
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

/** K1 street at 16 producer RPM. Check both destinations for two real batches. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MasonryReversalGameTests {
    private static final String BATCH = "masonry_reversal";
    private enum Choice { PAVE, SEND, HOLD }
    private enum Change { NONE, WHILE_PAID, WHEN_FREE, BEFORE_REFILL, ONCE, UNDO }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void paveAndRefill(GameTestHelper h) {
        new Street(h, "Pave", Choice.PAVE, Change.NONE);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void sendAndRefill(GameTestHelper h) {
        new Street(h, "Send", Choice.SEND, Change.NONE);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void reverseBeforePickup(GameTestHelper h) {
        new Street(h, "ToPave", Choice.SEND, Change.WHILE_PAID);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void reverseBeforePlacement(GameTestHelper h) {
        new Street(h, "ToSend", Choice.PAVE, Change.WHILE_PAID);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void stopDeliverWithFourFree(GameTestHelper h) {
        new Street(h, "FourFree", Choice.SEND, Change.WHEN_FREE);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void sendAfterPaving(GameTestHelper h) {
        new Street(h, "PaveSend", Choice.PAVE, Change.BEFORE_REFILL);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void paveAfterReturn(GameTestHelper h) {
        new Street(h, "SendPave", Choice.SEND, Change.BEFORE_REFILL);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void oneTripThenPaveWithoutTouchingEitherWorker(GameTestHelper h) {
        new Street(h, "Once", Choice.SEND, Change.ONCE);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1100)
    public static void undoOneTripWhileProducerIsPaid(GameTestHelper h) {
        new Street(h, "Undo", Choice.PAVE, Change.UNDO);
    }

    private record Reading(int stone, long home, int floor, long free, long pending, int cargo,
                           long receiver, int placed, GolemMobility.Phase phase) {}

    private static final class Street {
        final GameTestHelper h;
        final ServerLevel level;
        final String name;
        final Choice first;
        final Change change;
        final ServerPlayer player;
        final ProjectTableEntity home, receiver;
        final ArtisanGolemEntity producer, builder, courier;
        final GolemMobility drive;
        final BlockPos lever, corner;
        final List<BlockPos> gaps;
        final List<ConstructionPlan.Cell> path;
        final ItemStack bricks = new ItemStack(STONE_BRICKS);
        long start, orderId, settled = -1;
        int batch = 1, pickups, arrivals;
        boolean paid, stopped;
        boolean usingOffer() { return change == Change.ONCE || change == Change.UNDO; }
        Reading last;

        Street(GameTestHelper h, String name, Choice initial, Change change) {
            this.h = h;
            this.name = name;
            this.change = change;
            first = change == Change.WHILE_PAID || change == Change.WHEN_FREE ? opposite(initial) : initial;
            level = h.getLevel();
            for (var p : BlockPos.betweenClosed(1, 2, 1, 19, 2, 16)) h.setBlock(p, Blocks.STONE);
            player = VillageBoardGameTests.viewer(level, "K2" + name);
            CommissionRewardGameTests.login(player);
            player.setShiftKeyDown(false);
            corner = h.absolutePos(new BlockPos(17, 3, 7));
            player.setPos(Vec3.atBottomCenterOf(corner.north()));
            level.addNewPlayer(player);
            gaps = List.of(corner.south().west(1), corner.south().west(2),
                    corner.south().west(3), corner.south().west(4));
            path = preparePath();

            home = WorkshopPlanningGameTests.table(h, new BlockPos(6, 3, 6));
            receiver = WorkshopPlanningGameTests.table(h, new BlockPos(6, 3, 15));
            var at = home.getBlockPos();
            player.setPos(Vec3.atBottomCenterOf(at.north(2)));
            h.assertTrue(home.canOpen(player) && receiver.canOpen(player)
                    && home.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "table access");
            producer = ArtisanGolemGameTests.artisan(h, home, Direction.WEST);
            RollCrusherGameTests.motor(level, at.east(2), Direction.WEST, 16);
            builder = ArtisanGolemGameTests.artisan(h, home, Direction.EAST);
            lever = builder.getBlockPos().north();
            level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
            use(lever);

            level.setBlockAndUpdate(at.south(), ArtisanGolemContent.BLOCK.get().defaultBlockState()
                    .setValue(AbstractMechanicalGolemBlock.FACING, Direction.SOUTH));
            courier = (ArtisanGolemEntity) level.getBlockEntity(at.south());
            drive = courier.mobility;
            var cell = new ItemStack(EquipmentContent.CELL.get());
            DriveBattery.receive(cell, 24000);
            h.assertTrue(drive.fittings.insertItem(0, cell, false).isEmpty()
                    && drive.register(player, receiver.getBlockPos(), Direction.NORTH)
                    && drive.ports().getFirst().current(level), "receiving face");
            drive.nextMode();
            drive.sample(bricks);
            h.assertTrue(drive.mode() == GolemMobility.Mode.DELIVER && !drive.enabled() && drive.table() == home,
                    "delivery setup");
            h.assertTrue(home.depositDrawer(-1, bricks.copyWithCount(64), false).isEmpty()
                    && home.setReserveStacks(bricks, 1), "protected stack");
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PAPER));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(BRICK));
            use(builder.getBlockPos());
            h.assertTrue(builder.buildOrder() != null && builder.buildOrder().masonry()
                    && builder.buildOrder().current(plot()) && !builder.buildOrder().mobile(), "paper assignment");
            player.getInventory().selected = 1;

            h.runAfterDelay(20, () -> begin(initial));
            h.onEachTick(() -> {
                if (last != null) observe();
            });
        }

        CompoundTag plot() {
            return VillageCommissions.ledger(player).getCompound(Blueprints.PERSONAL);
        }

        List<ConstructionPlan.Cell> preparePath() {
            var plan = VillageBlueprint.WALK;
            for (var c : plan.cells(corner.above(), Direction.SOUTH))
                if (!gaps.contains(c.pos())) level.setBlockAndUpdate(c.pos(), c.sample(false));
            var ticket = new CompoundTag();
            ticket.putString("Design", plan.name());
            var sheet = Blueprints.print(player, ticket, plan.title, false);
            Copperline.child(VillageCommissions.ledger(player), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
            h.assertTrue(Blueprints.place(player, sheet, corner, Direction.SOUTH), "personal footpath");
            return Blueprints.cells(player, plot());
        }

        void use(BlockPos pos) {
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        }

        void feed() {
            h.assertTrue(home.countItem(STONE) == 0
                    && home.depositDrawer(-1, new ItemStack(STONE, 4), false).isEmpty(), "four fresh stone");
        }

        void begin(Choice initial) {
            h.assertTrue(Math.abs(producer.getSpeed()) == 16 && Math.abs(builder.getSpeed()) == 256
                    && builder.isPausedByRedstone() && !producer.isPausedByRedstone()
                    && drive.charge() == 24000, "check motors, brake and spring");
            var menu = new CoordinatorMenu(4, player.getInventory(), home.getBlockPos(), home);
            player.containerMenu = menu;
            menu.apply(player, new CoordinatorMenu.Edit(4, CoordinatorMenu.Action.SAVE, 0, bricks,
                    ResourceLocation.withDefaultNamespace("stone_bricks"), true, 68));
            player.containerMenu = player.inventoryMenu;
            var orders = home.coordinator().orders(home);
            h.assertTrue(orders.size() == 1, "one Keep 68");
            orderId = orders.getFirst().id();
            use(lever); // Give the active builder a full cycle before choosing, with no raw stock yet.
            h.runAfterDelay(20, () -> chooseAndSupply(initial));
        }

        void chooseAndSupply(Choice initial) {
            start = h.getTick();
            var trip = new CoordinatorMenu(5, player.getInventory(), home.getBlockPos(), home);
            player.containerMenu = trip;
            h.assertTrue(trip.clickMenuButton(player, CoordinatorMenu.TRIP), "open Trip");
            trip.broadcastChanges();
            player.containerMenu = player.inventoryMenu;
            var preview = trip.snapshot.getCompound("Trip");
            h.assertTrue(preview.getBoolean("Paving") && !preview.getBoolean("Sending")
                    && preview.getInt("Pavers") == 4 && !builder.isPausedByRedstone() && !drive.enabled(),
                    "expected assigned running builder and idle courier " + preview);
            var empty = new Reading(0, 64, 64, 0, 0, 0, 0, 0, GolemMobility.Phase.DOCKED);
            h.assertTrue(read().equals(empty), "different opening state");
            trace(empty);
            if (usingOffer()) {
                request(false);
                if (change == Change.ONCE) {
                    // Same ticking chunks, outside the old spherical proximity gate before
                    // payment. The first trip still wins and the refill still paves.
                    player.setNoGravity(true);
                    player.setPos(player.position().add(0, 150, 0));
                    h.assertFalse(player.blockPosition().closerThan(corner, 128), "builder still nearby");
                }
                if (change == Change.UNDO) h.runAfterDelay(20, () -> {
                    var before = read();
                    h.assertTrue(before.pending == 4 && before.free == 0 && before.cargo == 0, "undo timing");
                    request(true);
                    h.assertTrue(read().equals(before), "undo changed paid work");
                });
            } else controls(initial);
            h.assertTrue(read().equals(empty), "choice moved stock");
            feed();
            trace(read());
            if (change == Change.WHILE_PAID) {
                h.runAfterDelay(20, () -> reverse(Choice.HOLD));
                h.runAfterDelay(40, () -> reverse(first));
            }
        }

        void request(boolean cancel) {
            var menu = new CoordinatorMenu(cancel ? 7 : 6, player.getInventory(), home.getBlockPos(), home);
            player.containerMenu = menu;
            h.assertTrue(menu.clickMenuButton(player, CoordinatorMenu.TRIP), "reopen Trip");
            menu.broadcastChanges();
            var view = menu.snapshot.getCompound("Trip");
            long token = view.getLong("Choice");
            h.assertTrue(token != 0 && view.getBoolean("PreferPort") == cancel, "missing action " + view);
            var action = cancel ? CoordinatorMenu.Action.UNDO_SEND : CoordinatorMenu.Action.SEND_ONCE;
            menu.apply(player, new CoordinatorMenu.Edit(menu.containerId, action, token, ItemStack.EMPTY, null, false, 0));
            var after = menu.snapshot.getCompound("Trip");
            player.containerMenu = player.inventoryMenu;
            h.assertTrue(after.getBoolean("PreferPort") == !cancel && !drive.enabled()
                    && !builder.isPausedByRedstone(), "wrong state " + after);
            LogUtils.getLogger().info("K2_STREET {} t={} preferPort={} {}", name, h.getTick() - start, !cancel, read());
        }

        Choice opposite(Choice choice) {
            return choice == Choice.PAVE ? Choice.SEND : Choice.PAVE;
        }

        void reverse(Choice choice) {
            var before = read();
            h.assertTrue(before.equals(new Reading(0, 64, 64, 0, 4, 0, 0, 0, GolemMobility.Phase.DOCKED))
                    && producer.pendingUnits(bricks) == 4, "missed reversal window " + before);
            controls(choice);
            h.assertTrue(before.equals(read()), "changing controls moved stock");
        }

        // Manual baseline. Keep the same physical readback when exercising a candidate decision.
        void controls(Choice choice) {
            h.assertFalse(drive.away(), "never seize a paid load");
            boolean brake = choice != Choice.PAVE && builder.buildOrder() != null;
            if (drive.enabled() && choice != Choice.SEND) toggleDelivery();
            if (builder.isPausedByRedstone() != brake) use(lever);
            if (!drive.enabled() && choice == Choice.SEND) toggleDelivery();
            h.assertTrue(builder.isPausedByRedstone() == brake && drive.enabled() == (choice == Choice.SEND)
                    && !producer.isPausedByRedstone(), "manual controls " + choice);
            LogUtils.getLogger().info("K2_STREET {} t={} brake={} Deliver={} {}", name, h.getTick() - start,
                    brake, drive.enabled(), read());
        }

        void toggleDelivery() {
            var menu = new GolemMobilityMenu(3, player.getInventory(), courier.getBlockPos());
            player.containerMenu = menu;
            h.assertTrue(menu.clickMenuButton(player, 1), "Deliver switch refused");
            player.containerMenu = player.inventoryMenu;
        }

        Reading read() {
            h.assertTrue(level.getBlockEntity(home.getBlockPos()) == home
                    && level.getBlockEntity(receiver.getBlockPos()) == receiver, "table changed");
            int placed = 0;
            for (var pos : gaps) {
                if (level.getBlockState(pos).is(Blocks.STONE_BRICKS)) placed++;
                else h.assertTrue(level.isEmptyBlock(pos), "wrong block at " + pos);
            }
            for (var c : path) {
                var pos = corner.offset(c.offset());
                if (!gaps.contains(pos)) h.assertTrue(c.matches(level, pos), "changed neighboring cell " + pos);
            }
            var orders = home.coordinator().orders(home);
            h.assertTrue(orders.size() == 1, "another order");
            var order = orders.getFirst();
            long held = home.physicalSupply(bricks), there = receiver.physicalSupply(bricks);
            h.assertTrue(order.id() == orderId && order.keepStock() && !order.paused() && order.quantity() == 68
                    && order.stock() == held && home.countItem(STONE_BRICKS) == held
                    && receiver.countItem(STONE_BRICKS) == there, "order or live inventory mismatch");
            var cargo = drive.cargo();
            h.assertTrue(cargo.isEmpty() || ItemStack.matches(cargo, bricks.copyWithCount(4)), "wrong cargo");
            return new Reading(home.countItem(STONE), held, home.protectedUnits(bricks), home.availableSupply(bricks),
                    order.pending(), cargo.getCount(), there, placed, drive.phase());
        }

        void trace(Reading r) {
            if (!r.equals(last)) {
                LogUtils.getLogger().info("K2_STREET {} t={} batch={} {} DU={}", name, h.getTick() - start,
                        batch, r, drive.charge());
                if (last != null && r.cargo == 4 && last.cargo == 0) {
                    h.assertTrue(paid && r.phase == GolemMobility.Phase.OUTBOUND && r.receiver == last.receiver
                            && r.home == last.home + last.pending - 4, "unexplained pickup");
                    pickups++;
                }
                if (last != null && r.receiver != last.receiver) {
                    h.assertTrue(last.cargo == 4 && r.cargo == 0 && r.receiver == last.receiver + 4
                            && r.phase == GolemMobility.Phase.RETURNING, "unexplained delivery");
                    var face = receiver.getBlockPos().north();
                    var walkers = level.getEntitiesOfClass(MobileGolem.class, new AABB(face).inflate(2), drive::owns);
                    h.assertTrue(walkers.size() == 1 && walkers.getFirst().pathAttempts() > 0
                            && walkers.getFirst().position().distanceToSqr(Vec3.atBottomCenterOf(face)) < 2.25,
                            "no walker at north face");
                    arrivals++;
                }
                if (last != null && r.placed != last.placed)
                    h.assertTrue(paid && r.placed == last.placed + 1 && r.home == last.home + last.pending - 1, "paving debit");
                last = r;
            }
        }

        void observe() {
            var r = read();
            h.assertTrue(settled < 0 || r.equals(last), "stock moved after settling " + r);
            trace(r);
            h.assertTrue(r.floor == 64 && r.home >= 64 && r.free == r.home - 64
                    && r.stone + r.home + r.pending + r.cargo + r.receiver + r.placed == 64 + batch * 4
                    && (r.pending == 0 || r.pending == 4), "stock or reserve " + r);
            if (r.pending == 4 && !paid) {
                var worker = producer.pendingUnits(bricks) == 4 ? producer : builder;
                h.assertTrue(worker.pendingUnits(bricks) == 4 && worker.stationJob() != null
                        && worker.stationJob().orderId() == orderId && (batch == 2 || worker == producer),
                        "missing paid station job");
                LogUtils.getLogger().info("K2_STREET {} t={} batch={} paid_by={} rpm={}", name, h.getTick() - start,
                        batch, worker == producer ? "east" : "west", Math.abs(worker.getSpeed()));
                paid = true;
            }
            if (change == Change.WHEN_FREE && batch == 1 && !stopped && r.free == 4) {
                h.assertTrue(r.pending == 0 && r.cargo == 0 && drive.enabled(), "expected free stock before pickup");
                controls(Choice.HOLD);
                stopped = true;
                h.runAfterDelay(20, () -> {
                    h.assertTrue(read().equals(r), "stock moved while both held");
                    controls(Choice.PAVE);
                });
            }
            // One of each if the player switched. Otherwise the finished path cannot spend twice.
            if (usingOffer())
                h.assertTrue(!drive.enabled() && !builder.isPausedByRedstone(), "ordinary controls changed");
            boolean switched = batch == 2 && (change == Change.BEFORE_REFILL || change == Change.ONCE);
            int deliveries = switched ? 1 : first == Choice.SEND ? batch : 0;
            int paving = first == Choice.PAVE || switched ? 4 : 0;
            h.assertTrue(r.placed <= paving && r.receiver + r.cargo <= 4 * deliveries, "wrong winner " + r);
            if (!paid || r.pending != 0 || drive.away() || r.cargo != 0
                    || r.placed != paving || r.receiver != 4 * deliveries || plot().isEmpty() != (paving == 4)) return;
            if (settled < 0) settled = h.getTick();
            if (h.getTick() - settled < 85) return;
            checkSettlement(r, deliveries, paving);
        }

        void checkSettlement(Reading r, int deliveries, int paving) {
            h.assertTrue(pickups == deliveries && arrivals == deliveries && r.stone == 0
                    && (change != Change.WHEN_FREE || stopped)
                    && producer.batches() + builder.batches() == batch && courier.batches() == 0
                    && (paving == 4 ? builder.buildOrder() == null
                                    : builder.buildOrder() != null && builder.buildOrder().current(plot()))
                    && player.getInventory().countItem(STONE_BRICKS) == 0 && player.getInventory().countItem(STONE) == 0
                    && player.totalExperience == 0 && BuilderSkill.marks(player) == 0
                    && player.getInventory().countItem(PAPER) == 1 && player.getOffhandItem().is(BRICK),
                    "completion or payment " + r);
            var room = new AABB(home.getBlockPos()).minmax(new AABB(receiver.getBlockPos()))
                    .minmax(new AABB(corner)).inflate(2);
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, room,
                    e -> e.getItem().is(STONE_BRICKS) || e.getItem().is(STONE)).isEmpty(), "loose stock");
            LogUtils.getLogger().info("K2_STREET {} t={} settled={} brake={} Deliver={} trips={} {} DU={}",
                    name, h.getTick() - start, batch, builder.isPausedByRedstone(), drive.enabled(), arrivals, r, drive.charge());
            if (usingOffer()) h.assertTrue(home.coordinator().preference() == null, "choice survived settlement");
            if (batch == 1) {
                batch++;
                if (change == Change.BEFORE_REFILL) controls(opposite(first));
                feed();
                trace(read());
                paid = false;
                settled = -1;
            } else {
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                h.succeed();
            }
        }
    }
}
