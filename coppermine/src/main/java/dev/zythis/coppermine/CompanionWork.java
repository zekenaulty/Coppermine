package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import com.simibubi.create.content.kinetics.crank.ValveHandleBlockEntity;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.phys.Vec3;

/**
 * Block work an owner hands a companion with the Omni-Tool: Shift-use the companion to select it, then Shift-use the
 * target. Each kind of target is a {@link Site} on the companion’s round. A job never reserves its
 * target, never loads a chunk, and stores nothing it cannot fit.
 */
final class CompanionWork {
    /** Maximum distance between linked blocks at assignment. */
    static final int RANGE = 24;
    static final int SELECTION_TICKS = 600;
    /** A companion works at half a player's pace with the same tool, before its tool level and Mining practice. */
    static final float PACE = .5f;
    /** At most one hammer blow for each this many ticks of a stroke (#288), and one to four blows a stroke. */
    static final int BLOW_TICKS = 12, MAX_BLOWS = 4;
    private static final double REACH = 2.6;
    /** Decisions (every 10 ticks) without getting closer before the companion gives up and follows its owner again. */
    private static final int GIVE_UP = 30;

    enum Status {
        TRAVELLING("Walking to work"), WORKING("Working"), UNLOADED("Waiting for the area to load"),
        NO_TOOL("Needs an Omni-Tool"), WORN_TOOL("Omni-Tool worn out"), CARGO_FULL("Storage full"), PAUSED("Paused"),
        WAITING("Waiting for work"), DELIVERING("Unloading supplies"), NEEDS_GARDENER("Needs a Gardener"),
        TABLE_FULL("Cannot unload"), TENDING("Tending pot"), OWNER_AWAY("Waiting for owner’s return"),
        CRANKING("Turning the crank"),
        GONE(null), UNREACHABLE(null), FORBIDDEN(null), ELSEWHERE(null);
        final String label;
        Status(String label) { this.label = label; }
        boolean ends() { return label == null; }
    }

    /** One kind of target. */
    interface Site {
        String id();
        String label();
        boolean accepts(ServerLevel level, BlockPos pos);
        /** Called every tick while the companion is within reach of its valid, loaded target. */
        Status work(CompanionGolem golem, ServerLevel level, CompanionWork job, ServerPlayer owner);
    }

    static final Site COBBLEFORGE = new Site() {
        public String id() { return "cobbleforge"; }
        public String label() { return "Cobbleforge"; }
        public boolean accepts(ServerLevel level, BlockPos pos) {
            return level.getBlockState(pos).is(StartContent.COBBLEFORGE.get())
                    && level.getBlockEntity(pos) instanceof CobbleforgeEntity;
        }
        public Status work(CompanionGolem golem, ServerLevel level, CompanionWork job, ServerPlayer owner) {
            var kit = golem.workshop();
            var tool = kit.tool();
            if (!OmniTool.is(tool)) return Status.NO_TOOL;
            var state = level.getBlockState(job.pos);
            if (OmniTool.broken(tool) || !tool.isCorrectToolForDrops(state)) return Status.WORN_TOOL;
            if (job.recovery > 0) { job.recovery--; return job.status == Status.CARGO_FULL ? Status.CARGO_FULL : Status.WORKING; }
            float hardness = state.getDestroySpeed(level, job.pos);
            float rate = hardness <= 0 ? 1 : tool.getDestroySpeed(state) / hardness / 30 * PACE * bonus(golem, tool);
            job.progress += rate;
            // Each blow starts early enough to land as the stroke reaches its next beat; the last lands as it breaks.
            int blows = blows(rate);
            if (blowDue(job.progress, rate, job.struck, blows)) {
                job.struck++;
                golem.swing(InteractionHand.MAIN_HAND);
            }
            if (job.progress < 1) { job.crack(level, golem, (int) (job.progress * 10)); return Status.WORKING; }
            if (!(level.getBlockEntity(job.pos) instanceof CobbleforgeEntity forge)) return Status.GONE;
            if (owner.level() == level && !IntegrationContent.mayModify(owner, job.pos, InteractionHand.MAIN_HAND))
                return Status.FORBIDDEN;
            boolean[] honed = {false};
            // An unpaid roll may outlive its profile or operator. Recheck it without another random draw.
            job.pocket = job.pocket == null
                    ? MiningSkill.golemPocket(kit.skills, golem.getRandom(), tool, state, owner)
                    : MiningSkill.heldPocket(job.pocket, kit.skills, owner);
            var pocket = job.pocket;
            if (!forge.companionCut(level, golem, tool, owner, cut -> kit.store(pocket.with(cut)), () -> honed[0] = true)) {
                // Hold the finished stroke, and any pocket it found, until there is room; check again each second.
                job.progress = 1;
                job.recovery = 20;
                job.crack(level, golem, -1);
                return Status.CARGO_FULL;
            }
            // The same wear and per-cut experience a player's Omni-Tool takes here, plus the forge's honing payout.
            var used = OmniTool.golemUse(tool, level, OmniTool.Function.MINING, 1);
            if (honed[0]) OmniTool.grant(used, OmniTool.Function.MINING, 1, null, level.random);
            kit.gear.setStackInSlot(CompanionWorkshop.TOOL, used);
            job.pocket = null;
            pocket.commit(kit.skills);
            job.batch++;
            if (pocket.found()) Copperline.ring(level, job.pos, 1.15f);
            kit.skills.award(GolemSkills.Discipline.MINING, 1);
            level.levelEvent(LevelEvent.PARTICLES_DESTROY_BLOCK, job.pos, Block.getId(state));
            job.progress = 0;
            job.struck = 0;
            job.recovery = 5;
            job.crack(level, golem, -1);
            return Status.WORKING;
        }
    };

