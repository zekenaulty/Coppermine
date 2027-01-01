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

    /** The arm chooses a neighbor. Target and rule select one port on that neighbor.
     * Use world directions resolved from the lot, and zero-based rule numbers. */
    record Face(Direction arm, Direction target, int rule, ConduitPort settings) {
        Face(Direction arm, ConduitPort settings) {
            this(arm, settings.target == null ? arm.getOpposite() : settings.target, settings.rule, settings);
        }

        Face {
            if (arm == null || target == null || rule < 0 || rule >= 16 || settings.domain != ConduitDomain.ITEM
                    || settings.target != null && (settings.target != target || settings.rule != rule))
                throw new IllegalArgumentException("Invalid workshop item rule");
        }

        // Retain the installed primary names. Include remote faces and secondary rules even when parked.
        String key() {
            return target == arm.getOpposite() && rule == 0 ? arm.getName()
                : arm.getName() + "." + target.getName() + "." + rule;
        }

        boolean matches(Direction direction, ConduitPort port) {
            return arm == direction && target == port.target && rule == port.rule;
        }

        // Looking at an unconfigured rule must not allocate a live route in the block entity.
        ConduitPort read(CopperlineConduitEntity pipe) {
            for (var port : pipe.routes(ConduitDomain.ITEM, arm)) if (matches(arm, port)) return port;
            return new ConduitPort(ConduitDomain.ITEM, target, rule, false);
        }

        ConduitObservation.Endpoint endpoint(BlockPos pos, int channel) {
            return new ConduitObservation.Endpoint(pos, arm, target, rule, channel);
        }
    }
}
