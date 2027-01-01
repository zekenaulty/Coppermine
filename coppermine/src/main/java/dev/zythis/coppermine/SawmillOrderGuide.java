package dev.zythis.coppermine;

import static dev.zythis.coppermine.SawmillJobs.filter;

import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import dev.zythis.coppermine.SawmillCut.Stock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

/** Inspection only. Stored goods, items in work and fresh deliveries have different meanings. */
record SawmillOrderGuide(String supply, String shortage, String fault) {
    static String bill(WorkshopLot lot, SawmillJobs.Order order) {
        String raw = switch (order.feed()) {
            case LOG -> "log (oak, spruce or another tree)";
            case WOOD -> "wood block with bark on all sides";
            case NETHER -> "crimson or warped stem or hyphae";
            case BAMBOO -> "block of bamboo";
        };
        return "Street barrel · " + lot.local(1, 1, 0).toShortString() + "\n1 " + raw + " → "
            + (order.boards() ? order.feed().stocks.getFirst().yield() + " matching planks" : "1 matching stripped block")
            + "\n" + (order.boards() ? "Second cut via the high barrel." : "Return off. Take stripped stock.")
            + "\nRear barrel · " + lot.local(1, 1, 5).toShortString()
            + (order.building() ? "\nKeep one plank per kind. Surplus → building drawer at " + lot.local(2, 1, 6).toShortString()
                + ". Stock paving first or the floor may spend planks. Feed continues after the build." : "")
            + (order.trees() ? "\nCrew drawer at " + lot.local(0, 1, 6).toShortString()
                + " refills the street. Keep one available log per kind." : "");
    }

    private static boolean unlocked(BaseContainerBlockEntity container) {
        return container != null && container.collectComponents().getOrDefault(DataComponents.LOCK, LockCode.NO_LOCK)
            .equals(LockCode.NO_LOCK);
    }

    private static RandomizableContainerBlockEntity barrel(ServerLevel level, BlockPos at) {
        var bin = WorkshopStorage.bin(level, at);
        return unlocked(bin) ? bin : null;
    }

    private static ProjectTableEntity table(ServerLevel level, BlockPos at) {
        return level.hasChunkAt(at) && level.getBlockEntity(at) instanceof ProjectTableEntity table
            && unlocked(table) ? table : null;
    }

    private static long count(RandomizableContainerBlockEntity barrel, ItemStack sample) {
        if (barrel instanceof TieredStorageEntity tier && tier.protectedStock()) return tier.stock().total(sample);
        long held = 0;
        for (int i = 0; i < barrel.getContainerSize(); i++) {
            var stack = barrel.getItem(i);
            if (ItemStack.isSameItemSameComponents(stack, sample)) held += stack.getCount();
        }
        return held;
    }

    private static boolean room(RandomizableContainerBlockEntity barrel, ItemStack sample) {
        if (barrel instanceof TieredStorageEntity tier && tier.protectedStock())
            return tier.stock().plan(sample.copyWithCount(1), false).accepted() > 0;
        for (int i = 0; i < barrel.getContainerSize(); i++) {
            var stack = barrel.getItem(i);
            if (stack.isEmpty() || ItemStack.isSameItemSameComponents(stack, sample)
                    && stack.getCount() < stack.getMaxStackSize()) return true;
        }
        return false;
    }

    static boolean permits(SawBlockEntity saw, SawmillJobs.Order order) {
        var filter = saw.getBehaviour(FilteringBehaviour.TYPE);
        if (filter == null || order == null) return false;
        if (filter.getFilter().isEmpty()) return true;
        for (var stock : order.feed().stocks) {
            if (!filter.test(new ItemStack(stock.stripped()))
                    || order.boards() && !filter.test(new ItemStack(stock.boards()))) return false;
        }
        return true;
    }

    static String returnWait(ServerLevel level, BlockPos at) {
        var bin = barrel(level, at);
        if (bin == null) return "Check access to the high return barrel.";
        if (bin instanceof TieredStorageEntity tier && tier.protectedStock()) {
            var stock = tier.stock();
            for (int i = 0; i < stock.size(); i++) if (stock.count(i) > 0) return clearReturn();
        } else if (!bin.isEmpty()) return clearReturn();
        return "";
    }

