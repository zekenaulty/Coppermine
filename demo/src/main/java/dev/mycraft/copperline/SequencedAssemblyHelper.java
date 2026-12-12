package dev.mycraft.copperline;

import com.simibubi.create.AllDataComponents;
import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.fluids.transfer.FillingRecipe;
import com.simibubi.create.content.kinetics.deployer.DeployerApplicationRecipe;
import com.simibubi.create.content.kinetics.deployer.ItemApplicationRecipe;
import com.simibubi.create.content.kinetics.press.PressingRecipe;
import com.simibubi.create.content.kinetics.saw.CuttingRecipe;
import com.simibubi.create.content.processing.recipe.ProcessingOutput;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.content.processing.sequenced.IAssemblyRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedAssemblyRecipe;
import com.simibubi.create.content.processing.sequenced.SequencedRecipe;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.fluids.crafting.SizedFluidIngredient;

/**
 * Inspects and executes Create's live {@link SequencedAssemblyRecipe} definitions directly without
 * duplicating recipe schemas, supporting stock Create recipes as well as modpack or addon recipes.
 */
public final class SequencedAssemblyHelper {
    private SequencedAssemblyHelper() {}

    public enum StepKind {
        DEPLOYING,
        PRESSING,
        CUTTING,
        FILLING,
        OTHER
    }

    public record StepSpec(
            StepKind kind,
            Ingredient itemIngredient,
            boolean keepHeldItem,
            SizedFluidIngredient fluidIngredient,
            Component description
    ) {
        public boolean requiresItem() {
            return itemIngredient != null && !itemIngredient.isEmpty();
        }

        public boolean requiresFluid() {
            return fluidIngredient != null && fluidIngredient.amount() > 0;
        }
    }

    public record Requirement(
            Ingredient itemIngredient,
            boolean keepOnly,
            SizedFluidIngredient fluidIngredient,
            int amountNeeded
    ) {
        public boolean isFluid() {
            return fluidIngredient != null;
        }
    }

    @SuppressWarnings("unchecked")
    public static List<RecipeHolder<SequencedAssemblyRecipe>> allRecipes(Level level) {
        if (level == null) return List.of();
        RecipeType<SequencedAssemblyRecipe> type =
                (RecipeType<SequencedAssemblyRecipe>) (RecipeType<?>) AllRecipeTypes.SEQUENCED_ASSEMBLY.getType();
        return level.getRecipeManager().getAllRecipesFor(type).stream()
                .filter(SequencedAssemblyHelper::isSupported)
                .sorted(Comparator.comparing(RecipeHolder::id))
                .toList();
    }

    public static List<RecipeHolder<SequencedAssemblyRecipe>> findRecipesForProduct(Level level, Item targetProduct) {
        if (level == null || targetProduct == null) return List.of();
        var regs = level.registryAccess();
        return allRecipes(level).stream()
                .filter(h -> {
                    ItemStack primary = h.value().getResultItem(regs);
                    return !primary.isEmpty() && primary.is(targetProduct);
                })
                .toList();
    }

    public static RecipeHolder<SequencedAssemblyRecipe> findById(Level level, ResourceLocation id) {
        if (level == null || id == null) return null;
        var holder = level.getRecipeManager().byKey(id).orElse(null);
        if (holder == null || !(holder.value() instanceof SequencedAssemblyRecipe recipe)) return null;
        var sequenced = new RecipeHolder<>(id,recipe);
        return isSupported(sequenced) ? sequenced : null;
    }

    public static boolean isSupported(RecipeHolder<SequencedAssemblyRecipe> holder) {
        if (holder == null) return false;
        SequencedAssemblyRecipe recipe = holder.value();
        if (recipe.getIngredient() == null || recipe.getIngredient().isEmpty()) return false;
        if (recipe.getSequence() == null || recipe.getSequence().isEmpty() || recipe.getLoops() <= 0) return false;
        if (recipe.resultPool == null || recipe.resultPool.isEmpty()) return false;
        for (SequencedRecipe<?> sr : recipe.getSequence()) {
            IAssemblyRecipe ar = sr.getAsAssemblyRecipe();
            if (ar == null || !ar.supportsAssembly()) return false;
            List<Ingredient> items = new ArrayList<>();
            List<SizedFluidIngredient> fluids = new ArrayList<>();
            ar.addAssemblyIngredients(items);
            ar.addAssemblyFluidIngredients(fluids);
            if (items.size() > 1 || fluids.size() > 1) return false;
        }
        return true;
    }

