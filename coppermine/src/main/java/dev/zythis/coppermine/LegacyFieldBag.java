package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.BundleItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.level.Level;

/** Save compatibility only. New players obtain the Work Belt; owned bundles keep every stored item. */
final class LegacyFieldBag extends BundleItem {
    /** These root keys belong to the destination belt, never to an unrelated bundle's metadata. */
    private static final List<String> BELT_KEYS = List.of("BeltFormat", "BeltId", "Pages", "Stock", "Depth",
        "Magnet", "Pickup", "Tool", "FilterMode", "Filter", "BeltTable", "BeltRefinery", "BeltRunning", BeltWorkshop.SOCKET,
        SolarCoupler.KEY);

    LegacyFieldBag() {
        super(new Properties().stacksTo(1).component(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY));
    }

    @Override public boolean canFitInsideContainerItems() { return false; }

    /** Stage the entire migration before replacing anything, including named variants and unusual contents. */
    static ItemStack upgrade(ItemStack original, HolderLookup.Provider lookup) {
        if (!original.is(ExpeditionContent.BAG.get()) || original.getCount() != 1) return ItemStack.EMPTY;
        var contents = original.getOrDefault(DataComponents.BUNDLE_CONTENTS, BundleContents.EMPTY);
        var items = contents.itemCopyStream().toList();
        if (items.stream().anyMatch(item -> !BeltContent.fits(item) || item.getCount() > item.getMaxStackSize()))
            return ItemStack.EMPTY;
        int pages = Math.max(1, (items.size() + ProjectTableEntity.PAGE - 1) / ProjectTableEntity.PAGE);
        if (pages > ProjectTableEntity.maxPages()) return ItemStack.EMPTY;
        var belt = original.transmuteCopy(BeltContent.BELT.get(), 1);
        belt.remove(DataComponents.BUNDLE_CONTENTS);
        var data = BeltContent.read(belt);
        // Archive collisions without activating their values as belt identity, fittings or a portable workshop.
        var legacy = data.copy();
        BELT_KEYS.forEach(data::remove);
        if (!legacy.isEmpty()) data.put("LegacyFieldBagData", legacy);
        data.putInt("Pages", pages);
        var stock = new CountedTableDrawer(pages * ProjectTableEntity.PAGE)
            .limit(item -> ProjectTableEntity.BASE_STACKS * item.getMaxStackSize());
        for (var item : items) if (!BeltContent.insert(stock, item).isEmpty()) return ItemStack.EMPTY;
        BeltContent.saveStorage(belt, data, stock, lookup);
        BeltContent.identify(belt);
        return belt;
    }

    @Override public void inventoryTick(ItemStack stack, Level level, Entity holder, int slot, boolean selected) {
        if (!(holder instanceof ServerPlayer player) || player.tickCount % 10 != 0 || FoldGallery.inside(player)) return;
        var inventory = player.getInventory();
        // The native tick's slot index is local to each inventory list; locate the original stack itself.
        for (int index = 0; index < inventory.getContainerSize(); index++) {
            if (inventory.getItem(index) != stack) continue;
            var replacement = upgrade(stack, player.registryAccess());
            if (replacement.isEmpty()) return;
            inventory.setItem(index, replacement);
            inventory.setChanged();
            player.inventoryMenu.broadcastChanges();
            if (player.containerMenu != player.inventoryMenu) player.containerMenu.broadcastChanges();
            return;
        }
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flags) {
        super.appendHoverText(stack, context, lines, flags);
        lines.add(Component.translatable("item.coppermine.field_bag.hint"));
    }
}
