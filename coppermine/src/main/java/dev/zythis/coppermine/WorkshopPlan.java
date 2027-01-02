package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** One cumulative retrofit. Its only coordinate system is the registered starter's lot. */
record WorkshopPlan(VillageBlueprint family, int stage, String branch, ConstructionPlan plan, List<Proof> proofs, boolean floorMill,
                    WorkshopRoutes.Source routes, WorkshopDriveChoices drives) {
    WorkshopPlan(VillageBlueprint family, int stage, String branch, ConstructionPlan plan, List<Proof> proofs,
                 boolean floorMill, WorkshopRoutes.Source routes) {
        this(family, stage, branch, plan, proofs, floorMill, routes, WorkshopDriveChoices.NONE);
    }

    private record Key(VillageBlueprint family, int stage, String branch, boolean floorMill) {}
    private record Orientation(Key plan, Direction forward) {}
    private static final Map<Orientation, List<ConstructionPlan.Cell>> ORIENTED = new ConcurrentHashMap<>();
    private static final Map<Key, WorkshopPlan> PLANS = new ConcurrentHashMap<>();

    record Proof(int right, int y, int depth, String activity) {
        BlockPos at(WorkshopLot lot) { return lot.local(right, y, depth); }
    }

    static String specialty(VillageBlueprint family) {
        return switch (family) {
            case MILL_HOUSE -> "ore";
            case PRESS_HOUSE -> "forge";
            case MIX_HOUSE -> "brass";
            case SAWMILL -> "timber";
            case WASH_HOUSE -> "assay";
            case BLAST_HOUSE -> "smeltery";
            default -> throw new IllegalArgumentException("Not a workshop");
        };
    }

    static boolean valid(VillageBlueprint family, int stage, String branch) {
        return family != null && family.workshop() && switch (stage) {
            case 1 -> branch.equals("manual");
            case 2 -> branch.equals("water");
            case 3 -> branch.equals("automatic");
            case 4, 5 -> branch.equals(specialty(family)) || family == VillageBlueprint.MILL_HOUSE && branch.equals("crusher");
            default -> false;
        };
    }

    static WorkshopPlan of(VillageBlueprint family, int stage, String branch) {
        return of(family, stage, branch, false);
    }

    static WorkshopPlan of(VillageBlueprint family, int stage, String branch, boolean floorMill) {
        if (floorMill && family != VillageBlueprint.MILL_HOUSE) throw new IllegalArgumentException("Only mills have a floor variant");
        if (stage < 2 || !valid(family, stage, branch)) throw new IllegalArgumentException("Unknown workshop upgrade");
        return PLANS.computeIfAbsent(new Key(family, stage, branch, floorMill), WorkshopPlan::build);
    }

    static WorkshopPlan read(CompoundTag ticket) {
        // Existing #799 guides lack Target and Branch. Their persisted attempt and water trial stay valid.
        if (!ticket.contains("Target")) return of(VillageBlueprint.MILL_HOUSE, 2, "water");
        var family = WorkshopLot.family(ticket);
        if (ticket.contains("LayoutVersion") && !WorkshopLot.knownLayout(family, ticket)) return null;
        int stage = ticket.getInt("Target");
        String branch = ticket.getString("Branch");
        if (stage < 2 || !valid(family, stage, branch)) return null;
        var base = of(family, stage, branch, WorkshopLot.floorMill(ticket));
        var selection = WorkshopDriveChoices.read(base, ticket, false);
        return selection == null ? null : selection.apply(base);
    }

    boolean originalMill() { return family == VillageBlueprint.MILL_HOUSE && stage == 2; }

    List<ConstructionPlan.Cell> oriented(WorkshopLot lot) {
        // Selected hubs belong only to this ticket. Never store them in the shared tier cache.
        if (!drives.fits().isEmpty()) return plan.oriented(lot.forward());
        var key = new Orientation(new Key(family, stage, branch, floorMill), lot.forward());
        return ORIENTED.computeIfAbsent(key, k -> plan.oriented(k.forward));
    }

    boolean ready(ServerLevel level, WorkshopLot lot) {
        return issue(level, lot).isEmpty();
    }

    String issue(ServerLevel level, WorkshopLot lot) {
        if (floorMill != lot.floorMill() || level.dimensionType().ultraWarm()) return "Check the layout and dimension.";
        var driveIssue = drives.issue(level, lot);
        if (!driveIssue.isEmpty()) return driveIssue;
        for (var cell : oriented(lot)) {
            var pos = lot.ground().offset(cell.offset());
            if (!level.hasChunkAt(pos)) return "Load the site at " + pos.toShortString() + ".";
            if (!cell.fitsWorkshop(level, pos, family == VillageBlueprint.MILL_HOUSE)) {
                String need = cell.guide(level, pos);
                return pos.toShortString() + " · " + need;
            }
        }
        return "";
    }

    static BlockPos anchor(WorkshopLot lot, VillageBlueprint family) {
        return switch (family) {
            case MILL_HOUSE -> lot.local(1, lot.floorMill() ? 1 : 2, 2);
            case PRESS_HOUSE, MIX_HOUSE -> lot.local(1, 3, 2);
            case SAWMILL -> lot.local(1, 1, 2);
            case WASH_HOUSE, BLAST_HOUSE -> lot.local(3, 1, 2);
            default -> throw new IllegalArgumentException("Not a workshop");
        };
    }

    static String name(VillageBlueprint family, int stage, String branch) {
        if (stage == 2) return family == VillageBlueprint.MILL_HOUSE ? "Water mill" : "Water " + family.title.toLowerCase(java.util.Locale.ROOT);
        if (stage == 3) return "Auto " + family.title.toLowerCase(java.util.Locale.ROOT);
        boolean top = stage == 5;
        return switch (family) {
            case MILL_HOUSE -> branch.equals("crusher") ? top ? "Roll foundry" : "Crushing plant"
                : top ? "Ore foundry" : "Ore mill";
            case PRESS_HOUSE -> top ? "Clockworks" : "Press shop";
            case MIX_HOUSE -> top ? "Whisk works" : "Mixing shop";
            case SAWMILL -> top ? "Forestry hall" : "Timber yard";
            case WASH_HOUSE -> top ? "Assay works" : "Wash tower";
            case BLAST_HOUSE -> top ? "Smeltery" : "Kiln house";
            default -> throw new IllegalArgumentException("Not a workshop");
        };
    }

    private static WorkshopPlan build(Key key) {
        var family = key.family;
        var b = new Builder();
        boolean mill = family == VillageBlueprint.MILL_HOUSE;
        var start = mill ? WaterMillPlan.target(key.floorMill) : ConstructionPlan.preset(family.name(), false, false);
        for (var c : start.cells()) b.cells.put(c.offset(), c);
        switch (family) {
            case MILL_HOUSE -> b.proof(1, key.floorMill ? 1 : 2, 2, "grinding");
            case WASH_HOUSE, BLAST_HOUSE -> WorkshopFanDrive.add(b, family);
            default -> WorkshopDrives.add(b, family);
        }
        if (family == VillageBlueprint.PRESS_HOUSE) {
            PressingHouseLayout.add(b, key.stage);
        } else if (family == VillageBlueprint.MIX_HOUSE) {
            MixingHouseLayout.add(b, key.stage);
        } else if (family == VillageBlueprint.SAWMILL) {
            SawmillLayout.add(b, key.stage);
        } else if (family == VillageBlueprint.WASH_HOUSE) {
            WashHouseLayout.add(b, key.stage);
        } else if (key.stage >= 3) {
            WorkshopBays.ports(b, family, key.floorMill);
            WorkshopArchitecture.front(b, family);
        }
        if (key.stage >= 4) {
            // Keep the original line, but commission the new machines in the annex.
            b.proofs.clear();
            boolean top = key.stage == 5;
            if (mill) WorkshopMillTower.add(b, key.branch.equals("crusher"), top);
            else if (family == VillageBlueprint.WASH_HOUSE) WashTower.add(b, top);
            else WorkshopBays.specialist(b, family, top);
            WorkshopArchitecture.annex(b, family, top, key.branch);
            if (family == VillageBlueprint.WASH_HOUSE) WashTower.access(b);
        }
        var plan = new ConstructionPlan(name(family, key.stage, key.branch), WorkshopDrive.fit(List.copyOf(b.cells.values()), false));
        return new WorkshopPlan(family, key.stage, key.branch, plan, List.copyOf(b.proofs), key.floorMill, b.routes);
    }

    static final class Builder {
        WorkshopRoutes.Source routes;
        private final Map<BlockPos, ConstructionPlan.Cell> cells = new LinkedHashMap<>();
        private final List<Proof> proofs = new ArrayList<>();
        private BlockPos offset(int r, int y, int d) {
            if (r < -2 || r > 6 || y < 0 || y > 15 || d < 0 || d > 8)
                throw new IllegalArgumentException("Outside workshop " + r + "/" + y + "/" + d);
            return new BlockPos(-r, y, d);
        }

        void symbol(int r, int y, int d, char symbol, BlockState state) {
            var at = offset(r, y, d);
            cells.put(at, new ConstructionPlan.Cell(at, symbol, state, Set.of()));
        }

        void floor(int r, int d, char symbol, BlockState state) {
            var at = offset(r, 0, d);
            cells.put(at, new ConstructionPlan.Cell(at, symbol, state, Set.of(), "", List.of(), null, true));
        }

        void part(int r, int y, int d, BlockState state, String label, String... properties) {
            if (state.is(WaterMillContent.ADVANCED_COMPACT.get())) {
                // The line owns an axle, not its motor. A shared shaft must still carry real power.
                var options = new ArrayList<net.minecraft.world.level.block.Block>();
                options.add(AllBlocks.SHAFT.get());
                options.add(AllBlocks.GEARBOX.get());
                options.add(ShiftTransmissionContent.GEARBOX.get());
                options.add(ShiftTransmissionContent.INVERTED_GEARBOX.get());
                options.add(ShiftTransmissionContent.OMNI.get());
                options.add(ShiftTransmissionContent.OMNI_SHIFT.get());
                for (var mill : WaterMillContent.MILLS) if (!state.is(mill.get())) options.add(mill.get());
                put(r, y, d, state, label + " or shared axle", options, false, properties);
            } else put(r, y, d, state, label, WorkshopStorage.options(state), false, properties);
        }

        void trim(int r, int y, int d, BlockState state, String label, List<Block> alternatives,
                  String... properties) {
            // Lamps must emit light. A facade supplies only shape and appearance.
            put(r, y, d, state, label, alternatives, !state.is(Blocks.SHROOMLIGHT), properties);
        }

        private void put(int r, int y, int d, BlockState state, String label, List<Block> alternatives,
                         boolean architectural, String... properties) {
            var at = offset(r, y, d);
            cells.put(at, new ConstructionPlan.Cell(at, (char) 0, state, Set.of(properties), label,
                List.copyOf(alternatives), null, architectural));
        }

        void proof(int r, int y, int d, String activity) { proofs.add(new Proof(r, y, d, activity)); }

        void wheel(int r, int y, int d, Direction facing, Direction flow) {
            if (y != 2 || flow.getAxis() == facing.getAxis()) throw new IllegalArgumentException("Invalid millrace");
            int sr = -flow.getStepX(), sd = flow.getStepZ(), ar = -facing.getStepX(), ad = facing.getStepZ();
            var stone = Blocks.COBBLESTONE.defaultBlockState();
            for (int i = 0; i <= 1; i++) {
                int x = r + i * sr, z = d + i * sd;
                symbol(x, 0, z, 'b', stone);
                symbol(x + ar, 1, z + ad, 'b', stone);
                symbol(x - ar, 1, z - ad, 'b', stone);
            }
            symbol(r - sr, 1, d - sd, 'b', stone);
            symbol(r + 2 * sr, 1, d + 2 * sd, 'b', stone);
            symbol(r, 1, d, 'U', Blocks.WATER.defaultBlockState());
            symbol(r + sr, 1, d + sd, 'f', Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 1));
            for (int i = -1; i <= 1; i++) {
                if (i != 0) symbol(r + i * sr, 2, d + i * sd, 'A', Blocks.AIR.defaultBlockState());
                symbol(r + i * sr, 3, d + i * sd, 'A', Blocks.AIR.defaultBlockState());
            }
            symbol(r, y, d, 'w', AllBlocks.WATER_WHEEL.getDefaultState().setValue(BlockStateProperties.FACING, facing));
        }
    }
}