    static final Site POT = new Site() {
        public String id() { return "pot"; }
        public String label() { return "Garden Pot"; }
        public boolean accepts(ServerLevel level, BlockPos pos) {
            return level.getBlockEntity(pos) instanceof GardenPotEntity;
        }
        public Status work(CompanionGolem golem, ServerLevel level, CompanionWork job, ServerPlayer owner) {
            if (!golem.workshop().hasProfession(CompanionWorkshop.GARDENER)) return Status.NEEDS_GARDENER;
            if (!(level.getBlockEntity(job.pos) instanceof GardenPotEntity pot)) return Status.GONE;
            if (!golem.field.workPot(owner, level, pot))
                return golem.field.blocked() ? Status.CARGO_FULL : Status.WAITING;
            job.batch++;
            return Status.TENDING;
        }
    };

    static ProjectTableEntity destination(ServerLevel level, BlockPos pos) {
        return switch (level.getBlockEntity(pos)) {
            case ProjectTableEntity table -> table;
            case AdvancedRefineryEntity plant -> plant.table();
            case null, default -> null;
        };
    }

    static final Site TABLE = new Site() {
        public String id() { return "table"; }
        public String label() { return "Supplies"; }
        public boolean accepts(ServerLevel level, BlockPos pos) { return destination(level, pos) != null; }
        public Status work(CompanionGolem golem, ServerLevel level, CompanionWork job, ServerPlayer owner) {
            var table = destination(level, job.pos);
            if (table == null) return Status.GONE;
            if (!CompanionLogistics.accepts(table)) return Status.FORBIDDEN;
            if (!CompanionLogistics.unload(golem.workshop(), table))
                return job.batch > 0 ? Status.WAITING : Status.TABLE_FULL;
            job.batch++;
            return Status.DELIVERING;
        }
    };

    /** Valve handles turn by set angles and stop; only a plain Hand Crank is a rotation source to keep turning. */
    static HandCrankBlockEntity crank(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof HandCrankBlockEntity crank && !(crank instanceof ValveHandleBlockEntity) ? crank : null;
    }