    public static int totalSteps(SequencedAssemblyRecipe recipe) {
        return Math.max(1, recipe.getLoops() * recipe.getSequence().size());
    }

    public static StepSpec describeStep(SequencedAssemblyRecipe recipe, int stepIndex) {
        List<SequencedRecipe<?>> seq = recipe.getSequence();
        SequencedRecipe<?> sr = seq.get(Math.floorMod(stepIndex, seq.size()));
        ProcessingRecipe<?, ?> wrapped = sr.getRecipe();
        IAssemblyRecipe ar = sr.getAsAssemblyRecipe();

        List<Ingredient> items = new ArrayList<>();
        List<SizedFluidIngredient> fluids = new ArrayList<>();
        ar.addAssemblyIngredients(items);
        ar.addAssemblyFluidIngredients(fluids);

        Ingredient itemIng = items.isEmpty() ? Ingredient.EMPTY : items.getFirst();
        SizedFluidIngredient fluidIng = fluids.isEmpty() ? null : fluids.getFirst();
        boolean keep = wrapped instanceof ItemApplicationRecipe iar && iar.shouldKeepHeldItem();

        StepKind kind;
        if (wrapped instanceof DeployerApplicationRecipe) {
            kind = StepKind.DEPLOYING;
        } else if (wrapped instanceof PressingRecipe) {
            kind = StepKind.PRESSING;
        } else if (wrapped instanceof CuttingRecipe) {
            kind = StepKind.CUTTING;
        } else if (wrapped instanceof FillingRecipe) {
            kind = StepKind.FILLING;
        } else {
            kind = StepKind.OTHER;
        }
        return new StepSpec(kind, itemIng, keep, fluidIng, buildStepLabel(kind, itemIng, fluidIng));
    }

    private static Component buildStepLabel(StepKind kind, Ingredient itemIng, SizedFluidIngredient fluidIng) {
        return switch (kind) {
            case DEPLOYING -> {
                ItemStack[] stacks = itemIng.getItems();
                yield stacks.length > 0
                        ? Component.literal("Applying ").append(stacks[0].getHoverName())
                        : Component.literal("Applying component");
            }
            case PRESSING -> Component.literal("Pressing");
            case CUTTING -> Component.literal("Cutting");
            case FILLING -> {
                var fluids = fluidIng != null ? fluidIng.getFluids() : new net.neoforged.neoforge.fluids.FluidStack[0];
                yield fluids.length > 0
                        ? Component.literal("Filling ").append(fluids[0].getHoverName())
                        : Component.literal("Filling fluid");
            }
            case OTHER -> Component.literal("Processing step");
        };
    }

    /** Consolidates per-batch requirements (up to 8 distinct rows) in deterministic order for UI & ContainerData sync. */
    public static List<Requirement> consolidateRequirements(SequencedAssemblyRecipe recipe) {
        if (recipe == null) return List.of();
        List<Requirement> rows = new ArrayList<>();
        rows.add(new Requirement(recipe.getIngredient(), false, null, 1));

        int loops = recipe.getLoops();
        List<SequencedRecipe<?>> seq = recipe.getSequence();
        for (int s = 0; s < seq.size(); s++) {
            StepSpec spec = describeStep(recipe, s);
            if (spec.requiresItem()) {
                int add = spec.keepHeldItem() ? 1 : loops;
                mergeItemRequirement(rows, spec.itemIngredient(), spec.keepHeldItem(), add);
            }
            if (spec.requiresFluid()) {
                int addMb = spec.fluidIngredient().amount() * loops;
                mergeFluidRequirement(rows, spec.fluidIngredient(), addMb);
            }
        }
        return rows.size() <= 8 ? List.copyOf(rows) : List.copyOf(rows.subList(0, 8));
    }

