package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The worn belt in place of the bag, in any menu that shows the player's 27 main slots (#955).
 *
 * <p>The open menu never learns about the belt: it gains no slots, so its indices and Shift-click ranges stay valid.
 * The server moves stock between the belt and the cursor, and everything the machine then receives is an ordinary
 * click under its own rules. Station menus keep their built-in {@link StationPlayerInventory} instead.
 */
public final class BeltSwitch {
    /** Menus that must not get the switch, because they have their own or don't work with it. */
    public static final TagKey<MenuType<?>> EXCLUDED = TagKey.create(Registries.MENU, Copperline.id("no_belt_switch"));
    public static final int PAGE = 27;
    private static final int MAIN = 36;

    public enum Gesture {
        /** Belt cell and cursor. */ PICKUP,
        /** Belt cell to the machine. */ SEND,
        /** Machine or hotbar slot, by its usual Shift-click, with what would reach the hidden bag going to the belt. */ FETCH
    }

    /** {@code target} is a belt cell, or a menu slot for FETCH. {@code expected} is the item the player saw there. */
    public record Click(int menuId, Gesture gesture, int button, int target, ItemStack expected) implements CustomPacketPayload {
        public static final Type<Click> TYPE = new Type<>(Copperline.id("belt_switch"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Click> CODEC = StreamCodec.of((buf, c) -> {
            buf.writeVarInt(c.menuId); buf.writeEnum(c.gesture); buf.writeByte(c.button); buf.writeVarInt(c.target);
            ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, c.expected);
        }, buf -> new Click(buf.readVarInt(), buf.readEnum(Gesture.class), buf.readByte(), buf.readVarInt(),
            ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));
        @Override public Type<Click> type() { return TYPE; }
        static void handle(Click click, IPayloadContext context) {
            context.enqueueWork(() -> { if (context.player() instanceof ServerPlayer player) BeltSwitch.handle(player, click); });
        }
    }

    private BeltSwitch() {}

    /** The 27 main inventory slots in order, or an empty list where the switch doesn't apply. */
    public static List<Slot> bag(AbstractContainerMenu menu, Player player) {
        if (menu instanceof StationPlayerMenu || menu instanceof InventoryMenu || excluded(menu)) return List.of();
        var found = new Slot[PAGE];
        for (var slot : menu.slots) {
            if (slot.container != player.getInventory()) continue;
            int i = slot.getContainerSlot() - 9;
            if (i < 0 || i >= PAGE) continue;
            // A repeated, hidden or look-but-don't-touch bag isn't one the player can work from.
            if (found[i] != null || !slot.isActive() || !slot.mayPickup(player)) return List.of();
            found[i] = slot;
        }
        for (var slot : found) if (slot == null) return List.of();
        return List.of(found);
    }

    private static boolean excluded(AbstractContainerMenu menu) {
        try { return BuiltInRegistries.MENU.wrapAsHolder(menu.getType()).is(EXCLUDED); }
        catch (UnsupportedOperationException untyped) { return true; } // Opened by other means than an ordinary menu.
    }

    /** What the worn belt holds, for display. */
    public static View view(Player player) {
        var belt = BeltContent.worn(player);
        return belt.isEmpty() ? View.NONE : new View(BeltContent.storage(BeltContent.read(belt), player.registryAccess()));
    }
    public static final class View {
        public static final View NONE = new View(new CountedTableDrawer(0));
        private final CountedTableDrawer drawer;
        private View(CountedTableDrawer drawer) { this.drawer = drawer; }
        public int pages() { return drawer.size() / PAGE; }
        public int cells() { return drawer.size(); }
        public int count(int cell) { return drawer.count(cell); }
        public ItemStack shown(int cell) { return BeltSwitch.shown(drawer, cell); }
    }
    private static ItemStack shown(CountedTableDrawer drawer, int cell) {
        return drawer.count(cell) == 0 ? ItemStack.EMPTY : drawer.preview(cell).copyWithCount(1);
    }

