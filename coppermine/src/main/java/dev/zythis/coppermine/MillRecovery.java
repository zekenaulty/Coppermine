package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** The two authored mill layouts share the same claimed volume, facing and ordered paid footprint. */
final class MillRecovery {
    private static final VillageBlueprint MILL = VillageBlueprint.MILL_HOUSE;
    private final Map<Long, UUID> anchors = new HashMap<>();

    // Both possible heights, even for starters promoted later. No world reads on load or chunk events.
    void index(String key, CompoundTag record) {
        if (!MILL.name().equals(record.getString("Family")) || !record.hasUUID("BuildingId")
                || !key.equals(record.getUUID("BuildingId").toString()) || !record.contains("Ground", Tag.TAG_LONG)) return;
        var facing = Direction.byName(record.getString("Facing"));
        if (facing == null || !facing.getAxis().isHorizontal()) return;
        var ground = BlockPos.of(record.getLong("Ground"));
        for (boolean floor : new boolean[] {false, true}) {
            long at = WorkshopPlan.anchor(WorkshopLot.of(MILL, ground, facing, floor), MILL).asLong();
            // Never resolve duplicate anchors by insertion order.
            anchors.put(at, anchors.containsKey(at) ? null : record.getUUID("BuildingId"));
        }
    }

    /** A fresh player interaction only. Ordinary Create use still runs, including on refusal. */
    static boolean use(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        if (!level.hasChunkAt(pos) || !AllBlocks.MILLSTONE.has(level.getBlockState(pos))
                || !player.canInteractWithBlock(pos, 1)) return true;
        var id = VillageCommissions.Villages.in(level).mills.anchors.get(pos.asLong());
        if (id == null) return true;
        var site = CompletedBuilding.find(level, id);
        if (site == null || site.machine().equals(pos) || site.lot() == null) return true;
        var other = WorkshopLot.of(MILL, site.ground(), site.facing(), !site.lot().floorMill());
        if (!WorkshopPlan.anchor(other, MILL).equals(pos)) return true;
        String issue = reconcile(player, site);
        if (issue.isEmpty()) return true;
        Copperline.say(player, issue);
        return false;
    }

    /** Board and plaque callers have validated the door. Access to the lot is a separate decision. */
    static String reconcile(ServerPlayer player, CompletedBuilding site) {
        if (site.family() != MILL || site.lot() == null || site.stage() < 2 || !site.owns(player)
                || !VillageCommissions.mayBuild(player)) return "";
        var level = player.serverLevel();
        var old = site.machine();
        if (!level.hasChunkAt(old)) return "Load the mill at " + old.toShortString() + " and try again.";
        var target = WorkshopLot.of(MILL, site.ground(), site.facing(), !site.lot().floorMill());
        var stone = WorkshopPlan.anchor(target, MILL);
        if (AllBlocks.MILLSTONE.has(level.getBlockState(old))) {
            return AllBlocks.MILLSTONE.has(level.getBlockState(stone))
                ? "Two Millstones at this site. Keep only the one in the working layout." : "";
        }
        if (!(level.getBlockEntity(stone) instanceof MillstoneBlockEntity)
                || !AllBlocks.MILLSTONE.has(level.getBlockState(stone)))
            return "Check for a Millstone at " + old.toShortString() + " or " + stone.toShortString() + ".";
        if (!site.loaded(level)) return "Load the whole mill near " + stone.toShortString() + " and try again.";

        var registry = VillageCommissions.Villages.in(level);
        var record = site.data();
        if (registry.millAt(old) != record || !level.dimension().location().toString().equals(record.getString("Dimension"))
                || !record.contains("Entrance", Tag.TAG_LONG) || !record.contains("Min", Tag.TAG_LONG)
                || !record.contains("Max", Tag.TAG_LONG) || !MillUpgrade.matchesLot(record, target)
                || !record.contains("IndustrialOrigin", Tag.TAG_LONG)
                || record.getLong("IndustrialOrigin") != target.industrialOrigin().asLong())
            return "Check the saved mill claim. Its lot or drive does not match.";
        var drive = target.drive(MILL);
        if (!Copperline.canUse(player, stone, InteractionHand.MAIN_HAND)
                || !Copperline.canUse(player, drive, InteractionHand.MAIN_HAND))
            return "Check permission to use the Millstone and its drive.";
        var area = target.accessible(player, false);
        if (area == null) return "Check building access throughout the mill lot.";
        if (registry.overlapsOther(area, site.id(), target)) return "Another claim overlaps this mill.";
        var plan = WorkshopPlan.of(MILL, site.stage(), site.branch(), target.floorMill());
        String issue = WorkshopTrial.check(level, target, plan, false);
        if (!issue.isEmpty()) return issue;

        // An active guide belongs to the same building. Keep its copy, branch, layer and selection.
        var ticket = VillageProjects.upgrade(VillageCommissions.ledger(player), site.id());
        if (!ticket.isEmpty() && !MillUpgrade.matchesGuide(site.lot(), MILL, record, ticket))
            return "Check the active upgrade guide for this mill.";
        record.putInt("LayoutVersion", target.version());
        record.putLong("Drive", drive.asLong());
        if (!ticket.isEmpty()) ticket.putInt("LayoutVersion", target.version());
        registry.setDirty();
        return "";
    }
}
