package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.common.selection.SelectionMode;
import dev.zythis.coppermine.worldedit.common.selection.SelectionState;
import dev.zythis.coppermine.worldedit.server.WorldEditLimits;
import dev.zythis.coppermine.worldedit.server.WorldEditRegionOps;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.pattern.BlockMask;
import dev.zythis.coppermine.worldedit.server.pattern.WorldEditPatternParser;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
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

/** #397: selection contract, shift, inset, outset, size, count, distr and center commands. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorldEditSelectionAndRegionGameTests {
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

    private static void clear(GameTestHelper h, BlockPos from, BlockPos to) {
        for (var at : BlockPos.betweenClosed(from, to)) {
            h.setBlock(at, Blocks.AIR);
        }
    }

    private static void selectCuboid(GameTestHelper h, ServerPlayer p, BlockPos localA, BlockPos localB) {
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        sel.clear();
        sel.setMode(SelectionMode.CUBOID);
        sel.getCuboid().setPos1(h.absolutePos(localA));
        sel.getCuboid().setPos2(h.absolutePos(localB));
    }

    /** #397: sel contract, inset and outset invert expand cleanly and refuse empty or non-cuboid operations. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void selectionContractInsetOutsetAndBoundsGuards(GameTestHelper h) throws Exception {
        var p = editor(h, "BoundsTester");
        var baseMin = h.absolutePos(new BlockPos(2, 2, 2));
        var baseMax = h.absolutePos(new BlockPos(5, 4, 6));
        selectCuboid(h, p, new BlockPos(2, 2, 2), new BlockPos(5, 4, 6));
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());

        // expand / contract all 6 faces
        h.assertTrue(run(p, "we sel expand 2") == 1 && run(p, "we sel contract 2") == 1, "expand/contract all failed");
        h.assertTrue(sel.getMin().equals(baseMin) && sel.getMax().equals(baseMax), "expand/contract all did not round-trip");

        // Each face direction
        for (var dir : List.of("north", "south", "east", "west", "up", "down")) {
            h.assertTrue(run(p, "we sel expand 2 " + dir) == 1 && run(p, "we sel contract 2 " + dir) == 1,
                "expand/contract failed for " + dir);
            h.assertTrue(sel.getMin().equals(baseMin) && sel.getMax().equals(baseMax),
                "expand/contract did not round-trip for " + dir);
        }

        // Over-contract refused without mutation
        h.assertTrue(run(p, "we sel contract 99") == 0, "over-contract should return 0");
        h.assertTrue(sel.getMin().equals(baseMin) && sel.getMax().equals(baseMax), "failed contract mutated selection");

        // outset / inset all axes, --h, and --v (both flag orders)
        h.assertTrue(run(p, "we sel outset 1") == 1
            && sel.getMin().equals(baseMin.offset(-1, -1, -1))
            && sel.getMax().equals(baseMax.offset(1, 1, 1)), "outset all mismatch");
        h.assertTrue(run(p, "we sel inset 1") == 1
            && sel.getMin().equals(baseMin) && sel.getMax().equals(baseMax), "inset all mismatch");

        h.assertTrue(run(p, "we sel outset 2 --h") == 1
            && sel.getMin().equals(baseMin.offset(-2, 0, -2))
            && sel.getMax().equals(baseMax.offset(2, 0, 2)), "outset <n> --h mismatch");
        h.assertTrue(run(p, "we sel inset --h 2") == 1
            && sel.getMin().equals(baseMin) && sel.getMax().equals(baseMax), "inset --h <n> mismatch");

        h.assertTrue(run(p, "we sel outset --v 2") == 1
            && sel.getMin().equals(baseMin.offset(0, -2, 0))
            && sel.getMax().equals(baseMax.offset(0, 2, 0)), "outset --v <n> mismatch");
        h.assertTrue(run(p, "we sel inset 2 --v") == 1
            && sel.getMin().equals(baseMin) && sel.getMax().equals(baseMax), "inset <n> --v mismatch");

        // Over-inset refused without mutation
        h.assertTrue(run(p, "we sel inset 10 --h") == 0, "over-inset should return 0");
        h.assertTrue(sel.getMin().equals(baseMin) && sel.getMax().equals(baseMax), "failed inset mutated selection");

        // Out-of-bounds resize/shift rejected without mutation
        sel.setMode(SelectionMode.CUBOID);
        h.assertTrue(run(p, "we sel shift 2147483647 up") == 0
            && run(p, "we sel outset 2147483647") == 0
            && run(p, "we sel expand 2147483647 up") == 0,
            "extreme shift/outset/expand should return 0");
        h.assertTrue(sel.getMin().equals(baseMin) && sel.getMax().equals(baseMax),
            "failed extreme shift/outset/expand mutated selection");

        // Non-cuboid mode rejected
        sel.setMode(SelectionMode.POLY);
        h.assertTrue(run(p, "we sel contract 1") == 0 && run(p, "we sel inset 1") == 0 && run(p, "we sel outset 1") == 0,
            "cuboid-only selection resize accepted poly mode");
        h.succeed();
    }

    /** #397: sel shift moves cuboid, poly and convex selections without moving world blocks. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void selectionShiftMovesCuboidPolyAndConvexWithoutMovingBlocks(GameTestHelper h) throws Exception {
        var p = editor(h, "Shifter");
        var marker = new BlockPos(2, 2, 2);
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));
        h.setBlock(marker, Blocks.STONE);

        // Cuboid explicit + facing default (yaw 270 -> EAST)
        selectCuboid(h, p, new BlockPos(1, 2, 1), new BlockPos(3, 3, 3));
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        var beforeMin = sel.getMin();
        var beforeMax = sel.getMax();
        h.assertTrue(run(p, "we sel shift 3 east") == 1, "cuboid shift east failed");
        h.assertTrue(sel.getMin().equals(beforeMin.east(3)) && sel.getMax().equals(beforeMax.east(3)),
            "cuboid bounds did not shift east by 3");
        h.assertTrue(h.getBlockState(marker).is(Blocks.STONE) && h.getBlockState(marker.east(3)).isAir(),
            "sel shift moved blocks in the world");
        h.assertTrue(p.getDirection() == Direction.EAST, "test fixture expected player facing east");
        h.assertTrue(run(p, "we sel shift 2") == 1
            && sel.getMin().equals(beforeMin.east(5)) && sel.getMax().equals(beforeMax.east(5)),
            "cuboid default-facing shift failed");

        // Poly with Y bounds override
        sel.clear();
        sel.setMode(SelectionMode.POLY);
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(1, 1, 1)));
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(4, 1, 1)));
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(1, 1, 4)));
        sel.getPoly().close();
        var polyYMin = h.absolutePos(new BlockPos(0, 1, 0)).getY();
        var polyYMax = h.absolutePos(new BlockPos(0, 3, 0)).getY();
        sel.getPoly().setYBounds(polyYMin, polyYMax);
        var pMin = sel.getMin();
        var pMax = sel.getMax();
        h.assertTrue(run(p, "we sel shift 2 up") == 1 && run(p, "we sel shift 2 south") == 1, "poly shift failed");
        h.assertTrue(sel.getMin().equals(pMin.above(2).south(2)) && sel.getMax().equals(pMax.above(2).south(2)),
            "poly points or y bounds did not shift cleanly");

        // Convex
        sel.clear();
        sel.setMode(SelectionMode.CONVEX);
        sel.getConvex().addPoint(h.absolutePos(new BlockPos(2, 1, 2)));
        sel.getConvex().addPoint(h.absolutePos(new BlockPos(5, 1, 2)));
        sel.getConvex().addPoint(h.absolutePos(new BlockPos(5, 2, 5)));
        sel.getConvex().addPoint(h.absolutePos(new BlockPos(2, 1, 5)));
        sel.getConvex().close();
        var cMin = sel.getMin();
        var cMax = sel.getMax();
        h.assertTrue(run(p, "we sel shift 1 west") == 1, "convex shift failed");
        h.assertTrue(sel.getMin().equals(cMin.west(1)) && sel.getMax().equals(cMax.west(1)),
            "convex bounds did not shift west by 1");
        h.succeed();
    }

    /** #397: sel size, size, count and distr report exact counts on cuboid and poly selections. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void selectionSizeCountAndDistributionReportExactStats(GameTestHelper h) throws Exception {
        var p = editor(h, "Inspector");
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));
        // 4 x 2 x 3 = 24 blocks: 12 stone, 4 oak_log, 8 air
        for (int x = 1; x <= 4; x++) {
            for (int z = 1; z <= 3; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        for (int x = 1; x <= 4; x++) {
            h.setBlock(new BlockPos(x, 2, 1), Blocks.OAK_LOG);
        }
        selectCuboid(h, p, new BlockPos(1, 1, 1), new BlockPos(4, 2, 3));
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        var stats = WorldEditRegionOps.measure(h.getLevel(), sel);
        h.assertTrue(stats.width() == 4 && stats.height() == 2 && stats.depth() == 3
            && stats.totalBlocks() == 24 && stats.nonAirBlocks() == 16, "unexpected measure stats: " + stats);
        var dist = WorldEditRegionOps.distribution(h.getLevel(), sel);
        h.assertTrue(dist.size() == 3
            && dist.get(0).blockId().equals(ResourceLocation.withDefaultNamespace("stone")) && dist.get(0).count() == 12
            && dist.get(1).blockId().equals(ResourceLocation.withDefaultNamespace("air")) && dist.get(1).count() == 8
            && dist.get(2).blockId().equals(ResourceLocation.withDefaultNamespace("oak_log")) && dist.get(2).count() == 4,
            "unexpected distribution: " + dist);

        p.messages.clear();
        h.assertTrue(run(p, "we sel size") == 1 && run(p, "we size") == 1, "size commands failed");
        h.assertTrue(p.messages.stream().filter(m -> m.contains("4x2x3") && m.contains("24 blocks (16 non-air)")).count() == 2,
            "size output mismatch: " + p.messages);

        p.messages.clear();
        h.assertTrue(run(p, "we count stone") == 1 && run(p, "we count #minecraft:logs") == 1
            && run(p, "we count diamond_block") == 1, "count commands failed");
        h.assertTrue(p.messages.contains("Counted 12 matching blocks.")
            && p.messages.contains("Counted 4 matching blocks.")
            && p.messages.contains("Counted 0 matching blocks."), "count output mismatch: " + p.messages);

        p.messages.clear();
        h.assertTrue(run(p, "we distr") == 1, "distr failed");
        h.assertTrue(p.messages.stream().anyMatch(m -> m.contains("minecraft:stone") && m.contains("(12)"))
            && p.messages.stream().anyMatch(m -> m.contains("minecraft:oak_log") && m.contains("(4)")),
            "distr output mismatch: " + p.messages);

        p.messages.clear();
        h.assertTrue(run(p, "we distr --top 2") == 1, "distr --top 2 failed");
        h.assertTrue(p.messages.stream().anyMatch(m -> m.contains("... and 1 more.")),
            "distr --top 2 did not report truncation: " + p.messages);

        // Poly selection: measure and count stay strictly inside the triangle, smaller than bounding box
        sel.clear();
        sel.setMode(SelectionMode.POLY);
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(1, 1, 1)));
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(4, 1, 1)));
        sel.getPoly().addPoint(h.absolutePos(new BlockPos(1, 1, 4)));
        sel.getPoly().close();
        var polyStats = WorldEditRegionOps.measure(h.getLevel(), sel);
        h.assertTrue(polyStats.totalBlocks() > 0 && polyStats.totalBlocks() < 16,
            "poly selection measure should count only interior cells (< 16), got " + polyStats);

        // Extreme coordinate guard: y == Integer.MAX_VALUE stays outside build height (no chunk load) and must not loop
        var extreme = new SelectionState();
        extreme.setMode(SelectionMode.CUBOID);
        var maxCorner = new BlockPos(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        extreme.getCuboid().setPos1(maxCorner);
        extreme.getCuboid().setPos2(maxCorner);
        var extremeStats = WorldEditRegionOps.measure(h.getLevel(), extreme);
        h.assertTrue(extremeStats.width() == 1 && extremeStats.height() == 1 && extremeStats.depth() == 1
            && extremeStats.totalBlocks() == 1 && extremeStats.nonAirBlocks() == 0,
            "extreme measure mismatch: " + extremeStats);
        h.assertTrue(WorldEditRegionOps.count(h.getLevel(), extreme, BlockMask.ANY) == 1,
            "extreme count mismatch");
        var extremeDist = WorldEditRegionOps.distribution(h.getLevel(), extreme);
        h.assertTrue(extremeDist.size() == 1 && extremeDist.get(0).count() == 1,
            "extreme distribution mismatch: " + extremeDist);
        h.succeed();
    }

    /** #397: center placement handles odd, even, mixed and negative coordinates and undo restores chests safely. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void centerPlacesExactBlocksForOddEvenNegativeCoordsAndUndoesChests(GameTestHelper h) throws Exception {
        var maxCorner = new BlockPos(Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE);
        var minCorner = new BlockPos(Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE);
        h.assertTrue(WorldEditRegionOps.centerCells(maxCorner, maxCorner).equals(List.of(maxCorner)),
            "Integer.MAX_VALUE centerCells mismatch");
        h.assertTrue(WorldEditRegionOps.centerCells(minCorner, minCorner).equals(List.of(minCorner)),
            "Integer.MIN_VALUE centerCells mismatch");
        h.assertTrue(new HashSet<>(WorldEditRegionOps.centerCells(new BlockPos(0, 0, 0), new BlockPos(4, 4, 4)))
            .equals(Set.of(new BlockPos(2, 2, 2))), "odd center mismatch");
        var evenExpected = new HashSet<BlockPos>();
        for (var pos : BlockPos.betweenClosed(1, 1, 1, 2, 2, 2)) evenExpected.add(pos.immutable());
        h.assertTrue(new HashSet<>(WorldEditRegionOps.centerCells(new BlockPos(0, 0, 0), new BlockPos(3, 3, 3)))
            .equals(evenExpected), "even center mismatch");
        h.assertTrue(new HashSet<>(WorldEditRegionOps.centerCells(new BlockPos(0, 0, 0), new BlockPos(4, 3, 2)))
            .equals(Set.of(new BlockPos(2, 1, 1), new BlockPos(2, 2, 1))), "mixed parity center mismatch");
        var negExpected = new HashSet<BlockPos>();
        for (var pos : BlockPos.betweenClosed(-3, -3, -3, -2, -3, -2)) negExpected.add(pos.immutable());
        h.assertTrue(new HashSet<>(WorldEditRegionOps.centerCells(new BlockPos(-4, -5, -4), new BlockPos(-1, -1, -1)))
            .equals(negExpected), "negative center mismatch");

        var p = editor(h, "CenterBuilder");
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));
        // Odd 5x3x5 box with a chest at its exact center (3, 2, 3)
        var chestLocal = new BlockPos(3, 2, 3);
        h.setBlock(chestLocal, Blocks.CHEST);
        var chest = (ChestBlockEntity) h.getBlockEntity(chestLocal);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 7));
        selectCuboid(h, p, new BlockPos(1, 1, 1), new BlockPos(5, 3, 5));
        h.assertTrue(run(p, "we center gold_block") == 1, "odd center command failed");
        h.assertTrue(h.getBlockState(chestLocal).is(Blocks.GOLD_BLOCK), "gold block not placed at center");
        var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class,
            AABB.encapsulatingFullBlocks(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(7, 6, 7))));
        h.assertTrue(dropped.isEmpty(), "center spilled chest items: " + dropped.size());
        h.assertTrue(run(p, "we undo") == 1, "undo center failed");
        var restored = h.getBlockEntity(chestLocal);
        h.assertTrue(restored instanceof ChestBlockEntity r
            && r.getItem(0).is(Items.DIAMOND) && r.getItem(0).getCount() == 7,
            "undo did not restore chest contents");

        // Even 4x2x4 box: 8 center blocks placed and undone
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));
        selectCuboid(h, p, new BlockPos(1, 1, 1), new BlockPos(4, 2, 4));
        h.assertTrue(run(p, "we center diamond_block") == 1, "even center command failed");
        int count = 0;
        for (var pos : BlockPos.betweenClosed(1, 1, 1, 4, 2, 4)) {
            boolean isCenter = (pos.getX() == 2 || pos.getX() == 3) && (pos.getZ() == 2 || pos.getZ() == 3);
            h.assertTrue(h.getBlockState(pos).is(Blocks.DIAMOND_BLOCK) == isCenter, "wrong even center block at " + pos);
            if (isCenter) count++;
        }
        h.assertTrue(count == 8, "expected 8 even center blocks, got " + count);
        h.assertTrue(run(p, "we undo") == 1, "undo even center failed");
        for (var pos : BlockPos.betweenClosed(1, 1, 1, 4, 2, 4)) {
            h.assertTrue(h.getBlockState(pos).isAir(), "undo left even center block at " + pos);
        }
        h.succeed();
    }

    /** #397: new selection and region commands enforce worldEdit.maxBlocks and wand access. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void selectionAndRegionCommandsRespectLimitsAndWandAccess(GameTestHelper h) throws Exception {
        var p = editor(h, "SelLimitChecker");
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        sel.clear();
        sel.setMode(SelectionMode.CUBOID);
        sel.getCuboid().setPos1(h.absolutePos(new BlockPos(0, 0, 0)));
        sel.getCuboid().setPos2(h.absolutePos(new BlockPos(200, 200, 200)));

        for (var cmd : List.of("we sel size", "we size", "we count stone", "we distr", "we center stone")) {
            h.assertTrue(run(p, cmd) == 0, "oversized selection command was allowed: " + cmd);
        }
        h.assertTrue(WorldEditLimits.volume(
                new BlockPos(-30_000_000, -2048, -30_000_000),
                new BlockPos(29_999_999, 2047, 29_999_999)) == Long.MAX_VALUE,
            "WorldEditLimits.volume overflowed instead of saturating");

        // Fully unloaded shifted selection: commands return 0 and direct ops throw without loading chunks
        selectCuboid(h, p, new BlockPos(1, 1, 1), new BlockPos(1, 1, 1));
        h.assertTrue(run(p, "we sel shift 100000 east") == 1, "shift to unloaded chunk failed");
        h.assertTrue(!h.getLevel().hasChunkAt(sel.getMin()), "shifted test chunk unexpectedly loaded");
        for (var cmd : List.of("we sel size", "we size", "we count stone", "we distr", "we center stone")) {
            h.assertTrue(run(p, cmd) == 0, "unloaded selection command was allowed: " + cmd);
        }
        h.assertTrue(!h.getLevel().hasChunkAt(sel.getMin()), "selection command loaded unloaded chunk");
        var stonePattern = WorldEditPatternParser.parsePattern("stone");
        for (Runnable directCall : List.<Runnable>of(
                () -> WorldEditRegionOps.measure(h.getLevel(), sel),
                () -> WorldEditRegionOps.count(h.getLevel(), sel, BlockMask.ANY),
                () -> WorldEditRegionOps.distribution(h.getLevel(), sel),
                () -> WorldEditRegionOps.center(h.getLevel(), sel, stonePattern, h.getLevel().getRandom()))) {
            boolean threw = false;
            try {
                directCall.run();
            } catch (IllegalStateException expected) {
                threw = true;
            }
            h.assertTrue(threw, "direct WorldEditRegionOps call accepted unloaded selection");
        }
        h.assertTrue(!h.getLevel().hasChunkAt(sel.getMin()), "direct WorldEditRegionOps call loaded unloaded chunk");

        // Partially unloaded expanded selection within maxBlocks: must reject without loading chunks
        selectCuboid(h, p, new BlockPos(1, 1, 1), new BlockPos(1, 1, 1));
        h.assertTrue(run(p, "we sel expand 100000 east") == 1, "expand into unloaded chunk failed");
        h.assertTrue(!h.getLevel().hasChunkAt(sel.getMax()), "expanded test far chunk unexpectedly loaded");
        for (var cmd : List.of("we size", "we count stone", "we distr", "we center stone")) {
            h.assertTrue(run(p, cmd) == 0, "partially unloaded selection command was allowed: " + cmd);
        }
        h.assertTrue(!h.getLevel().hasChunkAt(sel.getMax()), "partially unloaded command loaded far chunk");

        var noWand = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoWandSel"));
        var stand = h.absolutePos(new BlockPos(0, 1, 0));
        noWand.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        for (var cmd : List.of(
                "we sel contract 1", "we sel shift 1 east", "we sel inset 1", "we sel outset 1",
                "we sel size", "we size", "we count stone", "we distr", "we center stone")) {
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
