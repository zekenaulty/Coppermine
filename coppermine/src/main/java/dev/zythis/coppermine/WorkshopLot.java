package dev.zythis.coppermine;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/** Coordinates are measured right, up and forward from the clicked corner. The door stays on the street. */
public record WorkshopLot(BlockPos ground, Direction forward, int height, boolean floorMill) {
    public static final int WIDTH = 9, ENTRY = 2;
    private static final String ID = "BuildingId";

    static WorkshopLot of(VillageBlueprint plan, BlockPos ground, Direction forward) {
        return of(plan, ground, forward, false);
    }

    static WorkshopLot of(VillageBlueprint plan, BlockPos ground, Direction forward, boolean floorMill) {
        if (plan == VillageBlueprint.WHEEL_HOUSE) return new WorkshopLot(ground, forward, 12, false);
        return plan == null || !plan.workshop() ? null : new WorkshopLot(ground, forward, plan == VillageBlueprint.MILL_HOUSE ? 16 : 9,
            plan == VillageBlueprint.MILL_HOUSE && floorMill);
    }

    // Unversioned starter papers and trial tags predate floor mills.
    static boolean floorMill(CompoundTag tag) { return tag.getInt("LayoutVersion") == 2; }

    int version() { return floorMill ? 2 : 1; }

    static boolean knownLayout(VillageBlueprint family, CompoundTag record) {
        return record.getInt("LayoutVersion") == 1 || family == VillageBlueprint.MILL_HOUSE && floorMill(record);
    }

    static VillageBlueprint family(CompoundTag ticket) {
        return ConstructionPlan.works(ticket.getString(ticket.contains("Job") ? "Job" : "Design"));
    }

    public static WorkshopLot preview(CompoundTag design, BlockPos ground, Direction forward) {
        return of(family(design), ground, forward, floorMill(design));
    }

    public static WorkshopLot preview(String design, BlockPos ground, Direction forward) {
        return of(ConstructionPlan.works(design), ground, forward);
    }

    BlockPos local(int right, int up, int depth) {
        return ground.relative(forward.getClockWise(), right).above(up).relative(forward, depth);
    }

    public BoundingBox bounds() {
        return BoundingBox.fromCorners(local(ENTRY - WIDTH / 2, 0, 0), local(ENTRY + WIDTH / 2, height - 1, WIDTH - 1));
    }

    /** The authored industrial templates run to the player's left and have a central street connector. */
    BlockPos industrialOrigin() { return local(ENTRY + WIDTH / 2, 0, 0); }

    // The standalone crusher starts on water. The upgradeable families start on cranks.
    BlockPos drive(VillageBlueprint plan) {
        if (plan == VillageBlueprint.WHEEL_HOUSE) return local(3, 3, 4);
        return plan.cells(ground.above(), forward, floorMill).stream().filter(c -> "KXY".indexOf(c.symbol()) >= 0)
            .findFirst().orElseThrow().pos();
    }

    static void identify(CompoundTag ticket) {
        var plan = family(ticket);
        if (plan != null && plan.reservesLot() && !ticket.hasUUID(ID)) ticket.putUUID(ID, UUID.randomUUID());
    }

    static void keepIdentity(CompoundTag previous, CompoundTag pending) {
        if (previous.hasUUID(ID) && previous.getString("Job").equals(pending.getString("Job")))
            pending.putUUID(ID, previous.getUUID(ID));
    }

    Set<Long> accessible(ServerPlayer player, boolean silent) {
        var result = new HashSet<Long>();
        var box = bounds();
        for (var pos : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            if (!Blueprints.access(player, pos, silent)) {
                if (!silent) Copperline.say(player, "Check building access within the violet lot, including " + height + " layers from the ground.");
                return null;
            }
            result.add(pos.asLong());
        }
        return result;
    }

    /** Commit only at paid inspection or successful personal completion. No rewards or plot credit here. */
    String record(ServerPlayer player, VillageBlueprint plan, CompoundTag project, String village) {
        return record(player, plan, project, village, null);
    }

    String record(ServerPlayer player, VillageBlueprint plan, CompoundTag project, String village, WorkshopPrint drawing) {
        var ticket = project.getCompound(Blueprints.PAPER);
        var id = ticket.hasUUID(ID) ? ticket.getUUID(ID) : UUID.randomUUID();
        var data = new CompoundTag();
        data.putUUID(ID, id);
        data.putUUID("Builder", player.getUUID());
        data.putString("Dimension", player.level().dimension().location().toString());
        data.putString("Village", village);
        data.putBoolean("Commissioned", project.contains("Village"));
        data.putString("Family", plan.name());
        data.putString("Branch", drawing != null ? drawing.branch() : plan == VillageBlueprint.WHEEL_HOUSE ? "water" : "manual");
        data.putInt("Stage", drawing != null ? drawing.tier() : 1);
        data.putInt("LayoutVersion", version());
        data.putLong("Ground", ground.asLong());
        data.putString("Facing", forward.getName());
        data.putLong("Entrance", local(ENTRY, 0, 0).asLong());
        data.putLong("Drive", drive(plan).asLong());
        data.putLong("IndustrialOrigin", industrialOrigin().asLong());
        var box = bounds();
        data.putLong("Min", BlockPos.asLong(box.minX(), box.minY(), box.minZ()));
        data.putLong("Max", BlockPos.asLong(box.maxX(), box.maxY(), box.maxZ()));
        WorkshopCommission.file(project, data);
        VillageCommissions.Villages.in(player.serverLevel()).establish(id, data);
        BuildingPlaque.install(player, CompletedBuilding.find(player.serverLevel(), id));
        Copperline.say(player, "Workshop established. Its 9×9 expansion lot is reserved against other workshops and commissions.");
        if (plan == VillageBlueprint.WHEEL_HOUSE)
            return plan.title + " · Tier I complete. " + CrushingHouse.FEED + "\n" + CompletedBuilding.entrance();
        return WorkshopGuidance.completion(plan, data);
    }

    static boolean intersects(CompoundTag data, Set<Long> positions) {
        var box = BoundingBox.fromCorners(BlockPos.of(data.getLong("Min")), BlockPos.of(data.getLong("Max")));
        for (long pos : positions)
            if (box.isInside(BlockPos.getX(pos), BlockPos.getY(pos), BlockPos.getZ(pos))) return true;
        return false;
    }
}
