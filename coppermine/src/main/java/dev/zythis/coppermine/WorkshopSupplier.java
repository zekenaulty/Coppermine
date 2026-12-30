package dev.zythis.coppermine;

import com.simibubi.create.AllRecipeTypes;
import com.simibubi.create.content.kinetics.press.MechanicalPressBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.content.processing.recipe.ProcessingRecipe;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;

import static dev.zythis.coppermine.ConduitDomain.ITEM;

/** Physical evidence behind an extracting arm. Never infer a supplier from nearby stock. */
record WorkshopSupplier(ItemStack product, WorkshopPlanner.Producer alternative, boolean exposesInput, String reason) {
    String store() { return exposesInput ? "Depot" : "barrel"; }

    private static WorkshopSupplier uncertain(String reason) {
        return new WorkshopSupplier(ItemStack.EMPTY, null, false, reason);
    }

    // Ownership at pickup is independent of the destination. Leave working stock alone
    // even when a different station owns the route or the output is temporarily blocked.
    static boolean protectedInput(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos)) return true;
        var block = level.getBlockEntity(pos);
        boolean depot = block instanceof DepotBlockEntity;
        if (!depot && !(block instanceof BarrelBlockEntity)) return false;
        boolean press = depot && level.getBlockEntity(pos.above(2)) instanceof MechanicalPressBlockEntity;
        boolean outlet = false, extracted = false;
        for (Direction side : Direction.values()) {
            var next = pos.relative(side);
            if (!level.hasChunkAt(next)) return true;
            var adjacent = level.getBlockEntity(next);
            if (adjacent instanceof CopperlineConduitEntity node && node.supportsDomain(ITEM)
                    && node.routes(ITEM, side.getOpposite()).stream().anyMatch(rule -> rule.extract)) extracted = true;
            if (!(adjacent instanceof PrecisionExtractorEntity funnel)) continue;
            var beyond = next.relative(side);
            if (!level.hasChunkAt(beyond)) return true;
            if (funnel.output() == side && (level.getBlockEntity(beyond) instanceof SawBlockEntity || press)) return true;
            if (funnel.output() == side.getOpposite() && level.getBlockEntity(beyond) instanceof DepotBlockEntity)
                outlet = true;
            if (depot && funnel.output() == side) {
                var back = pos.relative(side.getOpposite());
                if (!level.hasChunkAt(back) || level.getBlockEntity(back) instanceof SawBlockEntity) return true;
            }
        }
        return extracted && (press || outlet);
    }

    private static final int MAX_SAMPLES = 128;

    // Ignore unrelated shortages even beside an incomplete or remote network.
    static boolean relevant(ServerLevel level, List<Ingredient> missing, boolean sawOnly) {
        int probes = 0;
        for (var need : missing) for (var sample : need.getItems()) {
            if (++probes > MAX_SAMPLES) return true;
            for (var p : WorkshopPlanner.producersFor(level, sample.getItem()))
                if (p.kind() == WorkshopPlanner.Kind.STRIP || plankCut(p) || !sawOnly && pressing(p)) return true;
        }
        return false;
    }

    static WorkshopSupplier match(ServerLevel level, BlockEntity store, List<Ingredient> missing, ConduitFilter filter) {
        if (store instanceof DepotBlockEntity depot
                && level.getBlockEntity(depot.getBlockPos().above(2)) instanceof MechanicalPressBlockEntity press)
            return press(level, press, depot, missing, filter);
        if (!(store instanceof BarrelBlockEntity barrel)) return null;
        if (!relevant(level, missing, true)) return null;
        WorkshopSupplier found = null;
        int outlets = 0;
        for (Direction side : Direction.Plane.HORIZONTAL) {
            var outlet = barrel.getBlockPos().relative(side);
            if (!level.hasChunkAt(outlet)) return uncertain("Supply line partly unloaded");
            if (!(level.getBlockEntity(outlet) instanceof PrecisionExtractorEntity exit)
                    || exit.output() != side.getOpposite()) continue;
            outlets++;
            var product = ItemStack.EMPTY;
            boolean mixed = false, needed = false;
            for (var sample : exit.policy.ghosts) {
                if (sample.isEmpty()) continue;
                if (product.isEmpty()) product = sample;
                else if (!ItemStack.isSameItemSameComponents(sample, product)) mixed = true;
                if (missing.stream().anyMatch(i -> i.test(sample))) needed = true;
            }
            if (!product.isEmpty() && !needed) continue;
            var depotPos = outlet.relative(side);
            var sawPos = depotPos.relative(side);
            if (!level.hasChunkAt(depotPos) || !level.hasChunkAt(sawPos)) return uncertain("Supply line partly unloaded");
            if (!(level.getBlockEntity(depotPos) instanceof DepotBlockEntity depot)
                    || !(level.getBlockEntity(sawPos) instanceof SawBlockEntity saw)) continue;
            if (mixed || found != null) return uncertain("Check shared saw output");
            if (product.isEmpty()) return uncertain("Set saw output filter");
            found = saw(level, saw, depot, exit, product);
        }
        return found != null && outlets > 1 ? uncertain("Check shared saw output") : found;
    }

    // The planner indexes guaranteed outputs. Also exclude extra rolled products.
    private static boolean singleResult(WorkshopPlanner.Producer p) {
        return p.inputs().size() == 1 && p.fluids().isEmpty() && p.outputs().size() == 1
                && p.holder() != null
                && p.holder().value() instanceof ProcessingRecipe<?,?> r && r.getRollableResults().size() == 1;
    }

    private static boolean oneForOne(WorkshopPlanner.Producer p) {
        return singleResult(p) && p.outputs().getFirst().getCount() == 1;
    }

    private static boolean plankCut(WorkshopPlanner.Producer p) {
        return singleResult(p) && p.holder().value().getType() == AllRecipeTypes.CUTTING.getType()
                && p.outputs().getFirst().getCount() > 1 && p.outputs().getFirst().is(ItemTags.PLANKS);
    }

    private static boolean pressing(WorkshopPlanner.Producer p) {
        return oneForOne(p) && p.holder().value().getType() == AllRecipeTypes.PRESSING.getType();
    }

    private static WorkshopSupplier press(ServerLevel level, MechanicalPressBlockEntity press, DepotBlockEntity depot,
                                           List<Ingredient> missing, ConduitFilter filter) {
        // A positive filter naming a different pressed part can describe a different line.
        // A broken filter (e.g. an apple) still needs attention on the original line.
        boolean named = false;
        if (!filter.deny) for (var sample : filter.items) {
            if (sample.isEmpty()) continue;
            if (WorkshopPlanner.producersFor(level, sample.getItem()).stream().anyMatch(WorkshopSupplier::pressing))
                named = true;
        }
        WorkshopSupplier found = null;
        int probes = 0;
        for (var need : missing) for (var product : need.getItems()) {
            if (++probes > MAX_SAMPLES) return uncertain("Check press recipe");
            for (var p : WorkshopPlanner.producersFor(level, product.getItem())) {
                if (!pressing(p) || !need.test(p.outputs().getFirst())
                        || named && !filter.test(p.outputs().getFirst())) continue;
                for (var raw : p.inputs().getFirst().getItems()) {
                    if (++probes > MAX_SAMPLES) return uncertain("Check press recipe");
                    var selected = press.getRecipe(raw).orElse(null);
                    if (selected == null || !selected.id().equals(p.id())) continue;
                    if (found != null && !found.alternative.id().equals(p.id())) return uncertain("Check shared press lines");
                    var held = depot.getHeldItem();
                    String why;
                    if (ItemStack.isSameItemSameComponents(held, product)) why = "Awaiting conduit delivery";
                    else if (!level.isEmptyBlock(depot.getBlockPos().above())) why = "Clear below press";
                    else if (press.getSpeed() == 0) why = "Press stopped";
                    else if (held.isEmpty()) why = "Feed press " + raw.getHoverName().getString();
                    else if (!p.inputs().getFirst().test(held)) why = "Check Depot input";
                    else why = "Waiting for press";
                    found = new WorkshopSupplier(p.outputs().getFirst(), p, true, why);
                }
            }
        }
        return found;
    }

    private static boolean acceptsPlankCut(List<WorkshopPlanner.Producer> candidates, ItemStack product,
                                           ExtractionPolicy feed) {
        int probes = 0;
        for (var p : candidates) {
            if (!plankCut(p) || !ItemStack.isSameItemSameComponents(p.outputs().getFirst(), product)) continue;
            for (var raw : p.inputs().getFirst().getItems()) {
                if (++probes > MAX_SAMPLES) return false;
                if (feed.matches(raw)) return true;
            }
        }
        return false;
    }

    // A configured cut can justify waiting. Only one-for-one stripping can also offer
    // a local substitute. Never turn the saw's batch size into a promise to any worker.
    private static WorkshopSupplier saw(ServerLevel level, SawBlockEntity saw, DepotBlockEntity depot,
                                        PrecisionExtractorEntity exit, ItemStack product) {
        var flow = exit.output();
        var inlet = saw.getBlockPos().relative(flow.getOpposite());
        var supply = inlet.relative(flow.getOpposite());
        if (!level.hasChunkAt(inlet) || !level.hasChunkAt(supply)) return uncertain("Supply line partly unloaded");
        if (!(level.getBlockEntity(inlet) instanceof PrecisionExtractorEntity feed) || feed.output() != flow
                || !(level.getBlockEntity(supply) instanceof BarrelBlockEntity)) return uncertain("Check saw feed");
        var movement = saw.getItemMovementVec().dot(Vec3.atLowerCornerOf(flow.getNormal()));
        if (saw.getBlockState().getValue(BlockStateProperties.FACING) != Direction.UP
                || movement == 0 || saw.getSpeed() != 0 && movement < 0) return uncertain("Check saw direction");
        var selection = saw.getBehaviour(FilteringBehaviour.TYPE);
        if (selection == null || !selection.test(product)) return uncertain("Check saw filter");
        var candidates = WorkshopPlanner.producersFor(level, product.getItem());
        WorkshopPlanner.Producer strip = null;
        if (product.is(ItemTags.PLANKS)) {
            if (!acceptsPlankCut(candidates, product, feed.policy)) return uncertain("Check saw recipe or feed");
        } else {
            strip = candidates.stream().filter(p -> p.kind() == WorkshopPlanner.Kind.STRIP).findFirst().orElse(null);
            if (strip == null || !ItemStack.isSameItemSameComponents(strip.outputs().getFirst(), product))
                return uncertain("Check saw recipe");
            var raw = strip.inputs().getFirst().getItems()[0];
            if (!feed.policy.matches(raw)) return uncertain("Check saw filter");
            if (candidates.stream().noneMatch(p -> oneForOne(p) && p.holder().value().getType() == AllRecipeTypes.CUTTING.getType()
                    && p.inputs().getFirst().test(raw) && ItemStack.isSameItemSameComponents(p.outputs().getFirst(), product)))
                return uncertain("Check saw recipe");
        }
        if (level.getCapability(Capabilities.ItemHandler.BLOCK, supply, flow) == null
                || level.getCapability(Capabilities.ItemHandler.BLOCK, saw.getBlockPos(), flow.getOpposite()) == null
                || level.getCapability(Capabilities.ItemHandler.BLOCK, depot.getBlockPos(), flow) == null)
            return uncertain("Check saw ports");
        if (!ConduitRedstone.signalAreaLoaded(level, inlet) || !ConduitRedstone.signalAreaLoaded(level, exit.getBlockPos()))
            return uncertain("Supply line partly unloaded");
        var held = depot.getHeldItem();
        String why;
        if (!exit.enabledForFitting()) why = "Output funnel paused";
        else if (exit.buffered() > 0) why = "Check output barrel";
        else if (!held.isEmpty()) why = exit.policy.matches(held) ? "Awaiting output funnel" : "Check saw Depot";
        else if (saw.getSpeed() == 0) why = "Saw stopped";
        else if (!saw.inventory.isEmpty()) why = "Saw cutting";
        else if (!feed.enabledForFitting()) why = "Feed funnel paused";
        else if (feed.buffered() > 0) why = "Check saw feed";
        else why = "Waiting for saw";
        return new WorkshopSupplier(product.copyWithCount(1), strip, false, why);
    }
}
