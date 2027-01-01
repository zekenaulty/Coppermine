package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;

/** Recipe selectors are independent of outlet filters. Only the chosen order owns its selector. */
final class WorkshopOrder {
    final CompoundTag snapshot = new CompoundTag();
    private final ItemStack result;
    private final List<ItemStack> pattern;
    private BasinBlockEntity basin;
    private ProjectTableEntity table;
    String fault = "", busy = "", heat = "", change = "";

    WorkshopOrder(ServerLevel level, WorkshopLot lot, WorkshopRoutes.Source source, WorkshopRoutes.Job job) {
        result = source.basinProduct().apply(job.key());
        pattern = source.pattern().apply(job.key());
        for (var at : job.work()) {
            if (!lot.bounds().isInside(at) || !level.hasChunkAt(at)) {
                fault = "Check work station at " + at.toShortString();
                return;
            }
            var station = level.getBlockEntity(at);
            if (station instanceof DepotBlockEntity depot) {
                if (!depot.getHeldItem().isEmpty()) busy = "Finish or clear the item on the Depot.";
            } else if (station instanceof BasinBlockEntity bowl) {
                basin = bowl;
                if (!bowl.isEmpty()) busy = "Finish or empty the Basin including its outputs.";
                var current = bowl.getFilter().getFilter();
                if (!current.isEmpty()) snapshot.put("Basin", current.save(level.registryAccess()));
                if (!result.isEmpty() && !ItemStack.isSameItemSameComponents(current, result))
                    change = "Set Basin recipe to " + result.getHoverName().getString() +
                        (current.isEmpty() ? "." : " in place of " + current.getHoverName().getString() + ".");
                if (result.is(Items.NETHERRACK) && !WorkshopHeat.below(level, at).isAtLeast(HeatLevel.KINDLED))
                    heat = "Supply Kindled heat under the Basin for Netherrack.";
            } else if (station instanceof ProjectTableEntity desk) {
                table = desk;
                boolean matches = desk.isPinned() && pattern.size() == 9;
                snapshot.putBoolean("Pinned", desk.isPinned());
                for (int i = 0; i < 9; i++) {
                    if (!desk.getItem(i).isEmpty()) busy = "Clear the Project Table grid.";
                    var sample = desk.pattern(i);
                    if (!sample.isEmpty()) snapshot.put("Slot" + i, sample.save(level.registryAccess()));
                    if (matches && !ItemStack.isSameItemSameComponents(sample, pattern.get(i))) matches = false;
                }
                if (!desk.bufferedCraft().isEmpty()) busy = "Collect the Project Table output.";
                if (!pattern.isEmpty() && !matches) change = desk.isPinned()
                    ? "Replace the pinned Project Table order with " + job.product() + "."
                    : "Pin " + job.product() + " at the Project Table.";
                continue;
            } else {
                fault = "Check work station at " + at.toShortString();
                return;
            }
            if (level.getBlockEntity(at.above(2)) instanceof MechanicalPressBlockEntity press
                    && press.getPressingBehaviour().running) busy = "Wait for the press to finish.";
        }
        if (!result.isEmpty() && basin == null) fault = "Fit the Basin.";
        if (!pattern.isEmpty() && (table == null || !craftable(level, pattern)))
            fault = "This Project Table pattern does not make conduits here. Check the active recipe.";
    }

    private static boolean craftable(ServerLevel level, List<ItemStack> pattern) {
        if (pattern.size() != 9) return false;
        var input = CraftingInput.of(3, 3, pattern);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
            .map(r -> r.value().assemble(input, level.registryAccess()).is(SolarThermalContent.CONDUIT_ITEM.get()))
            .orElse(false);
    }

    boolean apply() {
        if (change.isEmpty()) return true;
        if (!result.isEmpty()) return basin.getFilter().setFilter(result.copy());
        if (!pattern.isEmpty()) table.workshopPattern(pattern);
        return true;
    }
}
