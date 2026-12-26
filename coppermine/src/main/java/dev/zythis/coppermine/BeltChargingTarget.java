package dev.zythis.coppermine;

import java.lang.reflect.Field;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.ComponentEnergyStorage;

/** Stage one physical item. Only the caller can publish the result and debit the supply. */
final class BeltChargingTarget {
    private static final int FE_PER_DRIVE = 4;
    private BeltChargingTarget() {}

    record Result(ItemStack stack, int cost) {}

    static Result stage(ItemStack live, int availableFE, boolean winding) {
        if (availableFE <= 0 || live.isEmpty() || live.getCount() != 1) return null;
        var copy = live.copy();
        try {
            if (copy.getItem() instanceof BlockItem || copy.getMaxStackSize() != 1 || !StorageTransfer.transferable(copy)
                    || copy.has(FanModuleContent.CARGO.get()) || copy.has(DataComponents.BLOCK_ENTITY_DATA)
                    || copy.has(DataComponents.CONTAINER) || copy.has(DataComponents.BUNDLE_CONTENTS)) return null;
            if (copy.getItem() instanceof EquipmentContent.BatteryItem || copy.is(EquipmentContent.HARNESS.get()))
                return winding ? wind(copy, availableFE) : null;
            return charge(live, copy, availableFE);
        } catch (IllegalAccessException | RuntimeException incompatible) {
            // An incompatible optional provider or component codec must not abort the player's tick.
            return null;
        }
    }

    private static Result wind(ItemStack copy, int availableFE) {
        int offer = availableFE / FE_PER_DRIVE;
        if (offer == 0) return null;
        var data = DriveBattery.data(copy);
        if (data.contains("DriveCharge") && (!data.contains("DriveCharge", Tag.TAG_INT)
                || data.getInt("DriveCharge") != DriveBattery.charge(copy))) return null;
        int wound = DriveBattery.receive(copy, offer);
        return wound == 0 ? null : new Result(copy, wound * FE_PER_DRIVE);
    }

    // NeoForge 21.1 permits any MutableDataComponentHolder, including a shared bank. The public
    // API cannot prove which holder would be touched. Inspect these two fields before even a probe.
    private static final Field PARENT = field("parent"), ENERGY = field("energyComponent");
    private static Field field(String name) {
        try {
            Field field = ComponentEnergyStorage.class.getDeclaredField(name);
            return field.trySetAccessible() ? field : null;
        } catch (NoSuchFieldException | SecurityException unavailable) {
            return null;
        }
    }

    private static Result charge(ItemStack live, ItemStack copy, int offer) throws IllegalAccessException {
        if (PARENT == null || ENERGY == null) return null;
        var port = copy.getCapability(Capabilities.EnergyStorage.ITEM);
        if (port == null || port.getClass() != ComponentEnergyStorage.class || PARENT.get(port) != copy
                || !(ENERGY.get(port) instanceof DataComponentType<?> key) || key.isTransient()) return null;
        var id = BuiltInRegistries.DATA_COMPONENT_TYPE.getKey(key);
        if (id == null || id.getNamespace().equals("minecraft") || port.canExtract() || !port.canReceive()
                || copy.getCapability(Capabilities.ItemHandler.ITEM) != null
                || copy.getCapability(Capabilities.FluidHandler.ITEM) != null || !ItemStack.matches(live, copy)) return null;

        int before = port.getEnergyStored();
        Object raw = copy.get(key);
        if (before < 0 || before >= port.getMaxEnergyStored() || raw != null && !Integer.valueOf(before).equals(raw)) return null;
        int accepted = port.receiveEnergy(offer, true);
        if (accepted <= 0 || accepted > offer || accepted > port.getMaxEnergyStored() - before
                || port.getEnergyStored() != before || !ItemStack.matches(live, copy)) return null;
        int after = before + accepted;
        if (port.receiveEnergy(accepted, false) != accepted || port.getEnergyStored() != after) return null;
        return verified(live, copy, key, after, accepted);
    }

    private static <T> Result verified(ItemStack live, ItemStack candidate, DataComponentType<T> key, int after, int accepted) {
        T value = candidate.get(key);
        if (!Integer.valueOf(after).equals(value)) return null;
        // An absent component may have started at zero. Verify that its real codec retains the paid integer.
        var encoded = key.codec().encodeStart(NbtOps.INSTANCE, value).result();
        if (encoded.isEmpty() || !value.equals(key.codec().parse(NbtOps.INSTANCE, encoded.get()).result().orElse(null))) return null;
        // Publish only the verified integer on a fresh copy that no capability provider has seen.
        var result = live.copy();
        result.set(key, value);
        return result.getMaxStackSize() == 1 && ItemStack.matches(result, candidate) ? new Result(result, accepted) : null;
    }
}
