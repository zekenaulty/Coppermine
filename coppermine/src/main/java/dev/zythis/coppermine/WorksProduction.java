package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.mixer.MechanicalMixerBlockEntity;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Production receipts for the Create machines in works buildings, read by village industry inspections. */
public final class WorksProduction {
    private WorksProduction() {}

    /** Called only after BasinRecipe.apply commits. Ignore simulations and lookalike recipes. */
    public static void mixed(BlockEntity basin, Recipe<?> recipe) {
        if (!(basin.getLevel() instanceof ServerLevel level)) return;
        var operator = level.getBlockEntity(basin.getBlockPos().above(2));
        if (operator instanceof MechanicalPressBlockEntity press) {
            // A Basin charge cannot earn a sheet receipt in a village press shed.
            var probe = press.getPersistentData().getCompound(WorkshopTrial.KEY);
            boolean dual = probe.contains(WorkshopShipment.JOB);
            if (!probe.isEmpty() && (isRecipe(level, recipe, Copperline.id("compacting/cobbled_deepslate"))
                    || dual && isRecipe(level, recipe, Copperline.id("compacting/netherrack"))
                        && WorkshopHeat.below(level, basin.getBlockPos()).isAtLeast(HeatLevel.KINDLED))) {
                WorkshopTrial.produced(press, dual ? "compacting" : "pressing", recipe.getResultItem(level.registryAccess()).getItem());
                press.setChanged();
            }
        } else if (operator instanceof MechanicalMixerBlockEntity mixer
                && HydraulicCommission.running(mixer) && mixer.isSpeedRequirementFulfilled()) {
            Item sample = null;
            if (basin.getPersistentData().contains(WorkshopTrial.KEY)
                    && (isRecipe(level, recipe, Copperline.id("mixing/loam"))
                        || isRecipe(level, recipe, ResourceLocation.parse("create:mixing/brass_ingot"))
                            && WorkshopHeat.below(level, basin.getBlockPos()).isAtLeast(HeatLevel.KINDLED)))
                sample = recipe.getResultItem(level.registryAccess()).getItem();
            VillageSchematics.produced(basin, "mixing", 1, sample);
        }
    }

    private static boolean isRecipe(ServerLevel level, Recipe<?> recipe, ResourceLocation id) {
        return level.getRecipeManager().byKey(id).filter(holder -> holder.value() == recipe).isPresent();
    }

    public static void pressed(BlockEntity press, ItemStack result) {
        if (press.getLevel() instanceof ServerLevel level
                && level.getBlockEntity(press.getBlockPos().below(2)) instanceof
                    com.simibubi.create.content.logistics.depot.DepotBlockEntity)
            VillageSchematics.produced(press, "pressing", 1, result.getItem());
    }

    /** A saw finished a cut when its input became something else. */
    public static void sawn(SawBlockEntity saw, ItemStack before, ItemStack after) {
        // Create clears slot zero and writes the first rolled result into slot one.
        if (!before.isEmpty() && !ItemStack.isSameItem(before, after))
            VillageSchematics.produced(saw, "sawing", before.getCount(),
                SawmillCut.observed(before, saw.inventory.getStackInSlot(1)));
    }

    /** A millstone used up input. */
    public static void ground(MillstoneBlockEntity mill, int before, int after, int flourBefore) {
        if (after < before) VillageSchematics.produced(mill, "grinding", before - after,
            flourBefore >= 0 && MillTrial.flour(mill) > flourBefore ? AllItems.WHEAT_FLOUR.get() : null);
    }
}
