package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BeltRecipeTransfer;
import dev.zythis.coppermine.BeltSwitch;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import mezz.jei.common.transfer.TransferOperation;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The worn belt as JEI's recipe planner sees it: one source per cell, numbered past the menu's own slots (#955). */
public final class BeltJeiSource {
    private final BeltSwitch.View view;
    private final int first;
    private List<BeltRecipeTransfer.Need> needs = List.of();

    private BeltJeiSource(BeltSwitch.View view, int first) { this.view = view; this.first = first; }

    /** Null where the switch doesn't apply. */
    public static BeltJeiSource of(AbstractContainerMenu menu, Player player) {
        if (player.containerMenu != menu || BeltSwitch.bag(menu, player).isEmpty()) return null;
        var view = BeltSwitch.view(player);
        return view.cells() == 0 ? null : new BeltJeiSource(view, menu.slots.size());
    }

    public Map<Slot, ItemStack> with(Map<Slot, ItemStack> ordinary) {
        var all = new HashMap<>(ordinary);
        for (int i = 0; i < view.cells(); i++) {
            if (view.count(i) == 0) continue;
            var slot = new Slot(new SimpleContainer(0), 0, 0, 0);
            slot.index = first + i;
            all.put(slot, view.shown(i).copyWithCount(view.count(i))); // JEI only reads the item and how many there are.
        }
        return all;
    }

    /** Whether this plan can use the belt. Keeps the chosen items, which JEI's own packets leave out. */
    public boolean accept(List<TransferOperation> plan, Map<Slot, ItemStack> available) {
        var byIndex = new HashMap<Integer, ItemStack>();
        available.forEach((slot, stack) -> byIndex.put(slot.index, stack));
        var found = new ArrayList<BeltRecipeTransfer.Need>();
        boolean useful = false;
        for (var move : plan) {
            var key = byIndex.get(move.inventorySlotId()).copyWithCount(1);
            for (int i = 0; i < view.cells() && !useful; i++) useful = ItemStack.isSameItemSameComponents(view.shown(i), key);
            int same = -1;
            for (int i = 0; i < found.size(); i++) if (found.get(i).to() == move.craftingSlotId()) same = i;
            if (same < 0) { found.add(new BeltRecipeTransfer.Need(move.craftingSlotId(), move.count(), key)); continue; }
            var need = found.get(same);
            if (!ItemStack.isSameItemSameComponents(need.key(), key)) return false; // JEI's server refuses this too.
            found.set(same, new BeltRecipeTransfer.Need(need.to(), need.count() + move.count(), key));
        }
        needs = found;
        return useful;
    }

    public List<TransferOperation> ordinary(Collection<TransferOperation> moves) {
        return moves.stream().filter(move -> move.inventorySlotId() < first).toList();
    }

    public BeltRecipeTransfer request(List<Slot> grid, List<Slot> inventory, boolean maximum, boolean complete, int replyId) {
        return new BeltRecipeTransfer(net.minecraft.client.Minecraft.getInstance().player.containerMenu.containerId,
            grid.stream().map(slot -> slot.index).toList(), inventory.stream().map(slot -> slot.index).toList(), needs, maximum, complete, replyId);
    }
}