    /**
     * A Create Hand Crank turned by hand (#398). The companion uses Create's own turn, in whichever direction the crank
     * was last turned, so speed, direction and stress follow Create's rules. Create stops a crank ten ticks after its
     * last turn, so walking away, recall, packing, a lost claim or unloading stops it with nothing left running. Owner
     * practice is awarded only for a player's own click, never for a companion's turning.
     */
    static final Site CRANK = new Site() {
        public String id() { return "crank"; }
        public String label() { return "Hand Crank"; }
        public boolean accepts(ServerLevel level, BlockPos pos) { return crank(level, pos) != null; }
        public Status work(CompanionGolem golem, ServerLevel level, CompanionWork job, ServerPlayer owner) {
            var crank = crank(level, job.pos);
            if (crank == null) return Status.GONE;
            crank.turn(crank.backwards);
            if (golem.tickCount % 10 == 0) golem.swing(InteractionHand.MAIN_HAND);
            // One unit of work for each second of turning, so a round reconsiders other sites between batches.
            if (golem.tickCount % 20 == 0) job.batch++;
            return Status.CRANKING;
        }
    };

    static final List<Site> SITES = List.of(COBBLEFORGE, POT, TABLE, CRANK);

    /** Hammer blows in a stroke that gains {@code rate} a tick: one for each {@link #BLOW_TICKS} ticks it takes. */
    static int blows(float rate) {
        return rate <= 0 ? 1 : Math.clamp((int) (1 / rate / BLOW_TICKS), 1, MAX_BLOWS);
    }

    /**
     * Whether the next of {@code blows} blows starts now: a blow takes {@link CompanionGolem#IMPACT_TICKS} to land, so
     * it starts that long before the stroke reaches its beat. Blow {@code n} lands at {@code n / blows} of the stroke.
     */
    static boolean blowDue(float progress, float rate, int struck, int blows) {
        return struck < blows && progress + CompanionGolem.IMPACT_TICKS * rate >= (struck + 1f) / blows;
    }

    /**
     * The companion's mining speed factor: the tool's golem bonus, its Mining discipline and its bought Quarry Rhythm
     * add together, as a player's Quarry Rhythm adds to their own break speed.
     */
    static float bonus(CompanionGolem golem, net.minecraft.world.item.ItemStack tool) {
        var skills = golem.workshop().skills;
        return (float) (1 + OmniTool.golemBonus(tool, OmniTool.Function.MINING)
                + skills.speedBonus(GolemSkills.Discipline.MINING) + skills.talent("mining_rhythm"));
    }

    static Site site(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        for (var site : SITES) if (site.accepts(level, pos)) return site;
        return null;
    }

    final Site site;
    final ResourceKey<Level> dimension;
    final BlockPos pos;
    Status status = Status.TRAVELLING;
    float progress;
    /** Hammer blows started in this stroke (#288). */
    int struck;
    int recovery;
    int batch, retryAt;
    private int nextNotice;
    /** The rolled pocket of a stroke held for room. The roll travels with the job until delivery. */
    MiningSkill.GolemPocket pocket;
    private int crack = -1, stuck;
    private double best = Double.MAX_VALUE;
    private BlockPos cell;

    CompanionWork(Site site, ResourceKey<Level> dimension, BlockPos pos) {
        this.site = site;
        this.dimension = dimension;
        this.pos = pos.immutable();
    }

    String where() { return site.label() + " at " + pos.getX() + " " + pos.getY() + " " + pos.getZ(); }

    /** One server tick of the assigned work. Returns the new status; a status that {@link Status#ends} ends the job. */
    Status step(CompanionGolem golem, ServerLevel level, ServerPlayer owner) {
        Status next;
        if (!level.dimension().equals(dimension)) next = Status.ELSEWHERE;
        else if (!level.isLoaded(pos)) next = Status.UNLOADED;
        else if (!site.accepts(level, pos)) next = Status.GONE;
        else if (owner == null || !owner.getUUID().equals(golem.operator())) next = Status.FORBIDDEN;
        // The claim API takes its world from the player. Never authorize a delivery against another dimension.
        else if (site != COBBLEFORGE && owner.level() != level) next = Status.OWNER_AWAY;
        else if (owner.level() == level && accessDue(golem)
                && !IntegrationContent.mayModify(owner, pos, InteractionHand.MAIN_HAND)) next = Status.FORBIDDEN;
        else if (inReach(golem, level)) {
            golem.getNavigation().stop();
            golem.getLookControl().setLookAt(Vec3.atCenterOf(pos));
            stuck = 0;
            best = Double.MAX_VALUE;
            next = site.work(golem, level, this, owner);
        } else next = travel(golem, level);
        if (next != Status.WORKING && next != Status.CARGO_FULL) crack(level, golem, -1);
        if (next == Status.TRAVELLING && pocket == null) { progress = 0; struck = 0; }
        if (next != status && owner != null && !next.ends() && golem.tickCount >= nextNotice) notice(owner, golem, next);
        status = next;
        return next;
    }

