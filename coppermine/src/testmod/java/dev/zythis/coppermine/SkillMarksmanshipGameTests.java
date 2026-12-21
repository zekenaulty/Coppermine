package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native bow releases bridge the shared practice ledger and its purchased passives without depending on the pistol. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class SkillMarksmanshipGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;
    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "TreeArcher"));
        var at = h.absolutePos(new BlockPos(3, 4, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5); player.setNoGravity(true);
        player.setShiftKeyDown(false); player.setGameMode(GameType.SURVIVAL); player.setYRot(0); player.setXRot(0);
        return player;
    }
    private static void marks(ServerPlayer player, long marks) { Copperline.child(Copperline.data(player), "Marksmanship").putLong("Marks", marks); }
    private static Zombie enemy(GameTestHelper h) {
        var zombie = EntityType.ZOMBIE.create(h.getLevel()); var at = h.absolutePos(new BlockPos(3, 4, 6));
        zombie.setPos(at.getX() + .5, at.getY(), at.getZ() + .5); zombie.setNoAi(true); zombie.setNoGravity(true);
        zombie.setPersistenceRequired(); zombie.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60); zombie.setHealth(60);
        zombie.getAttribute(Attributes.ARMOR).setBaseValue(0);
        h.assertTrue(h.getLevel().addFreshEntity(zombie), "native hostile target could not enter the test level");
        return zombie;
    }
    private static AbstractArrow fire(GameTestHelper h, ServerPlayer player, boolean crossbow) {
        var area = player.getBoundingBox().inflate(12);
        var prior = h.getLevel().getEntitiesOfClass(AbstractArrow.class, area).stream().map(Projectile::getUUID).collect(Collectors.toSet());
        var weapon = new ItemStack(crossbow ? Items.CROSSBOW : Items.BOW); player.setItemInHand(MAIN, weapon);
        player.getInventory().setItem(1, new ItemStack(Items.ARROW, 2));
        h.assertTrue(player.gameMode.useItem(player, player.level(), weapon, MAIN).consumesAction() && player.isUsingItem(),
            "native ranged use never started");
        int ticks = crossbow ? CrossbowItem.getChargeDuration(weapon, player) + 1 : 21;
        for (int i = 0; i < ticks; i++) player.doTick();
        player.releaseUsingItem();
        if (crossbow) {
            h.assertTrue(CrossbowItem.isCharged(weapon), "native crossbow did not load its arrow");
            player.gameMode.useItem(player, player.level(), weapon, MAIN);
            h.assertTrue(!CrossbowItem.isCharged(weapon), "native crossbow retained its paid chamber after firing");
        }
        var arrows = h.getLevel().getEntitiesOfClass(AbstractArrow.class, area, a -> a.getOwner() == player && !prior.contains(a.getUUID()));
        h.assertTrue(arrows.size() == 1 && player.getInventory().getItem(1).getCount() == 1,
            "native firing did not consume exactly one arrow and create one player-owned projectile");
        var arrow = arrows.getFirst(); arrow.setCritArrow(false); arrow.setNoGravity(true); arrow.setDeltaMovement(new Vec3(0, 0, 3));
        return arrow;
    }
    private static void fly(Projectile projectile) { for (int i = 0; i < 6 && !projectile.isRemoved(); i++) projectile.tick(); }

    @GameTest(template="test_room", timeoutTicks=80)
    public static void skillTreeNativeBowsAndCrossbowsFundOneWalletWithoutSpendingPracticeOrTrainingAHeldSword(GameTestHelper h) {
        // Repeated registration requests from independently landing features must remain harmless.
        MarksmanshipSkill.register(null); MarksmanshipSkill.register(null);
        var player = actor(h); marks(player, 128); player.giveExperiencePoints(300);
        long money = MiningShop.points(player);
        for (boolean crossbow : new boolean[]{false, true}) {
            var target = enemy(h); var arrow = fire(h, player, crossbow);
            double damage = Math.ceil(arrow.getDeltaMovement().length() * arrow.getBaseDamage());
            h.assertTrue(MarksmanshipSkill.shotRank(arrow) == 2, "native launch did not retain the player's shared rank");
            player.setItemInHand(MAIN, new ItemStack(Items.IRON_SWORD)); fly(arrow);
            h.assertTrue(Math.abs((60 - target.getHealth()) - damage * 1.02) < .002,
                "ordinary bow/crossbow did not receive exactly one shared rank bonus");
            arrow.discard(); target.discard();
        }
        h.assertTrue(MarksmanshipSkill.marks(player) == 136 && SkillTrees.earned(player, SkillTrees.Skill.MARKSMANSHIP) == 136
            && SkillTrees.available(player, SkillTrees.Skill.MARKSMANSHIP) == 136 && CombatSkills.marks(player, true) == 0,
            "native ranged hits duplicated marks, failed to fund the tree, or trained the sword swapped into hand");
        var result = SkillTrees.purchase(player, "marksmanship_ballistics");
        h.assertTrue(result.success() && SkillTrees.spent(player, SkillTrees.Skill.MARKSMANSHIP) == 24
            && SkillTrees.available(player, SkillTrees.Skill.MARKSMANSHIP) == 112 && MarksmanshipSkill.marks(player) == 136
            && MarksmanshipSkill.rank(player) == 2 && MiningShop.points(player) == money,
            "purchasing a passive consumed lifetime ranged practice, changed rank, or spent vanilla XP");
        var target = enemy(h); var arrow = fire(h, player, false);
        double damage = Math.ceil(arrow.getDeltaMovement().length() * arrow.getBaseDamage()); fly(arrow);
        h.assertTrue(Math.abs((60 - target.getHealth()) - damage * 1.02 * 1.03) < .002
            && MarksmanshipSkill.marks(player) == 140 && SkillTrees.available(player, SkillTrees.Skill.MARKSMANSHIP) == 116,
            "the purchased talent did not reach a later real projectile or interrupted subsequent practice earnings");
        arrow.discard(); target.discard(); h.succeed();
    }

    @GameTest(template="test_room", timeoutTicks=80)
    public static void skillTreeSavedProjectileKeepsItsLaunchRankAndTalentWhileTargetCreditRemainsOnceOnly(GameTestHelper h) {
        var player = actor(h); marks(player, 128);
        h.assertTrue(SkillTrees.purchase(player, "marksmanship_ballistics").success(), "first launch talent could not be purchased");
        var arrow = fire(h, player, false); arrow.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(MarksmanshipSkill.shotRank(arrow) == 2, "launch rank was not captured");
        marks(player, 3200);
        h.assertTrue(SkillTrees.purchase(player, "marksmanship_ballistics").success(), "later practice could not fund the second talent rank");
        var saved = arrow.saveWithoutId(new CompoundTag()); arrow.discard();
        var restored = EntityType.ARROW.create(h.getLevel()); restored.load(saved); restored.setOwner(player);
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(restored, h.getLevel(), true));
        player.setItemInHand(MAIN, new ItemStack(Items.IRON_SWORD)); var target = enemy(h);
        target.hurt(h.getLevel().damageSources().arrow(restored, player), 8);
        h.assertTrue(MarksmanshipSkill.shotRank(restored) == 2 && Math.abs((60 - target.getHealth()) - 8 * 1.02 * 1.03) < .002
            && MarksmanshipSkill.marks(player) == 3204 && CombatSkills.marks(player, true) == 0,
            "save/load, later purchases or a held sword changed the original projectile's rank, talent or practice owner");
        saved = restored.saveWithoutId(new CompoundTag()); restored.discard();
        restored = EntityType.ARROW.create(h.getLevel()); restored.load(saved); restored.setOwner(player);
        NeoForge.EVENT_BUS.post(new EntityJoinLevelEvent(restored, h.getLevel(), true));
        target.setHealth(60); target.invulnerableTime = 0;
        target.hurt(h.getLevel().damageSources().arrow(restored, player), 8);
        h.assertTrue(MarksmanshipSkill.marks(player) == 3204, "saved projectile credited its previous target twice");
        target.discard(); target = enemy(h); target.hurt(h.getLevel().damageSources().arrow(restored, player), 8);
        h.assertTrue(MarksmanshipSkill.marks(player) == 3208 && SkillTrees.spent(player, SkillTrees.Skill.MARKSMANSHIP) == 72
            && SkillTrees.available(player, SkillTrees.Skill.MARKSMANSHIP) == 3136,
            "a distinct piercing-style target did not earn exactly one new shared practice award");
        restored.discard(); target.discard(); h.succeed();
    }
}
