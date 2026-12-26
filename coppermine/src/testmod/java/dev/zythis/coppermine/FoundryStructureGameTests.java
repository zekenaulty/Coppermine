package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class FoundryStructureGameTests {
    private static final Direction SOUTH = Direction.SOUTH;
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;

    /** One base hearth and a stopped shaft. No refinery, casting or pre-granted commissioning state. */
    static FoundryEntity build(ServerLevel level, BlockPos center, Direction front) {
        var brick = Blocks.STONE_BRICKS.defaultBlockState();
        var support = FoundryContent.SUPPORT.get().defaultBlockState();
        for (int side = -2; side <= 2; side++) {
            for (int depth = -1; depth <= 1; depth++) {
                var pos = center.relative(front.getCounterClockWise(), side).relative(front, depth);
                level.setBlockAndUpdate(pos.below(), pos.equals(center) ? SolarThermalContent.HEARTH.get().defaultBlockState() : brick);
                level.setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
                if (side == 0) continue;
                level.setBlockAndUpdate(pos, Math.abs(side) == 2 && depth == 0 ? support : brick);
            }
        }
        level.setBlockAndUpdate(center.relative(front), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(center.relative(front.getOpposite()), AllBlocks.SHAFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, front.getAxis()));
        level.setBlockAndUpdate(center, FoundryContent.FOUNDRY.get().defaultBlockState().setValue(FoundryBlock.FACING, front));
        return (FoundryEntity) level.getBlockEntity(center);
    }

    private static ServerPlayer operator(GameTestHelper h, BlockPos center) {
        var player = IntegratedKilnGameTests.actor(h, center);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        return player;
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void foundryEndsFollowAllFourFacingsAndForgetRemovedControllers(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(3, 2, 3));
        var player = operator(h, center);
        for (var front : Direction.Plane.HORIZONTAL) {
            var foundry = build(level, center, front);
            var left = switch (front) {
                case SOUTH -> center.west(2);
                case WEST -> center.north(2);
                case NORTH -> center.east(2);
                case EAST -> center.south(2);
                default -> throw new AssertionError(front);
            };
            var right = center.offset(center.subtract(left));
            h.assertTrue(FoundryStructure.controller(level, left) == null, "unformed inlet was live");
            h.assertTrue(foundry.form(player) && foundry.formed(), "could not form toward " + front);
            h.assertTrue(FoundryStructure.controller(level, left) == foundry && FoundryStructure.controller(level, right) == foundry,
                    "end did not resolve the formed controller toward " + front);
            player.setItemInHand(HAND, new ItemStack(Items.IRON_BLOCK, 4));
            h.assertTrue(!foundry.service(player, HAND, right) && player.getMainHandItem().getCount() == 4,
                    "the outlet admitted metal toward " + front);
            h.assertTrue(foundry.service(player, HAND, left) && player.getMainHandItem().isEmpty()
                    && foundry.charge().iron() == 4, "wrong input side toward " + front);
            h.assertTrue(foundry.service(player, HAND, left) && player.getMainHandItem().getCount() == 4,
                    "the inlet could not return the unused charge");
            level.removeBlock(center, false);
            h.assertTrue(!FoundryStructure.occupied(level, left) && !FoundryStructure.occupied(level, right)
                    && FoundryStructure.controller(level, left) == null && FoundryStructure.controller(level, right) == null
                    && !foundry.service(player, HAND, left) && player.getMainHandItem().getCount() == 4,
                    "a removed controller still served its footprint");
        }
        h.succeed();
    }

    private static void reject(GameTestHelper h, FoundryEntity foundry, ServerPlayer player, BlockPos pos, BlockState wrong) {
        var level = h.getLevel();
        var original = level.getBlockState(pos);
        level.setBlockAndUpdate(pos, wrong);
        var fault = FoundryStructure.check(level, foundry.getBlockPos(), foundry.front(), player.getUUID());
        h.assertTrue(fault != null && fault.pos().equals(pos), "expected the first fault at " + pos + ", got " + fault);
        h.assertTrue(!foundry.form(player) && !foundry.formed() && !foundry.charge().loaded()
                && player.getMainHandItem().getCount() == 4, "failed formation reserved a controller or stock");
        level.setBlockAndUpdate(pos, original);
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void foundryIdentifiesFaultsAndResumesOnlyWithACompleteFrame(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(3, 2, 3));
        var foundry = build(level, center, SOUTH);
        var player = operator(h, center);
        player.setItemInHand(HAND, new ItemStack(Items.IRON_BLOCK, 4));
        var air = Blocks.AIR.defaultBlockState();
        var obstruction = Blocks.GLASS.defaultBlockState();
        reject(h, foundry, player, center.west(2).north().below(), air);
        reject(h, foundry, player, center.below(), Blocks.MAGMA_BLOCK.defaultBlockState());
        reject(h, foundry, player, center.south(), obstruction);
        reject(h, foundry, player, center.above().east(2).north(), obstruction);
        reject(h, foundry, player, center.north(), AllBlocks.SHAFT.getDefaultState()
                .setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        reject(h, foundry, player, center.west(2), air);
        reject(h, foundry, player, center.east(2), FoundryContent.SUPPORT.get().defaultBlockState()
                .setValue(FoundrySupportBlock.FITTED, true));
        h.assertTrue(foundry.form(player), "restored frame did not form");
        level.removeBlock(center.west(), false);
        h.assertTrue(FoundryStructure.occupied(level, center.west(2))
                && FoundryStructure.controller(level, center.west(2)) == null
                && !foundry.service(player, HAND, center.west(2)) && player.getMainHandItem().getCount() == 4,
                "a broken frame lost its reservation or accepted input");
        level.setBlockAndUpdate(center.west(), Blocks.STONE_BRICKS.defaultBlockState());
        h.assertTrue(FoundryStructure.controller(level, center.west(2)) == foundry, "repair stranded a valid controller");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "foundry")
    public static void foundriesCannotShareAControllerSpanEvenAtARotatedCorner(GameTestHelper h) {
        var level = h.getLevel();
        var first = h.absolutePos(new BlockPos(2, 2, 1));
        var second = first.offset(3, 0, 3);
        var player = operator(h, first);
        var primary = build(level, first, SOUTH);
        var other = build(level, second, Direction.EAST);
        h.assertTrue(primary.form(player), "a nearby unformed controller blocked the first claim");
        var fault = FoundryStructure.check(level, second, Direction.EAST, player.getUUID());
        h.assertTrue(fault != null && fault.pos().equals(first) && !other.form(player), "shared corner was admitted");
        level.removeBlock(first.north().west(), false);
        h.assertTrue(!other.form(player), "a temporary gap handed the first span to another controller");
        primary.unform();
        h.assertTrue(other.form(player), "release did not free the first footprint");
        other.unform();
        // Face the second controller across the first one's right support.
        second = first.offset(2, 0, 2);
        primary = build(level, first, SOUTH);
        other = build(level, second, Direction.EAST);
        var shared = first.east(2);
        h.assertTrue(primary.form(player) && !other.form(player) && FoundryStructure.controller(level, shared) == primary,
                "two controllers shared a support");
        primary.unform();
        h.assertTrue(other.form(player) && FoundryStructure.controller(level, shared) == other, "handoff left a stale end");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "foundry", timeoutTicks = 160)
    public static void foundryBoundaryChecksLeaveAColdChunkCold(GameTestHelper h) {
        var level = h.getLevel();
        var start = new ChunkPos(h.absolutePos(new BlockPos(4, 2, 4)));
        var chunks = level.getChunkSource();
        h.succeedWhen(() -> {
            for (int x = start.x - 12; x <= start.x + 12; x++) for (int z = start.z - 12; z <= start.z + 12; z++) {
                if (chunks.getChunkNow(x, z) == null || chunks.getChunkNow(x - 1, z) != null) continue;
                var edge = new BlockPos(x * 16, h.absolutePos(new BlockPos(0, 2, 0)).getY(), z * 16 + 8);
                var fault = FoundryStructure.check(level, edge, SOUTH, null);
                h.assertTrue(fault != null && fault.pos().equals(edge.north().west(2).below()),
                        "unloaded foundation was not refused");
                h.assertTrue(FoundryStructure.occupied(level, edge) && FoundryStructure.controller(level, edge) == null
                        && chunks.getChunkNow(x - 1, z) == null, "a support query ignored or loaded the missing anchor");
                return;
            }
            h.fail("waiting for the edge of a loaded region");
        });
    }

    @GameTest(template = "test_room", batch = "foundry_claims")
    public static void foundryChecksTheActualSiteAtFormationAndAfterClaimChanges(GameTestHelper h) {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(3, 2, 3));
        var foundry = build(level, center, SOUTH);
        var player = operator(h, center);
        var neighbor = operator(h, center);
        CommissionRewardGameTests.login(player);
        CommissionRewardGameTests.login(neighbor);
        var manager = FTBChunksAPI.api().getManager();
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var chunk = new ChunkDimPos(level, center);
        h.assertTrue(manager.getChunk(chunk) == null, "fixture already claimed");
        try {
            level.addNewPlayer(player);
            h.assertTrue(manager.getOrCreateData(player).claim(source, chunk, false).isSuccess(), "owner claim failed");
            h.assertTrue(foundry.form(player), "owner could not form on their own land");
            player.setServerLevel(level.getServer().getLevel(Level.NETHER));
            h.assertTrue(FoundryStructure.check(level, center, SOUTH, player.getUUID()) == null,
                    "an authorized owner changing dimension blocked work");
            manager.getChunk(chunk).unclaim(source, true);
            h.assertTrue(manager.getOrCreateData(neighbor).claim(source, chunk, false).isSuccess(), "neighbor claim failed");
            h.assertTrue(FoundryStructure.check(level, center, SOUTH, player.getUUID()) != null,
                    "the owner's new dimension hid a revoked claim");
            player.setServerLevel(level);
            player.setItemInHand(HAND, new ItemStack(Items.IRON_BLOCK, 4));
            h.assertTrue(FoundryStructure.controller(level, center.west(2)) == null
                    && !foundry.service(player, HAND, center.west(2)) && player.getMainHandItem().getCount() == 4,
                    "revoked land admitted a deposit");
            foundry.unform();
            h.assertTrue(!foundry.form(player), "a player formed across another team's claim");
            manager.getChunk(chunk).unclaim(source, true);
            h.assertTrue(foundry.form(player), "a released claim stayed blocked");
        } finally {
            player.setServerLevel(level);
            var claim = manager.getChunk(chunk);
            if (claim != null) claim.unclaim(source, true);
            teams.playerLoggedOut(player);
            teams.playerLoggedOut(neighbor);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }
}
