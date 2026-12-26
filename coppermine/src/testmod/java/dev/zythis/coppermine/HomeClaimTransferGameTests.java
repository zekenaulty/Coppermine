package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import dev.architectury.event.CompoundEventResult;
import dev.ftb.mods.ftbchunks.api.ClaimResult;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent;
import dev.ftb.mods.ftbchunks.data.ClaimedChunkImpl;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HomeClaimTransferGameTests {
    /** Two columns straddling a Z seam, moving one chunk east, entirely within the structure. */
    @GameTest(template = "works_lot", batch = "home_claims")
    public static void vetoedMoveAndRevertPreserveClaimsCargoAndRetry(GameTestHelper h) {
        var level = h.getLevel();
        var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "HomeClaimTest"));
        CommissionRewardGameTests.login(player);
        var manager = FTBChunksAPI.api().getManager();
        var team = manager.getOrCreateData(player);
        var owner = team.getTeam().getId();
        var source = player.server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var home = h.absolutePos(new BlockPos(2, 2, 2));
        var end = home.south(16);
        var target = home.east(16);
        var first = new ChunkDimPos(level, home);
        var second = new ChunkDimPos(level, end);
        var next = new ChunkDimPos(level, target);
        var last = new ChunkDimPos(level, end.east(16));
        var registry = HubContent.Registry.of(player.server);
        registry.register(owner, HubContent.Home.WILDS, home);
        level.setBlockAndUpdate(home, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(home)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        level.setBlockAndUpdate(target, Blocks.COPPER_BLOCK.defaultBlockState());
        try {
            h.assertTrue(team.claim(source, first, false).isSuccess() && team.claim(source, second, false).isSuccess(),
                "the test team could not claim its home");
            var original = manager.getChunk(first);
            h.assertTrue(HomeRelocation.refusalBeforeSearch(level, owner, home, end).isEmpty(), "a ready base was refused");
            ((ClaimedChunkImpl) manager.getChunk(second)).setForceLoadedTime(1);
            h.assertTrue(HomeRelocation.refusalBeforeSearch(level, owner, home, end)
                .filter(m -> m.contains("force loading for " + second.chunkPos())).isPresent(),
                "a force-loaded claim was not reported before the search");
            ((ClaimedChunkImpl) manager.getChunk(second)).setForceLoadedTime(0);
            var other = manager.getChunk(second);
            // Simulation succeeds. Refuse the second destination only after the first has been committed.
            int[] visits = {0};
            ClaimedChunkEvent.Before veto = (src, claim) -> {
                if (claim.getPos().equals(last) && ++visits[0] == 2)
                    return CompoundEventResult.interruptFalse(ClaimResult.customProblem("late_veto"));
                return CompoundEventResult.pass();
            };
            ClaimedChunkEvent.BEFORE_CLAIM.register(veto);
            try {
                h.assertTrue(HomeRelocation.move(level, owner, home, home, end, target, null).isPresent()
                    && visits[0] == 2, "a late refusal did not stop the move");
            } finally {
                ClaimedChunkEvent.BEFORE_CLAIM.unregister(veto);
            }
            h.assertTrue(manager.getChunk(first) == original && manager.getChunk(second) == other
                && manager.getChunk(next) == null && manager.getChunk(last) == null
                && !HomeRelocation.hasRecord(player.server, owner), "claim veto left a partial transaction");
            // FTB unregisters before calling AFTER_UNCLAIM. Both registrations must be restored exactly.
            boolean[] threw = {false};
            ClaimedChunkEvent.After fault = (src, claim) -> {
                if (claim == other) {
                    threw[0] = true;
                    throw new IllegalStateException("fixture fault after removing a source claim");
                }
            };
            ClaimedChunkEvent.AFTER_UNCLAIM.register(fault);
            try {
                h.assertTrue(HomeRelocation.move(level, owner, home, home, end, target, null).isPresent()
                    && threw[0], "a callback fault did not abort the move");
            } finally {
                ClaimedChunkEvent.AFTER_UNCLAIM.unregister(fault);
            }
            h.assertTrue(manager.getChunk(first) == original && manager.getChunk(second) == other
                    && manager.getChunk(next) == null && manager.getChunk(last) == null
                    && team.getClaimedChunks().size() == 2 && stored(h, home)
                    && level.getBlockState(target).is(Blocks.COPPER_BLOCK)
                    && registry.get(owner, HubContent.Home.WILDS).pos().equals(home),
                "rollback changed protection, stock, terrain or home");
            var result = HomeRelocation.move(level, owner, home, home, end, target, null);
            h.assertTrue(result.isEmpty() && stored(h, target) && level.getBlockState(home).is(Blocks.COPPER_BLOCK)
                    && manager.getChunk(first) == null && manager.getChunk(second) == null
                    && manager.getChunk(next).getTeamData() == team && manager.getChunk(last).getTeamData() == team,
                "retry did not transfer both claims and cargo: " + result);
            // No one may paste a rollback over a fresh claim, even one by the same owner.
            h.assertTrue(team.claim(source, second, false).isSuccess(), "could not re-claim old site");
            h.assertTrue(HomeRelocation.revert(level, owner).isPresent() && HomeRelocation.hasRecord(player.server, owner)
                    && stored(h, target) && manager.getChunk(first) == null && team.getClaimedChunks().size() == 3,
                "revert ignored a changed destination or consumed the snapshot");
            manager.getChunk(second).unclaim(source, true);
            h.assertTrue(HomeRelocation.revert(level, owner).isEmpty() && stored(h, home)
                    && manager.getChunk(first).getTeamData() == team && manager.getChunk(second).getTeamData() == team
                    && manager.getChunk(next) == null && manager.getChunk(last) == null
                    && team.getClaimedChunks().size() == 2 && !HomeRelocation.hasRecord(player.server, owner),
                "revert did not restore both claims or consumed cargo");
        } finally {
            for (var claim : List.copyOf(team.getClaimedChunks())) claim.unclaim(source, true);
            ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedOut(player);
        }
        h.succeed();
    }

    private static boolean stored(GameTestHelper h, BlockPos pos) {
        return h.getLevel().getBlockEntity(pos) instanceof ChestBlockEntity chest
                && chest.getItem(0).is(Items.DIAMOND) && chest.getItem(0).getCount() == 7;
    }
}
