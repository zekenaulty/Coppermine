package dev.zythis.coppermine;

import static dev.zythis.coppermine.VillageBlueprint.MILL_HOUSE;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

/** A learned workshop's final drawing. No upgrade attempt, site or machine data. */
record WorkshopPrint(VillageBlueprint family, int tier, String branch, WorkshopDriveChoices drives) {
    WorkshopPrint(VillageBlueprint family, int tier, String branch) {
        this(family, tier, branch, WorkshopDriveChoices.NONE);
    }

    // Keep the field and mill keys used by outstanding copies.
    static final String KEY = "MillDrawing";
    static final List<WorkshopPrint> OPTIONS = options();

    private static List<WorkshopPrint> options() {
        var options = new ArrayList<WorkshopPrint>();
        for (var family : VillageBlueprint.values()) {
            if (!family.workshop()) continue;
            options.add(new WorkshopPrint(family, 2, "water"));
            options.add(new WorkshopPrint(family, 3, "automatic"));
            for (int tier = 4; tier <= 5; tier++) {
                options.add(new WorkshopPrint(family, tier, WorkshopPlan.specialty(family)));
                if (family == MILL_HOUSE) options.add(new WorkshopPrint(family, tier, "crusher"));
            }
        }
        return List.copyOf(options);
    }

    String design() { return family.name().toLowerCase(Locale.ROOT); }

    // '@' cannot occur in a survey resource location. Only accept complete server-defined keys.
    String key() { return design() + "@" + tier + "_" + branch; }

    static WorkshopPrint option(String key) {
        if (!key.contains("@")) return null;
        for (var option : OPTIONS) if (option.key().equals(key)) return option;
        return null;
    }

    // Preserve outstanding copies. Only a new standard print may carry the reviewed presets.
    static WorkshopPrint selected(ServerPlayer player, String key) {
        int split = key.indexOf('~');
        if (split < 0) return option(key);
        var option = option(key.substring(0, split));
        if (option == null || split == key.length() - 1) return null;
        var quote = WorkshopDriveChoices.quote(player.serverLevel(), null, option.target(), key.substring(split + 1));
        return quote == null ? null : option.withDrives(quote.selection());
    }

    private WorkshopPrint withDrives(WorkshopDriveChoices selection) {
        return new WorkshopPrint(family, tier, branch, selection);
    }

    static WorkshopPrint read(CompoundTag ticket) {
        if (!ticket.contains(KEY)) return null;
        var option = option(ticket.getString(KEY));
        if (option == null || !option.design().equals(ticket.getString("Design")) || ticket.contains("Job")
                || ticket.contains("Palette") || ticket.contains(MillUpgrade.KEY)) return null;
        // Only a saved personal mill can reproduce the older raised Millstone.
        if (ticket.contains(WorkshopDesign.KEY))
            return !ticket.contains(WorkshopDriveChoices.KEY) && WorkshopLot.knownLayout(option.family, ticket) ? option : null;
        if (ticket.getInt("LayoutVersion") != option.version()) return null;
        var selection = WorkshopDriveChoices.read(option.target(), ticket, true);
        return selection == null ? null : option.withDrives(selection);
    }

    private int version() { return family == MILL_HOUSE ? 2 : 1; }

    // A completed registration survives retrofits. Use the local saved index, never the source chunks.
    static Set<WorkshopPrint> earned(ServerPlayer player) {
        var result = new HashSet<WorkshopPrint>();
        var level = player.serverLevel();
        var ids = VillageCommissions.Villages.in(level).buildingIds().iterator();
        while (ids.hasNext() && result.size() < OPTIONS.size()) {
            var site = CompletedBuilding.find(level, ids.next());
            if (site == null || site.lot() == null || site.stage() < 2 || !site.owns(player)
                    || !Blueprints.sameWorld(player, site.data()) || !MillUpgrade.matchesLot(site.data(), site.lot())
                    || !site.data().contains("Drive", Tag.TAG_LONG)
                    || site.data().getLong("Drive") != site.lot().drive(site.family()).asLong()) continue;
            for (var option : OPTIONS)
                if (option.family == site.family() && option.tier <= site.stage()
                        && (option.tier <= 3 || option.branch.equals(site.branch())))
                    result.add(option);
        }
        return result;
    }

