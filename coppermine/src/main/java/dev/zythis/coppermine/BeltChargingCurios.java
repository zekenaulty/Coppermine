package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.type.inventory.ICurioStacksHandler;
import top.theillusivec4.curios.api.type.inventory.IDynamicStackHandler;
import top.theillusivec4.curios.common.inventory.DynamicStackHandler;

/** The vanilla chest slot remains usable without resolving any Curios types. */
final class BeltChargingCurios {
    private BeltChargingCurios() {}

    interface Target {
        ItemStack stack();
        boolean replace(ItemStack expected, ItemStack replacement);
    }

    static boolean activeBelt(ServerPlayer player, ItemStack belt) {
        return belt.is(BeltContent.BELT.get()) && (player.getItemBySlot(EquipmentSlot.CHEST) == belt
                || ModList.get().isLoaded("curios") && Loaded.activeBelt(player, belt));
    }

    static List<Target> targets(ServerPlayer player) {
        return ModList.get().isLoaded("curios") ? Loaded.targets(player) : List.of();
    }

    private static final class Loaded {
        private static boolean active(ICurioStacksHandler handler, int index) {
            var states = handler.getActiveStates();
            return index < states.size() && states.get(index);
        }

        private static boolean activeBelt(ServerPlayer player, ItemStack belt) {
            var handler = CuriosApi.getCuriosInventory(player).flatMap(inv -> inv.getStacksHandler("belt")).orElse(null);
            if (handler == null) return false;
            var stacks = handler.getStacks();
            for (int i = 0; i < stacks.getSlots(); i++)
                if (stacks.getStackInSlot(i) == belt && active(handler, i)) return true;
            return false;
        }

        private static List<Target> targets(ServerPlayer player) {
            var inventory = CuriosApi.getCuriosInventory(player).orElse(null);
            if (inventory == null) return List.of();
            var result = new ArrayList<Target>();
            for (var entry : inventory.getCurios().entrySet()) {
                var handler = entry.getValue();
                // Native Curios stores the supplied reference directly. An unknown wrapper could redirect a write.
                var stacks = handler.getStacks();
                if (stacks.getClass() != DynamicStackHandler.class) continue;
                for (int i = 0; i < stacks.getSlots(); i++) {
                    if (!active(handler, i)) continue;
                    var stack = stacks.getStackInSlot(i);
                    if (stack.isEmpty() || stack.getCount() != 1 || stack.is(BeltContent.BELT.get())) continue;
                    result.add(new Slot(player, entry.getKey(), i, handler, stacks, stack, stack.copy()));
                }
            }
            return result;
        }

        private record Slot(ServerPlayer player, String id, int index, ICurioStacksHandler handler,
                IDynamicStackHandler stacks, ItemStack original, ItemStack snapshot) implements Target {
            @Override public ItemStack stack() {
                var current = CuriosApi.getCuriosInventory(player).flatMap(inv -> inv.getStacksHandler(id)).orElse(null);
                if (current != handler || current.getStacks() != stacks || index >= stacks.getSlots() || !active(current, index))
                    return ItemStack.EMPTY;
                var live = stacks.getStackInSlot(index);
                return live == original && ItemStack.matches(live, snapshot) ? live : ItemStack.EMPTY;
            }

            @Override public boolean replace(ItemStack expected, ItemStack replacement) {
                if (expected != original || replacement.getCount() != 1 || !ItemStack.isSameItem(snapshot, replacement)
                        || stack() != expected) return false;
                stacks.setStackInSlot(index, replacement);
                return true;
            }
        }
    }
}
