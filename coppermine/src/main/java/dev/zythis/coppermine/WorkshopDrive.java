package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.IRotate;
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

    static boolean gearbox(BlockState state) {
        return AllBlocks.GEARBOX.has(state)
            || state.getBlock() instanceof ShiftTransmissionBlock box && box.isGearbox();
    }

    private static boolean shaftOption(BlockState state) {
        return state.getBlock() instanceof CompoundGearboxBlock || state.getBlock() instanceof ShiftTransmissionBlock
            || AllBlocks.GEARBOX.has(state) || AllBlocks.GEARSHIFT.has(state);
    }

    // A Gearbox axis is the CLOSED pair. An Omni box exposes the required plane on any axis.
    static boolean connects(Level level, BlockPos pos, BlockState state, Direction.Axis closed) {
        if (!state.getFluidState().isEmpty()) return false;
        if (AllBlocks.GEARBOX.has(state)) return state.getValue(BlockStateProperties.AXIS) == closed;
        if (!(state.getBlock() instanceof ShiftTransmissionBlock box) || !box.isGearbox()) return false;
        for (var face : Direction.values())
            if (face.getAxis() != closed && !box.hasShaftTowards(level, pos, state, face)) return false;
        return true;
    }

    // Relative to this cell. Rotate both the required transmission and its water channel with the lot.
    record Part(BlockPos hub, Direction high, BlockPos tail) {
        Part rotate(Rotation rotation) {
            return new Part(hub.rotate(rotation), rotation.rotate(high), tail.rotate(rotation));
        }

        boolean replacement(ConstructionPlan.Cell cell, BlockState state) {
            return AllBlocks.SHAFT.has(cell.sample()) && shaftOption(state)
                || AllBlocks.GEARBOX.has(cell.sample()) && gearbox(state)
                || cell.symbol() == 'w' && state.getBlock() instanceof CompactWaterMillBlock;
        }

        boolean fits(Level level, BlockPos pos, ConstructionPlan.Cell cell) {
            var state = level.getBlockState(pos);
            if (AllBlocks.GEARBOX.has(cell.sample()))
                return connects(level, pos, state, cell.sample().getValue(BlockStateProperties.AXIS));
            if (AllBlocks.SHAFT.has(cell.sample())) {
                if (!shaftOption(state) || !state.getFluidState().isEmpty()
                        || !(state.getBlock() instanceof IRotate part)) return false;
                return part.hasShaftTowards(level, pos, state, high.getOpposite())
                    && part.hasShaftTowards(level, pos, state, high)
                    && (!(part instanceof CompoundGearboxBlock gear) || gear.highSpeedFace(state) == high);
            }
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
            if (AllBlocks.SHAFT.has(cell.sample()))
                return "Shaft, Gearshift or Gearbox · connect " + high.getOpposite().getName() + " and " + high.getName()
                    + " · Compound HIGH " + high.getName();
            if (AllBlocks.GEARBOX.has(cell.sample())) {
                var axis = cell.sample().getValue(BlockStateProperties.AXIS);
                return (axis == Direction.Axis.Y ? "Horizontal" : "Vertical") + " Gearbox · connect "
                    + switch (axis) { case X -> "Y and Z"; case Y -> "X and Z"; case Z -> "X and Y"; };
            }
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
            if (AllBlocks.GEARBOX.has(c.sample())) {
                // The first bench corner takes power sideways from the hub. The other turns follow the shaft.
                var travel = bench && delta.getZ() == 0 ? Direction.WEST : high;
                return new ConstructionPlan.Cell(c.offset(), c.symbol(), c.sample(), c.properties(), c.instruction(),
                    c.alternatives(), new Part(delta, travel, tail));
            }
            if (!AllBlocks.SHAFT.has(c.sample()) && c.symbol() != 'w'
                    && !(delta.getY() == 1 && (c.symbol() == 'f'
                        || c.symbol() == 'b' && delta.distManhattan(BlockPos.ZERO) == 2
                            && high.getAxis().choose(delta.getX(), 0, delta.getZ()) != 0
                        || c.symbol() == 'U' && delta.equals(BlockPos.ZERO.above())))) return c;
            return new ConstructionPlan.Cell(c.offset(), c.symbol(), c.sample(), c.properties(), c.instruction(),
                c.alternatives(), new Part(delta, high, tail));
        }).toList();
    }

    // Relative to the drawing. Opposite ports of a Create gearbox reverse before the shift is applied.
    // At a drawn corner the gearbox is already part of the reference train.
    private static boolean reverses(ConstructionPlan.Cell cell, BlockState state) {
        if (state.getBlock() instanceof CompoundGearboxBlock gear) return (gear.stages() & 1) != 0;
        boolean straightBox = AllBlocks.SHAFT.has(cell.sample()) && gearbox(state);
        boolean shifted = state.getBlock() instanceof ShiftTransmissionBlock box ? box.isReversed(state)
            : AllBlocks.GEARSHIFT.has(state) && state.getValue(BlockStateProperties.POWERED);
        return straightBox != shifted;
    }

    // Show the required signed hub speed for the installed train.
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
            if (!transmission(cell)) continue;
            var pos = lot.ground().offset(cell.offset());
            if (!level.hasChunkAt(pos)) continue;
            var state = level.getBlockState(pos);
            if (reverses(cell, state)) sign *= -1;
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
        var cells = line.oriented(lot);
        for (var cell : cells) {
            if (!transmission(cell)) continue;
            var pos = lot.ground().offset(cell.offset());
            String problem = connectionIssue(level, pos, cell, machine);
            if (!problem.isEmpty()) return problem;
        }
        if (!machine.isSpeedRequirementFulfilled())
            return family == VillageBlueprint.MIX_HOUSE ? "Too slow. Gear the Mixer up to at least 32 RPM."
                : "Increase speed at " + at.toShortString() + ".";
        if (machine instanceof MillstoneBlockEntity mill && !MillTrial.powered(mill, lot))
            return "Reconnect the Millstone through its rear cog and vertical gearbox.";
        if (machine instanceof SawBlockEntity saw && saw.getItemMovementVec().dot(
                Vec3.atLowerCornerOf(lot.forward().getNormal())) <= 0)
            return reverse(level, lot, cells, source, "Cut " + lot.forward().getName());
        if (family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE) {
            var toward = lot.forward().getCounterClockWise();
            if (!(machine instanceof EncasedFanBlockEntity fan)
                    || fan.getAirFlowDirection() != toward)
                return reverse(level, lot, cells, source, "Blow " + toward.getName());
            if (!WorkshopFanDrive.safe(level, lot, family)) return "Check the guarded air path through to the Depot.";
        }
        return "";
    }

    static boolean transmission(ConstructionPlan.Cell cell) {
        return cell.drive() != null && (AllBlocks.SHAFT.has(cell.sample()) || AllBlocks.GEARBOX.has(cell.sample()));
    }

    // The side bench and kiln interlock also inspect the line outside a full guide survey.
    static String connectionIssue(ServerLevel level, BlockPos pos, ConstructionPlan.Cell cell, KineticBlockEntity machine) {
        if (!level.hasChunkAt(pos)) return "Load the drive at " + pos.toShortString() + ".";
        if (!cell.matches(level, pos) || !(level.getBlockEntity(pos) instanceof KineticBlockEntity part)
                || !machine.getOrCreateNetwork().members.containsKey(part)
                || !pos.relative(cell.drive().high().getOpposite()).equals(part.source))
            return "Reconnect " + pos.toShortString() + " · " + cell.guide(level, pos);
        // A multi-port box can power a side branch even with the intended output disconnected.
        if (AllBlocks.SHAFT.has(cell.sample())) {
            var next = pos.relative(cell.drive().high());
            if (!level.hasChunkAt(next)) return "Load the drive at " + next.toShortString() + ".";
            if (!(level.getBlockEntity(next) instanceof KineticBlockEntity output) || !pos.equals(output.source))
                return "Reconnect " + next.toShortString() + " to " + pos.toShortString() + ".";
        }
        return "";
    }

    private static String reverse(ServerLevel level, WorkshopLot lot, List<ConstructionPlan.Cell> cells,
                                  KineticBlockEntity source, String goal) {
        for (var cell : cells) {
            if (!transmission(cell)) continue;
            var pos = lot.ground().offset(cell.offset());
            var state = level.getBlockState(pos);
            var power = BlockStateProperties.POWERED;
            if (state.hasProperty(power) && reverses(cell, state) != reverses(cell, state.cycle(power)))
                return goal + ". " + (state.getValue(power) ? "Remove" : "Apply")
                    + " signal at " + pos.toShortString() + ".";
        }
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
