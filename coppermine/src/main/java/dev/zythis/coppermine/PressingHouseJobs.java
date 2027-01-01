package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import dev.zythis.coppermine.WorkshopRoutes.Face;
import dev.zythis.coppermine.WorkshopRoutes.Job;
import dev.zythis.coppermine.WorkshopRoutes.Target;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;

/** Descriptions only. The site owns authority, conflict checks and applying each connection. */
final class PressingHouseJobs {
    private PressingHouseJobs() {}

    static List<Job> jobs(ServerLevel level, WorkshopLot lot, int stage) {
        if (stage < 2) return List.of();
        var jobs = new ArrayList<Job>();
        jobs.add(job(lot, stage, "copper_sheet", "Copper Sheets", Items.COPPER_INGOT, AllItems.COPPER_SHEET.get()));
        jobs.add(job(lot, stage, "golden_sheet", "Golden Sheets", Items.GOLD_INGOT, AllItems.GOLDEN_SHEET.get()));
        jobs.add(job(lot, stage, "iron_sheet", "Iron Sheets", Items.IRON_INGOT, AllItems.IRON_SHEET.get()));
        jobs.add(job(lot, stage, "brass_sheet", "Brass Sheets", AllItems.BRASS_INGOT.get(), AllItems.BRASS_SHEET.get()));
        jobs.add(job(lot, stage, "deepslate", "Cobbled Deepslate", Items.STONE, Items.COBBLED_DEEPSLATE));
        jobs.add(job(lot, stage, "netherrack", "Netherrack · Kindled heat", Items.COBBLESTONE, Items.NETHERRACK));
        if (stage >= 3) jobs.add(job(lot, stage, "conduit", "Copperline Conduits",
            Items.COPPER_INGOT, AllItems.COPPER_SHEET.get()));
        return List.copyOf(jobs);
    }

    static ItemStack basinProduct(String key) {
        return switch (key) {
            case "deepslate" -> new ItemStack(Items.COBBLED_DEEPSLATE);
            case "netherrack" -> new ItemStack(Items.NETHERRACK);
            default -> ItemStack.EMPTY;
        };
    }

    static List<ItemStack> pattern(String key) {
        if (!key.equals("conduit")) return List.of();
        return samples(AllItems.COPPER_SHEET.get(), AllItems.ANDESITE_ALLOY.get(), AllItems.COPPER_SHEET.get(),
            Items.REDSTONE, AllBlocks.SHAFT.get(), AllBlocks.FLUID_PIPE.get(),
            AllItems.COPPER_SHEET.get(), AllItems.ANDESITE_ALLOY.get(), AllItems.COPPER_SHEET.get());
    }

    private static Job job(WorkshopLot lot, int stage, String key, String name, ItemLike raw, ItemLike pressed) {
        var intoShop = lot.forward();
        var street = intoShop.getOpposite();
        var work = new ArrayList<>(List.of(lot.local(1, 1, 2), lot.local(-1, 1, 2)));
        var targets = new ArrayList<Target>();
        boolean bowl = !basinProduct(key).isEmpty();
        boolean order = key.equals("conduit");
        boolean shared = !bowl && !order;
        var stock = samples(raw);
        var product = samples(pressed);
        var none = List.<ItemStack>of();
        targets.add(new Target("sheet.stock", lot.local(2, 1, 3), bowl ? "Pause ingot supply" : "Take ingots",
            shared ? "Depot and shared sheet barrel" : "Depot",
            List.of(face(street, 0, bowl ? none : stock, 1, shared ? product : none))));
        targets.add(new Target("sheet.depot", lot.local(1, 1, 3), bowl ? "Pause sheet pressing" : "Load the Depot",
            order ? "Order table line" : "Sheet barrel",
            List.of(face(street, 1, shared ? product : none, 0, bowl ? none : stock))));

        var mix = switch (key) {
            case "deepslate" -> samples(Items.STONE, Items.GRAVEL);
            case "netherrack" -> samples(Items.COBBLESTONE, Items.REDSTONE,
                BuiltInRegistries.ITEM.get(Copperline.id("coal_dust")));
            default -> none;
        };
        var blocks = bowl ? product : none;
        var source = face(intoShop, 2, mix, 0, none);
        // The first ghost is always the two-block ingredient. The rest are singles, never reserves.
        if (bowl) source.settings().precision(new ConduitPrecision(ConduitPrecision.Mode.RECIPE_RATIO,
            1, 0, true, false, List.of(2, 1, 1, 1, 1, 1, 1, 1, 1)));
        targets.add(new Target("basin.feed", lot.local(-1, 1, 3), bowl ? "Take one recipe from the rear barrel" : "Pause Basin supply", "Basin",
            List.of(source, face(street, 0, none, 2, mix))));
        targets.add(new Target("basin.collect", lot.local(-1, 1, 1), bowl ? "Collect compacted blocks" : "Pause Basin collection", "Street barrel",
            List.of(face(intoShop, 3, blocks, 0, none), face(street, 0, none, 3, blocks))));

        if (stage >= 3) {
            work.add(lot.local(1, 1, 0));
            var sheets = order ? product : none;
            var goods = order ? samples(SolarThermalContent.CONDUIT_ITEM.get()) : none;
            targets.add(new Target("order.take", lot.local(1, 1, 1), order ? "Take Copper Sheets" : "Keep sheets at the press", "Back of Project Table",
                List.of(face(intoShop, 4, sheets, 0, none), face(street, 0, none, 4, sheets))));
            targets.add(new Target("order.lift", lot.local(1, 2, 0), order ? "Lift crafted conduits" : "Pause order supply", "Barrel line",
                List.of(face(Direction.DOWN, 5, goods, 0, none))));
            targets.add(new Target("order.collect", lot.local(1, 3, 0), order ? "Collect crafted conduits" : "Pause order collection", "Barrel over the door",
                List.of(face(intoShop.getClockWise(), 0, none, 5, goods))));
        }
        return new Job(key, name, targets, work);
    }

    static List<ItemStack> samples(ItemLike... items) {
        return java.util.Arrays.stream(items).map(ItemStack::new).toList();
    }

    /** Empty means closed. An enabled arm with an empty filter would accept everything. */
    static Face face(Direction arm, int takeChannel, List<ItemStack> take, int sendChannel, List<ItemStack> send) {
        var port = new ConduitPort(ConduitDomain.ITEM);
        if (!take.isEmpty()) {
            port.extract = true;
            port.extractChannel = takeChannel;
            allow(port.extractFilter, take);
        }
        if (!send.isEmpty()) {
            port.insert = true;
            port.insertChannel = sendChannel;
            allow(port.insertFilter, send);
        }
        return new Face(arm, port);
    }

    private static void allow(ConduitFilter filter, List<ItemStack> samples) {
        if (samples.size() > ConduitFilter.SIZE) throw new IllegalArgumentException("Too many item samples");
        filter.matchComponents = true;
        for (int i = 0; i < samples.size(); i++) {
            if (samples.get(i).isEmpty()) throw new IllegalArgumentException("Missing item sample");
            filter.items[i] = samples.get(i).copyWithCount(1);
        }
    }
}
