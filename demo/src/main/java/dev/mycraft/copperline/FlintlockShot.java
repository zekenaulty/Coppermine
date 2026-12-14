package dev.mycraft.copperline;

import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.util.FakePlayer;

/** A finite, nonrecoverable round shot using Minecraft's swept projectile collision and damage rules. */
public final class FlintlockShot extends ThrowableItemProjectile {
    public static final float SPEED = 3.8f;
    public static final double MAX_RANGE = 64;
    private static final int MAX_AGE = 60;
    private float damage = 12;
    private UUID pistol;
    private boolean trainingShot;
    private boolean spent;
    private int age;
    private double travelled;

    public FlintlockShot(EntityType<? extends FlintlockShot> type, Level level) { super(type, level); }

    public FlintlockShot(Level level, Player owner, ItemStack weapon) {
        super(FlintlockContent.SHOT.get(), owner, level);
        pistol = PistolProgression.identify(weapon);
        damage = Math.clamp(PistolProgression.damage(weapon), 12, 16);
        trainingShot = owner instanceof ServerPlayer && !(owner instanceof FakePlayer)
            && !owner.getAbilities().instabuild && !owner.isSpectator();
    }

    /** Read-only provenance for shared ranged practice; the intrinsic item rank is credited separately. */
    public boolean trainingShot() { return trainingShot; }

    public UUID pistolIdentity() { return pistol; }

    @Override protected Item getDefaultItem() { return Items.IRON_NUGGET; }

    @Override protected double getDefaultGravity() { return .02; }

    @Override public void tick() {
        if (spent || age >= MAX_AGE || travelled >= MAX_RANGE) {
            if (!level().isClientSide) discard();
            return;
        }
        var before = position();
        var motion = getDeltaMovement();
        double remaining = MAX_RANGE - travelled;
        if (motion.length() > remaining) setDeltaMovement(motion.scale(remaining / motion.length()));
        super.tick();
        if (isRemoved()) return;
        age++;
        travelled += before.distanceTo(position());
        if (!level().isClientSide && (age >= MAX_AGE || travelled >= MAX_RANGE)) discard();
    }

    @Override protected boolean canHitEntity(Entity target) {
        if (target == getOwner() || !super.canHitEntity(target)) return false;
        if (getOwner() instanceof Player shooter && target instanceof Player other) {
            if (!shooter.canHarmPlayer(other)) return false;
            if (shooter instanceof ServerPlayer server && !server.server.isPvpAllowed()) return false;
        }
        return true;
    }

    @Override protected void onHitEntity(EntityHitResult hit) {
        if (level().isClientSide || spent) return;
        spent = true;
        var target = hit.getEntity();
        if (!(target instanceof LivingEntity living) || !canHitEntity(target)) return;
        float before = living.getHealth() + living.getAbsorptionAmount();
        boolean damaged = living.hurt(damageSources().thrown(this, getOwner()), damage);
        if (damaged && living instanceof Enemy && living.getHealth() + living.getAbsorptionAmount() < before)
            awardPractice(living);
    }

    @Override protected void onHit(HitResult hit) {
        super.onHit(hit);
        if (level() instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.POOF, hit.getLocation().x, hit.getLocation().y, hit.getLocation().z,
                3, .025, .025, .025, .01);
            spent = true;
            discard();
        }
    }

    /** A successful hit develops only the actual firing item, never whichever new item is now in hand. */
    private void awardPractice(LivingEntity target) {
        if (!trainingShot || pistol == null || !(getOwner() instanceof ServerPlayer player)
                || player instanceof FakePlayer || player.isCreative() || player.isSpectator() || !player.isAlive()
                || player.isAlliedTo(target)) return;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            var weapon = player.getInventory().getItem(slot);
            if (!FlintlockPistol.is(weapon) || !pistol.equals(PistolProgression.id(weapon))) continue;
            PistolProgression.onConfirmedHit(weapon, 1);
            FlintlockPistol.sync(player);
            return;
        }
    }

    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        tag.putFloat("ShotDamage", damage);
        if (pistol != null) tag.putUUID("Pistol", pistol);
        tag.putBoolean("TrainingShot", trainingShot);
        tag.putBoolean("Spent", spent);
        tag.putInt("ShotAge", age);
        tag.putDouble("Travelled", travelled);
    }

    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        float savedDamage = tag.getFloat("ShotDamage");
        damage = Float.isFinite(savedDamage) ? Math.clamp(savedDamage, 12, 16) : 12;
        pistol = tag.hasUUID("Pistol") ? tag.getUUID("Pistol") : null;
        trainingShot = tag.getBoolean("TrainingShot");
        spent = tag.getBoolean("Spent");
        age = Math.clamp(tag.getInt("ShotAge"), 0, MAX_AGE);
        double distance = tag.getDouble("Travelled");
        travelled = Double.isFinite(distance) ? Math.clamp(distance, 0, MAX_RANGE) : MAX_RANGE;
    }
}