    private static void mergeItemRequirement(List<Requirement> rows, Ingredient ing, boolean keepOnly, int add) {
        for (int i = 0; i < rows.size(); i++) {
            Requirement r = rows.get(i);
            if (!r.isFluid() && r.keepOnly() == keepOnly && sameIngredient(r.itemIngredient(), ing)) {
                int nextAmount = keepOnly ? 1 : r.amountNeeded() + add;
                rows.set(i, new Requirement(r.itemIngredient(), keepOnly, null, nextAmount));
                return;
            }
        }
        rows.add(new Requirement(ing, keepOnly, null, add));
    }

    private static void mergeFluidRequirement(List<Requirement> rows, SizedFluidIngredient fluid, int addMb) {
        for (int i = 0; i < rows.size(); i++) {
            Requirement r = rows.get(i);
            if (r.isFluid() && r.fluidIngredient().ingredient().equals(fluid.ingredient())) {
                rows.set(i, new Requirement(null, false, r.fluidIngredient(), r.amountNeeded() + addMb));
                return;
            }
        }
        rows.add(new Requirement(null, false, fluid, addMb));
    }

    private static boolean sameIngredient(Ingredient a, Ingredient b) {
        if (a == b) return true;
        ItemStack[] sa = a.getItems();
        ItemStack[] sb = b.getItems();
        if (sa.length != sb.length) return false;
        for (int i = 0; i < sa.length; i++) {
            if (!ItemStack.isSameItemSameComponents(sa[i], sb[i])) return false;
        }
        return true;
    }

    /** Executes Create's exact weighted roll over {@link SequencedAssemblyRecipe#resultPool}. */
    public static ItemStack rollResultPool(SequencedAssemblyRecipe recipe, RandomSource random) {
        float totalWeight = 0f;
        for (ProcessingOutput out : recipe.resultPool) {
            totalWeight += out.getChance();
        }
        if (totalWeight <= 0f) {
            return recipe.resultPool.getFirst().getStack().copy();
        }
        float pick = random.nextFloat() * totalWeight;
        for (ProcessingOutput out : recipe.resultPool) {
            pick -= out.getChance();
            if (pick < 0f) {
                return out.getStack().copy();
            }
        }
        return recipe.resultPool.getLast().getStack().copy();
    }

    /** Stamps a transitional workpiece with Create's native {@code AllDataComponents.SEQUENCED_ASSEMBLY} data. */
    public static ItemStack buildTransitionalStack(RecipeHolder<SequencedAssemblyRecipe> holder, int completedSteps) {
        SequencedAssemblyRecipe recipe = holder.value();
        ItemStack stack = recipe.getTransitionalItem().copyWithCount(1);
        int total = totalSteps(recipe);
        int clamped = Math.max(0, Math.min(completedSteps, total - 1));
        if (clamped > 0) {
            float progress = clamped / (float) total;
            stack.set(AllDataComponents.SEQUENCED_ASSEMBLY,
                    new SequencedAssemblyRecipe.SequencedAssembly(holder.id(), clamped, progress));
        }
        return stack;
    }

    /** If {@code stack} is an incomplete Create transitional item for {@code recipeId}, returns its saved step (> 0), else -1. */
    public static int matchingTransitionalStep(ItemStack stack, RecipeHolder<SequencedAssemblyRecipe> holder) {
        if (stack.isEmpty() || holder == null) return -1;
        if (!stack.is(holder.value().getTransitionalItem().getItem())) return -1;
        var sa = stack.get(AllDataComponents.SEQUENCED_ASSEMBLY);
        if (sa == null || !holder.id().equals(sa.id())) return -1;
        int step = sa.step();
        return (step > 0 && step < totalSteps(holder.value())) ? step : -1;
    }
}
