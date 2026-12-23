package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #397: cut, masked copy, and pasting that skips air or keeps only masked blocks, with flags in any order. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorldEditClipboardGameTests {
    private static ServerPlayer editor(GameTestHelper h, String name) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        var at = h.absolutePos(new BlockPos(6, 2, 6));
        p.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        p.getInventory().add(new ItemStack(WorldEditItems.WORLDEDIT_WAND.get()));
        return p;
    }

    private static int run(ServerPlayer p, String command) throws CommandSyntaxException {
        return p.server.getCommands().getDispatcher().execute(command, p.createCommandSourceStack().withPermission(0));
    }

    /** A three-block row along X at y 2, starting at x 1 on row z. */
    private static void row(GameTestHelper h, int z, Block a, Block b, Block c) {
        h.setBlock(new BlockPos(1, 2, z), a);
        h.setBlock(new BlockPos(2, 2, z), b);
        h.setBlock(new BlockPos(3, 2, z), c);
    }

    private static void selectRow(GameTestHelper h, ServerPlayer p, int z) {
        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        selection.clear();
        selection.getCuboid().setPos1(h.absolutePos(new BlockPos(1, 2, z)));
        selection.getCuboid().setPos2(h.absolutePos(new BlockPos(3, 2, z)));
    }

    private static String at(GameTestHelper h, int z) {
        var pos = h.absolutePos(new BlockPos(1, 2, z));
        return "--at pos " + pos.getX() + " " + pos.getY() + " " + pos.getZ();
    }

    private static void expect(GameTestHelper h, int z, Block a, Block b, Block c, String what) {
        var found = new Block[3];
        for (int i = 0; i < 3; i++) found[i] = h.getBlockState(new BlockPos(1 + i, 2, z)).getBlock();
        h.assertTrue(found[0] == a && found[1] == b && found[2] == c, what + ": row " + z + " holds "
                + found[0] + ", " + found[1] + ", " + found[2] + "; expected " + a + ", " + b + ", " + c);
    }

    @GameTest(template = "test_room")
    public static void cutTakesAChestIntoTheClipboardWithoutSpillingAndOneUndoRestoresIt(GameTestHelper h) throws Exception {
        var p = editor(h, "Cutter");
        row(h, 1, Blocks.CHEST, Blocks.STONE, Blocks.OAK_PLANKS);
        var chest = h.absolutePos(new BlockPos(1, 2, 1));
        ((ChestBlockEntity) h.getLevel().getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        selectRow(h, p, 1);

        h.assertTrue(run(p, "worldedit cut") == 1, "cut failed");
        expect(h, 1, Blocks.AIR, Blocks.AIR, Blocks.AIR, "cut left blocks behind");
        var spilled = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(chest).inflate(4));
        h.assertTrue(spilled.isEmpty(), "cutting a chest spilled " + spilled.size() + " item entities");

        h.assertTrue(run(p, "worldedit paste " + at(h, 4)) == 1, "paste after cut failed");
        expect(h, 4, Blocks.CHEST, Blocks.STONE, Blocks.OAK_PLANKS, "the cut did not paste back whole");
        h.assertTrue(h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(1, 2, 4))) instanceof ChestBlockEntity pasted
                && pasted.getItem(0).is(Items.DIAMOND) && pasted.getItem(0).getCount() == 7, "the pasted chest lost its diamonds");

        h.assertTrue(run(p, "worldedit undo") == 1 && run(p, "worldedit undo") == 1, "undo failed");
        expect(h, 4, Blocks.AIR, Blocks.AIR, Blocks.AIR, "undo left the paste");
        expect(h, 1, Blocks.CHEST, Blocks.STONE, Blocks.OAK_PLANKS, "one undo did not restore the cut");
        h.assertTrue(h.getLevel().getBlockEntity(chest) instanceof ChestBlockEntity restored
                && restored.getItem(0).is(Items.DIAMOND) && restored.getItem(0).getCount() == 7,
                "undo should restore the chest and its seven diamonds");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void cutKeepsATorchOnItsSupportUntilBothAreTakenAndUndoRestoresBoth(GameTestHelper h) throws Exception {
        var p = editor(h, "Lamplighter");
        var support = new BlockPos(2, 2, 2);
        var torch = support.above();
        h.setBlock(support, Blocks.STONE);
        h.setBlock(torch, Blocks.TORCH);
        var selection = WorldEditServerState.getSelections().getOrCreate(p.getUUID());
        selection.clear();
        selection.getCuboid().setPos1(h.absolutePos(support));
        selection.getCuboid().setPos2(h.absolutePos(torch));

        h.assertTrue(run(p, "worldedit cut") == 1, "cut failed");
        h.assertTrue(h.getBlockState(support).isAir() && h.getBlockState(torch).isAir(), "the cut left a block behind");
        var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(h.absolutePos(torch)).inflate(4));
        h.assertTrue(dropped.isEmpty(), "the cut knocked the torch off and dropped " + dropped.size() + " items");

        var target = h.absolutePos(new BlockPos(5, 2, 2));
        h.assertTrue(run(p, "worldedit paste --at pos " + target.getX() + " " + target.getY() + " " + target.getZ()) == 1,
                "paste failed");
        h.assertTrue(h.getLevel().getBlockState(target).is(Blocks.STONE) && h.getLevel().getBlockState(target.above()).is(Blocks.TORCH),
                "the pasted cut lost its torch");

        h.assertTrue(run(p, "worldedit undo 2") == 1, "undo failed");
        h.assertTrue(h.getBlockState(support).is(Blocks.STONE) && h.getBlockState(torch).is(Blocks.TORCH),
                "undo restored " + h.getBlockState(support) + " under " + h.getBlockState(torch));
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aMaskedCutTakesOnlyMatchingBlocksAndLeavesItsPattern(GameTestHelper h) throws Exception {
        var p = editor(h, "Lumberjack");
        row(h, 1, Blocks.OAK_LOG, Blocks.STONE, Blocks.BIRCH_LOG);
        row(h, 3, Blocks.DIRT, Blocks.DIRT, Blocks.DIRT);
        row(h, 5, Blocks.DIRT, Blocks.DIRT, Blocks.DIRT);
        selectRow(h, p, 1);

        h.assertTrue(run(p, "worldedit cut --mask #minecraft:logs glass") == 1, "masked cut failed");
        expect(h, 1, Blocks.GLASS, Blocks.STONE, Blocks.GLASS, "a masked cut should replace only the logs");

        // The unmatched cell is air in the clipboard, as in upstream WorldEdit.
        h.assertTrue(run(p, "worldedit paste --skipAir " + at(h, 3)) == 1, "skip-air paste failed");
        expect(h, 3, Blocks.OAK_LOG, Blocks.DIRT, Blocks.BIRCH_LOG, "skipping air should leave the dirt between the logs");
        h.assertTrue(run(p, "worldedit paste " + at(h, 5)) == 1, "plain paste failed");
        expect(h, 5, Blocks.OAK_LOG, Blocks.AIR, Blocks.BIRCH_LOG, "a plain paste writes the clipboard's air");

        h.assertTrue(run(p, "worldedit undo 3") == 1, "undo failed");
        expect(h, 1, Blocks.OAK_LOG, Blocks.STONE, Blocks.BIRCH_LOG, "undo did not restore the masked cut");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void aMaskedCopyAndAPasteMaskKeepOnlyMatchingBlocks(GameTestHelper h) throws Exception {
        var p = editor(h, "Mason");
        row(h, 1, Blocks.STONE, Blocks.OAK_PLANKS, Blocks.COBBLESTONE);
        row(h, 3, Blocks.DIRT, Blocks.DIRT, Blocks.DIRT);
        row(h, 5, Blocks.DIRT, Blocks.DIRT, Blocks.DIRT);
        selectRow(h, p, 1);

        h.assertTrue(run(p, "worldedit copy --mask stone,cobblestone") == 1, "masked copy failed");
        expect(h, 1, Blocks.STONE, Blocks.OAK_PLANKS, Blocks.COBBLESTONE, "a copy must not change the world");
        h.assertTrue(run(p, "worldedit paste --skipAir " + at(h, 3)) == 1, "skip-air paste of a masked copy failed");
        expect(h, 3, Blocks.STONE, Blocks.DIRT, Blocks.COBBLESTONE, "a masked copy should carry only the masked blocks");

        h.assertTrue(run(p, "worldedit copy") == 1, "plain copy failed");
        h.assertTrue(run(p, "worldedit paste --mask oak_planks " + at(h, 5)) == 1, "masked paste failed");
        expect(h, 5, Blocks.DIRT, Blocks.OAK_PLANKS, Blocks.DIRT, "a paste mask should place only the planks");

        h.assertTrue(run(p, "worldedit paste --mask diamond_block " + at(h, 5)) == 0, "a paste with nothing to place reported success");
        expect(h, 5, Blocks.DIRT, Blocks.OAK_PLANKS, Blocks.DIRT, "an empty masked paste changed the world");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void pasteFlagsWorkInAnyOrderAndThePreviewShowsTheFilteredPaste(GameTestHelper h) throws Exception {
        var p = editor(h, "Planner");
        row(h, 1, Blocks.STONE, Blocks.AIR, Blocks.STONE);
        for (int z = 2; z <= 5; z++) row(h, z, Blocks.DIRT, Blocks.DIRT, Blocks.DIRT);
        selectRow(h, p, 1);
        h.assertTrue(run(p, "worldedit copy") == 1, "copy failed");

        h.assertTrue(run(p, "worldedit paste " + at(h, 2) + " --skipAir --preview") == 1, "flags after --at failed");
        var preview = WorldEditServerState.getPreview(p.getUUID());
        h.assertTrue(preview != null && preview.clipboard().getBlockCount() == 2,
                "the preview should hold the two stone blocks only: " + (preview == null ? null : preview.clipboard().getBlockCount()));
        expect(h, 2, Blocks.DIRT, Blocks.DIRT, Blocks.DIRT, "a preview changed the world");
        h.assertTrue(run(p, "worldedit paste confirm") == 1, "confirm failed");
        expect(h, 2, Blocks.STONE, Blocks.DIRT, Blocks.STONE, "the confirmed preview did not skip air");

        h.assertTrue(run(p, "worldedit paste --mask stone --skipAir " + at(h, 3)) == 1, "mask before skip-air failed");
        expect(h, 3, Blocks.STONE, Blocks.DIRT, Blocks.STONE, "mask and skip-air together");
        // Existing syntax is unchanged.
        h.assertTrue(run(p, "worldedit paste --preview " + at(h, 4)) == 1 && run(p, "worldedit paste cancel") == 1,
                "the existing preview syntax broke");
        expect(h, 4, Blocks.DIRT, Blocks.DIRT, Blocks.DIRT, "a canceled preview changed the world");
        h.assertTrue(run(p, "worldedit paste " + at(h, 5)) == 1, "the existing paste syntax broke");
        expect(h, 5, Blocks.STONE, Blocks.AIR, Blocks.STONE, "a plain paste should still write air");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void rotatingTheClipboardKeepsAFilteredPreviewFiltered(GameTestHelper h) throws Exception {
        var p = editor(h, "Turner");
        row(h, 1, Blocks.STONE, Blocks.AIR, Blocks.COBBLESTONE);
        row(h, 3, Blocks.DIRT, Blocks.DIRT, Blocks.DIRT);
        selectRow(h, p, 1);
        h.assertTrue(run(p, "worldedit copy") == 1, "copy failed");

        // The pivot is the row's west end, so a half turn lays the row out westward from the target.
        var target = h.absolutePos(new BlockPos(3, 2, 3));
        h.assertTrue(run(p, "worldedit paste --skipAir --preview --at pos " + target.getX() + " " + target.getY() + " "
                + target.getZ()) == 1, "filtered preview failed");
        h.assertTrue(run(p, "worldedit rotate 2") == 1, "rotate failed");
        var preview = WorldEditServerState.getPreview(p.getUUID());
        h.assertTrue(preview != null && preview.clipboard().getBlockCount() == 2,
                "a rotate brought the skipped air back into the preview: "
                        + (preview == null ? null : preview.clipboard().getBlockCount()));
        h.assertTrue(run(p, "worldedit paste confirm") == 1, "confirm failed");
        expect(h, 3, Blocks.COBBLESTONE, Blocks.DIRT, Blocks.STONE, "the turned, filtered paste");
        h.succeed();
    }
}
