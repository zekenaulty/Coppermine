package dev.zythis.coppermine;

import java.util.List;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Only the base Battery's exact FE can move into a heater. A drained exchanger has no cargo. */
record HeaterAssembly(int energy) {
    private static final int LIMIT = ElectricKilnHeaterEntity.CAPACITY;
    private static final HeaterAssembly INVALID = new HeaterAssembly(-1);

    static HeaterAssembly inspect(List<ItemStack> parts) {
        int energy = 0;
        boolean battery = false;
        for (var part : parts) {
            if (!part.is(PowerContent.BATTERIES.getFirst().get().asItem())) {
                if (!part.isComponentsPatchEmpty()) return INVALID;
                continue;
            }
            if (battery) return INVALID;
            battery = true;
            if (part.isComponentsPatchEmpty()) continue;
            var data = part.get(FanModuleContent.CARGO.get());
            if (data == null || part.getComponentsPatch().size() != 1) return INVALID;
            var tag = data.copyTag();
            if (tag.size() != 1 || !tag.contains("StoredEnergy", Tag.TAG_INT)) return INVALID;
            energy = tag.getInt("StoredEnergy");
            if (energy < 0 || energy > PowerBatteryBlock.BASE_CAPACITY) return INVALID;
        }
        return battery ? new HeaterAssembly(energy) : INVALID;
    }

    boolean fits() { return energy >= 0 && energy <= LIMIT; }

    ItemStack assemble(ItemStack result) {
        if (!fits()) return ItemStack.EMPTY;
        if (energy > 0) {
            var tag = new CompoundTag();
            tag.putInt("StoredEnergy", energy);
            result.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
        }
        return result;
    }

    private static String exact(int fe) { return String.format(Locale.ROOT, "%,d", fe); }

    static List<Component> hints() {
        return List.of(Component.translatable("integration.coppermine.heater_battery", exact(LIMIT)),
                Component.translatable("integration.coppermine.heater_parts"));
    }

    Component problem() {
        return energy > LIMIT
                ? Component.translatable("integration.coppermine.heater_discharge", exact(energy - LIMIT), exact(LIMIT))
                : Component.translatable("integration.coppermine.heater_parts");
    }
}
