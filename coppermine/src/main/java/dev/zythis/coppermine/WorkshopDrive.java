package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.saw.SawBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Alternatives belong only to the authored drive. Never reinterpret an arbitrary schematic's shaft or water. */
final class WorkshopDrive {
    private WorkshopDrive() {}

    // Relative to this cell. Rotate both the required transmission and its water channel with the lot.
    record Part(BlockPos hub, Direction high, BlockPos tail) {
        Part rotate(Rotation rotation) {
            return new Part(hub.rotate(rotation), rotation.rotate(high), tail.rotate(rotation));
        }

        boolean replacement(ConstructionPlan.Cell cell, BlockState state) {
            return AllBlocks.SHAFT.has(cell.sample()) && state.getBlock() instanceof CompoundGearboxBlock
                || cell.symbol() == 'w' && state.getBlock() instanceof CompactWaterMillBlock;
        }

        boolean fits(Level level, BlockPos pos, ConstructionPlan.Cell cell) {
            var state = level.getBlockState(pos);
            if (AllBlocks.SHAFT.has(cell.sample()))
                return state.getBlock() instanceof CompoundGearboxBlock gear && gear.highSpeedFace(state) == high;
            if (cell.symbol() == 'w')
                return state.getBlock() instanceof CompactWaterMillBlock
                    && state.getValue(CompactWaterMillBlock.HORIZONTAL_AXIS) == high.getAxis();
            var motor = pos.offset(hub);
            if (!level.hasChunkAt(motor)) return false;
            if (level.getBlockState(motor).getBlock() instanceof CompactWaterMillBlock mill) {
                // The inexpensive mills take an axial current. Sealed tiers can keep the old race or run dry.
                return switch (cell.symbol()) {
                    case 'U' -> state.is(Blocks.WATER)
                        || mill.tier.sealed && (state.isAir() || WaterMillPlan.matches(level, pos, 'b', state));
                    case 'f' -> state.isAir() || WaterMillPlan.matches(level, pos, 'b', state);
                    case 'b' -> inlet(level, pos, motor.below(), state);
                    default -> false;
                };
            }
            // A reversed wheel still needs the same contained, two-cell race with one source.
            if (cell.symbol() != 'U' && cell.symbol() != 'f') return false;
            var end = motor.offset(tail);
            return level.hasChunkAt(end) && level.getBlockState(end).is(Blocks.WATER)
                && level.getFluidState(end).isSource() && level.getBlockState(motor.below())
                    .equals(Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 1));
        }

        // Close the new inlet before replacing a bank. A waterlogged stair can seal the outside edge of a lot.
        private boolean inlet(Level level, BlockPos pos, BlockPos under, BlockState state) {
            if (!state.is(Blocks.WATER) && !(state.getBlock() instanceof StairBlock
                    && state.getValue(BlockStateProperties.WATERLOGGED))) return false;
            for (var side : Direction.values()) {
                if (side == Direction.UP || pos.relative(side).equals(under) || state.isFaceSturdy(level, pos, side)) continue;
                var wall = pos.relative(side);
                if (!level.hasChunkAt(wall) || !level.getBlockState(wall).isFaceSturdy(level, wall, side.getOpposite()))
                    return false;
            }
            return true;
        }

