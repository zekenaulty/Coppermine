package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mycraft.copperline.worldedit.common.WorldEditItems;
import dev.mycraft.copperline.worldedit.server.WorldEditServerState;
import dev.mycraft.copperline.worldedit.server.brush.WorldEditBrushes;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** WorldEdit brushes: binding, strokes through the real right-click, surface paint, smoothing, trees and undo. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class BrushGameTests {
    /** A painter with the wand in the inventory and a stick in hand, looking straight down at {@code (4, 1, 4)}. */
    private static ServerPlayer painter(GameTestHelper h, String name) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        var at = h.absolutePos(new BlockPos(4, 5, 4));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 90);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        p.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        return p;
    }

    private static int run(ServerPlayer p, String command) throws CommandSyntaxException {
        return p.server.getCommands().getDispatcher().execute(command, p.createCommandSourceStack().withPermission(0));
    }

    private static void floor(GameTestHelper h, Block block) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) h.setBlock(new BlockPos(x, 1, z), block);
    }

    private static boolean rightClick(ServerPlayer p) {
        var event = new PlayerInteractEvent.RightClickItem(p, InteractionHand.MAIN_HAND);
        WorldEditBrushes.onRightClickItem(event);
        return event.isCanceled();
    }

    @GameTest(template = "test_room")
    public static void aBoundBrushStrokesWhereThePlayerLooksAndUndoes(GameTestHelper h) throws Exception {
        floor(h, Blocks.STONE);
        var p = painter(h, "SphereBrush");
        h.assertTrue(run(p, "worldedit brush sphere glass 1") == 1, "binding failed");
        h.assertTrue(rightClick(p), "the right-click was not taken by the brush");
        var target = h.absolutePos(new BlockPos(4, 1, 4));
        h.assertTrue(h.getLevel().getBlockState(target).is(Blocks.GLASS) && h.getLevel().getBlockState(target.above()).is(Blocks.GLASS),
            "the stroke missed the block in sight");
        h.assertTrue(run(p, "worldedit undo") == 1 && h.getLevel().getBlockState(target).is(Blocks.STONE)
            && h.getLevel().getBlockState(target.above()).isAir(), "undo did not restore the floor");

        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        h.assertTrue(run(p, "worldedit brush sphere glass 1") == 0, "the wand must keep selecting, not take a brush");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aBrushNeedsTheWandToStroke(GameTestHelper h) throws Exception {
        floor(h, Blocks.STONE);
        var p = painter(h, "WandlessBrush");
        h.assertTrue(run(p, "worldedit brush sphere glass 1") == 1, "binding failed");
        p.getInventory().clearOrCountMatchingItems(s -> s.is(WorldEditItems.WORLDEDIT_WAND.get()), -1, p.inventoryMenu.getCraftSlots());
        h.assertTrue(!rightClick(p) && h.getLevel().getBlockState(h.absolutePos(new BlockPos(4, 1, 4))).is(Blocks.STONE),
            "a brush stroked without the wand");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void paintOnlyRepaintsTheExposedSurface(GameTestHelper h) throws Exception {
        for (var rel : BlockPos.betweenClosed(new BlockPos(3, 2, 3), new BlockPos(5, 4, 5))) h.setBlock(rel, Blocks.STONE);
        var p = painter(h, "SurfacePainter");
        h.assertTrue(run(p, "worldedit brush paint gold_block 3") == 1, "binding failed");
        var binding = WorldEditBrushes.binding(p, Items.STICK);
        WorldEditBrushes.strokeAt(p, binding, h.absolutePos(new BlockPos(4, 3, 4)));
        h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(4, 3, 4))).is(Blocks.STONE), "the buried core was painted");
        h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(4, 4, 4))).is(Blocks.GOLD_BLOCK)
            && h.getLevel().getBlockState(h.absolutePos(new BlockPos(3, 3, 4))).is(Blocks.GOLD_BLOCK), "the skin was not painted");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void smoothingLowersASpikeAndKeepsItsTopBlock(GameTestHelper h) throws Exception {
        floor(h, Blocks.GRASS_BLOCK);
        for (int y = 2; y <= 5; y++) h.setBlock(new BlockPos(4, y, 4), y == 5 ? Blocks.GRASS_BLOCK : Blocks.DIRT);
        var p = painter(h, "Smoother");
        h.assertTrue(run(p, "worldedit brush smooth 3 3") == 1, "binding failed");
        WorldEditBrushes.strokeAt(p, WorldEditBrushes.binding(p, Items.STICK), h.absolutePos(new BlockPos(4, 2, 4)));
        int top = 1;
        for (int y = 1; y <= 5; y++) if (!h.getLevel().getBlockState(h.absolutePos(new BlockPos(4, y, 4))).isAir()) top = y;
        h.assertTrue(top < 5, "the spike was not lowered");
        h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(4, top, 4))).is(Blocks.GRASS_BLOCK), "the surface lost its grass");
        h.assertTrue(run(p, "worldedit undo") == 1 && h.getLevel().getBlockState(h.absolutePos(new BlockPos(4, 5, 4))).is(Blocks.GRASS_BLOCK),
            "undo did not restore the spike");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100, skyAccess = true)
    public static void aTreeGrowsWhereThePlayerLooksAndUndoes(GameTestHelper h) throws Exception {
        floor(h, Blocks.GRASS_BLOCK);
        var p = painter(h, "Arborist");
        p.moveTo(p.getX(), h.absolutePos(new BlockPos(0, 12, 0)).getY(), p.getZ(), 0, 90);
        h.assertTrue(run(p, "worldedit tree oak") == 1, "the oak did not grow");
        h.assertTrue(logs(h) > 0, "no trunk was placed");
        h.assertTrue(run(p, "worldedit undo") == 1 && logs(h) == 0, "undo left part of the tree");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100, skyAccess = true)
    public static void aForestFillsTheSelectionAndUndoesAsOneStep(GameTestHelper h) throws Exception {
        floor(h, Blocks.GRASS_BLOCK);
        var p = painter(h, "Forester");
        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        selection.clear();
        selection.getCuboid().setPos1(h.absolutePos(new BlockPos(1, 1, 1)));
        selection.getCuboid().setPos2(h.absolutePos(new BlockPos(6, 2, 6)));
        h.assertTrue(run(p, "worldedit forest birch 100") == 1, "the forest did not grow");
        h.assertTrue(logs(h) > 0, "no trunks were placed");
        h.assertTrue(run(p, "worldedit undo") == 1 && logs(h) == 0, "undo left part of the forest");
        h.succeed();
    }

    private static int logs(GameTestHelper h) {
        int n = 0;
        // Trunks stand on the room's own floor; the scan never reaches a neighbouring test.
        for (var at : BlockPos.betweenClosed(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(7, 24, 7))))
            if (h.getLevel().getBlockState(at).is(BlockTags.LOGS)) n++;
        return n;
    }
}
