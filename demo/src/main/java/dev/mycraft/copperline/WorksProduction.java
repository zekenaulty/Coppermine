package dev.mycraft.copperline;

import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Production receipts for the Create machines in works buildings, read by village industry inspections. */
public final class WorksProduction {
    private WorksProduction() {}

    /** A saw finished a cut when its input became something else. */
    public static void sawn(BlockEntity saw, ItemStack before, ItemStack after) {
        if (!before.isEmpty() && !ItemStack.isSameItem(before, after)) VillageSchematics.produced(saw, "sawing", before.getCount());
    }

    /** A millstone used up input. */
    public static void ground(BlockEntity mill, int before, int after) {
        if (after < before) VillageSchematics.produced(mill, "grinding", before - after);
    }
}
