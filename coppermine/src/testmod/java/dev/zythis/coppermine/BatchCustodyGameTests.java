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
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #818. Order the operations on the server thread. No concurrent mutation of the level from Java threads. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BatchCustodyGameTests {
    private static final String BATCH = "batch_custody";

    // Keep the actual sided capability, capacity calculation and insertion. Run one other
    // operation just after the first successful fit check, before payment at the sender.
    private static final class Receiver extends ProjectTableEntity {
        Runnable afterFit;
        Receiver(BlockPos pos) { super(pos, ProjectTableContent.BLOCK.get().defaultBlockState()); }

        @Override public ItemStack depositDrawer(int slot, ItemStack stack, boolean simulate) {
            var left = super.depositDrawer(slot, stack, simulate);
            if (simulate && afterFit != null && left.isEmpty() && stack.is(STONE_BRICKS)) {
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

        void ready() {
            h.assertTrue(route.register(path.owner, port.getBlockPos(), Direction.WEST), "link receiver");
            route.configure(path.owner);
            crew.put(plain, 4);
            var player = path.owner;
            player.setPos(Vec3.atBottomCenterOf(home.getBlockPos().north(2)));
            var menu = new CoordinatorMenu(8, player.getInventory(), home.getBlockPos(), home);
            player.containerMenu = menu;
            h.assertTrue(menu.clickMenuButton(player, CoordinatorMenu.TRIP), "open Trip");
            menu.broadcastChanges();
            var view = menu.snapshot.getCompound("Trip");
            h.assertTrue(view.getLong("Order") == order && view.getLong("Free") == 4
                    && view.getBoolean("Sending") && view.getBoolean("Paving")
                    && view.getCompound("Send").getLong("Port") == 4
                    && view.getCompound("Pave").getLong("Path") == 4, "competing jobs " + view);
            check("ready", 68, 0, 0, 0, 0);
        }

        void check(String step, int stock, int other, int cargo, int delivered, int placed) {
            var row = crew.order();
            long demand = new ProductionSettings(ProductionPolicy.KEEP_STOCK, 68).deficit(home, crew.level, plain);
            var load = route.cargo();
            var trace = step + " plain/floor/free/other/pending/cargo/receiver/path/need="
                    + home.physicalSupply(plain) + "/" + home.protectedUnits(plain) + "/" + home.availableSupply(plain)
                    + "/" + home.physicalSupply(named) + "/" + row.pending() + "/" + load.getCount()
                    + "/" + port.physicalSupply(plain) + "/" + path.laid() + "/" + demand;
            LogUtils.getLogger().info("K2CUSTODY {}", trace);
            h.assertTrue(home.physicalSupply(plain) == stock && home.protectedUnits(plain) == 64
                    && home.availableSupply(plain) == stock - 64 && home.physicalSupply(named) == other
                    && row.id() == order && row.stock() == stock + other && row.pending() == 0 && crew.paid() == 0
                    && demand == Math.max(0, 68 - stock - other) && path.laid() == placed
                    && (cargo == 0 ? load.isEmpty() : ItemStack.matches(load, plain.copyWithCount(cargo)))
                    && port.physicalSupply(plain) == delivered && port.physicalSupplyType(STONE_BRICKS) == delivered
                    && crew.level.getEntitiesOfClass(ItemEntity.class, new AABB(home.getBlockPos()).inflate(16),
                            e -> e.getItem().is(STONE_BRICKS)).isEmpty(), trace);
        }

        void compete(Runnable action) {
            port.afterFit = action;
            route.tick();
            h.assertTrue(port.afterFit == null, "missed the simulated insertion");
        }

        void pave() {
            var result = crew.worker.buildOrder().advance(path.owner, crew.worker, home);
            h.assertTrue(result != null && result.contains("placed"), "path payment failed " + result);
        }
    }

    private static void run(GameTestHelper h, Consumer<Pair> test) {
        var pair = new Pair(h);
        h.runAtTickTime(35, () -> {
            try {
                pair.ready();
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
            h.assertTrue(!p.route.away() && p.route.charge() == 24000, "spent drive after losing the batch");
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void releaseDuringFitCostsNothing(GameTestHelper h) {
        run(h, p -> {
            p.compete(() -> p.route.configure(p.path.owner));
            p.check("released", 68, 0, 0, 0, 0);
            h.assertTrue(!p.route.enabled() && !p.route.away(), "released route paid");
            for (int i = 0; i < 4; i++) p.pave();
            p.check("after release", 64, 0, 0, 0, 4);
        });
    }
}
