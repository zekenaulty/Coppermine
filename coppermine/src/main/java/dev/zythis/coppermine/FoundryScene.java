package dev.zythis.coppermine;

import net.minecraft.nbt.CompoundTag;

/**
 * Read-only view of one real charge. A service fault changes the status, never the paid stage.
 * No inventory components, permissions or player identity are needed by an observer.
 */
public record FoundryScene(Stage stage, FoundryEntity.Status status, int iron, int water, boolean mold,
                           int deliveries, float tipped, float dryTurn) {
    public enum Stage { LOOSE, EMPTY, MELTING, TIPPING, COOLING, READY, FAULT }
    static final FoundryScene LOOSE = new FoundryScene(Stage.LOOSE, FoundryEntity.Status.UNFORMED,
            0, 0, false, 0, 0, 0);

    static FoundryScene of(FoundryCharge job, FoundryEntity.Status status, float dry) {
        if (status == FoundryEntity.Status.UNFORMED) return LOOSE;
        Stage phase = switch (job.phase()) {
            case IDLE -> job.full() ? Stage.READY : Stage.EMPTY;
            case MELT -> Stage.MELTING;
            case TIP -> Stage.TIPPING;
            case QUENCH -> Stage.COOLING;
            case FAULT -> Stage.FAULT;
        };
        return new FoundryScene(phase, status, job.iron(), job.water(), job.fitted(), job.heat(),
                job.travel() / (2 * FoundryCharge.TURN), dry / FoundryCharge.TURN);
    }

    public boolean stopped() {
        return switch (status) {
            case COLD, DRIVE, SIGNAL, STRUCTURE, FAULT -> true;
            default -> false;
        };
    }

    public boolean pouring() {
        return stage == Stage.TIPPING && status == FoundryEntity.Status.TIP && tipped > 0;
    }

    public float melted() { return (float) deliveries / FoundryCharge.HEAT_STEPS; }
    public float reservoir() { return (float) water / FoundryCharge.WATER; }

    CompoundTag write() {
        var tag = new CompoundTag();
        tag.putString("Stage", stage.name());
        tag.putString("Status", status.name());
        tag.putInt("Iron", iron);
        tag.putInt("Water", water);
        tag.putBoolean("Mold", mold);
        tag.putInt("Heat", deliveries);
        tag.putFloat("Tipped", tipped);
        tag.putFloat("Test", dryTurn);
        return tag;
    }

    static FoundryScene read(CompoundTag tag) {
        if (tag.isEmpty()) return LOOSE;
        try {
            return new FoundryScene(Stage.valueOf(tag.getString("Stage")), FoundryEntity.Status.valueOf(tag.getString("Status")),
                    tag.getInt("Iron"), tag.getInt("Water"), tag.getBoolean("Mold"), tag.getInt("Heat"),
                    tag.getFloat("Tipped"), tag.getFloat("Test"));
        } catch (IllegalArgumentException unknownPhase) {
            return LOOSE;
        }
    }
}
