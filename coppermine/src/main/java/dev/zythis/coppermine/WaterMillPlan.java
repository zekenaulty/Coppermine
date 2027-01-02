package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LiquidBlockContainer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** A retrofit of the manual mill. Coordinates are relative to the original door, never a second anchor. */
public final class WaterMillPlan {
    private WaterMillPlan() {}

    // Client guide only. Matching a previous setting shows what the player requested.
    // The station separately checks the current network, permissions and payment.
    public record DriveHint(boolean ready, boolean change, boolean blocked, String text) {}

    public static final class DriveHints {
        private final WorkshopDriveChoices drives;

        public DriveHints(CompoundTag ticket) {
            var plan = ticket.contains(WorkshopDriveChoices.KEY) && ticket.getBoolean(MillUpgrade.KEY)
                ? WorkshopPlan.read(ticket) : null;
            var print = ticket.contains(WorkshopDriveChoices.KEY) && ticket.contains(WorkshopPrint.KEY)
                ? WorkshopPrint.read(ticket) : null;
            drives = plan != null ? plan.drives() : print != null ? print.drives() : WorkshopDriveChoices.NONE;
        }

        public boolean hasFittings() { return !drives.fits().isEmpty(); }

        public DriveHint at(Level level, WorkshopLot lot, BlockPos pos) {
            var fit = drives.at(lot, pos);
            if (fit == null) return null;
            if (fit.correct(level, lot)) return new DriveHint(true, false, false, "");
            boolean change = !fit.before().isEmpty() && fit.before().equals(WorkshopDriveChoices.prior(level, pos));
            boolean blocked = !change && (fit.settingOnly() || !level.isEmptyBlock(pos));
            if (blocked) return new DriveHint(false, false, true,
                "Check " + fit.line().name() + " hub · changed since order · see bill");
            String action = !change ? "Add" : fit.settingOnly() ? "Set" : "Swap";
            String text = action + " " + fit.line().name() + " · " + fit.preset().rpm + " RPM · axle "
                + fit.line().axis(lot) + (fit.line().reverse(lot) ? " reverse" : " normal") + " · see bill";
            return new DriveHint(false, change, false, text);
        }
    }

    private static final class Layout {
        static final ConstructionPlan TARGET = build(false);
        static final ConstructionPlan FLOOR = build(true);
    }

    static ConstructionPlan target() { return Layout.TARGET; }

    static ConstructionPlan target(boolean floorMill) { return floorMill ? Layout.FLOOR : Layout.TARGET; }

