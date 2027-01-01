package dev.zythis.coppermine;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;

/**
 * The old player-ledger fields are the focused project's slots. A single-project save already
 * has the right shape. On a switch, move the whole slot, including the original sheet, worker
 * token, trial and delivery counters. Never move shared reputation, payouts, or building claims.
 */
final class VillageProjects {
    private static final String OTHERS = "OtherProjects";
    private static final List<String> SLOTS = List.of(MillUpgrade.KEY, Blueprints.PERSONAL,
        VillageCommissions.PROJECT, VillageIndustry.ACTIVE, VillageBoard.PENDING);

    private VillageProjects() {}

    record Entry(String slot, CompoundTag data) {
        boolean pending() { return slot.equals(VillageBoard.PENDING); }
        boolean upgrade() { return slot.equals(MillUpgrade.KEY); }
        boolean commission() { return slot.equals(VillageCommissions.PROJECT) || slot.equals(VillageIndustry.ACTIVE); }

        // A recovered sheet keeps its Copy but a later placement must not answer an old recovery link.
        UUID id() {
            if (!data.hasUUID("ProjectId")) data.putUUID("ProjectId", UUID.randomUUID());
            return data.getUUID("ProjectId");
        }

        String title() {
            if (data.getCompound(Blueprints.PAPER).contains(WorkshopDesign.KEY))
                return data.getCompound(Blueprints.PAPER).getString("Title");
            var drawing = WorkshopPrint.read(data.getCompound(Blueprints.PAPER));
            if (drawing != null) return drawing.title();
            String key = pending() ? data.getString("Job") : upgrade() ? data.getString("Design")
                : commission() ? data.getString("Plan") : data.getCompound(Blueprints.PAPER).getString("Design");
            var family = ConstructionPlan.works(key);
            if (family != null) return family.title;
            var plan = VillageSchematics.get(key);
            if (plan != null) return plan.title();
            var title = data.getCompound(Blueprints.PAPER).getString("Title");
            return title.isEmpty() ? "Survey blueprint" : title;
        }

        String location() {
            return (pending() ? BlockPos.of(data.getLong("Board")) : Blueprints.ground(data)).toShortString()
                + " · " + data.getString("Dimension");
        }

        String detail() {
            if (upgrade()) return "Upgrade to tier " + data.getInt("Target") + " · " + data.getString("Branch");
            if (pending()) return "Accepted · place your blueprint";
            if (!commission()) return "Personal build";
            return data.getBoolean("Built") ? "Commission · check inspection" : "Commission";
        }
    }

    private static ListTag others(CompoundTag ledger) { return ledger.getList(OTHERS, Tag.TAG_COMPOUND); }

    private static Stream<Entry> slots(CompoundTag holder) {
        return SLOTS.stream().filter(k -> holder.contains(k, Tag.TAG_COMPOUND))
            .map(k -> new Entry(k, holder.getCompound(k)));
    }

    static Stream<Entry> all(CompoundTag ledger) {
        return Stream.concat(slots(ledger), others(ledger).stream().flatMap(t -> slots((CompoundTag) t)));
    }

    static Entry find(CompoundTag ledger, UUID id) {
        return all(ledger).filter(e -> e.data.hasUUID("ProjectId") && id.equals(e.data.getUUID("ProjectId")))
            .findFirst().orElse(null);
    }

    static CompoundTag upgrade(CompoundTag ledger, UUID building) {
        return all(ledger).filter(Entry::upgrade).map(Entry::data)
            .filter(t -> building.equals(CompletedBuilding.idOf(t))).findFirst().orElseGet(CompoundTag::new);
    }

    static CompoundTag byCopy(CompoundTag ledger, UUID copy, boolean pending) {
        return all(ledger).filter(e -> e.pending() == pending).map(Entry::data).filter(p -> {
            var ticket = pending ? p : p.getCompound(Blueprints.PAPER);
            return ticket.hasUUID("Copy") && copy.equals(ticket.getUUID("Copy"));
        }).findFirst().orElseGet(CompoundTag::new);
    }

    static CompoundTag job(CompoundTag ledger, String village, String job, boolean pending) {
        return all(ledger).filter(e -> pending ? e.pending() : e.commission()).map(Entry::data)
            .filter(p -> village.equals(p.getString("Village")) && job.equalsIgnoreCase(p.getString(pending ? "Job" : "Plan")))
            .findFirst().orElseGet(CompoundTag::new);
    }

