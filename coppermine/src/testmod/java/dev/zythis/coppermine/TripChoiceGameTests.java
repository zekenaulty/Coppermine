package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A current server menu is the only authority to change a quoted pair. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class TripChoiceGameTests {
    private static final String BATCH = "trip_choice";

    private static final class Scene {
        final GameTestHelper h;
        final ProjectTableEntity home;
        final CrewAccountingGameTests.Crew crew;
        final CrewAccountingGameTests.Path path;
        final ServerPlayer player;
        final GolemMobility drive;
        final BlockPos port;
        final long order;
        CoordinatorMenu menu;

        Scene(GameTestHelper h) {
            this.h = h;
            home = WorkshopPlanningGameTests.table(h, new BlockPos(4, 3, 4));
            crew = new CrewAccountingGameTests.Crew(home, ArtisanGolemGameTests.artisan(h, home, Direction.NORTH));
            order = crew.start(64, 1, 68, 0);
            path = new CrewAccountingGameTests.Path(h, crew);
            player = path.owner;
            player.setPos(Vec3.atBottomCenterOf(home.getBlockPos().north(2)));
            var dock = home.getBlockPos().east();
            crew.level.setBlockAndUpdate(dock, ArtisanGolemContent.BLOCK.get().defaultBlockState()
                    .setValue(AbstractMechanicalGolemBlock.FACING, Direction.EAST));
            drive = ((ArtisanGolemEntity) crew.level.getBlockEntity(dock)).mobility;
            var cell = new ItemStack(EquipmentContent.CELL.get());
            DriveBattery.receive(cell, 24000);
            drive.fittings.setStackInSlot(0, cell);
            port = dock.east(5);
            crew.level.setBlockAndUpdate(port, Blocks.BARREL.defaultBlockState());
            h.assertTrue(drive.register(player, port, Direction.WEST), "link");
            drive.sample(crew.bricks);
            drive.nextMode();
        }

        long open() {
            menu = new CoordinatorMenu(9, player.getInventory(), home.getBlockPos(), home);
            player.containerMenu = menu;
            h.assertTrue(menu.clickMenuButton(player, CoordinatorMenu.TRIP), "open");
            menu.broadcastChanges();
            var view = menu.snapshot.getCompound("Trip");
            h.assertTrue(view.getLong("Choice") > 0 && view.getBoolean("Paving") && !view.getBoolean("Sending"),
                    "no live choice " + view);
            return view.getLong("Choice");
        }

        void act(long token, boolean undo) {
            menu.apply(player, new CoordinatorMenu.Edit(9, undo ? CoordinatorMenu.Action.UNDO_SEND
                    : CoordinatorMenu.Action.SEND_ONCE, token, ItemStack.EMPTY, null, false, 0));
        }

        void finish() {
            h.assertTrue(home.coordinator().preference() == null && home.protectedUnits(crew.bricks) == 64
                    && home.physicalSupply(crew.bricks) == 64 && !drive.enabled() && !drive.away()
                    && drive.cargo().isEmpty() && path.laid() == 0, "unexpected request, payment or reserve change");
            crew.level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            h.succeed();
        }
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void undoSurvivesReopenAndInvalidatesBothReceipts(GameTestHelper h) {
        var s = new Scene(h);
        h.runAtTickTime(35, () -> {
            long send = s.open();
            s.act(send, false);
            var pending = s.home.coordinator().preference();
            h.assertTrue(pending != null && !s.drive.enabled(), "preference must leave Deliver off");
            var data = new CompoundTag();
            s.home.coordinator().write(data, s.crew.level.registryAccess());
            s.home.coordinator().read(data, s.crew.level.registryAccess());
            h.assertTrue(pending.equals(s.home.coordinator().preference()), "lost choice on reload");
            long undo = s.open();
            s.act(send, true);
            h.assertTrue(s.home.coordinator().preference() != null, "old receipt cancelled new choice");
            s.act(undo, true);
            s.act(send, false);
            s.act(undo, false);
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void malformedAndClosedMenuCannotArm(GameTestHelper h) {
        var s = new Scene(h);
        h.runAtTickTime(35, () -> {
            long token = s.open();
            s.menu.apply(s.player, new CoordinatorMenu.Edit(9, CoordinatorMenu.Action.SEND_ONCE, token,
                    s.crew.bricks, s.crew.recipe, true, 512));
            s.act(token, true);
            s.act(0, false);
            s.menu.setCarried(s.crew.stone.copy());
            s.act(token, false);
            s.menu.setCarried(ItemStack.EMPTY);
            s.player.containerMenu = s.player.inventoryMenu;
            s.act(token, false);
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void sameAddressRelinkCannotRedirectClick(GameTestHelper h) {
        var s = new Scene(h);
        h.runAtTickTime(35, () -> {
            long token = s.open();
            s.crew.level.setBlockAndUpdate(s.port, Blocks.AIR.defaultBlockState());
            s.crew.level.setBlockAndUpdate(s.port, Blocks.BARREL.defaultBlockState());
            s.drive.clearPorts();
            h.assertTrue(s.drive.register(s.player, s.port, Direction.WEST), "relink");
            s.act(token, false);
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void reissuedOrderAndStaleUndoCannotChangeNextDecision(GameTestHelper h) {
        var s = new Scene(h);
        h.runAtTickTime(35, () -> {
            long token = s.open();
            var book = s.home.coordinator();
            h.assertTrue(book.edit(s.crew.level, s.order, s.crew.bricks, s.crew.recipe, true, 68, 0), "edit");
            s.act(token, false);
            h.assertTrue(book.preference() == null, "stale version accepted");
            s.act(s.open(), false);
            long oldUndo = s.open();
            var old = s.menu;
            s.act(oldUndo, true);
            s.act(s.open(), false);
            var fresh = s.menu;
            s.player.containerMenu = s.menu = old;
            s.act(oldUndo, true);
            h.assertTrue(book.preference() != null, "stale undo cancelled new choice");
            s.player.containerMenu = s.menu = fresh;
            h.assertTrue(book.pause(s.order, true), "pause");
            s.finish();
        });
    }
}
