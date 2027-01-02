package dev.zythis.coppermine;

import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.ExplosionDamageCalculator;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.entity.PartEntity;
import org.joml.Vector3f;

/**
 * A finite, nonrecoverable round using Minecraft's swept projectile collision and damage rules. Its round decides the
 * damage added to the pistol's own and any effect on impact. A solar beam is the same shot, straight, fast and short-lived.
 *
 * <p>A {@link ClockworkShotgun} fires the same entity as a shell. It joins the world like any shot, so launch snapshots
 * and practice work unchanged, then resolves at once: {@link #scatter pellets} or a {@link #burst blast} close to the
 * muzzle. Its slugs fly as ordinary shots with a shorter {@link #limitRange reach}.
 */
public final class FlintlockShot extends ThrowableItemProjectile {
    public static final float SPEED = 3.8f, BEAM_SPEED = 12f;
    public static final double MAX_RANGE = 96, BEAM_RANGE = 144;
    /** Targets one piercing round passes through. */
    public static final int PIERCE = 3;
    /** Hostiles one shock round arcs to, how far, and the share of damage each takes. */
    public static final int ARCS = 2;
    public static final double ARC_RANGE = 5;
    public static final float ARC_SHARE = .5f, BLAST_POWER = 1.6f;
    /** How far a pellet's line reaches into a creature's box beyond its edge, as for any native projectile. */
    public static final float PELLET_MARGIN = .1f;
    /** Minecraft's own margin for a projectile in flight, and how far past a boss's first part its line is followed. */
    private static final double SWEEP_MARGIN = .3, AIM_DEPTH = 8;
    private static final int MAX_AGE = 60, BEAM_AGE = 15;
    private static final DustParticleOptions BEAM = new DustParticleOptions(new Vector3f(1f, .86f, .38f), 1.1f);
    /** A shotgun's ray: fine enough to tell six apart from behind the gun, and starting clear of the shooter's eyes. */
    private static final DustParticleOptions RAY = new DustParticleOptions(new Vector3f(1f, .86f, .38f), .35f);
    private static final double RAY_START = 2, RAY_STEP = .6;
    private float damage = 12;
    private FlintlockRound round = FlintlockRound.IRON;
    private UUID pistol;
    private boolean trainingShot;
    private boolean spent;
    private boolean trained;
    private final Set<Integer> pierced = new HashSet<>();
    private int age;
    private double travelled;
    /** A shotgun slug's shorter reach, or 0 for the round's own. */
    private double reach;

    public FlintlockShot(EntityType<? extends FlintlockShot> type, Level level) { super(type, level); }

    /** An iron round from this pistol. */
    public FlintlockShot(Level level, Player owner, ItemStack weapon) { this(level, owner, weapon, FlintlockRound.IRON); }

    public FlintlockShot(Level level, Player owner, ItemStack weapon, FlintlockRound round) {
        super(FlintlockContent.SHOT.get(), owner, level);
        this.round = round == null ? FlintlockRound.IRON : round;
        pistol = PistolProgression.identify(weapon);
        damage = Math.max(1, PistolProgression.damage(weapon) + this.round.bonus);
        trainingShot = owner instanceof ServerPlayer && !(owner instanceof FakePlayer)
            && !owner.getAbilities().instabuild && !owner.isSpectator();
        setItem(this.round.stack());
    }

    /** Read-only provenance for shared ranged practice; the intrinsic item rank is credited separately. */
    public boolean trainingShot() { return trainingShot; }

    public UUID pistolIdentity() { return pistol; }

    public FlintlockRound round() { return round; }

    public float damage() { return damage; }

    private boolean beam() { return round != null && round.laser(); }

    private double range() { return reach > 0 ? reach : beam() ? BEAM_RANGE : MAX_RANGE; }

    /** Limits this shot to a shotgun's reach. */
    void limitRange(double blocks) { reach = Math.clamp(blocks, 1, MAX_RANGE); }

    private int maxAge() { return beam() ? BEAM_AGE : MAX_AGE; }

    @Override protected Item getDefaultItem() { return Items.IRON_NUGGET; }

    @Override protected double getDefaultGravity() { return beam() ? 0 : .02; }

