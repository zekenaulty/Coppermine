package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.common.selection.SelectionMode;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.WorldEditTerrainOps;
import dev.zythis.coppermine.worldedit.server.pattern.WorldEditPatternParser;
import java.util.ArrayList;
import java.util.List;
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
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #397: fill, fillr, drain, and region-wide smooth commands. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorldEditTerrainGameTests {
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

    private static String coords(BlockPos pos) {
        return pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private static void selectCuboid(GameTestHelper h, ServerPlayer p, BlockPos localA, BlockPos localB) {
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        sel.clear();
        sel.setMode(SelectionMode.CUBOID);
        sel.getCuboid().setPos1(h.absolutePos(localA));
        sel.getCuboid().setPos2(h.absolutePos(localB));
    }

    /** #397: fill stops at overhangs, fillr enters overhangs, both preserve containers and undo cleanly. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void fillAndRecursiveFillRespectRadiusDepthOverhangsAndUndo(GameTestHelper h) throws Exception {
        var p = editor(h, "FillTester");
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        // Enclosed stone pit x in [2..5], z in [2..5], y in [1..3]
        for (int y = 1; y <= 3; y++) {
            for (int x = 1; x <= 6; x++) {
                h.setBlock(new BlockPos(x, y, 1), Blocks.STONE);
                h.setBlock(new BlockPos(x, y, 6), Blocks.STONE);
            }
            for (int z = 2; z <= 5; z++) {
                h.setBlock(new BlockPos(1, y, z), Blocks.STONE);
                h.setBlock(new BlockPos(6, y, z), Blocks.STONE);
            }
        }
        // Overhang shelf at y=3 over x in [4..5], leaving cavity at y in [1..2] beneath it
        for (int x = 4; x <= 5; x++) {
            for (int z = 2; z <= 5; z++) {
                h.setBlock(new BlockPos(x, 3, z), Blocks.STONE);
            }
        }
        var chestLocal = new BlockPos(2, 1, 2);
        h.setBlock(chestLocal, Blocks.CHEST);
        ((ChestBlockEntity) h.getBlockEntity(chestLocal)).setItem(0, new ItemStack(Items.DIAMOND, 4));

        var originAbs = h.absolutePos(new BlockPos(2, 3, 4));
        h.assertTrue(run(p, "we fill cobblestone 4 3 --at " + coords(originAbs)) == 1, "we fill failed");
        h.assertTrue(h.getBlockState(new BlockPos(2, 3, 4)).is(Blocks.COBBLESTONE), "origin not filled");
        h.assertTrue(h.getBlockState(new BlockPos(3, 1, 4)).is(Blocks.COBBLESTONE), "open pit bottom not filled");
        h.assertTrue(h.getBlockState(new BlockPos(4, 2, 4)).isAir(), "fill entered overhang cavity");
        h.assertTrue(h.getBlockState(new BlockPos(5, 1, 5)).isAir(), "fill entered deep overhang cavity");
        h.assertTrue(h.getBlockState(new BlockPos(2, 4, 4)).isAir(), "fill rose above origin Y");
        var chestAfterFill = h.getBlockEntity(chestLocal);
        h.assertTrue(chestAfterFill instanceof ChestBlockEntity c
            && c.getItem(0).is(Items.DIAMOND) && c.getItem(0).getCount() == 4, "fill damaged chest");
        h.assertTrue(run(p, "we undo") == 1, "undo fill failed");
        h.assertTrue(h.getBlockState(new BlockPos(2, 3, 4)).isAir()
            && h.getBlockState(new BlockPos(3, 1, 4)).isAir(), "undo fill did not restore air");

        // Recursive fill enters cavity beneath overhang, still keeps above origin air and preserves chest
        h.assertTrue(run(p, "we fillr cobblestone 4 --at " + coords(originAbs) + " 3") == 1, "we fillr failed");
        h.assertTrue(h.getBlockState(new BlockPos(2, 3, 4)).is(Blocks.COBBLESTONE), "fillr missed origin");
        h.assertTrue(h.getBlockState(new BlockPos(4, 2, 4)).is(Blocks.COBBLESTONE), "fillr missed cavity");
        h.assertTrue(h.getBlockState(new BlockPos(5, 1, 5)).is(Blocks.COBBLESTONE), "fillr missed far cavity");
        h.assertTrue(h.getBlockState(new BlockPos(4, 3, 4)).is(Blocks.STONE), "fillr overwrote overhang");
        h.assertTrue(h.getBlockState(new BlockPos(2, 4, 4)).isAir(), "fillr rose above origin Y");
        var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class,
            AABB.encapsulatingFullBlocks(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(7, 6, 7))));
        h.assertTrue(dropped.isEmpty(), "fill/fillr spilled chest items: " + dropped.size());
        var chestAfterFillr = h.getBlockEntity(chestLocal);
        h.assertTrue(chestAfterFillr instanceof ChestBlockEntity c
            && c.getItem(0).is(Items.DIAMOND) && c.getItem(0).getCount() == 4, "fillr damaged chest");
        h.assertTrue(run(p, "we undo") == 1, "undo fillr failed");
        h.assertTrue(h.getBlockState(new BlockPos(2, 3, 4)).isAir()
            && h.getBlockState(new BlockPos(4, 2, 4)).isAir()
            && h.getBlockState(new BlockPos(5, 1, 5)).isAir(), "undo fillr did not restore air");
        h.succeed();
    }

    /** #397: drain clears connected water/lava and optional waterlogged states while conserving chest items. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void drainRemovesWaterLavaAndOptionalWaterloggedWithChestConservationAndUndo(GameTestHelper h) throws Exception {
        var p = editor(h, "DrainTester");
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        // Stone floor and walls separating water basin (x=2..3) from lava pocket (x=5)
        for (int x = 1; x <= 6; x++) {
            for (int z = 1; z <= 5; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
            }
        }
        for (int x = 1; x <= 6; x++) {
            h.setBlock(new BlockPos(x, 2, 1), Blocks.STONE);
            h.setBlock(new BlockPos(x, 2, 5), Blocks.STONE);
        }
        for (int z = 2; z <= 4; z++) {
            h.setBlock(new BlockPos(1, 2, z), Blocks.STONE);
            h.setBlock(new BlockPos(4, 2, z), Blocks.STONE);
            h.setBlock(new BlockPos(6, 2, z), Blocks.STONE);
        }

        // Water basin: connected water along x=2 with seagrass, waterlogged stair, and waterlogged chest on x=3
        h.setBlock(new BlockPos(2, 2, 2), Blocks.WATER);
        h.setBlock(new BlockPos(2, 2, 3), Blocks.WATER);
        h.setBlock(new BlockPos(2, 2, 4), Blocks.WATER);
        h.setBlock(new BlockPos(3, 2, 4), Blocks.SEAGRASS);
        var stairLocal = new BlockPos(3, 2, 2);
        h.setBlock(stairLocal, Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        var chestLocal = new BlockPos(3, 2, 3);
        h.setBlock(chestLocal, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true));
        ((ChestBlockEntity) h.getBlockEntity(chestLocal)).setItem(0, new ItemStack(Items.DIAMOND, 5));

        // Lava pocket
        for (int z = 2; z <= 4; z++) {
            h.setBlock(new BlockPos(5, 2, z), Blocks.LAVA);
        }

        var waterOrigin = h.absolutePos(new BlockPos(2, 2, 2));
        // Standard drain: removes water only, keeps waterlogged, seagrass, chest contents, and lava
        h.assertTrue(run(p, "we drain 5 --at " + coords(waterOrigin)) == 1, "we drain failed");
        h.assertTrue(h.getBlockState(new BlockPos(2, 2, 2)).isAir()
            && h.getBlockState(new BlockPos(2, 2, 3)).isAir()
            && h.getBlockState(new BlockPos(2, 2, 4)).isAir(), "water not drained");
        h.assertTrue(h.getBlockState(new BlockPos(3, 2, 4)).is(Blocks.SEAGRASS), "seagrass removed without --waterlogged");
        h.assertTrue(h.getBlockState(stairLocal).getValue(BlockStateProperties.WATERLOGGED),
            "stair un-waterlogged without --waterlogged");
        h.assertTrue(h.getBlockState(chestLocal).getValue(BlockStateProperties.WATERLOGGED),
            "chest un-waterlogged without --waterlogged");
        h.assertTrue(h.getBlockState(new BlockPos(5, 2, 3)).is(Blocks.LAVA), "lava drained across stone wall");
        h.assertTrue(run(p, "we undo") == 1, "undo drain failed");
        h.assertTrue(h.getBlockState(new BlockPos(2, 2, 2)).is(Blocks.WATER), "undo did not restore water");

        // Drain with --waterlogged: clears water, seagrass, and waterlogged flags while preserving chest diamonds
        h.assertTrue(run(p, "we drain 5 --waterlogged --at " + coords(waterOrigin)) == 1, "we drain --waterlogged failed");
        h.assertTrue(h.getBlockState(new BlockPos(2, 2, 2)).isAir()
            && h.getBlockState(new BlockPos(2, 2, 3)).isAir()
            && h.getBlockState(new BlockPos(2, 2, 4)).isAir()
            && h.getBlockState(new BlockPos(3, 2, 4)).isAir(), "water or seagrass not drained");
        h.assertTrue(h.getBlockState(stairLocal).is(Blocks.OAK_STAIRS)
            && !h.getBlockState(stairLocal).getValue(BlockStateProperties.WATERLOGGED),
            "stair still waterlogged");
        h.assertTrue(h.getBlockState(chestLocal).is(Blocks.CHEST)
            && !h.getBlockState(chestLocal).getValue(BlockStateProperties.WATERLOGGED),
            "chest still waterlogged");
        var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class,
            AABB.encapsulatingFullBlocks(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(7, 6, 7))));
        h.assertTrue(dropped.isEmpty(), "drain spilled chest items: " + dropped.size());
        var chestAfter = h.getBlockEntity(chestLocal);
        h.assertTrue(chestAfter instanceof ChestBlockEntity c
            && c.getItem(0).is(Items.DIAMOND) && c.getItem(0).getCount() == 5,
            "drain --waterlogged lost chest diamonds");
        h.assertTrue(h.getBlockState(new BlockPos(5, 2, 3)).is(Blocks.LAVA), "lava drained across stone wall");

        // Undo restores water, seagrass, and waterlogged chest with diamonds
        h.assertTrue(run(p, "we undo") == 1, "undo drain --waterlogged failed");
        h.assertTrue(h.getBlockState(new BlockPos(2, 2, 2)).is(Blocks.WATER)
            && h.getBlockState(new BlockPos(2, 2, 3)).is(Blocks.WATER)
            && h.getBlockState(new BlockPos(2, 2, 4)).is(Blocks.WATER)
            && h.getBlockState(new BlockPos(3, 2, 4)).is(Blocks.SEAGRASS)
            && h.getBlockState(stairLocal).getValue(BlockStateProperties.WATERLOGGED)
            && h.getBlockState(chestLocal).getValue(BlockStateProperties.WATERLOGGED),
            "undo drain --waterlogged did not restore fluid/waterlogged states");
        var chestRestored = h.getBlockEntity(chestLocal);
        h.assertTrue(chestRestored instanceof ChestBlockEntity c
            && c.getItem(0).is(Items.DIAMOND) && c.getItem(0).getCount() == 5,
            "undo drain --waterlogged lost chest diamonds");

        // Drain lava from adjacent air block using --at ... --waterlogged flag order
        var lavaAdjacent = h.absolutePos(new BlockPos(5, 3, 3));
        h.assertTrue(run(p, "we drain 5 --at " + coords(lavaAdjacent) + " --waterlogged") == 1,
            "drain lava from adjacent air failed");
        for (int z = 2; z <= 4; z++) {
            h.assertTrue(h.getBlockState(new BlockPos(5, 2, z)).isAir(), "lava block not drained at z=" + z);
        }
        h.assertTrue(h.getBlockState(new BlockPos(2, 2, 2)).is(Blocks.WATER), "draining lava disturbed water basin");
        h.succeed();
    }

    /** #397: region smooth flattens a terrain spike, respects --mask, protects chests, and undoes cleanly. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void regionSmoothFlattensSpikeRespectsMaskProtectsChestsAndUndoes(GameTestHelper h) throws Exception {
        var p = editor(h, "SmoothTester");
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        for (int x = 1; x <= 5; x++) {
            for (int z = 1; z <= 5; z++) {
                h.setBlock(new BlockPos(x, 1, z), Blocks.DIRT);
                h.setBlock(new BlockPos(x, 2, z), Blocks.GRASS_BLOCK);
            }
        }
        h.setBlock(new BlockPos(3, 2, 3), Blocks.DIRT);
        h.setBlock(new BlockPos(3, 3, 3), Blocks.DIRT);
        h.setBlock(new BlockPos(3, 4, 3), Blocks.DIRT);
        h.setBlock(new BlockPos(3, 5, 3), Blocks.GRASS_BLOCK);

        // Raised mound containing a buried log outside (3, *, 3)'s 3x3 neighborhood
        h.setBlock(new BlockPos(5, 2, 5), Blocks.DIRT);
        h.setBlock(new BlockPos(5, 3, 5), Blocks.OAK_LOG);
        h.setBlock(new BlockPos(5, 4, 5), Blocks.DIRT);
        h.setBlock(new BlockPos(5, 5, 5), Blocks.GRASS_BLOCK);

        var chestLocal = new BlockPos(1, 3, 1);
        h.setBlock(chestLocal, Blocks.CHEST);
        ((ChestBlockEntity) h.getBlockEntity(chestLocal)).setItem(0, new ItemStack(Items.EMERALD, 3));

        selectCuboid(h, p, new BlockPos(1, 1, 1), new BlockPos(5, 5, 5));

        // Mask excludes grass_block in both flag orders
        h.assertTrue(run(p, "we smooth 2 --mask stone") == 0, "masked smooth should change 0 blocks");
        h.assertTrue(run(p, "we smooth --mask stone 2") == 0, "flag-first masked smooth should change 0 blocks");
        h.assertTrue(h.getBlockState(new BlockPos(3, 5, 3)).is(Blocks.GRASS_BLOCK), "masked smooth modified spike");

        // Unmasked smooth lowers the spike while preserving the buried log and chest
        h.assertTrue(run(p, "we smooth 2") == 1, "we smooth 2 failed");
        h.assertTrue(h.getBlockState(new BlockPos(3, 5, 3)).isAir(), "smooth did not lower spike top");
        h.assertTrue(h.getBlockState(new BlockPos(3, 2, 3)).is(Blocks.GRASS_BLOCK), "smoothed center surface not grass");
        h.assertTrue(h.getBlockState(new BlockPos(5, 3, 5)).is(Blocks.OAK_LOG)
            && h.getBlockState(new BlockPos(5, 5, 5)).is(Blocks.GRASS_BLOCK),
            "smooth modified column containing a buried log");
        var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class,
            AABB.encapsulatingFullBlocks(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(7, 6, 7))));
        h.assertTrue(dropped.isEmpty(), "smooth spilled chest items: " + dropped.size());
        var chestAfter = h.getBlockEntity(chestLocal);
        h.assertTrue(chestAfter instanceof ChestBlockEntity c
            && c.getItem(0).is(Items.EMERALD) && c.getItem(0).getCount() == 3,
            "smooth damaged chest");

        // Undo restores the spike
        h.assertTrue(run(p, "we undo") == 1, "undo smooth failed");
        h.assertTrue(h.getBlockState(new BlockPos(3, 5, 3)).is(Blocks.GRASS_BLOCK)
            && h.getBlockState(new BlockPos(3, 4, 3)).is(Blocks.DIRT),
            "undo smooth did not restore spike");
        h.succeed();
    }

    /** #397: fill, fillr, drain, and smooth enforce limits, reject unloaded chunks, and require the wand. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void terrainAndFluidCommandsRespectLimitsUnloadedChunksAndWandAccess(GameTestHelper h) throws Exception {
        var p = editor(h, "TerrainGuard");
        var sel = WorldEditServerState.getSelections().getOrCreate(p.getUUID());

        // Limit checks
        for (var cmd : List.of("we fill stone 1000 100", "we fillr stone 1000 100", "we drain 1000")) {
            h.assertTrue(run(p, cmd) == 0, "oversized terrain command was allowed: " + cmd);
        }
        sel.clear();
        sel.setMode(SelectionMode.CUBOID);
        sel.getCuboid().setPos1(h.absolutePos(new BlockPos(0, 0, 0)));
        sel.getCuboid().setPos2(h.absolutePos(new BlockPos(200, 200, 200)));
        h.assertTrue(run(p, "we smooth 1") == 0, "oversized smooth selection was allowed");

        // Unloaded chunk checks via build origin and direct API
        var farPos = new BlockPos(100_000, 1, 0);
        h.assertTrue(!h.getLevel().hasChunkAt(farPos), "far test chunk unexpectedly loaded");
        WorldEditServerState.setBuildOrigin(p.getUUID(), farPos);
        for (var cmd : List.of("we fill stone 3", "we fillr stone 3", "we drain 3")) {
            h.assertTrue(run(p, cmd) == 0, "unloaded terrain command was allowed: " + cmd);
        }
        var stonePattern = WorldEditPatternParser.parsePattern("stone");
        h.assertTrue(WorldEditTerrainOps.fill(h.getLevel(), farPos, stonePattern, 3, 2,
                h.getLevel().getRandom(), false).hitUnloadedChunk(), "direct fill did not report unloaded chunk");
        h.assertTrue(WorldEditTerrainOps.fill(h.getLevel(), farPos, stonePattern, 3, 2,
                h.getLevel().getRandom(), true).hitUnloadedChunk(), "direct fillr did not report unloaded chunk");
        h.assertTrue(WorldEditTerrainOps.drain(h.getLevel(), farPos, 3, false).hitUnloadedChunk(),
            "direct drain did not report unloaded chunk");
        h.assertTrue(!h.getLevel().hasChunkAt(farPos), "terrain/fluid command loaded unloaded chunk");

        selectCuboid(h, p, new BlockPos(1, 1, 1), new BlockPos(1, 1, 1));
        h.assertTrue(run(p, "we sel shift 100000 east") == 1, "shift to unloaded chunk failed");
        h.assertTrue(!h.getLevel().hasChunkAt(sel.getMin()), "shifted smooth chunk unexpectedly loaded");
        h.assertTrue(run(p, "we smooth") == 0, "unloaded smooth command was allowed");
        h.assertTrue(!h.getLevel().hasChunkAt(sel.getMin()), "smooth loaded unloaded chunk");

        // Wand access checks
        var noWand = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoWandTerrain"));
        var stand = h.absolutePos(new BlockPos(0, 1, 0));
        noWand.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        for (var cmd : List.of("we fill stone 2", "we fillr stone 2", "we drain 2", "we smooth")) {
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
