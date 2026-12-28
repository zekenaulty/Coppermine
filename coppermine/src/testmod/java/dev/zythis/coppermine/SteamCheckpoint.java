package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;

import static com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.SEETHING;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/**
 * One isolated prepaid lot in the #681 test line. Only the drive saves balances.
 * The source records an exact receipt to detect mismatched saves.
 * No refill, packing, shared heat bus or recovery from ambiguous settlement.
 */
final class SteamCheckpoint {
    static final String KEY = "QAQuarryLot";
    private static final String SERIAL = "QAQuarryReceipt";
    private static final int LOT = 400;
    private static final int[] PARTS = {17, 15, 14, 2, 1}; // distances west from the drive

    private final SteamTrialDrive.Drive drive;
    private final UUID lot;
    private final BlockPos at;
    private final int savedStock;
    private InsulatedThermalCellEntity cell;
    private SteamReserve reserve;
    private SteamQuarryTransfer path;
    private int witnessed = -1;

    private SteamCheckpoint(SteamTrialDrive.Drive drive, UUID lot, int savedStock) {
        this.drive = drive;
        this.lot = lot;
        this.at = drive.getBlockPos();
        this.savedStock = savedStock;
    }

    static SteamCheckpoint purchase(SteamTrialDrive.Drive drive, InsulatedThermalCellEntity cell) {
        var level = (ServerLevel) drive.getLevel();
        var trial = new SteamCheckpoint(drive, UUID.randomUUID(), LOT);
        if (cell.getLevel() != level || !cell.getBlockPos().equals(trial.at.west(17))
                || cell.getPersistentData().contains(KEY) || cell.getPersistentData().contains(SERIAL)
                || cell.storedJoules() != LOT * SteamReserve.JOULES_PER_MB)
            throw new IllegalStateException("Expected the isolated 12 kJ cell");
        for (int distance : PARTS) {
            var pos = trial.at.west(distance);
            if (!level.hasChunkAt(pos) || (distance != 17 && !level.isEmptyBlock(pos)))
                throw new IllegalStateException("Expected an accessible empty test line");
        }
        trial.cell = cell;
        trial.reserve = new SteamReserve(cell);
        if (trial.reserve.fill(new FluidStack(Fluids.WATER, LOT), EXECUTE) != LOT
                || trial.reserve.charge(SEETHING, EXECUTE) != LOT || cell.storedJoules() != 0 || trial.reserve.water() != 0)
            throw new IllegalStateException("Unsettled water or heat");
        trial.path = SteamQuarryTransfer.connect(level, trial.at.west(15), trial.reserve, drive);
        trial.path.limit(0);
        for (int distance : PARTS) {
            var pos = trial.at.west(distance);
            level.getBlockEntity(pos).getPersistentData().putUUID(KEY, trial.lot);
            level.blockEntityChanged(pos);
        }
        return trial;
    }

    int stock() { return reserve == null ? savedStock : reserve.steam(); }
    SteamQuarryTransfer path() { return path; }
    boolean receiving() { return path != null && path.receiving(); }
    boolean live() { return path != null && path.live(); }

    private int receipt() {
        // Three bounded counters in base 401, under 65 million. Inlet follows by conservation.
        return ((LOT - stock()) * (LOT + 1) + drive.spent()) * (LOT + 1) + drive.vented();
    }

    void record() {
        if (cell == null || !(drive.getLevel() instanceof ServerLevel level) || !matches(level, witnessed)
                || stock() + drive.remaining() + drive.spent() != LOT) throw new IllegalStateException("Split payment");
        witnessed = receipt();
        cell.getPersistentData().putInt(SERIAL, witnessed);
        cell.getLevel().blockEntityChanged(cell.getBlockPos());
        drive.getLevel().blockEntityChanged(at);
    }

