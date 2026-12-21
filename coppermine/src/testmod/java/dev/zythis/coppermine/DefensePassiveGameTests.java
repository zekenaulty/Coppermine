package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Real damage, purchases, attribute removal and item saves exercise the armor/Defense tree boundary. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class DefensePassiveGameTests {
    private static ServerPlayer actor(GameTestHelper helper) {
        var player = CopperlineGameTests.actor(helper.getLevel(), new GameProfile(UUID.randomUUID(), "DefenseLearner"));
        var wire = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) {}
        };
        player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false);
        player.setNoGravity(true); player.getFoodData().setFoodLevel(17);
        var at = helper.absolutePos(new net.minecraft.core.BlockPos(3, 4, 3));
        player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        for (int i = 0; i < 61; i++) player.tick();
        return player;
    }

    private static void fund(ServerPlayer player, SkillTrees.Skill skill) {
        Copperline.child(Copperline.data(player), skill.ledger()).putLong("Marks", 10000);
    }

    private static void buy(GameTestHelper helper, ServerPlayer player, String node, int ranks) {
        for (int rank = 0; rank < ranks; rank++) {
            var result = SkillTrees.purchase(player, node);
            helper.assertTrue(result.success(), node + ": " + result.message());
        }
    }

    private static void close(GameTestHelper helper, double actual, double expected, String message) {
        helper.assertTrue(Math.abs(actual - expected) < .003, message + ": expected " + expected + ", got " + actual);
    }

    @GameTest(template="test_room")
    public static void earnedDefenseFundsItsOwnTreeWithoutSpendingArmorPracticeOrVanillaXp(GameTestHelper helper) {
        var player = actor(helper); player.giveExperiencePoints(72);
        fund(player, SkillTrees.Skill.DEFENSE); fund(player, SkillTrees.Skill.COMBAT);
        var chest = new ItemStack(EquipmentContent.CHEST.get()); EquipmentProgress.experience(chest, "Protection", 144);
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        var savedArmor = chest.copy(); int vanillaXp = player.totalExperience;
        buy(helper, player, "defense_guard", 2); buy(helper, player, "defense_bracing", 2);
        buy(helper, player, "defense_armor", 1); buy(helper, player, "defense_upkeep", 1);
        buy(helper, player, "defense_mastery", 1);
        helper.assertTrue(SkillTrees.spent(player, SkillTrees.Skill.DEFENSE) == 400
                && SkillTrees.available(player, SkillTrees.Skill.DEFENSE) == 9600
                && DefenseSkill.marks(player) == 10000 && SkillTrees.spent(player, SkillTrees.Skill.COMBAT) == 0
                && ItemStack.matches(chest, savedArmor) && player.totalExperience == vanillaXp,
            "Defense purchase spent another ledger, the armor's own practice or vanilla XP");
        var refund = SkillTrees.reset(player, SkillTrees.Skill.DEFENSE);
        helper.assertTrue(refund.success() && refund.amount() == 400
                && SkillTrees.available(player, SkillTrees.Skill.DEFENSE) == 10000
                && SkillTrees.rank(player, "defense_mastery") == 0 && ItemStack.matches(chest, savedArmor),
            "Defense refund did not restore the exact budget or changed the persistent item");
        helper.succeed();
    }

    @GameTest(template="test_room")
    public static void nativeHostileDamageCombinesDefenseAndCombatGuardsOnce(GameTestHelper helper) {
        var enemy = EntityType.ZOMBIE.create(helper.getLevel()); enemy.setNoAi(true);
        var source = helper.getLevel().damageSources().mobAttack(enemy);
        var ordinary = actor(helper); ordinary.hurt(source, 10);
        double baseline = 20 - ordinary.getHealth();
        helper.assertTrue(baseline > 0, "native control hostile damage was rejected");
        var trained = actor(helper);
        fund(trained, SkillTrees.Skill.DEFENSE); fund(trained, SkillTrees.Skill.COMBAT); fund(trained, SkillTrees.Skill.SWORDSMANSHIP);
        buy(helper, trained, "defense_guard", 5); buy(helper, trained, "combat_guard", 5); buy(helper, trained, "sword_guard", 5);
        trained.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        trained.hurt(source, 10);
        close(helper, 20 - trained.getHealth(), baseline * .60,
            "10% Defense, 15% Combat and 15% Sword Guard did not combine exactly once");
        helper.assertTrue(DefenseSkill.marks(trained) == 10000 + Math.min(16, Math.floor(2 * (20 - trained.getHealth()))),
            "Defense practice used pre-mitigation damage or the spent balance");
        var environmental = actor(helper); fund(environmental, SkillTrees.Skill.DEFENSE);
        buy(helper, environmental, "defense_guard", 5);
        environmental.hurt(helper.getLevel().damageSources().fall(), 5);
        close(helper, 20 - environmental.getHealth(), 5, "hostile guard reduced environmental falling damage");
        helper.assertTrue(DefenseSkill.marks(environmental) == 10010, "falling did not train Defense from the five health lost");
        helper.succeed();
    }

    @GameTest(template="test_room")
    public static void armorPassivesRequireUsableClockworkEquipmentAndRemoveImmediatelyOnRefund(GameTestHelper helper) {
        var player = actor(helper); fund(player, SkillTrees.Skill.DEFENSE);
        buy(helper, player, "defense_guard", 2); buy(helper, player, "defense_bracing", 5);
        buy(helper, player, "defense_armor", 3); buy(helper, player, "defense_upkeep", 1);
        buy(helper, player, "defense_mastery", 1);
        var armorId = Copperline.id("passive_defense_armor"); var toughnessId = Copperline.id("passive_defense_mastery");
        helper.assertTrue(!player.getAttribute(Attributes.ARMOR).hasModifier(armorId)
                && !player.getAttribute(Attributes.ARMOR_TOUGHNESS).hasModifier(toughnessId),
            "Clockwork-specific passives activated without usable equipment");
        close(helper, player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), .20, "Bracing's five-rank limit changed");
        var chest = new ItemStack(EquipmentContent.CHEST.get()); player.setItemSlot(EquipmentSlot.CHEST, chest);
        PassiveSkillEffects.refresh(player);
        close(helper, player.getAttribute(Attributes.ARMOR).getModifier(armorId).amount(), 1.50, "Plated Poise bonus changed");
        close(helper, player.getAttribute(Attributes.ARMOR_TOUGHNESS).getModifier(toughnessId).amount(), 2.0 / 21,
            "first mastery rank did not use the diminishing curve");
        chest.setDamageValue(chest.getMaxDamage() - 1); PassiveSkillEffects.refresh(player);
        helper.assertTrue(!player.getAttribute(Attributes.ARMOR).hasModifier(armorId)
                && !player.getAttribute(Attributes.ARMOR_TOUGHNESS).hasModifier(toughnessId),
            "worn armor retained the Clockwork-only Defense attributes");
        chest.setDamageValue(0); PassiveSkillEffects.refresh(player);
        SkillTrees.reset(player, SkillTrees.Skill.DEFENSE);
        helper.assertTrue(!player.getAttribute(Attributes.ARMOR).hasModifier(armorId)
                && !player.getAttribute(Attributes.ARMOR_TOUGHNESS).hasModifier(toughnessId),
            "refunded armor or toughness persisted");
        close(helper, player.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0, "refunded Bracing persisted");
        helper.succeed();
    }

    @GameTest(template="test_room")
    public static void liningAndPurchasedMaintenanceShareFractionalWearAcrossNativeItemSaves(GameTestHelper helper) {
        var player = actor(helper); fund(player, SkillTrees.Skill.DEFENSE);
        buy(helper, player, "defense_bracing", 2); buy(helper, player, "defense_upkeep", 3);
        var armor = new ItemStack(EquipmentContent.CHEST.get());
        EquipmentProgress.experience(armor, "Protection", 576);
        for (int i = 0; i < 3; i++) armor = EquipmentProgress.plan(armor, new ItemStack(EquipmentContent.LINING.get()), false).result();
        helper.assertTrue(!armor.isEmpty(), "three trained fitting slots did not accept three linings");
        close(helper, EquipmentProgress.wearReduction(armor, player), .45, "lining and maintenance did not add to 45%");
        for (int hit = 0; hit < 7; hit++) armor.hurtAndBreak(1, player, EquipmentSlot.CHEST);
        var saved = armor.save(helper.getLevel().registryAccess());
        armor = ItemStack.parse(helper.getLevel().registryAccess(), saved).orElseThrow();
        for (int hit = 7; hit < 20; hit++) armor.hurtAndBreak(1, player, EquipmentSlot.CHEST);
        helper.assertTrue(armor.getDamageValue() == 11, "twenty one-point hits did not preserve nine points of wear through save/load");
        SkillTrees.reset(player, SkillTrees.Skill.DEFENSE);
        close(helper, EquipmentProgress.wearReduction(armor, player), .30, "refund did not remove player maintenance from the existing item");
        player.setGameMode(GameType.CREATIVE);
        close(helper, PassiveSkillEffects.equipmentWearReduction(player), 0, "creative player received purchased wear benefits");
        helper.succeed();
    }
}
