package dev.zythis.coppermine;

import static dev.zythis.coppermine.WorkshopRoutes.*;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;

/** One server-side inspection. Never keep a live machine reference in a menu or a drawing. */
final class WorkshopSetup {
    static final String KEY = "WorkshopSetup";

    record Site(UUID id, WorkshopLot lot, WorkshopPlan plan, CompoundTag record, UUID attempt) {
        CompoundTag state() { return record.getCompound(KEY); }
        boolean installed() { return attempt == null; }
        void save(ServerLevel level, CompoundTag updated) {
            record.put(KEY, updated);
            if (installed()) VillageCommissions.Villages.in(level).setDirty();
        }

        static Site resolve(ServerPlayer player, UUID id) {
            if (!VillageCommissions.mayBuild(player)) return null;
            var level = player.serverLevel();
            var ledger = VillageCommissions.ledger(player);
            var registry = VillageCommissions.Villages.in(level);
            var building = CompletedBuilding.find(level, id);
            if (building != null) {
                var lot = building.lot();
                if (lot == null || !building.owns(player) || !building.loaded(level)
                        || !MillUpgrade.matchesLot(building.data(), lot)
                        || !id.equals(CompletedBuilding.idOf(MillUpgrade.registered(level, building.machine())))) return null;
                var area = lot.accessible(player, true);
                if (area == null || registry.overlapsOther(area, id, lot)) return null;
                var ticket = VillageProjects.upgrade(ledger, id);
                if (!ticket.isEmpty()) {
                    if (!MillUpgrade.matchesGuide(lot, building.family(), building.data(), ticket)) return null;
                    var target = WorkshopPlan.read(ticket);
                    if (target.routes() != null && (ticket.contains(KEY) || target.ready(level, lot))) {
                        WorkshopCommission.inherit(player, ticket, id);
                        return new Site(id, lot, target, ticket, ticket.getUUID("Copy"));
                    }
                }
                if (building.stage() < 2) return null;
                var plan = WorkshopPlan.of(building.family(), building.stage(), building.branch(), lot.floorMill());
                return plan.routes() == null ? null : new Site(id, lot, plan, building.data(), null);
            }
            if (!registry.workshop(id).isEmpty()) return null;
            for (var entry : VillageProjects.all(ledger).toList()) {
                var plot = entry.data();
                var ticket = plot.getCompound(Blueprints.PAPER);
                if (!entry.slot().equals(Blueprints.PERSONAL) || !id.equals(CompletedBuilding.idOf(ticket))
                        || !ticket.hasUUID("Copy") || !Blueprints.sameWorld(player, plot)) continue;
                var print = WorkshopPrint.read(ticket);
                if (print == null || !print.lock(player).isEmpty()
                        || ticket.contains(WorkshopDesign.KEY) && !WorkshopDesign.lock(player, ticket).isEmpty()) return null;
                var lot = WorkshopLot.preview(ticket, Blueprints.ground(plot), Blueprints.facing(plot));
                var plan = print.target(lot.floorMill());
                if (plan.routes() == null) return null;
                var area = lot.accessible(player, true);
                if (area == null || registry.overlaps(area)) return null;
                return new Site(id, lot, plan, plot, ticket.getUUID("Copy"));
            }
            return null;
        }
    }

    final Site site;
    final List<Job> jobs;
    final Job job;
    final WorkshopConnections line;
    final WorkshopOrder order;
    final String structure, power;
    final boolean bench, benchFault;
    final CompoundTag state;
    final ServerLevel level;

    static WorkshopSetup read(ServerLevel level, Site site, String choice) {
        var jobs = site.plan.routes().jobs().installed(level, site.lot, site.plan.stage());
        if (jobs.isEmpty()) return null;
        var key = choice == null ? site.state().getString("Job") : choice;
        for (var job : jobs) if (key.isBlank() || job.key().equals(key))
            return new WorkshopSetup(level, site, jobs, job);
        return null;
    }

    private WorkshopSetup(ServerLevel level, Site site, List<Job> jobs, Job job) {
        this.level = level;
        this.site = site;
        this.jobs = jobs;
        this.job = job;
        state = site.state().copy();
        var plan = site.plan;
        var lot = site.lot;
        var source = plan.routes();
        var targets = new ArrayList<>(job.targets());
        var shafts = new HashMap<String, Set<Direction>>();
        String issue = plan.issue(level, lot);
        bench = source.bench().test(level, lot);
        if (bench) {
            var extra = source.extension().apply(level, lot);
            if (extra.isEmpty()) issue = "Check the installed assembly recipe before setup.";
            for (var target : extra) {
                targets.add(target);
                shafts.put(target.key(), source.shafts().apply(lot, target.key()));
            }
        } else if (state.getBoolean("Bench")) issue = "Refit the Clockmaker bench and its connections.";
        structure = issue;
        String drive = structure.isEmpty() ? WorkshopTrial.check(level, lot, plan, false) : structure;
        power = drive.isEmpty() && bench ? WorkshopClockmaker.issue(level, lot) : drive;
        benchFault = drive.isEmpty() && bench && !power.isEmpty();
        line = new WorkshopConnections(level, lot, targets, shafts, state);
        order = new WorkshopOrder(level, lot, source, job);
    }

    boolean trained() { return !line.shape.isEmpty() && line.shape.equals(state.get("Learned")); }
    boolean ready() { return structure.isEmpty() && line.configured() && order.fault.isEmpty()
        && order.change.isEmpty() && state.getCompound("Staged").isEmpty(); }

    String unsafe() {
        if (!structure.isEmpty()) return structure;
        if (!line.fault.isEmpty()) return line.fault;
        if (!order.fault.isEmpty()) return order.fault;
        if (line.busy) return "Finish the partial conduit delivery to its original receiver first.";
        return "";
    }

    boolean allowed(ServerPlayer player) {
        for (var at : job.work()) if (!Blueprints.access(player, at)
                || !Copperline.canUse(player, at, InteractionHand.MAIN_HAND)) return false;
        return line.permitted(player);
    }

    CompoundTag stamp() {
        var tag = new CompoundTag();
        tag.put("Settings", line.snapshot);
        tag.put("Layout", line.shape);
        tag.put("Selectors", order.snapshot);
        tag.put("State", state.copy());
        tag.putString("Jobs", jobs.stream().map(Job::key).toList().toString());
        tag.putLong("Ground", site.lot.ground().asLong());
        tag.putString("Facing", site.lot.forward().getName());
        tag.putString("Branch", site.plan.branch());
        tag.putInt("Stage", site.plan.stage());
        tag.putString("Structure", structure);
        if (!site.installed()) tag.putUUID("Attempt", site.attempt);
        return tag;
    }

    void remember() {
        state.putString("Job", job.key());
        if (bench) state.putBoolean("Bench", true);
        site.save(level, state);
    }

    /** A completed lesson only authorizes the exact set of installed targets. */
    void finish(ServerPlayer player) {
        if (!ready()) return;
        WorkshopCommission.discard(player, site.id, state);
        state.put("Learned", line.shape);
        state.remove("Staged");
        remember();
    }
}
