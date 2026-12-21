package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class DungeonPuzzleGameTests {
    private static final String GALLERY = "counterweight_gallery";

    private static BlockPos point(SurveyTrialGameTests.Room room, int x, int y, int z) {
        return room.origin.offset(new BlockPos(x, y, z).rotate(room.rotation));
    }

    private static void handle(SurveyTrialGameTests.Room room, ServerPlayer actor, int x) {
        room.use(actor, point(room, x, 3, 9));
    }

    private static void assertWeight(SurveyTrialGameTests.Room room, int x, boolean extended) {
        var level = room.scope.level;
        var id = x == 14 ? "moon_seated" : x == 20 ? "bell_seated" : "sun_seated";
        var receiver = room.definition().inputs().stream().filter(input -> input.id().equals(id))
            .findFirst().orElseThrow();
        room.scope.h.assertTrue(level.getBlockState(point(room, x, 2, extended ? 6 : 7)).is(Blocks.REDSTONE_BLOCK),
            id + " weight did not travel in " + room.rotation);
        room.scope.h.assertTrue(level.hasNeighborSignal(room.at(receiver.offset())) == (x == 20 ? !extended : extended),
            id + " socket disagrees with the position of its redstone weight in " + room.rotation);
    }

    @GameTest(template="test_room", batch="world_starts", timeoutTicks=900)
    public static void galleryWeightsMoveAndRetractInEveryRotation(GameTestHelper h) {
        var scope = new SurveyTrialGameTests.Scope(h, 688128);
        scope.cover(scope.origin.offset(-43, -1, -43), scope.origin.offset(43, 14, 43));
        var engineer = scope.actor("WeightInspector", false);
        var sequence = h.startSequence().thenWaitUntil(scope::ready);
        for (var rotation : Rotation.values()) {
            var room = new SurveyTrialGameTests.Room(scope, GALLERY, scope.origin, rotation);
            sequence.thenExecute(() -> {
                room.place();
                for (int rail : new int[]{14, 20, 26}) {
                    assertWeight(room, rail, false);
                    handle(room, engineer, rail);
                }
            }).thenIdle(10).thenExecute(() -> {
                for (int rail : new int[]{14, 20, 26}) {
                    assertWeight(room, rail, true);
                    handle(room, engineer, rail);
                }
            }).thenIdle(10).thenExecute(() -> {
                for (int rail : new int[]{14, 20, 26}) assertWeight(room, rail, false);
                room.erase();
            });
        }
        sequence.thenSucceed();
    }

    @GameTest(template="test_room", batch="world_starts", timeoutTicks=700)
    public static void galleryRequiresSeatedWeightsAndRemembersItsOpenStrongroom(GameTestHelper h) {
        var scope = new SurveyTrialGameTests.Scope(h, 720896);
        var room = new SurveyTrialGameTests.Room(scope, GALLERY, scope.origin, Rotation.CLOCKWISE_90);
        room.cover();
        var player = scope.actor("GallerySurveyor", true);
        h.startSequence().thenWaitUntil(scope::ready).thenExecute(() -> {
            room.place();
            room.enter(player);
        }).thenWaitUntil(room::assertStarted).thenExecute(() -> {
            handle(room, player, 20);
        }).thenIdle(10).thenExecute(() -> {
            handle(room, player, 14);
            handle(room, player, 26);
        }).thenIdle(35).thenExecute(() -> {
            h.assertTrue(!room.flag("Solved"), "throwing every lever bypassed the gallery relief");
            room.assertGateClosed();
            handle(room, player, 20);
        }).thenIdle(7).thenExecute(() -> {
            h.assertTrue(!room.flag("Solved"), "the gallery latch skipped its settling time");
            handle(room, player, 26);
        }).thenIdle(25).thenExecute(() -> {
            h.assertTrue(!room.flag("Solved") && room.counter("settled") == 0,
                "a briefly aligned set of weights latched after release");
            handle(room, player, 26);
        }).thenWaitUntil(() -> h.assertTrue(room.flag("Solved"), "matching the relief never latched the counterweights"))
        .thenExecute(() -> {
            handle(room, player, 14);
            room.roundTrip();
        }).thenWaitUntil(() -> h.assertTrue(room.guard(0) != null && room.guard(1) != null,
            "marked gallery approaches failed to produce their wardens")).thenExecute(() -> {
            room.guard(0).kill();
            room.guard(1).kill();
        }).thenWaitUntil(() -> h.assertTrue(room.flag("Won"), "secured gallery never opened"))
        .thenExecute(() -> {
            room.roundTrip();
            h.assertTrue(room.flag("Solved") && room.flag("Won"), "an opened gallery forgot the solved counterweights");
            for (var offset : BlockPos.betweenClosed(room.definition().gate().min(), room.definition().gate().max()))
                h.assertTrue(scope.level.getBlockState(room.at(offset)).isAir(), "the path to the strongroom stayed barred");
            room.useSeal(player);
            h.assertTrue(room.record().claimed, "the gallery's cache could not be reached and claimed");
        }).thenSucceed();
    }
}