    @Override public void tick() {
        if (spent || age >= maxAge() || travelled >= range()) {
            if (!level().isClientSide) discard();
            return;
        }
        var before = position();
        var motion = getDeltaMovement();
        double remaining = range() - travelled;
        if (motion.length() > remaining) setDeltaMovement(motion.scale(remaining / motion.length()));
        if (age == 0 && travelled == 0 && !level().isClientSide && touching(before) instanceof Entity part) {
            hitTargetOrDeflectSelf(new EntityHitResult(part, before));
            if (isRemoved()) return;
        }
        if (round.effect == FlintlockRound.Effect.PIERCING) {
            Vec3 end = before;
            for (int i = 0; i < PIERCE && !spent && !isRemoved(); i++) {
                var hit = ProjectileUtil.getHitResultOnMoveVector(this, this::canHitEntity);
                if (hit.getType() != HitResult.Type.ENTITY) break;
                int beforePierced = pierced.size();
                end = hit.getLocation();
                hitTargetOrDeflectSelf(hit);
                if (pierced.size() == beforePierced) break;
            }
            if (isRemoved()) {
                trail(before, end);
                return;
            }
        }
        super.tick();
        trail(before, position());
        if (isRemoved()) return;
        age++;
        travelled += before.distanceTo(position());
        if (!level().isClientSide && (age >= maxAge() || travelled >= range())) discard();
    }

    /** Beams, tracers and incendiaries leave a visible line behind them. */
    private void trail(Vec3 from, Vec3 to) {
        if (!(level() instanceof ServerLevel server)) return;
        ParticleOptions particle = switch (round.effect) {
            case LASER -> BEAM;
            case TRACER -> ParticleTypes.GLOW;
            case FIRE -> ParticleTypes.SMALL_FLAME;
            case FROST -> ParticleTypes.SNOWFLAKE;
            case SHOCK -> ParticleTypes.ELECTRIC_SPARK;
            default -> null;
        };
        if (particle == null) return;
        dots(server, particle, from, to, 0, round.laser() ? .35 : 1);
    }

