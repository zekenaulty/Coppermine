package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.Ingredient;

/** Run the Project Table's real plan on the constituent stacks the worker is actually spending. */
final class GolemFabrication {
    private GolemFabrication() {}
    record Result(ItemStack product, String blocker) {
        static Result blocked(String text) { return new Result(ItemStack.EMPTY, text); }
        boolean needsParts() { return product.isEmpty() && blocker.isEmpty(); }
    }

    static String missingLesson(IntegrationPlan plan, int knowledge) {
        int missing = plan.missing(knowledge);
        if (missing == 0) return "";
        var lessons = plan.requires().stream().filter(m -> m.in(missing)).map(m -> m.description().getString())
            .collect(Collectors.joining(" "));
        return "Fabrication lesson needed · " + lessons + " Then select the order again.";
    }
    static Result run(ServerLevel level, IntegrationPlan plan, int knowledge, List<ProjectTableEntity> stores,
                      boolean depositProduct, boolean simulate) {
        return run(level, plan, knowledge, stores, depositProduct, simulate, null);
    }

    static Result run(ServerLevel level, IntegrationPlan plan, int knowledge, List<ProjectTableEntity> stores,
                      boolean depositProduct, boolean simulate, List<Ingredient> buildingInputs) {
        var lesson = missingLesson(plan, knowledge);
        if (!lesson.isEmpty()) return Result.blocked(lesson);
        var layout = plan.getIngredients();
        if (buildingInputs != null && buildingInputs.size() != layout.stream().filter(i -> !i.isEmpty()).count())
            return Result.blocked("Recheck fabrication inputs");
        var tx = buildingInputs == null ? GolemSupplies.reserve(stores, layout)
            : GolemSupplies.reservePlain(stores, buildingInputs);
        if (tx == null) return Result.blocked("");
        var cells = new ArrayList<ItemStack>(layout.size());
        int paid = 0;
        for (Ingredient in : layout) cells.add(in.isEmpty() ? ItemStack.EMPTY : tx.paid(paid++));
        var input = CraftingInput.of(plan.shape().getWidth(), plan.shape().getHeight(), cells);
        if (!plan.matches(input, level)) return Result.blocked("Parts do not match the fabrication plan");
        var problem = IntegrationPlan.transferProblem(plan.blockers(knowledge, input, level.registryAccess()), cells);
        if (problem != null) return Result.blocked(problem.getString());
        var output = plan.assemble(input, level.registryAccess());
        if (output.isEmpty() || !output.isItemEnabled(level.enabledFeatures())) return Result.blocked("Fabrication output unavailable");
        var returns = plan.getRemainingItems(input);
        paid = 0;
        for (int cell = 0; cell < layout.size(); cell++) {
            if (!layout.get(cell).isEmpty() && !tx.refund(paid++, returns.get(cell)))
                return Result.blocked("Clear workshop storage for the returned container");
        }
        if (depositProduct && !tx.put(0, output)) return Result.blocked("Clear workshop storage for the fabricated part");
        if (!simulate && !tx.commit()) return Result.blocked("Workshop stock changed · retrying fabrication");
        return new Result(output, "");
    }
}
