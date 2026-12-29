package dev.zythis.coppermine;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A single offer of the builder's next turn to a courier. There is no item claim here.
 * All drawer consumers see the usual stock right up to the courier's actual withdrawal.
 */
record NextBatch(UUID station, long order, long version, int floor, ConstructionJob path, BlockPos builder,
                 UUID worker, BlockPos dock, GolemMobility.Port port) {
    static final int SIZE = 4;

    static ItemStack bricks() { return new ItemStack(Items.STONE_BRICKS, SIZE); }

    static long plainCount(net.minecraft.world.level.block.entity.BaseContainerBlockEntity store) {
        var sample = bricks();
        if (store instanceof ProjectTableEntity table) return table.physicalSupply(sample);
        long count = 0;
        for (int slot = 0; slot < store.getContainerSize(); slot++) {
            var stack = store.getItem(slot);
            if (ItemStack.isSameItemSameComponents(stack, sample)) count += stack.getCount();
        }
        return count;
    }

    CompoundTag save() {
        var data = new CompoundTag();
        data.putUUID("Station", station);
        data.putLong("Order", order);
        data.putLong("Version", version);
        data.putInt("Floor", floor);
        data.put("Path", path.save());
        data.putLong("Builder", builder.asLong());
        data.putUUID("Worker", worker);
        data.putLong("Dock", dock.asLong());
        data.put("Port", GolemMobility.savePort(port));
        return data;
    }

    static NextBatch read(CompoundTag data) {
        var path = ConstructionJob.read(data.getCompound("Path"));
        var port = GolemMobility.readPort(data.getCompound("Port"));
        if (path == null || port.receiver() == null || !data.hasUUID("Station") || !data.hasUUID("Worker")
                || !data.contains("Dock") || !data.contains("Builder") || !data.contains("Floor")) return null;
        return new NextBatch(data.getUUID("Station"), data.getLong("Order"), data.getLong("Version"),
                data.getInt("Floor"), path, BlockPos.of(data.getLong("Builder")), data.getUUID("Worker"),
                BlockPos.of(data.getLong("Dock")), port);
    }

    boolean assigned(ServerLevel level) {
        return level.isLoaded(builder) && level.getBlockEntity(builder) instanceof ArtisanGolemEntity artisan
                && path.equals(artisan.buildOrder());
    }

    boolean stillNeeded(ServerPlayer owner, ProjectTableEntity table) {
        var job = table.coordinator().standing(order);
        if (job == null || !job.station().equals(station) || job.version() != version
                || !table.hasModule(StationModule.COORDINATOR) || !assigned(owner.serverLevel())) return false;
        var plot = Blueprints.active(VillageCommissions.ledger(owner));
        if (!path.assignedTo(owner, table, plot) || !Blueprints.sameWorld(owner, plot)
                || !VillageCommissions.mayBuild(owner) || !Blueprints.access(owner, builder)) return false;
        var ground = Blueprints.ground(plot);
        int need = 0;
        for (var cell : Blueprints.cells(owner, plot)) {
            var at = ground.offset(cell.offset());
            if (!Blueprints.access(owner, at, true)) return false;
            if (cell.symbol() == 'F' && owner.serverLevel().isEmptyBlock(at)) need++;
        }
        return need == SIZE;
    }

    /** Rebuild the same comparison from the loaded world. A failed offer never blocks construction. */
    boolean pickup(ServerPlayer owner, ProjectTableEntity table) {
        if (!path.owner().equals(owner.getUUID()) || table.availableSupply(bricks()) < SIZE) return false;
        long before = table.revision();
        var check = new ExpeditionPreview(order);
        check.read(owner, table, table.coordinator().orders(table));
        if (!equals(check.offer()) || before != table.revision() || !owner.serverLevel().isLoaded(dock)
                || !(owner.serverLevel().getBlockEntity(dock) instanceof AbstractMechanicalGolemEntity courier)) return false;
        return courier.mobility.sendOnce(owner, table, this);
    }
}
