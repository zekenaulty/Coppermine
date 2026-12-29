package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.common.selection.SelectionMode;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.WorldEditShapeOps;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #397: adjustable line thickness, selection polylines, 3D curves, top-level shape aliases, and /we help. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorldEditLineCurveAndAliasGameTests {
    private static final class RecordingPlayer extends ServerPlayer {
        final List<String> messages = new ArrayList<>();

        RecordingPlayer(ServerLevel level, GameProfile profile) {
            super(level.getServer(), level, profile, ClientInformation.createDefault());
            connection = new ServerGamePacketListenerImpl(level.getServer(), new Connection(PacketFlow.SERVERBOUND), this,
                CommonListenerCookie.createInitial(profile, false));
            setShiftKeyDown(true);
            getAbilities().instabuild = false;
        }

        @Override
        public void sendSystemMessage(Component message) {
            messages.add(message.getString());
        }

        @Override
        public void sendSystemMessage(Component message, boolean overlay) {
            messages.add(message.getString());
        }
    }

    private static RecordingPlayer editor(GameTestHelper h, String name) {
        var p = new RecordingPlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        var at = h.absolutePos(new BlockPos(0, 1, 0));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 270.0F, 0.0F);
        p.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        return p;
    }

    private static int run(ServerPlayer p, String command) throws CommandSyntaxException {
        return p.server.getCommands().getDispatcher().execute(command, p.createCommandSourceStack().withPermission(0));
    }

    private static void checkSuggestions(GameTestHelper h, ServerPlayer player, String input, String... expected) {
        var dispatcher = player.server.getCommands().getDispatcher();
        var parsed = dispatcher.parse(input, player.createCommandSourceStack().withPermission(0));
        var suggestions = dispatcher.getCompletionSuggestions(parsed).getNow(null);
        h.assertTrue(suggestions != null, "expected immediate completions for /" + input);
        var names = suggestions.getList().stream().map(s -> s.getText()).toList();
        h.assertTrue(names.containsAll(List.of(expected)), "unexpected completions for /" + input + " " + names);
    }

    private static void clear(GameTestHelper h, BlockPos from, BlockPos to) {
        for (var at : BlockPos.betweenClosed(from, to)) {
            h.setBlock(at, Blocks.AIR);
        }
    }

    private static String coords(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private static Set<BlockPos> solid(GameTestHelper h, BlockPos origin, BlockPos from, BlockPos to) {
        Set<BlockPos> out = new HashSet<>();
        for (var at : BlockPos.betweenClosed(from, to)) {
            if (!h.getBlockState(at).isAir()) {
                out.add(at.subtract(origin));
            }
        }
        return out;
    }

    /** #397: directional line --thickness stays exact-length, top-level aliases match /we shape, /we help works. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void directionalLineThicknessTopLevelAliasesAndHelpWork(GameTestHelper h) throws Exception {
        var p = editor(h, "AliasBuilder");
        var originLocal = new BlockPos(1, 2, 3);
        var originAbs = h.absolutePos(originLocal);
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        // Exact length 5 east, thickness 3 -> no protrusion at x=0 or x=6, 3x3 cross section (9*5 = 45)
        h.assertTrue(run(p, "we shape line stone 5 east --thickness 3 --at " + coords(originAbs)) == 1,
            "thick directional line failed");
        int stoneCount = 0;
        for (var at : BlockPos.betweenClosed(0, 1, 0, 7, 5, 7)) {
            if (h.getBlockState(at).is(Blocks.STONE)) {
                h.assertTrue(at.getX() >= 1 && at.getX() <= 5, "thick line protruded past endpoints at " + at);
                stoneCount++;
            }
        }
        h.assertTrue(stoneCount == 45, "expected 45 blocks for length-5 thickness-3 line, got " + stoneCount);
        h.assertTrue(run(p, "we undo") == 1, "undo thick line failed");

        // Reversed flag order: --at before --thickness
        h.assertTrue(run(p, "we shape line cobblestone 4 east --at " + coords(originAbs) + " --thickness 2") == 1,
            "reversed-flag thick line failed");
        h.assertTrue(run(p, "we undo") == 1, "undo reversed-flag line failed");

        // Top-level shape aliases match /we shape cell sets and undo cleanly
        var centerLocal = new BlockPos(3, 3, 3);
        var centerAbs = h.absolutePos(centerLocal);
        var baseLocal = new BlockPos(3, 1, 3);
        var baseAbs = h.absolutePos(baseLocal);
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        h.assertTrue(run(p, "we cyl stone 2 2 3 --at " + coords(baseAbs)) == 1, "/we cyl alias failed");
        h.assertTrue(solid(h, baseLocal, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7))
            .equals(new HashSet<>(WorldEditShapeOps.cylinderCells(2, 2, 3, 0))), "/we cyl mismatch");
        h.assertTrue(run(p, "we undo") == 1, "undo /we cyl failed");

        h.assertTrue(run(p, "we cylinder stone 2 2 3 --at " + coords(baseAbs)) == 1, "/we cylinder alias failed");
        h.assertTrue(run(p, "we undo") == 1, "undo /we cylinder failed");

        h.assertTrue(run(p, "we cone stone 2 2 3 --hollow --at " + coords(baseAbs)) == 1, "/we cone alias failed");
        h.assertTrue(solid(h, baseLocal, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7))
            .equals(new HashSet<>(WorldEditShapeOps.coneCells(2, 2, 3, 1))), "/we cone mismatch");
        h.assertTrue(run(p, "we undo") == 1, "undo /we cone failed");

        h.assertTrue(run(p, "we pyramid stone 2 --at " + coords(baseAbs)) == 1, "/we pyramid alias failed");
        h.assertTrue(solid(h, baseLocal, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7))
            .equals(new HashSet<>(WorldEditShapeOps.pyramidCells(2, 2, 3, 0))), "/we pyramid mismatch");
        h.assertTrue(run(p, "we undo") == 1, "undo /we pyramid failed");

        h.assertTrue(run(p, "we sphere stone 2 --at " + coords(centerAbs)) == 1, "/we sphere alias failed");
        h.assertTrue(solid(h, centerLocal, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7))
            .equals(new HashSet<>(WorldEditShapeOps.sphereCells(2, 0))), "/we sphere mismatch");
        h.assertTrue(run(p, "we undo") == 1, "undo /we sphere failed");

        h.assertTrue(run(p, "we ellipsoid stone 2 1 2 --at " + coords(centerAbs)) == 1, "/we ellipsoid alias failed");
        h.assertTrue(solid(h, centerLocal, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7))
            .equals(new HashSet<>(WorldEditShapeOps.ellipsoidCells(2, 1, 2, 0))), "/we ellipsoid mismatch");
        h.assertTrue(run(p, "we undo") == 1, "undo /we ellipsoid failed");

        // Exercise the server's real redirect and suggestions with a wand at permission level zero.
        checkSuggestions(h, p, "we ", "help", "shape", "walls", "cyl", "cylinder", "pyramid");
        checkSuggestions(h, p, "we shape cy", "cyl", "cylinder");
        checkSuggestions(h, p, "worldedit shape py", "pyramid");
        checkSuggestions(h, p, "we help sh", "shapes");
        p.messages.clear();
        h.assertTrue(run(p, "we help") == 1, "/we help failed");
        String overviewText = String.join("\n", p.messages);
        h.assertTrue(overviewText.contains("shapes") && overviewText.contains("/we cyl") && overviewText.contains("/we walls"),
            "help overview missing shapes summary: " + overviewText);
        for (String root : List.of("we", "worldedit")) {
            p.messages.clear();
            h.assertTrue(run(p, root) == 1 && overviewText.equals(String.join("\n", p.messages)),
                "/" + root + " should show the help overview");
        }
        p.messages.clear();
        h.assertTrue(run(p, "we help shapes") == 1, "/we help shapes failed");
        String shapesText = String.join("\n", p.messages);
        for (var term : List.of("/we cyl <pat> <rx> <rz> <height>", "cylinder", "cone",
                "/we pyramid <pat> <radius>", "line", "curve")) {
            h.assertTrue(shapesText.contains(term), "/we help shapes missing " + term + ": " + shapesText);
        }
        for (String command : List.of("we shape", "worldedit shape")) {
            p.messages.clear();
            h.assertTrue(run(p, command) == 1 && shapesText.equals(String.join("\n", p.messages)),
                "/" + command + " should show the shapes topic");
        }
        h.assertTrue(run(p, "we help nonexistent_topic") == 0, "unknown help topic should return 0");
        h.succeed();
    }

    /** #397: /we line connects exact cuboid pos1->pos2 diagonal and unclosed poly points, conserving chests. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void selectionLineConnectsDiagonalCuboidAndPolyWithThicknessAndUndo(GameTestHelper h) throws Exception {
        var p = editor(h, "LineTester");
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        // Cuboid pos1=(1,1,1) -> pos2=(5,4,5)
        sel.clear();
        sel.setMode(SelectionMode.CUBOID);
        sel.getCuboid().setPos1(h.absolutePos(new BlockPos(1, 1, 1)));
        sel.getCuboid().setPos2(h.absolutePos(new BlockPos(5, 4, 5)));
        h.assertTrue(run(p, "we line gold_block") == 1, "cuboid diagonal line failed");
        h.assertTrue(h.getBlockState(new BlockPos(1, 1, 1)).is(Blocks.GOLD_BLOCK)
            && h.getBlockState(new BlockPos(5, 4, 5)).is(Blocks.GOLD_BLOCK), "diagonal endpoints missing");
        h.assertTrue(run(p, "we undo") == 1, "undo diagonal line failed");

        // Opposite diagonal pos1=(5,1,1) -> pos2=(1,4,5) (proves pos1->pos2, not min->max)
        sel.getCuboid().setPos1(h.absolutePos(new BlockPos(5, 1, 1)));
        sel.getCuboid().setPos2(h.absolutePos(new BlockPos(1, 4, 5)));
        h.assertTrue(run(p, "we line gold_block") == 1, "opposite diagonal line failed");
        h.assertTrue(h.getBlockState(new BlockPos(5, 1, 1)).is(Blocks.GOLD_BLOCK)
            && h.getBlockState(new BlockPos(1, 4, 5)).is(Blocks.GOLD_BLOCK)
            && h.getBlockState(new BlockPos(1, 1, 1)).isAir(), "opposite diagonal used min/max instead of pos1/pos2");
        int thinCount = solid(h, BlockPos.ZERO, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7)).size();
        h.assertTrue(run(p, "we undo") == 1, "undo opposite diagonal failed");

        // Chest on line path with --thickness 3: thicker, zero spilled items, undo restores chest + diamonds
        var chestLocal = new BlockPos(3, 2, 3);
        h.setBlock(chestLocal, Blocks.CHEST);
        ((ChestBlockEntity) h.getBlockEntity(chestLocal)).setItem(0, new ItemStack(Items.DIAMOND, 6));
        h.assertTrue(run(p, "we line iron_block --thickness 3") == 1, "thick selection line failed");
        int thickCount = solid(h, BlockPos.ZERO, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7)).size();
        h.assertTrue(thickCount > thinCount, "thickness 3 line was not thicker than thickness 1");
        var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class,
            AABB.encapsulatingFullBlocks(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(7, 6, 7))));
        h.assertTrue(dropped.isEmpty(), "thick line spilled chest items: " + dropped.size());
        h.assertTrue(run(p, "we undo") == 1, "undo thick selection line failed");
        var restored = h.getBlockEntity(chestLocal);
        h.assertTrue(restored instanceof ChestBlockEntity c
            && c.getItem(0).is(Items.DIAMOND) && c.getItem(0).getCount() == 6,
            "undo thick line did not restore chest contents");

        // Unclosed poly mode with 3 points connects P0->P1->P2 without closing P2->P0
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));
        sel.clear();
        sel.setMode(SelectionMode.POLY);
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(1, 2, 1)));
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(5, 2, 1)));
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(5, 2, 5)));
        h.assertTrue(run(p, "we line stone") == 1, "open poly line failed");
        h.assertTrue(h.getBlockState(new BlockPos(3, 2, 1)).is(Blocks.STONE)
            && h.getBlockState(new BlockPos(5, 2, 3)).is(Blocks.STONE)
            && h.getBlockState(new BlockPos(3, 2, 3)).isAir(), "open poly line unexpectedly closed loop");
        h.succeed();
    }

    /** #397: /we curve generates smooth 3D Catmull-Rom splines through control points with closed & thickness flags. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void curveBuildsSmooth3DSplineThroughControlPointsClosedThicknessAndUndo(GameTestHelper h) throws Exception {
        // Pure geometry test with consecutive duplicates
        List<BlockPos> ctrl = List.of(
            new BlockPos(1, 1, 2), new BlockPos(1, 1, 2),
            new BlockPos(2, 4, 2),
            new BlockPos(4, 4, 4),
            new BlockPos(5, 1, 4));
        var pureCells = WorldEditShapeOps.splineCells(ctrl, false, 1);
        var pureSet = new HashSet<>(pureCells);
        for (var pt : List.of(new BlockPos(1, 1, 2), new BlockPos(2, 4, 2),
                new BlockPos(4, 4, 4), new BlockPos(5, 1, 4))) {
            h.assertTrue(pureSet.contains(pt), "spline skipped control point " + pt);
        }
        for (int i = 1; i < pureCells.size(); i++) {
            BlockPos a = pureCells.get(i - 1);
            BlockPos b = pureCells.get(i);
            h.assertTrue(Math.abs(a.getX() - b.getX()) <= 1
                && Math.abs(a.getY() - b.getY()) <= 1
                && Math.abs(a.getZ() - b.getZ()) <= 1, "spline had gap between " + a + " and " + b);
        }

        var p = editor(h, "CurveTester");
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        // Cuboid rejected
        sel.clear();
        sel.setMode(SelectionMode.CUBOID);
        sel.getCuboid().setPos1(h.absolutePos(new BlockPos(1, 1, 1)));
        sel.getCuboid().setPos2(h.absolutePos(new BlockPos(4, 4, 4)));
        h.assertTrue(run(p, "we curve stone") == 0, "curve should reject cuboid selection");

        // Unclosed poly arch spline
        sel.clear();
        sel.setMode(SelectionMode.POLY);
        for (var local : List.of(new BlockPos(1, 1, 2), new BlockPos(2, 4, 2),
                new BlockPos(4, 4, 4), new BlockPos(5, 1, 4))) {
            sel.getPoly().addPoint(h.absolutePos(local));
        }
        h.assertTrue(run(p, "we curve spruce_planks") == 1, "open poly curve failed");
        for (var local : List.of(new BlockPos(1, 1, 2), new BlockPos(2, 4, 2),
                new BlockPos(4, 4, 4), new BlockPos(5, 1, 4))) {
            h.assertTrue(h.getBlockState(local).is(Blocks.SPRUCE_PLANKS), "curve missed point " + local);
        }
        int openCount = solid(h, BlockPos.ZERO, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7)).size();
        h.assertTrue(run(p, "we undo") == 1, "undo open curve failed");

        // Closed + thickness 2 (both flag orders)
        h.assertTrue(run(p, "we curve stone_bricks --thickness 2 --closed") == 1, "closed thick curve failed");
        int closedThickCount = solid(h, BlockPos.ZERO, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7)).size();
        h.assertTrue(closedThickCount > openCount, "closed thick curve was not larger than open thin curve");
        h.assertTrue(run(p, "we undo") == 1, "undo closed thick curve failed");
        h.assertTrue(run(p, "we shape curve oak_planks --closed --thickness 2") == 1,
            "/we shape curve flag-reversed failed");
        h.assertTrue(run(p, "we undo") == 1, "undo /we shape curve failed");
        h.succeed();
    }

    /** #397: lines, curves, shape aliases, and help enforce limits, unloaded chunks, and wand access. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void linesCurvesAliasesAndHelpRespectLimitsUnloadedChunksAndWandAccess(GameTestHelper h) throws Exception {
        var p = editor(h, "ShapeGuard");
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        var loadedAbs = h.absolutePos(new BlockPos(1, 1, 1));

        // Oversized directional lines
        h.assertTrue(run(p, "we shape line stone 2000000 east --at " + coords(loadedAbs)) == 0,
            "oversized directional line allowed");
        h.assertTrue(run(p, "we shape line stone 5000 east --thickness 30 --at " + coords(loadedAbs)) == 0,
            "oversized thick directional line allowed");

        // Huge brush thickness on coincident/short paths at y=1000 (outside build height) must reject immediately
        var high = new BlockPos(loadedAbs.getX(), 1000, loadedAbs.getZ());
        sel.clear();
        sel.setMode(SelectionMode.CUBOID);
        sel.getCuboid().setPos1(high);
        sel.getCuboid().setPos2(high);
        h.assertTrue(run(p, "we line stone --thickness 700") == 0,
            "coincident selection line with thickness 700 was allowed");
        sel.clear();
        sel.setMode(SelectionMode.POLY);
        sel.getPoly().addPoint(high);
        sel.getPoly().addPoint(high.east(1));
        sel.getPoly().addPoint(high.east(1).south(1));
        h.assertTrue(run(p, "we curve stone --thickness 700") == 0,
            "short poly curve with thickness 700 was allowed");
        h.assertTrue(WorldEditShapeOps.polylineCells(List.of(BlockPos.ZERO), false, 700, 100).size() == 100,
            "direct polylineCells did not cap ballOffsets allocation at maxCells");

        // Unloaded directional line end & build origin
        var farEast = loadedAbs.east(100_000);
        h.assertTrue(!h.getLevel().hasChunkAt(farEast), "far east chunk unexpectedly loaded");
        h.assertTrue(run(p, "we shape line stone 100000 east --at " + coords(loadedAbs)) == 0,
            "line extending into unloaded chunk allowed");
        h.assertTrue(!h.getLevel().hasChunkAt(farEast), "line loaded far chunk");

        var farPos = new BlockPos(100_000, 1, 0);
        WorldEditServerState.setBuildOrigin(p.getUUID(), farPos);
        h.assertTrue(run(p, "we cyl stone 2 2 2") == 0, "unloaded /we cyl allowed");
        h.assertTrue(run(p, "we shape line stone 3 east") == 0, "unloaded /we shape line allowed");
        h.assertTrue(!h.getLevel().hasChunkAt(farPos), "unloaded shape alias loaded chunk");

        // Oversized and unloaded selection line & curve
        sel.clear();
        sel.setMode(SelectionMode.CUBOID);
        sel.getCuboid().setPos1(loadedAbs);
        sel.getCuboid().setPos2(loadedAbs.east(2_000_000));
        h.assertTrue(run(p, "we line stone") == 0, "oversized selection line allowed");

        sel.getCuboid().setPos1(farPos);
        sel.getCuboid().setPos2(farPos.east(4));
        h.assertTrue(run(p, "we line stone") == 0, "unloaded selection line allowed");
        h.assertTrue(!h.getLevel().hasChunkAt(farPos), "selection line loaded unloaded chunk");

        sel.clear();
        sel.setMode(SelectionMode.POLY);
        sel.getPoly().addPoint(loadedAbs);
        sel.getPoly().addPoint(loadedAbs.east(1_000_000));
        sel.getPoly().addPoint(loadedAbs.east(2_000_000).south(2));
        h.assertTrue(run(p, "we curve stone") == 0, "oversized curve allowed");

        sel.clear();
        sel.setMode(SelectionMode.POLY);
        sel.getPoly().addPoint(farPos);
        sel.getPoly().addPoint(farPos.east(3));
        sel.getPoly().addPoint(farPos.east(6).south(3));
        h.assertTrue(run(p, "we curve stone") == 0, "unloaded curve allowed");
        h.assertTrue(!h.getLevel().hasChunkAt(farPos), "curve loaded unloaded chunk");

        // Wand access checks
        var noWand = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoWandShape"));
        var stand = h.absolutePos(new BlockPos(0, 1, 0));
        noWand.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        for (var cmd : List.of("we", "worldedit", "we shape", "worldedit shape",
                "we cyl stone 2 2 2", "we cone stone 2 2 2", "we pyramid stone 2",
                "we sphere stone 2", "we ellipsoid stone 2 2 2", "we line stone", "we curve stone", "we help")) {
            boolean rejected = false;
            try {
                run(noWand, cmd);
            } catch (CommandSyntaxException expected) {
                rejected = true;
            }
            h.assertTrue(rejected, "player without a WorldEdit Wand was allowed to run /" + cmd);
        }
        h.succeed();
    }
}
