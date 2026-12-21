package dev.zythis.coppermine;

import dev.zythis.coppermine.StationExplorer.*;
import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.joml.Vector3f;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationExplorerGameTests {
    private static CopperlineConduitEntity conduit(GameTestHelper h, BlockPos at) {
        h.getLevel().setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        return (CopperlineConduitEntity)h.getLevel().getBlockEntity(at);
    }

    private static void redraw(GameTestHelper h, CopperlineConduitEntity conduit) {
        var state = conduit.getBlockState();
        var at = conduit.getBlockPos();
        var block = (CopperlineConduitBlock)state.getBlock();
        h.getLevel().setBlockAndUpdate(at, block.computeArms(h.getLevel(), at, state));
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void explorerRequiresSameOpenPlacedStationAndEmptyCursor(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var player = bench.p;
        var menu = bench.open(player);
        h.assertTrue(!menu.canExplore(player), "opened outside Item sides");
        h.assertTrue(menu.clickMenuButton(player, ProjectTableMenu.SIDES) && menu.canExplore(player), "valid table rejected");
        menu.setCarried(new ItemStack(Items.COPPER_INGOT));
        h.assertTrue(!menu.canExplore(player), "cursor was ignored");
        menu.setCarried(ItemStack.EMPTY);
        var level = h.getLevel();
        level.setBlockAndUpdate(bench.at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
        h.assertTrue(!menu.canExplore(player), "view followed a replacement");
        var refinery = new ProjectTableMenu(2, player.getInventory(), ProjectTableEntity.at(level, bench.at));
        player.containerMenu = refinery;
        h.assertTrue(refinery.clickMenuButton(player, ProjectTableMenu.SIDES) && refinery.canExplore(player),
                "refinery workbench could not inspect a branch");
        player.setPos(player.getX() + 20, player.getY(), player.getZ());
        h.assertTrue(!refinery.canExplore(player), "view allowed outside station reach");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void branchRetainsLoopsButStopsAtStationClosedArmsAndDeniedBlocks(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var level = h.getLevel();
        var at = bench.at;
        var root = conduit(h, at.east());
        var next = conduit(h, at.east(2));
        var a = conduit(h, at.east().south());
        var b = conduit(h, at.east(2).south());
        var unrelated = conduit(h, at.west());
        unrelated.port(ConduitDomain.ITEM, Direction.EAST).extract = true;
        root.port(ConduitDomain.ITEM, Direction.WEST).extract = true;
        var leaf = at.east(3);
        level.setBlockAndUpdate(leaf, Blocks.BARREL.defaultBlockState());
        var insert = next.rule(ConduitDomain.ITEM, Direction.EAST, Direction.UP, 3);
        insert.insert = true;
        insert.insertChannel = 9;
        insert.insertFilter.items[0] = ProjectTableGameTests.marked(Items.WHEAT, "private sample", 11);
        insert.insertFilter.limit = true;
        for (var segment : List.of(root, next, a, b, unrelated)) redraw(h, segment);

        var scene = StationExplorer.scan(level, at, Direction.EAST, tracked -> true, pos -> true);
        var east = BlockPos.ZERO.east();
        var end = scene.at(east.east());
        h.assertTrue(scene.nodes().size() == 6 && scene.at(BlockPos.ZERO.west()) == null
                && scene.at(east.south()).linked(Direction.EAST) && end.linked(Direction.SOUTH),
                "loop lost or unrelated station face traversed");
        h.assertTrue(end.rules().stream().anyMatch(r -> r.arm() == Direction.EAST && r.target() == Direction.UP
                && r.number() == 3 && r.insert() == 9 && r.inFilter() == Filter.STOCK),
                "physical arm, capability face and independent rule were conflated");
        var snapshot = new Snapshot(new Request(5, 92, bench.table.front(), Direction.EAST), scene);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
        try {
            Snapshot.CODEC.encode(buf, snapshot);
            h.assertTrue(buf.readableBytes() < 512 && Snapshot.CODEC.decode(buf).equals(snapshot), "scene did not round trip");
            buf.clear();
            Request.CODEC.encode(buf, snapshot.request());
            buf.writeEnum(Stop.COMPLETE);
            buf.writeVarInt(StationExplorer.MAX_NODES + 1);
            boolean refused = false;
            try { Snapshot.CODEC.decode(buf); } catch (IllegalArgumentException expected) { refused = true; }
            h.assertTrue(refused, "oversized node count accepted");
        } finally { buf.release(); }

        var denied = StationExplorer.scan(level, at, Direction.EAST, tracked -> true, pos -> !pos.equals(leaf));
        var hidden = denied.at(east.east());
        h.assertTrue(denied.stop() == Stop.UNAVAILABLE && denied.at(east.east(2)) == null
                && hidden.boundary(Direction.EAST) && hidden.rules().stream().noneMatch(r -> r.arm() == Direction.EAST)
                && !CopperlineConduitBlock.connected(hidden.model(), Direction.EAST), "denied endpoint leaked");
        next.setSideClosed(Direction.WEST, true);
        a.setSideClosed(Direction.NORTH, true);
        h.assertTrue(StationExplorer.scan(level, at, Direction.EAST, tracked -> true, p -> true).nodes().size() == 2,
                "stale arms ignored the receiving conduit's closures");
        root.setSideClosed(Direction.WEST, true);
        h.assertTrue(StationExplorer.scan(level, at, Direction.EAST, tracked -> true, p -> true).nodes().isEmpty(), "closed root accepted");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void explorerBoundsLoadedWorkAndDoesNotLoadMissingChunks(GameTestHelper h) {
        var bench = new ProjectTableGameTests.Bench(h);
        var level = h.getLevel();
        var distant = bench.at.east(1_000_000);
        var untracked = StationExplorer.scan(level, distant, Direction.NORTH, tracked -> false, pos -> {
            throw new AssertionError("queried an untracked position");
        });
        h.assertTrue(untracked.stop() == Stop.UNAVAILABLE, "revealed unloaded state outside tracking view");
        var missing = StationExplorer.scan(level, distant, Direction.NORTH, tracked -> true, pos -> {
            throw new AssertionError("queried a block in a missing chunk");
        });
        h.assertTrue(missing.stop() == Stop.UNLOADED && !level.hasChunkAt(distant), "loaded an absent chunk");
        for (int x = 1; x <= 6; x++) for (int z = 1; z <= 6; z++)
            conduit(h, h.absolutePos(new BlockPos(x, 4, z)));
        var root = (CopperlineConduitEntity)level.getBlockEntity(bench.at.above());
        root.port(ConduitDomain.ITEM, Direction.DOWN).insert = true;
        redraw(h, root);
        h.runAfterDelay(4, () -> {
            var scene = StationExplorer.scan(level, bench.at, Direction.UP, tracked -> true, pos -> true);
            h.assertTrue(scene.stop() == Stop.LIMIT && scene.nodes().size() == StationExplorer.MAX_NODES
                    && scene.nodes().stream().anyMatch(n -> n.boundary() != 0), "large mesh not bounded and marked partial");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void explorerPicksNearestWorldFacesAfterPanOrbitAndCursorZoom(GameTestHelper h) {
        var camera = new StationExplorerCamera();
        var rear = new Node(BlockPos.ZERO, Blocks.STONE.defaultBlockState(), Kind.STATION, 0, 0, 0, List.of(), false);
        var front = new Node(BlockPos.ZERO.south(), Blocks.BARREL.defaultBlockState(), Kind.ENDPOINT, 0, 0, 0, List.of(), false);
        var scene = new Scene(List.of(front, rear), Stop.COMPLETE);
        h.assertTrue(camera.pick(scene, 0, 0).offset().equals(front.offset()), "picked through the front block");
        scene = new Scene(List.of(rear), Stop.COMPLETE);
        camera.home(scene, 87, 104, 150, 150);
        camera.pan(11, -7);
        for (Direction side : Direction.values()) {
            var normal = new Vector3f(side.getStepX(), side.getStepY(), side.getStepZ());
            if (camera.view().transform(new Vector3f(normal)).z < 0)
                camera.orbit(BlockPos.ZERO, (float)Math.PI, side.getAxis().isVertical() ? side.getStepY() * 2 : 0);
            var point = camera.project(normal.mul(.5f));
            camera.zoom(point.x, point.y, .87f);
            var hit = camera.pick(scene, point.x, point.y);
            h.assertTrue(hit != null && hit.side() == side, "wrong world face after orbit and zoom " + side);
        }
        h.assertTrue(camera.pick(scene, -200, -200) == null, "empty space selected a block");
        h.succeed();
    }
}
