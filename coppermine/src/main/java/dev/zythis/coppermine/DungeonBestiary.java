package dev.zythis.coppermine;

import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Finite encounter actors. These types have no natural spawn entries or reinforcement goals. */
@EventBusSubscriber(modid = "coppermine")
public final class DungeonBestiary {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, "coppermine");
    public static final Supplier<EntityType<RivetGoblin>> GOBLIN = mob("rivet_goblin", RivetGoblin::new, .57f, 1.28f);
    public static final Supplier<EntityType<Vindicator>> AXEMAN = mob("rivet_axeman", Vindicator::new, .6f, 1.95f);
    public static final Supplier<EntityType<Pillager>> MARKSMAN = mob("ratchet_marksman", Pillager::new, .6f, 1.95f);
    public static final Supplier<EntityType<SlagWarden>> WARDEN = mob("slag_warden", SlagWarden::new, 1.4f, 2.7f);
    public static final Supplier<EntityType<EscapementColossus>> COLOSSUS =
        mob("escapement_colossus", EscapementColossus::new, 2.2f, 3.7f);

    private static <T extends Mob> Supplier<EntityType<T>> mob(String id, EntityType.EntityFactory<T> factory, float width, float height) {
        return TYPES.register(id, () -> EntityType.Builder.of(factory, MobCategory.MONSTER)
            .sized(width, height).clientTrackingRange(10).build("coppermine:" + id));
    }

    static void register(IEventBus bus) {
        TYPES.register(bus);
        bus.addListener((EntityAttributeCreationEvent e) -> {
            e.put(GOBLIN.get(), Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 10)
                .add(Attributes.MOVEMENT_SPEED, .31).add(Attributes.ATTACK_DAMAGE, 3).build());
            e.put(AXEMAN.get(), Vindicator.createAttributes().add(Attributes.MAX_HEALTH, 26).add(Attributes.ARMOR, 3).build());
            e.put(MARKSMAN.get(), Pillager.createAttributes().add(Attributes.MAX_HEALTH, 20)
                .add(Attributes.MOVEMENT_SPEED, .31).build());
            e.put(WARDEN.get(), IronGolem.createAttributes().add(Attributes.MAX_HEALTH, 60)
                .add(Attributes.MOVEMENT_SPEED, .22).add(Attributes.ATTACK_DAMAGE, 7).build());
            e.put(COLOSSUS.get(), Monster.createMonsterAttributes().add(Attributes.MAX_HEALTH, 96)
                .add(Attributes.MOVEMENT_SPEED, .22).add(Attributes.ATTACK_DAMAGE, 10)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1).add(Attributes.ARMOR, 5).build());
        });
    }

    private static boolean sameWard(Entity attacker, Entity victim) {
        if (!(attacker instanceof Mob) || !(victim instanceof Mob) || !attacker.getPersistentData().contains(SurveyVault.MARK)
            || !victim.getPersistentData().contains(SurveyVault.MARK)) return false;
        CompoundTag a = attacker.getPersistentData().getCompound(SurveyVault.MARK);
        CompoundTag b = victim.getPersistentData().getCompound(SurveyVault.MARK);
        return a.getBoolean("Scripted") && b.getBoolean("Scripted") && a.getLong("Seal") == b.getLong("Seal")
            && a.getString("World").equals(b.getString("World"));
    }

    @SubscribeEvent static void protectFormation(LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() != null && sameWard(e.getEntity(), e.getNewAboutToBeSetTarget())) e.setCanceled(true);
    }

    @SubscribeEvent static void preventFriendlyFire(LivingIncomingDamageEvent e) {
        if (sameWard(e.getSource().getEntity(), e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent static void protectArenaFromFireballs(EntityMobGriefingEvent e) {
        if (e.getEntity() instanceof Blaze blaze && blaze.getPersistentData().getCompound(SurveyVault.MARK).getBoolean("Scripted"))
            e.setCanGrief(false);
    }

    public static final class RivetGoblin extends Monster {
        RivetGoblin(EntityType<? extends RivetGoblin> type, Level level) { super(type, level); }
        @Override protected void registerGoals() {
            goalSelector.addGoal(0, new FloatGoal(this));
            goalSelector.addGoal(2, new MeleeAttackGoal(this, 1, true));
            goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 10));
            targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }
        @Override protected net.minecraft.sounds.SoundEvent getAmbientSound() { return net.minecraft.sounds.SoundEvents.FOX_SCREECH; }
    }

    public static final class SlagWarden extends IronGolem implements Enemy {
        SlagWarden(EntityType<? extends SlagWarden> type, Level level) { super(type, level); }
        @Override protected void registerGoals() {
            goalSelector.addGoal(1, new MeleeAttackGoal(this, 1, true));
            goalSelector.addGoal(4, new LookAtPlayerGoal(this, Player.class, 12));
            targetSelector.addGoal(1, new NearestAttackableTargetGoal<>(this, Player.class, true));
        }
        @Override protected boolean shouldDespawnInPeaceful() { return true; }
    }
    private DungeonBestiary() {}
}
