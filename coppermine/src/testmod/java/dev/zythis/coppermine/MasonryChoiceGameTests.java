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
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Same material, plan, order and crew. Hold one consumer until the other actually takes the batch. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MasonryChoiceGameTests {
    private static final String BATCH = "masonry_choice";

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 500)
    public static void paveBeforeEnablingDelivery(GameTestHelper h) {
        new Street(h, false).run();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 500)
    public static void dispatchBeforeReleasingBuilder(GameTestHelper h) {
        new Street(h, true).run();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 500)
    public static void ordinaryDeliveryCanHoldSixteenForTwoSpaces(GameTestHelper h) {
        var s = new Street(h, true);
        var drive = s.courier.mobility;
        h.startSequence().thenIdle(20).thenExecute(() -> {
            s.choose();
            // Replace the input kit with an existing surplus before the producer gets a turn.
            for (int slot = ProjectTableEntity.GRID; slot < s.home.getContainerSize(); slot++)
                if (s.home.drawerPreview(slot).is(STONE)) s.home.withdrawDrawer(slot, 4, false);
            h.assertTrue(s.home.countItem(STONE) == 0 && s.home.depositDrawer(-1, s.bricks.copyWithCount(16), false).isEmpty(),
                    "need 16 above the floor");
            for (int n : new int[]{64, 64, 64, 62})
                h.assertTrue(s.receiver.depositDrawer(-1, s.bricks.copyWithCount(n), false).isEmpty(), "receiver stock");
            drive.clearPorts();
            h.assertTrue(drive.register(s.player, s.receiver.getBlockPos(), Direction.NORTH), "relink");
            s.enableBuilder();
            var quote = new ExpeditionPreview(s.orderId).read(s.player, s.home, s.home.coordinator().orders(s.home));
            h.assertTrue(quote.getBoolean("Paving") && quote.getBoolean("Sending") && quote.getInt("Fits") == 2
                    && quote.getString("Port").contains("16") && !quote.contains("Send"), "both ready " + quote);
            // Exercise the courier-first tick order deterministically. Neither preview button schedules it.
            drive.tick();
            h.assertTrue(drive.cargo().getCount() == 16 && s.home.physicalSupply(s.bricks) == 64
                    && s.receiver.physicalSupply(s.bricks) == 254 && s.placed() == 0, "sixteen must travel together");
        }).thenWaitUntil(() -> h.assertTrue(drive.phase() == GolemMobility.Phase.RETURNING, "waiting for delivery"))
                .thenExecute(() -> h.assertTrue(drive.cargo().getCount() == 14 && s.receiver.physicalSupply(s.bricks) == 256
                        && s.home.physicalSupply(s.bricks) == 64 && s.placed() == 0, "two accepted, fourteen returning"))
                .thenWaitUntil(() -> h.assertTrue(!drive.away() && s.placed() == 4, "waiting for returned stock"))
                .thenExecute(() -> {
                    h.assertTrue(drive.cargo().isEmpty() && s.receiver.physicalSupply(s.bricks) == 256
                            && s.home.physicalSupply(s.bricks) == 74 && s.home.availableSupply(s.bricks) == 10
                            && s.home.protectedUnits(s.bricks) == 64, "four placed from the fourteen, ten still free");
                    s.level.removePlayerImmediately(s.player, Entity.RemovalReason.DISCARDED);
                }).thenSucceed();
    }

    private static final class Street {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer player;
        final ProjectTableEntity home, receiver;
        final ArtisanGolemEntity builder, producer, courier;
        final BlockPos lever, corner;
        final List<ConstructionPlan.Cell> path;
        final List<BlockPos> gaps;
        final ItemStack bricks = new ItemStack(STONE_BRICKS);
        final boolean ship;
        long start, orderId, settled = -1;
        int paved;
        boolean paid, loaded, arrived;
        String previous = "";

        Street(GameTestHelper h, boolean ship) {
            this.h = h;
            this.ship = ship;
            level = h.getLevel();
            for (var p : BlockPos.betweenClosed(1, 2, 1, 19, 2, 16)) h.setBlock(p, Blocks.STONE);
            player = VillageBoardGameTests.viewer(level, ship ? "ShipFirst" : "PaveFirst");
            CommissionRewardGameTests.login(player);
            player.setShiftKeyDown(false);
            corner = h.absolutePos(new BlockPos(17, 3, 7));
            player.setPos(Vec3.atBottomCenterOf(corner.north()));
            level.addNewPlayer(player);
            // A personal Footpath lanterns print. Leave the four posts, their lanterns and all headroom intact.
            var plan = VillageBlueprint.WALK;
            gaps = List.of(corner.south().west(1), corner.south().west(2),
                    corner.south().west(3), corner.south().west(4));
            for (var c : plan.cells(corner.above(), Direction.SOUTH))
                if (!gaps.contains(c.pos())) level.setBlockAndUpdate(c.pos(), c.sample(false));
            var ticket = new CompoundTag();
            ticket.putString("Design", plan.name());
            var sheet = Blueprints.print(player, ticket, plan.title, false);
            Copperline.child(ledger(), Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
            h.assertTrue(Blueprints.place(player, sheet, corner, Direction.SOUTH) && sheet.isEmpty(), "personal print refused");
            path = Blueprints.cells(player, plot());
            h.assertTrue(path.stream().filter(c -> c.symbol() == 'F').count() == 15
                    && path.stream().filter(c -> c.symbol() == 'P').count() == 4
                    && path.stream().filter(c -> c.symbol() == 'L').count() == 4, "wrong path");
            home = WorkshopPlanningGameTests.table(h, new BlockPos(6, 3, 6));
            receiver = WorkshopPlanningGameTests.table(h, new BlockPos(6, 3, 15));
            var at = home.getBlockPos();
            player.setPos(Vec3.atBottomCenterOf(at.north(2)));
            h.assertTrue(home.canOpen(player) && receiver.canOpen(player)
                    && home.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "station access or module");
            producer = ArtisanGolemGameTests.artisan(h, home, Direction.WEST);
            builder = ArtisanGolemGameTests.artisan(h, home, Direction.EAST);
            lever = builder.getBlockPos().north();
            level.setBlockAndUpdate(lever, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR));
            use(lever);
            h.assertTrue(builder.isPausedByRedstone() && !producer.isPausedByRedstone(), "builder-only brake");
            // Rear service coupling, unobstructed south exit, pre-wound battery. No shaft on the courier.
            var dock = at.south();
            level.setBlockAndUpdate(dock, ArtisanGolemContent.BLOCK.get().defaultBlockState()
                    .setValue(AbstractMechanicalGolemBlock.FACING, Direction.SOUTH));
            courier = (ArtisanGolemEntity) level.getBlockEntity(dock);
            prepareCourier();
            reserveAndAssign();
        }

        void link(BlockPos target, Direction face) {
            player.setPos(Vec3.atBottomCenterOf(target.relative(face, 2)));
            var delta = Vec3.atCenterOf(target).relative(face, .49).subtract(player.getEyePosition());
            player.setYRot((float) Math.toDegrees(Math.atan2(-delta.x, delta.z)));
            player.setXRot((float) -Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
            player.yHeadRot = player.getYRot();
            OmniActionPayload.golemLink(OmniTool.id(player.getMainHandItem()), false).apply(player);
        }

        void prepareCourier() {
            var tool = OmniToolGameTests.fresh();
            player.setItemInHand(InteractionHand.MAIN_HAND, tool);
            link(courier.getBlockPos(), Direction.SOUTH);
            link(receiver.getBlockPos(), Direction.NORTH);
            var ports = courier.mobility.ports();
            h.assertTrue(GolemLink.hasLink(tool) && ports.size() == 1 && ports.getFirst().face() == Direction.NORTH
                    && ports.getFirst().pos().equals(receiver.getBlockPos()) && ports.getFirst().receiver() != null
                    && ports.getFirst().current(level), "link the receiving face and installation");
            player.setPos(Vec3.atBottomCenterOf(home.getBlockPos().north(2)));
            player.getInventory().selected = 1;
            player.setItemInHand(InteractionHand.MAIN_HAND, bricks.copyWithCount(64));
            var cell = new ItemStack(EquipmentContent.CELL.get());
            DriveBattery.receive(cell, 24000);
            var route = routes();
            h.assertTrue(courier.mobility.fittings.insertItem(0, cell, false).isEmpty()
                    && route.clickMenuButton(player, 2) && route.clickMenuButton(player, 5), "Deliver + Use held item");
            player.containerMenu = player.inventoryMenu;
            h.assertTrue(courier.mobility.mode() == GolemMobility.Mode.DELIVER
                    && ItemStack.matches(bricks, courier.mobility.sample()) && !courier.mobility.enabled()
                    && courier.mobility.table() == home, "delivery setup");
        }

        void reserveAndAssign() {
            // Use the very same 64 that supplied the filter. No material enters after the setup.
            var rest = home.depositDrawer(-1, player.getMainHandItem(), false);
            player.setItemInHand(InteractionHand.MAIN_HAND, rest);
            h.assertTrue(rest.isEmpty() && home.depositDrawer(-1, new ItemStack(STONE, 4), false).isEmpty(), "opening stock");
            var reserves = new DrawerReserveMenu(2, player.getInventory(), home);
            player.containerMenu = reserves;
            for (int i = 0; i < DrawerReserveMenu.ROWS; i++)
                if (reserves.item(i).is(STONE_BRICKS))
                    h.assertTrue(reserves.update(player, reserves.index(i), 1), "one stack reserve refused");
            player.containerMenu = player.inventoryMenu;
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(PAPER));
            player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(BRICK));
            use(builder.getBlockPos());
            var job = builder.buildOrder();
            h.assertTrue(job != null && job.current(plot()) && job.masonry() && !job.mobile()
                    && player.getMainHandItem().is(PAPER) && player.getOffhandItem().is(BRICK), "paper assignment");
            player.getInventory().selected = 2;
        }

        CompoundTag ledger() { return VillageCommissions.ledger(player); }
        CompoundTag plot() { return ledger().getCompound(Blueprints.PERSONAL); }

        void use(BlockPos pos) {
            var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
            player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
        }

        GolemMobilityMenu routes() {
            var menu = new GolemMobilityMenu(3, player.getInventory(), courier.getBlockPos());
            player.containerMenu = menu;
            return menu;
        }

        void enableDelivery() {
            h.assertTrue(routes().clickMenuButton(player, 1) && courier.mobility.enabled(), "enable Deliver");
            player.containerMenu = player.inventoryMenu;
        }

        void enableBuilder() {
            use(lever);
            h.assertFalse(builder.isPausedByRedstone(), "builder still paused");
        }

        void choose() {
            h.assertTrue(Math.abs(producer.getSpeed()) == 256 && Math.abs(builder.getSpeed()) == 256
                    && home.reserveStacks(bricks) == 1 && home.availableSupply(bricks) == 0
                    && home.physicalSupply(bricks) == 64 && home.countItem(STONE) == 4
                    && receiver.countItem(STONE_BRICKS) == 0 && courier.mobility.charge() == 24000
                    && placed() == 0, "different starting conditions");
            var recipe = WorkshopPlanner.producersFor(level, STONE_BRICKS).stream()
                    .filter(p -> p.kind() == WorkshopPlanner.Kind.CRAFT && p.inputs().size() == 4
                            && p.inputs().stream().allMatch(i -> i.test(new ItemStack(STONE))))
                    .findFirst().orElseThrow();
            var menu = new CoordinatorMenu(4, player.getInventory(), home.getBlockPos(), home);
            player.containerMenu = menu;
            menu.apply(player, new CoordinatorMenu.Edit(4, CoordinatorMenu.Action.SAVE, 0, bricks, recipe.id(), true, 68));
            player.containerMenu = player.inventoryMenu;
            var orders = home.coordinator().orders(home);
            h.assertTrue(orders.size() == 1 && orders.getFirst().stock() == 64 && orders.getFirst().pending() == 0,
                    "standing order not accepted");
            orderId = orders.getFirst().id();
            var preview = new ExpeditionPreview(orderId).read(player, home, orders);
            h.assertTrue(preview.getInt("Batch") == 4 && preview.getBoolean("Brake")
                    && preview.getCompound("Pave").getLong("Path") == 4
                    && preview.getCompound("Send").getLong("Port") == 4
                    && preview.getLong("Free") == 0 && home.countItem(STONE) == 4,
                    "expected one unpaid recipe shared by two alternatives " + preview);
            start = h.getTick();
            if (ship) enableDelivery();
            else enableBuilder();
            LogUtils.getLogger().info("MASONRY_811 {} order={} work={} floor=64 target=68 builder_paused={} deliver={}",
                    winner(), recipe.id(), recipe.work(), builder.isPausedByRedstone(), courier.mobility.enabled());
        }

        String winner() { return ship ? "receiver" : "path"; }

        int placed() {
            for (var c : path) {
                var pos = corner.offset(c.offset());
                if (!gaps.contains(pos)) h.assertTrue(c.matches(level, pos), "changed neighboring cell " + pos);
                else h.assertTrue(c.symbol() == 'F' && (level.isEmptyBlock(pos) || level.getBlockState(pos).is(Blocks.STONE_BRICKS)),
                        "incorrect paving material");
            }
            return (int) gaps.stream().filter(p -> level.getBlockState(p).is(Blocks.STONE_BRICKS)).count();
        }

        void atPort() {
            var port = receiver.getBlockPos().north();
            var bodies = level.getEntitiesOfClass(MobileGolem.class, new AABB(port).inflate(2), courier.mobility::owns);
            h.assertTrue(bodies.size() == 1 && bodies.getFirst().pathAttempts() > 0
                    && bodies.getFirst().position().distanceToSqr(Vec3.atBottomCenterOf(port)) < 2.25,
                    "no matching walker at receiving face");
            var origin = home.getBlockPos();
            LogUtils.getLogger().info("MASONRY_811 receiver t={} approach_offset={} walker_offset={} trip_ticks={}",
                    h.getTick() - start, port.subtract(origin).toShortString(),
                    bodies.getFirst().blockPosition().subtract(origin).toShortString(), bodies.getFirst().tripTicks());
        }

        void observe() {
            var route = courier.mobility;
            var orders = home.coordinator().orders(home);
            h.assertTrue(orders.size() == 1, "wrong number of orders");
            var order = orders.getFirst();
            long physical = home.physicalSupply(bricks);
            int raw = home.countItem(STONE), cargo = route.cargo().getCount();
            long there = receiver.physicalSupply(bricks);
            int now = placed();
            var counts = raw + "/" + physical + "/" + order.pending() + "/" + cargo + "/" + there + "/" + now;
            if (!previous.equals(counts) || (settled < 0 && arrived && !route.away())) {
                LogUtils.getLogger().info("MASONRY_811 {} t={} stone/home/pending/cargo/there/placed={} free={} phase={} DU={}",
                        winner(), h.getTick() - start, counts, home.availableSupply(bricks), route.phase(), route.charge());
                var view = new ExpeditionPreview(orderId).read(player, home, orders);
                h.assertTrue(view.getLong("Pending") == order.pending() && view.getLong("OnHand") == physical
                        && view.getLong("Free") == physical - 64 && view.getLong("Protected") == 64,
                        "preview lost a stage " + counts + " " + view);
                if (now > 0) h.assertTrue(!view.contains("Pave") && !view.contains("Send")
                        && view.getInt("Pavers") == 4 - now && (now == 4 || view.getBoolean("Paving")
                        && view.getString("Path").contains("assigned")), "lost live builder progress " + view);
                if (cargo > 0) h.assertTrue(!view.contains("Send") && view.getString("Port").contains("cargo 4"),
                        "offered paid cargo twice " + view);
                previous = counts;
            }
            // For this four-for-four recipe each stone represents one brick until paid.
            h.assertTrue(order.id() == orderId && order.keepStock() && order.quantity() == 68 && !order.paused()
                    && order.stock() == physical && home.reserveStacks(bricks) == 1 && physical >= 64
                    && home.availableSupply(bricks) == physical - 64, "reserve or target changed " + counts);
            h.assertTrue(raw + physical + order.pending() + cargo + there + now == 68
                    && (raw == 0 || raw == 4) && (cargo == 0 || route.cargo().is(STONE_BRICKS) && cargo == 4)
                    && (ship ? now == 0 : cargo == 0 && there == 0 && !route.away()), "misdirected or lost stock " + counts);
            if (order.pending() == 4) {
                h.assertTrue(producer.pendingUnits(bricks) == 4 && producer.stationJob() != null
                        && producer.stationJob().orderId() == orderId, "wrong producer");
                paid = true;
            }
            if (ship && !loaded && cargo == 4) {
                h.assertTrue(paid && route.phase() == GolemMobility.Phase.OUTBOUND && there == 0, "premature arrival");
                loaded = true;
                enableBuilder(); // Compete again while paid delivery is still walking.
            }
            if (ship && !arrived && there == 4) {
                h.assertTrue(loaded && route.phase() == GolemMobility.Phase.RETURNING && cargo == 0, "unobserved delivery");
                atPort();
                arrived = true;
            }
            if (!ship && now != paved) {
                h.assertTrue(paid && now == paved + 1, "expected one station placement");
                paved = now;
                if (now == 4) enableDelivery();
            }
            if (route.away() || (ship ? !arrived : now != 4 || !plot().isEmpty())) return;
            if (settled < 0) settled = h.getTick();
            if (h.getTick() - settled >= 85) finish(order, counts);
        }

        void finish(WorkshopCoordinator.OrderView order, String counts) {
            var route = courier.mobility;
            h.assertTrue(player.getInventory().countItem(PAPER) == 1 && player.getOffhandItem().is(BRICK)
                    && home.physicalSupply(bricks) == 64 && home.countItem(STONE) == 0
                    && placed() == (ship ? 0 : 4) && receiver.physicalSupply(bricks) == (ship ? 4 : 0)
                    && route.cargo().isEmpty() && order.pending() == 0 && producer.batches() == 1
                    && builder.batches() == 0 && courier.batches() == 0 && !builder.isPausedByRedstone()
                    && route.enabled() && (ship ? route.charge() < 24000 : route.charge() == 24000)
                    && (ship ? builder.buildOrder() != null && builder.buildOrder().current(plot())
                             : builder.buildOrder() == null && plot().isEmpty())
                    && player.totalExperience == 0 && BuilderSkill.marks(player) == 0, "final accounting " + counts);
            LogUtils.getLogger().info("MASONRY_811 {} t={} stable=85 personal_open={} producer={} builder={} courier={}",
                    winner(), h.getTick() - start, !plot().isEmpty(), order.status(), builder.status(), route.status());
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            h.succeed();
        }

        void run() {
            h.runAfterDelay(20, this::choose);
            h.onEachTick(() -> {
                if (orderId > 0) observe();
            });
        }
    }
}
