package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.MILL_HOUSE;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.level.ServerPlayer;

/** A personal copy of a final floor mill drawing. No upgrade attempt, site or machine data. */
record MillPrint(int tier, String branch) {
    static final String DESIGN = "mill_house";
    static final String KEY = "MillDrawing";
    static final List<MillPrint> OPTIONS = List.of(
        new MillPrint(2, "water"), new MillPrint(3, "automatic"),
        new MillPrint(4, "ore"), new MillPrint(4, "crusher"),
        new MillPrint(5, "ore"), new MillPrint(5, "crusher"));

    // '@' cannot occur in a survey resource location. Only accept complete server-defined keys.
    String key() { return DESIGN + "@" + tier + "_" + branch; }

    static MillPrint option(String key) {
        for (var option : OPTIONS) if (option.key().equals(key)) return option;
        return null;
    }

    static MillPrint read(CompoundTag ticket) {
        return DESIGN.equals(ticket.getString("Design")) && (WorkshopLot.floorMill(ticket)
            || ticket.contains(MillDesign.KEY) && ticket.getInt("LayoutVersion") == 1)
            && !ticket.contains("Job") && !ticket.contains("Palette") && !ticket.contains(MillUpgrade.KEY)
            ? option(ticket.getString(KEY)) : null;
    }

    // A completed registration survives retrofits. Use the local saved index, never the source chunks.
    static Set<MillPrint> earned(ServerPlayer player) {
        var result = new HashSet<MillPrint>();
        var level = player.serverLevel();
        var ids = VillageCommissions.Villages.in(level).buildingIds().iterator();
        while (ids.hasNext() && result.size() < OPTIONS.size()) {
            var site = CompletedBuilding.find(level, ids.next());
            if (site == null || site.family() != MILL_HOUSE || site.lot() == null || !site.owns(player)
                    || !Blueprints.sameWorld(player, site.data()) || !MillUpgrade.matchesLot(site.data(), site.lot())
                    || site.data().getLong("Drive") != site.lot().drive(MILL_HOUSE).asLong()) continue;
            for (var option : OPTIONS)
                if (option.tier <= site.stage() && (option.tier <= 3 || option.branch.equals(site.branch())))
                    result.add(option);
        }
        return result;
    }

    String lock(ServerPlayer player) { return lock(player, earned(player)); }

    private String lock(ServerPlayer player, Set<MillPrint> earned) {
        if (!VillageCommissions.ledger(player).getCompound(Blueprints.LEARNED).getBoolean(DESIGN))
            return "Learn the Milling House first.";
        if (player.level().dimensionType().ultraWarm()) return VillageBlueprint.WATER_WARNING;
        return earned.contains(this) ? "" : "Finish " + title() + " here first. Only your own mills in this dimension count.";
    }

    WorkshopPlan target() { return target(true); }
    WorkshopPlan target(boolean floor) { return WorkshopPlan.of(MILL_HOUSE, tier, branch, floor); }

    String title() { return "Mill " + WorkshopGuidance.TIERS.get(tier) + " · " + target().plan().title(); }

    CompoundTag drawing() {
        var design = new CompoundTag();
        design.putString("Design", DESIGN);
        design.putInt("LayoutVersion", 2);
        design.putString(KEY, key());
        return design;
    }

    // Use the upgrade book's full bill. It excludes clearance and flow, and quotes the illustrated
    // parts before placement credit. The one crank a staged build gets back never enters this layout.
    CompoundTag row(ServerPlayer player, Set<MillPrint> earned) {
        var row = new CompoundTag();
        row.putString("Key", key());
        row.putString("Title", title());
        row.putBoolean("Learned", true);
        row.putString("Lock", lock(player, earned));
        row.putString("Height", "9×9 lot · 16 layers");
        var lot = WorkshopLot.of(MILL_HOUSE, BlockPos.ZERO, Direction.SOUTH, true);
        var counts = new TreeMap<String, Integer>();
        var plan = target();
        for (var value : WaterMillPlan.survey(player.serverLevel(), lot, plan.plan(), plan, true)) {
            String item = ((CompoundTag) value).getString("Item");
            if (!item.isEmpty()) counts.merge(item, 1, Integer::sum);
        }
        var lines = new ListTag();
        counts.forEach((name, count) -> lines.add(StringTag.valueOf(count + " × " + name)));
        if (tier == 5) lines.add(StringTag.valueOf("Plus one water bucket for the washer"));
        row.put("Materials", lines);
        row.putString("Hint", "Full bill as drawn. No crank needed. Fit machinery and water by hand. Power the mill to finish.");
        return row;
    }
}
