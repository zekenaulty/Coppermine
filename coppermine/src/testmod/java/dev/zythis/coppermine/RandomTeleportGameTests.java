package dev.zythis.coppermine;

import java.util.concurrent.CompletableFuture;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.border.WorldBorder;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class RandomTeleportGameTests {
    @GameTest(template="test_room", timeoutTicks=40)
    public static void randomTeleportRejectsUnsafeLandings(GameTestHelper h) {
        var level=h.getLevel();
        var feet=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(feet.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(feet,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(feet.above(),Blocks.AIR.defaultBlockState());
        h.assertTrue(RandomTeleport.safe(level,feet),"dry stone landing rejected");
        for(var hazard:new net.minecraft.world.level.block.Block[]{Blocks.AIR,Blocks.LAVA,Blocks.WATER,Blocks.MAGMA_BLOCK,Blocks.CACTUS,Blocks.CAMPFIRE,Blocks.POWDER_SNOW}) {
            level.setBlockAndUpdate(feet.below(),hazard.defaultBlockState());
            h.assertTrue(!RandomTeleport.safe(level,feet),"unsafe floor accepted: "+hazard);
        }
        level.setBlockAndUpdate(feet.below(),Blocks.STONE.defaultBlockState());
        for(var hazard:new net.minecraft.world.level.block.Block[]{Blocks.WATER,Blocks.LAVA,Blocks.FIRE,Blocks.STONE}) {
            level.setBlockAndUpdate(feet,hazard.defaultBlockState());
            h.assertTrue(!RandomTeleport.safe(level,feet),"unsafe feet accepted: "+hazard);
        }
        level.setBlockAndUpdate(feet,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(feet.above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(!RandomTeleport.safe(level,feet),"blocked headroom accepted");
        level.setBlockAndUpdate(feet.above(),Blocks.AIR.defaultBlockState());
        h.assertTrue(feet.equals(RandomTeleport.findColumn(level,feet.getX(),feet.getZ(),feet.getY(),true)),"existing cavity not found");
        h.succeed();
    }
    @GameTest(template="test_room", timeoutTicks=40)
    public static void randomTeleportRejectsRoofAndFindsNearbyCavity(GameTestHelper h) {
        var level=h.getLevel();
        var feet=h.absolutePos(new BlockPos(3,2,3));
        level.setBlockAndUpdate(feet.below(),Blocks.BEDROCK.defaultBlockState());
        level.setBlockAndUpdate(feet,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(feet.above(),Blocks.AIR.defaultBlockState());
        h.assertTrue(!RandomTeleport.safe(level,feet),"bedrock roof accepted");
        level.setBlockAndUpdate(feet.below(),Blocks.STONE.defaultBlockState());
        h.assertTrue(feet.equals(RandomTeleport.findColumn(level,feet.getX(),feet.getZ(),feet.getY()+1,true)),"nearby cavity not found");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=40)
    public static void randomTeleportChecksEntireColumnAndRange(GameTestHelper h) {
        var border = new WorldBorder();
        border.setCenter(0, 0);
        border.setSize(9.5);
        h.assertTrue(RandomTeleport.inside(border, new BlockPos(3, 64, -4)), "interior column rejected");
        var east = new BlockPos(4, 64, 0);
        var north = new BlockPos(0, 64, -5);
        h.assertTrue(border.isWithinBounds(east) && !border.isWithinBounds(north),
            "expected vanilla to test the minimum corner of each column");
        for (var edge : new BlockPos[]{east, north, new BlockPos(-5, 64, 0), new BlockPos(0, 64, 4)}) {
            h.assertTrue(!RandomTeleport.inside(border, edge), "partial column accepted at " + edge);
        }
        var origin = new BlockPos(-23000, 200, 14000);
        h.assertTrue(RandomTeleport.inRange(origin,-23000,14256)
                  && RandomTeleport.inRange(origin,-25048,14000), "inclusive range endpoints rejected");
        h.assertTrue(!RandomTeleport.inRange(origin,-23000,14255)
                  && !RandomTeleport.inRange(origin,-25048,14001), "out-of-range column accepted");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=40)
    public static void randomTeleportCommandsRespectStateAndCooldown(GameTestHelper h) throws Exception {
        var player = RollCrusherGameTests.actor(h.getLevel());
        var dispatch = player.server.getCommands().getDispatcher();
        var source = player.createCommandSourceStack().withPermission(0);
        var data = Copperline.data(player);
        var origin = player.position();
        var now = h.getLevel().getGameTime();
        try {
            h.assertTrue(!RandomTeleport.supported(player.server.getLevel(Level.NETHER))
                      && !RandomTeleport.supported(player.server.getLevel(Level.END)), "restricted world supported");
            player.getAbilities().mayBuild = false;
            h.assertTrue(dispatch.execute("coppermine rtp", source) == 0 && !data.contains("RandomTeleportAttempt"),
                "ineligible player spent a cooldown or requested terrain");
            player.getAbilities().mayBuild = true;
            h.assertTrue(dispatch.execute("coppermine rtp", source) == 1
                      && dispatch.execute("coppermine rtp", source) == 0, "player could not start exactly one request");
            h.assertTrue(dispatch.execute("coppermine rtp cancel", source) == 1
                      && dispatch.execute("coppermine rtp cancel", source) == 0, "cancellation was not exact once");
            data.putLong("RandomTeleportAttempt", now - RandomTeleport.COOLDOWN + 1);
            h.assertTrue(dispatch.execute("coppermine rtp", source) == 0, "cancellation bypassed cooldown");
            data.putLong("RandomTeleportAttempt", now - RandomTeleport.COOLDOWN);
            h.assertTrue(dispatch.execute("coppermine rtp", source) == 1, "request refused after cooldown");
            RandomTeleport.changedDimension(new PlayerEvent.PlayerChangedDimensionEvent(player, Level.OVERWORLD, Level.NETHER));
            h.assertTrue(RandomTeleport.cancel(player) == 0 && player.position().equals(origin),
                "dimension change kept a stale request or moved the player");
        } finally {
            RandomTeleport.cancel(player);
        }
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=40)
    public static void randomTeleportCancellationDetachesLateTerrain(GameTestHelper h) {
        var requests = new RandomTeleport.Requests();
        var player = RollCrusherGameTests.actor(h.getLevel());
        var first = new RandomTeleport.Search(player, h.getLevel(), player.blockPosition(), false, 0, 0);
        var terrain = new CompletableFuture<Void>();
        requests.add(first);
        requests.await(first, new BlockPos(500, 60, 200), terrain);
        h.assertTrue(requests.remove(player) && !terrain.isCancelled(), "cancelled a shared generation future");
        var next = new RandomTeleport.Search(player, h.getLevel(), player.blockPosition(), false, 0, 100);
        h.assertTrue(requests.add(next), "cancelled terrain still held the player");
        terrain.complete(null);
        h.assertTrue(requests.completed() == null, "stale destination delivered to a new request");
        var target = new BlockPos(-500, 60, -200);
        requests.await(next, target, CompletableFuture.completedFuture(null));
        var result = requests.completed();
        h.assertTrue(result != null && result.search() == next && result.column().equals(target)
                  && requests.completed() == null && !requests.remove(player), "live completion was lost or repeated");
        h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=40)
    public static void randomTeleportStalledTerrainCannotStrandOtherPlayers(GameTestHelper h) {
        var requests = new RandomTeleport.Requests();
        var one = RollCrusherGameTests.actor(h.getLevel());
        var two = RollCrusherGameTests.actor(h.getLevel());
        var first = new RandomTeleport.Search(one, h.getLevel(), one.blockPosition(), false, 3, 7);
        var second = new RandomTeleport.Search(two, h.getLevel(), two.blockPosition(), false, 0, 27);
        var terrain = new CompletableFuture<Void>();
        requests.add(first);
        requests.await(first, new BlockPos(500, 60, 200), terrain);
        requests.add(second);
        requests.expire(RandomTeleport.TIMEOUT + 7);
        h.assertTrue(!requests.remove(one) && !requests.add(second), "wrong request expired");
        requests.expire(RandomTeleport.TIMEOUT + 27);
        h.assertTrue(!requests.remove(two) && !terrain.isDone(), "queued player stranded or shared future cancelled");
        terrain.complete(null);
        h.assertTrue(requests.completed() == null, "timed out destination was delivered");
        h.succeed();
    }
}
