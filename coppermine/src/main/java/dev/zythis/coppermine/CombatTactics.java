package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Short-lived personal cues. Never store an entity or chunk reference in the player's save. */
@EventBusSubscriber(modid = "coppermine")
public final class CombatTactics {
    private record Opening(UUID attacker, long until) {}
    private static final Map<ServerPlayer, Opening> OPENINGS = new WeakHashMap<>();
    private static final Map<ServerPlayer, Long> NEXT_WARNING = new WeakHashMap<>();
    private static final int RIPOSTE_TICKS = 30, WARNING_TICKS = 100;

    private CombatTactics() {}

    /** Vanilla has already checked direction, blockable damage and the five-tick shield raise. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void deflect(LivingShieldBlockEvent event) {
        if (!event.getOriginalBlock() || !event.getBlocked() || !(event.getBlockedDamage() > 0)
            || !(event.getEntity() instanceof ServerPlayer player) || !PassiveSkillEffects.eligible(player)
            || !(event.getDamageSource().getEntity() instanceof LivingEntity attacker) || !CombatSkills.hostile(attacker, player)) return;
        int held = player.getTicksUsingItem();
        if (held >= 5 && held < 15 && SkillTrees.value(player, "defense_deflect") > 0) event.setShieldDamage(0);
    }

    /** Use the resolved damage container. A shield event can still be canceled by later listeners. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void defend(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !PassiveSkillEffects.eligible(player)
            || !(event.getSource().getEntity() instanceof LivingEntity attacker) || !CombatSkills.hostile(attacker, player)) return;
        long now = player.server.overworld().getGameTime();
        if (event.getNewDamage() > 0) {
            if (SkillTrees.value(player, "combat_outnumbered") > 0 && warn(player, now))
                player.displayClientMessage(Component.translatable("message.coppermine.combat.outnumbered", "3+")
                    .withStyle(ChatFormatting.GOLD), true);
        } else if (event.getBlockedDamage() > 0 && event.getReduction(DamageContainer.Reduction.ABSORPTION) <= 0
            && event.getSource().getDirectEntity() == attacker
            && (event.getSource().is(DamageTypes.MOB_ATTACK) || event.getSource().is(DamageTypes.MOB_ATTACK_NO_AGGRO))
            && SkillTrees.value(player, "sword_riposte") > 0) {
            OPENINGS.put(player, new Opening(attacker.getUUID(), now + RIPOSTE_TICKS));
            player.displayClientMessage(Component.translatable("message.coppermine.sword.riposte").withStyle(ChatFormatting.AQUA), true);
        }
    }

    static boolean warn(ServerPlayer player, long now) {
        if (NEXT_WARNING.getOrDefault(player, 0L) > now) return false;
        var nearby = new ArrayList<Mob>(3);
        player.serverLevel().getEntities(EntityTypeTest.forClass(Mob.class), player.getBoundingBox().inflate(8),
            mob -> mob.isAlive() && mob.getTarget() == player && mob.distanceToSqr(player) <= 64
                && CombatSkills.hostile(mob, player) && !mob.isInvisibleTo(player) && player.hasLineOfSight(mob),
            nearby, 3);
        if (nearby.size() < 3) return false;
        NEXT_WARNING.put(player, now + WARNING_TICKS);
        return true;
    }

    static boolean ready(ServerPlayer player, Entity target) {
        var window = OPENINGS.get(player);
        return window != null && window.until > player.server.overworld().getGameTime()
            && window.attacker.equals(target.getUUID()) && SkillTrees.value(player, "sword_riposte") > 0;
    }

    /** One committed, charged primary hit. Native resistance and knockback events still apply. */
    static void riposte(ServerPlayer player, LivingEntity target) {
        if (!ready(player, target)) return;
        OPENINGS.remove(player);
        if (target.isAlive()) target.knockback(.8, player.getX() - target.getX(), player.getZ() - target.getZ());
    }

    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        OPENINGS.remove(event.getEntity());
        NEXT_WARNING.remove(event.getEntity());
    }
    @SubscribeEvent static void travel(PlayerEvent.PlayerChangedDimensionEvent event) {
        OPENINGS.remove(event.getEntity());
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) {
        OPENINGS.clear();
        NEXT_WARNING.clear();
    }
}