    String lock(ServerPlayer player) { return lock(player, earned(player)); }

    private String lock(ServerPlayer player, Set<WorkshopPrint> earned) {
        if (!VillageCommissions.ledger(player).getCompound(Blueprints.LEARNED).getBoolean(design()))
            return "Learn the " + family.title + " first.";
        if (player.level().dimensionType().ultraWarm()) return VillageBlueprint.WATER_WARNING;
        return earned.contains(option(key())) ? "" : "Finish " + title() + " here first. Only your own builds in this dimension count.";
    }

    WorkshopPlan target() { return target(family == MILL_HOUSE); }
    WorkshopPlan target(boolean floor) { return drives.apply(WorkshopPlan.of(family, tier, branch, floor)); }

    String title() {
        String name = family == MILL_HOUSE ? "Mill" : family.title;
        String tierName = name + " " + WorkshopGuidance.TIERS.get(tier);
        return tier <= 3 && family != MILL_HOUSE ? tierName : tierName + " · " + target().plan().title();
    }

    CompoundTag drawing() {
        var design = new CompoundTag();
        design.putString("Design", design());
        design.putInt("LayoutVersion", version());
        design.putString(KEY, key());
        drives.save(design);
        return design;
    }

    // Use the upgrade book's full bill. It excludes clearance and flow, and quotes the illustrated
    // parts before placement credit. The one crank a staged build gets back never enters this layout.
    CompoundTag row(ServerPlayer player, Set<WorkshopPrint> earned) {
        var row = new CompoundTag();
        row.putString("Key", key());
        row.putString("Title", title());
        row.putBoolean("Learned", true);
        row.putString("Lock", lock(player, earned));
        var lot = WorkshopLot.of(family, BlockPos.ZERO, Direction.SOUTH, family == MILL_HOUSE);
        row.putString("Height", "9×9 lot · " + lot.height() + " layers");
        var counts = new TreeMap<String, Integer>();
        var target = target();
        if (row.getString("Lock").isEmpty() && WorkshopDriveChoices.supported(target)) {
            var codes = new StringBuilder();
            if (drives.direct()) {
                for (var line : WorkshopDriveChoices.lines(target)) {
                    var fit = drives.at(lot, line.at(lot, line.hub()));
                    codes.append(fit == null ? "K" : fit.preset().code);
                }
            }
            var quote = WorkshopDriveChoices.quote(player.serverLevel(), null, target, codes.toString());
            if (quote != null) {
                quote.describe(row);
                // A Builder following this sheet buys the illustrated finish. Count those actual
                // items, including the water source only when the chosen wheel needs it.
                row.put("Materials", WorkshopDesign.bill(withDrives(quote.selection()).target().plan()));
                row.putString("Hint", row.getString("SelectedDrives")
                    + ". As drawn. Review Drives. Build by hand or use paper on a stocked Artisan.");
                return row;
            } else row.putString("Lock", "Review the drive settings again.");
        }
        for (var value : WaterMillPlan.survey(player.serverLevel(), lot, target.plan(), target, true)) {
            String item = ((CompoundTag) value).getString("Item");
            if (!item.isEmpty()) counts.merge(item, 1, Integer::sum);
        }
        var lines = new ListTag();
        if (family == VillageBlueprint.WASH_HOUSE && tier == 5) WashOrders.printNotes(lines);
        counts.forEach((name, count) -> lines.add(StringTag.valueOf(count + " × " + name)));
        if (target.plan().cells().stream().anyMatch(c -> c.sample().is(FanModuleContent.WASHING_CHAMBER.get())))
            lines.add(StringTag.valueOf("Plus one water bucket for the washer"));
        row.put("Materials", lines);
        row.putString("Hint", "Full bill as drawn. No crank needed. Build it, or use plain paper on a stocked Artisan. Set it up and power it to finish.");
        return row;
    }
}
