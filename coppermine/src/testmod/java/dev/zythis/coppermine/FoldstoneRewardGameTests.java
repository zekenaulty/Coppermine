package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import dev.architectury.event.events.common.TickEvent;
import dev.ftb.mods.ftbquests.util.ProgressChange;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class FoldstoneRewardGameTests {
    private static ServerPlayer actor(GameTestHelper h, String name) {
        var p = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), name));
        p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
        return p;
    }

    private static int copper(ServerPlayer p) {
        return p.getInventory().countItem(AllItems.COPPER_NUGGET.get());
    }

    private static boolean note(ServerPlayer p, String title) {
        return Journal.content(p).getPages(false).stream().anyMatch(page -> page.getString().startsWith(title));
    }

    // Party creation synchronizes the level, so use the same isolated batch convention as the commission tests.
    @GameTest(template = "test_room", timeoutTicks = 100, batch = "ftb_party_foldstonePersonalFind")
    public static void partySeesTheFindButEachPlayerEarnsCopperOnce(GameTestHelper h) throws Exception {
        var first = actor(h, "SiftFinder");
        var mate = actor(h, "SiftMate");
        CommissionRewardGameTests.login(first);
        CommissionRewardGameTests.login(mate);
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        teams.createParty(first, "Sift-" + first.getUUID().toString().substring(0, 8)).join(mate);
        var team = CommissionRewardGameTests.team(first);
        var card = CommissionRewardGameTests.quest("quarryworks.foldstone_grain");
        String title = "Two threads, one Foldstone Grain";
        h.assertTrue(team == CommissionRewardGameTests.team(mate) && !card.isVisible(team) && !card.isSearchable(team)
                && team.canStartTasks(card) && card.getRewards().isEmpty(), "discovery visible, gated or claimable");

        // Gifts and a successful socket installation can teach the recipient without signing their sift.
        mate.getInventory().setItem(9, new ItemStack(FoldstoneContent.GRAIN.get()));
        mate.getInventory().setItem(10, new ItemStack(FoldstoneContent.FITTING.get()));
        Copperline.record(mate, "toolmaking/belt_socket");
        FoldstoneReward.earned(mate);
        h.assertTrue(note(mate, "A socket in the seam") && !note(mate, title)
                && !FoldstoneContent.discovered(mate) && copper(mate) == 0, "a gift signed the personal find");

        first.getInventory().setItem(9, new ItemStack(FoldstoneContent.GRAIN.get()));
        FoldstoneContent.delivered(first);
        h.onEachTick(() -> {
            TickEvent.PLAYER_POST.invoker().tick(first);
            TickEvent.PLAYER_POST.invoker().tick(mate);
        });
        h.runAtTickTime(24, () -> {
            h.assertTrue(team.isCompleted(card) && card.isVisible(team) && card.isSearchable(team)
                    && copper(first) == 4 && copper(mate) == 0 && note(first, title) && !note(mate, title),
                    "the party lost its card or shared a personal payment or journal page");

            card.forceProgressRaw(team, new ProgressChange(card, first.getUUID()).setReset(true));
            team.clearCachedProgress();
            var fact = first.server.getAdvancements().get(Copperline.id(FoldstoneContent.DISCOVERY));
            first.getAdvancements().revoke(fact, "witnessed");
            FoldstoneContent.delivered(first);
            FoldstoneReward.earned(first);
            h.assertTrue(copper(first) == 4 && Copperline.has(first, FoldstoneContent.DISCOVERY),
                    "a reset duplicated the copper or blocked the journal");
            // Even an explicit advancement grant cannot manufacture or consume the personal delivery receipt.
            Copperline.record(mate, FoldstoneContent.DISCOVERY);
            FoldstoneReward.earned(mate);
            h.assertTrue(copper(mate) == 0 && !FoldstoneContent.discovered(mate), "advancement grant paid copper");
            FoldstoneContent.delivered(mate);
            FoldstoneContent.delivered(mate);
            h.assertTrue(copper(mate) == 4 && copper(first) == 4, "a later finder lost or repeated their own payment");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void fullBackpackWaitsForWholeCopperParcelAcrossPlayerReload(GameTestHelper h) {
        var p = actor(h, "SiftParcel");
        var inv = p.getInventory();
        for (int i = 0; i < inv.items.size(); i++) inv.setItem(i, new ItemStack(Items.STONE, 64));
        inv.setItem(9, new ItemStack(FoldstoneContent.GRAIN.get()));
        inv.setItem(10, new ItemStack(AllItems.COPPER_NUGGET.get(), 62));
        FoldstoneContent.delivered(p);
        h.assertTrue(FoldstoneContent.discovered(p) && copper(p) == 62, "partially paid a full backpack");

        var restored = CopperlineGameTests.actor(h.getLevel(), p.getGameProfile());
        restored.load(p.saveWithoutId(new CompoundTag()));
        restored.tickCount = 40;
        FoldstoneReward.retry(new PlayerTickEvent.Post(restored));
        h.assertTrue(copper(restored) == 62, "full backpack changed on reload");
        restored.getInventory().setItem(11, ItemStack.EMPTY);
        restored.tickCount = 80;
        FoldstoneReward.retry(new PlayerTickEvent.Post(restored));
        h.assertTrue(copper(restored) == 66, "saved parcel failed to arrive when room opened");
        var paid = CopperlineGameTests.actor(h.getLevel(), p.getGameProfile());
        paid.load(restored.saveWithoutId(new CompoundTag()));
        FoldstoneContent.delivered(paid);
        FoldstoneReward.earned(paid);
        h.assertTrue(!FoldstoneReward.deliver(paid) && copper(paid) == 66, "paid parcel replayed after reload");
        h.succeed();
    }
}
