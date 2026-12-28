package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.function.IntUnaryOperator;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

/**
 * #681 experiment. One test owns one isolated, precharged thermal cell. Never attach
 * this independent withdrawal to a live heat bus. No public steam fluid or world port.
 */
final class SteamReserve {
    static final int CAPACITY = 8_000;
    static final int JOULES_PER_MB = 30;
    private final InsulatedThermalCellEntity cell;
    private long nextCharge;
    private int water;
    private int steam;
    private boolean busy;

    SteamReserve(InsulatedThermalCellEntity cell) {
        this.cell = cell;
    }

    // Only the opt-in one-batch fixture calls this after matching its paid checkpoint.
    static SteamReserve resume(InsulatedThermalCellEntity cell, int unspent) {
        var reserve = new SteamReserve(cell);
        reserve.steam = unspent;
        return reserve;
    }

    int water() { return water; }
    int steam() { return steam; }

    int fill(FluidStack input, FluidAction action) {
        if (busy || input.isEmpty() || !input.is(Fluids.WATER) || !input.isComponentsPatchEmpty()) return 0;
        int amount = Math.min(CAPACITY - water, input.getAmount());
        if (action.execute()) water += amount;
        return amount;
    }

    private boolean isolated(ServerLevel level) {
        var pos = cell.getBlockPos();
        if (cell.isRemoved() || !level.hasChunkAt(pos) || level.getBlockEntity(pos) != cell) return false;
        for (var face : Direction.values()) {
            var neighbor = pos.relative(face);
            if (!level.hasChunkAt(neighbor) || level.getBlockState(neighbor).getBlock() instanceof ConduitConnectable)
                return false;
        }
        return !cell.isHoldingReserve();
    }

    // Fixed-size test batches. A failed request cannot partially buy the named tier.
    int charge(HeatLevel tier, FluidAction action) {
        if (busy || !(cell.getLevel() instanceof ServerLevel level) || !isolated(level)
                || level.getGameTime() < nextCharge) return 0;
        int watts = switch (tier) {
            case SMOULDERING, KINDLED, SEETHING -> SolarThermalNetwork.wattsForLevel(tier);
            default -> 0;
        };
        if (watts == 0 || watts > cell.maxDischargeWatts()) return 0;
        int cost = Math.multiplyExact(watts, SolarThermalNetwork.STEP_TICKS);
        if (cost % (20 * JOULES_PER_MB) != 0) throw new IllegalStateException("Fractional test batch");
        int amount = cost / (20 * JOULES_PER_MB);
        int joules = amount * JOULES_PER_MB;
        if (cell.storedJoules() < joules || water < amount || CAPACITY - steam < amount) return 0;
        if (action.execute()) {
            busy = true;
            try {
                if (cell.extractJoules(joules) != joules) throw new IllegalStateException("Unsettled heat");
                nextCharge = level.getGameTime() + SolarThermalNetwork.STEP_TICKS;
                water -= amount;
                steam += amount;
            } finally {
                busy = false;
            }
        }
        return amount;
    }

    // The buyer synchronously returns only what its private tank actually accepted.
    int supply(int requested, IntUnaryOperator buyer) {
        if (busy || requested <= 0 || steam == 0) return 0;
        int offer = Math.min(requested, steam);
        busy = true;
        try {
            int used = buyer.applyAsInt(offer);
            if (used < 0 || used > offer) throw new IllegalArgumentException("Invalid test receipt");
            steam -= used;
            return used;
        } finally {
            busy = false;
        }
    }
}
