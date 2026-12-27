package dev.zythis.coppermine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Plain gear stages and remaining refund capacity in the slots used by ConduitHardwareEdit. */
record StationUpgradeStock(int available, int room) {
    static StationUpgradeStock read(ServerPlayer player) {
        var inventory = player.getInventory();
        var stage = ConduitHardware.stage();
        int limit = inventory.getMaxStackSize(stage);
        int available = 0, room = 0;
        for (var stack : inventory.items) {
            if (stack.isEmpty()) {
                room += limit;
            } else if (ItemStack.isSameItemSameComponents(stack, stage)) {
                available += stack.getCount();
                room += Math.max(0, inventory.getMaxStackSize(stack) - stack.getCount());
            }
        }
        return new StationUpgradeStock(available, room);
    }
}
