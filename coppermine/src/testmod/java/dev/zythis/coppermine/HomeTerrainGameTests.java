package dev.zythis.coppermine;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HomeTerrainGameTests {
    @GameTest(template = "works_lot", batch = "home_terrain")
    public static void bothPastesAndTheReturnNeedSupportBeforeAMove(GameTestHelper h) {
        var level = h.getLevel();
        var owner = UUID.randomUUID();
        var home = h.absolutePos(new BlockPos(3, 5, 3));
        var target = home.east(16);
        var registry = HubContent.Registry.of(level.getServer());
        registry.register(owner, HubContent.Home.WILDS, home);
        level.setBlockAndUpdate(home, Blocks.GRAVEL.defaultBlockState());
        level.setBlockAndUpdate(home.below(), Blocks.IRON_ORE.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.COPPER_BLOCK.defaultBlockState());
        var distant = home.east(1_000_000);
        var chunks = level.getChunkSource();
        h.assertTrue(chunks.getChunkNow(distant.getX() >> 4, distant.getZ() >> 4) == null
                && HomeRelocation.move(level, owner, home, home, home, distant, null).orElse("").contains("loaded")
                && chunks.getChunkNow(distant.getX() >> 4, distant.getZ() >> 4) == null,
            "checking a missing footing loaded the destination");
        for (var support : List.of(Blocks.AIR, Blocks.WATER, Blocks.SAND)) {
            level.setBlockAndUpdate(target.below(), support.defaultBlockState());
            var reason = HomeRelocation.move(level, owner, home, home, home, target, null);
            h.assertTrue(reason.orElse("").contains("unsupported") && level.getBlockState(home).is(Blocks.GRAVEL)
                    && level.getBlockState(target).is(Blocks.COPPER_BLOCK)
                    && registry.get(owner, HubContent.Home.WILDS).pos().equals(home)
                    && !HomeRelocation.hasRecord(level.getServer(), owner), "unsafe move onto " + support + ": " + reason);
        }
        level.setBlockAndUpdate(target.below(2), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(home.below(), Blocks.AIR.defaultBlockState());
        // The forward swap now has support. Only restoring the original gravel would be dangerous.
        var failure = HomeRelocation.move(level, owner, home, home, home, target, null);
        h.assertTrue(failure.orElse("").contains("unsupported") && !HomeRelocation.hasRecord(level.getServer(), owner),
            "move left an unsafe return: " + failure);
        level.setBlockAndUpdate(home.below(), Blocks.IRON_ORE.defaultBlockState());
        var result = HomeRelocation.move(level, owner, home, home, home, target, null);
        h.assertTrue(result.isEmpty() && level.getBlockState(target).is(Blocks.GRAVEL)
                && HomeRelocation.revert(level, owner).isEmpty(), "supported stack or ore refused: " + result);
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "home_terrain")
    public static void escapedGravelCannotBeRestoredTwiceAndTheSameUndoCanBeRetried(GameTestHelper h) {
        var level = h.getLevel();
        var owner = UUID.randomUUID();
        var home = h.absolutePos(new BlockPos(3, 6, 3));
        var target = home.east(16);
        var registry = HubContent.Registry.of(level.getServer());
        registry.register(owner, HubContent.Home.WILDS, home);
        level.setBlockAndUpdate(home, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(home)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        level.setBlockAndUpdate(home.below(2), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.GRAVEL.defaultBlockState());
        var refusal = HomeRelocation.move(level, owner, home, home, home, target, null);
        h.assertTrue(refusal.orElse("").contains("unsupported") && stocked(level, home)
                && !HomeRelocation.hasRecord(level.getServer(), owner), "gravel could escape into the old plot");
        level.setBlockAndUpdate(home.below(), Blocks.STONE.defaultBlockState());
        var moved = HomeRelocation.move(level, owner, home, home, home, target, null);
        h.assertTrue(moved.isEmpty() && stocked(level, target), "supported move failed: " + moved);
        var undo = snapshot(level, owner);
        // Simulate an older move with no footing. Let native ticks take the gravel out of the recorded cell.
        level.setBlockAndUpdate(home.below(), Blocks.AIR.defaultBlockState());
        var bounds = HomeRelocation.box(home.below(2), target.above());
        h.startSequence().thenExecuteAfter(24, () -> {
            h.assertTrue(level.getBlockState(home.below()).is(Blocks.GRAVEL) && level.getBlockState(home).isAir(),
                "the gravel did not settle below the snapshot");
            var missing = HomeRelocation.revert(level, owner);
            h.assertTrue(missing.orElse("").contains("missing") && Arrays.equals(undo, snapshot(level, owner))
                    && level.getBlockState(home.below()).is(Blocks.GRAVEL) && stocked(level, target)
                    && registry.get(owner, HubContent.Home.WILDS).pos().equals(target), "lost or duplicated gravel: " + missing);
            // Put the same gravel back, then independently expose the clearing's return footing.
            level.setBlockAndUpdate(home.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(home, Blocks.GRAVEL.defaultBlockState());
            level.setBlockAndUpdate(target.below(), Blocks.WATER.defaultBlockState());
            var unsafe = HomeRelocation.revert(level, owner);
            h.assertTrue(unsafe.orElse("").contains("unsupported") && Arrays.equals(undo, snapshot(level, owner))
                    && level.getBlockState(home).is(Blocks.GRAVEL) && stocked(level, target), "unsafe undo: " + unsafe);
            level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
            h.assertTrue(HomeRelocation.revert(level, owner).isEmpty() && !HomeRelocation.hasRecord(level.getServer(), owner)
                    && HomeRelocation.revert(level, owner).isPresent(), "retry did not consume exactly one undo");
        }).thenExecuteAfter(12, () -> {
            h.assertTrue(stocked(level, home) && registry.get(owner, HubContent.Home.WILDS).pos().equals(home)
                    && level.getBlockState(target).is(Blocks.GRAVEL) && level.getBlockState(home.below()).is(Blocks.STONE)
                    && level.getEntitiesOfClass(ItemEntity.class, bounds).isEmpty()
                    && level.getEntitiesOfClass(FallingBlockEntity.class, bounds).isEmpty(), "cargo or gravel escaped on retry");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "home_terrain")
    public static void movingSandCannotCrossAnUndoInFlight(GameTestHelper h) {
        var level = h.getLevel();
        var owner = UUID.randomUUID();
        var home = h.absolutePos(new BlockPos(3, 4, 3));
        var target = home.east(16);
        HubContent.Registry.of(level.getServer()).register(owner, HubContent.Home.WILDS, home);
        level.setBlockAndUpdate(home.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(target.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(target.above(), Blocks.RED_SAND.defaultBlockState());
        var cap = HomeRelocation.move(level, owner, home, home, home, target, null);
        h.assertTrue(cap.orElse("").contains("unsupported") && level.getBlockState(target).is(Blocks.STONE),
            "a paste removed the support of sand above the recorded ceiling");
        level.setBlockAndUpdate(target.above(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(target, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(target.above(2), Blocks.SAND.defaultBlockState());
        var suspended = HomeRelocation.move(level, owner, home, home, home.above(2), target, null);
        h.assertTrue(suspended.orElse("").contains("unsupported"), "suspended sand was accepted");
        var sand = FallingBlockEntity.fall(level, target.above(2), Blocks.SAND.defaultBlockState());
        var blocked = HomeRelocation.move(level, owner, home, home, home.above(2), target, null);
        h.assertTrue(blocked.orElse("").contains("falling") && sand.isAlive()
                && !HomeRelocation.hasRecord(level.getServer(), owner), "move captured falling sand");
        h.startSequence().thenExecuteAfter(20, () -> {
            var moved = HomeRelocation.move(level, owner, home, home, home.above(2), target, null);
            h.assertTrue(moved.isEmpty() && level.getBlockState(home).is(Blocks.SAND), "settled sand refused: " + moved);
            var undo = snapshot(level, owner);
            var falling = FallingBlockEntity.fall(level, home, Blocks.SAND.defaultBlockState());
            var failure = HomeRelocation.revert(level, owner);
            h.assertTrue(failure.orElse("").contains("are falling") && falling.isAlive()
                    && Arrays.equals(undo, snapshot(level, owner)), "undo destroyed falling sand: " + failure);
        }).thenExecuteAfter(20, () -> {
            h.assertTrue(HomeRelocation.revert(level, owner).isEmpty() && level.getBlockState(home).isAir()
                    && level.getBlockState(target).is(Blocks.SAND), "resting sand did not return");
        }).thenSucceed();
    }

    private static boolean stocked(ServerLevel level, BlockPos at) {
        return level.getBlockEntity(at) instanceof ChestBlockEntity chest && chest.getItem(0).is(Items.DIAMOND)
            && chest.getItem(0).getCount() == 7;
    }

    private static byte[] snapshot(ServerLevel level, UUID owner) {
        try {
            return Files.readAllBytes(HomeRelocation.file(level.getServer(), owner));
        } catch (IOException failure) {
            throw new UncheckedIOException(failure);
        }
    }
}
