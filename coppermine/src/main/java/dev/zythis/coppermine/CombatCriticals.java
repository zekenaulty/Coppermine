package dev.zythis.coppermine;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** An optional Combat technique uses the native critical-hit path without stacking another critical. */
@EventBusSubscriber(modid = "coppermine")
public final class CombatCriticals {
    private record Swing(long tick, Entity target, boolean charged, double chance) { }
    private static final Map<ServerPlayer, Swing> SWINGS = new WeakHashMap<>();

    private CombatCriticals() { }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void attack(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        SWINGS.remove(player);
        if (!PassiveSkillEffects.eligible(player) || !(event.getTarget() instanceof LivingEntity target)
                || !CombatSkills.hostile(target, player)) return;
        // Bind this attack's real charge and purchased chance to its target before the critical event.
        double chance = Math.clamp(SkillTrees.value(player, "combat_critical_instinct"), 0, .10);
        if (chance > 0) SWINGS.put(player, new Swing(player.server.overworld().getGameTime(), target,
                player.getAttackStrengthScale(.5f) >= .9f, chance));
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void critical(CriticalHitEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var swing = SWINGS.remove(player);
        // Respect native criticals, including a native critical disabled by another listener, and other mods' criticals.
        if (event.isVanillaCritical() || event.isCriticalHit() || swing == null || !swing.charged()
                || swing.target() != event.getTarget() || swing.tick() != player.server.overworld().getGameTime()
                || !PassiveSkillEffects.eligible(player) || !(event.getTarget() instanceof LivingEntity target)
                || !CombatSkills.hostile(target, player)) return;
        if (player.getRandom().nextDouble() >= swing.chance()) return;
        event.setCriticalHit(true);
        event.setDamageMultiplier(1.5f);
        // The native critical path owns animation, damage and sweep rules; this awards no separate practice.
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) { SWINGS.clear(); }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { SWINGS.remove(event.getEntity()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { SWINGS.clear(); }
}
