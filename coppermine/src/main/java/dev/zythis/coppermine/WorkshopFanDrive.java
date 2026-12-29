package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.fan.processing.AllFanProcessingTypes;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;

/** Raise the shaft beside the right rear post. Both fan houses keep the starter's guarded work line. */
final class WorkshopFanDrive {
    private WorkshopFanDrive() {}

    static void add(WorkshopPlan.Builder b, VillageBlueprint family) {
        var cog = AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        b.part(4, 1, 2, cog, "Small cog across doorway", "axis");
        b.part(4, 2, 2, cog, "Small cog across doorway", "axis");
        b.part(5, 2, 2, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y),
            "Horizontal gearbox", "axis");
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        for (int d = 3; d <= 4; d++) b.symbol(5, 2, d, 's', shaft);
        // With the door facing south, local left is east. The gearbox and cog pair each invert once.
        b.wheel(5, 2, 5, Direction.SOUTH, Direction.EAST);
        b.proof(1, 1, 2, family == VillageBlueprint.BLAST_HOUSE ? "blasting" : "sluicing");
    }

    /** The air current is cached by Create. Also check the actual guards, even on the very tick one is removed. */
    static boolean safe(ServerLevel level, WorkshopLot lot, VillageBlueprint family) {
        boolean hot = family == VillageBlueprint.BLAST_HOUSE;
        if (!hot && family != VillageBlueprint.WASH_HOUSE) return false;
        var source = lot.local(3, 1, 2);
        var catalyst = lot.local(2, 1, 2);
        var depot = lot.local(1, 1, 2);
        var stop = lot.local(0, 1, 2);
        var toward = lot.forward().getCounterClockWise();
        if (!level.hasChunkAt(source) || !(level.getBlockEntity(source) instanceof EncasedFanBlockEntity fan)
                || !HydraulicCommission.running(fan) || fan.getAirFlowDirection() != toward
                || !level.hasChunkAt(depot) || !(level.getBlockEntity(depot) instanceof DepotBlockEntity)
                || !matches(level, stop, 'T') || !matches(level, catalyst, hot ? 'E' : 'U')) return false;
        if (hot) {
            if (!matches(level, depot.above(), 'J')) return false;
        } else if (!matches(level, lot.local(2, 1, 1), 'T') || !matches(level, lot.local(2, 1, 3), 'T')) return false;
        var air = fan.getAirCurrent();
        return air.pushing && air.direction == toward && air.maxDistance <= 2
            && air.bounds.intersects(new AABB(depot)) && !air.bounds.intersects(new AABB(stop))
            && air.getTypeAt(1) == (hot ? AllFanProcessingTypes.BLASTING : AllFanProcessingTypes.SPLASHING);
    }

    private static boolean matches(ServerLevel level, BlockPos pos, char symbol) {
        return level.hasChunkAt(pos) && VillageBlueprint.matches(level, pos, symbol, VillageBlueprint.sample(symbol, false));
    }
}
