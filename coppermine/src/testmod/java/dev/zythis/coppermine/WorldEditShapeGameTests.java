package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.WorldEditShapeOps;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #397: cones, pyramids, configurable hollow shell thickness, and the shapes they share commands with. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorldEditShapeGameTests {
    private static ServerPlayer editor(GameTestHelper h, String name) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        var at = h.absolutePos(new BlockPos(0, 1, 0));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        p.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        return p;
    }

    private static int run(ServerPlayer p, String command) throws CommandSyntaxException {
        return p.server.getCommands().getDispatcher().execute(command, p.createCommandSourceStack().withPermission(0));
    }

    private static String xyz(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    /** Every non-air cell in a local box, as offsets from {@code origin} (local). */
    private static Set<BlockPos> solid(GameTestHelper h, BlockPos origin, BlockPos from, BlockPos to) {
        var out = new HashSet<BlockPos>();
        for (var at : BlockPos.betweenClosed(from, to))
            if (!h.getBlockState(at).isAir()) out.add(at.subtract(origin).immutable());
        return out;
    }

    private static void clear(GameTestHelper h, BlockPos from, BlockPos to) {
        for (var at : BlockPos.betweenClosed(from, to)) h.setBlock(at, Blocks.AIR);
    }

    /** The rounded ellipse of radii rx + 1/2 and rz + 1/2, as upstream WorldEdit's cylinder (#397). */
    private static boolean inEllipse(int x, int z, int rx, int rz) {
        long a = 2L * rx + 1, b = 2L * rz + 1;
        return 4L * x * x * b * b + 4L * z * z * a * a <= a * a * b * b;
    }

    /** #397: a solid cone has the full base, nests each layer inside the one below and ends in a one-block tip. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aConeTapersFromItsFullBaseToATip(GameTestHelper h) {
        var cone = new HashSet<>(WorldEditShapeOps.coneCells(3, 2, 4, false));
        for (int x = -3; x <= 3; x++) for (int z = -2; z <= 2; z++)
            h.assertTrue(cone.contains(new BlockPos(x, 0, z)) == inEllipse(x, z, 3, 2),
                "the base of a 3 by 2 cone " + (inEllipse(x, z, 3, 2) ? "misses " : "has ") + x + "," + z);
        h.assertTrue(cone.contains(new BlockPos(3, 0, 0)) && cone.contains(new BlockPos(0, 0, 2))
            && cone.contains(new BlockPos(3, 0, 1)) && cone.contains(new BlockPos(3, 0, -1))
            && !cone.contains(new BlockPos(3, 0, 2)) && !cone.contains(new BlockPos(0, 0, 3)),
            "the unequal radii are not kept, or the base has a one-block nub");
        var base = new HashSet<>(WorldEditShapeOps.cylinderCells(3, 2, 1, 0));
        h.assertTrue(cone.stream().filter(c -> c.getY() == 0).collect(java.util.stream.Collectors.toSet()).equals(base),
            "the base of a 3 by 2 cone is not the base of a 3 by 2 cylinder");
        for (var cell : cone) {
            h.assertTrue(cell.getY() >= 0 && cell.getY() < 4, "a cone cell sits outside its height: " + cell);
            if (cell.getY() > 0) h.assertTrue(cone.contains(cell.below()), "cone cell " + cell + " overhangs the layer below");
        }
        var top = cone.stream().filter(c -> c.getY() == 3).toList();
        h.assertTrue(top.equals(List.of(new BlockPos(0, 3, 0))), "the cone does not end in a one-block tip: " + top);

        // Small radii and heights still make sensible cones.
        h.assertTrue(WorldEditShapeOps.coneCells(1, 1, 1, false).size() == 9, "a radius-one, one-high cone is not a three-by-three square");
        var spire = new HashSet<>(WorldEditShapeOps.coneCells(1, 1, 3, false));
        h.assertTrue(spire.size() == 11 && spire.contains(new BlockPos(0, 2, 0)) && spire.contains(new BlockPos(0, 1, 0)),
            "a radius-one, three-high cone is not a three-by-three base with a two-block spire: " + spire);
        // Hollow, the spire keeps its base ring, shaft and tip, and leaves its base open in the middle.
        var hollowSpire = new HashSet<>(spire);
        hollowSpire.remove(BlockPos.ZERO);
        h.assertTrue(new HashSet<>(WorldEditShapeOps.coneCells(1, 1, 3, true)).equals(hollowSpire),
            "a hollow spire is not its base ring, shaft and tip: " + WorldEditShapeOps.coneCells(1, 1, 3, true));
        h.assertTrue(new HashSet<>(WorldEditShapeOps.coneCells(2, 2, 1, true)).equals(new HashSet<>(WorldEditShapeOps.coneCells(2, 2, 1, false))),
            "a one-high hollow cone is not the full disc");
        h.assertTrue(WorldEditShapeOps.coneCells(0, 2, 3, false).isEmpty() && WorldEditShapeOps.coneCells(2, 2, 0, true).isEmpty(),
            "a cone without size placed blocks");
        h.succeed();
    }

    /**
     * #397: round shapes measure radius plus half a block, as upstream WorldEdit and our brushes do. So every circle and
     * ellipse has flat sides at least three blocks long at its axes instead of a one-block nub, and a cone is a stack of
     * cylinder layers whose whole radii shrink evenly to a one-block tip.
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void roundShapesHaveNoOneBlockNubs(GameTestHelper h) {
        for (int r = 1; r <= 8; r++) {
            var cylinder = new HashSet<>(WorldEditShapeOps.cylinderCells(r, r, 1, 0));
            var sphere = new HashSet<>(WorldEditShapeOps.sphereCells(r, 0));
            for (var shape : List.of(cylinder, sphere)) {
                String name = (shape == cylinder ? "cylinder" : "sphere") + " of radius " + r;
                h.assertTrue(shape.contains(new BlockPos(r, 0, 0)) && !shape.contains(new BlockPos(r + 1, 0, 0)),
                    "the " + name + " does not reach exactly its radius");
                h.assertTrue(shape.contains(new BlockPos(r, 0, 1)) && shape.contains(new BlockPos(r, 0, -1))
                    && shape.contains(new BlockPos(1, 0, r)) && shape.contains(new BlockPos(-1, 0, r)),
                    "the " + name + " has a one-block nub at an axis");
            }
            h.assertTrue(sphere.contains(new BlockPos(0, r, 1)) && sphere.contains(new BlockPos(1, r, 0)),
                "the sphere of radius " + r + " has a one-block nub at its pole");
        }
        // Upstream's cylinder sizes: radius 2 is 21 blocks a layer, 3 is 37, 5 is 97.
        h.assertTrue(WorldEditShapeOps.cylinderCells(2, 2, 1, 0).size() == 21 && WorldEditShapeOps.cylinderCells(3, 3, 1, 0).size() == 37
            && WorldEditShapeOps.cylinderCells(5, 5, 1, 0).size() == 97, "a cylinder layer is not upstream's size");
        var ellipsoid = new HashSet<>(WorldEditShapeOps.ellipsoidCells(5, 3, 4, 0));
        h.assertTrue(ellipsoid.contains(new BlockPos(5, 0, 1)) && ellipsoid.contains(new BlockPos(1, 3, 0))
            && ellipsoid.contains(new BlockPos(0, 1, 4)), "the ellipsoid has a one-block nub at an axis");

        int[][] cones = {{5, 5, 5}, {5, 3, 4}, {6, 6, 7}, {8, 4, 3}, {4, 4, 9}};
        for (var size : cones) {
            int rx = size[0], rz = size[1], height = size[2];
            var cone = new HashSet<>(WorldEditShapeOps.coneCells(rx, rz, height, 0));
            int lastX = Integer.MAX_VALUE, lastZ = Integer.MAX_VALUE;
            for (int y = 0; y < height; y++) {
                int layerX = -1, layerZ = -1;
                for (var cell : cone) if (cell.getY() == y) {
                    layerX = Math.max(layerX, cell.getX());
                    layerZ = Math.max(layerZ, cell.getZ());
                }
                var layer = new HashSet<BlockPos>();
                for (var cell : cone) if (cell.getY() == y) layer.add(new BlockPos(cell.getX(), 0, cell.getZ()));
                var slice = new HashSet<BlockPos>();
                for (int x = -layerX; x <= layerX; x++) for (int z = -layerZ; z <= layerZ; z++)
                    if (inEllipse(x, z, layerX, layerZ)) slice.add(new BlockPos(x, 0, z));
                h.assertTrue(layer.equals(slice),
                    "layer " + y + " of the " + rx + " by " + rz + " by " + height + " cone is not a cylinder slice");
                h.assertTrue(layerX <= lastX && layerZ <= lastZ, "the " + rx + " by " + rz + " by " + height + " cone widens at layer " + y);
                lastX = layerX;
                lastZ = layerZ;
            }
            h.assertTrue(lastX == 0 && lastZ == 0, "the " + rx + " by " + rz + " by " + height + " cone does not end in a one-block tip");
        }
        // Whole radii fall evenly: one block a layer when the height is the radius plus one.
        for (int y = 0; y < 7; y++) h.assertTrue(WorldEditShapeOps.coneLayerRadius(6, y, 7) == 6 - y, "a 6-wide, 7-high cone does not taper one block a layer");
        h.succeed();
    }

    /** #397: a hollow cone is one closed roof surface, open only at its base, whatever its slope. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aHollowConeIsAClosedRoofOpenBelow(GameTestHelper h) {
        int[][] sizes = {{3, 2, 4}, {6, 6, 2}, {2, 3, 7}, {5, 5, 5}};
        for (var size : sizes) {
            int rx = size[0], rz = size[1], height = size[2];
            var solid = new HashSet<>(WorldEditShapeOps.coneCells(rx, rz, height, false));
            var shell = new HashSet<>(WorldEditShapeOps.coneCells(rx, rz, height, true));
            String name = rx + " by " + rz + " by " + height + " cone";
            h.assertTrue(solid.containsAll(shell), "the hollow " + name + " places blocks outside the solid one");
            // Seen from above, every column of the base is roofed.
            for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
                if (!solid.contains(new BlockPos(x, 0, z))) continue;
                int topY = -1;
                for (int y = 0; y < height; y++) if (solid.contains(new BlockPos(x, y, z))) topY = y;
                h.assertTrue(shell.contains(new BlockPos(x, topY, z)), "the hollow " + name + " leaves column " + x + "," + z + " open");
            }
            // Air from outside, at or above the base, never reaches the inside.
            var seen = new HashSet<BlockPos>();
            var queue = new ArrayDeque<BlockPos>();
            var corner = new BlockPos(-rx - 1, 0, -rz - 1);
            queue.add(corner);
            seen.add(corner);
            while (!queue.isEmpty()) {
                var at = queue.poll();
                h.assertTrue(shell.contains(at) || !solid.contains(at), "outside air reaches " + at + " inside the hollow " + name);
                for (var d : Direction.values()) {
                    var next = at.relative(d);
                    if (Math.abs(next.getX()) > rx + 1 || Math.abs(next.getZ()) > rz + 1 || next.getY() < 0 || next.getY() > height) continue;
                    if (shell.contains(next) || !seen.add(next)) continue;
                    queue.add(next);
                }
            }
            if (height > 1 && rx > 1 && rz > 1)
                h.assertTrue(!shell.contains(BlockPos.ZERO), "the hollow " + name + " closed its base");
        }
        h.succeed();
    }

    /** #397: the cone command builds exactly the shared geometry at the origin, solid or hollow, and undo removes it. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void theConeCommandBuildsTheGeometryAndUndoes(GameTestHelper h) throws Exception {
        var p = editor(h, "ConeMaker");
        var from = new BlockPos(0, 1, 1);
        var to = new BlockPos(7, 5, 6);
        clear(h, from, to);
        var base = new BlockPos(4, 1, 3);
        h.assertTrue(run(p, "worldedit shape cone stone 3 2 4 --at " + xyz(h.absolutePos(base))) == 1, "the cone command failed");
        h.assertTrue(solid(h, base, from, to).equals(new HashSet<>(WorldEditShapeOps.coneCells(3, 2, 4, false))),
            "the solid cone differs from its geometry");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the solid cone");

        h.assertTrue(run(p, "worldedit shape cone stone 3 2 4 --at " + xyz(h.absolutePos(base)) + " --hollow") == 1,
            "the hollow cone command failed");
        h.assertTrue(solid(h, base, from, to).equals(new HashSet<>(WorldEditShapeOps.coneCells(3, 2, 4, true))),
            "the hollow cone differs from its geometry");
        h.assertTrue(h.getBlockState(base).isAir() && h.getBlockState(base.above()).isAir(), "the hollow cone is not open inside");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the hollow cone");
        h.succeed();
    }

    /**
     * #397: the owner's tower. A hollow cylinder with a hollow cone one block wider on top: the roof meets the wall
     * without a gap, so air inside never reaches outside, and the inside stays open up under the tip.
     */
    @GameTest(template = "works_lot", timeoutTicks = 40)
    public static void aHollowConeRoofsAHollowTowerWithoutGaps(GameTestHelper h) throws Exception {
        var p = editor(h, "TowerBuilder");
        var center = new BlockPos(12, 1, 12);
        var low = new BlockPos(5, 1, 5);
        var high = new BlockPos(19, 12, 19);
        clear(h, low, high);
        for (int x = 5; x <= 19; x++) for (int z = 5; z <= 19; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);

        h.assertTrue(run(p, "worldedit shape cyl stone_bricks 4 4 6 --hollow --at " + xyz(h.absolutePos(center))) == 1, "the tower failed");
        h.assertTrue(run(p, "worldedit shape cone spruce_planks 5 5 5 --hollow --at " + xyz(h.absolutePos(center.above(6)))) == 1,
            "the roof failed");

        var inside = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(center);
        inside.add(center);
        while (!queue.isEmpty()) {
            var at = queue.poll();
            h.assertTrue(at.getX() > low.getX() && at.getX() < high.getX() && at.getZ() > low.getZ() && at.getZ() < high.getZ()
                && at.getY() < high.getY(), "air inside the tower leaks out at " + at.subtract(center));
            for (var d : Direction.values()) {
                var next = at.relative(d);
                if (next.getY() < 1 || next.getY() > high.getY() || !h.getBlockState(next).isAir() || !inside.add(next)) continue;
                queue.add(next);
            }
        }
        h.assertTrue(inside.contains(center.above(9)), "the roof is not open inside up under its tip");
        h.assertTrue(h.getBlockState(center.above(10)).is(Blocks.SPRUCE_PLANKS), "the roof has no tip");
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            if (!inEllipse(x, z, 4, 4)) continue;
            boolean roofed = false;
            for (int y = 6; y <= 10; y++) roofed |= h.getBlockState(center.offset(x, y, z)).is(Blocks.SPRUCE_PLANKS);
            h.assertTrue(roofed, "the roof leaves the tower open to the sky at " + x + "," + z);
        }

        h.assertTrue(run(p, "worldedit undo") == 1 && run(p, "worldedit undo") == 1, "undo failed");
        h.assertTrue(solid(h, center, low, high).isEmpty(), "undo left part of the tower");
        h.succeed();
    }

    /** #397: walls and both cylinder names still build as before. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void wallsAndBothCylinderNamesStillBuild(GameTestHelper h) throws Exception {
        var p = editor(h, "Mason");
        var from = new BlockPos(0, 1, 1);
        var to = new BlockPos(7, 5, 7);
        clear(h, from, to);
        var base = new BlockPos(4, 1, 4);
        var at = " --at " + xyz(h.absolutePos(base));
        Set<BlockPos> first = null;
        for (var name : List.of("cyl", "cylinder")) {
            h.assertTrue(run(p, "worldedit shape " + name + " stone 2 3 3" + at) == 1, name + " failed");
            var built = solid(h, base, from, to);
            for (int x = -2; x <= 2; x++) for (int z = -3; z <= 3; z++) for (int y = 0; y < 3; y++)
                h.assertTrue(built.contains(new BlockPos(x, y, z)) == inEllipse(x, z, 2, 3), name + " built the wrong cylinder at " + x + "," + y + "," + z);
            h.assertTrue(first == null || first.equals(built), "cyl and cylinder differ");
            first = built;
            h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the " + name);
            h.assertTrue(run(p, "worldedit shape " + name + " stone 2 3 3 --hollow" + at) == 1, name + " --hollow failed");
            h.assertTrue(h.getBlockState(base).isAir() && h.getBlockState(base.above(2)).isAir()
                && h.getBlockState(base.east(2)).is(Blocks.STONE), "the hollow " + name + " is not an open tube");
            h.assertTrue(run(p, "worldedit undo") == 1, "undo failed");
        }

        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        selection.clear();
        selection.getCuboid().setPos1(h.absolutePos(new BlockPos(1, 1, 2)));
        selection.getCuboid().setPos2(h.absolutePos(new BlockPos(5, 3, 6)));
        h.assertTrue(run(p, "worldedit walls stone") == 1, "walls failed");
        var walls = solid(h, new BlockPos(1, 1, 2), from, to);
        h.assertTrue(walls.size() == 48 && !walls.contains(new BlockPos(2, 1, 2)) && walls.contains(new BlockPos(0, 2, 2))
            && walls.contains(new BlockPos(4, 0, 4)), "walls built " + walls.size() + " blocks, not a 5 by 5 ring three high");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the walls");
        h.succeed();
    }

    /** #397: a solid pyramid tapers from its full rectangular base to a one-block tip, with exact small sizes. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aPyramidTapersFromItsFullBaseToATip(GameTestHelper h) {
        var rect = new HashSet<>(WorldEditShapeOps.pyramidCells(3, 2, 4, false));
        for (int x = -3; x <= 3; x++) for (int z = -2; z <= 2; z++)
            h.assertTrue(rect.contains(new BlockPos(x, 0, z)), "the base of a 3 by 2 pyramid misses " + x + "," + z);
        h.assertTrue(rect.contains(new BlockPos(3, 0, 0)) && rect.contains(new BlockPos(0, 0, 2))
            && !rect.contains(new BlockPos(4, 0, 0)) && !rect.contains(new BlockPos(0, 0, 3)), "the unequal radii are not kept");
        h.assertTrue(rect.size() == 54, "expected 54 blocks in a 3 by 2 by 4 pyramid, got " + rect.size());
        for (var cell : rect) {
            h.assertTrue(cell.getY() >= 0 && cell.getY() < 4, "a pyramid cell sits outside its height: " + cell);
            if (cell.getY() > 0) h.assertTrue(rect.contains(cell.below()), "pyramid cell " + cell + " overhangs the layer below");
        }
        var top = rect.stream().filter(c -> c.getY() == 3).toList();
        h.assertTrue(top.equals(List.of(new BlockPos(0, 3, 0))), "the pyramid does not end in a one-block tip: " + top);

        var square = new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, false));
        var squareHollow = new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, true));
        h.assertTrue(square.size() == 165, "expected 165 blocks in a radius-4 45-degree pyramid, got " + square.size());
        h.assertTrue(squareHollow.size() == 81 && !squareHollow.contains(BlockPos.ZERO)
            && !squareHollow.contains(new BlockPos(0, 3, 0)) && squareHollow.contains(new BlockPos(0, 4, 0)),
            "hollow radius-4 45-degree pyramid geometry mismatch: size=" + squareHollow.size());

        // Small radii, heights and degenerate bounds.
        h.assertTrue(WorldEditShapeOps.pyramidCells(1, 1, 1, false).size() == 9
            && WorldEditShapeOps.pyramidCells(1, 1, 1, true).size() == 9, "a 1 by 1 by 1 pyramid must stay a 3 by 3 square");
        var small2Solid = new HashSet<>(WorldEditShapeOps.pyramidCells(1, 1, 2, false));
        var small2Hollow = new HashSet<>(WorldEditShapeOps.pyramidCells(1, 1, 2, true));
        h.assertTrue(small2Solid.size() == 10 && small2Hollow.size() == 9 && !small2Hollow.contains(BlockPos.ZERO),
            "a 1 by 1 by 2 pyramid mismatch: solid=" + small2Solid.size() + " hollow=" + small2Hollow.size());
        var small3Solid = new HashSet<>(WorldEditShapeOps.pyramidCells(1, 1, 3, false));
        var small3Hollow = new HashSet<>(WorldEditShapeOps.pyramidCells(1, 1, 3, true));
        h.assertTrue(small3Solid.size() == 11 && small3Hollow.size() == 10 && !small3Hollow.contains(BlockPos.ZERO),
            "a 1 by 1 by 3 pyramid mismatch: solid=" + small3Solid.size() + " hollow=" + small3Hollow.size());
        h.assertTrue(WorldEditShapeOps.pyramidCells(2, 2, 1, false).size() == 25
            && WorldEditShapeOps.pyramidCells(2, 2, 1, true).size() == 25, "a one-high radius-2 pyramid must stay the full 5 by 5 base");
        h.assertTrue(WorldEditShapeOps.pyramidCells(0, 2, 3, false).isEmpty()
            && WorldEditShapeOps.pyramidCells(2, -1, 3, false).isEmpty()
            && WorldEditShapeOps.pyramidCells(2, 2, 0, true).isEmpty(), "a pyramid without positive size placed blocks");
        h.succeed();
    }

    /** #397: a hollow pyramid is one closed roof surface, open only at its base, across steep, 45-degree and shallow slopes. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aHollowPyramidIsAClosedRoofOpenBelow(GameTestHelper h) {
        int[][] sizes = {{4, 4, 5}, {3, 2, 4}, {6, 6, 2}, {2, 3, 7}, {5, 5, 5}};
        for (var size : sizes) {
            int rx = size[0], rz = size[1], height = size[2];
            var solid = new HashSet<>(WorldEditShapeOps.pyramidCells(rx, rz, height, false));
            var shell = new HashSet<>(WorldEditShapeOps.pyramidCells(rx, rz, height, true));
            String name = rx + " by " + rz + " by " + height + " pyramid";
            h.assertTrue(solid.containsAll(shell), "the hollow " + name + " places blocks outside the solid one");
            for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
                int topY = -1;
                for (int y = 0; y < height; y++) if (solid.contains(new BlockPos(x, y, z))) topY = y;
                h.assertTrue(shell.contains(new BlockPos(x, topY, z)), "the hollow " + name + " leaves column " + x + "," + z + " open");
            }
            var seen = new HashSet<BlockPos>();
            var queue = new ArrayDeque<BlockPos>();
            var corner = new BlockPos(-rx - 1, 0, -rz - 1);
            queue.add(corner);
            seen.add(corner);
            while (!queue.isEmpty()) {
                var at = queue.poll();
                h.assertTrue(shell.contains(at) || !solid.contains(at), "outside air reaches " + at + " inside the hollow " + name);
                for (var d : Direction.values()) {
                    var next = at.relative(d);
                    if (Math.abs(next.getX()) > rx + 1 || Math.abs(next.getZ()) > rz + 1 || next.getY() < 0 || next.getY() > height) continue;
                    if (shell.contains(next) || !seen.add(next)) continue;
                    queue.add(next);
                }
            }
            if (height > 1)
                h.assertTrue(!shell.contains(BlockPos.ZERO), "the hollow " + name + " closed its base");
        }
        h.succeed();
    }

    /** #397: /we shape pyramid supports the 45-degree shorthand, rectangular form, weighted patterns, ctx origin, flag order and undo. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void thePyramidCommandBuildsShorthandRectangularPatternsAndUndoes(GameTestHelper h) throws Exception {
        var p = editor(h, "PyramidMaker");
        var from = new BlockPos(0, 1, 0);
        var to = new BlockPos(7, 5, 7);
        clear(h, from, to);
        var base = new BlockPos(3, 1, 3);
        var at = xyz(h.absolutePos(base));

        h.assertTrue(run(p, "we shape pyramid sandstone 3 --at " + at) == 1, "the square shorthand pyramid failed");
        h.assertTrue(solid(h, base, from, to).equals(new HashSet<>(WorldEditShapeOps.pyramidCells(3, 3, 4, false))),
            "the shorthand pyramid differs from pyramidCells(3, 3, 4, false)");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the shorthand pyramid");

        h.assertTrue(run(p, "worldedit shape pyramid stone 3 2 4 --at " + at + " --hollow") == 1,
            "the hollow rectangular pyramid (--at then --hollow) failed");
        var expectedHollow = new HashSet<>(WorldEditShapeOps.pyramidCells(3, 2, 4, true));
        h.assertTrue(solid(h, base, from, to).equals(expectedHollow), "the hollow pyramid (--at then --hollow) differs from its geometry");
        h.assertTrue(h.getBlockState(base).isAir() && h.getBlockState(base.above()).isAir(), "the hollow pyramid is not open inside");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the hollow pyramid");

        h.assertTrue(run(p, "worldedit shape pyramid stone 3 2 4 --hollow --at " + at) == 1,
            "the hollow rectangular pyramid (--hollow then --at) failed");
        h.assertTrue(solid(h, base, from, to).equals(expectedHollow), "the hollow pyramid (--hollow then --at) differs from its geometry");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the second hollow pyramid");

        h.assertTrue(run(p, "we shape pyramid 50%sandstone,50%cut_sandstone 2 2 3 --at " + at) == 1,
            "the weighted-pattern pyramid failed");
        var builtPattern = solid(h, base, from, to);
        h.assertTrue(builtPattern.equals(new HashSet<>(WorldEditShapeOps.pyramidCells(2, 2, 3, false))),
            "the weighted-pattern pyramid differs from its geometry");
        for (var offset : builtPattern) {
            var block = h.getBlockState(base.offset(offset)).getBlock();
            h.assertTrue(block == Blocks.SANDSTONE || block == Blocks.CUT_SANDSTONE,
                "unexpected block in weighted pyramid at " + offset + ": " + block);
        }
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the weighted pyramid");

        h.assertTrue(run(p, "we ctx origin set " + at) == 1, "setting ctx origin failed");
        try {
            h.assertTrue(run(p, "we shape pyramid sandstone 2 --hollow") == 1, "pyramid using ctx origin failed");
            h.assertTrue(solid(h, base, from, to).equals(new HashSet<>(WorldEditShapeOps.pyramidCells(2, 2, 3, true))),
                "the ctx-origin pyramid differs from pyramidCells(2, 2, 3, true)");
            h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left the ctx-origin pyramid");
        } finally {
            run(p, "we ctx origin clear");
        }
        h.succeed();
    }

    /** #397: a hollow pyramid one block wider than a square tower seals it with no gaps and keeps the inside open. */
    @GameTest(template = "works_lot", timeoutTicks = 40)
    public static void aHollowPyramidRoofsAHollowSquareTowerWithoutGaps(GameTestHelper h) throws Exception {
        var p = editor(h, "SquareTowerBuilder");
        var center = new BlockPos(12, 1, 12);
        var low = new BlockPos(5, 1, 5);
        var high = new BlockPos(19, 12, 19);
        clear(h, low, high);
        for (int x = 5; x <= 19; x++) for (int z = 5; z <= 19; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);

        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        selection.clear();
        selection.getCuboid().setPos1(h.absolutePos(center.offset(-4, 0, -4)));
        selection.getCuboid().setPos2(h.absolutePos(center.offset(4, 5, 4)));
        h.assertTrue(run(p, "we walls stone_bricks") == 1, "the square tower walls failed");
        h.assertTrue(run(p, "we shape pyramid spruce_planks 5 5 5 --hollow --at " + xyz(h.absolutePos(center.above(6)))) == 1,
            "the pyramid roof failed");

        var inside = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(center);
        inside.add(center);
        while (!queue.isEmpty()) {
            var at = queue.poll();
            h.assertTrue(at.getX() > low.getX() && at.getX() < high.getX() && at.getZ() > low.getZ() && at.getZ() < high.getZ()
                && at.getY() < high.getY(), "air inside the square tower leaks out at " + at.subtract(center));
            for (var d : Direction.values()) {
                var next = at.relative(d);
                if (next.getY() < 1 || next.getY() > high.getY() || !h.getBlockState(next).isAir() || !inside.add(next)) continue;
                queue.add(next);
            }
        }
        h.assertTrue(inside.contains(center.above(9)), "the pyramid roof is not open inside up under its tip");
        h.assertTrue(h.getBlockState(center.above(10)).is(Blocks.SPRUCE_PLANKS), "the pyramid roof has no tip");
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) {
            boolean roofed = false;
            for (int y = 6; y <= 10; y++) roofed |= h.getBlockState(center.offset(x, y, z)).is(Blocks.SPRUCE_PLANKS);
            h.assertTrue(roofed, "the pyramid roof leaves the square tower open to the sky at " + x + "," + z);
        }

        h.assertTrue(run(p, "worldedit undo") == 1 && run(p, "worldedit undo") == 1, "undo failed");
        h.assertTrue(solid(h, center, low, high).isEmpty(), "undo left part of the square tower");
        h.succeed();
    }

    /** #397: pyramid commands enforce worldEdit.maxBlocks (including overflow bounds) and require a WorldEdit Wand. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void pyramidRespectsLimitsAndWandAccess(GameTestHelper h) throws Exception {
        var p = editor(h, "LimitChecker");
        var from = new BlockPos(0, 1, 0);
        var to = new BlockPos(7, 5, 7);
        clear(h, from, to);
        var base = new BlockPos(3, 1, 3);
        var at = xyz(h.absolutePos(base));

        h.assertTrue(run(p, "we shape pyramid stone 500 --at " + at) == 0, "oversized shorthand pyramid was allowed");
        h.assertTrue(run(p, "we shape pyramid stone 500 500 500 --at " + at) == 0, "oversized rectangular pyramid was allowed");
        h.assertTrue(run(p, "we shape pyramid stone 2147483647 --at " + at) == 0, "overflowing pyramid radius was allowed");
        h.assertTrue(solid(h, base, from, to).isEmpty(), "a rejected oversized pyramid placed blocks");

        var noWand = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoWandPlayer"));
        var stand = h.absolutePos(new BlockPos(0, 1, 0));
        noWand.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        for (var cmd : List.of("worldedit shape pyramid stone 2 --at " + at, "we shape pyramid stone 2 --at " + at)) {
            boolean rejected = false;
            try {
                run(noWand, cmd);
            } catch (CommandSyntaxException expected) {
                rejected = true;
            }
            h.assertTrue(rejected, "player without a WorldEdit Wand was allowed to run /" + cmd);
        }
        h.assertTrue(solid(h, base, from, to).isEmpty(), "unauthorized pyramid command placed blocks");
        h.succeed();
    }

    /** #397: shell thickness scales monotonically across sphere, ellipsoid, cylinder, cone and pyramid, and caps at solid. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void configurableShellThicknessScalesMonotonicallyAcrossAllHollowShapes(GameTestHelper h) {
        // Sphere
        var sSolid = new HashSet<>(WorldEditShapeOps.sphereCells(5, 0));
        var s1 = new HashSet<>(WorldEditShapeOps.sphereCells(5, 1));
        var s2 = new HashSet<>(WorldEditShapeOps.sphereCells(5, 2));
        var s5 = new HashSet<>(WorldEditShapeOps.sphereCells(5, 5));
        h.assertTrue(s1.equals(new HashSet<>(WorldEditShapeOps.sphereCells(5, 1)))
            && s2.containsAll(s1) && sSolid.containsAll(s2) && s1.size() < s2.size() && s2.size() < sSolid.size(),
            "sphere shell thickness did not grow monotonically");
        h.assertTrue(s5.equals(sSolid) && !s1.contains(BlockPos.ZERO) && !s2.contains(BlockPos.ZERO)
            && s5.contains(BlockPos.ZERO), "sphere center/cap mismatch for thickness 1/2/5");

        // Ellipsoid
        var eSolid = new HashSet<>(WorldEditShapeOps.ellipsoidCells(5, 4, 3, 0));
        var e1 = new HashSet<>(WorldEditShapeOps.ellipsoidCells(5, 4, 3, 1));
        var e2 = new HashSet<>(WorldEditShapeOps.ellipsoidCells(5, 4, 3, 2));
        var e3 = new HashSet<>(WorldEditShapeOps.ellipsoidCells(5, 4, 3, 3));
        h.assertTrue(e2.containsAll(e1) && eSolid.containsAll(e2) && e1.size() < e2.size() && e2.size() < eSolid.size()
            && e3.equals(eSolid), "ellipsoid shell thickness mismatch");

        // Cylinder
        var cSolid = new HashSet<>(WorldEditShapeOps.cylinderCells(5, 4, 3, 0));
        var c1 = new HashSet<>(WorldEditShapeOps.cylinderCells(5, 4, 3, 1));
        var c2 = new HashSet<>(WorldEditShapeOps.cylinderCells(5, 4, 3, 2));
        var c4 = new HashSet<>(WorldEditShapeOps.cylinderCells(5, 4, 3, 4));
        h.assertTrue(c2.containsAll(c1) && cSolid.containsAll(c2) && c1.size() < c2.size() && c2.size() < cSolid.size()
            && c4.equals(cSolid), "cylinder shell thickness mismatch");
        h.assertTrue(!c1.contains(BlockPos.ZERO) && !c1.contains(new BlockPos(0, 2, 0))
            && !c2.contains(BlockPos.ZERO) && !c2.contains(new BlockPos(0, 2, 0)),
            "hollow cylinder must stay open at both ends");

        // Cone
        var kSolid = new HashSet<>(WorldEditShapeOps.coneCells(5, 4, 6, 0));
        var k1 = new HashSet<>(WorldEditShapeOps.coneCells(5, 4, 6, 1));
        var k2 = new HashSet<>(WorldEditShapeOps.coneCells(5, 4, 6, 2));
        var k6 = new HashSet<>(WorldEditShapeOps.coneCells(5, 4, 6, 6));
        h.assertTrue(k1.equals(new HashSet<>(WorldEditShapeOps.coneCells(5, 4, 6, true))),
            "cone thickness 1 diverged from coneCells(..., true)");
        h.assertTrue(k2.containsAll(k1) && kSolid.containsAll(k2) && k1.size() < k2.size() && k2.size() < kSolid.size()
            && k6.equals(kSolid) && !k1.contains(BlockPos.ZERO) && !k2.contains(BlockPos.ZERO),
            "cone shell thickness mismatch");

        // Pyramid
        var pSolid = new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, 0));
        var p1 = new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, 1));
        var p2 = new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, 2));
        var p3 = new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, 3));
        var p4 = new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, 4));
        var p5 = new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, 5));
        h.assertTrue(p1.size() == 81 && p2.size() == 130 && p3.size() == 155 && p4.size() == 164
            && p5.size() == 165 && p5.equals(pSolid),
            "pyramid thickness counts mismatch: " + p1.size() + "," + p2.size() + "," + p3.size() + "," + p4.size() + "," + p5.size());
        h.assertTrue(p2.containsAll(p1) && p3.containsAll(p2) && p4.containsAll(p3) && pSolid.containsAll(p4),
            "pyramid shell thickness did not nest monotonically");
        h.succeed();
    }

    /** #397: thick hollow cones and pyramids enforce at least {@code thickness} solid layers to outside air and leave bases open. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void thickHollowConesAndPyramidsKeepMinimumWallDepthAndOpenBase(GameTestHelper h) {
        int thickness = 2;
        int[][] coneSizes = {{5, 5, 6}, {6, 4, 5}};
        for (var s : coneSizes) {
            verifyRoofDepth(h, "cone " + s[0] + "x" + s[1] + "x" + s[2], s[0], s[1], s[2], thickness,
                new HashSet<>(WorldEditShapeOps.coneCells(s[0], s[1], s[2], 0)),
                new HashSet<>(WorldEditShapeOps.coneCells(s[0], s[1], s[2], 1)),
                new HashSet<>(WorldEditShapeOps.coneCells(s[0], s[1], s[2], thickness)));
        }
        int[][] pyramidSizes = {{4, 4, 5}, {5, 3, 5}, {6, 6, 3}};
        for (var s : pyramidSizes) {
            verifyRoofDepth(h, "pyramid " + s[0] + "x" + s[1] + "x" + s[2], s[0], s[1], s[2], thickness,
                new HashSet<>(WorldEditShapeOps.pyramidCells(s[0], s[1], s[2], 0)),
                new HashSet<>(WorldEditShapeOps.pyramidCells(s[0], s[1], s[2], 1)),
                new HashSet<>(WorldEditShapeOps.pyramidCells(s[0], s[1], s[2], thickness)));
        }
        h.succeed();
    }

    private static void verifyRoofDepth(
            GameTestHelper h, String label, int rx, int rz, int height, int thickness,
            Set<BlockPos> solid, Set<BlockPos> shell1, Set<BlockPos> shellT) {
        h.assertTrue(shellT.containsAll(shell1) && solid.containsAll(shellT), label + " shell nesting invalid");
        h.assertTrue(!shellT.contains(BlockPos.ZERO), label + " closed its base center");
        for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++) {
            if (!solid.contains(new BlockPos(x, 0, z))) continue;
            int topY = -1;
            for (int y = 0; y < height; y++) if (solid.contains(new BlockPos(x, y, z))) topY = y;
            h.assertTrue(shellT.contains(new BlockPos(x, topY, z)), label + " left column " + x + "," + z + " unroofed");
        }
        // Exact BFS inward from outside air via (+-X, +-Z, -Y), matching roofShellCells' (+-X, +-Z, +Y) exterior distance.
        var dist = new HashMap<BlockPos, Integer>();
        var queue = new ArrayDeque<BlockPos>();
        Direction[] toOutside = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH, Direction.UP};
        Direction[] toInside = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH, Direction.DOWN};
        for (var cell : solid) {
            for (var d : toOutside) {
                if (!solid.contains(cell.relative(d))) {
                    dist.put(cell, 1);
                    queue.add(cell);
                    break;
                }
            }
        }
        while (!queue.isEmpty()) {
            var at = queue.poll();
            int nextDist = dist.get(at) + 1;
            for (var d : toInside) {
                var next = at.relative(d);
                if (solid.contains(next) && dist.putIfAbsent(next, nextDist) == null) queue.add(next);
            }
        }
        for (var cell : solid) {
            int depth = dist.get(cell);
            boolean expected = depth <= thickness;
            h.assertTrue(shellT.contains(cell) == expected,
                label + " cell " + cell + " depth=" + depth + " mismatch for thickness=" + thickness);
        }
    }

    /** #397: all five shape commands accept {@code --hollow <thickness>} in either flag order, reject 0, and undo cleanly. */
    @GameTest(template = "works_lot", timeoutTicks = 40)
    public static void shapeCommandsAcceptHollowThicknessInEitherFlagOrderAndUndo(GameTestHelper h) throws Exception {
        var p = editor(h, "ShellThicknessMaker");
        var low = new BlockPos(5, 1, 5);
        var high = new BlockPos(19, 12, 19);
        clear(h, low, high);
        var center = new BlockPos(12, 6, 12);
        var centerAbs = xyz(h.absolutePos(center));
        var base = new BlockPos(12, 1, 12);
        var baseAbs = xyz(h.absolutePos(base));

        // Sphere (both flag orders)
        var sphereExpected = new HashSet<>(WorldEditShapeOps.sphereCells(4, 2));
        for (var cmd : List.of("we shape sphere stone 4 --hollow 2 --at " + centerAbs,
                               "we shape sphere stone 4 --at " + centerAbs + " --hollow 2")) {
            h.assertTrue(run(p, cmd) == 1 && solid(h, center, low, high).equals(sphereExpected), cmd + " mismatch");
            h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, center, low, high).isEmpty(), "undo left sphere");
        }

        // Ellipsoid
        h.assertTrue(run(p, "we shape ellipsoid stone 4 3 3 --hollow 2 --at " + centerAbs) == 1
            && solid(h, center, low, high).equals(new HashSet<>(WorldEditShapeOps.ellipsoidCells(4, 3, 3, 2))),
            "ellipsoid --hollow 2 mismatch");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, center, low, high).isEmpty(), "undo left ellipsoid");

        // Cylinder (cyl and cylinder, both flag orders)
        var cylExpected = new HashSet<>(WorldEditShapeOps.cylinderCells(4, 4, 3, 2));
        for (var cmd : List.of("we shape cyl stone 4 4 3 --hollow 2 --at " + baseAbs,
                               "we shape cylinder stone 4 4 3 --at " + baseAbs + " --hollow 2")) {
            h.assertTrue(run(p, cmd) == 1 && solid(h, base, low, high).equals(cylExpected), cmd + " mismatch");
            h.assertTrue(h.getBlockState(base).isAir() && h.getBlockState(base.above(2)).isAir(), "thick cylinder not open at both ends");
            h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, low, high).isEmpty(), "undo left cylinder");
        }

        // Cone
        h.assertTrue(run(p, "we shape cone stone 4 4 5 --hollow 2 --at " + baseAbs) == 1
            && solid(h, base, low, high).equals(new HashSet<>(WorldEditShapeOps.coneCells(4, 4, 5, 2))),
            "cone --hollow 2 mismatch");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, low, high).isEmpty(), "undo left cone");

        // Pyramid (shorthand and rectangular)
        h.assertTrue(run(p, "we shape pyramid sandstone 4 --hollow 2 --at " + baseAbs) == 1
            && solid(h, base, low, high).equals(new HashSet<>(WorldEditShapeOps.pyramidCells(4, 4, 5, 2))),
            "pyramid shorthand --hollow 2 mismatch");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, low, high).isEmpty(), "undo left shorthand pyramid");

        h.assertTrue(run(p, "we shape pyramid stone 4 3 5 --at " + baseAbs + " --hollow 2") == 1
            && solid(h, base, low, high).equals(new HashSet<>(WorldEditShapeOps.pyramidCells(4, 3, 5, 2))),
            "rectangular pyramid --hollow 2 mismatch");
        h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, low, high).isEmpty(), "undo left rectangular pyramid");

        // Thickness 0 is rejected.
        boolean rejected = false;
        try {
            run(p, "we shape sphere stone 4 --hollow 0 --at " + centerAbs);
        } catch (CommandSyntaxException expected) {
            rejected = true;
        }
        h.assertTrue(rejected && solid(h, center, low, high).isEmpty(), "--hollow 0 was not rejected");
        h.succeed();
    }

    /** #397: a two-block-thick cylinder tower and cone roof seal tightly and stay open inside. */
    @GameTest(template = "works_lot", timeoutTicks = 40)
    public static void thickHollowTowerAndConeRoofSealWithTwoBlockWalls(GameTestHelper h) throws Exception {
        var p = editor(h, "ThickTowerBuilder");
        var center = new BlockPos(12, 1, 12);
        var low = new BlockPos(5, 1, 5);
        var high = new BlockPos(19, 12, 19);
        clear(h, low, high);
        for (int x = 5; x <= 19; x++) for (int z = 5; z <= 19; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);

        h.assertTrue(run(p, "we shape cyl stone_bricks 5 5 5 --hollow 2 --at " + xyz(h.absolutePos(center))) == 1,
            "the thick tower failed");
        h.assertTrue(run(p, "we shape cone spruce_planks 6 6 6 --hollow 2 --at " + xyz(h.absolutePos(center.above(5)))) == 1,
            "the thick cone roof failed");
        h.assertTrue(h.getBlockState(center.east(5)).is(Blocks.STONE_BRICKS)
            && h.getBlockState(center.east(4)).is(Blocks.STONE_BRICKS)
            && h.getBlockState(center.east(2)).isAir(),
            "tower wall was not at least two blocks thick with open interior");

        var inside = new HashSet<BlockPos>();
        var queue = new ArrayDeque<BlockPos>();
        queue.add(center);
        inside.add(center);
        while (!queue.isEmpty()) {
            var at = queue.poll();
            h.assertTrue(at.getX() > low.getX() && at.getX() < high.getX() && at.getZ() > low.getZ() && at.getZ() < high.getZ()
                && at.getY() < high.getY(), "air inside the thick tower leaks out at " + at.subtract(center));
            for (var d : Direction.values()) {
                var next = at.relative(d);
                if (next.getY() < 1 || next.getY() > high.getY() || !h.getBlockState(next).isAir() || !inside.add(next)) continue;
                queue.add(next);
            }
        }
        h.assertTrue(inside.contains(center.above(7)), "the thick cone roof is not open inside below the cap");
        h.assertTrue(h.getBlockState(center.above(10)).is(Blocks.SPRUCE_PLANKS), "the thick cone roof has no tip");

        h.assertTrue(run(p, "worldedit undo") == 1 && run(p, "worldedit undo") == 1, "undo failed");
        h.assertTrue(solid(h, center, low, high).isEmpty(), "undo left part of the thick tower");
        h.succeed();
    }

    /** The cells of a solid within {@code steps} moves of a cell that isn't in it, moving only to heights 0 to height - 1. */
    private static Set<BlockPos> peel(Set<BlockPos> solid, int steps, int height) {
        var out = new HashSet<BlockPos>();
        for (var cell : solid) {
            search:
            for (int dy = -steps; dy <= steps; dy++) {
                int y = cell.getY() + dy, left = steps - Math.abs(dy);
                if (y < 0 || y >= height) continue;
                for (int dx = -left; dx <= left; dx++) for (int dz = -(left - Math.abs(dx)); dz <= left - Math.abs(dx); dz++)
                    if (!solid.contains(cell.offset(dx, dy, dz))) { out.add(cell); break search; }
            }
        }
        return out;
    }

    /** Whether air at {@code from} reaches a cell {@code limit} or more away from the origin without crossing {@code wall}. */
    private static boolean leaks(Set<BlockPos> wall, BlockPos from, int minY, int maxY, int limit) {
        var seen = new HashSet<BlockPos>(Set.of(from));
        var queue = new ArrayDeque<BlockPos>(seen);
        while (!queue.isEmpty()) {
            var at = queue.poll();
            if (Math.abs(at.getX()) >= limit || Math.abs(at.getZ()) >= limit) return true;
            for (var d : Direction.values()) {
                var next = at.relative(d);
                if (next.getY() >= minY && next.getY() <= maxY && !wall.contains(next) && seen.add(next)) queue.add(next);
            }
        }
        return false;
    }

    /** #397: a frustum is a stack of cylinder layers between its two radii, either way up; hollow is a wall open at both ends. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aFrustumTapersBetweenItsRadiiAndItsWallIsOpenAtBothEnds(GameTestHelper h) {
        int[][] sizes = {{6, 3, 7}, {3, 6, 7}, {8, 2, 3}, {2, 8, 3}, {5, 5, 4}, {4, 0, 5}, {1, 4, 2}, {3, 1, 1}};
        for (var size : sizes) {
            int radius = size[0], top = size[1], height = size[2], reach = Math.max(radius, top);
            var name = radius + " to " + top + " by " + height + " frustum";
            var listed = WorldEditShapeOps.frustumCells(radius, top, height, 0);
            var solid = new HashSet<>(listed);
            h.assertTrue(solid.size() == listed.size(), "the " + name + " lists a cell twice");
            int last = -1;
            for (int y = 0; y < height; y++) {
                int layer = WorldEditShapeOps.frustumLayerRadius(radius, top, y, height);
                h.assertTrue(last < 0 || (top >= radius ? layer >= last : layer <= last), "the " + name + " doesn't taper evenly at layer " + y);
                last = layer;
                for (int x = -reach - 1; x <= reach + 1; x++) for (int z = -reach - 1; z <= reach + 1; z++)
                    h.assertTrue(solid.contains(new BlockPos(x, y, z)) == inEllipse(x, z, layer, layer),
                        "layer " + y + " of the " + name + " is not a cylinder layer of radius " + layer + " at " + x + "," + z);
            }
            h.assertTrue(WorldEditShapeOps.frustumLayerRadius(radius, top, 0, height) == Math.max(radius, height == 1 ? reach : 0),
                "the " + name + " has the wrong base");
            h.assertTrue(height == 1 || last == top, "the " + name + " has the wrong top");
            for (int thickness = 1; thickness <= 3; thickness++) {
                var wall = new HashSet<>(WorldEditShapeOps.frustumCells(radius, top, height, thickness));
                h.assertTrue(wall.equals(peel(solid, thickness, height)),
                    "the " + name + "'s wall is not every cell within " + thickness + " steps of the air around it");
            }
            var wall = new HashSet<>(WorldEditShapeOps.frustumCells(radius, top, height, 1));
            if (Math.min(radius, top) > 1) {
                h.assertTrue(!wall.contains(BlockPos.ZERO) && !wall.contains(new BlockPos(0, height - 1, 0)), "the hollow " + name + " is closed at an end");
                h.assertTrue(!leaks(wall, BlockPos.ZERO, 0, height - 1, reach + 1), "the hollow " + name + " leaks through its side");
            }
            h.assertTrue(new HashSet<>(WorldEditShapeOps.frustumCells(radius, top, height, Integer.MAX_VALUE)).equals(solid),
                "a very thick " + name + " is not solid");
        }
        h.assertTrue(WorldEditShapeOps.frustumCells(3, 2, 0, 0).isEmpty(), "a frustum without height placed blocks");
        h.succeed();
    }

    /** #397: an arch is a band under a half ellipse with a clear opening, repeated along its direction. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void anArchIsABandOverAClearOpening(GameTestHelper h) {
        int[][] sizes = {{4, 5, 1}, {6, 4, 2}, {3, 8, 1}, {5, 6, 3}, {7, 3, 1}, {1, 1, 1}, {9, 14, 4}, {14, 6, 4}, {2, 9, 6}};
        for (var size : sizes) {
            int radius = size[0], height = size[1], thickness = size[2];
            var name = radius + " by " + height + " arch, " + thickness + " thick";
            // Seen looking north: x runs across, and the outline is mirrored below ground so that the ground isn't an edge.
            var outline = new HashSet<BlockPos>();
            for (int x = -radius; x <= radius; x++) for (int y = 1 - height; y < height; y++)
                if (inEllipse(x, y, radius, height - 1)) outline.add(new BlockPos(x, 0, y));
            var face = new HashSet<BlockPos>();
            for (var cell : peel(outline, thickness, 1)) if (cell.getZ() >= 0) face.add(new BlockPos(cell.getX(), cell.getZ(), 0));
            var one = new HashSet<>(WorldEditShapeOps.archCells(radius, height, 1, thickness, Direction.NORTH));
            h.assertTrue(one.equals(face), "the face of the " + name + " is wrong: " + one);
            h.assertTrue(one.contains(new BlockPos(radius, 0, 0)) && one.contains(new BlockPos(-radius, 0, 0))
                && one.contains(new BlockPos(0, height - 1, 0)), "the " + name + " doesn't span its size");
            if (thickness < radius && thickness < height) h.assertTrue(!one.contains(BlockPos.ZERO), "the " + name + " blocks its opening");
            for (var direction : Direction.Plane.HORIZONTAL) {
                var expected = new HashSet<BlockPos>();
                for (int step = 0; step < 3; step++) for (var cell : face)
                    expected.add(BlockPos.ZERO.relative(direction, step).relative(direction.getClockWise(), cell.getX()).above(cell.getY()));
                var cells = WorldEditShapeOps.archCells(radius, height, 3, thickness, direction);
                h.assertTrue(cells.size() == expected.size() && new HashSet<>(cells).equals(expected), "the " + name + " is wrong heading " + direction);
            }
        }
        h.assertTrue(WorldEditShapeOps.archCells(3, 3, 1, Integer.MAX_VALUE, Direction.EAST).size()
            == WorldEditShapeOps.archCells(3, 3, 1, 3, Direction.EAST).size(), "a very thick arch is not a filled half ellipse");
        // Near the largest configurable limit, a thick arch still takes a moment rather than stalling the server.
        long start = System.nanoTime();
        int wide = WorldEditShapeOps.archCells(200_000, 3, 1, Integer.MAX_VALUE, Direction.EAST).size();
        int tall = WorldEditShapeOps.archCells(1000, 1500, 1, 700, Direction.EAST).size();
        h.assertTrue(wide > 800_000 && tall > 1_000_000 && System.nanoTime() - start < 10_000_000_000L,
            "a huge arch is wrong or too slow: " + wide + " and " + tall + " cells");
        h.assertTrue(WorldEditShapeOps.archCells(3, 3, 1, 1, Direction.UP).isEmpty(), "an arch ran straight up");
        h.succeed();
    }

    /** #397: a torus is every block near enough to its circle, on any axis; hollow keeps a closed tube. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aTorusIsARoundTubeOnEveryAxis(GameTestHelper h) {
        int[][] sizes = {{4, 1}, {6, 2}, {8, 3}, {3, 3}, {2, 3}, {5, 0}};
        for (var size : sizes) {
            int radius = size[0], tube = size[1], reach = radius + tube;
            var name = radius + " and " + tube + " torus";
            var listed = WorldEditShapeOps.torusCells(radius, tube, Direction.Axis.Y, 0);
            var solid = new HashSet<>(listed);
            h.assertTrue(solid.size() == listed.size(), "the " + name + " lists a cell twice");
            for (int x = -reach - 1; x <= reach + 1; x++) for (int y = -tube - 1; y <= tube + 1; y++) for (int z = -reach - 1; z <= reach + 1; z++) {
                double off = Math.hypot(Math.hypot(x, z) - radius, y);
                if (Math.abs(off - tube - 0.5) < 1e-9) continue; // exactly on the edge: floating point can't say
                h.assertTrue(solid.contains(new BlockPos(x, y, z)) == off < tube + 0.5, "the " + name + " is wrong at " + x + "," + y + "," + z);
            }
            h.assertTrue(solid.contains(new BlockPos(reach, 0, 0)) && solid.contains(new BlockPos(0, 0, -reach)), "the " + name + " is short of its reach");
            if (radius > tube + 1) h.assertTrue(!solid.contains(BlockPos.ZERO), "the " + name + " has no hole");
            var upright = new HashSet<BlockPos>();
            for (var cell : solid) upright.add(new BlockPos(cell.getX(), cell.getZ(), cell.getY()));
            h.assertTrue(new HashSet<>(WorldEditShapeOps.torusCells(radius, tube, Direction.Axis.Z, 0)).equals(upright), "the " + name + " is wrong around Z");
            upright.clear();
            for (var cell : solid) upright.add(new BlockPos(cell.getY(), cell.getZ(), cell.getX()));
            h.assertTrue(new HashSet<>(WorldEditShapeOps.torusCells(radius, tube, Direction.Axis.X, 0)).equals(upright), "the " + name + " is wrong around X");
            for (int thickness = 1; thickness <= tube + 1; thickness++) {
                var shell = new HashSet<>(WorldEditShapeOps.torusCells(radius, tube, Direction.Axis.Y, thickness));
                h.assertTrue(solid.containsAll(shell) && shell.equals(solid) == (thickness >= tube), "the " + name + "'s tube is wrong at thickness " + thickness);
                if (thickness < tube) h.assertTrue(!shell.contains(new BlockPos(radius, 0, 0))
                    && !leaks(shell, new BlockPos(radius, 0, 0), -reach, reach, reach + 1), "the hollow " + name + " leaks at thickness " + thickness);
            }
        }
        h.succeed();
    }

    /** #397: frustum, arch and torus build their geometry direct and under shape, take their flags in either order, and undo. */
    @GameTest(template = "works_lot", timeoutTicks = 60)
    public static void frustumArchAndTorusCommandsBuildTheGeometryAndUndo(GameTestHelper h) throws Exception {
        var p = editor(h, "ArchMaker");
        var base = new BlockPos(12, 6, 12);
        var from = new BlockPos(5, 1, 5);
        var to = new BlockPos(19, 12, 19);
        clear(h, from, to);
        var at = " --at " + xyz(h.absolutePos(base));
        var facing = p.getDirection();
        var built = new java.util.LinkedHashMap<String, List<BlockPos>>();
        built.put("we frustum stone 4 2 5" + at, WorldEditShapeOps.frustumCells(4, 2, 5, 0));
        built.put("we shape frustum stone 2 5 4 --hollow" + at, WorldEditShapeOps.frustumCells(2, 5, 4, 1));
        built.put("worldedit frustum stone 5 3 4" + at + " --hollow 2", WorldEditShapeOps.frustumCells(5, 3, 4, 2));
        built.put("we arch stone 4 5 3" + at, WorldEditShapeOps.archCells(4, 5, 3, 1, facing));
        built.put("we shape arch stone 4 5 3 east --thickness 2" + at, WorldEditShapeOps.archCells(4, 5, 3, 2, Direction.EAST));
        built.put("we arch stone 5 4 2 north" + at + " --thickness 2", WorldEditShapeOps.archCells(5, 4, 2, 2, Direction.NORTH));
        built.put("we torus stone 4 2" + at, WorldEditShapeOps.torusCells(4, 2, Direction.Axis.Y, 0));
        built.put("we shape torus stone 4 1 x" + at, WorldEditShapeOps.torusCells(4, 1, Direction.Axis.X, 0));
        built.put("we torus stone 3 2 z --hollow" + at, WorldEditShapeOps.torusCells(3, 2, Direction.Axis.Z, 1));
        for (var entry : built.entrySet()) {
            h.assertTrue(run(p, entry.getKey()) == 1, "/" + entry.getKey() + " failed");
            h.assertTrue(solid(h, base, from, to).equals(new HashSet<>(entry.getValue())), "/" + entry.getKey() + " differs from its geometry");
            h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left part of /" + entry.getKey());
        }
        h.succeed();
    }

    /** #397: frustum, arch and torus refuse oversized and overflowing sizes, a vertical arch, and players without the wand. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void frustumArchAndTorusRespectLimitsAndWandAccess(GameTestHelper h) throws Exception {
        var p = editor(h, "ArchLimits");
        var from = new BlockPos(0, 1, 0);
        var to = new BlockPos(7, 5, 7);
        clear(h, from, to);
        var base = new BlockPos(3, 1, 3);
        var at = " --at " + xyz(h.absolutePos(base));
        int max = Integer.MAX_VALUE;
        for (var command : List.of("frustum stone 500 1 500", "frustum stone 1 500 500", "frustum stone " + max + " " + max + " " + max,
                "arch stone 500 500 500", "arch stone " + max + " " + max + " " + max + " north", "arch stone 2 3 1 up",
                "torus stone 500 200", "torus stone " + max + " " + max + " x"))
            h.assertTrue(run(p, "we " + command + at) == 0, "/we " + command + " was allowed");
        h.assertTrue(solid(h, base, from, to).isEmpty(), "a refused shape placed blocks");

        var noWand = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoWandArch"));
        for (var command : List.of("frustum stone 2 1 2", "arch stone 2 2 1", "torus stone 2 1")) {
            boolean rejected = false;
            try {
                run(noWand, "we " + command + at);
            } catch (CommandSyntaxException expected) {
                rejected = true;
            }
            h.assertTrue(rejected, "a player without a WorldEdit Wand ran /we " + command);
        }
        h.assertTrue(solid(h, base, from, to).isEmpty(), "an unauthorized shape placed blocks");
        h.succeed();
    }

    /** #397: a dome is the upper half of an ellipsoid; hollow is a closed roof surface with the base open. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aDomeIsHalfAnEllipsoidOpenBelow(GameTestHelper h) {
        int[][] sizes = {{5, 5, 6}, {7, 4, 5}, {6, 6, 3}, {3, 5, 10}, {1, 1, 2}, {4, 4, 1}};
        for (var size : sizes) {
            int rx = size[0], rz = size[1], height = size[2];
            var name = rx + " by " + rz + " by " + height + " dome";
            var listed = WorldEditShapeOps.domeCells(rx, rz, height, 0);
            var solid = new HashSet<>(listed);
            h.assertTrue(solid.size() == listed.size(), "the " + name + " lists a cell twice");
            for (int x = -rx - 1; x <= rx + 1; x++) for (int y = -1; y <= height; y++) for (int z = -rz - 1; z <= rz + 1; z++) {
                double off = Math.pow(x / (rx + 0.5), 2) + Math.pow(y / (height - 0.5), 2) + Math.pow(z / (rz + 0.5), 2);
                if (Math.abs(off - 1) < 1e-9) continue; // exactly on the edge: floating point can't say
                h.assertTrue(solid.contains(new BlockPos(x, y, z)) == (y >= 0 && off < 1), "the " + name + " is wrong at " + x + "," + y + "," + z);
            }
            for (int x = -rx; x <= rx; x++) for (int z = -rz; z <= rz; z++)
                h.assertTrue(solid.contains(new BlockPos(x, 0, z)) == inEllipse(x, z, rx, rz), "the " + name + "'s base doesn't fit a cylinder at " + x + "," + z);
            h.assertTrue(solid.contains(new BlockPos(0, height - 1, 0)), "the " + name + " is short of its height");
            var shell1 = new HashSet<>(WorldEditShapeOps.domeCells(rx, rz, height, 1));
            for (int thickness = 1; thickness < Math.min(height, Math.min(rx, rz)); thickness++)
                verifyRoofDepth(h, name, rx, rz, height, thickness, solid, shell1, new HashSet<>(WorldEditShapeOps.domeCells(rx, rz, height, thickness)));
            h.assertTrue(new HashSet<>(WorldEditShapeOps.domeCells(rx, rz, height, Integer.MAX_VALUE)).equals(solid), "a very thick " + name + " is not solid");
        }
        h.assertTrue(WorldEditShapeOps.domeCells(3, 3, 0, 0).isEmpty(), "a dome without height placed blocks");
        h.succeed();
    }

    /** #397: a helix climbs one pitch a turn from due east, either way round, as steps a player can walk. */
    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aHelixClimbsOnePitchEachTurn(GameTestHelper h) {
        int[][] sizes = {{5, 6, 14, 2}, {5, 6, 14, 0}, {3, 4, 9, 1}, {8, 5, 5, 3}, {4, 7, 3, 4}, {2, 1, 3, 1}};
        for (var size : sizes) {
            int radius = size[0], pitch = size[1], height = size[2], width = size[3];
            boolean well = width > 0 && width < radius;
            var name = radius + " radius, " + pitch + " pitch, " + height + " high, " + width + " wide helix";
            var listed = WorldEditShapeOps.helixCells(radius, pitch, height, false, width);
            var cells = new HashSet<>(listed);
            h.assertTrue(cells.size() == listed.size(), "the " + name + " lists a cell twice");
            for (int x = -radius - 1; x <= radius + 1; x++) for (int z = -radius - 1; z <= radius + 1; z++) {
                boolean column = inEllipse(x, z, radius, radius) && !(well && inEllipse(x, z, radius - width, radius - width));
                double climbed = (Math.toDegrees(Math.atan2(z, x)) + 360) % 360 / 360 * pitch;
                boolean edge = Math.abs(climbed - Math.rint(climbed)) < 1e-9; // floating point can't say which step
                for (int y = -1; y <= height; y++) {
                    boolean expected = column && y >= 0 && y < height
                        && (x == 0 && z == 0 || Math.floorMod(y, pitch) == (int) (edge ? Math.rint(climbed) % pitch : climbed));
                    h.assertTrue(cells.contains(new BlockPos(x, y, z)) == expected, "the " + name + " is wrong at " + x + "," + y + "," + z);
                }
            }
            h.assertTrue(cells.contains(new BlockPos(radius, 0, 0)), "the " + name + " doesn't start due east");
            var mirrored = new HashSet<BlockPos>();
            for (var cell : cells) mirrored.add(new BlockPos(cell.getX(), cell.getY(), -cell.getZ()));
            h.assertTrue(new HashSet<>(WorldEditShapeOps.helixCells(radius, pitch, height, true, width)).equals(mirrored),
                "the counterclockwise " + name + " is not its mirror image");
        }
        // Due south is a quarter turn clockwise from due east.
        var quarters = WorldEditShapeOps.helixCells(5, 4, 4, false, 1);
        h.assertTrue(quarters.contains(new BlockPos(0, 1, 5)) && quarters.contains(new BlockPos(-5, 2, 0)) && quarters.contains(new BlockPos(0, 3, -5))
            && WorldEditShapeOps.helixCells(5, 4, 4, true, 1).contains(new BlockPos(0, 1, -5)), "the quarter turns are off a step");
        // Every step of a ramp two wide is one block up or down from the next.
        var ramp = new HashSet<>(WorldEditShapeOps.helixCells(5, 6, 14, false, 2));
        var walked = new HashSet<>(Set.of(new BlockPos(5, 0, 0)));
        var queue = new ArrayDeque<BlockPos>(walked);
        while (!queue.isEmpty()) {
            var at = queue.poll();
            for (var d : Direction.Plane.HORIZONTAL) for (int up = -1; up <= 1; up++) {
                var next = at.relative(d).above(up);
                if (ramp.contains(next) && walked.add(next)) queue.add(next);
            }
        }
        h.assertTrue(walked.equals(ramp), "part of the ramp can't be walked to");
        h.assertTrue(WorldEditShapeOps.helixCells(3, 0, 5, false, 0).isEmpty(), "a helix without a pitch placed blocks");
        h.assertTrue(WorldEditShapeOps.helixCells(3, Integer.MAX_VALUE, 2, false, 1).contains(new BlockPos(3, 0, 0)), "a huge pitch lost the first step");
        h.succeed();
    }

    /** #397: dome and helix build their geometry direct and under shape, take their flags in either order, and undo. */
    @GameTest(template = "works_lot", timeoutTicks = 60)
    public static void domeAndHelixCommandsBuildTheGeometryAndUndo(GameTestHelper h) throws Exception {
        var p = editor(h, "DomeMaker");
        var base = new BlockPos(12, 6, 12);
        var from = new BlockPos(5, 1, 5);
        var to = new BlockPos(19, 12, 19);
        clear(h, from, to);
        var at = " --at " + xyz(h.absolutePos(base));
        var built = new java.util.LinkedHashMap<String, List<BlockPos>>();
        built.put("we dome stone 5" + at, WorldEditShapeOps.domeCells(5, 5, 6, 0));
        built.put("we shape dome stone 4 --hollow" + at, WorldEditShapeOps.domeCells(4, 4, 5, 1));
        built.put("we dome stone 6 4 5" + at + " --hollow 2", WorldEditShapeOps.domeCells(6, 4, 5, 2));
        built.put("we helix stone 4 5 6" + at, WorldEditShapeOps.helixCells(4, 5, 6, false, 0));
        built.put("we shape helix stone 5 4 6 ccw --hollow 2" + at, WorldEditShapeOps.helixCells(5, 4, 6, true, 2));
        built.put("we helix stone 3 3 6 cw" + at + " --hollow", WorldEditShapeOps.helixCells(3, 3, 6, false, 1));
        for (var entry : built.entrySet()) {
            h.assertTrue(run(p, entry.getKey()) == 1, "/" + entry.getKey() + " failed");
            h.assertTrue(solid(h, base, from, to).equals(new HashSet<>(entry.getValue())), "/" + entry.getKey() + " differs from its geometry");
            h.assertTrue(run(p, "worldedit undo") == 1 && solid(h, base, from, to).isEmpty(), "undo left part of /" + entry.getKey());
        }
        h.succeed();
    }

    /** #397: dome and helix refuse oversized and overflowing sizes, and players without the wand. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void domeAndHelixRespectLimitsAndWandAccess(GameTestHelper h) throws Exception {
        var p = editor(h, "DomeLimits");
        var from = new BlockPos(0, 1, 0);
        var to = new BlockPos(7, 5, 7);
        clear(h, from, to);
        var base = new BlockPos(3, 1, 3);
        var at = " --at " + xyz(h.absolutePos(base));
        int max = Integer.MAX_VALUE;
        for (var command : List.of("dome stone 500", "dome stone " + max, "dome stone 500 500 500", "dome stone " + max + " " + max + " " + max,
                "helix stone 500 4 500", "helix stone " + max + " " + max + " " + max + " ccw"))
            h.assertTrue(run(p, "we " + command + at) == 0, "/we " + command + " was allowed");
        h.assertTrue(solid(h, base, from, to).isEmpty(), "a refused shape placed blocks");

        var noWand = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoWandDome"));
        for (var command : List.of("dome stone 2", "helix stone 2 3 3")) {
            boolean rejected = false;
            try {
                run(noWand, "we " + command + at);
            } catch (CommandSyntaxException expected) {
                rejected = true;
            }
            h.assertTrue(rejected, "a player without a WorldEdit Wand ran /we " + command);
        }
        h.assertTrue(solid(h, base, from, to).isEmpty(), "an unauthorized shape placed blocks");
        h.succeed();
    }
}
