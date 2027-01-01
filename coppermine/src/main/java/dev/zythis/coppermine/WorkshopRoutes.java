package dev.zythis.coppermine;

import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Function;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Server-authored descriptions. Resolve the installed lot's orientation before making targets.
 * Each job includes the inactive faces it parks. Supply and finished stores are never work buffers. */
final class WorkshopRoutes {
    private WorkshopRoutes() {}

    @FunctionalInterface
    interface Jobs {
        List<Job> installed(ServerLevel level, WorkshopLot lot, int stage);
    }

    /** Definitions travel with the layout, never in a player's blueprint or the network packet. */
    record Source(Jobs jobs, Function<String, List<ItemStack>> pattern, Function<String, ItemStack> basinProduct,
                  BiPredicate<ServerLevel, WorkshopLot> bench,
                  BiFunction<ServerLevel, WorkshopLot, List<Target>> extension,
                  BiFunction<WorkshopLot, String, Set<Direction>> shafts) {
        Source(Jobs jobs) {
            this(jobs, key -> List.of(), key -> ItemStack.EMPTY, (level, lot) -> false,
                (level, lot) -> List.of(), (lot, key) -> Set.of());
        }
    }

    record Job(String key, String product, List<Target> targets, List<BlockPos> work) {
        Job {
            targets = List.copyOf(targets);
            work = List.copyOf(work);
        }
    }

    record Target(String key, BlockPos pos, String purpose, String destination, List<Face> faces) {
        Target {
            pos = pos.immutable();
            faces = List.copyOf(faces);
        }
    }

    /** A fresh set of primary ITEM settings, never a live port or its in-flight state. */
    record Face(Direction arm, ConduitPort settings) {}
}
