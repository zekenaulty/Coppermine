package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomRegistry.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;

/** Strict v1 format. A corrupt row cannot be skipped without changing other rooms' cell addresses. */
final class FoldRoomData {
    private FoldRoomData() {}

    static CompoundTag grant(Grant grant) {
        var tag = new CompoundTag();
        tag.putUUID("Save", grant.save());
        tag.putUUID("Operation", grant.operation());
        tag.putUUID("Blank", grant.blank());
        tag.putUUID("Owner", grant.owner());
        tag.putUUID("Room", grant.room());
        tag.putInt("Cell", grant.cell());
        tag.putUUID("Token", grant.token());
        return tag;
    }

    static Grant grant(CompoundTag tag) {
        return new Grant(tag.getUUID("Save"), tag.getUUID("Operation"), tag.getUUID("Blank"),
                tag.getUUID("Owner"), tag.getUUID("Room"), tag.getInt("Cell"), tag.getUUID("Token"));
    }

    static CompoundTag entrance(Entrance entrance) {
        var tag = new CompoundTag();
        tag.putString("Dimension", entrance.site().dimension().location().toString());
        tag.putLong("Position", entrance.site().pos().asLong());
        tag.putUUID("Instance", entrance.instance());
        var key = entrance.binding();
        tag.putUUID("Save", key.save());
        tag.putUUID("Room", key.room());
        tag.putInt("Generation", key.generation());
        tag.putUUID("Token", key.token());
        return tag;
    }

    static Entrance entrance(CompoundTag tag) {
        var level = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("Dimension")));
        var site = GlobalPos.of(level, BlockPos.of(tag.getLong("Position")));
        var key = new Key(tag.getUUID("Save"), tag.getUUID("Room"), tag.getInt("Generation"), tag.getUUID("Token"));
        return new Entrance(site, tag.getUUID("Instance"), key);
    }

    static CompoundTag cell(Cell cell) {
        var tag = grant(cell.grant());
        tag.putLong("Revision", cell.revision());
        var guests = new CompoundTag();
        cell.guests().forEach((id, role) -> guests.putString(id.toString(), role.name()));
        tag.put("Guests", guests);
        return tag;
    }

    static Cell cell(CompoundTag tag) {
        var guests = new HashMap<UUID, Role>();
        var access = tag.getCompound("Guests");
        if (access.size() > MAX_GUESTS) throw new Malformed();
        for (var id : access.getAllKeys()) guests.put(UUID.fromString(id), Role.valueOf(access.getString(id)));
        return new Cell(grant(tag), tag.getLong("Revision"), guests);
    }

    static CompoundTag write(UUID save, List<Room> rooms) {
        var root = new CompoundTag();
        root.putInt("Version", 1);
        root.putUUID("Save", save);
        var list = new ListTag();
        for (var room : rooms) {
            var tag = cell(room.cell());
            tag.putString("Phase", room.phase().name());
            room.previous().ifPresent(old -> tag.put("Previous", cell(old)));
            room.entrance().ifPresent(door -> tag.put("Entrance", entrance(door)));
            list.add(tag);
        }
        root.put("Rooms", list);
        return root;
    }

    /** null means quarantined. No automatic adoption, downgrade, partial load or repair. */
    static List<Room> read(UUID save, CompoundTag root) {
        var rooms = new ArrayList<Room>();
        if (root == null) return rooms;
        if (root.getInt("Version") != 1) return null;
        try {
            var list = root.getList("Rooms", Tag.TAG_COMPOUND);
            if (list.size() > LIMIT) return null;
            for (var row : list) {
                var tag = (CompoundTag) row;
                var current = cell(tag);
                var previous = tag.contains("Previous") ? Optional.of(cell(tag.getCompound("Previous")))
                        : Optional.<Cell>empty();
                var door = tag.contains("Entrance") ? Optional.of(entrance(tag.getCompound("Entrance")))
                        : Optional.<Entrance>empty();
                rooms.add(new Room(current.grant(), Phase.valueOf(tag.getString("Phase")), current.revision(),
                        current.guests(), door, previous));
            }
            // Reject foreign saves, unexpected fields, type coercion and missing/defaulted fields.
            return write(save, rooms).equals(root) ? rooms : null;
        } catch (RuntimeException malformed) {
            return null;
        }
    }
}
