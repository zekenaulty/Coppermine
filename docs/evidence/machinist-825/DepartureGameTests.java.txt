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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Informed evidence probe. Run alone, once per fresh world. No forced site or extra observer. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DepartureGameTests {
    enum Mode { NEAR, HIGH, COLD, QUIET, HIGH_CARGO, COLD_CARGO }

    @GameTest(template = "works_lot", batch = "departure_825", timeoutTicks = 3000)
    public static void departureBeforePickup(GameTestHelper h) {
        var trial = new Trial(h, Mode.valueOf(System.getenv().getOrDefault("K3_CASE", "COLD")));
        h.onEachTick(trial::tick);
    }

    public static final class Trial {
        final GameTestHelper h;
        final Mode mode;
        final ServerLevel level;
        final ServerPlayer player;
        final ChunkPos site;
        final BlockPos at, corner, lever, far;
        final List<BlockPos> gaps;
        long start = -1, startedAt = System.nanoTime();
        int unloads, loads;

        Trial(GameTestHelper h, Mode mode) {
            this.h = h;
            this.mode = mode;
            level = h.getLevel();
            far = h.absolutePos(new BlockPos(6, 5, 6));
            site = new ChunkPos(far.east(640));
            at = site.getBlockAt(3, far.getY(), 4);
            corner = at.offset(11, 0, 1);
            lever = at.west().north();
            gaps = List.of(corner.south().west(1), corner.south().west(2),
                    corner.south().west(3), corner.south().west(4));
            player = VillageBoardGameTests.viewer(level, "Departure825");
            CommissionRewardGameTests.login(player);
            player.setShiftKeyDown(false);
            player.setNoGravity(true);
            player.setPos(Vec3.atBottomCenterOf(far));
            level.addNewPlayer(player);
            NeoForge.EVENT_BUS.register(this);
            log("outside template: " + site + " " + state());
            move(at.north(2));
        }

        void move(BlockPos pos) {
            player.setPos(Vec3.atBottomCenterOf(pos));
            level.getChunkSource().move(player);
        }

        void log(String event) {
            LogUtils.getLogger().info("K3_825 {} tick={} dt={} ms={} {}", mode, level.getGameTime(),
                    start < 0 ? -1 : level.getGameTime() - start, (System.nanoTime() - startedAt) / 1_000_000, event);
        }

        LevelChunk resident() {
            return level.getChunkSource().getChunkNow(site.x, site.z);
        }

        String state() {
            var source = level.getChunkSource();
            var holder = source.chunkMap.getVisibleChunkIfPresent(site.toLong());
            var chunk = resident();
            return "level=" + (holder == null ? "-" : holder.getTicketLevel())
                    + " resident=" + (chunk == null ? "-" : chunk.getFullStatus())
                    + " block=" + source.isPositionTicking(site.toLong())
                    + " entity=" + level.isPositionEntityTicking(at)
                    + " forced=" + level.getForcedChunks().contains(site.toLong());
        }

        @SubscribeEvent
        public void load(ChunkEvent.Load event) {
            if (event.getLevel() != level || !event.getChunk().getPos().equals(site)) return;
            loads++;
            log("LOAD #" + loads + eventState(event));
        }

        @SubscribeEvent
        public void unload(ChunkEvent.Unload event) {
            if (event.getLevel() != level || !event.getChunk().getPos().equals(site)) return;
            unloads++;
            log("UNLOAD #" + unloads + eventState(event));
        }

        final ItemStack bricks = new ItemStack(STONE_BRICKS);
        List<ConstructionPlan.Cell> path;
        ProjectTableEntity home, receiver;
        ArtisanGolemEntity producer, builder, courier;
        GolemMobility drive;
        long orderId;
        boolean built;

        void build() {
            built = true;
            for (var p : BlockPos.betweenClosed(site.getBlockAt(0, at.getY() - 1, 0),
                    site.getBlockAt(15, at.getY() - 1, 15))) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
            move(corner.north());
            path = preparePath();
            var origin = h.absolutePos(BlockPos.ZERO);
            home = WorkshopPlanningGameTests.table(h, at.subtract(origin));
            receiver = WorkshopPlanningGameTests.table(h, at.south(9).subtract(origin));
            move(at.north(2));
            h.assertTrue(home.canOpen(player) && receiver.canOpen(player)
                    && home.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "table access");
            producer = ArtisanGolemGameTests.artisan(h, home, Direction.WEST);

            builder = ArtisanGolemGameTests.artisan(h, home, Direction.EAST);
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

            h.runAfterDelay(20, this::begin);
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
                    && home.depositDrawer(-1, new ItemStack(STONE, 8), false).isEmpty(), "eight fresh stone");
        }

        void begin() {
            h.assertTrue(Math.abs(producer.getSpeed()) == 256 && Math.abs(builder.getSpeed()) == 256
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
            h.runAfterDelay(20, this::chooseAndSupply);
        }


        void trip(String label, boolean send) {
            var menu = new CoordinatorMenu(6, player.getInventory(), at, home);
            player.containerMenu = menu;
            h.assertTrue(menu.clickMenuButton(player, CoordinatorMenu.TRIP), "open Trip");
            menu.broadcastChanges();
            var view = menu.snapshot.getCompound("Trip");
            if (send) {
                long token = view.getLong("Choice");
                h.assertTrue(token != 0 && view.getBoolean("Paving") && !view.getBoolean("Sending"), "choice " + view);
                menu.apply(player, new CoordinatorMenu.Edit(6, CoordinatorMenu.Action.SEND_ONCE,
                        token, ItemStack.EMPTY, null, false, 0));
                view = menu.snapshot.getCompound("Trip");
                h.assertTrue(view.getBoolean("PreferPort"), "one-time offer not accepted");
            }
            player.containerMenu = player.inventoryMenu;
            log(label + " Trip onHand=" + view.getLong("OnHand") + " paid=" + view.getLong("Pending")
                    + " free=" + view.getLong("Free") + " prefer=" + view.getBoolean("PreferPort")
                    + " path=" + view.getString("Path") + " port=" + view.getString("Port")
                    + " reason=" + view.getString("Reason"));
        }

        void chooseAndSupply() {
            start = level.getGameTime();
            startedAt = System.nanoTime();
            trip("choose", true);
            feed();
            log("funded " + state() + " " + read(resident()));
        }

        // No world lookup, ticket request, menu, order scan or lazy block entity creation here.
        record Stock(int raw, long home, int floor, long free, long pending, int cargo, long there, String cells,
                     boolean prefer, GolemMobility.Phase phase, int charge) {}
        Stock read(LevelChunk chunk) {
            if (chunk == null) return null;
            var entities = chunk.getBlockEntities();
            if (!(entities.get(at) instanceof ProjectTableEntity sender)
                    || !(entities.get(at.south(9)) instanceof ProjectTableEntity port)
                    || !(entities.get(at.east()) instanceof ArtisanGolemEntity east)
                    || !(entities.get(at.west()) instanceof ArtisanGolemEntity west)
                    || !(entities.get(at.south()) instanceof ArtisanGolemEntity south)) return null;
            String cells = "";
            for (var gap : gaps.reversed()) {
                var block = chunk.getBlockState(gap);
                if (block.is(Blocks.STONE_BRICKS)) cells += "X";
                else cells += block.isAir() ? "." : "?";
            }
            var unit = south.mobility;
            h.assertTrue(unit.cargo().isEmpty() || ItemStack.matches(unit.cargo(), bricks.copyWithCount(4)), "cargo");
            return new Stock(sender.countItem(STONE), sender.physicalSupply(bricks), sender.protectedUnits(bricks),
                    sender.availableSupply(bricks), east.pendingUnits(bricks) + west.pendingUnits(bricks),
                    unit.cargo().getCount(), port.physicalSupply(bricks), cells, sender.coordinator().preference() != null,
                    unit.phase(), unit.charge());
        }

        String work(LevelChunk chunk) {
            return chunk != null && chunk.getBlockEntities().get(at.east()) instanceof ArtisanGolemEntity east
                    ? " work/1000=" + east.progress() : "";
        }

        void rebind(LevelChunk chunk) {
            var entities = chunk.getBlockEntities();
            var old = home;
            home = (ProjectTableEntity)entities.get(at);
            receiver = (ProjectTableEntity)entities.get(at.south(9));
            producer = (ArtisanGolemEntity)entities.get(at.east());
            builder = (ArtisanGolemEntity)entities.get(at.west());
            courier = (ArtisanGolemEntity)entities.get(at.south());
            drive = courier.mobility;
            log("rebound newTable=" + (home != old) + " status=" + builder.status());
        }

        String eventState(ChunkEvent event) {
            if (start < 0 || mode == Mode.QUIET || !(event.getChunk() instanceof LevelChunk c)) return "";
            return " map=" + read(c) + work(c);
        }

        long departure = -1, returnAt = -1, done = -1;
        boolean back, loadedAgain, delivered;
        int absent, checks, picked;
        Stock previous;
        String priorState = "";

        boolean high() { return mode == Mode.HIGH || mode == Mode.HIGH_CARGO; }
        boolean cold() { return !high() && mode != Mode.NEAR; }
        boolean afterPickup() { return mode == Mode.HIGH_CARGO || mode == Mode.COLD_CARGO; }

        void depart(Stock stock) {
            departure = level.getGameTime();
            h.assertTrue(afterPickup() ? stock.cargo == 4 && stock.phase == GolemMobility.Phase.OUTBOUND
                    : stock.pending == 4 && stock.cargo == 0 && stock.prefer, "wrong departure point");
            trip("at-cut", false);
            log("cut " + state() + " " + stock + work(resident()));
            if (mode != Mode.NEAR) move(high() ? at.north(2).above(160) : far);
            log("away distance=" + Math.round(Math.sqrt(player.blockPosition().distSqr(corner))));
        }

        void tick() {
            if (start < 0) {
                if (!built && level.isPositionEntityTicking(at) && level.getChunkSource().isPositionTicking(site.toLong())
                        && resident() != null) build();
                return;
            }
            long now = level.getGameTime();
            if (departure >= 0 && returnAt < 0 && now - departure >= 400) {
                log("away-end " + state() + " " + read(resident()) + work(resident()));
                returnAt = now;
                if (mode != Mode.NEAR) move(at.north(2));
                log("return-move " + state() + " " + read(resident()) + work(resident()));
            }
            boolean away = departure >= 0 && returnAt < 0;
            if (away && mode == Mode.QUIET) return;
            String before = state();
            LevelChunk chunk = resident();
            Stock stock = read(chunk);
            h.assertTrue(before.equals(state()), "observation changed residency");
            h.assertFalse(level.getForcedChunks().contains(site.toLong()), "unexpected forced workshop");
            checks++;
            if (!before.equals(priorState)) {
                log("source " + before + " " + stock + work(chunk));
                priorState = before;
            }
            if (away && chunk == null) absent++;
            if (stock == null) return;
            if (returnAt >= 0 && !back) {
                back = true;
                log("first-map " + before + " " + stock + work(chunk));
                rebind(chunk);
            } else if (back && chunk.getBlockEntities().get(at) != home) {
                // A transient FULL chunk can unload again before the player's ticking area is ready.
                log("replacement-map " + before + " " + stock + work(chunk));
                rebind(chunk);
            }
            if (back && !loadedAgain && level.getChunkSource().isPositionTicking(site.toLong())
                    && level.isPositionEntityTicking(at)) {
                loadedAgain = true;
                log("first-both-ticking " + stock + work(chunk));
                trip("first-both-ticking", false);
            }
            int placed = stock.cells.replace(".", "").length();
            h.assertTrue(!stock.cells.contains("?") && stock.floor == 64 && stock.home >= 64
                    && stock.free == stock.home - 64 && stock.raw + stock.home + stock.pending
                    + stock.cargo + stock.there + placed == 72, "custody " + stock);
            if (!stock.equals(previous)) {
                log("stock " + stock + work(chunk));
                if (stock.cargo == 4 && (previous == null || previous.cargo == 0)) picked++;
                if (!delivered && stock.there == 4) {
                    var face = at.south(8);
                    var bodies = level.getEntitiesOfClass(MobileGolem.class, new AABB(face).inflate(2), drive::owns);
                    log("receipt walkers=" + bodies.size() + " phase=" + stock.phase);
                    delivered = true;
                }
                previous = stock;
            }
            if (departure < 0 && (afterPickup() ? stock.cargo == 4 : stock.pending == 4)) depart(stock);
            if (away && now - departure == 200)
                log("mid " + before + " " + stock + work(chunk) + " builder=" + builder.status());
            if (!loadedAgain) return;
            if (done < 0 && stock.there == 4 && placed == 4 && stock.phase == GolemMobility.Phase.DOCKED
                    && plot().isEmpty()) done = now;
            if (now - returnAt == 500) log("late " + stock + " " + builder.status() + " " + drive.status());
            if (done >= 0 && now - done >= 85) {
                trip("settled", false);
                log("end " + stock + " loads=" + loads + " unloads=" + unloads + " absentSamples=" + absent
                        + " checks=" + checks + " pickups=" + picked);
                h.assertTrue((cold() ? unloads > 0 && loads > 1 : unloads == 0)
                        && picked == 1 && delivered && stock.there == 4 && placed == 4 && stock.home == 64
                        && stock.cargo == 0 && stock.pending == 0 && !drive.enabled() && !stock.prefer
                        && producer.batches() == 2 && player.totalExperience == 0 && BuilderSkill.marks(player) == 0,
                        "final settlement");
                NeoForge.EVENT_BUS.unregister(this);
                level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                h.succeed();
            }
        }
    }
}
