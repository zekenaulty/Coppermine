package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Shared, relative construction rules. No player, plot, contract or progress lives in a design. */
public record ConstructionPlan(String title, List<Cell> cells) {
    public record Cell(BlockPos offset, char symbol, BlockState sample, Set<String> properties, String instruction,
                       List<Block> alternatives, WorkshopDrive.Part drive, boolean architectural,
                       BlockState cover) {
        Cell(BlockPos offset, char symbol, BlockState sample, Set<String> properties, String instruction,
             List<Block> alternatives, WorkshopDrive.Part drive, boolean architectural) {
            this(offset, symbol, sample, properties, instruction, alternatives, drive, architectural, null);
        }

        public Cell(BlockPos offset, char symbol, BlockState sample, Set<String> properties, String instruction,
                    List<Block> alternatives, WorkshopDrive.Part drive) {
            this(offset, symbol, sample, properties, instruction, alternatives, drive, false);
        }

        Cell(BlockPos offset, char symbol, BlockState sample, Set<String> properties, String instruction,
             List<Block> alternatives) {
            this(offset, symbol, sample, properties, instruction, alternatives, null);
        }

        Cell(BlockPos offset, char symbol, BlockState sample, Set<String> properties, String instruction) {
            this(offset, symbol, sample, properties, instruction, List.of());
        }

        Cell(BlockPos offset, char symbol, BlockState sample, Set<String> properties) {
            this(offset, symbol, sample, properties, "");
        }

        Cell rotate(Rotation rotation) {
            var state = sample.rotate(rotation);
            // Directional ports without a Block.rotate override still need the authored direction.
            if (!instruction.isEmpty()) {
                for (var property : java.util.List.of(BlockStateProperties.FACING,
                        BlockStateProperties.HORIZONTAL_FACING))
                    if (sample.hasProperty(property))
                        state = state.setValue(property, rotation.rotate(sample.getValue(property)));
                for (var property : java.util.List.of(BlockStateProperties.AXIS,
                        BlockStateProperties.HORIZONTAL_AXIS))
                    if (sample.hasProperty(property) && sample.getValue(property).isHorizontal())
                        state = state.setValue(property, rotation.rotate(Direction.fromAxisAndDirection(sample.getValue(property),
                            Direction.AxisDirection.POSITIVE)).getAxis());
            }
            return new Cell(offset.rotate(rotation), symbol, state, properties, instruction, alternatives,
                drive == null ? null : drive.rotate(rotation), architectural, cover == null ? null : cover.rotate(rotation));
        }

        public boolean clearance() { return symbol == 'A' || sample.isAir(); }

        public boolean matches(Level level, BlockPos pos) {
            if (cover != null) return level.getBlockState(pos).is(sample.getBlock())
                && level.getBlockEntity(pos) instanceof CopperlineConduitEntity
                && ConduitFacade.at(level, pos) == (cover.isAir() ? null : cover);
            if (drive != null && drive.fits(level, pos, this)) return true;
            if (architectural && symbol == 0) {
                var material = VillageBlueprint.materialAt(level, pos, true);
                return alternatives.contains(material.getBlock()) || VillageSchematics.matches(material, sample, properties);
            }
            if (!alternatives.isEmpty()) {
                if (sample.is(Blocks.BARREL) || sample.is(Blocks.CHEST))
                    return WorkshopStorage.fits(level, pos, sample, properties);
                var actual = level.getBlockState(pos);
                if (alternatives.contains(actual.getBlock())) {
                    if (!(sample.getBlock() instanceof CompactWaterMillBlock)) return true;
                    if (WorkshopDrive.gearbox(actual))
                        return WorkshopDrive.connects(level, pos, actual, Direction.Axis.Y);
                    var expected = sample.getValue(BlockStateProperties.HORIZONTAL_AXIS);
                    return actual.getFluidState().isEmpty() && (actual.getBlock() instanceof CompactWaterMillBlock
                        ? actual.getValue(BlockStateProperties.HORIZONTAL_AXIS)
                        : actual.getValue(BlockStateProperties.AXIS)) == expected;
                }
            }
            if (Character.isLowerCase(symbol)) return WaterMillPlan.matches(level, pos, symbol, sample);
            if (symbol != 0) return VillageBlueprint.matches(level, pos, symbol, sample, architectural);
            return VillageSchematics.matches(level.getBlockState(pos), sample, properties);
        }

        public boolean fitsWorkshop(Level level, BlockPos pos, boolean mill) {
            return WorkshopCapture.fits(level, pos, this, mill);
        }

        public boolean needsCover(Level level, BlockPos pos) {
            return cover != null && level.hasChunkAt(pos) && level.getBlockState(pos).is(sample.getBlock());
        }

        public String guide(Level level, BlockPos pos) {
            if (needsCover(level, pos)) return cover.isAir() ? "Remove the cover with the Cover Tool"
                : "Fit " + cover.getBlock().getName().getString() + " with the Cover Tool";
            if (symbol == 'Z' && com.simibubi.create.AllBlocks.DEPOT.has(level.getBlockState(pos.above())))
                return VillageBlueprint.material('F', false);
            return drive == null ? label(level.dimensionType().ultraWarm()) : drive.hint(level, pos, this);
        }

        public String label(boolean hot) {
            if (!alternatives.isEmpty() && (sample.is(Blocks.BARREL) || sample.is(Blocks.CHEST)))
                return (instruction.isEmpty() ? sample.getBlock().getName().getString() : instruction) + " (ordinary or upgraded)";
            if (!instruction.isEmpty()) return instruction;
            if (Character.isLowerCase(symbol)) return WaterMillPlan.material(symbol);
            return symbol == 0 ? clearance() ? "Clear space" : sample.getBlock().getName().getString()
                : VillageBlueprint.material(symbol, hot);
        }
    }

