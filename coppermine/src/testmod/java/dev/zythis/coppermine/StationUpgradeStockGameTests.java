package dev.zythis.coppermine;

import dev.zythis.coppermine.ConduitHardwareEdit.Action;
import dev.zythis.coppermine.ConduitHardwareEdit.Offer;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ConduitHardwareEdit.Action.*;
import static dev.zythis.coppermine.ConduitHardwareEdit.Verdict.*;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class StationUpgradeStockGameTests {
    private static final String BATCH = "station_upgrade_stock";
    private static final ConduitHardware.Key KEY = new ConduitHardware.Key(Direction.EAST, ConduitDomain.ITEM, 3);

    private static final class Rig {
        final GameTestHelper h;
        final ServerPlayer player;
        final CopperlineConduitEntity pipe;

        Rig(GameTestHelper h) {
            this.h = h;
            var bench = new ProjectTableGameTests.Bench(h);
            player = ConduitWorldGameTests.actor(h, bench.at.south());
            bench.open(player);
            var level = h.getLevel();
            var at = bench.at.east();
            level.setBlockAndUpdate(at.east(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
            pipe = (CopperlineConduitEntity)level.getBlockEntity(at);
            var port = pipe.port(KEY.domain(), KEY.arm());
            port.extract = true;
            port.extractChannel = KEY.color();
            port.control = ConduitPort.Control.ALWAYS;
            pipe.portsChanged();
        }

        void expect(int available, int room) {
            var stock = StationUpgradeStock.read(player);
            h.assertTrue(stock.available() == available && stock.room() == room,
                    "expected " + available + " usable stages and room for " + room + ", got " + stock);
        }

        Offer quote(Action action) {
            return ConduitHardwareEdit.offer(player, player.containerMenu, pipe, KEY, action,
                    (actor, menu, node, key) -> node == pipe && key.equals(KEY));
        }

        void change(Action action) {
            var offer = quote(action);
            h.assertTrue(offer.verdict() == READY && offer.preview().commit(player, player.containerMenu) == CHANGED,
                    "could not " + action + " a stage");
        }
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void onlyPlainMainAndHotbarStagesPayForUpgrades(GameTestHelper h) {
        var rig = new Rig(h);
        var inventory = rig.player.getInventory();
        var items = inventory.items;
        var stage = ConduitHardware.stage();
        int limit = inventory.getMaxStackSize(stage);
        var named = ProjectTableGameTests.marked(stage.getItem(), "spare", 1);
        items.set(1, named);
        items.set(2, new ItemStack(Items.STONE));
        rig.player.setItemInHand(InteractionHand.OFF_HAND, stage.copy());
        rig.expect(0, (items.size() - 2) * limit);
        h.assertTrue(rig.quote(INSTALL).verdict() == MISSING_STAGE, "named or offhand part counted as payment");

        items.set(8, stage.copyWithCount(2));
        items.set(35, stage.copyWithCount(limit));
        int emptyRoom = (items.size() - 4) * limit;
        rig.expect(limit + 2, emptyRoom + limit - 2);
        rig.change(INSTALL);
        rig.expect(limit + 1, emptyRoom + limit - 1);
        h.assertTrue(items.get(1) == named && ItemStack.matches(rig.player.getOffhandItem(), stage)
                && rig.pipe.hardware().count(KEY) == 1, "changed an excluded part or lost the installation");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void refundCapacityTracksEmptyFullAndPartialSlotsAtCommit(GameTestHelper h) {
        var rig = new Rig(h);
        var inventory = rig.player.getInventory();
        var items = inventory.items;
        var stage = ConduitHardware.stage();
        int limit = inventory.getMaxStackSize(stage);
        for (int i = 0; i < items.size(); i++) items.set(i, new ItemStack(Items.STONE, 64));
        items.set(1, ProjectTableGameTests.marked(stage.getItem(), "reserved", 1));
        items.set(35, stage.copy());
        rig.change(INSTALL);
        rig.expect(0, limit);
        var refund = rig.quote(RECOVER);
        h.assertTrue(refund.verdict() == READY, "empty slot refused a refund");

        items.set(35, stage.copyWithCount(limit));
        rig.expect(limit, 0);
        h.assertTrue(refund.preview().commit(rig.player, rig.player.containerMenu) == NO_SPACE
                && rig.quote(RECOVER).verdict() == NO_SPACE && rig.pipe.hardware().count(KEY) == 1,
                "full inventory allowed a refund or consumed hardware");
        items.get(35).shrink(1);
        rig.expect(limit - 1, 1);
        rig.change(RECOVER);
        rig.expect(limit, 0);
        h.assertTrue(items.get(35).getCount() == limit && rig.pipe.hardware().count(KEY) == 0, "missing refunded stage");
        h.succeed();
    }
}
