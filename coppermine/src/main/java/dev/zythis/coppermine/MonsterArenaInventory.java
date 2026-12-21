package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;

/** Retains only real menu overflow during an arena return; never restores an inventory snapshot. */
@EventBusSubscriber(modid = "coppermine")
final class MonsterArenaInventory {
    static final String DATA = "CoppermineMonsterArenaRecovery";
    static final int MAX_RECOVERY_STACKS = 1024;
    private static final Map<ServerPlayer, Capture> ACTIVE = new IdentityHashMap<>();

    private MonsterArenaInventory() {}

    /** Number of saved stack entries, including entries whose item is temporarily unavailable. Read-only. */
    static int pending(Player player) {
        return stored(player).size();
    }

    /**
     * Closes native menus and retains their actual overflow. The caller restores positive health first.
     * False leaves an unexpectedly large menu untouched so its pending return can be retried safely.
     */
    static boolean settleMenu(ServerPlayer player) {
        if (ACTIVE.containsKey(player)) return false;
        var menu = player.containerMenu;
        long reservation = potentialOverflow(menu, player);
        if (menu != player.inventoryMenu) reservation += potentialOverflow(player.inventoryMenu, player);
        if ((long) pending(player) + reservation > MAX_RECOVERY_STACKS) return false;

        var capture = new Capture(player, stored(player).copy());
        Collection<ItemEntity> previous = player.captureDrops(capture.nativeDrops);
        ACTIVE.put(player, capture);
        try {
            player.closeContainer();
            // Curios and other menus can leave container zero's cursor or crafting inputs dormant.
            // removed() drains physical inputs and clears result previews without copying them.
            if (menu != player.inventoryMenu) player.inventoryMenu.removed(player);
            return true;
        } finally {
            try {
                for (var entity : capture.nativeDrops) capture.retain(entity);
            } finally {
                ACTIVE.remove(player);
                player.captureDrops(previous);
            }
        }
    }

    /** Return only what fits in ordinary inventory slots. Full inventories, including Creative, retain the rest. */
    static int recover(ServerPlayer player) {
        if (ACTIVE.containsKey(player)) return 0;
        var original = stored(player);
        if (original.isEmpty()) return 0;
        var remaining = new ListTag();
        int delivered = 0;
        for (var entry : original) {
            var parsed = ItemStack.parse(player.registryAccess(), entry);
            if (parsed.isEmpty()) {
                // Do not erase an item merely because a mod or registry entry is unavailable this session.
                remaining.add(entry.copy());
                continue;
            }
            var stack = parsed.get();
            int before = stack.getCount();
            insert(player, stack);
            delivered += before - stack.getCount();
            if (!stack.isEmpty()) remaining.add(stack.save(player.registryAccess()));
        }
        save(player, remaining);
        if (delivered > 0) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastChanges();
        }
        return delivered;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST, receiveCanceled = true)
    static void toss(ItemTossEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player)) return;
        var capture = ACTIVE.get(player);
        if (capture == null) return;
        capture.retain(event.getEntity());
        event.setCanceled(true);
        // CommonHooks.onPlayerTossEvent replaces captureDrops, then clears it before posting this event.
        // Reinstate our scope for a subsequent direct three-argument native drop in the same cleanup.
        player.captureDrops(capture.nativeDrops);
    }

    private static int potentialOverflow(AbstractContainerMenu menu, ServerPlayer player) {
        int count = menu.getCarried().isEmpty() ? 0 : 1;
        for (var slot : menu.slots) {
            if (slot.container != player.getInventory() && slot.hasItem()) count++;
        }
        return count;
    }

    private static ListTag stored(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG)
                .getCompound(DATA).getList("Stacks", Tag.TAG_COMPOUND);
    }

    private static void save(Player player, ListTag entries) {
        var root = player.getPersistentData();
        if (entries.isEmpty()) {
            if (root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND))
                root.getCompound(Player.PERSISTED_NBT_TAG).remove(DATA);
            return;
        }
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND))
            root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        var data = new CompoundTag();
        data.putInt("Version", 1);
        data.put("Stacks", entries.copy());
        root.getCompound(Player.PERSISTED_NBT_TAG).put(DATA, data);
    }

    private static void insert(ServerPlayer player, ItemStack stack) {
        var inventory = player.getInventory();
        // Inventory.add silently consumes otherwise unplaceable stacks for Creative players.
        // Explicit real-slot movement has the same conservative result in every game mode.
        for (int i = 0; i < inventory.items.size() && !stack.isEmpty(); i++) {
            var present = inventory.items.get(i);
            if (present.isEmpty() || !ItemStack.isSameItemSameComponents(present, stack)) continue;
            int count = Math.min(stack.getCount(), Math.max(0, inventory.getMaxStackSize(present) - present.getCount()));
            if (count > 0) {
                present.grow(count);
                stack.shrink(count);
            }
        }
        for (int i = 0; i < inventory.items.size() && !stack.isEmpty(); i++) {
            if (!inventory.items.get(i).isEmpty()) continue;
            int count = Math.min(stack.getCount(), inventory.getMaxStackSize(stack));
            if (count > 0) inventory.setItem(i, stack.split(count));
        }
    }

    private static final class Capture {
        final ServerPlayer player;
        final ListTag entries;
        final Collection<ItemEntity> nativeDrops = new ArrayList<>();
        final Set<ItemEntity> retained = Collections.newSetFromMap(new IdentityHashMap<>());

        Capture(ServerPlayer player, ListTag entries) {
            this.player = player;
            this.entries = entries;
        }

        void retain(ItemEntity entity) {
            if (retained.contains(entity) || entity.getItem().isEmpty()) return;
            // Store only a real stack already removed by native menu cleanup. Never truncate goods
            // after transfer, even if another mod's removed() emits more than its visible slot bound.
            entries.add(entity.getItem().save(player.registryAccess()));
            save(player, entries);
            retained.add(entity);
            entity.setItem(ItemStack.EMPTY);
            entity.discard();
        }
    }
}
