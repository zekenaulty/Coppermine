package dev.zythis.coppermine;

import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * JEI's + button with the worn belt as a further source, on any menu with the {@link BeltSwitch} (#955). JEI chooses
 * the items on the client. This carries its choice, and the server plans the whole transfer again from live stock
 * before anything moves. Items come from the grid, then the bag, then the belt.
 *
 * @param grid the machine's recipe slots, emptied first as JEI does
 * @param inventory the other slots JEI may take from and return items to
 * @param complete fill every slot equally, or not at all
 * @param replyId JEI's transfer number, or -1
 */
public record BeltRecipeTransfer(int menuId, List<Integer> grid, List<Integer> inventory, List<Need> needs,
                                 boolean maximum, boolean complete, int replyId) implements CustomPacketPayload {
    /** One set's worth of {@code key} for a recipe slot. */
    public record Need(int to, int count, ItemStack key) {}

    public static final Type<BeltRecipeTransfer> TYPE = new Type<>(Copperline.id("belt_recipe"));
    private static final int MAX_NEEDS = 64, MAX_SLOTS = 512, MAX_BYTES = 30 * 1024;
    public static final StreamCodec<RegistryFriendlyByteBuf, BeltRecipeTransfer> CODEC = StreamCodec.of((out, t) -> {
        out.writeVarInt(t.menuId);
        writeSlots(out, t.grid);
        writeSlots(out, t.inventory);
        out.writeVarInt(t.needs.size());
        for (var need : t.needs) { out.writeVarInt(need.to); out.writeVarInt(need.count); ItemStack.STREAM_CODEC.encode(out, need.key); }
        out.writeBoolean(t.maximum); out.writeBoolean(t.complete); out.writeInt(t.replyId);
    }, in -> {
        if (in.readableBytes() > MAX_BYTES) throw new IllegalArgumentException("Oversized belt recipe");
        int menu = in.readVarInt();
        var grid = readSlots(in);
        var inventory = readSlots(in);
        int size = count(in, MAX_NEEDS);
        var needs = new ArrayList<Need>(size);
        for (int i = 0; i < size; i++) needs.add(new Need(in.readVarInt(), in.readVarInt(), ItemStack.STREAM_CODEC.decode(in)));
        return new BeltRecipeTransfer(menu, grid, inventory, needs, in.readBoolean(), in.readBoolean(), in.readInt());
    });
    private static void writeSlots(RegistryFriendlyByteBuf out, List<Integer> slots) {
        out.writeVarInt(slots.size());
        slots.forEach(out::writeVarInt);
    }
    private static List<Integer> readSlots(RegistryFriendlyByteBuf in) {
        int size = count(in, MAX_SLOTS);
        var slots = new ArrayList<Integer>(size);
        for (int i = 0; i < size; i++) slots.add(in.readVarInt());
        return slots;
    }
    private static int count(RegistryFriendlyByteBuf in, int most) {
        int size = in.readVarInt();
        if (size < 0 || size > most) throw new IllegalArgumentException("Invalid belt recipe size");
        return size;
    }

    public BeltRecipeTransfer { grid = List.copyOf(grid); inventory = List.copyOf(inventory); needs = List.copyOf(needs); }
    @Override public Type<BeltRecipeTransfer> type() { return TYPE; }

    public boolean fits(RegistryAccess registries) {
        if (needs.isEmpty() || needs.size() > MAX_NEEDS || grid.size() > MAX_SLOTS || inventory.size() > MAX_SLOTS) return false;
        var out = new RegistryFriendlyByteBuf(Unpooled.buffer(256, MAX_BYTES), registries);
        try { CODEC.encode(out, this); return true; }
        catch (IndexOutOfBoundsException tooLarge) { return false; }
        finally { out.release(); }
    }

    static void handle(BeltRecipeTransfer request, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) return;
            boolean done = request.apply(player);
            // The client planned from stock that has since changed, so show it what is really there.
            if (!done && player.containerMenu.containerId == request.menuId) player.containerMenu.broadcastFullState();
            if (request.replyId != -1 && ModList.get().isLoaded("jei")) StationJeiOrders.reply(request.replyId, done, context);
        });
    }

    boolean apply(ServerPlayer player) {
        var menu = player.containerMenu;
        if (menu.containerId != menuId || !player.isAlive() || player.isSpectator() || FoldGallery.inside(player)
                || !menu.stillValid(player) || needs.isEmpty() || needs.size() > MAX_NEEDS) return false;
        var belt = BeltContent.worn(player);
        if (belt.isEmpty() || BeltSwitch.bag(menu, player).isEmpty()) return false;

        var seen = new HashSet<Integer>();
        var cells = new ArrayList<Slot>();
        for (int id : grid) {
            if (id < 0 || id >= menu.slots.size() || !seen.add(id)) return false;
            var slot = menu.getSlot(id);
            if (slot.container == player.getInventory() || slot.isFake() || !slot.isActive()) return false;
            if (slot.hasItem() && (!slot.mayPickup(player) || !slot.mayPlace(slot.getItem()))) return false;
            cells.add(slot);
        }
        var bag = new ArrayList<Slot>();
        for (int id : inventory) {
            if (id < 0 || id >= menu.slots.size() || !seen.add(id)) return false;
            var slot = menu.getSlot(id);
            if (slot.isFake()) return false;
            if (slot.allowModification(player)) bag.add(slot); // Rules out results, which accept nothing back.
        }

        // What there is, by exact item.
        var keys = new ArrayList<ItemStack>();
        int[] kind = new int[needs.size()], sets = new int[needs.size()];
        var filled = new HashSet<Integer>();
        for (int i = 0; i < needs.size(); i++) {
            var need = needs.get(i);
            if (!grid.contains(need.to) || !filled.add(need.to) || need.key.isEmpty() || need.count < 1 || need.count > need.key.getMaxStackSize()) return false;
            if (!menu.getSlot(need.to).mayPlace(need.key.copyWithCount(need.count))) return false;
            kind[i] = -1;
            for (int k = 0; k < keys.size(); k++) if (ItemStack.isSameItemSameComponents(keys.get(k), need.key)) kind[i] = k;
            if (kind[i] < 0) { kind[i] = keys.size(); keys.add(need.key.copyWithCount(1)); }
        }
        long[] have = new long[keys.size()];
        var drawer = BeltContent.storage(BeltContent.read(belt), player.registryAccess());
        for (int k = 0; k < have.length; k++) {
            have[k] = drawer.exactCount(keys.get(k));
            for (var slot : cells) if (ItemStack.isSameItemSameComponents(slot.getItem(), keys.get(k))) have[k] += slot.getItem().getCount();
            for (var slot : bag) if (ItemStack.isSameItemSameComponents(slot.getItem(), keys.get(k))) have[k] += slot.getItem().getCount();
        }
        if (!plan(player, kind, have, sets)) return false;

        // Everything in hand came out of a real slot or the belt, and ends in one again.
        var hand = new ArrayList<ItemStack>();
        try {
            for (var slot : cells) if (slot.hasItem()) hand.add(slot.safeTake(Integer.MAX_VALUE, Integer.MAX_VALUE, player));
            for (int i = 0; i < needs.size(); i++) {
                int count = sets[i] * needs.get(i).count;
                if (count == 0) continue;
                var stack = pull(player, belt, hand, bag, keys.get(kind[i]), count);
                if (!stack.isEmpty()) hand.add(menu.getSlot(needs.get(i).to).safeInsert(stack));
            }
        } finally {
            for (var stack : hand) stow(player, belt, bag, stack);
        }
        menu.broadcastChanges();
        return true;
    }

    /** How many sets each recipe slot gets. False if not even one can be filled. */
    private boolean plan(ServerPlayer player, int[] kind, long[] have, int[] sets) {
        boolean together = complete || !maximum;
        boolean any = false;
        for (int round = 0; round < (maximum ? 99 : 1); round++) {
            var left = have.clone();
            var add = new boolean[sets.length];
            boolean all = true, some = false;
            for (int i = 0; i < sets.length; i++) {
                var need = needs.get(i);
                int room = player.containerMenu.getSlot(need.to).getMaxStackSize(need.key);
                if ((sets[i] + 1) * need.count > room || left[kind[i]] < need.count) { all = false; continue; }
                left[kind[i]] -= need.count;
                add[i] = some = true;
            }
            if (together ? !all : !some) break;
            for (int i = 0; i < sets.length; i++) if (add[i]) sets[i]++;
            System.arraycopy(left, 0, have, 0, have.length);
            any = true;
        }
        return any;
    }

    private static ItemStack pull(ServerPlayer player, ItemStack belt, List<ItemStack> hand, List<Slot> bag, ItemStack key, int count) {
        int got = 0;
        for (var stack : hand) if (got < count && ItemStack.isSameItemSameComponents(stack, key)) got += stack.split(count - got).getCount();
        for (var slot : bag) if (got < count && ItemStack.isSameItemSameComponents(slot.getItem(), key))
            got += slot.safeTake(count - got, Integer.MAX_VALUE, player).getCount();
        if (got < count) {
            var data = BeltContent.read(belt);
            var drawer = BeltContent.storage(data, player.registryAccess());
            int paid = 0;
            for (int i = drawer.nextOccupied(0); i >= 0 && got + paid < count; i = drawer.nextOccupied(i + 1))
                while (got + paid < count && ItemStack.isSameItemSameComponents(drawer.preview(i), key))
                    paid += drawer.withdraw(i, count - got - paid, false).getCount();
            if (paid > 0) BeltContent.saveStorage(belt, data, drawer, player.registryAccess());
            got += paid;
        }
        return got == 0 ? ItemStack.EMPTY : key.copyWithCount(got);
    }

    /** Into matching stacks, then empty slots, then the belt. Only then wherever vanilla puts it. */
    private static void stow(ServerPlayer player, ItemStack belt, List<Slot> bag, ItemStack stack) {
        for (boolean empty : new boolean[]{false, true})
            for (var slot : bag) {
                if (stack.isEmpty()) return;
                if (slot.hasItem() != empty) stack = slot.safeInsert(stack);
            }
        if (stack.isEmpty()) return;
        stack = BeltSwitch.deposit(player, belt, -1, stack, stack.getCount());
        if (!stack.isEmpty()) player.getInventory().placeItemBackInInventory(stack);
    }
}
