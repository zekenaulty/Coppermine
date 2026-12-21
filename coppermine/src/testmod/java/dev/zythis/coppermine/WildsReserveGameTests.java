package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #300: the warm reserve. A background search prepares Wilds clearings while nobody searches; a new team is given
 * one only after its village and clearing are checked again. These tests cover what can be checked without
 * generating Wilds terrain: the saved reserve, the search slot rules, and refusing a clearing that has changed.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WildsReserveGameTests {
    @GameTest(template = "test_room")
    public static void theReserveKeepsItsClearingsThroughASaveAndDropsThemWhenWorldgenChanges(GameTestHelper h) {
        var level = h.getLevel();
        var reserve = new NearbyWildsHomes.Reserve();
        reserve.keyTo(7L);
        reserve.add(new NearbyWildsHomes.Prepared(11L, 12L, 13L, 14L, new long[] {21L, 22L}));
        reserve.add(new NearbyWildsHomes.Prepared(31L, 32L, 33L, 34L, new long[] {41L}));
        var saved = NearbyWildsHomes.Reserve.load(reserve.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        h.assertTrue(saved.fingerprint == 7L && saved.entries.size() == 2, "the reserve did not survive a save");
        var first = saved.take();
        h.assertTrue(first.start() == 11L && first.bell() == 12L && first.home() == 13L && first.hash() == 14L
            && java.util.Arrays.equals(first.village(), new long[] {21L, 22L}), "the oldest clearing was not given out first, whole");
        h.assertTrue(saved.entries.size() == 1 && saved.take().start() == 31L && saved.take() == null,
            "taking a clearing did not remove it");
        reserve.keyTo(7L);
        h.assertTrue(reserve.entries.size() == 2, "the same worldgen forgot its prepared clearings");
        reserve.keyTo(8L);
        h.assertTrue(reserve.entries.isEmpty() && reserve.fingerprint == 8L, "changed worldgen kept clearings it no longer vouches for");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wilds_reserve_slots")
    public static void theBackgroundSearchTakesNoTeamSlotAndAnUncheckedClearingGoesBack(GameTestHelper h) {
        var level = h.getLevel();
        var background = new NearbyWildsHomes.Job(level);
        h.assertTrue(background.reserve && background.player() == null, "the background search belongs to a player");
        var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "reserve0"));
        var team = new NearbyWildsHomes.Job(player, level, UUID.randomUUID());
        var other = UUID.randomUUID();
        h.assertTrue(NearbyWildsHomes.admission(List.of(background), other, 1) == NearbyWildsHomes.Admission.ADMITTED,
            "the background search took the only team slot");
        h.assertTrue(NearbyWildsHomes.admission(List.of(background, team), other, 1) == NearbyWildsHomes.Admission.FULL,
            "a team search did not count against the limit");

        var reserve = NearbyWildsHomes.reserve(level);
        var entry = new NearbyWildsHomes.Prepared(ChunkPos.asLong(9000, 9000), BlockPos.ZERO.asLong(),
            new BlockPos(144000, 80, 144000).asLong(), 0L, new long[] {ChunkPos.asLong(9000, 9000)});
        int before = reserve.entries.size();
        try {
            team.openPrepared(entry);
            h.assertTrue(team.prepared == entry && !team.fill() && team.active.size() == 1
                    && team.active.getFirst().wanted.size() > 1, "opening a prepared clearing did not ask for its chunks");
            team.returnPrepared();
            h.assertTrue(reserve.entries.size() == before + 1 && reserve.entries.contains(entry),
                "a clearing nobody checked was lost when its search ended");
            team.returnPrepared();
            h.assertTrue(reserve.entries.size() == before + 1, "a clearing went back twice");
        } finally {
            reserve.entries.remove(entry);
            team.release();
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "wilds_reserve_clearing")
    public static void aPreparedClearingIsRefusedOnceItsBlocksStorageOrVisitorsChange(GameTestHelper h) {
        var level = h.getLevel();
        h.assertTrue(dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api().isManagerLoaded(), "FTB Chunks is required to check claims");
        // High above the test grid, in its own batch, so nothing else changes these blocks during the test.
        var home = h.absolutePos(new BlockPos(4, 100, 4));
        var bounds = NearbyWildsHomes.writeBounds(home);
        bounds.intersectingChunks().forEach(pos -> level.getChunk(pos.x, pos.z));
        long hash = NearbyWildsHomes.boundsHash(level, bounds);
        h.assertTrue(NearbyWildsHomes.clearingChanged(level, home, hash).isEmpty(),
            "an untouched clearing was refused: " + NearbyWildsHomes.clearingChanged(level, home, hash));

        var spot = home.offset(5, 2, -7);
        var original = level.getBlockState(spot);
        try {
            level.setBlock(spot, original.is(Blocks.STONE) ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState(), 3);
            h.assertTrue(NearbyWildsHomes.clearingChanged(level, home, hash).equals("the clearing has changed"),
                "a changed block went unnoticed");
            level.setBlock(spot, original, 3);
            h.assertTrue(NearbyWildsHomes.clearingChanged(level, home, hash).isEmpty(), "putting the block back did not match");

            level.setBlock(spot, Blocks.CHEST.defaultBlockState(), 3);
            h.assertTrue(NearbyWildsHomes.clearingChanged(level, home, hash).equals("the clearing contains stored blocks"),
                "a chest in the clearing went unnoticed");
            level.setBlock(spot, original, 3);

            var sheep = EntityType.SHEEP.create(level);
            sheep.setNoAi(true);
            sheep.moveTo(home.getX() + .5, home.getY() + 1, home.getZ() + .5);
            level.addFreshEntity(sheep);
            h.assertTrue(NearbyWildsHomes.clearingChanged(level, home, hash).equals("the clearing is occupied"),
                "an animal in the clearing went unnoticed");
            sheep.discard();
            h.assertTrue(NearbyWildsHomes.clearingChanged(level, home, hash).isEmpty(), "the clearing stayed refused once empty again");
        } finally {
            level.setBlock(spot, original, 3);
        }
        h.succeed();
    }
}
