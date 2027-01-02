package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import static dev.zythis.coppermine.CompanionWork.*;
import static dev.zythis.coppermine.CompanionWork.Status.*;

/** A small, ordered set of physical work sites. Only the active site navigates or changes the world. */
final class CompanionRounds {
    private static final int BATCH = 4;
    private final CompanionGolem golem;
    private final ArrayList<CompanionWork> links = new ArrayList<>();
    private CompanionWork active;
    // Only one forge can be waiting on storage. Keep its roll (including a miss) if the link is removed.
    private MiningSkill.GolemPocket detachedPocket;
    private int cursor, decideAt;
    private boolean running, blocked;

    CompanionRounds(CompanionGolem golem) { this.golem = golem; }
    CompanionWork active() { return active; }
    List<CompanionWork> links() { return List.copyOf(links); }

    void add(CompanionWork job) {
        if (job == null || links.size() >= CompanionGolem.MAX_LINKS
                || links.stream().anyMatch(link -> link.pos.equals(job.pos))) return;
        links.add(job);
        if (active == null) {
            active = job;
            golem.getNavigation().stop();
        }
        decideAt = 0;
    }

    boolean unlink(int index) {
        if (index < 0 || index >= links.size() || !(golem.level() instanceof ServerLevel level)) return false;
        var removed = links.remove(index);
        if (removed.pocket != null) detachedPocket = removed.pocket;
        if (removed == active) {
            removed.idle(level, golem);
            golem.getNavigation().stop();
            active = links.isEmpty() ? null : links.get(index % links.size());
            running = false;
        }
        if (links.isEmpty()) blocked = false;
        cursor = decideAt = 0;
        return true;
    }

    void clear(ServerLevel level) {
        if (active != null) active.idle(level, golem);
        detachedPocket = pendingPocket();
        links.clear();
        active = null;
        cursor = decideAt = 0;
        running = blocked = false;
        golem.getNavigation().stop();
    }

    private MiningSkill.GolemPocket pendingPocket() {
        for (var job : links) if (job.pocket != null) return job.pocket;
        return detachedPocket;
    }

    /** Packed workers lose their links, live workers already serialize linked pockets with their sites. */
    void saveDetachedPocket(CompoundTag workshop, boolean packing) {
        var pocket = packing ? pendingPocket() : detachedPocket;
        if (pocket != null) savePocket(workshop, pocket, golem.registryAccess());
    }

    void loadDetachedPocket(CompoundTag workshop) {
        detachedPocket = loadPocket(workshop, golem.registryAccess());
    }

    /** Keep the old single-site save readable. Packed companions deliberately have no world-space links. */
    void save(CompoundTag data) {
        if (links.isEmpty()) return;
        var saved = new ListTag();
        for (var job : links) saved.add(job.save(golem.registryAccess()));
        data.put("WorkSites", saved);
        data.putInt("WorkingAt", links.indexOf(active));
        data.putBoolean("UnloadPending", blocked);
    }

    void load(CompoundTag data) {
        links.clear();
        active = null;
        running = blocked = false;
        cursor = decideAt = 0;
        var saved = data.getList("WorkSites", Tag.TAG_COMPOUND);
        if (saved.isEmpty()) add(CompanionWork.load(data.getCompound("CompanionWork"), golem.registryAccess()));
        for (int i = 0; i < Math.min(saved.size(), CompanionGolem.MAX_LINKS); i++)
            add(CompanionWork.load(saved.getCompound(i), golem.registryAccess()));
        if (!links.isEmpty()) {
            cursor = Math.clamp(data.getInt("WorkingAt"), 0, links.size() - 1);
            active = links.get(cursor);
            blocked = data.getBoolean("UnloadPending");
        }
    }