    private boolean matches(ServerLevel level, int expected) {
        if (drive.isRemoved() || drive.checkpoint() != this || !level.hasChunkAt(at)
                || level.getBlockEntity(at) != drive) return false;
        for (int distance : PARTS) {
            var pos = at.west(distance);
            if (!level.hasChunkAt(pos)) return false;
            var part = level.getBlockEntity(pos);
            if (part == null || part.isRemoved() || !part.getPersistentData().hasUUID(KEY)
                    || !lot.equals(part.getPersistentData().getUUID(KEY))) return false;
        }
        var source = level.getBlockEntity(at.west(17));
        return source instanceof InsulatedThermalCellEntity heat && heat.storedJoules() == 0
                && (cell == null || source == cell)
                && (expected < 0 ? !source.getPersistentData().contains(SERIAL)
                        : source.getPersistentData().contains(SERIAL, Tag.TAG_INT)
                        && source.getPersistentData().getInt(SERIAL) == expected);
    }

    boolean owns(SteamQuarryTransfer candidate) {
        return candidate == path && drive.getLevel() instanceof ServerLevel level && matches(level, receipt());
    }

    boolean replaces(SteamCheckpoint other) {
        return other != null && other.drive.isRemoved() && other.at.equals(at) && other.lot.equals(lot);
    }

    boolean reconnect() {
        if (path != null || !(drive.getLevel() instanceof ServerLevel level) || !matches(level, receipt())
                || !level.getBlockState(at.west(15)).is(Blocks.ENCHANTING_TABLE)
                || !level.getBlockState(at.west(1)).is(Blocks.ENCHANTING_TABLE)
                || !(level.getBlockEntity(at.west(14)) instanceof CopperlineConduitEntity near)
                || !(level.getBlockEntity(at.west(2)) instanceof CopperlineConduitEntity)
                || !at.west(2).equals(RemotePair.peer(near))) return false;
        var payer = (InsulatedThermalCellEntity) level.getBlockEntity(at.west(17));
        var resumed = SteamReserve.resume(payer, savedStock);
        path = SteamQuarryTransfer.reattach(level, at.west(15), resumed, drive);
        if (path == null) return false;
        cell = payer;
        witnessed = receipt();
        reserve = resumed;
        return live();
    }

    boolean release() {
        if (!drive.stopped() || !live() || stock() != 0 || drive.remaining() != 0 || drive.exhaust() != 0) return false;
        path.disconnect();
        var level = drive.getLevel();
        cell.getPersistentData().remove(SERIAL);
        for (int distance : PARTS) {
            var pos = at.west(distance);
            level.getBlockEntity(pos).getPersistentData().remove(KEY);
            level.blockEntityChanged(pos);
        }
        return level.removeBlock(at, false);
    }

    CompoundTag save(long lastTick) {
        var tag = new CompoundTag();
        tag.putUUID("Lot", lot);
        tag.putLong("Drive", at.asLong());
        tag.putInt("Reserve", stock());
        tag.putInt("Inlet", drive.remaining());
        tag.putInt("Spent", drive.spent());
        tag.putInt("Exhaust", drive.exhaust());
        tag.putLong("LastTick", lastTick);
        return tag;
    }

    static SteamCheckpoint restore(SteamTrialDrive.Drive drive, CompoundTag tag) {
        int stock = tag.getInt("Reserve"), inlet = tag.getInt("Inlet");
        int spent = tag.getInt("Spent"), exhaust = tag.getInt("Exhaust");
        if (!tag.hasUUID("Lot") || !tag.contains("Drive", Tag.TAG_LONG) || !tag.contains("LastTick", Tag.TAG_LONG)
                || !tag.contains("Reserve", Tag.TAG_INT) || !tag.contains("Inlet", Tag.TAG_INT)
                || !tag.contains("Spent", Tag.TAG_INT) || !tag.contains("Exhaust", Tag.TAG_INT)
                || tag.getLong("Drive") != drive.getBlockPos().asLong()
                || stock < 0 || inlet < 0 || spent < 0 || (long) stock + inlet + spent != LOT
                || spent % 20 != 0 || exhaust < 0 || exhaust > Math.min(spent, 20))
            throw new IllegalArgumentException("Invalid test lot");
        return new SteamCheckpoint(drive, tag.getUUID("Lot"), stock);
    }
}
