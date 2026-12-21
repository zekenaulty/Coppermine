package dev.zythis.coppermine;

import java.util.Locale;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;

/** A bench selects a real equipment address; its displayed item is never an additional physical input. */
public final class EquippedWorkpiece {
    private EquippedWorkpiece() { }

    /** Include restored item defaults and removed components; merging only the saved patch cannot fully repair damage. */
    static DataComponentPatch replacementPatch(ItemStack current,ItemStack prepared){
        var patch=DataComponentPatch.builder();
        var result=prepared.getComponents();
        for(var type:current.getComponents().keySet())if(!result.has(type))patch.remove(type);
        for(var component:result)patch.set(component);
        return patch.build();
    }

    /** Stable menu action IDs. The Curios entries address Copperline's actual functional slots, not cosmetics. */
    public enum Source {
        PLACED("Placed item", null, null),
        MAIN_HAND("Main hand", EquipmentSlot.MAINHAND, null),
        OFF_HAND("Off hand", EquipmentSlot.OFFHAND, null),
        HEAD("Head", EquipmentSlot.HEAD, null),
        CHEST("Chest", EquipmentSlot.CHEST, null),
        LEGS("Legs", EquipmentSlot.LEGS, null),
        FEET("Feet", EquipmentSlot.FEET, null),
        BELT("Belt", null, "belt"),
        BACK("Back", null, "back"),
        ANKLET("Feet accessory", null, "feet"),
        CHARM("Charm", null, "charm"),
        STATION("This refinery", null, null);

        private final String label, curios;
        private final EquipmentSlot equipment;
        Source(String label, EquipmentSlot equipment, String curios) {
            this.label = label; this.equipment = equipment; this.curios = curios;
        }
        public Component label() { return Component.translatableWithFallback("gui.coppermine.toolmaking.source."+name().toLowerCase(Locale.ROOT),label); }
        public ItemStack stack(Player player) {
            if (player == null || this == PLACED || this == STATION) return ItemStack.EMPTY;
            if (equipment != null) return player.getItemBySlot(equipment);
            return ModList.get().isLoaded("curios") ? EquipmentCurios.slot(player, curios) : ItemStack.EMPTY;
        }
        void changed(Player player, ItemStack expected) {
            if (stack(player) != expected) return;
            if (curios != null && ModList.get().isLoaded("curios")) EquipmentCurios.changed(player, curios, expected);
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
            if(equipment!=null&&player instanceof ServerPlayer server){
                int inventorySlot=switch(equipment){
                    case MAINHAND->player.getInventory().selected;
                    case OFFHAND->Inventory.SLOT_OFFHAND;
                    case HEAD,CHEST,LEGS,FEET->Inventory.INVENTORY_SIZE+equipment.getIndex();
                    default->-1;
                };
                // Container 0 armor/offhand updates are ignored while the bench is open. This native path targets
                // the owner's actual inventory regardless of the current menu, without replacing the server stack.
                if(inventorySlot>=0)server.connection.send(new ClientboundContainerSetSlotPacket(
                    ClientboundContainerSetSlotPacket.PLAYER_INVENTORY,0,inventorySlot,expected));
            }
        }
        static Source byId(int id) { return id >= 0 && id < values().length ? values()[id] : PLACED; }
    }

    /** A replacement in the same slot needs a new deliberate selection, even if its components match. */
    record Selection(Source source, ItemStack item, int mainHandSlot) {
        static Selection of(Player player, Source source) {
            return new Selection(source, source.stack(player), player.getInventory().selected);
        }
        boolean valid(Player player) {
            return source != Source.PLACED && !item.isEmpty() && item.getCount() == 1
                && source.stack(player) == item
                && (source != Source.MAIN_HAND || mainHandSlot == player.getInventory().selected);
        }
    }
}
