package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Grow the ore plant beside the working flour mill. Both tiers share the same high staging barrel. */
final class WorkshopMillTower {
    private WorkshopMillTower() {}

    private static final int LINE = 5, DEPTH = 5;

    static void add(WorkshopPlan.Builder b, boolean crushing, boolean advanced) {
        // Use the advanced plant's working core for BOTH tiers. Translating the basic plant later
        // would otherwise move a working column, its drives, and a potentially full barrel up four blocks.
        var plant = VillageSchematics.get(crushing ? "wash_crusher" : "wash_mill");
        for (var cell : plant.cells()) {
            var p = cell.offset();
            if (!machinery(p) || !advanced && p.getY() < 6) continue;
            // The lot's right axis points west in the canonical south-facing projection.
            // One block up keeps the final barrel above the existing ground.
            var state = cell.state();
            String[] properties = state.is(Blocks.BARREL) || state.getBlock() instanceof IntegratedKilnBlock
                ? new String[0] : cell.properties().keySet().toArray(String[]::new);
            b.part(LINE + 4 - p.getX(), p.getY() + 1, DEPTH, state, label(p, crushing), properties);
        }
        for (var proof : plant.proof()) {
            int y = proof.offset().getY();
            if (advanced || y >= 6) b.proof(LINE, y + 1, DEPTH, proof.stage());
        }
        serviceGallery(b);
    }

    // Exclude the generated house's own floor, trim, residents and furnishings.
    private static boolean machinery(BlockPos p) {
        int y = p.getY();
        return p.getZ() == 4 && switch (p.getX()) {
            case 3 -> y == 2 || y == 3;
            case 4 -> y >= 0 && y <= 12;
            case 5 -> y == 4 || y == 8 || y == 10 || y == 12;
            default -> false;
        };
    }

    private static String label(BlockPos p, boolean crushing) {
        if (p.getX() == 5) return "Advanced compact water mill across tower";
        if (p.getX() == 3) return p.getY() == 2 ? "Hopper into kiln side" : "Charcoal barrel";
        return switch (p.getY()) {
            case 12 -> "Cobble Crucible facing rear";
            case 10 -> crushing ? "Milling Column, stop at gravel" : "Milling Column, three passes";
            case 8 -> crushing ? "Paired Roll Crusher facing rear" : "Ore barrel";
            case 6 -> "Fines barrel";
            case 5 -> "Precision Chute, fines only";
            case 4 -> "Hydraulic Washing Chamber facing rear";
            case 2 -> "Integrated Kiln";
            case 0 -> "Nugget barrel";
            default -> "Hopper facing down";
        };
    }

    private static void serviceGallery(WorkshopPlan.Builder b) {
        var ladder = Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH);
        for (int y = 1; y <= 13; y++) {
            b.part(4, y, 7, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(), "Ladder post", "axis");
            b.part(4, y, 6, ladder, "Ladder toward door", "facing");
        }
        for (int r = 5; r <= 6; r++) {
            for (int y = 1; y <= 14; y++) {
                if (y % 4 == 0) b.part(r, y, 6, Blocks.POLISHED_ANDESITE.defaultBlockState(), "Service landing");
                else b.symbol(r, y, 6, 'A', Blocks.AIR.defaultBlockState());
            }
        }
        b.symbol(4, 14, 6, 'A', Blocks.AIR.defaultBlockState());
    }

    /** Settings are live machine state. The plan cannot place a prefilled tank or issue a free filter. */
    static String check(ServerLevel level, WorkshopLot lot, boolean crushing, boolean advanced) {
        for (int y : new int[] {13, 11, 9, 5}) {
            if (y == 9 && !crushing || y == 5 && !advanced) continue;
            var pos = lot.local(LINE, y, DEPTH);
            var shaft = lot.local(LINE - 1, y, DEPTH);
            if (!level.hasChunkAt(pos) || !level.hasChunkAt(shaft)
                    || !(level.getBlockEntity(pos) instanceof KineticBlockEntity machine)
                    || !shaft.equals(machine.source) || !HydraulicCommission.compactPower(machine))
                return "Check tower drive at Y " + pos.getY() + ". Try 64 RPM.";
        }
        if (!(level.getBlockEntity(lot.local(LINE, 13, DEPTH)) instanceof CobbleCrucibleEntity quarry)
                || quarry.targetProduct() != Items.COBBLESTONE || quarry.isPaused())
            return "Run the crucible on cobblestone.";
        if (!(level.getBlockEntity(lot.local(LINE, 11, DEPTH)) instanceof MillingColumnEntity mill))
            return "Check the Milling Column.";
        if (crushing && mill.productionOrder() != MillingColumnEntity.GRAVEL)
            return "Set the Milling Column to stop at gravel.";
        if (!crushing && (mill.productionOrder() != 3 || !mill.bottomSample().isEmpty()
                && !mill.bottomSample().is(BuiltInRegistries.ITEM.get(Copperline.id("iron_fines")))))
            return "Set three passes and let iron fines out below.";
        if (advanced) {
            var kilnPos = lot.local(LINE, 3, DEPTH);
            if (!level.hasChunkAt(kilnPos) || !(level.getBlockEntity(kilnPos) instanceof IntegratedKilnEntity kiln)
                    || kiln.sideMode(Direction.UP) != MachineItemSides.Mode.INTAKE
                    || kiln.sideMode(Direction.DOWN) != MachineItemSides.Mode.OUTPUT
                    || kiln.sideMode(lot.forward().getClockWise()) != MachineItemSides.Mode.FUEL)
                return "Set kiln intake above, fuel at right, output below.";
            if (!(level.getBlockEntity(lot.local(LINE, 5, DEPTH)) instanceof HydraulicWashingChamberEntity washer)
                    || !washer.mediumReady()) return "Fill the washer with one water bucket.";
            if (!(level.getBlockEntity(lot.local(LINE, 6, DEPTH)) instanceof PrecisionExtractorEntity chute)
                    || !filtered(chute, crushing))
                return crushing ? "Filter only iron, copper and zinc fines." : "Filter only iron fines in the chute.";
        }
        return "";
    }

    private static boolean filtered(PrecisionExtractorEntity chute, boolean crushing) {
        var actual = new HashSet<ResourceLocation>();
        for (var ghost : chute.policy.ghosts)
            if (!ghost.isEmpty()) actual.add(BuiltInRegistries.ITEM.getKey(ghost.getItem()));
        return actual.equals(crushing
            ? Set.of(Copperline.id("iron_fines"), Copperline.id("copper_fines"), Copperline.id("zinc_fines"))
            : Set.of(Copperline.id("iron_fines")));
    }
}