    // Reconsider other sites between batches, never halfway through a walk or a hammer stroke.
    void tick(ServerLevel level, ServerPlayer player) {
        if (active == null || player == null || !player.getUUID().equals(golem.operator())) return;
        if (!running && (golem.tickCount < decideAt || !choose(level, player))) return;

        var job = active;
        var status = job.step(golem, level, player);
        if (status.ends()) {
            remove(player, job, status);
            return;
        }

        if (status == TRAVELLING) return;
        if ((status == WORKING || status == CRANKING) && job.batch < BATCH) return;
        if (status == DELIVERING) {
            blocked = false;
            for (var link : links) if (link.pocket != null) link.recovery = link.retryAt = 0;
            if (job.batch < BATCH) return;
        }
        if (status == TENDING && job.batch < BATCH) return;
        if (status == CARGO_FULL) {
            blocked = true;
            // While we visit other sites, retryAt replaces the single forge's per-tick recovery countdown.
            boolean justBlocked = job.site == POT || job.recovery == 20;
            if (links.size() > 1) job.recovery = 0;
            if (justBlocked && golem.compressing() && CompanionLogistics.compress(golem.workshop())) {
                blocked = false;
                job.recovery = 0;
            }
        }
        // A lone crank is continuous duty: keep turning without a decision pause between batches (#398).
        if (links.size() == 1 && job.site == CRANK && status == CRANKING) {
            job.batch = 0;
            return;
        }
        // A lone forge must respond immediately when its tool is replaced or storage becomes available.
        if (links.size() == 1 && job.site == COBBLEFORGE && status != UNLOADED && status != FORBIDDEN) {
            job.batch = 0;
            if (status == WORKING && job.pocket == null) blocked = false;
            return;
        }
        if (job.site == COBBLEFORGE && status == WORKING) blocked = false;
        if (status == TABLE_FULL || status == NO_TOOL || status == WORN_TOOL || status == UNLOADED
                || status == CARGO_FULL || status == WAITING || status == NEEDS_GARDENER || status == OWNER_AWAY || status == FORBIDDEN)
            job.retryAt = golem.tickCount + (status == TABLE_FULL ? 100 : 20);
        else if (job.site == POT) job.retryAt = golem.tickCount + 20;
        cursor = (links.indexOf(job) + 1) % links.size();
        running = false;
        decideAt = 0;
    }

    /** Whichever of two links comes first in round order, starting at the cursor. */
    private CompanionWork before(CompanionWork a, CompanionWork b) {
        int n = links.size();
        return Math.floorMod(links.indexOf(a) - cursor, n) <= Math.floorMod(links.indexOf(b) - cursor, n) ? a : b;
    }

    private void remove(ServerPlayer player, CompanionWork job, Status status) {
        unlink(links.indexOf(job));
        if (player instanceof GolemOperator) return;
        Copperline.say(player, links.isEmpty() ? CompanionWork.ending(status, golem, job)
                : "Removed " + job.where() + " from " + golem.getDisplayName().getString()
                + "’s round. " + links.size() + " links remain.");
    }

    private boolean choose(ServerLevel level, ServerPlayer player) {
        var kit = golem.workshop();
        boolean deliver = blocked || kit.production.outputBlocked();
        CompanionWork pot = null, table = null, forge = null, crank = null, held = null;
        Status waiting = WAITING;
        for (int i = 0; i < links.size(); i++) {
            var job = links.get((cursor + i) % links.size());
            if (!job.dimension.equals(level.dimension())) {
                remove(player, job, ELSEWHERE);
                return false;
            }
            if (job.pocket != null) held = job;
            if (!GolemOperator.ticking(level, job.pos)) {
                job.status = waiting = UNLOADED;
                continue;
            }
            if (!job.site.accepts(level, job.pos)) {
                remove(player, job, GONE);
                return false;
            }
            if (job.retryAt > golem.tickCount) {
                if (job.status != PAUSED) waiting = job.status;
                continue;
            }
            if (job.site == COBBLEFORGE) {
                if (forge == null) forge = job;
            } else if (job.site == TABLE) {
                if (table == null) table = job;
            } else if (job.site == POT) {
                if (!kit.hasProfession(CompanionWorkshop.GARDENER)) waiting = NEEDS_GARDENER;
                else if (pot == null && level.getBlockEntity(job.pos) instanceof GardenPotEntity target
                        && golem.field.potNeedsWork(target)) pot = job;
            } else if (job.site == CRANK) {
                if (crank == null) crank = job;
            }
        }
        // Don't spend the same dry-streak guarantee twice while a finished stroke waits in another chunk.
        if (held != null) forge = held.retryAt <= golem.tickCount && GolemOperator.ticking(level, held.pos) ? held : null;
        if (table != null && !deliver) deliver = CompanionLogistics.needsRoom(kit);
        // A forge and a crank are both steady work. Take whichever comes first after the last site, so they alternate.
        var steady = forge == null ? crank : crank == null ? forge : before(forge, crank);
        var next = table != null && deliver ? table : pot != null ? pot : steady;
        if (next == null) {
            golem.getNavigation().stop();
            active.status = waiting;
            decideAt = golem.tickCount + 20;
            return false;
        }
        if (active != next) {
            active.crack(level, golem, -1);
            golem.getNavigation().stop();
            active = next;
        }
        if (active.site == COBBLEFORGE && active.pocket == null && detachedPocket != null) {
            active.pocket = detachedPocket;
            detachedPocket = null;
        }
        active.batch = 0;
        running = true;
        return true;
    }
}
