package dev.zythis.coppermine;

import java.util.Map;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.WeakHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Monster fighting and sword practice are distinct player skills, never vanilla XP or weapon-item practice. */
public final class CombatSkills {
    static final int HIT_MARKS = 4, KILL_MARKS = 8, MAX_PRACTICE_HITS = 8;
    static final int RECOVERY_COOLDOWN = 100;
    private static final double GUARD_CAP = .50;
    private static final int MAX_ATTACKERS = 16, MAX_PROJECTILE_TARGETS = 16;
    private static final String PROJECTILE = "CopperminePassiveShot", PRACTICE = "CoppermineCombatPractice";
    private static final Map<ServerPlayer, Swing> SWINGS = new WeakHashMap<>();
    private static final Map<LivingEntity, PendingKill> PENDING_KILLS = new IdentityHashMap<>();

    private record Swing(long tick, CompoundTag bonuses) {}
    private record Attack(ServerPlayer player, boolean sword, CompoundTag bonuses, Projectile projectile) {}
    private record PendingKill(Attack attack, LivingDeathEvent event) {}

    private CombatSkills() {}

    static void register(IEventBus ignored) {
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatSkills::swing);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatSkills::launched);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatSkills::incoming);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatSkills::damaged);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, CombatSkills::killed);
        NeoForge.EVENT_BUS.addListener(CombatSkills::finishKills);
        NeoForge.EVENT_BUS.addListener(CombatSkills::commands);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> SWINGS.remove(event.getEntity()));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> { SWINGS.clear(); PENDING_KILLS.clear(); });
    }

    static boolean hostile(LivingEntity target, ServerPlayer player) {
        return target instanceof Enemy && !(target instanceof Player) && !player.isAlliedTo(target)
            && !(target instanceof OwnableEntity owned && player.getUUID().equals(owned.getOwnerUUID()));
    }

    private static CompoundTag data(ServerPlayer player, boolean sword) {
        return Copperline.child(Copperline.data(player), sword ? "Swordsmanship" : "Combat");
    }

    public static long marks(ServerPlayer player, boolean sword) { return Math.max(0, data(player, sword).getLong("Marks")); }

    private static double talent(ServerPlayer player, String id) { return SkillTrees.value(player, id); }

    private static CompoundTag bonuses(ServerPlayer player) {
        var result = new CompoundTag();
        result.putDouble("Power", talent(player, "combat_slayer"));
        result.putDouble("Execute", talent(player, "combat_execution") + talent(player, "combat_finisher_mastery"));
        result.putDouble("Recovery", talent(player, "combat_recovery"));
        return result;
    }

    /** Player.attack resets its attack-strength counter before hurt(); capture the real charge first. */
    private static void swing(AttackEntityEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !PassiveSkillEffects.eligible(player)) return;
        var snapshot = bonuses(player);
        boolean sword = PassiveSkillEffects.sword(player.getMainHandItem());
        snapshot.putBoolean("Sword", sword);
        if (sword) {
            boolean charged = player.getAttackStrengthScale(.5f) >= .9f;
            snapshot.putDouble("Power", snapshot.getDouble("Power") + talent(player, "sword_edge")
                + (charged ? talent(player, "sword_precision") + talent(player, "sword_precision_mastery") : 0));
            if (charged && CombatTactics.ready(player, event.getTarget()))
                snapshot.putUUID("Riposte", event.getTarget().getUUID());
        }
        SWINGS.put(player, new Swing(player.server.overworld().getGameTime(), snapshot));
    }

    static String rangedOrigin(Projectile projectile) {
        // The pistol feature can land independently. Its native saved TrainingShot flag is the provenance
        // contract, so the skill system does not need a second pistol class or a hard class-load dependency.
        if (net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(projectile.getType()).equals(Copperline.id("flintlock_shot")))
            return projectile.saveWithoutId(new CompoundTag()).getBoolean("TrainingShot") ? "flintlock" : "";
        if (projectile instanceof AbstractArrow arrow) {
            var weapon = arrow.getWeaponItem();
            if (weapon != null && weapon.getItem() instanceof BowItem) return "bow";
            if (weapon != null && weapon.getItem() instanceof CrossbowItem) return "crossbow";
        }
        return "";
    }

    /** The launch owns every new offensive talent; purchases, refunds and hand swaps cannot rewrite a shot in flight. */
    private static void launched(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide || event.loadedFromDisk() || !(event.getEntity() instanceof Projectile projectile)
            || projectile.getPersistentData().contains(PROJECTILE) || !(projectile.getOwner() instanceof ServerPlayer player)
            || !PassiveSkillEffects.eligible(player)) return;
        var snapshot = bonuses(player);
        snapshot.putUUID("Shooter", player.getUUID());
        snapshot.putDouble("X", projectile.getX());
        snapshot.putDouble("Y", projectile.getY());
        snapshot.putDouble("Z", projectile.getZ());
        String origin = rangedOrigin(projectile);
        snapshot.putString("Origin", origin);
        if (!origin.isEmpty()) {
            snapshot.putDouble("Power", snapshot.getDouble("Power") + talent(player, "marksmanship_ballistics")
                + talent(player, "marksmanship_mastery"));
            snapshot.putDouble("Longshot", talent(player, "marksmanship_longshot"));
            snapshot.putDouble("Opening", talent(player, "marksmanship_opening"));
        }
        projectile.getPersistentData().put(PROJECTILE, snapshot);
    }

    private static Attack attack(DamageSource source, LivingEntity target) {
        if (!(source.getEntity() instanceof ServerPlayer player) || !PassiveSkillEffects.eligible(player) || !hostile(target, player)) return null;
        if (source.getDirectEntity() == player && source.is(DamageTypes.PLAYER_ATTACK)) {
            var swing = SWINGS.get(player);
            if (swing == null || swing.tick != player.server.overworld().getGameTime()) return null;
            return new Attack(player, swing.bonuses.getBoolean("Sword"), swing.bonuses, null);
        }
        if (!(source.getDirectEntity() instanceof Projectile projectile) || projectile.getOwner() != player) return null;
        var snapshot = projectile.getPersistentData().getCompound(PROJECTILE);
        if (!snapshot.hasUUID("Shooter") || !player.getUUID().equals(snapshot.getUUID("Shooter"))) return null;
        if (!snapshot.getString("Origin").equals(rangedOrigin(projectile))) return null;
        return new Attack(player, false, snapshot, projectile);
    }

    private static double outgoing(Attack attack, LivingEntity target) {
        var bonuses = attack.bonuses;
        double result = bonuses.getDouble("Power");
        if (target.getHealth() <= target.getMaxHealth() * .35f) result += bonuses.getDouble("Execute");
        if (target.getHealth() >= target.getMaxHealth() * .9f) result += bonuses.getDouble("Opening");
        if (attack.projectile != null && target.distanceToSqr(bonuses.getDouble("X"), bonuses.getDouble("Y"), bonuses.getDouble("Z")) >= 144)
            result += bonuses.getDouble("Longshot");
        return Double.isFinite(result) ? Math.clamp(result, 0, 1) : 0;
    }

    private static void incoming(LivingIncomingDamageEvent event) {
        float amount = event.getAmount();
        if (amount <= 0 || !Float.isFinite(amount)) return;
        var attack = attack(event.getSource(), event.getEntity());
        if (attack != null) event.setAmount((float) (amount * (1 + outgoing(attack, event.getEntity()))));
        if (event.getEntity() instanceof ServerPlayer player && PassiveSkillEffects.eligible(player)
            && event.getSource().getEntity() instanceof LivingEntity enemy && hostile(enemy, player)) {
            double reduction = talent(player, "combat_guard") + talent(player, "defense_guard") + talent(player, "combat_endurance_mastery")
                + (PassiveSkillEffects.sword(player.getMainHandItem()) ? talent(player, "sword_guard") : 0);
            if (reduction > 0) event.setAmount((float) (event.getAmount() * (1 - Math.min(GUARD_CAP, reduction))));
        }
    }

    private static CompoundTag credit(LivingEntity target, ServerPlayer player) {
        var root = Copperline.child(target.getPersistentData(), PRACTICE);
        String key = player.getUUID().toString();
        if (!root.contains(key, 10) && root.getAllKeys().size() >= MAX_ATTACKERS) return null;
        return Copperline.child(root, key);
    }

    private static boolean consumeProjectileHit(Attack attack, LivingEntity target) {
        if (attack.projectile == null) return true;
        var targets = Copperline.child(attack.bonuses, "Targets");
        String key = target.getUUID().toString();
        if (targets.contains(key) || targets.getAllKeys().size() >= MAX_PROJECTILE_TARGETS) return false;
        targets.putBoolean(key, true);
        return true;
    }

    private static void damaged(LivingDamageEvent.Post event) {
        if (!(event.getNewDamage() > 0 || event.getReduction(DamageContainer.Reduction.ABSORPTION) > 0)) return;
        var attack = attack(event.getSource(), event.getEntity());
        if (attack == null || !consumeProjectileHit(attack, event.getEntity())) return;
        if (attack.sword && attack.bonuses.hasUUID("Riposte")
            && attack.bonuses.getUUID("Riposte").equals(event.getEntity().getUUID()))
            CombatTactics.riposte(attack.player, event.getEntity());
        var credit = credit(event.getEntity(), attack.player);
        if (credit == null || credit.getInt("Hits") >= MAX_PRACTICE_HITS) return;
        // Several damage callbacks from the same swing still constitute only one credited hit per victim.
        long tick = attack.player.server.overworld().getGameTime();
        if (attack.projectile == null && credit.contains("MeleeTick") && credit.getLong("MeleeTick") == tick) return;
        if (attack.projectile == null) credit.putLong("MeleeTick", tick);
        credit.putInt("Hits", Math.max(0, credit.getInt("Hits")) + 1);
        award(attack.player, false, HIT_MARKS);
        if (attack.sword) award(attack.player, true, HIT_MARKS);
    }

    private static void killed(LivingDeathEvent event) {
        var attack = attack(event.getSource(), event.getEntity());
        if (attack == null) return;
        PENDING_KILLS.put(event.getEntity(), new PendingKill(attack, event));
    }

    /**
     * Whether a death that was reported really happened. An Ender Dragon killed in flight keeps one health and refuses all
     * further damage while it flies to its end, so entering that flight is its death.
     */
    static boolean slain(LivingEntity target) {
        return target.getHealth() <= 0 && target.isDeadOrDying() || target instanceof EnderDragon dragon
            && dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.DYING;
    }

    /** Even a later LOWEST-priority protection listener can cancel death after our callback returns. */
    private static void finishKills(ServerTickEvent.Post ignored) {
        var pending = List.copyOf(PENDING_KILLS.values());
        PENDING_KILLS.clear();
        for (var kill : pending) {
            var event = kill.event;
            if (event.isCanceled() || !slain(event.getEntity())) continue;
            confirmKill(kill.attack, event.getEntity());
        }
    }

    private static void confirmKill(Attack attack, LivingEntity target) {
        var credit = credit(target, attack.player);
        if (credit == null || credit.getBoolean("Killed")) return;
        credit.putBoolean("Killed", true);
        award(attack.player, false, KILL_MARKS);
        double recovery = attack.bonuses.getDouble("Recovery");
        var state = data(attack.player, false);
        long now = attack.player.server.overworld().getGameTime();
        if (recovery > 0 && PassiveSkillEffects.eligible(attack.player)
            && (!state.contains("LastRecovery") || now - state.getLong("LastRecovery") >= RECOVERY_COOLDOWN)) {
            state.putLong("LastRecovery", now);
            attack.player.heal((float) Math.min(1.5, recovery));
        }
    }

    private static void award(ServerPlayer player, boolean sword, int amount) {
        long old = marks(player, sword);
        long next = Math.min(Long.MAX_VALUE - amount, old) + amount;
        data(player, sword).putLong("Marks", next);
        if (old == 0) player.sendSystemMessage(Component.literal((sword ? "Swordsmanship" : "Combat")
            + " practice opened. Spend its skill XP on passives in /coppermine skills.").withStyle(ChatFormatting.GOLD));
        int rank = MiningSkill.rank(next);
        if (rank > MiningSkill.rank(old)) player.displayClientMessage(Component.literal((sword ? "Swordsmanship" : "Combat")
            + " rank " + rank + " · " + next + " skill XP earned").withStyle(ChatFormatting.GOLD), true);
    }

    public static String summary(ServerPlayer player, boolean sword) {
        long marks = marks(player, sword);
        return (sword ? "Swordsmanship" : "Combat") + " rank " + MiningSkill.rank(marks) + " · " + marks + " skill XP earned"
            + ". Confirmed hostile hits award 4, up to 8 hits per monster; "
            + (sword ? "use a sword or Clockwork Blade Omni-Tool in melee." : "a personal hostile kill awards 8 more.");
    }

    private static void commands(RegisterCommandsEvent event) {
        var root = Commands.literal(Copperline.COMMAND);
        for (boolean sword : new boolean[]{false, true}) root.then(Commands.literal(sword ? "swordsmanship" : "combat").executes(context -> {
            var player = context.getSource().getPlayerOrException();
            Copperline.say(player, summary(player, sword) + " Open /coppermine skills to invest.");
            return 1;
        }));
        event.getDispatcher().register(root);
    }
}
