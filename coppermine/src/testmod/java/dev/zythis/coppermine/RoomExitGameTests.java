package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomExit.Result.*;

import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** All three sites fit in the test structure. Simulate the directory, never move the world's spawn. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RoomExitGameTests {
    private static final String KEY = "CopperminePilotExit";

    private static final class Trial implements FoldRoomExit.Directory {
        final GameTestHelper h;
        final MonsterArenaProtectionGameTests.Scope scope;
        final UUID room = UUID.randomUUID();
        final ServerPlayer player;
        final BlockPos threshold, old, moved, spawn;
        final FoldRoomExit exit;
        final UUID visit;
        BlockPos home;
        boolean online = true, privateAllowed = true;
        int reads;
        Runnable inspect = () -> {};

        Trial(GameTestHelper h) {
            this.h = h;
            scope = new MonsterArenaProtectionGameTests.Scope(h);
            threshold = at(3);
            old = at(8);
            moved = at(13);
            spawn = at(18);
            pad(threshold);
            pad(old);
            pad(moved);
            player = scope.actor();
            stand(player, old);
            h.getLevel().addNewPlayer(player);
            home = old;
            exit = restart();
            visit = exit.prepare(player).orElseThrow();
            stand(player, threshold);
            // No old landing, no old entrance, no pad at spawn. Move the address after admission.
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                h.getLevel().setBlockAndUpdate(old.offset(x, -1, z), Blocks.AIR.defaultBlockState());
            home = moved;
        }

        BlockPos at(int x) { return h.absolutePos(new BlockPos(x, 4, 5)); }

        void pad(BlockPos center) {
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
                h.getLevel().setBlockAndUpdate(center.offset(x, -1, z), Blocks.STONE.defaultBlockState());
        }

        void stand(ServerPlayer p, BlockPos at) {
            p.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
        }

        FoldRoomExit restart() {
            return new FoldRoomExit(room, GlobalPos.of(h.getLevel().dimension(), threshold), this);
        }

        @Override public Optional<BlockPos> home(ServerPlayer p) {
            reads++;
            return Optional.ofNullable(home);
        }
        @Override public BlockPos spawn(ServerPlayer p) { return spawn; }
        @Override public boolean connected(ServerPlayer p) { return online; }
        @Override public boolean allowed(ServerPlayer p, BlockPos pos, boolean shared) {
            inspect.run();
            return shared || privateAllowed;
        }

        void expect(FoldRoomExit.Result expected, BlockPos at) {
            var actual = exit.leave(player, visit);
            h.assertTrue(actual == expected && player.position().equals(Vec3.atBottomCenterOf(at)),
                    "Expected " + expected + " at " + at + ", got " + actual + " at " + player.position());
        }

        void restartWithIntent() {
            // Emulate a player save from inside the travel callback, before acknowledgement.
            var data = player.getPersistentData();
            var image = data.getCompound(KEY).copy();
            image.putLong("Target", moved.asLong());
            data.put(KEY, image);
        }
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void lostDoorFindsTheRelocatedBaseOnce(GameTestHelper h) {
        var t = new Trial(h);
        h.assertTrue(t.player.getInventory().isEmpty() && t.player.totalExperience == 0, "trained fixture");
        h.assertFalse(FoldRoomExit.safe(t.player, t.old), "destroyed landing still usable");
        t.expect(ARRIVED, t.moved);
        h.assertFalse(t.player.getPersistentData().contains(KEY), "spent visit retained");
        t.expect(DENIED, t.moved);
        h.assertTrue(t.player.getInventory().isEmpty() && t.player.totalExperience == 0, "return gave supplies");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void anotherPlayerCannotBorrowAVisitOrReadItsDestination(GameTestHelper h) {
        var t = new Trial(h);
        var other = t.scope.actor();
        t.stand(other, t.threshold);
        h.getLevel().addNewPlayer(other);
        other.getPersistentData().put(KEY, t.player.getPersistentData().getCompound(KEY).copy());
        h.assertTrue(t.exit.leave(other, t.visit) == DENIED && other.blockPosition().equals(t.threshold),
                "borrowed receipt worked");
        h.assertTrue(t.exit.leave(t.player, UUID.randomUUID()) == DENIED && t.reads == 0, "leaked a route");
        h.assertTrue(t.exit.prepare(t.player).isEmpty(), "overwrote first visit");
        t.expect(ARRIVED, t.moved);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void unsafeBothWaysRetainsTheRightAcrossDisconnect(GameTestHelper h) {
        var t = new Trial(h);
        t.player.getInventory().setItem(11, new ItemStack(Items.COPPER_INGOT, 7));
        h.getLevel().setBlockAndUpdate(t.moved.above(), Blocks.STONE.defaultBlockState());
        t.pad(t.spawn);
        h.getLevel().setBlockAndUpdate(t.spawn.below(), Blocks.MAGMA_BLOCK.defaultBlockState());
        t.expect(BLOCKED, t.threshold);
        var saved = t.player.getPersistentData().getCompound(KEY).copy();
        t.online = false;
        t.expect(DENIED, t.threshold);
        t.online = true;
        h.assertTrue(saved.equals(t.player.getPersistentData().get(KEY)), "refusal consumed the visit");
        h.getLevel().setBlockAndUpdate(t.spawn.below(), Blocks.STONE.defaultBlockState());
        h.assertTrue(t.restart().leave(t.player, t.visit) == ARRIVED, "safe fallback failed");
        t.expect(DENIED, t.spawn);
        h.assertTrue(t.player.getInventory().countItem(Items.COPPER_INGOT) == 7, "changed carried payment");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void deniedClaimAndOccupiedSpawnCanRecoverIndependently(GameTestHelper h) {
        var t = new Trial(h);
        t.pad(t.spawn);
        t.privateAllowed = false;
        var occupant = t.scope.actor();
        t.stand(occupant, t.spawn);
        h.getLevel().addNewPlayer(occupant);
        t.expect(BLOCKED, t.threshold);
        t.stand(occupant, t.old);
        t.expect(ARRIVED, t.spawn);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void absentHomeAndColdOrOutOfBoundsAddressesDoNotLoadTerrain(GameTestHelper h) {
        var t = new Trial(h);
        var chunks = h.getLevel().getChunkSource();
        t.home = null;
        t.expect(BLOCKED, t.threshold);
        t.home = new BlockPos(29_000_000, 60, 29_000_000);
        int x = t.home.getX() >> 4;
        h.assertTrue(chunks.getChunkNow(x, x) == null, "remote chunk was hot");
        t.expect(BLOCKED, t.threshold);
        h.assertTrue(chunks.getChunkNow(x, x) == null, "probe loaded a chunk");
        t.home = new BlockPos(Integer.MAX_VALUE, 0, 0);
        t.expect(BLOCKED, t.threshold);
        t.home = t.moved;
        t.expect(ARRIVED, t.moved);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void changingAddressAndReentrantRequestsCannotRaceTheTransfer(GameTestHelper h) {
        var t = new Trial(h);
        t.inspect = () -> {
            h.assertTrue(t.exit.leave(t.player, t.visit) == DENIED, "nested travel");
            t.home = t.old;
        };
        t.expect(BLOCKED, t.threshold);
        t.inspect = () -> {};
        t.home = t.moved;
        t.expect(ARRIVED, t.moved);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void recheckThePadAndConnectionAfterTheLastPermissionRead(GameTestHelper h) {
        var t = new Trial(h);
        t.inspect = () -> {
            if (t.reads == 2) h.getLevel().setBlockAndUpdate(t.moved, Blocks.LAVA.defaultBlockState());
        };
        t.expect(BLOCKED, t.threshold);
        h.getLevel().setBlockAndUpdate(t.moved, Blocks.AIR.defaultBlockState());
        t.inspect = () -> {
            if (t.reads == 4) t.online = false;
        };
        t.expect(DENIED, t.threshold);
        t.online = true;
        t.inspect = () -> {};
        t.expect(ARRIVED, t.moved);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void travelVetoLeavesTheRightAndDoesNotRetryItself(GameTestHelper h) {
        var t = new Trial(h);
        var calls = new int[1];
        Consumer<EntityTravelToDimensionEvent> veto = event -> {
            if (event.getEntity() != t.player) return;
            calls[0]++;
            h.assertTrue(t.exit.leave(t.player, t.visit) == DENIED, "reentered during native travel");
            event.setCanceled(true);
        };
        NeoForge.EVENT_BUS.addListener(veto);
        try {
            t.expect(RETRY, t.threshold);
            h.assertTrue(calls[0] == 1, "unexpected travel count");
        } finally {
            NeoForge.EVENT_BUS.unregister(veto);
        }
        t.expect(ARRIVED, t.moved);
        t.expect(DENIED, t.moved);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void interruptedBeforeMoveNeedsASeparateRetry(GameTestHelper h) {
        var t = new Trial(h);
        t.restartWithIntent();
        h.assertTrue(t.restart().leave(t.player, t.visit) == RETRY && t.reads == 0, "auto-replayed movement");
        t.privateAllowed = false;
        t.expect(BLOCKED, t.threshold);
        t.privateAllowed = true;
        t.expect(ARRIVED, t.moved);
        t.expect(DENIED, t.moved);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void interruptedAfterMoveNeverReplaysEvenIfTheBaseMovesAgain(GameTestHelper h) {
        var t = new Trial(h);
        t.restartWithIntent();
        t.stand(t.player, t.moved);
        t.home = t.old;
        h.assertTrue(t.restart().leave(t.player, t.visit) == ALREADY_ARRIVED && t.reads == 0, "replayed arrival");
        t.expect(DENIED, t.moved);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "room_exit")
    public static void unknownLocationAndForeignRecordStayHeld(GameTestHelper h) {
        var t = new Trial(h);
        t.restartWithIntent();
        t.stand(t.player, t.spawn);
        t.expect(HOLD, t.spawn);
        t.stand(t.player, t.threshold);
        t.player.getPersistentData().getCompound(KEY).putUUID("Room", UUID.randomUUID());
        t.expect(HOLD, t.threshold);
        h.assertTrue(t.reads == 0 && t.player.getPersistentData().getCompound(KEY).contains("Target"),
                "consumed disputed intent");
        h.succeed();
    }
}