    private static void dots(ServerLevel server, ParticleOptions particle, Vec3 from, Vec3 to, double start, double step) {
        double length = from.distanceTo(to);
        for (double d = start; d <= length; d += step) {
            var at = from.lerp(to, length == 0 ? 0 : d / length);
            server.sendParticles(particle, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }

    /** The creature a hit belongs to: itself, or the whole boss behind one of its parts. Null for anything else. */
    static LivingEntity creature(Entity hit) {
        if (hit instanceof PartEntity<?> part) return part.getParent() instanceof LivingEntity parent ? parent : null;
        return hit instanceof LivingEntity living ? living : null;
    }

    /** A boss's parts share one place among the targets a round has passed. */
    private static int targetId(Entity hit) { return hit instanceof PartEntity<?> part ? part.getParent().getId() : hit.getId(); }

    private static double volume(AABB box) { return box.getXsize() * box.getYsize() * box.getZsize(); }

    /** The smallest boss part this shot starts inside. Minecraft's sweep only sees boxes a shot enters from outside. */
    private Entity touching(Vec3 at) {
        Entity found = null;
        for (var part : level().getEntities(this, new AABB(at, at), e -> e instanceof PartEntity<?> && canHitEntity(e)))
            if (found == null || volume(part.getBoundingBox()) < volume(found.getBoundingBox())) found = part;
        return found;
    }

    /**
     * The part of a boss a line through {@code hit} was aimed at. A boss's boxes overlap: a dragon's head lies inside its
     * larger neck, which would otherwise shield it from most sides. The smallest part the line enters within the part it
     * met first takes the hit. Cover between the two still stops it.
     */
    private Entity aimed(Entity hit, Vec3 from, Vec3 to, double margin) {
        if (!(hit instanceof PartEntity<?> first) || first.getParent().getParts() == null) return hit;
        var outer = hit.getBoundingBox().inflate(margin + 1e-4);
        var best = hit;
        for (var part : first.getParent().getParts()) {
            if (part == hit || volume(part.getBoundingBox()) >= volume(best.getBoundingBox())) continue;
            var box = part.getBoundingBox().inflate(margin);
            var entry = box.contains(from) ? from : box.clip(from, to).orElse(null);
            if (entry == null || !outer.contains(entry)) continue;
            if (level().clip(new ClipContext(from, entry, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() == HitResult.Type.MISS)
                best = part;
        }
        return best;
    }

    @Override protected boolean canHitEntity(Entity target) {
        if (target == getOwner() || pierced.contains(targetId(target)) || !super.canHitEntity(target)) return false;
        if (getOwner() instanceof Player shooter && target instanceof Player other) {
            if (!shooter.canHarmPlayer(other)) return false;
            if (shooter instanceof ServerPlayer server && !server.server.isPvpAllowed()) return false;
        }
        return true;
    }

    @Override protected void onHitEntity(EntityHitResult hit) {
        if (level().isClientSide || spent) return;
        var target = aimed(hit.getEntity(), position(), position().add(getDeltaMovement().normalize().scale(AIM_DEPTH)), SWEEP_MARGIN);
        // Owner, PvP and team rules are read before a piercing round records the target as passed.
        boolean allowed = canHitEntity(target);
        if (round.effect == FlintlockRound.Effect.PIERCING) {
            pierced.add(targetId(target));
            if (pierced.size() >= PIERCE) spent = true;
        } else spent = true;
        if (allowed && strike(target, damage) && creature(target) instanceof LivingEntity living) effect(living);
    }

    /**
     * One hit of {@code amount} on a target the shot may hit; true when it hurt. A boss's part takes the hit itself, so the
     * boss's own rules for that part and its current phase decide what gets through.
     */
    private boolean strike(Entity target, float amount) {
        var living = creature(target);
        // Other things that aren't creatures, such as item frames and paintings, stay safe from gunfire.
        if (living == null) return target instanceof EndCrystal && target.hurt(damageSources().thrown(this, getOwner()), amount);
        float before = living.getHealth() + living.getAbsorptionAmount();
        boolean damaged = target.hurt(damageSources().thrown(this, getOwner()), amount);
        if (!damaged) return false;
        boolean lost = living.getHealth() + living.getAbsorptionAmount() < before;
        // A dragon's part reports a hit even when the dragon's invulnerability refused it.
        if (!lost && target instanceof PartEntity<?>) return false;
        if (lost && living instanceof Enemy) awardPractice(living);
        return true;
    }

    /**
     * A shotgun's pellet lines, drawn at once from where the shell was spawned. Each pellet stops at the first block or
     * creature on its line, out to {@code reach}. Returns how many pellets found each creature or boss part; the weapon then
     * {@link #land lands} them, so pellets from one pull add up into a single hit that invulnerability ticks never
     * swallow, shared practice counts once and each round's effect applies once. {@code mouth} only shifts where the lines
     * are drawn from.
     */
    java.util.Map<Entity, Integer> scatter(List<Vec3> directions, double reach, Vec3 mouth) {
        var hits = new LinkedHashMap<Entity, Integer>();
        if (!(level() instanceof ServerLevel server) || spent) return hits;
        var from = position();
        var inside = touching(from);
        for (var direction : directions) {
            var to = from.add(direction.normalize().scale(reach));
            var block = server.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
            if (block.getType() != HitResult.Type.MISS) to = block.getLocation();
            var entity = inside != null ? new EntityHitResult(inside, from)
                : ProjectileUtil.getEntityHitResult(server, this, from, to, new AABB(from, to).inflate(1), this::canHitEntity, PELLET_MARGIN);
            var end = entity != null ? entity.getLocation() : to;
            if (entity != null) hits.merge(aimed(entity.getEntity(), from, to, PELLET_MARGIN), 1, Integer::sum);
            else if (block.getType() != HitResult.Type.MISS) server.sendParticles(ParticleTypes.SMOKE, end.x, end.y, end.z, 2, .02, .02, .02, .005);
            pellet(server, from.add(mouth), end);
        }
        return hits;
    }

    /** Lands one hit this shell carries for a whole pull; true when it hurt. The weapon then {@link #mark marks} the creature. */
    boolean land(Entity target, float amount) { return !spent && canHitEntity(target) && strike(target, amount); }

    /** This shell's round effect on a creature its pull hurt. */
    void mark(LivingEntity target) { if (!spent) effect(target); }

    /** Done: a resolved shell leaves the world. */
    void spend() {
        spent = true;
        discard();
    }

    /**
     * A shotgun's Blast round: bursts on the first block or creature within {@code fuse} blocks of the muzzle, or at that
     * distance when nothing is nearer. Returns where it burst.
     */
    Vec3 burst(Vec3 direction, double fuse, float power) {
        var from = position();
        if (!(level() instanceof ServerLevel server) || spent) return from;
        var to = from.add(direction.normalize().scale(fuse));
        var block = server.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this));
        // Burst just short of a wall rather than in its face.
        if (block.getType() != HitResult.Type.MISS) to = block.getLocation().subtract(direction.normalize().scale(.1));
        var entity = ProjectileUtil.getEntityHitResult(server, this, from, to, new AABB(from, to).inflate(1), this::canHitEntity, .3f);
        if (touching(from) != null) to = from;
        else if (entity != null) to = entity.getLocation();
        pellet(server, from, to);
        detonate(server, to, power);
        spend();
        return to;
    }

    /** A pellet's line: the round's own trail, or a faint smoke line for plain shot. */
    private void pellet(ServerLevel server, Vec3 from, Vec3 to) {
        if (round.laser()) {
            dots(server, RAY, from, to, RAY_START, RAY_STEP);
            return;
        }
        if (round.effect != FlintlockRound.Effect.NONE && round.effect != FlintlockRound.Effect.BLAST) {
            trail(from, to);
            return;
        }
        double length = from.distanceTo(to);
        for (double d = 1.5; d <= length; d += 2) {
            var at = from.lerp(to, d / length);
            server.sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 1, 0, 0, 0, 0);
        }
    }

    /**
     * A Blast round's burst: no terrain damage, the world's protection rules as for any explosion, and the {@link Shield}.
     * The first hostile it hurts trains the weapon, once per shot.
     */
    private void detonate(ServerLevel server, Vec3 at, float power) {
        var near = server.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(power * 2 + 1), LivingEntity::isAlive);
        var before = new IdentityHashMap<LivingEntity, Float>();
        for (var living : near) before.put(living, living.getHealth() + living.getAbsorptionAmount());
        server.explode(this, damageSources().explosion(this, getOwner()), new Shield(getOwner(), round.bonus), at.x, at.y, at.z, power, false,
            Level.ExplosionInteraction.NONE);
        for (var living : near)
            if (living instanceof Enemy && living.getHealth() + living.getAbsorptionAmount() < before.get(living)) {
                awardPractice(living);
                break;
            }
    }

