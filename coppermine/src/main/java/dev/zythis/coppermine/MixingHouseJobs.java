package dev.zythis.coppermine;

import static dev.zythis.coppermine.PressingHouseJobs.face;
import static dev.zythis.coppermine.PressingHouseJobs.samples;

import com.simibubi.create.AllItems;
import dev.zythis.coppermine.WorkshopRoutes.Job;
import dev.zythis.coppermine.WorkshopRoutes.Target;
import java.util.List;
import java.util.Set;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** One selector and two independent, filtered routes. A recipe portion is never a reserve. */
final class MixingHouseJobs {
    private MixingHouseJobs() {}

    static final WorkshopRoutes.Source SOURCE = new WorkshopRoutes.Source(
        (level, lot, stage) -> List.of(
            job(lot, "dirt", "Dirt", samples(Items.SAND, Items.GRAVEL, Items.CLAY_BALL)),
            job(lot, "brass", "Brass Ingots · Kindled heat", samples(Items.COPPER_INGOT, AllItems.ZINC_INGOT.get()))),
        key -> List.of(), MixingHouseJobs::basinProduct, (level, lot) -> false,
        (level, lot) -> List.of(), (lot, key) -> Set.of());

    private static ItemStack basinProduct(String key) {
        return switch (key) {
            case "dirt" -> new ItemStack(Items.DIRT);
            case "brass" -> AllItems.BRASS_INGOT.asStack();
            default -> ItemStack.EMPTY;
        };
    }

    private static Job job(WorkshopLot lot, String key, String name, List<ItemStack> ingredients) {
        var rear = lot.forward();
        var front = rear.getOpposite();
        var none = List.<ItemStack>of();
        var feed = face(rear, 2, ingredients, 0, none);
        // Both recipes use one of each. A short barrel keeps the whole next portion.
        feed.settings().precision(new ConduitPrecision(ConduitPrecision.Mode.RECIPE_RATIO, 1, 0, true, false, List.of()));
        var take = new Target("mix.feed", lot.local(1, 1, 3),
            key.equals("brass") ? "Rear · 1 Copper Ingot + 1 Zinc Ingot" : "Rear · 1 Sand + 1 Gravel + 1 Clay Ball", "Basin",
            List.of(feed, face(front, 0, none, 2, ingredients)));
        var product = List.of(basinProduct(key));
        var collect = new Target("mix.collect", lot.local(1, 1, 1), "Collect finished batches", "Street barrel",
            List.of(face(rear, 3, product, 0, none), face(front, 0, none, 3, product)));
        return new Job(key, name, List.of(take, collect), List.of(lot.local(1, 1, 2)));
    }
}
