package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;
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
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native attacks, launches, breaks and surveys verify the effects behind the purchasable tree. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class SkillPassiveGameTests {
    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "PassiveTester"));
        var wire = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) {}
        };
        player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false); player.setNoGravity(true);
        var at = h.absolutePos(new BlockPos(3, 4, 2)); player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setYRot(0); player.setXRot(0); player.setOnGround(true); player.getFoodData().setFoodLevel(17);
        return player;
    }
    private static void fund(ServerPlayer player, SkillTrees.Skill skill) {
        var data = Copperline.child(Copperline.data(player), skill.ledger());
        if (skill == SkillTrees.Skill.EXPLORATION) data.putLong("Charted", 2500); else data.putLong("Marks", 10000);
    }
    private static void buy(GameTestHelper h, ServerPlayer player, String id, int count) {
        for (int i = 0; i < count; i++) {
            var result = SkillTrees.purchase(player, id);
            h.assertTrue(result.success(), id + ": " + result.message());
        }
    }
    private static Zombie enemy(GameTestHelper h, int z, float health) {
        return enemy(h, new BlockPos(3, 4, z), health);
    }
    private static Zombie enemy(GameTestHelper h, BlockPos relative, float health) {
        var target = EntityType.ZOMBIE.create(h.getLevel()); var at = h.absolutePos(relative);
        target.setPos(at.getX() + .5, at.getY(), at.getZ() + .5); target.setNoAi(true); target.setNoGravity(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(health); target.setHealth(health);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0); target.setPersistenceRequired();
        h.assertTrue(h.getLevel().addFreshEntity(target), "hostile did not enter world"); return target;
    }
    private static void ready(ServerPlayer player) {
        player.setSprinting(false); player.fallDistance = 0;
        for (int i = 0; i < 30; i++) player.doTick();
        player.setOnGround(true); player.setDeltaMovement(Vec3.ZERO);
    }
    private static void close(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < .003, message + ": expected " + expected + ", got " + actual);
    }

    @GameTest(template = "test_room")
    public static void clockworkBladeTrainsAndAppliesSwordSkillsOnlyWhileUsable(GameTestHelper h) {
        var player = actor(h);
        var tool = OmniToolGameTests.fresh();
        var fitting = new ItemStack(ToolmakingContent.CLOCKWORK_BLADE.get());
        h.assertTrue(ToolmakingMenu.planAtTable(tool, fitting, player, false, false).status() == ToolmakingMenu.NEEDS_MODULE,
            "blade bypassed the Toolmaking Module");
        var plan = ToolmakingMenu.planAtTable(tool, fitting, player, false, true);
        var fitted = plan.result();
        h.assertTrue(plan.materialUse() == 1 && PassiveSkillEffects.sword(fitted) && !PassiveSkillEffects.sword(tool)
            && OmniTool.room(fitted) == OmniTool.room(tool) - 1, "fitting did not spend exactly one slot on the result");
        h.assertTrue(ToolmakingMenu.planAtTable(fitted, fitting, player, false, true).status() == ToolmakingMenu.AT_MAX,
            "duplicate blade accepted");
        fund(player, SkillTrees.Skill.SWORDSMANSHIP);
        buy(h, player, "sword_edge", 2);
        long before = CombatSkills.marks(player, true);
        player.setItemInHand(InteractionHand.MAIN_HAND, fitted);
        ready(player);
        var target = enemy(h, 5, 100);
        double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        player.attack(target);
        close(h, 100 - target.getHealth(), base * 1.06, "blade did not apply Tempered Edge exactly once");
        target.discard();
        h.assertTrue(CombatSkills.marks(player, true) == before + 4 && CombatSkills.marks(player, false) == 4,
            "fitted tool did not train both skills");
        fitted.setDamageValue(fitted.getMaxDamage() - 1);
        h.assertTrue(!PassiveSkillEffects.sword(fitted), "broken blade still qualifies");
        fitted.setDamageValue(0);
        h.assertTrue(PassiveSkillEffects.sword(fitted), "repair lost blade");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nativeSwordChargeUsesAdditiveBonusesAndOnlySuccessfulMeleeTrainsTheSword(GameTestHelper h) {
        var player = actor(h); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)); ready(player);
        player.giveExperiencePoints(215); int currency = player.totalExperience;
        var target = enemy(h, 5, 100); double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        player.attack(target);
        close(h, 100 - target.getHealth(), base, "rank-zero talents changed ordinary sword damage");
        h.assertTrue(CombatSkills.marks(player, false) == 4 && CombatSkills.marks(player, true) == 4,
            "native sword hit did not train both separate skills"); target.discard();

        fund(player, SkillTrees.Skill.COMBAT); fund(player, SkillTrees.Skill.SWORDSMANSHIP);
        buy(h, player, "combat_slayer", 1); buy(h, player, "sword_edge", 2); buy(h, player, "sword_precision", 1);
        ready(player); target = enemy(h, 5, 100); player.attack(target);
        close(h, 100 - target.getHealth(), base * 1.14, "charged strike did not add 3%, 6% and 5% once"); target.discard();

        ready(player); player.resetAttackStrengthTicker();
        float charge = player.getAttackStrengthScale(.5f); target = enemy(h, 5, 100); player.attack(target);
        close(h, 100 - target.getHealth(), base * (.2 + charge * charge * .8) * 1.09,
            "uncharged strike received the measured-strike bonus"); target.discard();
        long swordMarks = CombatSkills.marks(player, true), combatMarks = CombatSkills.marks(player, false);
        var animal = EntityType.COW.create(h.getLevel()); animal.setPos(player.position().add(0, 0, 2));
        h.getLevel().addFreshEntity(animal); ready(player); player.attack(animal); animal.discard();
        h.assertTrue(CombatSkills.marks(player, true) == swordMarks && CombatSkills.marks(player, false) == combatMarks,
            "a passive animal trained a monster-combat skill");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE)); ready(player);
        target = enemy(h, 5, 100); player.attack(target); target.discard();
        h.assertTrue(CombatSkills.marks(player, true) == swordMarks && CombatSkills.marks(player, false) == combatMarks + 4
            && player.totalExperience == currency, "axe damage trained a sword or practice changed shop XP");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void monsterPracticeHasAPersistedVictimBudgetAndRecoveryCannotRepeatWithinFiveSeconds(GameTestHelper h) {
        var player = actor(h); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        fund(player, SkillTrees.Skill.COMBAT); buy(h, player, "combat_guard", 2); buy(h, player, "combat_recovery", 3);
        player.setHealth(10); var target = enemy(h, 5, 500);
        Zombie[] restoredTarget = {null};
        for (int i = 1; i <= 10; i++) h.runAfterDelay(i * 2, () -> {
            ready(player); target.invulnerableTime = 0; player.attack(target);
        });
        h.runAfterDelay(24, () -> {
            h.assertTrue(CombatSkills.marks(player, false) == 10032 && CombatSkills.marks(player, true) == 32,
                "repeated damage to one monster bypassed its eight-hit practice budget");
            var saved = target.saveWithoutId(new CompoundTag()); target.discard();
            var restored = EntityType.ZOMBIE.create(h.getLevel()); restored.load(saved); h.getLevel().addFreshEntity(restored);
            restoredTarget[0] = restored;
            ready(player); restored.invulnerableTime = 0; player.attack(restored);
            h.assertTrue(CombatSkills.marks(player, false) == 10032, "save/reload reset the victim's practice budget");
            restored.setHealth(1); restored.invulnerableTime = 0; ready(player); player.attack(restored);
        });
        h.runAfterDelay(26, () -> {
            var restored = restoredTarget[0];
            h.assertTrue(CombatSkills.marks(player, false) == 10040, "hostile kill did not pay its one separate bonus");
            close(h, player.getHealth(), 11.5, "kill recovery failed its purchased amount");
            long paid = CombatSkills.marks(player, false);
            NeoForge.EVENT_BUS.post(new LivingDeathEvent(restored, h.getLevel().damageSources().playerAttack(player)));
            h.assertTrue(CombatSkills.marks(player, false) == paid, "replayed death granted another kill award");
            var second = enemy(h, 5, 1); ready(player); player.attack(second);
            restored.discard();
            h.runAfterDelay(2, () -> {
                close(h, player.getHealth(), 11.5, "another immediate kill bypassed recovery's world-time cooldown");
                h.assertTrue(CombatSkills.marks(player, false) == 10052, "replayed death duplicated the first kill's award");
                second.discard(); h.succeed();
            });
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aLateDeathCancellationCannotPayKillExperienceOrRecovery(GameTestHelper h) {
        var player = actor(h); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        fund(player, SkillTrees.Skill.COMBAT); buy(h, player, "combat_guard", 2); buy(h, player, "combat_recovery", 3);
        player.setHealth(10); var target = enemy(h, 5, 1); var id = target.getUUID();
        Consumer<LivingDeathEvent> cancel = event -> {
            if (event.getEntity().getUUID().equals(id)) { event.setCanceled(true); event.getEntity().setHealth(1); }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, cancel);
        var releaseCancel = TestResources.listener(cancel);
        ready(player); player.attack(target);
        h.runAfterDelay(2, () -> {
            try {
                h.assertTrue(target.getHealth() == 1 && CombatSkills.marks(player, false) == 10004,
                    "a later LOWEST cancellation allowed a kill award for the surviving monster");
                close(h, player.getHealth(), 10, "a canceled death granted recovery");
                h.succeed();
            } finally { releaseCancel.run(); target.discard(); }
        });
    }

    @GameTest(template = "test_room")
    public static void canceledShieldedAlliedAndCreativeAttacksKeepNativeProtectionAndEarnNoPractice(GameTestHelper h) {
        var player = actor(h); player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        var target = enemy(h, 5, 100); var id = target.getUUID();
        Consumer<LivingIncomingDamageEvent> cancel = event -> { if (event.getEntity().getUUID().equals(id)) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, cancel);
        try { ready(player); player.attack(target); }
        finally { NeoForge.EVENT_BUS.unregister(cancel); }
        h.assertTrue(target.getHealth() == 100 && CombatSkills.marks(player, false) == 0 && CombatSkills.marks(player, true) == 0,
            "canceled damage changed health or earned practice");
        // Advancing the native shield timer also ticks sunlight damage. A pumpkin prevents sunburn without
        // adding armor, so the following checks measure only the real sword strike and native shield.
        target.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        target.setYRot(180); target.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
        target.startUsingItem(InteractionHand.OFF_HAND); for (int i = 0; i < 6; i++) target.tick();
        ready(player);
        h.assertTrue(target.getHealth() == 100, "shield preparation changed target health; health=" + target.getHealth()
            + ", burning=" + target.isOnFire());
        h.assertTrue(target.getAttributeValue(Attributes.ARMOR) == 0, "sun-protection headgear changed fixture armor");
        h.assertTrue(target.isBlocking() && target.isDamageSourceBlocked(h.getLevel().damageSources().playerAttack(player)),
            "native shield was not ready or facing the attacker; useTicks=" + target.getTicksUsingItem()
                + ", target=" + target.position() + ", attacker=" + player.position() + ", yaw=" + target.getYRot());
        player.attack(target);
        long blockedCombat = CombatSkills.marks(player, false), blockedSword = CombatSkills.marks(player, true);
        h.assertTrue(target.getHealth() == 100, "blocked native sword strike damaged health; health=" + target.getHealth()
            + ", combat=" + blockedCombat + ", sword=" + blockedSword + ", burning=" + target.isOnFire());
        h.assertTrue(blockedCombat == 0 && blockedSword == 0,
            "blocked native sword strike earned practice; combat=" + blockedCombat + ", sword=" + blockedSword);
        target.stopUsingItem(); target.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); target.invulnerableTime = 0;
        var team = h.getLevel().getScoreboard().addPlayerTeam("passive_" + UUID.randomUUID().toString().substring(0, 8));
        try {
            h.getLevel().getScoreboard().addPlayerToTeam(player.getScoreboardName(), team);
            h.getLevel().getScoreboard().addPlayerToTeam(target.getScoreboardName(), team);
            ready(player); player.attack(target);
            h.assertTrue(CombatSkills.marks(player, false) == 0 && CombatSkills.marks(player, true) == 0,
                "an allied hostile trained combat");
        } finally { h.getLevel().getScoreboard().removePlayerTeam(team); }
        player.setGameMode(GameType.CREATIVE); target.invulnerableTime = 0; ready(player); player.attack(target);
        h.assertTrue(CombatSkills.marks(player, false) == 0 && CombatSkills.marks(player, true) == 0, "creative hit earned practice");
        target.discard(); h.succeed();
    }

    private static AbstractArrow fireBow(GameTestHelper h, ServerPlayer player) {
        var box = player.getBoundingBox().inflate(24);
        var before = h.getLevel().getEntitiesOfClass(AbstractArrow.class, box).stream().map(Projectile::getUUID).collect(Collectors.toSet());
        var bow = new ItemStack(Items.BOW); player.setItemInHand(InteractionHand.MAIN_HAND, bow);
        player.getInventory().setItem(1, new ItemStack(Items.ARROW, 2));
        h.assertTrue(player.gameMode.useItem(player, player.level(), bow, InteractionHand.MAIN_HAND).consumesAction(), "bow use did not start");
        for (int i = 0; i < 21; i++) player.doTick(); player.releaseUsingItem();
        var arrows = h.getLevel().getEntitiesOfClass(AbstractArrow.class, box, arrow -> arrow.getOwner() == player && !before.contains(arrow.getUUID()));
        h.assertTrue(arrows.size() == 1 && player.getInventory().getItem(1).getCount() == 1, "native release did not pay one arrow");
        var arrow = arrows.getFirst(); arrow.setCritArrow(false); arrow.setNoGravity(true);
        arrow.setDeltaMovement(player.getLookAngle().scale(3));
        return arrow;
    }
    private static void fly(AbstractArrow arrow) { for (int i = 0; i < 7 && !arrow.isRemoved(); i++) arrow.tick(); }

    @GameTest(template = "test_room")
    public static void paidRangedLaunchesKeepTheirAdditiveTalentsAcrossRefundsWeaponSwapsAndSaving(GameTestHelper h) {
        var player = actor(h); fund(player, SkillTrees.Skill.MARKSMANSHIP); fund(player, SkillTrees.Skill.COMBAT);
        // The room is only eight blocks wide. Keep the long range above its own footprint so neighboring
        // concurrent structures cannot intercept the native projectile outside this test's horizontal bounds.
        var firing = h.absolutePos(new BlockPos(3, 32, 3));
        player.setPos(firing.getX() + .5, firing.getY(), firing.getZ() + .5); player.setXRot(-90);
        var targetPosition = new BlockPos(3, 48, 3);
        var control = enemy(h, targetPosition, 100); var first = fireBow(h, player);
        h.assertTrue(control.position().distanceTo(first.position()) > 12, "native range did not qualify for Longshot");
        fly(first);
        double base = 100 - control.getHealth(); h.assertTrue(base > 0, "native control arrow missed"); first.discard(); control.discard();
        buy(h, player, "combat_slayer", 1);
        buy(h, player, "marksmanship_ballistics", 2); buy(h, player, "marksmanship_skirmisher", 2);
        buy(h, player, "marksmanship_longshot", 1); buy(h, player, "marksmanship_opening", 1);
        var target = enemy(h, targetPosition, 100); var arrow = fireBow(h, player);
        var saved = arrow.saveWithoutId(new CompoundTag()); arrow.discard();
        SkillTrees.reset(player, SkillTrees.Skill.COMBAT); SkillTrees.reset(player, SkillTrees.Skill.MARKSMANSHIP);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        var restored = EntityType.ARROW.create(h.getLevel()); restored.load(saved); restored.setOwner(player);
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(restored, h.getLevel(), true)); fly(restored);
        close(h, 100 - target.getHealth(), base * 1.21, "saved shot lost its 3%+6%+6%+6% launch snapshot after respec");
        h.assertTrue(CombatSkills.marks(player, true) == 0, "ranged damage trained the sword held at impact");
        long combat = CombatSkills.marks(player, false); target.setHealth(100); target.invulnerableTime = 0;
        target.hurt(h.getLevel().damageSources().arrow(restored, player), 5);
        h.assertTrue(CombatSkills.marks(player, false) == combat, "one saved projectile practiced twice on the same victim");
        restored.discard(); target.discard();
        var legacy = new Arrow(h.getLevel(), player, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(legacy, h.getLevel(), true)); target = enemy(h, 5, 100);
        target.hurt(h.getLevel().damageSources().arrow(legacy, player), 5);
        h.assertTrue(CombatSkills.marks(player, false) == combat, "legacy projectile enrolled retroactively on load");
        legacy.discard(); target.discard(); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nativeBreakSpeedSelectsOneOmniFunctionAndKeepsWrongToolsUnchanged(GameTestHelper h) {
        var player = actor(h); player.setOnGround(true);
        var stone = Blocks.STONE.defaultBlockState(); var log = Blocks.OAK_LOG.defaultBlockState();
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        double basePick = player.getDigSpeed(stone, player.blockPosition());
        fund(player, SkillTrees.Skill.MINING); fund(player, SkillTrees.Skill.HARVEST);
        buy(h, player, "mining_rhythm", 2); buy(h, player, "harvest_rhythm", 5);
        close(h, player.getDigSpeed(stone, player.blockPosition()), basePick * 1.1, "native pick calculation missed its synced talent");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK));
        close(h, player.getDigSpeed(stone, player.blockPosition()), 1, "wrong tool received a pickaxe benefit");
        var omni = new ItemStack(ToolmakingContent.OMNI_TOOL.get()); OmniTool.identify(omni); OmniTool.refresh(omni);
        player.setItemInHand(InteractionHand.MAIN_HAND, omni);
        double withStone = player.getDigSpeed(stone, player.blockPosition()), withLog = player.getDigSpeed(log, player.blockPosition());
        SkillTrees.reset(player, SkillTrees.Skill.MINING); SkillTrees.reset(player, SkillTrees.Skill.HARVEST);
        close(h, withStone, player.getDigSpeed(stone, player.blockPosition()) * 1.1, "Omni stone doubled up mining and timber bonuses");
        close(h, withLog, player.getDigSpeed(log, player.blockPosition()) * 1.25, "Omni timber used its right-click mode or mining bonus");
        h.assertTrue(PassiveSkillEffects.MINING_SPEED.value().isClientSyncable()
            && PassiveSkillEffects.HARVEST_SPEED.value().isClientSyncable() && PassiveSkillEffects.UNDERWATER_MINING.value().isClientSyncable(),
            "block speed values are not transmitted to native client prediction");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void weaponAndBuildingAttributesFollowCurrentHandsAndResetWithoutGrantingHealth(GameTestHelper h) {
        var player = actor(h); for (var skill : SkillTrees.Skill.values()) if (skill != SkillTrees.Skill.GENERAL) fund(player, skill);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)); ready(player);
        double swordSpeed = player.getAttributeValue(Attributes.ATTACK_SPEED);
        buy(h, player, "sword_guard", 2); buy(h, player, "sword_tempo", 3);
        close(h, player.getAttributeValue(Attributes.ATTACK_SPEED), swordSpeed * 1.12, "tempo scaled vanilla base four instead of actual sword speed");
        buy(h, player, "building_place", 2); buy(h, player, "building_reach", 3);
        double reach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_BRICKS)); player.doTick();
        close(h, player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), reach + .6, "placeable-block reach was not applied on hand change");
        h.assertTrue(!player.getAttribute(Attributes.ATTACK_SPEED).hasModifier(Copperline.id("passive_sword_tempo")),
            "sword speed leaked onto an unrelated held item");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); player.doTick();
        close(h, player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), reach, "reach remained after removing the block");
        buy(h, player, "combat_slayer", 2); buy(h, player, "combat_guard", 2);
        buy(h, player, "combat_execution", 1); buy(h, player, "combat_recovery", 1);
        player.setHealth(10); buy(h, player, "combat_hearts", 1);
        close(h, player.getHealth(), 10, "adding maximum health healed the player");
        SkillTrees.reset(player, SkillTrees.Skill.COMBAT); close(h, player.getMaxHealth(), 20, "refund left bonus health attribute");
        close(h, player.getHealth(), 10, "refund altered an already below-cap health amount"); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void wholeHeartHealthSurvivesNativeSaveAndReloadWithoutCreatingARespecHeal(GameTestHelper h) {
        var player = actor(h); fund(player, SkillTrees.Skill.COMBAT);
        buy(h, player, "combat_slayer", 2); buy(h, player, "combat_guard", 2);
        buy(h, player, "combat_execution", 1); buy(h, player, "combat_recovery", 1); buy(h, player, "combat_hearts", 1);
        player.setHealth(player.getMaxHealth()); float savedHealth = player.getHealth();
        h.assertTrue(savedHealth > 20, "fixture did not exercise health above the vanilla maximum");
        var saved = player.saveWithoutId(new CompoundTag()); var restored = actor(h); restored.load(saved);
        close(h, restored.getHealth(), savedHealth, "native load clamped earned health before skill attributes were restored");
        PassiveSkillEffects.refresh(restored);
        close(h, restored.getHealth(), savedHealth, "login refresh changed saved health");
        SkillTrees.reset(restored, SkillTrees.Skill.COMBAT);
        close(h, restored.getHealth(), 20, "refund did not clamp excess health");
        buy(h, restored, "combat_slayer", 2); buy(h, restored, "combat_guard", 2);
        buy(h, restored, "combat_execution", 1); buy(h, restored, "combat_recovery", 1); buy(h, restored, "combat_hearts", 1);
        close(h, restored.getHealth(), 20, "repurchasing maximum health healed refunded damage"); h.succeed();
    }

    private static int harvest(GameTestHelper h, ServerPlayer player, boolean crop) {
        var at = h.absolutePos(new BlockPos(7, 12, 7));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + 2.5);
        player.getInventory().clearContent(); player.getRandom().setSeed(91);
        var data = Copperline.child(Copperline.data(player), "Harvest"); data.putInt("Dry", 20); data.remove("LastStroke");
        h.getLevel().setBlockAndUpdate(at.below(), crop ? Blocks.FARMLAND.defaultBlockState() : Blocks.DIRT.defaultBlockState());
        h.getLevel().setBlockAndUpdate(at, crop ? Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7) : Blocks.OAK_LOG.defaultBlockState());
        h.assertTrue(player.gameMode.destroyBlock(at), "native harvest failed");
        return player.getInventory().items.stream().mapToInt(ItemStack::getCount).sum();
    }

    @GameTest(template = "test_room")
    public static void timberAndCropSpecializationsChangeRealFindsWithoutChangingSkillAwards(GameTestHelper h) {
        var normal = actor(h); var timber = actor(h); var farmer = actor(h);
        for (var player : new ServerPlayer[]{normal, timber, farmer}) fund(player, SkillTrees.Skill.HARVEST);
        buy(h, timber, "harvest_rhythm", 2); buy(h, timber, "harvest_fieldwork", 3);
        buy(h, farmer, "harvest_gleaner", 2); buy(h, farmer, "harvest_bounty", 3);
        int baseline = harvest(h, normal, false), improved = harvest(h, timber, false), unrelated = harvest(h, farmer, false);
        h.assertTrue(improved > baseline && unrelated == baseline, "timber find did not respect its specialization");
        baseline = harvest(h, normal, true); improved = harvest(h, farmer, true); unrelated = harvest(h, timber, true);
        h.assertTrue(improved > baseline && unrelated == baseline, "crop find did not respect its specialization");
        h.assertTrue(HarvestSkill.marks(normal) == 10004 && HarvestSkill.marks(timber) == 10004 && HarvestSkill.marks(farmer) == 10004,
            "material specialization multiplied lifetime XP or lost an actual harvest"); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void surveyBonusAccumulatesFractionalXpButOnlyNewSitesFundExploration(GameTestHelper h) {
        var player = actor(h); fund(player, SkillTrees.Skill.EXPLORATION);
        buy(h, player, "exploration_landing", 2); buy(h, player, "exploration_survey", 1);
        long skillBefore = SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION);
        int money = player.totalExperience;
        for (int i = 0; i < 5; i++) {
            var at = h.absolutePos(new BlockPos(10 + i, 10, 10));
            h.assertTrue(ExplorationSkill.discover(player, ExplorationSites.Type.LANDFORM, at, "passive survey"), "unique site was not recorded");
            h.assertTrue(!ExplorationSkill.discover(player, ExplorationSites.Type.LANDFORM, at, "passive survey"), "repeat site paid twice");
        }
        h.assertTrue(player.totalExperience == money + 48, "five 8-XP sites lost or duplicated the exact 20% fractional bonus");
        h.assertTrue(SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == skillBefore + 80,
            "survey currency bonus multiplied or spent exploration practice"); h.succeed();
    }
}
