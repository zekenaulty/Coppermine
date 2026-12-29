package dev.zythis.coppermine;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Production receipts for the Create machines in works buildings, read by village industry inspections. */
public final class WorksProduction {
    private WorksProduction() {}

    public static void mixed(BlockEntity basin) {
        if (basin.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                && level.getBlockEntity(basin.getBlockPos().above(2)) instanceof
                    com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity mixer
                && HydraulicCommission.running(mixer) && mixer.isSpeedRequirementFulfilled())
            VillageSchematics.produced(basin, "mixing", 1);
    }

    public static void pressed(BlockEntity press) {
        if (press.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                && level.getBlockEntity(press.getBlockPos().below(2)) instanceof
                    com.simibubi.create.content.logistics.depot.DepotBlockEntity)
            VillageSchematics.produced(press, "pressing", 1);
    }

    /** A saw finished a cut when its input became something else. */
    public static void sawn(BlockEntity saw, ItemStack before, ItemStack after) {
        if (!before.isEmpty() && !ItemStack.isSameItem(before, after)) VillageSchematics.produced(saw, "sawing", before.getCount());
    }

    /** A millstone used up input. */
    public static void ground(BlockEntity mill, int before, int after) {
        if (after < before) VillageSchematics.produced(mill, "grinding", before - after);
    }
}