    /** Only yaw is applied. The clicked block is always local Y zero, including after excavation. */
    public List<Cell> oriented(Direction facing) {
        Rotation rotation = VillageSchematics.rotation(facing);
        if (rotation == Rotation.NONE) return cells;
        return cells.stream().map(cell -> cell.rotate(rotation)).toList();
    }

    static VillageBlueprint works(String key) {
        for (var plan : VillageBlueprint.values()) if (plan.name().equalsIgnoreCase(key)) return plan;
        return null;
    }

    static ConstructionPlan preset(String key, boolean hot, boolean legacy) {
        return preset(key, hot, legacy, false);
    }

    static ConstructionPlan preset(String key, boolean hot, boolean legacy, boolean layout2) {
        var works = works(key);
        if (works != null) {
            // Public works' historic Anchor is the player's feet, one block above ground.
            return new ConstructionPlan(works.title, works.cells(BlockPos.ZERO.above(), Direction.SOUTH, layout2).stream()
                .map(c -> new Cell(c.pos(), c.symbol(), c.sample(hot), Set.of(), "", List.of(), null, c.architectural())).toList());
        }
        var plan = legacy ? VillageSchematics.legacy(key) : VillageSchematics.get(key);
        if (plan == null) return null;
        return new ConstructionPlan(plan.title(), plan.cells().stream()
            .map(c -> new Cell(c.offset(), (char) 0, c.state(), c.properties().keySet(), "",
                c.workshopStorage() ? WorkshopStorage.options(c.state()) : List.of())).toList());
    }

    public static ConstructionPlan read(Level level, CompoundTag design) {
        if (design.getBoolean(MillUpgrade.KEY)) {
            var upgrade = WorkshopPlan.read(design);
            return upgrade == null ? null : upgrade.plan();
        }
        if (design.contains(WorkshopDesign.KEY)) return WorkshopDesign.read(level, design);
        if (design.contains(WorkshopPrint.KEY)) {
            var drawing = WorkshopPrint.read(design);
            return drawing == null ? null : drawing.target().plan();
        }
        if (!design.contains("Palette")) return preset(design.getString("Design"),
            level.dimensionType().ultraWarm(), design.getBoolean("Legacy"), design.getInt("LayoutVersion") == 2);
        var states = design.getList("Palette", 10);
        var lookup = level.registryAccess().lookupOrThrow(Registries.BLOCK);
        List<BlockState> palette = new ArrayList<>();
        for (int i = 0; i < states.size(); i++) {
            var state = NbtUtils.readBlockState(lookup, states.getCompound(i));
            if (state.isAir() && !states.getCompound(i).getString("Name").equals("minecraft:air")) return null;
            palette.add(state);
        }
        List<Cell> cells = new ArrayList<>();
        var data = design.getIntArray("Cells");
        for (int i = 0; i + 3 < data.length; i += 4) {
            var offset = new BlockPos(data[i], data[i + 1], data[i + 2]);
            int index = data[i + 3];
            if (index < 0 || index >= palette.size()) return null;
            var state = palette.get(index);
            var properties = state.getProperties().stream().map(p -> p.getName())
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
            cells.add(new Cell(offset, (char) 0, state, properties));
        }
        return cells.isEmpty() ? null : new ConstructionPlan(design.getString("Title"), List.copyOf(cells));
    }
}
