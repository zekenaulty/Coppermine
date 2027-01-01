package dev.zythis.coppermine;

import static dev.zythis.coppermine.PressingHouseJobs.face;
import static dev.zythis.coppermine.PressingHouseJobs.samples;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import dev.zythis.coppermine.WorkshopRoutes.Face;
import dev.zythis.coppermine.WorkshopRoutes.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** The upper line feeds parts and carries the drive. The lower line moves the work, never loose parts. */
final class ClockmakerLine {
    private ClockmakerLine() {}

    static Set<Direction> shafts(WorkshopLot lot, String key) {
        var rear = lot.forward();
        var hand = rear.getCounterClockWise();
        return switch (key) {
            case "clock.hub" -> Set.of(hand, Direction.UP);
            case "clock.turn" -> Set.of(Direction.DOWN, rear);
            case "clock.small", "clock.large" -> Set.of(rear.getOpposite(), hand, rear);
            case "clock.iron" -> Set.of(rear.getOpposite(), hand);
            default -> Set.of();
        };
    }

    /** No recipe, unexpected sequence or unrepresentable output palette means no safe automatic job. */
    static List<Target> targets(ServerLevel level, WorkshopLot lot) {
        var recipes = SequencedAssemblyHelper.findRecipesForProduct(level, AllItems.PRECISION_MECHANISM.get());
        if (recipes.size() != 1) return List.of();
        var holder = recipes.getFirst();
        var recipe = holder.value();
        var sheet = AllItems.GOLDEN_SHEET.asStack();
        if (recipe.getLoops() != 5 || recipe.getSequence().size() != 3 || !recipe.getIngredient().test(sheet))
            return List.of();
        var parts = samples(AllBlocks.COGWHEEL.get(), AllBlocks.LARGE_COGWHEEL.get(), Items.IRON_NUGGET);
        var results = recipe.resultPool.stream().map(out -> out.getStack().copyWithCount(1)).toList();
        if (results.isEmpty() || results.size() > ConduitFilter.SIZE
                || results.stream().anyMatch(s -> s.isEmpty() || s.is(recipe.getTransitionalItem().getItem())))
            return List.of();
        for (int i = 0; i < parts.size(); i++) {
            var op = SequencedAssemblyHelper.describeStep(recipe, i);
            if (op.kind() != SequencedAssemblyHelper.StepKind.DEPLOYING || op.keepHeldItem()
                    || !op.requiresItem() || !op.itemIngredient().test(parts.get(i))) return List.of();
        }

        var small = new ArrayList<ItemStack>();
        var large = new ArrayList<ItemStack>();
        var iron = new ArrayList<ItemStack>();
        var rounds = List.of(small, large, iron);
        for (int step = 1; step < SequencedAssemblyHelper.totalSteps(recipe); step++)
            rounds.get(step % 3).add(SequencedAssemblyHelper.buildTransitionalStack(holder, step));
        var feed = new ArrayList<>(small);
        feed.addFirst(sheet);
        var rear = lot.forward();
        var hand = rear.getCounterClockWise();
        var none = List.<ItemStack>of();
        var supply = face(Direction.UP, 1, feed, 4, small);
        supply.settings().speed = 0; // Admit individual sheets. Never empty the stock as a stack onto A.
        // C can emit any genuine last roll or the next round. Split at the receivers on the same channel.
        // The union need not fit in nine slots. Never pull an awaiting (2, 5, 8, 11, 14) from its Depot.
        var last = face(hand, 4, iron, 3, iron);
        last.settings().extractFilter.deny = true;
        return List.of(
            target(lot, "turn", 3, 2, "Turn the axle toward the rear", "Bench shaft"),
            target(lot, "small", 3, 4, "Supply and drive the first hand", "Small cog",
                face(hand, 0, none, 0, List.of(parts.get(0)))),
            target(lot, "large", 3, 5, "Take parts and drive the second hand", "Large cog",
                face(Direction.DOWN, 0, parts, 0, none), face(hand, 0, none, 0, List.of(parts.get(1)))),
            target(lot, "iron", 3, 6, "Supply and drive the third hand", "Iron nugget",
                face(hand, 0, none, 0, List.of(parts.get(2)))),
            target(lot, "first", 1, 4, "Accept a sheet or a new round", "Large cog Depot",
                face(hand, 2, large, 1, feed)),
            target(lot, "second", 1, 5, "Start and return unfinished work", "Iron Depot and stock barrel",
                supply, face(hand, 3, iron, 2, large)),
            target(lot, "third", 1, 6, "Separate unfinished rounds from every result", "Returns and rear barrel",
                last, face(rear, 0, none, 4, results)),
            target(lot, "hub", 2, 2, "Lift power from the wheel", "Upper shaft turn"));
    }

    private static Target target(WorkshopLot lot, String key, int y, int depth, String purpose, String to, Face... faces) {
        return new Target("clock." + key, lot.local(6, y, depth), purpose, to, List.of(faces));
    }
}