    static boolean handle(ServerPlayer player, Click click) {
        var menu = player.containerMenu;
        if (menu.containerId != click.menuId || click.button < 0 || click.button > 1 || player.isSpectator()
                || !player.isAlive() || FoldGallery.inside(player) || !menu.stillValid(player)) return false;
        var bag = bag(menu, player);
        var belt = BeltContent.worn(player);
        if (bag.isEmpty() || belt.isEmpty()) return false;
        boolean done = switch (click.gesture) {
            case PICKUP -> pickup(player, menu, belt, click);
            case SEND -> send(player, menu, bag.getLast(), belt, click);
            case FETCH -> fetch(player, menu, belt, click.target);
        };
        menu.broadcastChanges();
        return done;
    }

    /** The belt may have changed since the player looked. Then nothing moves, and the refreshed view shows why. */
    private static boolean stale(CountedTableDrawer drawer, Click click) {
        if (click.target < 0 || click.target >= drawer.size()) return true;
        var now = shown(drawer, click.target);
        return now.isEmpty() != click.expected.isEmpty()
            || !now.isEmpty() && !ItemStack.isSameItemSameComponents(now, click.expected);
    }

    private static boolean pickup(ServerPlayer player, AbstractContainerMenu menu, ItemStack belt, Click click) {
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, player.registryAccess());
        if (stale(drawer, click)) return false;
        var cursor = menu.getCarried();
        if (cursor.isEmpty()) {
            if (click.expected.isEmpty()) return false;
            menu.setCarried(click.button == 1 ? drawer.withdrawHalf(click.target) : drawer.withdraw(click.target, 64, false));
            BeltContent.saveStorage(belt, data, drawer, player.registryAccess());
            WorkshopCursor.watch(player);
            ((BeltLoan.Holder) menu).coppermine$beltLoan(new BeltLoan(belt, click.target, menu.getCarried().copy()));
            return true;
        }
        if (!BeltContent.canStore(player, cursor)) { StationNotice.leftOver(player, cursor); return false; }
        int offer = click.button == 1 ? 1 : cursor.getCount();
        var rest = drawer.deposit(click.target, cursor.copyWithCount(offer), false);
        if (rest.getCount() < offer) BeltContent.saveStorage(belt, data, drawer, player.registryAccess());
        menu.setCarried(cursor.copyWithCount(cursor.getCount() - offer + rest.getCount()));
        StationNotice.leftOver(player, rest);
        return rest.getCount() < offer;
    }

