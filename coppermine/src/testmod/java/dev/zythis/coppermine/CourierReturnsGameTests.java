package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestSequence;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** One manual Deliver trip. Count real drawers, dock cargo and the live receiving inventory separately. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CourierReturnsGameTests {
    private static final String BATCH = "courier_returns";
    private static final BlockPos PORT = new BlockPos(6, 3, 5);

    @AfterBatch(batch = BATCH)
    public static void release(ServerLevel level) {
        MobileGolemGameTests.releaseFixtureTickets(level);
    }

    private static ItemStack bricks(int count) {
        return new ItemStack(Items.STONE_BRICKS, count);
    }

    private static final class Trip {
        final GameTestHelper h;
        final ServerLevel level;
        final String name;
        final MobileGolemGameTests.Scene scene;
        final ProjectTableEntity source;
        final GolemMobility route;
        final BlockPos at;

        Trip(GameTestHelper h, String name, boolean toTable) {
            this.h = h;
            this.level = h.getLevel();
            this.name = name;
            scene = MobileGolemGameTests.scene(h);
            source = scene.table();
            route = scene.worker().mobility;
            at = scene.barrel().getBlockPos();
            if (toTable) {
                route.clearPorts();
                WorkshopPlanningGameTests.table(h, PORT);
                h.assertTrue(route.register(scene.owner(), at, Direction.WEST), "second table was not authorized");
            }
            put(source, 68);
            h.assertTrue(source.setReserveStacks(bricks(1), 1) && source.availableSupply(bricks(1)) == 4,
                    "need exactly four spendable bricks above the protected stack");
            route.sample(bricks(1));
            route.nextMode();
            route.configure(scene.owner());
        }

        ProjectTableEntity receiver() {
            return (ProjectTableEntity) level.getBlockEntity(at);
        }

        void put(ProjectTableEntity table, int count) {
            for (int n = count; n > 0; n -= 64)
                h.assertTrue(table.depositDrawer(-1, bricks(Math.min(64, n)), false).isEmpty(), "fixture overflow");
        }

        void orderFour() {
            var table = receiver();
            h.assertTrue(table.installModule(new ItemStack(CoordinatorContent.MODULE.get()))
                    && table.coordinator().add(level, bricks(1), ResourceLocation.withDefaultNamespace("stone_bricks"),
                            true, 4, 0) > 0, "receiver must have a real Keep 4 order");
        }

        void check(String step, int home, int carried, int received) {
            var cargo = route.cargo();
            var live = level.getBlockEntity(at);
            int stock = live instanceof Container c ? c.countItem(Items.STONE_BRICKS) : 0;
            long sender = source.physicalSupply(bricks(1));
            String trace = name + " " + step + " " + route.phase() + " source=" + sender
                    + " cargo=" + cargo.getCount() + " receiver=" + stock + " drive=" + route.charge();
            LogUtils.getLogger().info("COURIER_K1 {}", trace);
            h.assertTrue(sender == home && source.countItem(Items.STONE_BRICKS) == home
                    && source.protectedUnits(bricks(1)) == 64 && source.availableSupply(bricks(1)) == home - 64
                    && (carried == 0 ? cargo.isEmpty() : ItemStack.matches(cargo, bricks(carried)))
                    && stock == received && (received == 0 || live instanceof Container)
                    && (!(live instanceof ProjectTableEntity t) || t.physicalSupply(bricks(1)) == received), trace);
            var room = new AABB(source.getBlockPos()).minmax(new AABB(at)).inflate(1.5);
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, room, e -> e.getItem().is(Items.STONE_BRICKS)).isEmpty(),
                    "loose bricks outside the ledger: " + trace);
        }

        MobileGolem body() {
            var state = scene.worker().saveCustomOnly(level.registryAccess()).getCompound("Mobility");
            return (MobileGolem) level.getEntity(state.getUUID("Mobile"));
        }

        GameTestSequence walking() {
            check("start", 68, 0, 0);
            return h.startSequence().thenWaitUntil(() -> {
                h.assertTrue(route.phase() == GolemMobility.Phase.OUTBOUND, "waiting for withdrawal: " + route.status());
                h.assertTrue(body().position().distanceToSqr(route.home()) > 1, "waiting for a walking courier");
            }).thenExecute(() -> {
                h.assertTrue(route.owns(body()) && route.charge() < 24000, "no powered, bound courier");
                check("walking", 64, 4, 0);
            });
        }

        // Rehydrate both parts from independent NBT. This is a save/load boundary, not a JVM restart.
        void reload() {
            var dock = scene.worker();
            var saved = dock.saveCustomOnly(level.registryAccess());
            var old = body();
            int charge = route.charge();
            var cargo = route.cargo();
            var tag = old.saveWithoutId(new CompoundTag());
            var replacement = MobileGolemContent.TYPE.get().create(level);
            old.discard();
            dock.loadCustomOnly(saved, level.registryAccess());
            replacement.load(tag);
            h.assertTrue(level.addFreshEntity(replacement) && body() == replacement && route.owns(replacement)
                    && replacement.trip().equals(old.trip()) && charge == route.charge()
                    && ItemStack.matches(cargo, route.cargo()), "trip, drive or load changed on reload");
        }

        void returning() {
            h.assertTrue(route.phase() == GolemMobility.Phase.RETURNING, "waiting for return: " + route.status());
        }

        void docked() {
            h.assertTrue(!route.away(), "waiting for unload: " + route.status());
        }

        void unspent() {
            check("blocked", 68, 0, 0);
            h.assertTrue(!route.away() && route.enabled() && route.charge() == 24000, "refused route spent drive");
        }

        void finish(GameTestSequence seq, int returned, int stock) {
            seq.thenWaitUntil(this::returning).thenExecute(() -> check("return", 64, returned, stock))
                    .thenWaitUntil(this::docked).thenExecute(() -> check("home", 64 + returned, 0, stock))
                    .thenSucceed();
        }
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void outboundReloadDeliversOnce(GameTestHelper h) {
        var t = new Trip(h, "control", true);
        t.orderFour();
        t.walking().thenExecute(() -> {
            t.reload();
            t.check("restored", 64, 4, 0);
        }).thenWaitUntil(t::returning).thenExecute(() -> t.check("return", 64, 0, 4))
                .thenWaitUntil(t::docked).thenIdle(85).thenExecute(() -> {
                    t.docked();
                    t.check("settled", 64, 0, 4);
                    var table = t.receiver();
                    var order = table.coordinator().orders(table).getFirst();
                    h.assertTrue(order.stock() == 4 && order.pending() == 0, "delivery counted twice");
                }).thenSucceed();
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void twoFreeInOneCountedGroupCannotPromiseFour(GameTestHelper h) {
        var t = new Trip(h, "two-spaces", true);
        var table = t.source;
        var other = t.receiver();
        t.route.configure(t.scene.owner());
        t.put(other, 254);
        h.assertTrue(table.installModule(new ItemStack(CoordinatorContent.MODULE.get()))
                && table.coordinator().add(t.level, bricks(1), ResourceLocation.withDefaultNamespace("stone_bricks"),
                        true, 68, 0) > 0, "source Keep 68");
        var quote = new ExpeditionPreview(0);
        var seq = h.startSequence().thenWaitUntil(() -> h.assertTrue(
                table.coordinator().crew(table).contains(t.scene.worker()), "waiting for courier lease"))
                .thenExecute(() -> {
                    var face = MachineItemSides.Face.fromWorld(other.front(), Direction.WEST);
                    other.setSideMode(face, ProjectTableEntity.PortMode.CRAFTED_OUTPUT);
                    var rows = table.coordinator().orders(table);
                    var closed = quote.read(t.scene.owner(), table, rows);
                    h.assertTrue(closed.getString("Port").contains("input face"), "promised a closed input " + closed);
                    other.setSideMode(face, ProjectTableEntity.PortMode.INPUT);
                    t.route.configure(t.scene.owner());
                    long revision = other.revision();
                    var partial = quote.read(t.scene.owner(), table, rows);
                    h.assertTrue(partial.getInt("Fits") == 2 && partial.getBoolean("Sending")
                            && !partial.contains("Send") && other.revision() == revision, "double-counted drawer room " + partial);
                    t.check("quoted", 68, 0, 254);
                }).thenWaitUntil(() -> h.assertTrue(t.route.phase() == GolemMobility.Phase.OUTBOUND, "pickup"))
                .thenExecute(() -> t.check("outbound", 64, 4, 254));
        t.finish(seq, 2, 256);
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void fullReceiverPreventsPaymentUntilSpaceOpens(GameTestHelper h) {
        var t = new Trip(h, "full-before", true);
        t.put(t.receiver(), 256);
        var seq = h.startSequence().thenIdle(85).thenExecute(() -> {
            t.docked();
            t.check("blocked", 68, 0, 256);
            h.assertTrue(t.route.charge() == 24000, "blocked departure spent drive charge");
            var removed = t.receiver().withdrawDrawer(ProjectTableEntity.GRID, 4, false);
            h.assertTrue(ItemStack.matches(removed, bricks(4)), "could not make room");
        }).thenWaitUntil(() -> h.assertTrue(t.route.phase() == GolemMobility.Phase.OUTBOUND, "waiting for space"))
                .thenExecute(() -> t.check("walking", 64, 4, 252));
        t.finish(seq, 0, 256);
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 600)
    public static void fullAtBothEndsRetainsTheReturnAcrossReload(GameTestHelper h) {
        var t = new Trip(h, "full-both", true);
        t.walking().thenExecute(() -> {
            t.put(t.receiver(), 256);
            t.put(t.source, 192);
        }).thenWaitUntil(t::returning).thenExecute(() -> t.check("return", 256, 4, 256))
                .thenWaitUntil(() -> h.assertTrue(t.route.status().contains("make room"), "waiting for blocked unload"))
                .thenExecute(t::reload).thenIdle(45).thenExecute(() -> {
                    t.returning();
                    t.check("held", 256, 4, 256);
                    var removed = t.source.withdrawDrawer(ProjectTableEntity.GRID, 4, false);
                    h.assertTrue(ItemStack.matches(removed, bricks(4)), "could not open space for the return");
                }).thenWaitUntil(t::docked).thenExecute(() -> t.check("home", 256, 0, 256)).thenSucceed();
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void revokedHomeAccessKeepsLoadUntilRestored(GameTestHelper h) {
        var t = new Trip(h, "locked-home", true);
        var registry = t.level.registryAccess();
        t.walking().thenExecute(() -> {
            t.route.configure(t.scene.owner());
            var saved = t.source.saveCustomOnly(registry);
            new LockCode("K1 key").addToTag(saved);
            t.source.loadCustomOnly(saved, registry);
        }).thenWaitUntil(() -> h.assertTrue(t.route.status().contains("restore original"), "blocked refund"))
                .thenExecute(t::reload).thenIdle(45).thenExecute(() -> {
                    t.check("held", 64, 4, 0);
                    var saved = t.source.saveCustomOnly(registry);
                    saved.remove("Lock");
                    t.source.loadCustomOnly(saved, registry);
                }).thenWaitUntil(t::docked).thenExecute(() -> t.check("home", 68, 0, 0)).thenSucceed();
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void twoFreeBarrelSpacesReturnOnlyTheRemainder(GameTestHelper h) {
        var t = new Trip(h, "partial", false);
        t.walking().thenExecute(() -> {
            var barrel = t.scene.barrel();
            for (int i = 1; i < barrel.getContainerSize(); i++) barrel.setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            barrel.setItem(0, bricks(62));
        }).thenWaitUntil(t::returning).thenExecute(() -> {
            h.assertTrue(ItemStack.matches(t.scene.barrel().getItem(0), bricks(64)), "expected two in the live slot");
            t.check("return", 64, 2, 64);
            t.reload();
            t.check("restored", 64, 2, 64);
        }).thenWaitUntil(t::docked).thenExecute(() -> t.check("home", 66, 0, 64)).thenSucceed();
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void lockAddedDuringTravelRevokesTableAccess(GameTestHelper h) {
        var t = new Trip(h, "locked", true);
        var seq = t.walking().thenExecute(() -> {
            var receiver = t.receiver();
            h.assertTrue(t.route.allowed(t.at), "table was inaccessible before revocation");
            var tag = receiver.saveCustomOnly(t.level.registryAccess());
            new LockCode("K1 key").addToTag(tag);
            receiver.loadCustomOnly(tag, t.level.registryAccess());
            h.assertTrue(!t.route.allowed(t.at), "table still accessible without its key");
        });
        t.finish(seq, 4, 0);
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void workerLosingEditRightsTurnsBack(GameTestHelper h) {
        var t = new Trip(h, "revoked", false);
        // Scene owners have unique UUIDs. Exercise the actual worker permission check, without changing claims.
        var worker = FakePlayerFactory.get(t.level, new GameProfile(t.scene.owner().getUUID(), "CopperlineWorker"));
        t.walking().thenExecute(() -> {
            h.assertTrue(worker.mayBuild() && t.route.allowed(t.at), "worker never had edit rights");
            worker.getAbilities().mayBuild = false;
            h.assertTrue(!t.route.allowed(t.at), "worker may still edit this receiver");
        }).thenWaitUntil(t::returning).thenExecute(() -> {
            worker.getAbilities().mayBuild = true;
            t.check("return", 64, 4, 0);
        }).thenWaitUntil(t::docked).thenExecute(() -> t.check("home", 68, 0, 0)).thenSucceed();
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void lockedBarrelReturnsTheWholeLoad(GameTestHelper h) {
        var t = new Trip(h, "barrel-lock", false);
        var seq = t.walking().thenExecute(() -> {
            var barrel = t.scene.barrel();
            h.assertTrue(barrel.canOpen(t.scene.owner()), "player could not access original barrel");
            var tag = barrel.saveCustomOnly(t.level.registryAccess());
            new LockCode("K1 key").addToTag(tag);
            barrel.loadCustomOnly(tag, t.level.registryAccess());
            h.assertTrue(!barrel.canOpen(t.scene.owner()), "barrel did not lock for the player");
        });
        t.finish(seq, 4, 0);
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void incompatibleReplacementCannotTakeTheLoad(GameTestHelper h) {
        var t = new Trip(h, "replaced-solid", false);
        var seq = t.walking().thenExecute(() -> {
            h.setBlock(PORT, Blocks.STONE);
            h.assertTrue(t.scene.barrel().isRemoved() && !t.route.allowed(t.at), "registered barrel survived replacement");
        }).thenWaitUntil(t::returning).thenExecute(() ->
                h.assertTrue(t.scene.barrel().isEmpty(), "wrote into the retired barrel"));
        t.finish(seq, 4, 0);
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void disableWhileOutSurvivesReloadAndTwoRetryWindows(GameTestHelper h) {
        var t = new Trip(h, "cancel", true);
        t.walking().thenExecute(() -> {
            t.route.configure(t.scene.owner());
            t.reload();
            t.returning();
            t.check("cancelled", 64, 4, 0);
        }).thenWaitUntil(t::docked).thenIdle(85).thenExecute(() -> {
            t.docked();
            h.assertTrue(!t.route.enabled(), "cancelled route restarted");
            t.check("settled", 68, 0, 0);
        }).thenSucceed();
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void coldSavedPortReturnsWithoutLoadingAChunk(GameTestHelper h) {
        var t = new Trip(h, "cold", true);
        // The test room is force-loaded. Substitute only the two saved port positions after real withdrawal.
        var cold = t.at.offset(4096, 0, 0);
        Runnable unloaded = () -> h.assertTrue(!t.level.hasChunkAt(cold)
                && t.level.getChunkSource().getChunkNow(cold.getX() >> 4, cold.getZ() >> 4) == null,
                "cold fixture loaded");
        var seq = t.walking().thenExecute(() -> {
            unloaded.run();
            var dock = t.scene.worker();
            var saved = dock.saveCustomOnly(t.level.registryAccess());
            var state = saved.getCompound("Mobility");
            state.getCompound("Destination").putLong("Pos", cold.asLong());
            state.getList("Ports", Tag.TAG_COMPOUND).getCompound(0).putLong("Pos", cold.asLong());
            dock.loadCustomOnly(saved, t.level.registryAccess());
            h.assertTrue(t.route.ports().getFirst().pos().equals(cold) && t.route.owns(t.body())
                    && !t.route.allowed(cold), "cold destination did not restore safely");
            t.check("restored", 64, 4, 0);
        }).thenWaitUntil(t::returning).thenExecute(() -> {
            unloaded.run();
            h.assertTrue(!t.route.allowed(cold), "loaded or authorized cold destination during return");
            t.check("return", 64, 4, 0);
        }).thenWaitUntil(t::docked);
        seq.thenExecuteFor(85, unloaded).thenExecute(() -> {
            t.docked();
            t.check("settled", 68, 0, 0);
        }).thenSucceed();
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void replacementStationAtSamePortCannotInheritPaidCargo(GameTestHelper h) {
        var t = new Trip(h, "replaced-table", true);
        t.orderFour();
        var seq = t.walking().thenExecute(() -> {
            var old = t.receiver();
            var id = old.saveCustomOnly(t.level.registryAccess()).getCompound("Coordinator").getUUID("Id");
            t.level.removeBlock(t.at, false);
            var fresh = WorkshopPlanningGameTests.table(h, PORT);
            t.orderFour();
            var newId = fresh.saveCustomOnly(t.level.registryAccess()).getCompound("Coordinator").getUUID("Id");
            h.assertTrue(old.isRemoved() && old != fresh && !id.equals(newId), "same station instead of replacement");
            t.reload();
            t.check("new-station", 64, 4, 0);
        });
        t.finish(seq, 4, 0);
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void manualHelpEnRouteIsSeparateFromCourierStock(GameTestHelper h) {
        var t = new Trip(h, "help", true);
        t.orderFour();
        var seq = t.walking().thenExecute(() -> {
            var table = t.receiver();
            long before = table.revision();
            t.put(table, 4);
            var order = table.coordinator().orders(table).getFirst();
            h.assertTrue(table.revision() != before && order.keepStock() && order.stock() == order.quantity()
                    && order.pending() == 0, "help did not satisfy the receiving order before arrival");
            t.check("satisfied", 64, 4, 4);
        });
        // A manual route has no Keep-order cap. Account for the player's four independently.
        t.finish(seq, 0, 8);
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void namedSampleCannotSpendPlainStock(GameTestHelper h) {
        var t = new Trip(h, "named-sample", true);
        var named = bricks(1);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("K1 engraved"));
        t.route.sample(named);
        h.assertTrue(ItemStack.matches(t.route.sample(), named) && t.source.availableSupply(named) == 0,
                "sample must differ from all four spendable plain bricks");
        var seq = h.startSequence().thenIdle(85).thenExecute(() -> {
            t.unspent();
            t.route.sample(bricks(1));
        });
        t.finish(seq, 0, 4);
    }

    @GameTest(batch = BATCH, template = "test_room", timeoutTicks = 500)
    public static void legacyCoordinateAloneNeedsAnExplicitRelink(GameTestHelper h) {
        var t = new Trip(h, "legacy", true);
        var dock = t.scene.worker();
        var saved = dock.saveCustomOnly(t.level.registryAccess());
        var link = saved.getCompound("Mobility").getList("Ports", Tag.TAG_COMPOUND).getCompound(0);
        link.remove("Receiver"); // Pre-K1 save has only Pos and Face.
        dock.loadCustomOnly(saved, t.level.registryAccess());
        h.assertTrue(t.route.ports().size() == 1 && t.route.ports().getFirst().pos().equals(t.at),
                "missing registration instead of an unverified link");
        var seq = h.startSequence().thenIdle(85).thenExecute(() -> {
            t.unspent();
            t.route.clearPorts();
            h.assertTrue(t.route.register(t.scene.owner(), t.at, Direction.WEST), "manual relink failed");
        });
        t.finish(seq, 0, 4);
    }
}