    /**
     * Short visits check claims every tick. Steady work checks every five seconds: a forge as each cut lands, and a
     * crank also as it starts turning, so it never turns a crank the owner may not use.
     */
    private boolean accessDue(CompanionGolem golem) {
        if (site == COBBLEFORGE) return golem.tickCount % 100 == 0;
        return site != CRANK || status != Status.CRANKING || golem.tickCount % 100 == 0;
    }

    private Status travel(CompanionGolem golem, ServerLevel level) {
        if (golem.tickCount % 10 != 0) return Status.TRAVELLING;
        var here = golem.blockPosition();
        if (!level.hasChunksAt(here.offset(-25, -1, -25), here.offset(25, 1, 25))) {
            golem.getNavigation().stop();
            return Status.UNLOADED;
        }
        double distance = golem.position().distanceToSqr(Vec3.atCenterOf(pos));
        if (distance < best - .0625) { best = distance; stuck = 0; } else stuck++;
        // A golem can finish the previous site on its far side, up to REACH beyond that link.
        var target = golem.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) <= (RANGE + REACH) * (RANGE + REACH)
                ? stand(level, golem) : null;
        if (target == null) stuck += 2;
        else if (!target.equals(cell) || golem.getNavigation().isDone()) {
            cell = target;
            var path = golem.getNavigation().createPath(target, 0);
            // The native search spans 16 blocks. Follow a partial path only when it advances us,
            // then search again from there without widening the loaded-chunk guard.
            if (path == null || !path.canReach() && (path.getEndNode() == null
                    || path.getEndNode().asBlockPos().distSqr(target) >= here.distSqr(target))) stuck += 2;
            else golem.getNavigation().moveTo(path, 1.15);
        }
        return stuck >= GIVE_UP ? Status.UNREACHABLE : Status.TRAVELLING;
    }

    boolean inReach(CompanionGolem golem, ServerLevel level) {
        var center = Vec3.atCenterOf(pos);
        return golem.getEyePosition().distanceToSqr(center) <= REACH * REACH && golem.sees(level, center, pos);
    }

    /** The nearest cell beside (or on top of) the target where the companion can stand and reach it. */
    private BlockPos stand(ServerLevel level, CompanionGolem golem) {
        BlockPos nearest = null;
        double closest = Double.MAX_VALUE;
        for (var side : Direction.values()) {
            if (side == Direction.DOWN) continue;
            for (int rise = 0; rise <= (side == Direction.UP ? 0 : 1); rise++) {
                var at = pos.relative(side).above(rise);
                if (!standable(level, at)) continue;
                double d = golem.position().distanceToSqr(Vec3.atBottomCenterOf(at));
                if (d < closest) { closest = d; nearest = at; }
            }
        }
        return nearest;
    }

    private static boolean standable(ServerLevel level, BlockPos at) {
        if (!level.isLoaded(at) || level.isOutsideBuildHeight(at)) return false;
        var state = level.getBlockState(at);
        var floor = at.below();
        return state.getCollisionShape(level, at).isEmpty() && state.getFluidState().isEmpty()
                && !state.is(net.minecraft.tags.BlockTags.FIRE)
                && level.getBlockState(floor).isFaceSturdy(level, floor, Direction.UP);
    }

    void crack(ServerLevel level, CompanionGolem golem, int stage) {
        if (stage == crack) return;
        crack = stage;
        level.destroyBlockProgress(golem.getId(), pos, stage);
    }

    /** Stop showing work without forgetting it, for an absent owner or an open menu. */
    void idle(ServerLevel level, CompanionGolem golem) {
        crack(level, golem, -1);
        status = Status.PAUSED;
    }

    private void notice(ServerPlayer owner, CompanionGolem golem, Status next) {
        var name = golem.getDisplayName().getString();
        String text = switch (next) {
            case NO_TOOL -> name + " needs an Omni-Tool fitted to work the " + where() + ".";
            case WORN_TOOL -> name + "'s Omni-Tool is worn out. Mend it, or leave its core material in the companion's cargo"
                    + (golem.workshop().table() == null ? "." : " or workshop supplies.");
            case CARGO_FULL -> name + (golem.workshop().table() == null ? "'s cargo is full" : "'s workshop supplies and cargo are full")
                    + ". It will keep working the " + where() + " when there is room.";
            default -> null;
        };
        if (text != null) {
            nextNotice = golem.tickCount + 200;
            Copperline.say(owner, text);
        }
    }

    static String ending(Status status, CompanionGolem golem, CompanionWork job) {
        var name = golem.getDisplayName().getString();
        return switch (status) {
            case GONE -> "The " + job.where() + " is gone. " + name + " is following you again.";
            case UNREACHABLE -> name + " could not reach the " + job.where() + " and is following you again.";
            case FORBIDDEN -> name + " may no longer work the " + job.where() + " and is following you again.";
            case ELSEWHERE -> name + " left the " + job.site.label() + "'s dimension and stopped working.";
            default -> name + " stopped working.";
        };
    }

    CompoundTag save(net.minecraft.core.HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putString("Site", site.id());
        tag.putString("Dimension", dimension.location().toString());
        tag.putLong("Pos", pos.asLong());
        if (pocket != null) savePocket(tag, pocket, registries);
        return tag;
    }

    static void savePocket(CompoundTag tag, MiningSkill.GolemPocket pocket, net.minecraft.core.HolderLookup.Provider registries) {
        tag.put("Pocket", pocket.gift().saveOptional(registries));
        tag.putBoolean("Found", pocket.ledger().found());
        tag.putInt("Dry", pocket.ledger().dry());
    }

    static MiningSkill.GolemPocket loadPocket(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        if (!tag.contains("Pocket")) return null;
        return new MiningSkill.GolemPocket(
                net.minecraft.world.item.ItemStack.parseOptional(registries, tag.getCompound("Pocket")),
                new GolemSkills.Ledger(tag.getBoolean("Found"), Math.max(0, tag.getInt("Dry"))));
    }

    static CompanionWork load(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        if (!tag.contains("Pos", net.minecraft.nbt.Tag.TAG_LONG)) return null;
        var id = ResourceLocation.tryParse(tag.getString("Dimension"));
        if (id == null) return null;
        for (var site : SITES)
            if (site.id().equals(tag.getString("Site"))) {
                var job = new CompanionWork(site, ResourceKey.create(Registries.DIMENSION, id), BlockPos.of(tag.getLong("Pos")));
                if (site == COBBLEFORGE) job.pocket = loadPocket(tag, registries);
                if (job.pocket != null) job.progress = 1;
                return job;
            }
        return null;
    }

    // ---------------- selection ----------------

    private record Selection(WeakReference<CompanionGolem> golem, long until) {}
    private static final Map<UUID, Selection> SELECTED = new HashMap<>();

    static CompanionGolem selected(ServerPlayer owner) {
        var selection = SELECTED.get(owner.getUUID());
        if (selection == null) return null;
        var golem = selection.golem().get();
        if (golem == null || selection.until() < owner.server.getTickCount() || golem.isRemoved() || !golem.isAlive()
                || !owner.getUUID().equals(golem.operator())) {
            SELECTED.remove(owner.getUUID());
            return null;
        }
        return golem;
    }

    private static void choose(ServerPlayer owner, CompanionGolem golem) {
        var previous = selected(owner);
        if (previous != null && previous != golem) previous.removeEffect(MobEffects.GLOWING);
        SELECTED.values().removeIf(s -> s.until() < owner.server.getTickCount() || s.golem().get() == null);
        SELECTED.put(owner.getUUID(), new Selection(new WeakReference<>(golem), owner.server.getTickCount() + SELECTION_TICKS));
        golem.addEffect(new MobEffectInstance(MobEffects.GLOWING, SELECTION_TICKS, 0, false, false));
    }

    static void cancelSelection(CompanionGolem golem) {
        var selection = SELECTED.get(golem.operator());
        if (selection != null && selection.golem().get() == golem) {
            SELECTED.remove(golem.operator());
            golem.removeEffect(MobEffects.GLOWING);
        }
    }

    /** Shift-use with an Omni-Tool on the owner's own companion: select it for another link, or cancel. */
    static void select(ServerPlayer owner, CompanionGolem golem) {
        var name = golem.getDisplayName().getString();
        if (!owner.getUUID().equals(golem.operator()) || !golem.canUseWorkshop(owner)) return;
        if (selected(owner) == golem) {
            cancelSelection(golem);
            Copperline.say(owner, name + " is no longer selected.");
        } else if (!OmniTool.is(golem.workshop().tool())) {
            Copperline.say(owner, name + " has no Omni-Tool fitted. Use one on it without Shift to fit it, then Shift-use"
                    + " your Omni-Tool on it to select it for work.");
        } else {
            choose(owner, golem);
            Copperline.say(owner, "Selected " + name + ". Shift-use a pot, Cobbleforge, Hand Crank, Project Table or Advanced Refinery within "
                    + RANGE + " blocks to link it. Shift-use " + name + " again to cancel.");
        }
    }

    /** Shift-use with an Omni-Tool on a block while a companion is selected. PASS (changing nothing) otherwise. */
    static InteractionResult assign(UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer owner) || !owner.isShiftKeyDown()) return InteractionResult.PASS;
        var golem = selected(owner);
        if (golem == null) return InteractionResult.PASS;
        var level = owner.serverLevel();
        var pos = context.getClickedPos();
        var name = golem.getDisplayName().getString();
        if (!level.isLoaded(pos)) return InteractionResult.CONSUME;
        var site = site(level, pos);
        if (site == null) {
            Copperline.say(owner, name + " cannot work " + level.getBlockState(pos).getBlock().getName().getString()
                    + ". Choose a pot, Cobbleforge, Hand Crank, Project Table or Advanced Refinery.");
        } else if (!IntegrationContent.mayModify(owner, pos, context.getHand())) {
            Copperline.say(owner, "You cannot put a companion to work here.");
        } else if (golem.level() != level || !pos.closerThan(golem.blockPosition(), RANGE)) {
            Copperline.say(owner, "That " + site.label() + " is too far from " + name + ". Bring it within " + RANGE + " blocks.");
        } else if (!OmniTool.is(golem.workshop().tool())) {
            Copperline.say(owner, name + " has no Omni-Tool fitted. Use one on it without Shift to fit it.");
        } else if (site == TABLE && !CompanionLogistics.accepts(destination(level, pos))) {
            Copperline.say(owner, "Choose an unlocked, placed table or refinery.");
        } else if (golem.links().stream().anyMatch(job -> job.pos.equals(pos))) {
            cancelSelection(golem);
            Copperline.say(owner, "Already linked. Remove links in " + name + "’s controls.");
        } else if (golem.links().size() >= CompanionGolem.MAX_LINKS) {
            Copperline.say(owner, "All " + CompanionGolem.MAX_LINKS + " links are in use. Remove one in " + name + "’s controls.");
        } else if (golem.links().stream().anyMatch(job -> !pos.closerThan(job.pos, RANGE))) {
            Copperline.say(owner, "Keep all work sites within " + RANGE + " blocks of one another.");
        } else if (golem.rotorFlying()) {
            Copperline.say(owner, "Land " + name + " before giving it work.");
        } else {
            cancelSelection(golem);
            var job = new CompanionWork(site, level.dimension(), pos);
            golem.assign(job);
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, pos.getX() + .5, pos.getY() + 1.1, pos.getZ() + .5, 6, .3, .1, .3, 0);
            var hint = site == POT && !golem.workshop().hasProfession(CompanionWorkshop.GARDENER)
                    ? " Fit a Gardener to tend pots." : "";
            Copperline.say(owner, "Linked " + job.where() + " (" + golem.links().size() + "/" + CompanionGolem.MAX_LINKS
                    + ")." + hint + " Shift-use " + name + " again to add a site. Pick a mode to recall.");
            if (site == COBBLEFORGE) Copperline.say(owner, MiningSkill.companionInfo(golem.workshop().skills, owner));
        }
        return InteractionResult.CONSUME;
    }
}