    /** One real bag slot is lent to the machine's own Shift-click. Whatever the machine didn't take returns to the belt. */
    private static boolean send(ServerPlayer player, AbstractContainerMenu menu, Slot proxy, ItemStack belt, Click click) {
        if (!menu.getCarried().isEmpty()) return false;
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, player.registryAccess());
        if (click.expected.isEmpty() || stale(drawer, click)) return false;
        var taken = drawer.withdraw(click.target, 64, false);
        if (taken.isEmpty()) return false;
        // Paid before the machine sees it, so no nested save can find the items in both places.
        BeltContent.saveStorage(belt, data, drawer, player.registryAccess());
        var key = taken.copyWithCount(1);
        int lent = taken.getCount(), back = 0, at = proxy.getContainerSlot();
        var inventory = player.getInventory();
        var before = snapshot(inventory);
        var held = inventory.items.get(at);
        inventory.items.set(at, taken);
        try { menu.clicked(proxy.index, 0, ClickType.QUICK_MOVE, player); }
        finally {
            var left = inventory.items.get(at);
            inventory.items.set(at, held);
            if (ItemStack.isSameItemSameComponents(left, key)) { back = left.getCount(); left = ItemStack.EMPTY; }
            // Shift-click often falls back to the hotbar. Those slots belong to the hidden bag's side of the screen.
            for (int i = 0; i < MAIN; i++) {
                if (i == at) continue;
                int gain = gain(before[i], inventory.items.get(i), key);
                if (gain > 0) { shrink(inventory, i, gain); back += gain; }
            }
            give(player, deposit(player, belt, click.target, key, back));
            give(player, left); // A machine may have swapped its own item into the slot.
            inventory.setChanged();
        }
        return back < lent;
    }

    /** The native Shift-click runs first. Only what it added to the player's slots then moves on to the belt. */
    private static boolean fetch(ServerPlayer player, AbstractContainerMenu menu, ItemStack belt, int index) {
        if (!menu.getCarried().isEmpty() || index < 0 || index >= menu.slots.size()) return false;
        var slot = menu.getSlot(index);
        var inventory = player.getInventory();
        boolean own = slot.container == inventory;
        if (!slot.isActive() || !slot.hasItem() || own && slot.getContainerSlot() >= 9) return false;
        // A full bag would refuse what the belt has room for, so set one stack aside during the click. A hotbar stack
        // can only go to the main slots, so an empty hotbar slot is no help to it.
        int at = MAIN - 1;
        boolean full = inventory.items.subList(own ? 9 : 0, MAIN).stream().noneMatch(ItemStack::isEmpty);
        boolean lend = full && room(player, belt, slot.getItem());
        var held = lend ? inventory.items.set(at, ItemStack.EMPTY) : ItemStack.EMPTY;
        var before = snapshot(inventory);
        try { menu.clicked(index, 0, ClickType.QUICK_MOVE, player); }
        finally {
            if (lend) {
                var delivered = inventory.items.set(at, held);
                if (!delivered.isEmpty()) give(player, deposit(player, belt, -1, delivered, delivered.getCount()));
            }
        }
        for (int i = own ? 9 : 0; i < MAIN; i++) {
            if (lend && i == at) continue;
            var now = inventory.items.get(i);
            int gain = gain(before[i], now, now);
            if (gain <= 0 || !BeltContent.canStore(player, now)) continue;
            shrink(inventory, i, gain - deposit(player, belt, -1, now, gain).getCount());
        }
        inventory.setChanged();
        return true;
    }

    private static boolean room(ServerPlayer player, ItemStack belt, ItemStack stack) {
        return !stack.isEmpty() && BeltContent.canStore(player, stack)
            && BeltContent.storage(BeltContent.read(belt), player.registryAccess())
                .deposit(-1, stack.copyWithCount(stack.getMaxStackSize()), true).isEmpty();
    }
    private static ItemStack[] snapshot(Inventory inventory) {
        var slots = new ItemStack[MAIN];
        for (int i = 0; i < MAIN; i++) slots[i] = inventory.items.get(i).copy();
        return slots;
    }
    private static int gain(ItemStack before, ItemStack now, ItemStack key) {
        if (now.isEmpty() || !ItemStack.isSameItemSameComponents(now, key)) return 0;
        return before.isEmpty() ? now.getCount() : ItemStack.isSameItemSameComponents(before, now) ? now.getCount() - before.getCount() : 0;
    }
    private static void shrink(Inventory inventory, int slot, int amount) {
        var stack = inventory.items.get(slot);
        stack.shrink(amount);
        if (stack.isEmpty()) inventory.items.set(slot, ItemStack.EMPTY);
    }
    /** Returns what the belt has no room for. */
    static ItemStack deposit(ServerPlayer player, ItemStack belt, int cell, ItemStack key, int count) {
        if (count <= 0) return ItemStack.EMPTY;
        var stack = key.copyWithCount(count);
        if (!BeltContent.canStore(player, stack)) return stack;
        var data = BeltContent.read(belt);
        var drawer = BeltContent.storage(data, player.registryAccess());
        var rest = drawer.deposit(cell, stack, false);
        if (rest.getCount() < count) BeltContent.saveStorage(belt, data, drawer, player.registryAccess());
        return rest;
    }
    private static void give(ServerPlayer player, ItemStack stack) {
        if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack);
    }
}