        String hint(Level level, BlockPos pos, ConstructionPlan.Cell cell) {
            if (cell.symbol() == 'w') return "Water Wheel or Compact Water Mill · axis " + high.getAxis();
            if (AllBlocks.SHAFT.has(cell.sample())) return "Shaft or Compound Gearbox · HIGH " + high.getName();
            var motor = pos.offset(hub);
            if (level.hasChunkAt(motor) && level.getBlockState(motor).getBlock() instanceof CompactWaterMillBlock mill)
                return switch (cell.symbol()) {
                    case 'U' -> mill.tier.sealed ? "Leave dry or keep the water" : "Run water along axis " + high.getAxis();
                    case 'f' -> "Dam the old wheel outlet";
                    case 'b' -> "Close the floor and banks around this inlet";
                    default -> cell.label(false);
                };
            return cell.label(false);
        }
    }

    static List<ConstructionPlan.Cell> fit(List<ConstructionPlan.Cell> cells, boolean bench) {
        var wheel = cells.stream().filter(c -> c.symbol() == 'w').findFirst().orElse(null);
        if (!bench && wheel == null) return cells;
        var hub = bench ? new BlockPos(-5, 2, 2) : wheel.offset();
        var high = bench ? Direction.SOUTH : wheel.sample().getValue(BlockStateProperties.FACING).getOpposite();
        var tail = bench ? BlockPos.ZERO : cells.stream().filter(c -> c.symbol() == 'f')
            .findFirst().orElseThrow().offset().subtract(hub);
        return cells.stream().map(c -> {
            var delta = hub.subtract(c.offset());
            if (!AllBlocks.SHAFT.has(c.sample()) && c.symbol() != 'w'
                    && !(delta.getY() == 1 && (c.symbol() == 'f'
                        || c.symbol() == 'b' && delta.distManhattan(BlockPos.ZERO) == 2
                            && high.getAxis().choose(delta.getX(), 0, delta.getZ()) != 0
                        || c.symbol() == 'U' && delta.equals(BlockPos.ZERO.above())))) return c;
            return new ConstructionPlan.Cell(c.offset(), c.symbol(), c.sample(), c.properties(), c.instruction(),
                c.alternatives(), new Part(delta, high, tail));
        }).toList();
    }

    // Show the required signed hub speed for the installed train. Every odd compound stage inverts it.
    static String direction(ServerLevel level, WorkshopLot lot, WorkshopPlan plan) {
        var family = plan.family();
        boolean side = family == VillageBlueprint.SAWMILL || family == VillageBlueprint.PRESS_HOUSE;
        var high = side ? lot.forward().getCounterClockWise() : lot.forward().getOpposite();
        String shaft = "Shaft axis " + high.getAxis() + ". Compound HIGH " + high.getName() + ". ";
        if (family == VillageBlueprint.MIX_HOUSE) return shaft + "Mixer needs at least 32 RPM.";
        boolean fan = family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE;
        if (!fan && family != VillageBlueprint.SAWMILL) return shaft + "Either rotation works.";
        int sign = (side ? high : lot.forward()).getAxisDirection().getStep();
        for (var cell : plan.oriented(lot)) {
            if (cell.drive() == null || !AllBlocks.SHAFT.has(cell.sample())) continue;
            var state = level.getBlockState(lot.ground().offset(cell.offset()));
            if (state.getBlock() instanceof CompoundGearboxBlock gear && (gear.stages() & 1) != 0) sign *= -1;
        }
        var output = fan ? lot.forward().getCounterClockWise() : lot.forward();
        return shaft + "Hub " + (sign > 0 ? "positive" : "negative") + " RPM. "
            + (fan ? "Blow " : "Cut ") + output.getName() + " to the Depot.";
    }

    static String issue(ServerLevel level, WorkshopLot lot, VillageBlueprint family) {
        var at = WorkshopPlan.anchor(lot, family);
        var hub = WorkshopTrial.wheel(lot, family);
        if (!level.hasChunkAt(at) || !level.hasChunkAt(hub)
                || !(level.getBlockEntity(at) instanceof KineticBlockEntity machine)
                || !(level.getBlockEntity(hub) instanceof KineticBlockEntity source))
            return "Check the machine and hub at " + hub.toShortString() + ".";
        if (machine.isOverStressed() || source.isOverStressed())
            return "Overloaded. Lower RPM, disconnect extra loads or fit a stronger mill.";
        if (!generator(source)) {
            String fix = source instanceof CompactWaterMillEntity mill
                ? mill.sealed() ? "Check mill output." : "Run water under the mill along its shaft."
                : "Check the source and flow below the wheel.";
            return "Stalled at " + hub.toShortString() + ". " + fix;
        }
        if (!HydraulicCommission.running(machine) || !HydraulicCommission.sourcesVisible(machine))
            return "Reconnect the shaft and cogs from " + hub.toShortString() + ". Keep the drive loaded.";
        var net = machine.getOrCreateNetwork();
        if (net.sources.size() != 1 || !net.sources.containsKey(source) || !net.members.containsKey(machine)
                || net.getActualCapacityOf(source) <= 0)
            return "Power this line only from the hub at " + hub.toShortString() + ".";
        var line = WorkshopPlan.of(family, 2, "water", lot.floorMill());
        for (var cell : line.oriented(lot)) {
            if (cell.drive() == null || !AllBlocks.SHAFT.has(cell.sample())) continue;
            var pos = lot.ground().offset(cell.offset());
            String problem = shaftIssue(level, pos, cell, machine);
            if (!problem.isEmpty()) return problem;
        }
        if (!machine.isSpeedRequirementFulfilled())
            return family == VillageBlueprint.MIX_HOUSE ? "Too slow. Gear the Mixer up to at least 32 RPM."
                : "Increase speed at " + at.toShortString() + ".";
        if (machine instanceof MillstoneBlockEntity mill && !MillTrial.powered(mill, lot))
            return "Reconnect the Millstone through its rear cog and vertical gearbox.";
        if (machine instanceof SawBlockEntity saw && saw.getItemMovementVec().dot(
                Vec3.atLowerCornerOf(lot.forward().getNormal())) <= 0)
            return reverse(source, "Cut " + lot.forward().getName());
        if (family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE) {
            var toward = lot.forward().getCounterClockWise();
            if (!(machine instanceof EncasedFanBlockEntity fan)
                    || fan.getAirFlowDirection() != toward) return reverse(source, "Blow " + toward.getName());
            if (!WorkshopFanDrive.safe(level, lot, family)) return "Check the guarded air path through to the Depot.";
        }
        return "";
    }

    // The side bench and kiln interlock also inspect the line outside a full guide survey.
    static String shaftIssue(ServerLevel level, BlockPos pos, ConstructionPlan.Cell cell, KineticBlockEntity machine) {
        if (!level.hasChunkAt(pos)) return "Load the shaft at " + pos.toShortString() + ".";
        if (!cell.matches(level, pos) || !(level.getBlockEntity(pos) instanceof KineticBlockEntity part)
                || !machine.getOrCreateNetwork().members.containsKey(part)
                || !pos.relative(cell.drive().high().getOpposite()).equals(part.source))
            return "Reconnect " + pos.toShortString() + " · " + cell.guide(level, pos);
        return "";
    }

    private static String reverse(KineticBlockEntity source, String goal) {
        String action = source instanceof CompactWaterMillEntity mill
            ? mill.sealed() ? "Reverse the mill" : "Reverse flow along the shaft"
            : "Swap source and flow under the wheel";
        return goal + ". " + action + " at " + source.getBlockPos().toShortString() + ".";
    }

    static boolean generator(KineticBlockEntity source) {
        if (source.hasSource() || !HydraulicCommission.running(source)) return false;
        if (source instanceof CompactWaterMillEntity mill) return mill.driving();
        return source instanceof WaterWheelBlockEntity wheel && AllBlocks.WATER_WHEEL.has(wheel.getBlockState())
            && HydraulicCommission.waterDriven(wheel);
    }
}
