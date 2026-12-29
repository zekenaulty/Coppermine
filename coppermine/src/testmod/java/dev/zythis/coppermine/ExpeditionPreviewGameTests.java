package dev.zythis.coppermine;

import static net.minecraft.world.item.Items.STONE_BRICKS;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ExpeditionPreviewGameTests {
    private static final String BATCH = "expedition_preview";

    private static CrewAccountingGameTests.Crew station(GameTestHelper h) {
        var table = WorkshopPlanningGameTests.table(h, new BlockPos(4, 3, 4));
        return new CrewAccountingGameTests.Crew(table, ArtisanGolemGameTests.artisan(h, table, Direction.NORTH));
    }

    private static ServerPlayer viewer(CrewAccountingGameTests.Crew c) {
        var viewer = VillageBoardGameTests.viewer(c.level, "Traveller");
        var pos = c.table.getBlockPos();
        viewer.setPos(pos.getX() + .5, pos.getY(), pos.getZ() - 1);
        return viewer;
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void oneBatchTwoManualChoicesNoReservations(GameTestHelper h) {
        var c = station(h);
        long id = c.start(64, 1, 68, 4);
        var path = new CrewAccountingGameTests.Path(h, c);
        var level = c.level;
        var dock = c.table.getBlockPos().east();
        level.setBlockAndUpdate(dock, ArtisanGolemContent.BLOCK.get().defaultBlockState()
                .setValue(AbstractMechanicalGolemBlock.FACING, Direction.EAST));
        var worker = (ArtisanGolemEntity)level.getBlockEntity(dock);
        var drive = worker.mobility;
        var cell = new ItemStack(EquipmentContent.CELL.get());
        DriveBattery.receive(cell, 24000);
        drive.fittings.setStackInSlot(0, cell);
        var port = dock.east(5);
        level.setBlockAndUpdate(port, Blocks.BARREL.defaultBlockState());
        h.assertTrue(drive.register(path.owner, port, Direction.WEST), "link");
        drive.sample(c.bricks);
        drive.nextMode();
        h.runAtTickTime(35, () -> {
            var preview = new ExpeditionPreview(id);
            var rows = c.table.coordinator().orders(c.table);
            var before = c.table.saveCustomOnly(level.registryAccess());
            var view = preview.read(path.owner, c.table, rows);
            var pave = view.getCompound("Pave");
            var send = view.getCompound("Send");
            h.assertTrue(view.contains("Pave") && pave.getLong("Path") == 4 && pave.getLong("Port") == 0
                    && send.getLong("Port") == 4 && send.getLong("Path") == 0, "two scenarios " + view);
            h.assertTrue(view.getLong("Free") == 0 && view.getLong("Protected") == 64 && view.getLong("Need") == 4
                    && view.getInt("Batch") == 0 && view.getString("Reason").contains("producer"), "lone builder " + view);
            h.assertTrue(view.equals(preview.read(path.owner, c.table, rows)) && !drive.enabled()
                    && before.equals(c.table.saveCustomOnly(level.registryAccess())) && path.laid() == 0 && c.paid() == 0,
                    "preview changed the site or station");
            var barrel = (net.minecraft.world.level.block.entity.BarrelBlockEntity) level.getBlockEntity(port);
            var regs = level.registryAccess();
            var original = barrel.saveCustomOnly(regs);
            var locked = original.copy();
            new net.minecraft.world.LockCode("Test key").addToTag(locked);
            barrel.loadCustomOnly(locked, regs);
            var key = new ItemStack(net.minecraft.world.item.Items.STICK);
            key.set(DataComponents.CUSTOM_NAME, Component.literal("Test key"));
            path.owner.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, key);
            drive.configure(path.owner);
            var denied = preview.read(path.owner, c.table, rows);
            h.assertTrue(barrel.canOpen(path.owner) && !denied.contains("Send") && !denied.getBoolean("Sending")
                    && denied.getString("Port").contains("Unlock"), "courier borrowed the viewer's key " + denied);
            barrel.loadCustomOnly(original, regs);
            for (int i = 0; i < barrel.getContainerSize(); i++) barrel.setItem(i, c.bricks.copyWithCount(i == 0 ? 62 : 64));
            var partial = preview.read(path.owner, c.table, rows);
            h.assertTrue(!partial.contains("Send") && partial.getInt("Fits") == 2 && partial.getBoolean("Sending")
                    && barrel.getItem(0).getCount() == 62, "partial fit hid an active courier " + partial);
            drive.configure(path.owner);
            barrel.loadCustomOnly(original, regs);
            level.setBlockAndUpdate(path.missing.getFirst(), Blocks.STONE_BRICKS.defaultBlockState());
            h.assertTrue(!preview.read(path.owner, c.table, rows).contains("Pave"), "stale fourth cell");
            level.setBlockAndUpdate(path.missing.getFirst(), Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(port, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(port, Blocks.BARREL.defaultBlockState());
            var changed = preview.read(path.owner, c.table, rows);
            h.assertTrue(!changed.contains("Send") && changed.getString("Port").contains("changed"), "replacement " + changed);
            level.removePlayerImmediately(path.owner, Entity.RemovalReason.DISCARDED);
            h.succeed();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void matchingDrawerComponentsAndStationTotalsStayDistinct(GameTestHelper h) {
        var c = station(h);
        long id = c.start(64, 1, 68, 4);
        var named = c.bricks.copy();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Exhibit"));
        c.put(named, 4);
        var preview = new ExpeditionPreview(id);
        var player = viewer(c);
        var data = preview.read(player, c.table, c.table.coordinator().orders(c.table));
        h.assertTrue(data.getLong("OnHand") == 68 && data.getLong("Need") == 0 && data.getLong("Protected") == 64
                && data.getLong("Other") == 4 && data.getLong("Free") == 0 && data.getInt("Batch") == 0,
                "incompatible stock counted twice " + data);
        c.table.coordinator().remove(id);
        c.table.coordinator().add(c.level, c.bricks, c.recipe, true, 68, 0);
        h.assertTrue(preview.read(player, c.table, c.table.coordinator().orders(c.table)).contains("Problem"),
                "selection followed a different order");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void staleTableAndPreviewEditsCannotTouchTheOrder(GameTestHelper h) {
        var c = station(h);
        long id = c.start(64, 1, 68, 4);
        var p = viewer(c);
        var at = c.table.getBlockPos();
        var menu = new CoordinatorMenu(9, p.getInventory(), at, c.table);
        p.containerMenu = menu;
        var remove = new CoordinatorMenu.Edit(9, CoordinatorMenu.Action.REMOVE, id, c.bricks, c.recipe, true, 68);
        h.assertTrue(menu.clickMenuButton(p, CoordinatorMenu.TRIP), "preview rejected");
        menu.apply(p, remove);
        h.assertTrue(c.order().id() == id && c.table.availableSupply(c.stone) == 4, "edited from preview");
        h.assertTrue(menu.clickMenuButton(p, CoordinatorMenu.LEAVE_TRIP), "preview trapped viewer");
        c.level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        var other = station(h);
        long next = other.start(64, 1, 68, 4);
        menu.apply(p, remove);
        h.assertTrue(!menu.clickMenuButton(p, CoordinatorMenu.TRIP) && other.order().id() == next
                && other.table.availableSupply(other.stone) == 4, "replaced station retained viewer");
        h.succeed();
    }
}
