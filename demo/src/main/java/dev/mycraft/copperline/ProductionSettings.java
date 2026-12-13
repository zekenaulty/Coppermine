package dev.mycraft.copperline;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

public record ProductionSettings(ProductionPolicy policy, int quantity) {
    public static final ProductionSettings CONTINUOUS = new ProductionSettings(ProductionPolicy.CONTINUOUS, 64);
    public static final ProductionSettings ALWAYS_WORK = new ProductionSettings(ProductionPolicy.CONTINUOUS, 1);
    public static final ProductionSettings NEW_ORDER = new ProductionSettings(ProductionPolicy.CRAFT_COUNT, 1);

    public ProductionSettings {
        if (policy == null || quantity < 1) throw new IllegalArgumentException("Invalid production settings");
    }

    public static long physical(GolemWorkstation ws, Level level, ItemStack target) {
        if (ws == null || target.isEmpty()) return 0;
        var table = ProjectTableEntity.at(level,ws.workstationPos());
        return table == null ? 0 : table.physicalSupplyType(target.getItem());
    }

    /** Paid outputs belong to their workers. A lease retains a snapshot while that worker is unloaded. */
    public static long pending(GolemWorkstation ws, Level level, ItemStack target) {
        if (ws == null || target.isEmpty()) return 0;
        long count = 0;
        var itemId = BuiltInRegistries.ITEM.getKey(target.getItem());
        for (var lease : ws.activeWorkerLeases()) {
            if (level.isLoaded(lease.workerPos()) && level.getBlockEntity(lease.workerPos()) instanceof AbstractMechanicalGolemEntity worker
                    && lease.workerId().equals(worker.workerId())) count += worker.pendingUnits(target);
            else count += lease.pending().getOrDefault(itemId,0L);
        }
        return count;
    }

    public long deficit(GolemWorkstation ws, Level level, ItemStack target) {
        return switch (policy) {
            case CONTINUOUS, UNTIL_DEPLETED -> Long.MAX_VALUE;
            case CRAFT_COUNT -> quantity;
            case KEEP_STOCK -> Math.max(0,quantity - physical(ws,level,target) - pending(ws,level,target));
        };
    }

    void write(CompoundTag tag) {
        tag.putInt("StockQuantity",quantity);
        tag.putBoolean("KeepStock",policy == ProductionPolicy.KEEP_STOCK);
        tag.putString("ProductionPolicy",policy.name());
    }

    static ProductionSettings read(CompoundTag tag) {
        if (!tag.contains("StockQuantity")) return CONTINUOUS;
        if (tag.contains("ProductionPolicy")) {
            try { return new ProductionSettings(ProductionPolicy.valueOf(tag.getString("ProductionPolicy")), Math.max(1,tag.getInt("StockQuantity"))); }
            catch (IllegalArgumentException ignored) { }
        }
        return new ProductionSettings(tag.getBoolean("KeepStock") ? ProductionPolicy.KEEP_STOCK : ProductionPolicy.CONTINUOUS,
                Math.max(1,tag.getInt("StockQuantity")));
    }
}
