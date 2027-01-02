package dev.zythis.coppermine;

import static dev.zythis.coppermine.WorkshopDriveChoices.Line;
import static dev.zythis.coppermine.WorkshopDriveChoices.Preset;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/** Drawn ratios only. A custom train can stay, but its gearing is not a 1:1 estimate. */
final class SawmillDrives {
    private SawmillDrives() {}

    // A neighboring lot or an accessory on a second shaft changes both the safety and the bill.
    static boolean independent(ServerLevel level, WorkshopLot lot, Line line) {
        return (!line.wheel() || standardTrain(level, lot)) && separate(level, lot, line);
    }

    // Keep leaves an installed wheel alone. A newly ordered wheel needs a safe connection too.
    static boolean separate(ServerLevel level, WorkshopLot lot, Line line) {
        var pos = line.at(lot, line.hub());
        // Both ends of the sealed drive couple. Even an empty or one-sided wheel socket could
        // start an unintended train when fitted, before the new network has any members to check.
        var inside = line.wheel() ? lot.local(4, 2, 2) : line.at(lot, line.consumer());
        var outward = Direction.getNearest(pos.getX() - inside.getX(), 0, pos.getZ() - inside.getZ());
        var end = pos.relative(outward);
        if (!level.hasChunkAt(end) || !level.hasChunkAt(pos)) return false;
        var state = level.getBlockState(end);
        if (state.getBlock() instanceof IRotate part && part.hasShaftTowards(level, end, state, outward.getOpposite()))
            return false;
        var allowed = new HashSet<BlockPos>();
        allowed.add(pos);
        allowed.add(line.at(lot, line.consumer()));
        if (line.wheel()) {
            allowed.add(lot.local(4, 2, 2));
            allowed.add(lot.local(3, 2, 2));
            allowed.add(lot.local(3, 1, 2));
            allowed.add(lot.local(2, 1, 2));
        }
        // A missing hub or unfinished train can have independently powered sections. Check the
        // consumer and intermediate gears too, before joining them with a new shaft or drive.
        var source = level.getBlockEntity(pos);
        for (var at : allowed) {
            if (!level.hasChunkAt(at)) return false;
            if (!(level.getBlockEntity(at) instanceof KineticBlockEntity part) || !part.hasNetwork()) continue;
            var network = part.getOrCreateNetwork();
            for (var motor : network.sources.keySet()) if (motor != source) return false;
            for (var member : network.members.keySet()) if (!allowed.contains(member.getBlockPos())) return false;
        }
        return true;
    }

    static boolean standardTrain(ServerLevel level, WorkshopLot lot) {
        for (var cell : WorkshopPlan.of(VillageBlueprint.SAWMILL, 2, "water").oriented(lot)) {
            if (!WorkshopDrive.transmission(cell)) continue;
            var pos = lot.ground().offset(cell.offset());
            if (!level.hasChunkAt(pos)) return false;
            var state = level.getBlockState(pos);
            if (!state.isAir() && !state.equals(cell.sample())) return false;
        }
        return true;
    }

    static List<Line> lines() {
        var mixer = BlockStressValues.getImpact(AllBlocks.MECHANICAL_MIXER.get());
        return List.of(
            new Line("Saw", new BlockPos(-5, 2, 2), Direction.Axis.X, new BlockPos(-1, 1, 2),
                AllBlocks.WATER_WHEEL.get(), BlockStressValues.getImpact(AllBlocks.MECHANICAL_SAW.get()),
                List.of(Preset.CRUISE, Preset.FAST),
                "A faster cut needs a clear Depot. A slow outlet can erase the gain."),
            new Line("Gardener", new BlockPos(0, 1, 8), Direction.Axis.Z, new BlockPos(0, 1, 7),
                WaterMillContent.ADVANCED_COMPACT.get(), mixer,
                List.of(Preset.CRUISE, Preset.FAST),
                "Tending runs separately. Speed cannot replace water or growth time."),
            new Line("Artisan", new BlockPos(2, 1, 6), Direction.Axis.X, new BlockPos(1, 1, 6),
                WaterMillContent.ADVANCED_COMPACT.get(),
                mixer + BlockStressValues.getImpact(AllBlocks.MECHANICAL_PRESS.get()) + GolemContent.ASSEMBLY_GOLEM_STRESS,
                List.of(Preset.CRUISE, Preset.HEAVY),
                "Faster crafting needs more capacity. Keep the crew drawer supplied."));
    }
}