    private static String clearReturn() {
        return "Let the high barrel drain or take the waiting timber before switching.";
    }

    private static SawmillOrderGuide unavailable(String store) {
        return new SawmillOrderGuide("", "", "Check access to the " + store + ".");
    }

    static SawmillOrderGuide read(WorkshopSetup setup) {
        if (!setup.ready()) return new SawmillOrderGuide("", "Check the marked connections.", "");
        var lot = setup.site.lot();
        var level = setup.level;
        var order = SawmillJobs.find(setup.site.plan().stage(), setup.job.key());
        if (order == null) return unavailable("selected Sawmill job");
        var input = barrel(level, lot.local(1, 1, 0));
        if (input == null) return unavailable("street barrel");
        var high = barrel(level, lot.local(1, 3, 3));
        if (high == null) return unavailable("high return barrel");
        var rear = barrel(level, lot.local(1, 1, 5));
        if (rear == null) return unavailable("rear barrel");
        var raw = filter(order.feed(), Stock::raw);
        var intermediate = filter(order.feed(), Stock::stripped);
        var goods = order.boards() ? filter(order.feed(), Stock::boards) : intermediate;
        long waiting = raw.stream().mapToLong(s -> count(input, s)).sum();
        long returning = intermediate.stream().mapToLong(s -> count(high, s)).sum();
        long held = goods.stream().mapToLong(s -> count(rear, s)).sum();
        if (!(level.getBlockEntity(lot.local(1, 1, 3)) instanceof DepotBlockEntity depot)
                || !(level.getBlockEntity(lot.local(1, 1, 2)) instanceof SawBlockEntity saw))
            return unavailable("saw and Depot");
        var cut = depot.getHeldItem();
        String supply = "Street " + waiting + " · Saw " + (saw.inventory.isEmpty() ? "clear" : "busy")
            + " · Depot " + (cut.isEmpty() ? "clear" : cut.getCount() + " × " + cut.getHoverName().getString())
            + "\nHigh barrel " + returning + " · Rear stock " + held;
        String fault = "";
        if (!returnWait(level, lot.local(1, 3, 3)).isEmpty() && (returning == 0 || !order.boards()))
            fault = "Take unrelated stock out of the high return barrel.";
        if (!cut.isEmpty()) {
            boolean again = order.boards() && intermediate.stream().anyMatch(s -> ItemStack.isSameItemSameComponents(s, cut));
            if (!again && goods.stream().noneMatch(s -> ItemStack.isSameItemSameComponents(s, cut)))
                fault = "Take the other product off the Depot.";
            else if (!room(again ? high : rear, cut)) fault = again
                ? "Free space in the high return barrel." : "Free space in the rear barrel.";
        }
        if (order.building()) {
            var drawer = table(level, lot.local(2, 1, 6));
            if (drawer == null) return unavailable("building drawer");
            supply += "\nBuilding drawer · available " + goods.stream().mapToLong(drawer::availableSupply).sum();
            for (var item : goods) if (count(rear, item) > 1 && !drawer.depositDrawer(-1, item.copy(), true).isEmpty())
                fault = "Free space in the building drawer. One plank per kind stays in the rear barrel.";
        }
        String shortage = waiting > 0 ? "" : "Next cut · add " + order.feed().title + " to the street barrel.";
        if (order.trees()) {
            var crew = table(level, lot.local(0, 1, 6));
            if (crew == null) return unavailable("crew drawer");
            long surplus = raw.stream().mapToLong(s -> Math.max(0, crew.availableSupply(s) - 1)).sum();
            supply += "\nCrew logs above reserve " + surplus;
            if (surplus > 0) {
                shortage = "";
                for (var log : raw) if (crew.availableSupply(log) > 1 && !room(input, log))
                    fault = "Make room in the street barrel for the next harvest.";
            }
            else if (waiting == 0) shortage = "Wait for the Gardener or add logs to the street barrel.";
        }
        return new SawmillOrderGuide(supply, shortage, fault);
    }
}
