package dev.zythis.coppermine;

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
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.LockCode;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import top.theillusivec4.curios.common.inventory.container.CuriosContainer;
import top.theillusivec4.curios.common.inventory.container.CuriosContainerProvider;

/** Validate navigation authority and cursor conservation independently of the native client click review. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class ProjectTableReturnGameTests {
    private static final class Viewer extends ServerPlayer {
        final List<MenuProvider> opened = new ArrayList<>();
        final List<UUID> retiredTickets = new ArrayList<>();
        final List<Integer> clientCloses = new ArrayList<>();
        private int nextMenu = 20;
        Viewer(GameTestHelper h) {
            super(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "TableReturnQA"), ClientInformation.createDefault());
            var wire = new Connection(PacketFlow.SERVERBOUND); new io.netty.channel.embedded.EmbeddedChannel(wire);
            connection = new ServerGamePacketListenerImpl(server, wire, this, CommonListenerCookie.createInitial(getGameProfile(), false)) {
                @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) {
                    if (outbound instanceof ClientboundContainerClosePacket closed) clientCloses.add(closed.getContainerId());
                    if (outbound instanceof ClientboundCustomPayloadPacket custom
                            && custom.payload() instanceof ProjectTableReturnClosedPayload closed)
                        retiredTickets.add(closed.ticket());
                }
            };
            setGameMode(GameType.SURVIVAL); setShiftKeyDown(false); setNoGravity(true);
        }
        // Detached players have no client. Create real menus and preserve native close/open event ordering;
        // only packet transmission and the client synchronizer are omitted.
        @Override public OptionalInt openMenu(MenuProvider provider, Consumer<RegistryFriendlyByteBuf> extra) {
            if (containerMenu != inventoryMenu) {
                if (provider.shouldTriggerClientSideContainerClosingOnOpen()) closeContainer();
                else doCloseContainer();
            }
            var menu = provider.createMenu(++nextMenu, getInventory(), this);
            if (menu == null) return OptionalInt.empty();
            opened.add(provider); containerMenu = menu;
            NeoForge.EVENT_BUS.post(new PlayerContainerEvent.Open(this, menu));
            return OptionalInt.of(menu.containerId);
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

    private static net.minecraft.world.inventory.AbstractContainerMenu accessories(GameTestHelper h, Viewer player) {
        h.assertTrue(player.openMenu(new CuriosContainerProvider()).isPresent()
            && player.containerMenu instanceof CuriosContainer, "the real Curios inventory did not open");
        return player.containerMenu;
    }

    @GameTest(template = "test_room")
    public static void accessoryRoundTripsKeepTheOriginalTableVisit(GameTestHelper h) {
        var f = fixture(h); var player = f.player(); var ticket = leave(h, f);
        for (int roundTrip = 0; roundTrip < 3; roundTrip++) {
            accessories(h, player);
            // Curios' vanilla-inventory toggle uses doCloseContainer, not a new player InventoryMenu.
            player.doCloseContainer();
            h.assertTrue(player.containerMenu == player.inventoryMenu, "Curios did not return to ordinary Inventory");
        }
        h.assertTrue(player.retiredTickets.isEmpty()
            && ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.OPENED
            && player.opened.getLast() == f.table(), "accessory round trips lost the original table return");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void backFromAccessoriesClosesItsCraftingGridSafely(GameTestHelper h) {
        var f = fixture(h); var player = f.player(); var ticket = leave(h, f);
        var curios = accessories(h, player);
        curios.getSlot(1).set(new ItemStack(Items.DIAMOND, 3));
        h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.OPENED
            && player.opened.getLast() == f.table()
            && player.getInventory().countItem(Items.DIAMOND) == 3
            && curios.getSlot(1).getItem().isEmpty(), "Back from accessories lost, duplicated or retained crafting inputs");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4)).stream()
            .noneMatch(item -> item.getItem().is(Items.DIAMOND)), "accessory Back dropped crafting inputs");
        player.closeContainer();
        h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.INVALID,
            "direct accessory Back did not consume its ticket");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void accessoryAndInventoryCursorsBothBlockBack(GameTestHelper h) {
        for (boolean inventoryCursor : new boolean[] { false, true }) {
            var f = fixture(h); var player = f.player(); var ticket = leave(h, f);
            var curios = accessories(h, player); var cursor = new ItemStack(Items.DIAMOND, 3);
            for (int slot = 0; slot < player.getInventory().items.size(); slot++)
                player.getInventory().items.set(slot, new ItemStack(Items.DIRT, 64));
            var holding = inventoryCursor ? player.inventoryMenu : curios;
            holding.setCarried(cursor.copy());
            h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.BLOCKED
                && player.containerMenu == curios && ItemStack.matches(holding.getCarried(), cursor)
                && player.getInventory().countItem(Items.DIAMOND) == 0 && player.opened.size() == 1,
                "accessory Back closed or changed a carried stack, inventory cursor: " + inventoryCursor);
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(4)).stream()
                .noneMatch(item -> item.getItem().is(Items.DIAMOND)), "blocked accessory Back dropped the cursor");
            player.getInventory().items.set(0, cursor.copy()); holding.setCarried(ItemStack.EMPTY);
            h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.OPENED
                && player.opened.getLast() == f.table() && player.getInventory().countItem(Items.DIAMOND) == 3,
                "putting down an accessory cursor lost the return visit or changed its items");
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void beltWorkshopRefineryAndSkillsDetoursKeepTheOriginalTable(GameTestHelper h) {
        var f = fixture(h); var player = f.player();
        var belt = new ItemStack(BeltContent.BELT.get()); BeltContent.identify(belt);
        player.setItemSlot(EquipmentSlot.CHEST, belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(AdvancedWorksContent.REFINERY_ITEM.get()), player) == 1,
            "test belt did not accept its refinery");
        var ticket = leave(h, f); var work = BeltWorkshop.live(player, belt); int closes = player.clientCloses.size();
        BeltContent.openBelt(player);
        h.assertTrue(player.containerMenu instanceof BeltMenu, "belt supplies did not open");
        h.assertTrue(player.containerMenu.clickMenuButton(player, BeltMenu.OPEN_WORKBENCH)
            && player.containerMenu instanceof ProjectTableMenu table && table.inventoryReturnTarget() == work.table(),
            "belt workbench detour did not use its real table");
        AdvancedWorksContent.openPlant(player, work.refinery(), AdvancedRefineryMenu.PLANT);
        h.assertTrue(player.containerMenu instanceof AdvancedRefineryMenu refinery && refinery.beltWorkshop(),
            "belt refinery detour did not open");
        work.refinery().openPortableControls(player);
        h.assertTrue(player.containerMenu instanceof BeltMenu, "refinery did not return to its original belt menu");
        h.assertTrue(player.containerMenu.clickMenuButton(player, BeltMenu.OPEN_REFINERY)
            && player.containerMenu instanceof AdvancedRefineryMenu, "belt menu did not reopen its refinery");
        player.doCloseContainer(); // The explicit Inventory button closes this related menu.
        SkillTreeMenu.open(player);
        h.assertTrue(player.containerMenu instanceof SkillTreeMenu, "skills detour did not open");
        player.doCloseContainer();
        accessories(h, player); player.doCloseContainer();
        h.assertTrue(player.clientCloses.size() == closes && player.retiredTickets.isEmpty()
            && ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.OPENED
            && player.opened.getLast() == f.table(), "a personal detour closed the client to the world or lost the original physical table");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void stationBeltShortcutKeepsTheSourceUntilItCanOpenAndPreservesBack(GameTestHelper h) {
        var f = fixture(h); var player = f.player();
        h.getLevel().setBlockAndUpdate(f.at(), Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(f.at(), AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var refinery = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(f.at()); var table = refinery.table();
        var workbench = new ProjectTableMenu(8, player.getInventory(), table); player.containerMenu = workbench;
        var ticket = leave(h, new Fixture(player, table, f.at(), workbench)); int closes = player.clientCloses.size();
        AdvancedWorksContent.openPlant(player, refinery, AdvancedRefineryMenu.PLANT);
        var source = player.containerMenu; int opened = player.opened.size();
        h.assertTrue(!BeltContent.openFromInventoryKey(player) && player.containerMenu == source
            && player.opened.size() == opened, "a missing belt closed the source refinery");

        var belt = new ItemStack(BeltContent.BELT.get()); BeltContent.identify(belt);
        player.setItemSlot(EquipmentSlot.CHEST, belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), player) == 1,
            "test belt did not accept its table");
        var fitted = BeltWorkshop.live(player, belt).table();
        var unlocked = fitted.saveCustomOnly(player.registryAccess()); var locked = unlocked.copy();
        new LockCode("Workshop key").addToTag(locked); fitted.loadCustomOnly(locked, player.registryAccess());
        h.assertTrue(!BeltContent.openFromInventoryKey(player) && player.containerMenu == source
            && player.opened.size() == opened && player.clientCloses.size() == closes,
            "a locked belt workshop discarded the source refinery before refusing access");
        fitted.loadCustomOnly(unlocked, player.registryAccess());
        var cursor = new ItemStack(Items.DIAMOND, 3);
        for (var holding : List.of(source, player.inventoryMenu)) {
            holding.setCarried(cursor.copy());
            h.assertTrue(!BeltContent.openFromInventoryKey(player) && player.containerMenu == source
                && ItemStack.matches(holding.getCarried(), cursor) && player.opened.size() == opened,
                "the station shortcut closed its source or changed a carried stack");
            holding.setCarried(ItemStack.EMPTY);
        }
        h.assertTrue(BeltContent.openFromInventoryKey(player)
            && player.containerMenu instanceof ProjectTableMenu beltTable
            && beltTable.inventoryReturnTarget() == BeltWorkshop.live(player, belt).table(),
            "the validated station shortcut did not open the worn belt workshop");
        player.doCloseContainer();
        h.assertTrue(player.clientCloses.size() == closes && player.retiredTickets.isEmpty()
            && ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.OPENED
            && player.opened.getLast() == table, "the station-to-belt shortcut closed the client to the world or lost the original refinery return");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void unrelatedMenusRetireTheVisitAndNotifyTheClient(GameTestHelper h) {
        for (int destination = 0; destination < 3; destination++) {
            var f = fixture(h); var player = f.player(); var ticket = leave(h, f);
            switch (destination) {
                case 0 -> player.openMenu(new SimpleMenuProvider((id, inventory, owner) -> ChestMenu.threeRows(id, inventory),
                    Component.literal("Unrelated chest")));
                case 1 -> {
                    var at = f.at().offset(2, 0, 0);
                    h.getLevel().setBlockAndUpdate(at, ProjectTableContent.BLOCK.get().defaultBlockState());
                    player.openMenu((ProjectTableEntity) h.getLevel().getBlockEntity(at), at);
                }
                default -> {
                    var at = f.at().offset(2, 0, 0);
                    h.getLevel().setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
                    h.getLevel().setBlockAndUpdate(at, AdvancedWorksContent.REFINERY.get().defaultBlockState());
                    var refinery = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(at);
                    AdvancedWorksContent.openPlant(player, refinery, AdvancedRefineryMenu.PLANT);
                }
            }
            h.assertTrue(player.retiredTickets.equals(List.of(ticket)), "unrelated menu did not retire the client ticket, case " + destination);
            player.doCloseContainer();
            h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.INVALID
                && player.containerMenu == player.inventoryMenu, "an unrelated menu kept a stale table return, case " + destination);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void changingTheSourceBeltInAccessoriesRejectsItsOldWorkshop(GameTestHelper h) {
        var f = fixture(h); var player = f.player();
        var belt = new ItemStack(BeltContent.BELT.get()); BeltContent.identify(belt);
        player.setItemSlot(EquipmentSlot.CHEST, belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), player) == 1,
            "test belt did not accept its table");
        player.closeContainer();
        h.assertTrue(BeltContent.openFromInventoryKey(player) && player.containerMenu instanceof ProjectTableMenu,
            "the source belt workshop did not open");
        var source = (ProjectTableMenu) player.containerMenu; var ticket = UUID.randomUUID();
        h.assertTrue(ProjectTableInventoryReturn.remember(player, source.containerId, ticket)
            == ProjectTableInventoryReturn.Result.AVAILABLE, "the portable source table was not remembered");
        player.closeContainer(); var curios = accessories(h, player); int opened = player.opened.size();
        // A replacement can retain the serialized BeltId, but it is no longer the actual source stack.
        player.setItemSlot(EquipmentSlot.CHEST, belt.copy());
        h.assertTrue(ProjectTableInventoryReturn.open(player, ticket) == ProjectTableInventoryReturn.Result.INVALID
            && player.containerMenu == curios && player.opened.size() == opened,
            "replacing the worn belt reopened its stale workshop or closed accessories");
        h.succeed();
    }
}
