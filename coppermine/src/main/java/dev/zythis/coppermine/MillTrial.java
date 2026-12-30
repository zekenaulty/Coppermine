package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;

/** A full wheat batch on one inspected mill's own wheel. Create owns the timer, inventory and drive. */
public final class MillTrial {
    private static final String TRIAL = "CoppermineMillTrial";
    private static final String WHEEL = "CoppermineWheelId";

    private MillTrial() {}

    private static boolean installed(MillstoneBlockEntity mill, WorkshopLot lot) {
        return mill != null && lot != null && mill.getLevel() instanceof ServerLevel level && !mill.isRemoved()
            && mill.getBlockPos().equals(WorkshopPlan.anchor(lot, VillageBlueprint.MILL_HOUSE)) && level.hasChunkAt(mill.getBlockPos())
            && level.getBlockEntity(mill.getBlockPos()) == mill;
    }

    /** Start watching the original machine before removing its crank. Never reset a resumed attempt. */
    static void arm(MillstoneBlockEntity mill, WorkshopLot lot, UUID attempt) {
        if (!installed(mill, lot) || armed(mill, lot, attempt)) return;
        var tag = new CompoundTag();
        tag.putUUID("Attempt", attempt);
        tag.putString("Dimension", mill.getLevel().dimension().location().toString());
        tag.putLong("Ground", lot.ground().asLong());
        if (lot.floorMill()) tag.putInt("LayoutVersion", lot.version());
        tag.putString("Facing", lot.forward().getName());
        mill.getPersistentData().put(TRIAL, tag);
        mill.getLevel().blockEntityChanged(mill.getBlockPos());
    }

    static void disarm(MillstoneBlockEntity mill, UUID attempt) {
        var tag = trial(mill);
        if (tag == null || !attempt.equals(tag.getUUID("Attempt")) || !installed(mill, site(tag))) return;
        mill.getPersistentData().remove(TRIAL);
        mill.getLevel().blockEntityChanged(mill.getBlockPos());
    }

    static boolean armed(MillstoneBlockEntity mill, WorkshopLot lot, UUID attempt) {
        var tag = trial(mill);
        return tag != null && attempt.equals(tag.getUUID("Attempt")) && installed(mill, lot) && lot.equals(site(tag));
    }

    private static CompoundTag trial(MillstoneBlockEntity mill) {
        if (mill == null || !(mill.getLevel() instanceof ServerLevel level) || mill.isRemoved()) return null;
        var data = mill.getPersistentData();
        if (!data.contains(TRIAL)) return null;
        var tag = data.getCompound(TRIAL);
        return tag.hasUUID("Attempt") && tag.getString("Dimension").equals(level.dimension().location().toString())
            ? tag : null;
    }

    private static WorkshopLot site(CompoundTag tag) {
        var facing = Direction.byName(tag.getString("Facing"));
        if (facing == null || !facing.getAxis().isHorizontal() || !tag.contains("Ground")) return null;
        return WorkshopLot.of(VillageBlueprint.MILL_HOUSE, BlockPos.of(tag.getLong("Ground")), facing, WorkshopLot.floorMill(tag));
    }

    static boolean powered(MillstoneBlockEntity mill, WorkshopLot lot) {
        return drive(mill, lot) != null;
    }

