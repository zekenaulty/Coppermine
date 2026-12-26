package dev.zythis.coppermine;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #483: the Inventory header always targets the worn belt, regardless of which storage is open above it. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WornBeltMoveGameTests {
    private static ItemStack belt(int pages) {
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        var data = BeltContent.read(belt);
        data.putInt("Pages", pages);
        BeltContent.write(belt, data);
        return belt;
    }

    private static void wear(ServerPlayer player, ItemStack belt) {
        if (ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("belt").orElseThrow().getStacks().setStackInSlot(0, belt);
        else player.setItemSlot(EquipmentSlot.CHEST, belt);
    }

    private static CountedTableDrawer stock(ServerPlayer p, ItemStack belt) {
        return BeltContent.storage(BeltContent.read(belt), p.registryAccess());
    }

    private static void expect(GameTestHelper h, ServerPlayer p, StationNotice.Kind expected) {
        var panel = ((StationPlayerMenu) p.containerMenu).playerInventory();
        var messages = new ArrayList<StationNotice.Kind>();
        StationNotice.sink = (player, kind) -> { if (player == p) messages.add(kind); };
        try {
            boolean moved = p.containerMenu.clickMenuButton(p, panel.moveInventoryAction());
            h.assertTrue(messages.equals(List.of(expected)) && moved == (expected == StationNotice.Kind.MOVE_DONE
                    || expected == StationNotice.Kind.MOVE_PARTIAL), "expected " + expected + ", got " + messages);
        } finally { StationNotice.sink = null; }
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void moveInventoryMergesAcrossFilteredPagesAndKeepsEveryOtherSlot(GameTestHelper h) {
        var player = new ProjectTableGameTests.Bench(h).p;
        var inv = player.getInventory();
        var belt = belt(2);
        wear(player, belt);
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH, 11));
        if (ModList.get().isLoaded("curios")) top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow()
                .getStacksHandler("back").orElseThrow().getStacks().setStackInSlot(0, new ItemStack(EquipmentContent.HARNESS.get()));
        var menu = new BeltMenu(22, inv, BeltContent.identify(belt), null, null);
        player.containerMenu = menu;
        for (int i = 0; i < 9; i++) inv.setItem(i, ProjectTableGameTests.marked(Items.GLASS, "Keep " + i, i + 1));
        inv.selected = 6;
        var equipment = menu.playerInventory().equipmentSlots();
        var before = equipment.stream().map(e -> e.slot().getItem().copy()).toList();
        for (int i = 0; i < 26; i++) inv.setItem(9 + i, ProjectTableGameTests.marked(Items.BOOK, "Filler " + i, 1));
        inv.setItem(35, new ItemStack(Items.OAK_LOG, 62));
        expect(h, player, StationNotice.Kind.MOVE_DONE);
        for (int i = 9; i < 36; i++) h.assertTrue(inv.getItem(i).isEmpty(), "missed main slot " + i);
        for (int i = 9; i < 12; i++) inv.setItem(i, new ItemStack(Items.OAK_LOG, 64));
        expect(h, player, StationNotice.Kind.MOVE_DONE);
        menu.setViewRules(new ItemFilters.Rules(Map.of(ItemFilters.Category.BUILDING, ItemFilters.Mode.HIDE), Set.of()));
        var named = ProjectTableGameTests.marked(Items.OAK_LOG, "Keepsake", 4);
        inv.setItem(9, new ItemStack(Items.OAK_LOG, 10));
        inv.setItem(22, named.copy());
        inv.setItem(35, new ItemStack(Items.BIRCH_LOG, 7));
        expect(h, player, StationNotice.Kind.MOVE_PARTIAL);
        var after = belt.copy();
        expect(h, player, StationNotice.Kind.BELT_FULL);
        var drawer = stock(player, belt);
        h.assertTrue(ItemStack.matches(after, belt) && menu.hiddenByFilters() == 3 && drawer.occupiedGroups() == 29
                && drawer.count(26) == 256 && drawer.exactCount(new ItemStack(Items.OAK_LOG)) == 256
                && drawer.exactCount(named) == 4 && drawer.exactCount(new ItemStack(Items.BIRCH_LOG)) == 7
                && ItemStack.matches(drawer.preview(27), named) && drawer.preview(28).is(Items.BIRCH_LOG),
                "a hidden group, component variant, second page or repeat lost stock");
        for (int i = 0; i < 26; i++) h.assertTrue(ItemStack.matches(drawer.preview(i),
                ProjectTableGameTests.marked(Items.BOOK, "Filler " + i, 1)), "filler changed at " + i);
        for (int i = 9; i < 36; i++) h.assertTrue(ItemStack.matches(inv.getItem(i),
                i == 9 ? new ItemStack(Items.OAK_LOG, 8) : ItemStack.EMPTY), "remainder at wrong slot " + i);
        for (int i = 0; i < 9; i++) h.assertTrue(ItemStack.matches(inv.getItem(i),
                ProjectTableGameTests.marked(Items.GLASS, "Keep " + i, i + 1)), "hotbar changed at " + i);
        for (int i = 0; i < equipment.size(); i++) {
            var held = equipment.get(i).slot().getItem();
            if (held != belt) h.assertTrue(ItemStack.matches(before.get(i), held), "changed " + equipment.get(i).key());
        }
        h.assertTrue(inv.selected == 6 && BeltContent.worn(player) == belt && menu.getCarried().isEmpty()
                && h.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(1)).isEmpty(),
                "changed hotbar selection, equipped belt, cursor or ground items");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void moveInventoryWritesTheLiveWornWorkbenchWithoutTouchingGridOrOutput(GameTestHelper h) {
        var p = new ProjectTableGameTests.Bench(h).p;
        var belt = belt(1);
        wear(p, belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, new ItemStack(ProjectTableContent.ITEM.get()), p) == 1, "missing fitted table");
        var work = BeltWorkshop.live(p, belt);
        var table = work.table();
        table.setItem(4, new ItemStack(Items.OAK_LOG));
        var menu = new ProjectTableMenu(21, p.getInventory(), table);
        p.containerMenu = menu;
        menu.broadcastChanges();
        var output = menu.getSlot(0).getItem().copy();
        h.assertTrue(output.is(Items.OAK_PLANKS), "missing grid preview");
        p.getInventory().setItem(9, new ItemStack(Items.OAK_LOG, 13));
        int action = menu.playerInventory().moveInventoryAction();
        var bytes = new FriendlyByteBuf(Unpooled.buffer());
        try {
            ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(bytes, new ServerboundContainerButtonClickPacket(menu.containerId, action));
            var packet = ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(bytes);
            h.assertTrue(action == packet.buttonId() && action < StationPlayerInventory.BELT_PAGE, "lost signed action");
            p.connection.handleContainerButtonClick(packet);
        } finally { bytes.release(); }
        h.assertTrue(menu.stillValid(p) && BeltContent.worn(p) == belt && p.getInventory().getItem(9).isEmpty()
                && table.beltStorage().typeCount(Items.OAK_LOG) == 13 && stock(p, belt).typeCount(Items.OAK_LOG) == 13
                && ItemStack.matches(table.getItem(4), new ItemStack(Items.OAK_LOG)) && ItemStack.matches(menu.getSlot(0).getItem(), output),
                "the open workshop diverged from saved stock or spent its recipe");
        work.changed();
        expect(h, p, StationNotice.Kind.MOVE_EMPTY);
        h.assertTrue(stock(p, belt).typeCount(Items.OAK_LOG) == 13, "a later workshop save lost the deposit");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void moveInventoryIgnoresASeparateHeldHostAndPreservesTheCursorAction(GameTestHelper h) {
        var p = new ProjectTableGameTests.Bench(h).p;
        var held = belt(1);
        var worn = belt(1);
        wear(p, worn);
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        var menu = new BeltMenu(20, p.getInventory(), BeltContent.identify(held), InteractionHand.MAIN_HAND, null);
        p.containerMenu = menu;
        menu.broadcastChanges();
        var spare = belt(1);
        p.getInventory().setItem(9, spare);
        p.getInventory().setItem(10, new ItemStack(Items.DIAMOND, 12));
        menu.setCarried(new ItemStack(Items.STICK, 7));
        h.assertTrue(!menu.clickMenuButton(p, menu.playerInventory().moveInventoryAction()) && menu.getCarried().getCount() == 7
                && stock(p, worn).empty() && stock(p, held).empty(), "a carried stack allowed a bulk move");
        h.assertTrue(menu.clickMenuButton(p, StationPlayerInventory.INSERT_BELT) && stock(p, held).typeCount(Items.STICK) == 7
                && menu.getCarried().isEmpty(), "+ Belt lost its own target");
        var original = held.copy();
        expect(h, p, StationNotice.Kind.MOVE_PARTIAL);
        expect(h, p, StationNotice.Kind.MOVE_INELIGIBLE);
        h.assertTrue(p.getMainHandItem() == held && ItemStack.matches(original, held)
                && p.getInventory().getItem(9) == spare && p.getInventory().getItem(10).isEmpty()
                && stock(p, worn).typeCount(Items.DIAMOND) == 12 && stock(p, worn).occupiedGroups() == 1,
                "bulk targeted the open belt, nested a belt or lost payment");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void moveInventoryRejectsStaleBeltButtonsEvenAfterARefresh(GameTestHelper h) {
        var b = new ProjectTableGameTests.Bench(h);
        var p = b.p;
        var old = belt(1);
        wear(p, old);
        b.item(0, Items.STONE, 3);
        b.item(9, Items.IRON_INGOT, 4);
        var menu = b.open(p);
        var panel = menu.playerInventory();
        int action = panel.moveInventoryAction();
        p.getInventory().setItem(35, new ItemStack(Items.COAL, 9));
        var next = old.copy();
        wear(p, next);
        h.assertFalse(menu.clickMenuButton(p, action), "stale click followed an unsynchronized belt swap");
        menu.broadcastChanges();
        h.assertTrue(panel.moveInventoryAction() != action && !menu.clickMenuButton(p, action)
                && stock(p, old).empty() && stock(p, next).empty(), "a broadcast revived a stale button");
        h.assertTrue(menu.clickMenuButton(p, StationPlayerInventory.BELT)
                && !menu.clickMenuButton(p, panel.moveInventoryAction()), "the hidden inventory was swept");
        menu.clickMenuButton(p, StationPlayerInventory.INVENTORY);
        expect(h, p, StationNotice.Kind.MOVE_DONE);
        h.assertTrue(stock(p, next).typeCount(Items.COAL) == 9 && p.getInventory().getItem(35).isEmpty(), "fresh button failed");
        b.slot(0, new ItemStack(Items.STONE, 3));
        b.slot(9, new ItemStack(Items.IRON_INGOT, 4));
        wear(p, belt(0));
        menu.broadcastChanges();
        p.getInventory().setItem(9, new ItemStack(Items.EMERALD, 8));
        expect(h, p, StationNotice.Kind.MOVE_NO_STORAGE);
        wear(p, ItemStack.EMPTY);
        p.setItemInHand(InteractionHand.OFF_HAND, old);
        menu.broadcastChanges();
        expect(h, p, StationNotice.Kind.MOVE_NO_STORAGE);
        h.assertTrue(stock(p, old).empty() && p.getInventory().getItem(9).getCount() == 8, "offhand alone counted as worn");
        h.succeed();
    }
}