    /**
     * A Blast round hurts and pushes only creatures its shooter may harm. It spares the shooter, the shooter's allies,
     * tamed pets, Copperline's mobile golems, players outside PvP, and anything that isn't a creature or an End Crystal,
     * such as dropped loot, item frames and paintings.
     */
    static final class Shield extends ExplosionDamageCalculator {
        private final Entity owner;
        private final float bonus;

        Shield(Entity owner, float bonus) {
            this.owner = owner;
            this.bonus = bonus;
        }

        boolean spares(Entity hit) {
            if (hit instanceof EndCrystal) return false;
            var entity = creature(hit);
            if (entity == null || entity == owner) return true;
            if (entity instanceof MobileGolem) return true;
            if (owner == null) return false;
            if (owner.isAlliedTo(entity) || entity.isAlliedTo(owner)) return true;
            if (entity instanceof OwnableEntity owned && owner.getUUID().equals(owned.getOwnerUUID())) return true;
            if (owner instanceof Player shooter && entity instanceof Player other) {
                if (!shooter.canHarmPlayer(other)) return true;
                return shooter instanceof ServerPlayer server && !server.server.isPvpAllowed();
            }
            return false;
        }

        @Override public boolean shouldDamageEntity(Explosion explosion, Entity entity) {
            return !spares(entity) && super.shouldDamageEntity(explosion, entity);
        }

        /** The round's own damage joins the burst wherever the burst itself reaches. */
        @Override public float getEntityDamageAmount(Explosion explosion, Entity entity) {
            float burst = super.getEntityDamageAmount(explosion, entity);
            return burst > 1 ? burst + bonus : burst;
        }

        @Override public float getKnockbackMultiplier(Entity entity) { return spares(entity) ? 0 : super.getKnockbackMultiplier(entity); }
    }

