package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.zythis.coppermine.worldedit.common.WorldEditItems;
import dev.zythis.coppermine.worldedit.common.selection.SelectionMode;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #397: /we revolve clipboard around X, Y, and Z axes with facing rotation, NBT cloning, and preview updates. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class WorldEditRevolveGameTests {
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

    /** #397: Y-axis revolve rotates stair facings, clones chest NBT independently, updates preview, and undoes. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void revolveAroundYAxisTurnsFacingsPreservesChestsUpdatesPreviewAndUndoes(GameTestHelper h) throws Exception {
        var p = editor(h, "RevolveY");
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        // Spoke along +X from hub (3,1,3): stone, north-facing stair, chest with 3 diamonds; air row above
        h.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        h.setBlock(new BlockPos(4, 1, 3), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.NORTH));
        h.setBlock(new BlockPos(5, 1, 3), Blocks.CHEST);
        ((ChestBlockEntity) h.getBlockEntity(new BlockPos(5, 1, 3))).setItem(0, new ItemStack(Items.DIAMOND, 3));

        selectCuboid(h, p, new BlockPos(3, 1, 3), new BlockPos(5, 2, 3));
        h.assertTrue(run(p, "we pivot set selection_min") == 1, "pivot set failed");
        h.assertTrue(run(p, "we copy") == 1, "copy failed");
        h.assertTrue(run(p, "we revolve 4") == 1, "revolve 4 failed");

        var pasteAt = h.absolutePos(new BlockPos(3, 3, 3));
        h.assertTrue(run(p, "we paste --skipAir --at " + coords(pasteAt)) == 1, "paste revolved failed");

        // Verify all 4 stairs rotated NORTH -> EAST -> SOUTH -> WEST
        h.assertTrue(h.getBlockState(new BlockPos(4, 3, 3)).getValue(StairBlock.FACING) == Direction.NORTH, "0deg stair facing");
        h.assertTrue(h.getBlockState(new BlockPos(3, 3, 4)).getValue(StairBlock.FACING) == Direction.EAST, "90deg stair facing");
        h.assertTrue(h.getBlockState(new BlockPos(2, 3, 3)).getValue(StairBlock.FACING) == Direction.SOUTH, "180deg stair facing");
        h.assertTrue(h.getBlockState(new BlockPos(3, 3, 2)).getValue(StairBlock.FACING) == Direction.WEST, "270deg stair facing");

        // Verify all 4 chests hold 3 diamonds with independent NBT
        var chestLocals = List.of(
            new BlockPos(5, 3, 3), new BlockPos(3, 3, 5), new BlockPos(1, 3, 3), new BlockPos(3, 3, 1));
        for (var pos : chestLocals) {
            var be = h.getBlockEntity(pos);
            h.assertTrue(be instanceof ChestBlockEntity c
                && c.getItem(0).is(Items.DIAMOND) && c.getItem(0).getCount() == 3,
                "revolved chest lost diamonds at " + pos);
        }
        ((ChestBlockEntity) h.getBlockEntity(chestLocals.get(0))).setItem(0, ItemStack.EMPTY);
        h.assertTrue(((ChestBlockEntity) h.getBlockEntity(chestLocals.get(1))).getItem(0).getCount() == 3,
            "revolved chests shared mutable NBT");

        var dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class,
            AABB.encapsulatingFullBlocks(h.absolutePos(new BlockPos(0, 0, 0)), h.absolutePos(new BlockPos(7, 6, 7))));
        h.assertTrue(dropped.isEmpty(), "revolve paste spilled items: " + dropped.size());

        h.assertTrue(run(p, "we undo") == 1, "undo revolved paste failed");
        for (var pos : chestLocals) {
            h.assertTrue(h.getBlockState(pos).isAir(), "undo did not clear revolved chest at " + pos);
        }

        // Live preview update: start preview, revolve 2 --angle 90, then confirm
        h.assertTrue(run(p, "we copy") == 1, "second copy failed");
        h.assertTrue(run(p, "we paste --preview --at " + coords(pasteAt)) == 1, "start preview failed");
        h.assertTrue(run(p, "we revolve 2 --angle 90") == 1, "revolve during preview failed");
        h.assertTrue(run(p, "we paste confirm") == 1, "confirm preview after revolve failed");
        h.assertTrue(h.getBlockState(new BlockPos(4, 3, 3)).is(Blocks.OAK_STAIRS)
            && h.getBlockState(new BlockPos(3, 3, 4)).is(Blocks.OAK_STAIRS)
            && h.getBlockState(new BlockPos(2, 3, 3)).isAir(),
            "preview confirm after revolve 2 --angle 90 placed wrong arms");
        h.succeed();
    }

    /** #397: partial angles, --skipAir flag orders, X and Z axes, and zero-angle rejection. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void revolveSupportsPartialAngleXAndZAxesAndSkipAir(GameTestHelper h) throws Exception {
        var p = editor(h, "RevolveAxes");
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));

        // Partial arc around Y with --skipAir and both flag orders
        h.setBlock(new BlockPos(3, 1, 3), Blocks.STONE);
        h.setBlock(new BlockPos(5, 1, 3), Blocks.GOLD_BLOCK);
        selectCuboid(h, p, new BlockPos(3, 1, 3), new BlockPos(5, 1, 3));
        h.assertTrue(run(p, "we pivot set selection_min") == 1, "pivot set failed");
        h.assertTrue(run(p, "we copy") == 1, "copy failed");
        h.assertTrue(run(p, "we revolve 4 --angle 0") == 0, "zero angle revolve should return 0");
        h.assertTrue(run(p, "we revolve 3 y --skipAir --angle 180") == 1, "partial Y revolve failed");
        var clip = WorldEditServerState.getClipboard(p.getUUID());
        h.assertTrue(clip.getBlocks().stream().noneMatch(b -> b.state().isAir()),
            "revolve --skipAir retained air blocks");

        var pasteAt = h.absolutePos(new BlockPos(3, 3, 3));
        h.assertTrue(run(p, "we paste --at " + coords(pasteAt)) == 1, "paste partial Y failed");
        h.assertTrue(h.getBlockState(new BlockPos(5, 3, 3)).is(Blocks.GOLD_BLOCK)
            && h.getBlockState(new BlockPos(3, 3, 5)).is(Blocks.GOLD_BLOCK)
            && h.getBlockState(new BlockPos(1, 3, 3)).is(Blocks.GOLD_BLOCK)
            && h.getBlockState(new BlockPos(3, 3, 1)).isAir(),
            "partial 180deg count-3 Y revolve placed wrong blocks");
        h.assertTrue(run(p, "we undo") == 1, "undo partial Y failed");

        // Vertical block at (3,3,3) offset (0,2,0) above pivot (3,1,3): test X and Z axis revolves
        clear(h, new BlockPos(0, 1, 0), new BlockPos(7, 5, 7));
        h.setBlock(new BlockPos(3, 3, 3), Blocks.IRON_BLOCK);
        selectCuboid(h, p, new BlockPos(3, 1, 3), new BlockPos(3, 3, 3));
        h.assertTrue(run(p, "we copy") == 1, "vertical copy failed");
        h.assertTrue(run(p, "we revolve 4 x") == 1, "X-axis revolve failed");
        h.assertTrue(run(p, "we paste --skipAir --at " + coords(pasteAt)) == 1, "paste X revolve failed");
        h.assertTrue(h.getBlockState(new BlockPos(3, 5, 3)).is(Blocks.IRON_BLOCK)
            && h.getBlockState(new BlockPos(3, 3, 5)).is(Blocks.IRON_BLOCK)
            && h.getBlockState(new BlockPos(3, 1, 3)).is(Blocks.IRON_BLOCK)
            && h.getBlockState(new BlockPos(3, 3, 1)).is(Blocks.IRON_BLOCK),
            "X-axis revolve did not fill YZ cross");
        h.assertTrue(run(p, "we undo") == 1, "undo X revolve failed");

        h.assertTrue(run(p, "we copy") == 1, "second vertical copy failed");
        h.assertTrue(run(p, "we revolve 4 z") == 1, "Z-axis revolve failed");
        h.assertTrue(run(p, "we paste --skipAir --at " + coords(pasteAt)) == 1, "paste Z revolve failed");
        h.assertTrue(h.getBlockState(new BlockPos(3, 5, 3)).is(Blocks.IRON_BLOCK)
            && h.getBlockState(new BlockPos(1, 3, 3)).is(Blocks.IRON_BLOCK)
            && h.getBlockState(new BlockPos(3, 1, 3)).is(Blocks.IRON_BLOCK)
            && h.getBlockState(new BlockPos(5, 3, 3)).is(Blocks.IRON_BLOCK),
            "Z-axis revolve did not fill XY cross");
        h.succeed();
    }

    /** #397: /we revolve rejects empty clipboard, oversized count, invalid axis, and wandless players. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void revolveEnforcesLimitsEmptyClipboardAndWandAccess(GameTestHelper h) throws Exception {
        var p = editor(h, "RevolveGuard");
        h.assertTrue(run(p, "we revolve 4") == 0, "empty clipboard revolve should return 0");

        selectCuboid(h, p, new BlockPos(1, 1, 1), new BlockPos(2, 2, 2));
        h.assertTrue(run(p, "we copy") == 1, "copy 2x2x2 failed");
        int before = WorldEditServerState.getClipboard(p.getUUID()).getBlockCount();
        h.assertTrue(run(p, "we revolve 500000") == 0, "oversized revolve should return 0");
        h.assertTrue(run(p, "we revolve 4 diagonal") == 0, "invalid axis should return 0");
        h.assertTrue(WorldEditServerState.getClipboard(p.getUUID()).getBlockCount() == before,
            "failed revolve mutated clipboard");

        var noWand = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "NoWandRevolve"));
        var stand = h.absolutePos(new BlockPos(0, 1, 0));
        noWand.moveTo(stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5);
        boolean rejected = false;
        try {
            run(noWand, "we revolve 4");
        } catch (CommandSyntaxException expected) {
            rejected = true;
        }
        h.assertTrue(rejected, "player without a WorldEdit Wand was allowed to run /we revolve");
        h.succeed();
    }
}
