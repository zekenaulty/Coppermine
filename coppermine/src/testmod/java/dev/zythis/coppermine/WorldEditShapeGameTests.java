package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.WorldEditShapeOps;
import java.util.ArrayDeque;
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

/** #397: cones and pyramids, solid and hollow, and the shapes they share commands with. */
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

    private static boolean inEllipse(int x, int z, int rx, int rz) {
        return (long) x * x * rz * rz + (long) z * z * rx * rx <= (long) rx * rx * rz * rz;
    }

    /** #397: a solid cone has the full base, nests each layer inside the one below and ends in a one-block tip. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aConeTapersFromItsFullBaseToATip(GameTestHelper h) {
        var cone = new HashSet<>(WorldEditShapeOps.coneCells(3, 2, 4, false));
        for (int x = -3; x <= 3; x++) for (int z = -2; z <= 2; z++)
            h.assertTrue(cone.contains(new BlockPos(x, 0, z)) == inEllipse(x, z, 3, 2),
                "the base of a 3 by 2 cone " + (inEllipse(x, z, 3, 2) ? "misses " : "has ") + x + "," + z);
        h.assertTrue(cone.contains(new BlockPos(3, 0, 0)) && cone.contains(new BlockPos(0, 0, 2))
            && !cone.contains(new BlockPos(3, 0, 1)) && !cone.contains(new BlockPos(0, 0, 3)), "the unequal radii are not kept");
        for (var cell : cone) {
            h.assertTrue(cell.getY() >= 0 && cell.getY() < 4, "a cone cell sits outside its height: " + cell);
            if (cell.getY() > 0) h.assertTrue(cone.contains(cell.below()), "cone cell " + cell + " overhangs the layer below");
        }
        var top = cone.stream().filter(c -> c.getY() == 3).toList();
        h.assertTrue(top.equals(List.of(new BlockPos(0, 3, 0))), "the cone does not end in a one-block tip: " + top);

        // Small radii and heights still make sensible cones.
        h.assertTrue(WorldEditShapeOps.coneCells(1, 1, 1, false).size() == 5, "a radius-one, one-high cone is not a five-block cross");
        var spire = new HashSet<>(WorldEditShapeOps.coneCells(1, 1, 3, false));
        h.assertTrue(spire.size() == 7 && spire.contains(new BlockPos(0, 2, 0)) && spire.contains(new BlockPos(0, 1, 0)),
            "a radius-one, three-high cone is not a cross with a two-block spire: " + spire);
        // Hollow, the spire keeps its arms, shaft and tip, and leaves its base open in the middle.
        var hollowSpire = new HashSet<>(spire);
        hollowSpire.remove(BlockPos.ZERO);
        h.assertTrue(new HashSet<>(WorldEditShapeOps.coneCells(1, 1, 3, true)).equals(hollowSpire),
            "a hollow spire is not its arms, shaft and tip: " + WorldEditShapeOps.coneCells(1, 1, 3, true));
        h.assertTrue(new HashSet<>(WorldEditShapeOps.coneCells(2, 2, 1, true)).equals(new HashSet<>(WorldEditShapeOps.coneCells(2, 2, 1, false))),
            "a one-high hollow cone is not the full disc");
        h.assertTrue(WorldEditShapeOps.coneCells(0, 2, 3, false).isEmpty() && WorldEditShapeOps.coneCells(2, 2, 0, true).isEmpty(),
            "a cone without size placed blocks");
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
}
