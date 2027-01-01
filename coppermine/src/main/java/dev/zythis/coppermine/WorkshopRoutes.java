package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/** Server-authored descriptions. Resolve the installed lot's orientation before making targets.
 * Each job includes the inactive faces it parks. Supply and finished stores are never work buffers. */
final class WorkshopRoutes {
    private WorkshopRoutes() {}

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
