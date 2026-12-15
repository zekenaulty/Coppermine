package dev.mycraft.copperline;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** A slow walking drop hammer. The chalk ring is the world-space footprint of its next stroke. */
public final class EscapementColossus extends Monster {
    public static final int WINDUP = 30;
    public static final int RECOVERY = 35;
    public static final double RADIUS = 3.75;
    // Positive while winding, negative while recovering. Zero is ready to walk or wind.
    private static final EntityDataAccessor<Integer> STROKE =
        SynchedEntityData.defineId(EscapementColossus.class, EntityDataSerializers.INT);
    private final ServerBossEvent bar = new ServerBossEvent(getDisplayName(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
    private final Set<ServerPlayer> tracking = new HashSet<>();

    public EscapementColossus(EntityType<? extends EscapementColossus> type, Level level) { super(type, level); }
    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(STROKE, 0);
    }
    public int stroke() { return entityData.get(STROKE); }
    @Override protected void registerGoals() {
        targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        goalSelector.addGoal(1, new Goal() {
            { setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK)); }
            @Override public boolean canUse() { return getTarget() != null && canAttack(getTarget()); }
            @Override public boolean requiresUpdateEveryTick() { return true; }
            @Override public void stop() { getNavigation().stop(); }
            @Override public void tick() {
                var target = getTarget();
                if (target == null || stroke() != 0) return;
                getLookControl().setLookAt(target, 30, 25);
                if (inRing(target) && hasLineOfSight(target)) {
                    getNavigation().stop();
                    entityData.set(STROKE, WINDUP);
                } else if (tickCount % 8 == 0 || getNavigation().isDone()) getNavigation().moveTo(target, 1);
            }
        });
    }

    private boolean inRing(LivingEntity target) {
        double dx = target.getX() - getX(), dz = target.getZ() - getZ();
        return dx * dx + dz * dz <= RADIUS * RADIUS && Math.abs(target.getY() - getY()) <= 1.5;
    }
    @Override protected void customServerAiStep() {
        super.customServerAiStep();
        if (!(level() instanceof ServerLevel server)) return;
        if (tickCount % 5 == 0 && !tracking.isEmpty()) updateAudience(server);
        int remaining = stroke();
        if (remaining <= 0) {
            if (remaining < 0) entityData.set(STROKE, remaining + 1);
            return;
        }
        getNavigation().stop();
        if (remaining % 10 == 0) playSound(SoundEvents.COPPER_BULB_TURN_ON, 1.5f, 1.7f - remaining / 40f);
        if (remaining > 1) {
            entityData.set(STROKE, remaining - 1);
            return;
        }
        playSound(SoundEvents.ANVIL_LAND, 1.25f, .55f);
        server.sendParticles(ParticleTypes.POOF, getX(), getY() + .25, getZ(), 48, 1.7, .1, 1.7, .075);
        for (Player player : server.getEntitiesOfClass(Player.class, getBoundingBox().inflate(RADIUS, 1.5, RADIUS))) {
            if (!canAttack(player) || !inRing(player) || !hasLineOfSight(player)) continue;
            if (player.hurt(damageSources().mobAttack(this), (float)getAttributeValue(Attributes.ATTACK_DAMAGE)))
                player.knockback(.65, getX() - player.getX(), getZ() - player.getZ());
        }
        entityData.set(STROKE, -RECOVERY);
    }

    @Override public void aiStep() {
        super.aiStep();
        if (level().isClientSide && stroke() > 0 && tickCount % 5 == 0) {
            for (int n = 0; n < 24; n++) {
                double angle = n * Math.PI / 12;
                level().addParticle(ParticleTypes.ELECTRIC_SPARK, getX() + RADIUS * Math.cos(angle),
                    getY() + .16, getZ() + RADIUS * Math.sin(angle), 0, .015, 0);
            }
        }
    }
    private void updateAudience(ServerLevel level) {
        AABB court = null;
        var marker = getPersistentData().getCompound(SurveyVault.MARK);
        if (marker.getBoolean("Scripted")) {
            var seal = BlockPos.of(marker.getLong("Seal"));
            if (level.getChunkSource().getChunkNow(seal.getX() >> 4, seal.getZ() >> 4) != null
                && level.getBlockEntity(seal) instanceof SurveyVaultEntity vault && vault.definition() != null)
                court = vault.bounds();
        }
        bar.setName(getDisplayName());
        bar.setProgress(getHealth() / getMaxHealth());
        for (ServerPlayer player : tracking) {
            boolean inside = marker.getBoolean("Scripted") ? court != null && court.contains(player.position())
                : Math.abs(player.getY() - getY()) <= 5 && distanceToSqr(player) <= 18 * 18;
            if (inside && player.isAlive() && !player.isSpectator()) bar.addPlayer(player);
            else bar.removePlayer(player);
        }
    }
    @Override public void startSeenByPlayer(ServerPlayer player) { super.startSeenByPlayer(player); tracking.add(player); }
    @Override public void stopSeenByPlayer(ServerPlayer player) {
        super.stopSeenByPlayer(player);
        tracking.remove(player);
        bar.removePlayer(player);
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) { super.addAdditionalSaveData(tag); tag.putInt("HammerStroke", stroke()); }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        entityData.set(STROKE, Mth.clamp(tag.getInt("HammerStroke"), -RECOVERY, WINDUP));
    }
    @Override protected net.minecraft.sounds.SoundEvent getHurtSound(net.minecraft.world.damagesource.DamageSource source) {
        return SoundEvents.IRON_GOLEM_HURT;
    }
    @Override protected net.minecraft.sounds.SoundEvent getDeathSound() { return SoundEvents.IRON_GOLEM_DEATH; }
}