    /** What a special round does to a target it actually damaged. */
    private void effect(LivingEntity target) {
        var owner = getOwner();
        switch (round.effect) {
            case FIRE -> { if (!target.fireImmune()) target.igniteForSeconds(6); }
            case FROST -> {
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 120, 1), owner);
                if (target.canFreeze()) target.setTicksFrozen(Math.max(target.getTicksFrozen(), target.getTicksRequiredToFreeze() + 100));
            }
            case VENOM -> target.addEffect(target.isInvertedHealAndHarm()
                ? new MobEffectInstance(MobEffects.WITHER, 100, 0) : new MobEffectInstance(MobEffects.POISON, 100, 1), owner);
            case TRACER -> target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 600, 0), owner);
            case SHOCK -> arc(target);
            default -> {}
        }
    }

    /** A shock round jumps to the nearest other hostiles, each struck by electricity that ignores armor. */
    private void arc(LivingEntity first) {
        if (!(level() instanceof ServerLevel server)) return;
        var owner = getOwner();
        var nearby = server.getEntitiesOfClass(LivingEntity.class, first.getBoundingBox().inflate(ARC_RANGE),
            e -> e != first && e != owner && e.isAlive() && e instanceof Enemy && !(owner != null && owner.isAlliedTo(e)));
        nearby.sort(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(first)));
        var from = first.position().add(0, first.getBbHeight() / 2, 0);
        for (var target : nearby.subList(0, Math.min(ARCS, nearby.size()))) {
            var to = target.position().add(0, target.getBbHeight() / 2, 0);
            for (double d = 0; d <= 1; d += .1) {
                var at = from.lerp(to, d);
                server.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 1, .05, .05, .05, 0);
            }
            target.hurt(damageSources().indirectMagic(this, owner), damage * ARC_SHARE);
        }
    }

    @Override protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (!(level() instanceof ServerLevel server)) return;
        // A piercing round keeps flying until it has passed through its last target or meets a block.
        if (hit.getType() == HitResult.Type.ENTITY && round.effect == FlintlockRound.Effect.PIERCING && !spent) return;
        var at = hit.getLocation();
        if (round.effect == FlintlockRound.Effect.BLAST) detonate(server, at, BLAST_POWER);
        server.sendParticles(round.laser() ? ParticleTypes.END_ROD : ParticleTypes.POOF, at.x, at.y, at.z, 3, .025, .025, .025, .01);
        spent = true;
        discard();
    }

    /** A successful hit develops only the actual firing item, never whichever new item is now in hand, once per shot. */
    private void awardPractice(LivingEntity target) {
        if (trained || !trainingShot || pistol == null || !(getOwner() instanceof ServerPlayer player)
                || player instanceof FakePlayer || player.isCreative() || player.isSpectator() || !player.isAlive()
                || player.isAlliedTo(target)) return;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var weapon = player.getInventory().getItem(slot);
            if (!FlintlockPistol.is(weapon) || !pistol.equals(PistolProgression.id(weapon))) continue;
            PistolProgression.onConfirmedHit(weapon, 1);
            trained = true;
            FlintlockPistol.sync(player);
            return;
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("ShotDamage", damage);
        tag.putString("Round", round.key());
        if (pistol != null) tag.putUUID("Pistol", pistol);
        tag.putBoolean("TrainingShot", trainingShot);
        tag.putBoolean("Spent", spent);
        tag.putBoolean("Trained", trained);
        tag.put("Pierced", new IntArrayTag(pierced.stream().mapToInt(Integer::intValue).toArray()));
        tag.putInt("ShotAge", age);
        tag.putDouble("Travelled", travelled);
        if (reach > 0) tag.putDouble("Reach", reach);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        var saved = FlintlockRound.byKey(tag.getString("Round"));
        round = saved == null ? FlintlockRound.IRON : saved;
        float savedDamage = tag.getFloat("ShotDamage");
        damage = Float.isFinite(savedDamage) ? Math.max(1, savedDamage) : 12;
        pistol = tag.hasUUID("Pistol") ? tag.getUUID("Pistol") : null;
        trainingShot = tag.getBoolean("TrainingShot");
        spent = tag.getBoolean("Spent");
        trained = tag.getBoolean("Trained");
        pierced.clear();
        for (int id : tag.getIntArray("Pierced")) pierced.add(id);
        double savedReach = tag.getDouble("Reach");
        reach = Double.isFinite(savedReach) && savedReach > 0 ? Math.clamp(savedReach, 1, MAX_RANGE) : 0;
        age = Math.clamp(tag.getInt("ShotAge"), 0, maxAge());
        double distance = tag.getDouble("Travelled");
        travelled = Double.isFinite(distance) ? Math.clamp(distance, 0, range()) : range();
    }
}
