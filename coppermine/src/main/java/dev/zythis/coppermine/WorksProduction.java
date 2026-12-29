package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Production receipts for the Create machines in works buildings, read by village industry inspections. */
public final class WorksProduction {
    private WorksProduction() {}

    public static void mixed(BlockEntity basin, Recipe<?> recipe) {
        if (basin.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                && level.getBlockEntity(basin.getBlockPos().above(2)) instanceof
                    com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity mixer
                && HydraulicCommission.running(mixer) && mixer.isSpeedRequirementFulfilled()) {
            // Only the committed three-ingredient mixing recipe counts. The crafting recipe also makes dirt.
            boolean loam = basin.getPersistentData().contains(WorkshopTrial.KEY)
                && level.getRecipeManager().byKey(Copperline.id("mixing/loam")).filter(h -> h.value() == recipe).isPresent();
            VillageSchematics.produced(basin, "mixing", 1, loam ? recipe.getResultItem(level.registryAccess()).getItem() : null);
        }
    }

    public static void pressed(BlockEntity press, ItemStack result) {
        if (press.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                && level.getBlockEntity(press.getBlockPos().below(2)) instanceof
                    com.simibubi.create.content.logistics.depot.DepotBlockEntity)
            VillageSchematics.produced(press, "pressing", 1, result.getItem());
    }

    /** A saw finished a cut when its input became something else. */
    public static void sawn(SawBlockEntity saw, ItemStack before, ItemStack after) {
        // Create clears slot zero and writes the first rolled result into slot one.
        if (!before.isEmpty() && !ItemStack.isSameItem(before, after))
            VillageSchematics.produced(saw, "sawing", before.getCount(),
                before.is(Items.OAK_LOG) ? saw.inventory.getStackInSlot(1).getItem() : null);
    }

    /** A millstone used up input. */
    public static void ground(MillstoneBlockEntity mill, int before, int after, int flourBefore) {
        if (after < before) VillageSchematics.produced(mill, "grinding", before - after,
            flourBefore >= 0 && MillTrial.flour(mill) > flourBefore ? AllItems.WHEAT_FLOUR.get() : null);
    }
}
