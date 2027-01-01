package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import dev.zythis.coppermine.MachineItemSides.Face;
import dev.zythis.coppermine.ProjectTableEntity.PortMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** Recipe selectors are independent of outlet filters. Only the chosen order owns its selector. */
final class WorkshopOrder {
    final CompoundTag snapshot = new CompoundTag();
    private final ItemStack result;
    private final List<ItemStack> pattern;
    private BasinBlockEntity basin;
    private ProjectTableEntity table;
    private Face input, output;
    String fault = "", busy = "", heat = "", change = "";

    WorkshopOrder(ServerLevel level, WorkshopLot lot, WorkshopRoutes.Source source, WorkshopRoutes.Job job) {
        result = source.basinProduct().apply(job.key());
        boolean craft = !source.pattern().apply(job.key()).isEmpty();
        pattern = craft ? installedPattern(level) : List.of();
        for (var at : job.work()) {
            if (!lot.bounds().isInside(at) || !level.hasChunkAt(at)) {
                fault = "Check work station at " + at.toShortString();
                return;
            }
            var station = level.getBlockEntity(at);
            if (station instanceof DepotBlockEntity depot) {
                if (!depot.getHeldItem().isEmpty()) busy = "Finish or clear the item on the Depot.";
                if (source == WashHouseJobs.SOURCE && WashOrderGuide.plateBusy(level, at, lot.forward().getOpposite()))
                    busy = "Collect the wash and side products from the Depot before switching.";
            } else if (source == WashHouseJobs.SOURCE && station instanceof HydraulicWashingChamberEntity washer) {
                if (washer.washPending()) busy = "Finish the Chamber load and collect any waiting products.";
            } else if (source == WashHouseJobs.SOURCE && station instanceof IntegratedKilnEntity kiln) {
                if (WashOrderGuide.occupied(kiln)) busy = "Let the kiln finish and clear the fired metal.";
            } else if (station instanceof SawBlockEntity saw) {
                if (!saw.inventory.isEmpty()) busy = "Wait for the blade to finish and the Depot to clear.";
                if (!SawmillOrderGuide.permits(saw, SawmillJobs.find(5, job.key())))
                    fault = "Check the saw filter. Clear it or allow every cut in this order.";
                continue;
            } else if (WorkshopStorage.barrel(station)) {
                var wait = SawmillOrderGuide.returnWait(level, at);
                if (!wait.isEmpty()) busy = wait;
                continue;
            } else if (station instanceof BasinBlockEntity bowl) {
                basin = bowl;
                if (!bowl.isEmpty()) busy = "Finish or empty the Basin including its outputs.";
                var current = bowl.getFilter().getFilter();
                if (!current.isEmpty()) snapshot.put("Basin", current.save(level.registryAccess()));
                if (!result.isEmpty() && !ItemStack.isSameItemSameComponents(current, result))
                    change = "Set Basin recipe to " + result.getHoverName().getString() +
                        (current.isEmpty() ? "." : " in place of " + current.getHoverName().getString() + ".");
                if ((result.is(Items.NETHERRACK) || result.is(AllItems.BRASS_INGOT.get()))
                        && !WorkshopHeat.below(level, at).isAtLeast(HeatLevel.KINDLED))
                    heat = "Supply Kindled heat under the Basin for " + result.getHoverName().getString() + ".";
            } else if (station instanceof ProjectTableEntity desk) {
                table = desk;
                input = Face.fromWorld(desk.front(), lot.forward());
                output = Face.fromWorld(desk.front(), Direction.UP);
                for (var face : List.of(input, output)) {
                    snapshot.putString(face.name(), desk.sideMode(face).key());
                    snapshot.putInt(face.name() + "Transfer", desk.transferFlow(face));
                }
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
                if (craft) {
                    if (desk.transferFlow(input) != 0 || desk.transferFlow(output) != 0)
                        busy = "Stop direct transfers on the Project Table inlet and top before switching.";
                    if (desk.sideMode(input) != PortMode.INPUT)
                        change += " Set " + lot.forward().getName() + " from " + desk.sideMode(input).key() + " to input.";
                    if (desk.sideMode(output) != PortMode.CRAFTED_OUTPUT)
                        change += " Set top from " + desk.sideMode(output).key() + " to crafted output.";
                    change = change.strip();
                }
                continue;
            } else {
                fault = "Check work station at " + at.toShortString();
                return;
            }
            if (level.getBlockEntity(at.above(2)) instanceof MechanicalPressBlockEntity press
                    && press.getPressingBehaviour().running) busy = "Wait for the press to finish.";
        }
        if (!result.isEmpty() && basin == null) fault = "Fit the Basin.";
        if (craft && (table == null || !craftable(level, pattern)))
            fault = "This Project Table pattern does not make conduits here. Check the active recipe.";
    }

    static List<ItemStack> installedPattern(ServerLevel level) {
        var holder = level.getRecipeManager().byKey(Copperline.id("copperline_conduit")).orElse(null);
        if (holder == null || !(holder.value() instanceof ShapedRecipe recipe)) return List.of();
        return samples(level, recipe);
    }

    /** Resolve the profile's own recipe. Never guess a tag choice or mint an ingredient. */
    static List<ItemStack> samples(ServerLevel level, ShapedRecipe recipe) {
        if (recipe.getWidth() != 3 || recipe.getHeight() != 3 || !ItemStack.matches(recipe.getResultItem(level.registryAccess()),
                new ItemStack(SolarThermalContent.CONDUIT_ITEM.get(), 8))) return List.of();
        var samples = new ArrayList<ItemStack>();
        for (var ingredient : recipe.getIngredients()) {
            if (ingredient.isEmpty()) samples.add(ItemStack.EMPTY);
            else {
                var choices = ingredient.getItems();
                if (choices.length != 1 || !choices[0].isComponentsPatchEmpty() || choices[0].hasCraftingRemainingItem())
                    return List.of();
                samples.add(choices[0].copyWithCount(1));
            }
        }
        return List.copyOf(samples);
    }

    private static boolean craftable(ServerLevel level, List<ItemStack> pattern) {
        if (pattern.size() != 9) return false;
        var input = CraftingInput.of(3, 3, pattern);
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level)
            .map(r -> r.value().assemble(input, level.registryAccess()).is(SolarThermalContent.CONDUIT_ITEM.get()))
            .orElse(false);
    }

    String shortage() {
        if (table == null || pattern.isEmpty()) return "";
        for (var item : pattern) {
            if (item.isEmpty() || item.is(com.simibubi.create.AllItems.COPPER_SHEET.get())) continue;
            long count = pattern.stream().filter(stack -> ItemStack.isSameItemSameComponents(item, stack)).count();
            long missing = count - table.availableSupply(item);
            if (missing > 0) return "Stock " + missing + " × " + item.getHoverName().getString() + " at the Project Table.";
        }
        return "";
    }

    boolean apply() {
        if (change.isEmpty()) return true;
        if (!result.isEmpty()) return basin.getFilter().setFilter(result.copy());
        if (!pattern.isEmpty()) {
            table.workshopPattern(pattern);
            table.setSideMode(input, PortMode.INPUT);
            table.setSideMode(output, PortMode.CRAFTED_OUTPUT);
        }
        return true;
    }
}
