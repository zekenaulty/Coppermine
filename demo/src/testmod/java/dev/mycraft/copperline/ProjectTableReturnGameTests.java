package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Validate navigation authority and cursor conservation independently of the native client click review. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class ProjectTableReturnGameTests {
    private static final class Viewer extends ServerPlayer {
        final List<MenuProvider> opened = new ArrayList<>();
        private int nextMenu = 20;
        Viewer(GameTestHelper h) {
            super(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "TableReturnQA"), ClientInformation.createDefault());
            var wire = new Connection(PacketFlow.SERVERBOUND); new io.netty.channel.embedded.EmbeddedChannel(wire);
            connection = new ServerGamePacketListenerImpl(server, wire, this, CommonListenerCookie.createInitial(getGameProfile(), false)) {
                @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) { }
            };
            setGameMode(GameType.SURVIVAL); setShiftKeyDown(false); setNoGravity(true);
        }
        // Detached GameTest players have no client. Record the selected provider and create its real server menu.
        @Override public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> extra) {
            var menu = provider.createMenu(++nextMenu, getInventory(), this);
            if (menu == null) return OptionalInt.empty();
            opened.add(provider); containerMenu = menu; return OptionalInt.of(menu.containerId);
        }
        @Override public OptionalInt openMenu(MenuProvider provider) { return openMenu(provider, buffer -> { }); }
    }

    private record Fixture(Viewer player, ProjectTableEntity table, BlockPos at, ProjectTableMenu menu) { }
    private static Fixture fixture(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 3, 3));
        h.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) h.getLevel().getBlockEntity(at); var player = new Viewer(h);
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + 1.5);
        var menu = new ProjectTableMenu(7, player.getInventory(), table); player.containerMenu = menu;
        return new Fixture(player, table, at, menu);
    }

    private static UUID leave(GameTestHelper h, Fixture f) {
        var ticket = UUID.randomUUID();
        h.assertTrue(ProjectTableInventoryReturn.remember(f.player(), f.menu().containerId, ticket)
            == ProjectTableInventoryReturn.Result.AVAILABLE, "valid source menu was not remembered");
        f.player().closeContainer();
        h.assertTrue(f.player().containerMenu == f.player().inventoryMenu, "native close did not reach the player inventory");
        return ticket;
    }

    @GameTest(template = "test_room")
    public static void returnUsesTheExactSourceTableAndConsumesItsTicket(GameTestHelper h) {
        var f = fixture(h); var player = f.player(); f.table().setItem(4, new ItemStack(Items.DIAMOND, 3));
        h.assertTrue(ProjectTableInventoryReturn.remember(player, f.menu().containerId + 1, UUID.randomUUID())
            == ProjectTableInventoryReturn.Result.INVALID, "an unrelated menu ID established a return target");
        var ticket = leave(h, f);
        h.assertTrue(ProjectTableInventoryReturn.open(player, UUID.randomUUID()) == ProjectTableInventoryReturn.Result.INVALID
            && player.containerMenu == player.inventoryMenu, "a different visit ticket reopened the table");
        h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.OPENED
            && player.opened.size() == 1 && player.opened.getFirst() == f.table()
            && player.containerMenu instanceof ProjectTableMenu reopened && reopened.inventoryReturnTarget() == f.table(),
            "Back did not reopen the exact originating table");
        h.assertTrue(f.table().getItem(4).is(Items.DIAMOND) && f.table().getItem(4).getCount() == 3
            && player.getInventory().countItem(Items.DIAMOND) == 0, "returning moved or duplicated table materials");
        player.closeContainer();
        h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.INVALID
            && player.opened.size() == 1, "a consumed return ticket opened another table visit");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void distantReplacedCancelledAndExitedTargetsLeaveInventoryOpen(GameTestHelper h) {
        for (int reason = 0; reason < 4; reason++) {
            var f = fixture(h); var player = f.player(); var ticket = leave(h, f);
            switch (reason) {
                case 0 -> player.setPos(f.at().getX() + 20, f.at().getY(), f.at().getZ());
                case 1 -> {
                    h.getLevel().setBlockAndUpdate(f.at(), Blocks.AIR.defaultBlockState());
                    h.getLevel().setBlockAndUpdate(f.at(), ProjectTableContent.BLOCK.get().defaultBlockState());
                }
                case 2 -> ProjectTableInventoryReturn.cancel(player, ticket);
                default -> player.closeContainer(); // Leaving Inventory retires its visit, even if Inventory is opened again.
            }
            h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.INVALID
                && player.containerMenu == player.inventoryMenu && player.opened.isEmpty(),
                "unavailable/stale target reopened or closed Inventory, case " + reason);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void cursorBlocksBothDirectionsWithoutDroppingOrDuplicatingItems(GameTestHelper h) {
        var f = fixture(h); var player = f.player(); var cursor = new ItemStack(Items.DIAMOND, 3);
        f.menu().setCarried(cursor.copy());
        h.assertTrue(ProjectTableInventoryReturn.remember(player, f.menu().containerId, UUID.randomUUID())
            == ProjectTableInventoryReturn.Result.INVALID && ItemStack.matches(f.menu().getCarried(), cursor),
            "leaving the table accepted or altered a carried stack");
        f.menu().setCarried(ItemStack.EMPTY); var ticket = leave(h, f);
        for (int slot = 0; slot < player.getInventory().items.size(); slot++)
            player.getInventory().items.set(slot, new ItemStack(Items.DIRT, 64));
        player.inventoryMenu.setCarried(cursor.copy());
        h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.BLOCKED
            && player.containerMenu == player.inventoryMenu && ItemStack.matches(player.inventoryMenu.getCarried(), cursor)
            && player.getInventory().countItem(Items.DIAMOND) == 0 && player.opened.isEmpty(),
            "Back closed a full inventory onto its carried stack or duplicated the cursor");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4)).stream()
            .noneMatch(item -> item.getItem().is(Items.DIAMOND)), "blocked Back dropped the carried diamonds");
        player.getInventory().items.set(0, cursor.copy()); player.inventoryMenu.setCarried(ItemStack.EMPTY);
        h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.OPENED
            && player.getInventory().countItem(Items.DIAMOND) == 3,
            "putting down the cursor lost the valid return visit or changed the held item count");
        h.succeed();
    }
}
