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

/** #397: cones, solid and hollow, and the shapes they share commands with. */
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
}
