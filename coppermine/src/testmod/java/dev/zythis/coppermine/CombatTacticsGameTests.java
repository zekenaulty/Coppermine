package dev.zythis.coppermine;

import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CombatTacticsGameTests {
    private static Zombie foe(GameTestHelper h, int x, int z) {
        var mob = EntityType.ZOMBIE.create(h.getLevel());
        var at = h.absolutePos(new BlockPos(x, 4, z));
        mob.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setPersistenceRequired();
        mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
        mob.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0);
        mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        mob.setHealth(100);
        h.assertTrue(h.getLevel().addFreshEntity(mob), "target failed to spawn");
        return mob;
    }

    private static void learn(GameTestHelper h, ServerPlayer player, SkillTrees.Skill skill, String root, String id) {
        Copperline.child(Copperline.data(player), skill.ledger()).putLong("Marks", 10000);
        h.assertFalse(SkillTrees.purchase(player, id).success(), "could skip prerequisite on " + id);
        for (String talent : new String[]{ root, root, id }) {
            var result = SkillTrees.purchase(player, talent);
            h.assertTrue(result.success(), talent + " failed " + result.message());
        }
        h.assertFalse(SkillTrees.purchase(player, id).success(), "could buy twice " + id);
    }

    private static ServerPlayer guard(GameTestHelper h, int held) {
        var p = DefensePracticeGameTests.actor(h);
        learn(h, p, SkillTrees.Skill.DEFENSE, "defense_bracing", "defense_deflect");
        learn(h, p, SkillTrees.Skill.SWORDSMANSHIP, "sword_guard", "sword_riposte");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        for (int i = 0; i < 25; i++) p.doTick();
        p.startUsingItem(InteractionHand.OFF_HAND);
        for (int i = 0; i < held; i++) p.doTick();
        p.setYRot(0);
        p.setXRot(0);
        p.setOnGround(true);
        h.assertTrue(p.isBlocking() && p.getTicksUsingItem() == held, "shield timing fixture");
        return p;
    }

    @GameTest(template = "test_room")
    public static void deflectionFollowsNativeDirectionTimingAndTheFinalShieldDecision(GameTestHelper h) {
        var front = foe(h, 3, 5);
        var back = foe(h, 3, 1);
        var attack = h.getLevel().damageSources().mobAttack(front);
        var early = guard(h, 6);
        early.hurt(attack, 8);
        h.assertTrue(early.getHealth() == 100 && early.getOffhandItem().getDamageValue() == 0
            && DefenseSkill.marks(early) == 10000 && CombatTactics.ready(early, front), "timed block did not protect shield");
        var late = guard(h, 15);
        late.hurt(attack, 8);
        h.assertTrue(late.getHealth() == 100 && late.getOffhandItem().getDamageValue() > 0, "held shield avoided wear");
        var rear = guard(h, 6);
        rear.hurt(h.getLevel().damageSources().mobAttack(back), 8);
        h.assertTrue(rear.getHealth() < 100 && !CombatTactics.ready(rear, back), "rear attack counted as a block");
        var denied = guard(h, 6);
        var partial = guard(h, 6);
        partial.getAttribute(Attributes.MAX_ABSORPTION).setBaseValue(20);
        partial.setAbsorptionAmount(20);
        Consumer<LivingShieldBlockEvent> reject = event -> {
            if (event.getEntity() == denied) event.setBlocked(false);
            if (event.getEntity() == partial) event.setBlockedDamage(2);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, reject);
        try {
            partial.hurt(attack, 8);
            h.assertTrue(partial.getHealth() == 100 && partial.getAbsorptionAmount() < 20 && !CombatTactics.ready(partial, front),
                "absorption turned a partial block into a full Riposte");
            denied.hurt(attack, 8);
            h.assertTrue(denied.getHealth() < 100 && !CombatTactics.ready(denied, front), "refused block armed Riposte");
        } finally {
            NeoForge.EVENT_BUS.unregister(reject);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 50)
    public static void riposteRequiresOneChargedHitOnTheBlockedMonsterAndExpires(GameTestHelper h) {
        var foe = foe(h, 3, 5);
        var other = foe(h, 6, 2);
        var player = guard(h, 6);
        var attack = h.getLevel().damageSources().mobAttack(foe);
        player.hurt(attack, 8);
        player.stopUsingItem();
        h.assertTrue(CombatTactics.ready(player, foe) && !CombatTactics.ready(player, other), "wrong opening target");
        int[] pushes = {0};
        Consumer<LivingKnockBackEvent> observe = event -> {
            if (event.getEntity() == foe && Math.abs(event.getOriginalStrength() - .8f) < .001) pushes[0]++;
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, observe);
        try {
            player.resetAttackStrengthTicker();
            player.attack(foe);
            h.assertTrue(pushes[0] == 0 && CombatTactics.ready(player, foe), "weak hit used the opening");
            for (int i = 0; i < 2; i++) {
                for (int j = 0; j < 20; j++) player.doTick();
                player.setOnGround(true);
                player.setSprinting(false);
                player.setDeltaMovement(Vec3.ZERO);
                foe.invulnerableTime = 0;
                float before = foe.getHealth();
                player.attack(foe);
                h.assertTrue(Math.abs(before - foe.getHealth() - player.getAttributeValue(Attributes.ATTACK_DAMAGE)) < .001,
                    "Riposte added damage");
                h.assertTrue(pushes[0] == 1 && !CombatTactics.ready(player, foe), "Riposte did not fire exactly once");
            }
        } finally {
            NeoForge.EVENT_BUS.unregister(observe);
        }
        var waiting = guard(h, 6);
        waiting.hurt(attack, 8);
        h.assertTrue(CombatTactics.ready(waiting, foe), "second player missing independent opening");
        h.runAfterDelay(31, () -> {
            h.assertFalse(CombatTactics.ready(waiting, foe), "expired opening still active");
            h.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void outnumberedCueOnlyCountsVisibleMobsTargetingThisPlayer(GameTestHelper h) {
        var player = DefensePracticeGameTests.actor(h);
        learn(h, player, SkillTrees.Skill.COMBAT, "combat_guard", "combat_outnumbered");
        var first = foe(h, 2, 5);
        var second = foe(h, 4, 5);
        var third = foe(h, 5, 3);
        first.setTarget(player);
        second.setTarget(player);
        long now = player.server.overworld().getGameTime();
        h.assertFalse(CombatTactics.warn(player, now), "idle hostile counted as an attacker");
        third.setTarget(player);
        third.setInvisible(true);
        h.assertFalse(CombatTactics.warn(player, now), "invisible attacker revealed");
        third.setInvisible(false);
        player.hurt(h.getLevel().damageSources().mobAttack(first), 5);
        h.assertFalse(CombatTactics.warn(player, now + 99), "hit failed to warn or cooldown ended early");
        h.assertTrue(CombatTactics.warn(player, now + 100), "three visible attackers did not rearm");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void tacticalChoicesDoNotAddAGuardLayerOverExistingMasteries(GameTestHelper h) {
        var player = guard(h, 6);
        player.stopUsingItem();
        learn(h, player, SkillTrees.Skill.COMBAT, "combat_guard", "combat_outnumbered");
        Copperline.child(Copperline.data(player), "Combat").putLong("Marks", 400000);
        for (String talent : new String[]{"defense_guard", "combat_guard", "sword_guard", "combat_recovery", "combat_endurance_mastery"}) {
            int limit = talent.equals("combat_recovery") ? 3 : talent.equals("combat_endurance_mastery") ? 20 : 5;
            for (int i = SkillTrees.rank(player, talent); i < limit; i++)
                h.assertTrue(SkillTrees.purchase(player, talent).success(), "could not buy " + talent);
        }
        var source = h.getLevel().damageSources().mobAttack(foe(h, 3, 5));
        var plain = DefensePracticeGameTests.actor(h);
        plain.hurt(source, 10);
        player.hurt(source, 10);
        // 15% Combat, 15% sword, 10% Defense, 5% for 20 Battle Endurance ranks.
        h.assertTrue(plain.getHealth() < 100 && Math.abs(100 - player.getHealth() - .55 * (100 - plain.getHealth())) < .001,
            "tactics changed the additive guard or applied its protection twice");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nonHostileAllowanceRecoversOverTimeWithoutBankingOverflows(GameTestHelper h) {
        var data = new CompoundTag();
        h.assertTrue(DefenseSkill.limitHazards(data, 0, 100, 16) == 16
            && DefenseSkill.limitHazards(data, 1, 100, 16) == 8, "first accident or burst allowance changed");
        data = data.copy();
        h.assertTrue(DefenseSkill.limitHazards(data, 2, 0, 16) == 16, "unlimited profile inherited a cap");
        h.assertTrue(DefenseSkill.limitHazards(data, 99, 100, 16) == 0
            && DefenseSkill.limitHazards(data, 100, 100, 16) == 1
            && DefenseSkill.limitHazards(data, 1100, 100, 16) == 10, "allowance failed to refill at one per 100 ticks");
        var farm = new CompoundTag();
        double paid = 0;
        for (long tick = 0; tick < 72000; tick += 20) paid += DefenseSkill.limitHazards(farm, tick, 100, 2);
        h.assertTrue(paid == 743, "first hour of one HP per second should credit 24 + 719 points");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void successiveHazardsShareOneSavedLimitWhileMonsterHitsStillTrainArmor(GameTestHelper h) {
        var player = DefensePracticeGameTests.actor(h);
        var chest = new ItemStack(EquipmentContent.CHEST.get());
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        player.doTick();
        var sources = h.getLevel().damageSources();
        player.hurt(sources.fall(), 8);
        h.runAfterDelay(1, () -> {
            player.invulnerableTime = 0;
            player.hurt(sources.fall(), 8);
        });
        h.runAfterDelay(2, () -> {
            var copy = DefensePracticeGameTests.actor(h);
            copy.load(player.saveWithoutId(new CompoundTag()));
            var armor = copy.getItemBySlot(EquipmentSlot.CHEST);
            copy.invulnerableTime = 0;
            copy.hurt(sources.inWall(), 4);
            h.assertTrue(DefenseSkill.marks(copy) == 24 && EquipmentProgress.defenseExperience(armor) == 24,
                "changing hazard, armor or player save refreshed the allowance");
            copy.invulnerableTime = 0;
            copy.hurt(sources.mobAttack(foe(h, 3, 5)), 8);
            h.assertTrue(DefenseSkill.marks(copy) > 24 && EquipmentProgress.defenseExperience(armor) == DefenseSkill.marks(copy),
                "a blocked environmental award suppressed real combat practice");
            h.succeed();
        });
    }
}
