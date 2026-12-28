package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;
import static dev.zythis.coppermine.StationUpgradeGameTests.KEY;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitGiftGameTests {
    private static final String BATCH = "conduit_gift";

    /** Supply ingredients only. Both players are Survival actors with separate personal teams. */
    private static final class Gift {
        final GameTestHelper h;
        final StationUpgradeGameTests.Line line;
        final ServerPlayer maker, recipient;

        Gift(GameTestHelper h) {
            this.h = h;
            line = new StationUpgradeGameTests.Line(h);
            ConduitTestEndpoint.stopAfterTest(h, line.pipe, KEY.arm());
            recipient = line.west.player;
            recipient.getInventory().setItem(2, ItemStack.EMPTY); // Remove the station fixture's starting stage.
            var at = line.pipe.getBlockPos().south(2);
            maker = ConduitWorldGameTests.actor(h, at.north());
            var teams = FTBTeamsAPI.api().getManager();
            h.assertTrue(!teams.getTeamForPlayer(maker).orElseThrow().getId().equals(
                    teams.getTeamForPlayer(recipient).orElseThrow().getId()), "shared team");
            h.getLevel().setBlockAndUpdate(at, Blocks.CRAFTING_TABLE.defaultBlockState());
            var bench = new CraftingMenu(7, maker.getInventory(), ContainerLevelAccess.create(h.getLevel(), at));
            maker.containerMenu = bench;
            bench.getSlot(1).set(new ItemStack(AllBlocks.COGWHEEL.get(), 4));
            bench.getSlot(2).set(new ItemStack(AllBlocks.LARGE_COGWHEEL.get(), 4));
            bench.getSlot(3).set(new ItemStack(AllBlocks.SHAFT.get(), 4));
            bench.broadcastChanges();
            bench.clicked(0, 0, ClickType.QUICK_MOVE, maker);
            for (int i = 0; i <= 9; i++) h.assertTrue(!bench.getSlot(i).hasItem(), "craft left stock in " + i);
            maker.closeContainer();
            check(4, 0, 0, 0);
            pass(maker, recipient, 2);
            check(2, 2, 0, 0);
        }

        void pass(ServerPlayer from, ServerPlayer to, int count) {
            var inventory = from.getInventory();
            int slot = inventory.findSlotMatchingItem(ConduitHardware.stage());
            h.assertTrue(slot >= 0 && inventory.getItem(slot).getCount() >= count, "missing gift");
            var gift = from.drop(inventory.removeItem(slot, count), false, true);
            h.assertTrue(gift != null && h.getLevel().getEntity(gift.getId()) == gift
                    && gift.getItem().getCount() == count, "gift not in the world");
            pickUp(gift, to);
        }

        void pickUp(ItemEntity gift, ServerPlayer player) {
            gift.setPos(player.position());
            gift.setNoPickUpDelay();
            gift.playerTouch(player);
            h.assertTrue(gift.isRemoved(), "unclaimed gift");
        }

        void check(int kept, int given, int fitted, int loose) {
            var item = WaterMillContent.gearStage();
            int dropped = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(line.pipe.getBlockPos()).inflate(4))
                    .stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
            h.assertTrue(kept + given + fitted + loose == 4 && maker.getInventory().countItem(item) == kept
                    && recipient.getInventory().countItem(item) == given && dropped == loose
                    && line.pipe.hardware().count(KEY) == fitted
                    && line.pipe.hardware().installed().size() == (fitted == 0 ? 0 : 1), "unbalanced gift");
            for (var player : new ServerPlayer[]{maker, recipient}) {
                h.assertTrue(player.inventoryMenu.getCarried().isEmpty() && player.containerMenu.getCarried().isEmpty(),
                        "stage on cursor");
                int count = player == maker ? kept : given;
                if (count > 0) h.assertTrue(player.getInventory().items.stream().anyMatch(s ->
                        ItemStack.matches(s, ConduitHardware.stage().copyWithCount(count))), "gift no longer stacks");
            }
        }

        ConduitStageSession local(ServerPlayer player) {
            ConduitMenu.open(player, line.pipe, KEY.arm());
            return ((ConduitMenu) player.containerMenu).stages;
        }

        UUID quote(ConduitStageSession panel, ServerPlayer player, ConduitHardwareEdit.Action action) {
            int face = KEY.arm().ordinal();
            h.assertTrue(panel.select(player, face, 0, KEY.color()) != null, "missing local arm");
            var quote = panel.preview(player, face, 0, KEY.color(), action);
            h.assertTrue(quote.verdict() == READY && quote.token() != null, "preview " + quote.verdict());
            return quote.token();
        }

        void install(ConduitStageSession panel, ServerPlayer player) {
            var token = quote(panel, player, INSTALL);
            h.assertTrue(panel.confirm(player, token) == CHANGED && panel.confirm(player, token) == STALE, "install");
        }
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void giftedStagesInstallAtStationAndStackAfterLocalRecovery(GameTestHelper h) {
        var g = new Gift(h);
        var station = g.line.west;
        long order = station.ready(INSTALL);
        h.assertTrue(station.commit(order) == CHANGED && station.commit(order) == STALE, "station installation");
        g.check(2, 1, 1, 0);
        var panel = g.local(g.recipient);
        var back = g.quote(panel, g.recipient, RECOVER);
        h.assertTrue(panel.confirm(g.recipient, back) == CHANGED && panel.confirm(g.recipient, back) == STALE, "return");
        g.check(2, 2, 0, 0);
        g.pass(g.recipient, g.maker, 2);
        g.check(4, 0, 0, 0);
        // Spend the whole stack so the maker cannot pass using only the two stages kept originally.
        var makerPanel = g.local(g.maker);
        for (int n = 1; n <= 4; n++) {
            g.install(makerPanel, g.maker);
            g.check(4 - n, 0, n, 0);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void returningAGiftCannotReviveARefusedQuote(GameTestHelper h) {
        var g = new Gift(h);
        var panel = g.local(g.recipient);
        var token = g.quote(panel, g.recipient, INSTALL);
        g.pass(g.recipient, g.maker, 2);
        h.assertTrue(panel.confirm(g.recipient, token) == MISSING_STAGE, "charged the giver");
        g.check(4, 0, 0, 0);
        g.pass(g.maker, g.recipient, 1);
        h.assertTrue(panel.confirm(g.recipient, token) == STALE, "revived payment");
        g.check(3, 1, 0, 0);
        g.install(panel, g.recipient);
        g.check(3, 0, 1, 0);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void miningGiftedStagesRetiresTheOpenReturn(GameTestHelper h) {
        var g = new Gift(h);
        var panel = g.local(g.recipient);
        g.install(panel, g.recipient);
        g.install(panel, g.recipient);
        g.check(2, 0, 2, 0);
        var token = g.quote(panel, g.recipient, RECOVER);
        var at = g.line.pipe.getBlockPos();
        h.assertTrue(g.maker.gameMode.destroyBlock(at) && h.getLevel().getBlockState(at).isAir(), "mine conduit");
        h.assertTrue(panel.confirm(g.recipient, token) == STALE, "paid a removed host");
        g.check(2, 0, 0, 2);
        for (var drop : h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2)))
            if (drop.getItem().is(WaterMillContent.gearStage())) g.pickUp(drop, g.maker);
        h.assertTrue(panel.confirm(g.recipient, token) == STALE, "replayed return after pickup");
        g.check(4, 0, 0, 0);
        h.succeed();
    }
}
