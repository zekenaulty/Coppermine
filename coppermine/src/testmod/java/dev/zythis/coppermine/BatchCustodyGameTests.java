package dev.zythis.coppermine;

import static net.minecraft.world.item.Items.STONE_BRICKS;

import com.mojang.logging.LogUtils;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #818. Order the operations on the server thread. No concurrent mutation of the level from Java threads. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BatchCustodyGameTests {
    private static final String BATCH = "batch_custody";

    // Keep the actual sided capability, capacity calculation and insertion. Run one other
    // operation just after the last successful fit check, before payment at the sender.
    private static final class Receiver extends ProjectTableEntity {
        Runnable afterFit;
        int checksLeft;
        Receiver(BlockPos pos) { super(pos, ProjectTableContent.BLOCK.get().defaultBlockState()); }

        @Override public ItemStack depositDrawer(int slot, ItemStack stack, boolean simulate) {
            var left = super.depositDrawer(slot, stack, simulate);
            if (simulate && afterFit != null && left.isEmpty() && stack.is(STONE_BRICKS) && --checksLeft == 0) {
                var action = afterFit;
                afterFit = null;
                action.run();
            }
            return left;
        }
    }

    private static final class Pair {
        final GameTestHelper h;
        final CrewAccountingGameTests.Crew crew;
        final CrewAccountingGameTests.Path path;
        final ProjectTableEntity home;
        final Receiver port;
        final ArtisanGolemEntity courier;
        final GolemMobility route;
        final long order;
        final ItemStack plain = new ItemStack(STONE_BRICKS);
        final ItemStack named = plain.copy();
        CoordinatorMenu menu;

        Pair(GameTestHelper h) {
            this.h = h;
            var level = h.getLevel();
            for (var p : BlockPos.betweenClosed(2, 2, 2, 10, 2, 6)) h.setBlock(p, Blocks.STONE);
            home = WorkshopPlanningGameTests.table(h, new BlockPos(4, 3, 4));
            crew = new CrewAccountingGameTests.Crew(home, ArtisanGolemGameTests.artisan(h, home, Direction.NORTH));
            order = crew.start(64, 1, 68, 0);
            path = new CrewAccountingGameTests.Path(h, crew);
            named.set(DataComponents.CUSTOM_NAME, Component.literal("Other contract"));
            var dock = home.getBlockPos().east();
            level.setBlockAndUpdate(dock, ArtisanGolemContent.BLOCK.get().defaultBlockState()
                    .setValue(AbstractMechanicalGolemBlock.FACING, Direction.EAST));
            courier = (ArtisanGolemEntity) level.getBlockEntity(dock);
            route = courier.mobility;
            var battery = new ItemStack(EquipmentContent.CELL.get());
            DriveBattery.receive(battery, 24000);
            route.fittings.setStackInSlot(0, battery);
            route.sample(plain);
            route.nextMode();
            var at = dock.east(5);
            level.setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
            port = new Receiver(at);
            level.setBlockEntity(port);
        }

        void ready(boolean funded) {
            h.assertTrue(route.register(path.owner, port.getBlockPos(), Direction.WEST), "link receiver");
            if (funded) crew.put(plain, 4);
            var player = path.owner;
            player.setPos(Vec3.atBottomCenterOf(home.getBlockPos().north(2)));
            menu = new CoordinatorMenu(8, player.getInventory(), home.getBlockPos(), home);
            player.containerMenu = menu;
            h.assertTrue(menu.clickMenuButton(player, CoordinatorMenu.TRIP), "open Trip");
            menu.broadcastChanges();
            var view = menu.snapshot.getCompound("Trip");
            h.assertTrue(view.getLong("Order") == order && view.getLong("Free") == (funded ? 4 : 0)
                    && view.getLong("Choice") != 0 && !view.getBoolean("Sending") && view.getBoolean("Paving")
                    && view.getCompound("Send").getLong("Port") == 4
                    && view.getCompound("Pave").getLong("Path") == 4, "competing jobs " + view);
            check("ready", funded ? 68 : 64, 0, 0, 0, 0);
        }

        void choose(boolean undo) {
            var view = menu.snapshot.getCompound("Trip");
            long receipt = view.getLong("Choice");
            h.assertTrue(receipt != 0 && view.getBoolean("PreferPort") == undo, "missing choice " + view);
            var action = undo ? CoordinatorMenu.Action.UNDO_SEND : CoordinatorMenu.Action.SEND_ONCE;
            menu.apply(path.owner, new CoordinatorMenu.Edit(menu.containerId, action, receipt, ItemStack.EMPTY, null, false, 0));
            h.assertTrue(!route.enabled(), "one click enabled repeat delivery");
        }

        void released() {
            h.assertTrue(home.coordinator().preference() == null && !route.away() && !route.sendingOnce()
                    && !route.enabled() && route.charge() == 24000, "outstanding preference, charge or trip");
        }

        void check(String step, int stock, int other, int cargo, int delivered, int placed) {
            check(step, stock, other, cargo, delivered, placed, 64);
        }

        void check(String step, int stock, int other, int cargo, int delivered, int placed, int floor) {
            var row = crew.order();
            long demand = new ProductionSettings(ProductionPolicy.KEEP_STOCK, 68).deficit(home, crew.level, plain);
            var load = route.cargo();
            var trace = step + " plain/floor/free/other/pending/cargo/receiver/path/need="
                    + home.physicalSupply(plain) + "/" + home.protectedUnits(plain) + "/" + home.availableSupply(plain)
                    + "/" + home.physicalSupply(named) + "/" + row.pending() + "/" + load.getCount()
                    + "/" + port.physicalSupply(plain) + "/" + path.laid() + "/" + demand;
            LogUtils.getLogger().info("K2CUSTODY {}", trace);
            h.assertTrue(home.physicalSupply(plain) == stock && home.protectedUnits(plain) == floor
                    && home.availableSupply(plain) == Math.max(0, stock - floor) && home.physicalSupply(named) == other
                    && row.id() == order && row.keepStock() && row.quantity() == 68
                    && row.stock() == stock + other && row.pending() == 0 && crew.paid() == 0
                    && demand == Math.max(0, 68 - stock - other) && path.laid() == placed
                    && (cargo == 0 ? load.isEmpty() : ItemStack.matches(load, plain.copyWithCount(cargo)))
                    && port.physicalSupply(plain) == delivered && port.physicalSupplyType(STONE_BRICKS) == delivered
                    && crew.level.getEntitiesOfClass(ItemEntity.class, new AABB(home.getBlockPos()).minmax(new AABB(port.getBlockPos())).inflate(2),
                            e -> e.getItem().is(STONE_BRICKS)).isEmpty(), trace);
        }

        void compete(Runnable action) {
            // An immediate click checks the menu again, reconstructs the offer at pickup,
            // then simulates the four at the live receiver before paying.
            port.checksLeft = 3;
            port.afterFit = action;
            choose(false);
            h.assertTrue(port.afterFit == null, "missed the simulated insertion");
            released();
        }

        ItemStack request(int count) {
            return home.tryWithdrawMatching(stack -> ItemStack.isSameItemSameComponents(stack, plain), count);
        }

        void pave() {
            var result = crew.worker.buildOrder().advance(path.owner, crew.worker, home);
            h.assertTrue(result != null && result.contains("placed"), "path payment failed " + result);
        }
    }

    private static void run(GameTestHelper h, Consumer<Pair> test) {
        run(h, true, test);
    }

    private static void run(GameTestHelper h, boolean funded, Consumer<Pair> test) {
        var pair = new Pair(h);
        h.runAtTickTime(35, () -> {
            try {
                pair.ready(funded);
                test.accept(pair);
            } finally {
                pair.crew.level.removePlayerImmediately(pair.path.owner, Entity.RemovalReason.DISCARDED);
            }
            h.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pathTakesLastFourInsideCourierFitCheck(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> {
                for (int i = 1; i <= 4; i++) {
                    p.pave();
                    p.check("path-first", 68 - i, 0, 0, 0, i);
                }
            });
            p.check("stale fit", 64, 0, 0, 0, 4);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void releaseBeforePickupCostsNothing(GameTestHelper h) {
        run(h, false, p -> {
            p.choose(false);
            p.check("unpaid", 64, 0, 0, 0, 0);
            h.assertTrue(p.home.coordinator().preference() != null, "choice lost");
            p.crew.put(p.plain, 4);
            p.choose(true);
            p.released();
            p.check("released", 68, 0, 0, 0, 0);
            for (int i = 0; i < 4; i++) p.pave();
            p.check("after release", 64, 0, 0, 0, 4);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void sameTotalCannotAuthorizeNamedReplacements(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> {
                var sold = p.request(4);
                h.assertTrue(ItemStack.matches(sold, p.plain.copyWithCount(4)), "competing withdrawal");
                p.path.owner.getInventory().add(sold);
                p.check("withdrawn", 64, 0, 0, 0, 0);
                p.crew.put(p.named, 4);
            });
            p.check("named instead", 64, 4, 0, 0, 0);
            h.assertTrue(!p.route.away() && p.request(1).isEmpty() && p.home.availableSupply(p.named) == 4
                    && p.path.owner.getInventory().countItem(STONE_BRICKS) == 4, "the other request lost its payment");
            p.crew.worker.buildOrder().advance(p.path.owner, p.crew.worker, p.home);
            p.check("no plain pavers", 64, 4, 0, 0, 0);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void floorRaisedDuringFitStopsPayment(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> h.assertTrue(p.home.setReserveStacks(p.plain, 2), "raise reserve"));
            p.check("higher floor", 68, 0, 0, 0, 0, 128);
            h.assertTrue(!p.route.away() && p.request(1).isEmpty(), "spent below the new floor");
            h.assertTrue(p.home.setReserveStacks(p.plain, 1), "restore reserve");
            p.check("restored floor", 68, 0, 0, 0, 0);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void vetoedPaverRestoresExactlyOneBeforeCourierPayment(GameTestHelper h) {
        run(h, p -> {
            int[] seen = {0};
            Consumer<BlockEvent.EntityPlaceEvent> veto = e -> {
                if (e.getEntity() != p.path.owner || !p.path.missing.contains(e.getPos())) return;
                seen[0]++;
                p.check("provisional paver", 67, 0, 0, 0, 1);
                h.assertTrue(p.request(4).isEmpty(), "request reached the reserved stack");
                e.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, veto);
            try {
                p.crew.worker.buildOrder().advance(p.path.owner, p.crew.worker, p.home);
            } finally {
                NeoForge.EVENT_BUS.unregister(veto);
            }
            h.assertTrue(seen[0] == 1, "missing or repeated placement veto");
            p.check("placement refunded", 68, 0, 0, 0, 0);
            p.choose(false);
            p.check("courier paid", 64, 0, 4, 0, 0);
            h.assertTrue(p.route.phase() == GolemMobility.Phase.OUTBOUND && p.route.sendingOnce()
                    && p.home.coordinator().preference() == null && p.request(1).isEmpty(),
                    "cargo was spendable a second time");
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void failedDepartureRefundsTheFourBeforeBuilderPayment(GameTestHelper h) {
        run(h, p -> {
            int[] seen = {0};
            Consumer<EntityJoinLevelEvent> veto = e -> {
                if (e.getLevel() != p.crew.level || !(e.getEntity() instanceof MobileGolem body)
                        || !p.courier.workerId().equals(body.worker())) return;
                seen[0]++;
                p.check("paid before spawn", 64, 0, 4, 0, 0);
                h.assertTrue(p.request(1).isEmpty(), "paid cargo still spendable");
                e.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, veto);
            try {
                p.choose(false);
            } finally {
                NeoForge.EVENT_BUS.unregister(veto);
            }
            p.released();
            h.assertTrue(seen[0] == 1, "missing or repeated departure veto");
            p.check("departure refunded", 68, 0, 0, 0, 0);
            for (int i = 0; i < 4; i++) p.pave();
            p.check("after refund", 64, 0, 0, 0, 4);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void helpDuringFitClosesReceiverDemandBeforePayment(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> {
                h.assertTrue(p.port.depositDrawer(-1, p.plain.copyWithCount(4), false).isEmpty(), "other shipment");
                p.check("help arrived", 68, 0, 0, 4, 0);
            });
            p.check("already served", 68, 0, 0, 4, 0);
            for (int i = 0; i < 4; i++) p.pave();
            p.check("after help", 64, 0, 0, 4, 4);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void preferenceDoesNotHoldASecondPayment(GameTestHelper h) {
        run(h, false, p -> {
            p.choose(false);
            p.crew.put(p.plain, 4);
            var sold = p.request(4);
            h.assertTrue(ItemStack.matches(sold, p.plain.copyWithCount(4)), "speculative reservation");
            p.path.owner.getInventory().add(sold);
            p.crew.worker.buildOrder().advance(p.path.owner, p.crew.worker, p.home);
            p.check("other job paid", 64, 0, 0, 0, 0);
            h.assertTrue(p.home.coordinator().preference() != null, "empty turn spent choice");
            p.crew.put(p.plain, 4);
            p.crew.worker.buildOrder().advance(p.path.owner, p.crew.worker, p.home);
            p.check("paid once", 64, 0, 4, 0, 0);
            h.assertTrue(p.route.sendingOnce() && !p.route.enabled() && p.request(4).isEmpty()
                    && p.home.coordinator().preference() == null, "second claim on cargo");
            p.route.recall();
            p.check("recall is not a refund", 64, 0, 4, 0, 0);
            h.assertTrue(p.route.phase() == GolemMobility.Phase.RETURNING && p.request(1).isEmpty(), "early refund");
            p.crew.put(p.plain, 4);
            for (int i = 0; i < 4; i++) p.pave();
            p.check("following load", 64, 0, 4, 0, 4);
            h.assertTrue(p.path.owner.getInventory().countItem(STONE_BRICKS) == 4, "other receipt missing");
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pausedOrderDuringFit(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> h.assertTrue(p.home.coordinator().pause(p.order, true), "pause"));
            p.check("paused", 68, 0, 0, 0, 0);
            h.assertTrue(p.crew.order().paused(), "changed job resumed");
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void incompleteBatchReleasesPaversAndCannotClaimTheRefill(GameTestHelper h) {
        run(h, false, p -> {
            p.choose(false);
            p.crew.put(p.plain, 4);
            var sold = p.request(1);
            h.assertTrue(ItemStack.matches(sold, p.plain), "first request");
            p.path.owner.getInventory().add(sold);
            p.check("only three", 67, 0, 0, 0, 0);
            for (int i = 0; i < 3; i++) p.pave();
            p.released();
            p.check("three pavers", 64, 0, 0, 0, 3);
            p.crew.put(p.plain, 4);
            p.pave();
            p.check("final paver", 67, 0, 0, 0, 4);
            p.released();
            h.assertTrue(p.path.owner.getInventory().countItem(STONE_BRICKS) == 1, "other receipt missing");
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void fullDrawerDuringFitLeavesAllFourAtHome(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> {
                for (int i = 0; i < 4; i++)
                    h.assertTrue(p.port.depositDrawer(-1, p.plain.copyWithCount(64), false).isEmpty(), "fill receiver");
                h.assertTrue(p.port.depositDrawer(-1, p.plain, true).getCount() == 1, "receiver still fits");
                p.check("full before pay", 68, 0, 0, 256, 0);
            });
            p.check("no room", 68, 0, 0, 256, 0);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void changedPathDuringFit(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> {
                p.crew.level.setBlockAndUpdate(p.path.missing.getFirst(), Blocks.STONE_BRICKS.defaultBlockState());
                p.check("help on path", 68, 0, 0, 0, 1);
            });
            p.check("three gaps", 68, 0, 0, 0, 1);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void lostBuildingRightsDuringFinalFit(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> p.path.owner.setGameMode(net.minecraft.world.level.GameType.ADVENTURE));
            h.assertFalse(p.path.owner.mayBuild(), "owner still has building rights");
            p.check("lost rights", 68, 0, 0, 0, 0);
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void builderBrakeDuringFinalFit(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> p.crew.level.setBlockAndUpdate(p.crew.worker.getBlockPos().above(),
                    Blocks.REDSTONE_BLOCK.defaultBlockState()));
            h.assertTrue(p.crew.worker.isPausedByRedstone(), "builder not braked");
            p.check("braked", 68, 0, 0, 0, 0);
        });
    }
}