    static boolean remove(CompoundTag ledger, CompoundTag project) {
        for (var key : SLOTS) if (ledger.get(key) == project) {
            ledger.remove(key);
            return true;
        }
        var list = others(ledger);
        for (int i = 0; i < list.size(); i++) {
            if (slots(list.getCompound(i)).anyMatch(e -> e.data == project)) {
                list.remove(i);
                if (list.isEmpty()) ledger.remove(OTHERS);
                return true;
            }
        }
        return false;
    }

    static CompoundTag start(CompoundTag ledger, String slot) {
        var data = new CompoundTag();
        data.putUUID("ProjectId", UUID.randomUUID());
        select(ledger, slot, data);
        return data;
    }

    static void select(CompoundTag ledger, String slot, CompoundTag data) {
        if (ledger.get(slot) == data) return;
        remove(ledger, data);
        var list = others(ledger);
        for (var old : slots(ledger).toList()) {
            var holder = new CompoundTag();
            holder.put(old.slot, old.data);
            list.add(holder);
            ledger.remove(old.slot);
        }
        if (!list.isEmpty()) ledger.put(OTHERS, list);
        ledger.put(slot, data);
    }

    static int list(ServerPlayer player) { return list(player, 1); }

    static int list(ServerPlayer player, int page) {
        var ledger = VillageCommissions.ledger(player);
        var entries = all(ledger).toList();
        if (entries.isEmpty()) Copperline.say(player, "No projects in progress.");
        int first = Math.min(page - 1, Math.max(0, (entries.size() - 1) / 5)) * 5;
        if (first > 0) VillageCommissions.action(player, "[Previous projects]", "board projects " + first / 5);
        for (var entry : entries.subList(first, Math.min(first + 5, entries.size()))) {
            var selected = ledger.get(entry.slot) == entry.data ? "Selected · " : "";
            Copperline.say(player, selected + entry.title() + " · " + entry.location() + " · " + entry.detail());
            VillageCommissions.action(player, "[Focus]", "board focus " + entry.id());
            if (entry.upgrade() || entry.data.contains(Blueprints.PAPER) && !entry.data.getBoolean("Consumed"))
                VillageCommissions.action(player, entry.upgrade() ? "[Cancel upgrade]" : "[Recover blueprint]", "board recover " + entry.id());
        }
        if (first + 5 < entries.size()) VillageCommissions.action(player, "[More projects]", "board projects " + (first / 5 + 2));
        return entries.size();
    }

    static boolean focus(ServerPlayer player, UUID id) {
        var ledger = VillageCommissions.ledger(player);
        var entry = find(ledger, id);
        if (entry == null || !VillageCommissions.mayBuild(player)) return false;
        select(ledger, entry.slot, entry.data);
        Copperline.say(player, "Selected " + entry.title() + " · " + entry.location());
        return true;
    }

    /** At most one additional plot scan per second, regardless of how many plans are open. */
    static void refreshNext(ServerPlayer player, CompoundTag ledger) {
        var list = others(ledger);
        if (list.isEmpty()) return;
        var holder = list.getCompound(Math.floorMod(player.tickCount / 20, list.size()));
        var plot = Blueprints.active(holder);
        if (!plot.isEmpty()) Blueprints.refresh(player, plot);
    }

    // Only this builder's concurrent placements. Unfinished plans still grant no land rights.
    static boolean overlaps(ServerPlayer player, Set<Long> positions) {
        for (var entry : all(VillageCommissions.ledger(player)).toList()) {
            var plot = entry.data;
            if (entry.pending() || !Blueprints.sameWorld(player, plot)) continue;
            var ground = Blueprints.ground(plot);
            var facing = Blueprints.facing(plot);
            var family = entry.upgrade() ? WorkshopLot.family(plot) : entry.commission()
                ? ConstructionPlan.works(plot.getString("Plan")) : WorkshopLot.family(plot.getCompound(Blueprints.PAPER));
            var lot = WorkshopLot.of(family, ground, facing);
            if (lot != null) {
                var box = lot.bounds();
                if (positions.stream().anyMatch(pos -> box.isInside(BlockPos.of(pos)))) return true;
            } else if (plot.contains(Blueprints.PAPER)) {
                for (var cell : Blueprints.cells(player, plot))
                    if (positions.contains(ground.offset(cell.offset()).asLong())) return true;
            } else if (entry.slot.equals(VillageCommissions.PROJECT)) {
                if (VillageCommissions.cells(plot).stream().anyMatch(c -> positions.contains(c.pos().asLong()))) return true;
            } else if (entry.slot.equals(VillageIndustry.ACTIVE) && VillageIndustry.intersects(plot, positions)) return true;
        }
        return false;
    }
}