    /** Follow only the installed cog train, vertical gearbox and shaft to the one working, loaded generator. */
    private static WaterWheelBlockEntity drive(MillstoneBlockEntity mill, WorkshopLot lot) {
        if (!installed(mill, lot) || !HydraulicCommission.running(mill) || !HydraulicCommission.sourcesVisible(mill))
            return null;
        var level = mill.getLevel();
        var net = mill.getOrCreateNetwork();
        if (net.sources.size() != 1 || !net.members.containsKey(mill)) return null;
        KineticBlockEntity part = mill;
        // The floor Millstone meshes directly with the rear cog. The raised layout
        // first takes rotation through the cog below its own shaft.
        var line = new BlockPos[] {lot.local(1, 1, 2), lot.local(1, 1, 3), lot.local(1, 2, 3),
            lot.local(1, 2, 4), lot.local(1, 2, 5)};
        for (int i = lot.floorMill() ? 1 : 0; i < line.length; i++) {
            var pos = line[i];
            if (!pos.equals(part.source) || !level.hasChunkAt(pos)
                || !(level.getBlockEntity(pos) instanceof KineticBlockEntity next) || next.isRemoved()
                || !HydraulicCommission.running(next) || !net.members.containsKey(next)) return null;
            part = next;
        }
        if (!(part instanceof WaterWheelBlockEntity wheel) || !AllBlocks.WATER_WHEEL.has(wheel.getBlockState())
            || wheel.hasSource() || !net.sources.containsKey(wheel) || net.getActualCapacityOf(wheel) <= 0
            || !HydraulicCommission.waterDriven(wheel)) return null;
        return wheel;
    }

    private static boolean sameWheel(CompoundTag tag, String key, WaterWheelBlockEntity wheel) {
        return wheel != null && tag.hasUUID(key) && wheel.getPersistentData().hasUUID(WHEEL)
            && tag.getUUID(key).equals(wheel.getPersistentData().getUUID(WHEEL));
    }

    static boolean proven(MillstoneBlockEntity mill, WorkshopLot lot, UUID attempt) {
        return armed(mill, lot, attempt) && sameWheel(trial(mill), "Proven", drive(mill, lot))
            && WaterMillPlan.ready((ServerLevel) mill.getLevel(), lot);
    }

    /** Called only when Create initializes or advances a timer. A stopped wheel pauses the batch. */
    public static void progress(MillstoneBlockEntity mill, boolean starting) {
        var tag = trial(mill);
        if (tag == null || !starting && !tag.hasUUID("Batch")) return;
        var lot = site(tag);
        var wheel = mill.inputInv.getStackInSlot(0).is(Items.WHEAT) ? drive(mill, lot) : null;
        var level = (ServerLevel) mill.getLevel();
        if (starting && wheel != null && !sameWheel(tag, "Proven", wheel) && WaterMillPlan.ready(level, lot)) {
            var data = wheel.getPersistentData();
            if (!data.hasUUID(WHEEL)) {
                data.putUUID(WHEEL, UUID.randomUUID());
                level.blockEntityChanged(wheel.getBlockPos());
            }
            tag.putUUID("Batch", data.getUUID(WHEEL));
            level.blockEntityChanged(mill.getBlockPos());
        } else if (tag.hasUUID("Batch") && (starting || !sameWheel(tag, "Batch", wheel))) {
            tag.remove("Batch");
            level.blockEntityChanged(mill.getBlockPos());
        }
    }

    static int flour(MillstoneBlockEntity mill) {
        int count = 0;
        for (int i = 0; i < mill.outputInv.getSlots(); i++) {
            var stack = mill.outputInv.getStackInSlot(i);
            if (stack.is(AllItems.WHEAT_FLOUR.get())) count += stack.getCount();
        }
        return count;
    }

    public static int beforeProcess(MillstoneBlockEntity mill) {
        var tag = trial(mill);
        return (tag != null && tag.hasUUID("Batch") || mill.getPersistentData().contains(WorkshopTrial.KEY))
            && mill.inputInv.getStackInSlot(0).is(Items.WHEAT)
            ? flour(mill) : -1;
    }

    /** Record inside process(), before a hopper can take the flour. A planted stack never counts. */
    public static void afterProcess(MillstoneBlockEntity mill, int before, boolean consumed) {
        var tag = trial(mill);
        if (tag == null || !tag.hasUUID("Batch")) return;
        var level = (ServerLevel) mill.getLevel();
        var lot = site(tag);
        if (consumed && before >= 0 && flour(mill) > before
            && sameWheel(tag, "Batch", drive(mill, lot)) && WaterMillPlan.ready(level, lot))
            tag.putUUID("Proven", tag.getUUID("Batch"));
        tag.remove("Batch");
        level.blockEntityChanged(mill.getBlockPos());
    }
}
