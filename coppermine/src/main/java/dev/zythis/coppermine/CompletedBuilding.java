package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** A view onto the saved site, never a second copy of a tier, project, inventory or worker. */
record CompletedBuilding(UUID id, CompoundTag data, VillageBlueprint family, WorkshopLot lot,
                         BlockPos ground, Direction facing) {
    static CompletedBuilding find(ServerLevel level, UUID id) {
        var villages = VillageCommissions.Villages.in(level);
        var tag = villages.workshop(id);
        boolean workshop = !tag.isEmpty();
        if (!workshop) tag = villages.structures.getCompound(id.toString());
        var facing = Direction.byName(tag.getString("Facing"));
        if (!tag.hasUUID("BuildingId") || !tag.getUUID("BuildingId").equals(id) || !tag.hasUUID("Builder")
                || facing == null || !facing.getAxis().isHorizontal() || !tag.contains("Ground", Tag.TAG_LONG)
                || tag.contains("Dimension") && !tag.getString("Dimension").equals(level.dimension().location().toString()))
            return null;
        var ground = BlockPos.of(tag.getLong("Ground"));
        var family = ConstructionPlan.works(tag.getString("Family"));
        if (workshop && (family == null || !family.workshop() || !WorkshopLot.knownLayout(family, tag)
                || !WorkshopPlan.valid(family, tag.getInt("Stage"), tag.getString("Branch")))) return null;
        var lot = workshop ? WorkshopLot.of(family, ground, facing, WorkshopLot.floorMill(tag)) : null;
        return new CompletedBuilding(id, tag, family, lot, ground, facing);
    }

    private static CompoundTag structure(UUID id, UUID builder, String key, String title, BlockPos ground,
                                         Direction facing, String village) {
        var tag = new CompoundTag();
        tag.putUUID("BuildingId", id);
        tag.putUUID("Builder", builder);
        tag.putString("Family", key);
        tag.putString("Type", title);
        tag.putString("Village", village);
        tag.putLong("Ground", ground.asLong());
        tag.putString("Facing", facing.getName());
        return tag;
    }

    // Only old paid public plans retain both a builder and an ordered footprint. Never guess from nearby blocks.
    static void recover(CompoundTag structures, String village, CompoundTag plots) {
        for (var key : plots.getAllKeys()) {
            String[] parts = key.split("/");
            if (parts.length < 2) continue;
            var family = ConstructionPlan.works(parts[parts.length - 1]);
            if (family == null || family.workshop()) continue;
            UUID builder;
            try { builder = UUID.fromString(parts[parts.length - 2]); }
            catch (IllegalArgumentException ex) { continue; }
            var cells = plots.getLongArray(key);
            if (cells.length == 0) continue;
            var ground = BlockPos.of(cells[0]);
            for (var facing : Direction.Plane.HORIZONTAL) {
                var shape = family.cells(ground.above(), facing).stream().mapToLong(c -> c.pos().asLong()).toArray();
                if (!Arrays.equals(cells, shape)) continue;
                var id = UUID.nameUUIDFromBytes(("works/" + village + "/" + key + "/" + cells[0]).getBytes(StandardCharsets.UTF_8));
                structures.put(id.toString(), structure(id, builder, family.name(), family.title, ground, facing, village));
                break;
            }
        }
    }

    static String complete(ServerPlayer player, CompoundTag project, String village, String key, String title) {
        var level = player.serverLevel();
        var sites = VillageCommissions.Villages.in(level);
        var id = project.hasUUID("Id") ? project.getUUID("Id") : UUID.randomUUID();
        var tag = structure(id, player.getUUID(), key, title, Blueprints.ground(project), Blueprints.facing(project), village);
        tag.putString("Dimension", level.dimension().location().toString());
        sites.structures.put(id.toString(), tag);
        sites.setDirty();
        var building = find(level, id);
        BuildingPlaque.install(player, building);
        return building.type() + " complete · " + building.benefit() + "\n" + entrance();
    }

    static String entrance() {
        return "Use the entrance plaque empty-handed or open Buildings at a Noticeboard. Replace plaques there for free.";
    }

    String village() { return data.getString("Village"); }
    boolean owns(ServerPlayer player) { return player.getUUID().equals(data.getUUID("Builder")); }
    boolean listed(ServerPlayer player, String village) {
        return village().isEmpty() ? owns(player) && ground.closerThan(player.blockPosition(), 48)
            : village().equals(village);
    }
    BlockPos machine() { return lot == null ? ground : WorkshopPlan.anchor(lot, family); }
    int stage() { return data.getInt("Stage"); }
    String branch() { return data.getString("Branch"); }
    String type() { return lot == null ? data.getString("Type") : family.title; }
    String name() { return data.getString("DisplayName"); }
    String title() { return name().isBlank() ? type() : name(); }
    String next() {
        if (lot == null) return "No upgrade path";
        return stage() == 5 ? "Final tier · Check workshop upkeep" : WorkshopGuidance.next(family, stage(), branch());
    }

    String benefit() {
        if (lot != null) {
            if (stage() >= 4) return WorkshopGuidance.title(family, stage(), branch()) + " · "
                + WorkshopGuidance.benefit(family, stage(), branch());
            String work = switch (family) {
                case MILL_HOUSE -> "Grinds wheat into flour.";
                case PRESS_HOUSE -> "Presses ingots into sheets.";
                case MIX_HOUSE -> "Mixes ingredients in a Basin.";
                case SAWMILL -> "Cuts timber into planks.";
                case WASH_HOUSE -> "Washes gravel over a Depot.";
                case BLAST_HOUSE -> "Blasts sand into glass.";
                default -> family.title;
            };
            return stage() == 1 ? work : work + " " + WorkshopGuidance.benefit(family, stage(), branch());
        }
        if (family == null) {
            var plan = VillageSchematics.get(data.getString("Family"));
            return plan == null ? type() : plan.district() + " · " + type();
        }
        return switch (family) {
            case WALK -> "Lights the path through the settlement.";
            case CANOPY -> "Shelters a public meeting place.";
            case GARDEN -> "Provides growing beds for village crops.";
            case DEPOT -> "Provides a public receiving point and barrel storage.";
            default -> family.title;
        };
    }

    record Status(String label, String detail) {}
    private static final Status UNKNOWN = new Status("Unknown", "Visit the site to check its condition.");

    Status status(ServerLevel level, boolean nearby) {
        if (lot == null) return new Status("Complete", "No upgrade path for this building.");
        if (!nearby || !loaded(level)) return UNKNOWN;
        var at = machine();
        if (!(level.getBlockEntity(at) instanceof KineticBlockEntity machine)
                || !id.equals(idOf(MillUpgrade.registered(level, at))))
            return new Status("Obstructed", "Check the original " + WorkshopGuidance.machine(family) + " at " + at.toShortString());
        if (stage() == 1)
            return new Status(machine.getSpeed() == 0 ? "Idle" : "Running", WorkshopGuidance.benefit(family, stage(), branch()));
        var plan = WorkshopPlan.of(family, stage(), branch(), lot.floorMill());
        String problem = WorkshopTrial.check(level, lot, plan, false);
        if (problem.isEmpty()) return new Status("Running", "The installed drive is working.");
        if (machine.isOverStressed()) return new Status("Overload", problem);
        if (machine.getSpeed() == 0) {
            var hub = WorkshopTrial.wheel(lot, family);
            if (level.getBlockEntity(hub) instanceof KineticBlockEntity source && !WorkshopDrive.generator(source))
                return new Status("No power", WorkshopDrive.issue(level, lot, family));
        }
        return new Status("Obstructed", problem);
    }

    boolean loaded(ServerLevel level) {
        if (lot == null) return level.hasChunkAt(ground);
        var box = lot.bounds();
        for (int x = box.minX() >> 4; x <= box.maxX() >> 4; x++)
            for (int z = box.minZ() >> 4; z <= box.maxZ() >> 4; z++)
                if (!level.hasChunk(x, z)) return false;
        return true;
    }

    static UUID idOf(CompoundTag record) {
        return record.hasUUID("BuildingId") ? record.getUUID("BuildingId") : null;
    }
}
