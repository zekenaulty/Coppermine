package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real Player.attack and bow launches exercise the optional critical technique and native protections. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class CombatCriticalGameTests {
    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "CriticalTester"));
        var wire = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) {}
        };
        player.setGameMode(GameType.SURVIVAL); player.setNoGravity(true); player.setShiftKeyDown(false);
        var at = h.absolutePos(new BlockPos(3, 4, 2)); player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setYRot(0); player.setXRot(0); player.setOnGround(true); player.getFoodData().setFoodLevel(17);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        return player;
    }

    private static void ready(ServerPlayer player) {
        player.setSprinting(false); player.fallDistance = 0;
        for (int i = 0; i < 30; i++) player.doTick();
        player.setOnGround(true); player.setDeltaMovement(Vec3.ZERO);
    }

    private static Zombie enemy(GameTestHelper h) { return enemy(h, new BlockPos(3, 4, 5)); }
    private static Zombie enemy(GameTestHelper h, BlockPos relative) {
        var target = EntityType.ZOMBIE.create(h.getLevel()); var at = h.absolutePos(relative);
        target.setPos(at.getX() + .5, at.getY(), at.getZ() + .5); target.setNoAi(true); target.setNoGravity(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100); target.setHealth(100);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0); target.setPersistenceRequired();
        h.assertTrue(h.getLevel().addFreshEntity(target), "hostile did not enter world"); return target;
    }

    private static void buy(GameTestHelper h, ServerPlayer player, String id, int count) {
        for (int i = 0; i < count; i++) {
            var result = SkillTrees.purchase(player, id);
            h.assertTrue(result.success(), id + ": " + result.message());
        }
    }

    private static void trainCritical(GameTestHelper h, ServerPlayer player) {
        Copperline.child(Copperline.data(player), SkillTrees.Skill.COMBAT.ledger()).putLong("Marks", 10000);
        buy(h, player, "combat_slayer", 2); buy(h, player, "combat_guard", 2);
        buy(h, player, "combat_execution", 1); buy(h, player, "combat_recovery", 1);
        buy(h, player, "combat_critical_instinct", 5);
    }

    private static void close(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < .003, message + ": expected " + expected + ", got " + actual);
    }

    private static long seed(ServerPlayer player, boolean favorable) {
        for (long seed = 0; seed < 100000; seed++) {
            player.getRandom().setSeed(seed); double roll = player.getRandom().nextDouble();
            if (favorable ? roll < .02 : roll > .95) return seed;
        }
        throw new AssertionError("could not prepare deterministic native entity RNG");
    }

    private static CriticalHitEvent attack(ServerPlayer player, LivingEntity target, boolean favorable) {
        return attack(player, target, favorable, null, null);
    }

    private static CriticalHitEvent attack(ServerPlayer player, LivingEntity target, boolean favorable,
                                          Consumer<CriticalHitEvent> before, Consumer<CriticalHitEvent> after) {
        long seed = seed(player, favorable); CriticalHitEvent[] seen = {null};
        // Seeding immediately before the mod's listener makes a real native attack deterministic.
        // Damage, charge capture, event dispatch, critical multiplication and practice stay on their native paths.
        Consumer<CriticalHitEvent> prepare = event -> {
            if (event.getEntity() == player) {
                player.getRandom().setSeed(seed);
                if (before != null) before.accept(event);
            }
        };
        Consumer<CriticalHitEvent> observe = event -> {
            if (event.getEntity() == player) {
                if (after != null) after.accept(event);
                seen[0] = event;
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, prepare);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, observe);
        try { player.attack(target); return seen[0]; }
        finally { NeoForge.EVENT_BUS.unregister(prepare); NeoForge.EVENT_BUS.unregister(observe); }
    }

    @GameTest(template = "test_room")
    public static void purchasedCriticalHasTenPercentCapAndPaysOnlyOrdinaryHitPractice(GameTestHelper h) {
        var player = actor(h); ready(player); double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var target = enemy(h); var event = attack(player, target, true);
        h.assertTrue(event != null && !event.isCriticalHit(), "rank-zero attack gained an optional critical");
        close(h, 100 - target.getHealth(), base, "rank-zero native melee damage changed"); target.discard();
        h.assertTrue(CombatSkills.marks(player, false) == 4 && CombatSkills.marks(player, true) == 4,
            "ordinary native sword hit did not earn its two separate practice awards");

        trainCritical(h, player); close(h, SkillTrees.value(player, "combat_critical_instinct"), .10, "critical cap");
        h.assertTrue(!SkillTrees.purchase(player, "combat_critical_instinct").success(), "sixth rank bypassed the five-rank cap");
        long combat = CombatSkills.marks(player, false), sword = CombatSkills.marks(player, true);
        int xp = player.totalExperience;
        ready(player); target = enemy(h); event = attack(player, target, true);
        h.assertTrue(event != null && event.isCriticalHit() && !event.isVanillaCritical(), "purchased favorable roll never became a native critical");
        close(h, event.getDamageMultiplier(), 1.5, "optional critical multiplier");
        close(h, 100 - target.getHealth(), base * 1.06 * 1.5, "optional critical failed native damage multiplication"); target.discard();
        ready(player); target = enemy(h); event = attack(player, target, false);
        h.assertTrue(event != null && !event.isCriticalHit(), "an unfavorable roll became a critical");
        close(h, 100 - target.getHealth(), base * 1.06, "failed critical roll changed ordinary damage"); target.discard();
        h.assertTrue(CombatSkills.marks(player, false) == combat + 8 && CombatSkills.marks(player, true) == sword + 8
                && player.totalExperience == xp,
            "critical chance paid extra practice or changed shop XP without a kill");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void unchargedAttacksDoNotCritAndNativeCriticalsNeverMultiplyTwice(GameTestHelper h) {
        var player = actor(h); trainCritical(h, player); ready(player);
        double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        player.resetAttackStrengthTicker(); float charge = player.getAttackStrengthScale(.5f);
        var target = enemy(h); var event = attack(player, target, true);
        h.assertTrue(event != null && !event.isCriticalHit(), "uncharged native attack received the optional critical");
        close(h, 100 - target.getHealth(), base * (.2 + charge * charge * .8) * 1.06, "uncharged damage changed"); target.discard();
        ready(player); player.setOnGround(false); player.fallDistance = 1; player.setDeltaMovement(0, -.1, 0);
        target = enemy(h); event = attack(player, target, true);
        h.assertTrue(event != null && event.isVanillaCritical() && event.isCriticalHit(), "fixture did not execute a native falling critical");
        close(h, event.getDamageMultiplier(), 1.5, "native critical multiplier was increased");
        close(h, 100 - target.getHealth(), base * 1.06 * 1.5, "optional technique multiplied a native critical twice"); target.discard();
        h.assertTrue(CombatSkills.marks(player, false) == 10008 && CombatSkills.marks(player, true) == 8,
            "critical route changed ordinary successful-hit practice");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void otherCriticalListenersKeepTheirMultiplierAndMayDisableCriticals(GameTestHelper h) {
        var player = actor(h); trainCritical(h, player); ready(player);
        double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var target = enemy(h); var event = attack(player, target, true, critical -> {
            critical.setCriticalHit(true); critical.setDamageMultiplier(2);
        }, null);
        h.assertTrue(event != null && event.isCriticalHit() && !event.isVanillaCritical(), "other listener critical was lost");
        close(h, 100 - target.getHealth(), base * 1.06 * 2, "optional technique replaced another listener's multiplier"); target.discard();

        ready(player); player.setOnGround(false); player.fallDistance = 1; player.setDeltaMovement(0, -.1, 0);
        target = enemy(h); event = attack(player, target, true, critical -> critical.setCriticalHit(false), null);
        h.assertTrue(event != null && event.isVanillaCritical() && !event.isCriticalHit(), "technique resurrected a disabled vanilla critical");
        close(h, 100 - target.getHealth(), base * 1.06, "disabled vanilla critical still increased damage"); target.discard();

        ready(player); target = enemy(h); event = attack(player, target, true, null, critical -> critical.setCriticalHit(false));
        h.assertTrue(event != null && !event.isCriticalHit(), "later LOWEST listener could not disable the optional critical");
        close(h, 100 - target.getHealth(), base * 1.06, "later critical veto did not preserve ordinary damage"); target.discard();
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void lateAttackAndDamageCancellationNeverAwardCriticalDamageOrPractice(GameTestHelper h) {
        var player = actor(h); trainCritical(h, player); ready(player); var target = enemy(h);
        Consumer<AttackEntityEvent> cancelAttack = event -> { if (event.getEntity() == player) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancelAttack);
        try {
            h.assertTrue(attack(player, target, true) == null, "canceled native attack still reached critical damage processing");
            close(h, target.getHealth(), 100, "late canceled attack damaged its target");
        } finally { NeoForge.EVENT_BUS.unregister(cancelAttack); target.discard(); }
        ready(player); var second = enemy(h);
        Consumer<LivingIncomingDamageEvent> cancelDamage = event -> { if (event.getEntity() == second) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancelDamage);
        try {
            var critical = attack(player, second, true);
            h.assertTrue(critical != null && critical.isCriticalHit(), "fixture failed to reach the optional critical before damage protection");
            close(h, second.getHealth(), 100, "critical bypassed final incoming-damage cancellation");
        } finally { NeoForge.EVENT_BUS.unregister(cancelDamage); second.discard(); }
        h.assertTrue(CombatSkills.marks(player, false) == 10000 && CombatSkills.marks(player, true) == 0
                && player.totalExperience == 0, "a canceled attack or damage event paid practice or XP");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void passiveAlliedAndCreativeAttacksCannotUseTheOptionalTechnique(GameTestHelper h) {
        var player = actor(h); trainCritical(h, player); ready(player);
        double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var animal = EntityType.COW.create(h.getLevel()); animal.setPos(player.position().add(0, 0, 2));
        h.getLevel().addFreshEntity(animal); float before = animal.getHealth(); var event = attack(player, animal, true);
        h.assertTrue(event != null && !event.isCriticalHit(), "passive animal qualified for hostile criticals");
        close(h, before - animal.getHealth(), base, "passive animal received hostile combat bonuses"); animal.discard();
        ready(player); var target = enemy(h); var board = h.getLevel().getScoreboard();
        var team = board.addPlayerTeam("crit_" + player.getUUID().toString().substring(0, 8));
        board.addPlayerToTeam(player.getScoreboardName(), team); board.addPlayerToTeam(target.getScoreboardName(), team);
        try {
            event = attack(player, target, true);
            h.assertTrue(event != null && !event.isCriticalHit(), "allied monster qualified for optional criticals");
        } finally { board.removePlayerTeam(team); target.discard(); }
        player.setGameMode(GameType.CREATIVE); ready(player); target = enemy(h); event = attack(player, target, true);
        h.assertTrue(event != null && !event.isCriticalHit(), "creative player qualified for the survival technique"); target.discard();
        h.assertTrue(CombatSkills.marks(player, false) == 10000 && CombatSkills.marks(player, true) == 0,
            "passive, allied or creative attack earned monster-combat practice");
        h.succeed();
    }

    private static AbstractArrow fireBow(GameTestHelper h, ServerPlayer player) {
        var box = player.getBoundingBox().inflate(24);
        var before = h.getLevel().getEntitiesOfClass(AbstractArrow.class, box).stream().map(Projectile::getUUID).collect(Collectors.toSet());
        var bow = new ItemStack(Items.BOW); player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        player.getInventory().setItem(1, new ItemStack(Items.ARROW, 2));
        h.assertTrue(player.gameMode.useItem(player, player.level(), bow, InteractionHand.MAIN_HAND).consumesAction(), "bow use failed");
        for (int i = 0; i < 21; i++) player.doTick(); player.releaseUsingItem();
        var arrows = h.getLevel().getEntitiesOfClass(AbstractArrow.class, box, arrow -> arrow.getOwner() == player && !before.contains(arrow.getUUID()));
        h.assertTrue(arrows.size() == 1 && player.getInventory().getItem(1).getCount() == 1, "native bow release did not consume one arrow");
        var arrow = arrows.getFirst(); arrow.setCritArrow(false); arrow.setNoGravity(true);
        arrow.setDeltaMovement(player.getLookAngle().scale(3)); return arrow;
    }

    @GameTest(template = "test_room")
    public static void paidRangedShotsCannotInheritMeleeCriticalChanceOrSwordPractice(GameTestHelper h) {
        var player = actor(h); var at = h.absolutePos(new BlockPos(3, 32, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5); player.setXRot(-90);
        var relative = new BlockPos(3, 48, 3); var control = enemy(h, relative); var first = fireBow(h, player);
        for (int i = 0; i < 7 && !first.isRemoved(); i++) first.tick();
        double base = 100 - control.getHealth(); h.assertTrue(base > 0, "native control arrow missed"); first.discard(); control.discard();
        trainCritical(h, player); int[] events = {0};
        Consumer<CriticalHitEvent> observe = event -> { if (event.getEntity() == player) events[0]++; };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, observe);
        var target = enemy(h, relative);
        try {
            var arrow = fireBow(h, player); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            for (int i = 0; i < 7 && !arrow.isRemoved(); i++) arrow.tick();
            close(h, 100 - target.getHealth(), base * 1.06, "ranged shot gained the melee critical multiplier");
            h.assertTrue(events[0] == 0 && CombatSkills.marks(player, false) == 10004
                    && CombatSkills.marks(player, true) == 0 && player.totalExperience == 0,
                "ranged shot invoked a melee critical, trained a held sword or paid extra XP");
            arrow.discard();
        } finally { NeoForge.EVENT_BUS.unregister(observe); target.discard(); }
        h.succeed();
    }
}