    private static ConstructionPlan build(boolean floorMill) {
        var cells = new LinkedHashMap<BlockPos, ConstructionPlan.Cell>();
        for (var cell : ConstructionPlan.preset("MILL_HOUSE", false, false, floorMill).cells()) cells.put(cell.offset(), cell);
        // Facing south, local right is west. The crank and the two former rear openings change.
        var cog = AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y);
        if (!floorMill) {
            for (int z : List.of(2, 3)) put(cells, 1, 1, z, 'G', cog);
        }
        put(cells, 1, 2, 3, 'v', AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        put(cells, 1, 2, 4, 's', AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        put(cells, 1, 2, 5, 'w', AllBlocks.WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.FACING, Direction.SOUTH));

        // A two-cell trough below the paddles. Removing the wheel never opens a dam.
        var stone = Blocks.COBBLESTONE.defaultBlockState();
        for (int x : List.of(1, 2)) {
            put(cells, x, 0, 5, 'b', stone);
            for (int z : List.of(4, 6)) put(cells, x, 1, z, 'b', stone);
        }
        for (int x : List.of(0, 3)) put(cells, x, 1, 5, 'b', stone);
        put(cells, 1, 1, 5, 'U', Blocks.WATER.defaultBlockState());
        put(cells, 2, 1, 5, 'f', Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 1));
        for (int x = 0; x <= 2; x++) {
            if (x != 1) put(cells, x, 2, 5, 'A', Blocks.AIR.defaultBlockState());
            put(cells, x, 3, 5, 'A', Blocks.AIR.defaultBlockState());
        }
        return new ConstructionPlan("Water mill", WorkshopDrive.fit(List.copyOf(cells.values()), false));
    }

    private static void put(LinkedHashMap<BlockPos, ConstructionPlan.Cell> cells, int x, int y, int z, char symbol, BlockState state) {
        var pos = new BlockPos(-x, y, z);
        cells.put(pos, new ConstructionPlan.Cell(pos, symbol, state, Set.of()));
    }

    static boolean matches(Level level, BlockPos pos, char symbol, BlockState expected) {
        var state = VillageBlueprint.materialAt(level, pos, symbol == 'b');
        if (!state.getFluidState().isEmpty() && symbol != 'f') return false;
        return switch (symbol) {
            case 's', 'v' -> state.is(expected.getBlock())
                && state.getValue(BlockStateProperties.AXIS) == expected.getValue(BlockStateProperties.AXIS);
            case 'w' -> state.is(expected.getBlock()) && state.getValue(BlockStateProperties.FACING).getAxis()
                == expected.getValue(BlockStateProperties.FACING).getAxis();
            case 'f' -> state.equals(expected);
            case 'b' -> !state.hasBlockEntity() && !state.is(Blocks.SPONGE) && !state.is(Blocks.ICE)
                && !state.is(Blocks.FROSTED_ICE) && !(state.getBlock() instanceof FallingBlock)
                && !(state.getBlock() instanceof LiquidBlockContainer) && state.isCollisionShapeFullBlock(level, pos)
                && state.blocksMotion();
            default -> false;
        };
    }

    static String material(char symbol) {
        return switch (symbol) {
            case 'v' -> "Vertical gearbox facing the rear";
            case 's' -> "Shaft toward wheel";
            case 'w' -> "Water wheel facing mill";
            case 'b' -> "Full solid block";
            case 'f' -> "Leave open for flowing water";
            default -> throw new IllegalArgumentException("Unknown mill symbol " + symbol);
        };
    }

    private static String cost(ConstructionPlan.Cell cell, BlockState actual) {
        // A misaligned part needs a wrench, not another item.
        if ("Gvsw".indexOf(cell.symbol()) >= 0 && actual.is(cell.sample().getBlock())) return "";
        return switch (cell.symbol()) {
            case 'A', 'f' -> "";
            // The minimum bill is always a floor. The local guide explains optional Basin heat.
            case 'F', 'Z' -> "Floor block";
            case 'Q' -> "Depot or Basin";
            case 'P' -> "Post";
            case '|' -> "Full support post";
            case 'R' -> "Roof block";
            case 'G' -> "Cogwheel";
            case 's' -> "Shaft";
            case 'w' -> "Water Wheel";
            case 'M' -> "Millstone";
            case 'v' -> "Vertical gearbox";
            case 'U' -> "Water bucket";
            case 'b' -> "Solid block";
            default -> cell.sample().getBlock().getName().getString();
        };
    }

    static boolean ready(ServerLevel level, WorkshopLot lot) {
        if (level.dimensionType().ultraWarm()) return false;
        for (var cell : target(lot.floorMill()).oriented(lot.forward())) {
            var pos = lot.ground().offset(cell.offset());
            if (!level.hasChunkAt(pos) || !cell.fitsWorkshop(level, pos, true)) return false;
        }
        return true;
    }

    /** Protected additions are blockers. The one expected removal is the starter's crank. */
    public static boolean starterCrank(WorkshopLot lot, BlockPos pos, BlockState state) {
        return starterCrank(lot, pos, state, VillageBlueprint.MILL_HOUSE.name());
    }

    public static boolean starterCrank(WorkshopLot lot, BlockPos pos, BlockState state, String design) {
        var family = ConstructionPlan.works(design);
        if (lot == null || family == null || !family.workshop() || !AllBlocks.HAND_CRANK.has(state)) return false;
        if (lot.floorMill() && family == VillageBlueprint.MILL_HOUSE)
            return lot.drive(family).equals(pos) && state.getValue(BlockStateProperties.FACING) == Direction.UP;
        boolean down = family == VillageBlueprint.MILL_HOUSE || family == VillageBlueprint.MIX_HOUSE;
        return lot.drive(family).equals(pos) && state.getValue(BlockStateProperties.FACING)
            == (down ? Direction.DOWN : lot.forward().getClockWise());
    }

    static ListTag survey(ServerLevel level, WorkshopLot lot) {
        return survey(level, lot, WorkshopPlan.of(VillageBlueprint.MILL_HOUSE, 2, "water", lot.floorMill()));
    }

    static ListTag survey(ServerLevel level, WorkshopLot lot, WorkshopPlan upgrade) {
        return survey(level, lot, upgrade.plan(), upgrade, false);
    }

    static ListTag survey(ServerLevel level, WorkshopLot lot, ConstructionPlan plan, WorkshopPlan upgrade) {
        return survey(level, lot, plan, upgrade, false);
    }

    /** Remote plans have a gross bill. Do not touch a chunk to estimate installed credit. */
    static ListTag survey(ServerLevel level, WorkshopLot lot, ConstructionPlan plan, WorkshopPlan upgrade, boolean fullBill) {
        var swap = upgrade != null && upgrade.stage() == 2 ? upgrade.family() : null;
        boolean kiln = upgrade != null && upgrade.family() == VillageBlueprint.BLAST_HOUSE && upgrade.stage() == 4;
        var report = new ListTag();
        var oriented = plan.oriented(lot.forward());
        for (int i = 0; i < oriented.size(); i++) {
            var cell = oriented.get(i);
            var offset = plan.cells().get(i).offset();
            var pos = lot.ground().offset(cell.offset());
            var state = fullBill ? Blocks.AIR.defaultBlockState() : level.getBlockState(pos);
            var row = new CompoundTag();
            row.putInt("X", -offset.getX());
            row.putInt("Y", offset.getY());
            row.putInt("Z", offset.getZ());
            row.putString("State", (fullBill ? cell.clearance()
                : upgrade != null ? cell.fitsWorkshop(level, pos, upgrade.family() == VillageBlueprint.MILL_HOUSE)
                : cell.matches(level, pos)) ? "keep" : state.isAir() ? "add"
                : swap != null && starterCrank(lot, pos, state, swap.name()) ? "swap" : "blocked");
            String need = fullBill ? cell.label(false) : cell.guide(level, pos);
            var fit = upgrade == null ? null : upgrade.drives().at(lot, pos);
            if (!fullBill && upgrade != null && !row.getString("State").equals("keep")) {
                String issue = upgrade.drives().creditIssue(lot, pos);
                if (!issue.isEmpty()) {
                    row.putString("State", "blocked");
                    row.putString("Need", issue);
                    row.putString("Have", state.getBlock().getDescriptionId());
                    report.add(row);
                    continue;
                }
            }
            if (fit != null && !fullBill) {
                need = fit.guide(lot);
                if (fit.swap(level, lot)) {
                    row.putString("State", "swap");
                    need += " Recover the old " + state.getBlock().getName().getString() + ".";
                } else if (state.is(fit.preset().block()) && !fit.correct(level, lot)) {
                    row.putString("State", fit.settingOnly() && fit.authorized(level, lot) ? "tune" : "blocked");
                    need += " Set the existing mill. No new part.";
                }
            }
            // The survey identifies the obstruction, not what the conduit carries.
            if (kiln && cell.sample().is(Blocks.BARREL) && offset.equals(new BlockPos(-1, 1, 6))
                    && state.is(SolarThermalContent.CONDUIT.get()))
                need += "\nStraight wash feed? Switch To block off at depth 5. Let the front finish. Keep both ends in place."
                    + " Reuse this section with 2 extra conduits at right 0, depths 7 to 5.";
            row.putString("Need", need);
            if (!fullBill) row.putString("Have", state.getBlock().getDescriptionId());
            if (cell.drive() != null && ("keep".equals(row.getString("State")) || cell.drive().replacement(cell, state))) {
                // A fitted drive or a gearbox in need of rotation costs no replacement parts.
                report.add(row);
                continue;
            }
            if (cell.symbol() == 0) {
                // A sideways shared drive still blocks the trial, but the builder already owns the part.
                if (!cell.sample().isAir() && !state.is(cell.sample().getBlock())
                        && !cell.alternatives().contains(state.getBlock())) {
                    row.putString("Item", cell.sample().getBlock().getName().getString());
                    row.putString("ItemKey", cell.sample().getBlock().getDescriptionId());
                    if (!cell.alternatives().isEmpty()) {
                        var options = new ListTag();
                        for (var block : cell.alternatives())
                            options.add(net.minecraft.nbt.StringTag.valueOf(block.getDescriptionId()));
                        row.put("Alternatives", options);
                        if (!(cell.sample().getBlock() instanceof CompactWaterMillBlock)
                                && !cell.sample().is(Blocks.BARREL) && !cell.sample().is(Blocks.CHEST)) {
                            // Grilles list iron bars first, roof slopes list a local solid block last.
                            var local = cell.sample().is(Blocks.WAXED_COPPER_GRATE)
                                ? cell.alternatives().getFirst() : cell.alternatives().getLast();
                            row.putString("LocalKey", local.getDescriptionId());
                        }
                    }
                }
            } else if (cell.symbol() != 'Z' || !"keep".equals(row.getString("State"))) {
                row.putString("Item", cost(cell, state));
            }
            report.add(row);
        }
        return report;
    }
}
