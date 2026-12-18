package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import static dev.mycraft.copperline.GolemSkills.Discipline.*;

@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class GolemTalentGameTests {
    private static SkillTrees.Node node(String id) { return SkillTrees.node(id).orElseThrow(); }
    private static boolean near(double a, double b) { return Math.abs(a - b) < 1e-9; }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void golemsBuyPlayerTreeNodesInPolicyOrderFromTheirOwnPractice(GameTestHelper h) {
        var rhythm = node("mining_rhythm");
        var skills = new GolemSkills();
        skills.award(MINING, 23);
        h.assertTrue(skills.rank(rhythm) == 0 && skills.available(SkillTrees.Skill.MINING) == 23, "bought before it could pay");
        skills.award(MINING, 1);
        h.assertTrue(skills.rank(rhythm) == 1 && skills.spent(SkillTrees.Skill.MINING) == 24, "the first rank did not cost 24");
        skills.award(MINING, 336);
        h.assertTrue(skills.rank(rhythm) == 5 && skills.available(SkillTrees.Skill.MINING) == 0 && near(skills.talent("mining_rhythm"), .25),
                "five ranks should cost the player's 360 and give 25%");
        skills.award(MINING, 50);
        h.assertTrue(skills.rank(rhythm) == 5 && skills.available(SkillTrees.Skill.MINING) == 50, "a capped node was overbought or XP lost");
        h.assertTrue(skills.talent("mining_prospector") == 0 && skills.rank(node("mining_prospector")) == 0
                && GolemTalentPolicy.reason(skills, node("mining_prospector")).equals("Not available to golems."),
                "a pocket node was bought or offered");

        // Guard first, then Slayer; Finishing Blow needs Slayer 2 and 128 lifetime XP, and is bought when Slayer 3 is not affordable.
        var combat = new GolemSkills();
        combat.award(GUARDING, 360);
        h.assertTrue(combat.rank(node("combat_guard")) == 5 && combat.rank(node("combat_slayer")) == 0, "Guard was not bought first");
        combat.award(GUARDING, 72);
        h.assertTrue(combat.rank(node("combat_slayer")) == 2 && combat.rank(node("combat_execution")) == 0, "Slayer ranks out of order");
        combat.award(GUARDING, 64);
        h.assertTrue(combat.rank(node("combat_execution")) == 1 && combat.rank(node("combat_slayer")) == 2
                && combat.available(SkillTrees.Skill.COMBAT) == 0, "Finishing Blow was not bought when Slayer 3 was out of reach");
        var replay = new GolemSkills();
        replay.award(GUARDING, 360); replay.award(GUARDING, 72); replay.award(GUARDING, 64);
        h.assertTrue(replay.save().equals(combat.save()), "the same practice bought different nodes");

        var other = new GolemSkills();
        other.award(SALVAGE, 1000);
        other.award(CRAFTING, 1000);
        h.assertTrue(other.earned(SkillTrees.Skill.BUILDING) == 1000 && other.spent(SkillTrees.Skill.BUILDING) == 0
                && !other.save().contains(GolemSkills.TALENTS), "Salvage funded a tree or Building bought an unsupported node");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void boughtNodesPersistMigrateAndInheritWithoutDoubling(GameTestHelper h) {
        var skills = new GolemSkills();
        skills.award(GUARDING, 496);
        var copy = new GolemSkills();
        copy.load(skills.save());
        h.assertTrue(copy.save().equals(skills.save()) && copy.rank(node("combat_execution")) == 1, "reload changed the bought nodes");

        var old = new CompoundTag();
        old.putLong("mining", 360);
        var migrated = new GolemSkills();
        migrated.load(old);
        h.assertTrue(migrated.rank(node("mining_rhythm")) == 5 && migrated.spent(SkillTrees.Skill.MINING) == 360,
                "practice saved before trees did not buy its nodes");

        var forged = skills.save();
        forged.getCompound(GolemSkills.TALENTS).getCompound("Ranks").putInt("mining_prospector", 3);
        var loaded = new GolemSkills();
        loaded.load(forged);
        h.assertTrue(loaded.rank(node("mining_prospector")) == 0 && loaded.talent("mining_prospector") == 0, "an unsupported saved node was kept");

        // Two trained Artisans merge: practice adds up, bought nodes are bought again from the total, not added.
        var plan = (IntegrationPlan) h.getLevel().getRecipeManager().byKey(Copperline.id("integration/artisan_golem")).orElseThrow().value();
        var parts = plan.getIngredients().stream().map(i -> i.isEmpty() ? ItemStack.EMPTY : i.getItems()[0].copy()).toList();
        var one = new GolemSkills(); one.award(WOODCUTTING, 200);
        var two = new GolemSkills(); two.award(WOODCUTTING, 100);
        h.assertTrue(one.rank(node("harvest_rhythm")) == 3 && two.rank(node("harvest_rhythm")) == 2, "fixture practice bought unexpected ranks");
        for (int i = 0; i < 2; i++) {
            var cargo = new CompoundTag();
            cargo.put("GolemSkills", (i == 0 ? one : two).save());
            parts.get(i).set(FanModuleContent.CARGO.get(), CustomData.of(cargo));
        }
        var regs = h.getLevel().registryAccess();
        var input = CraftingInput.of(plan.shape().getWidth(), plan.shape().getHeight(), parts);
        h.assertTrue(plan.blockers(Integer.MAX_VALUE, input, regs) == 0, "donors with bought nodes were refused");
        var pos = h.absolutePos(new BlockPos(2, 2, 2));
        h.getLevel().setBlockAndUpdate(pos, ArtisanGolemContent.BLOCK.get().defaultBlockState());
        var artisan = (ArtisanGolemEntity) h.getLevel().getBlockEntity(pos);
        artisan.applyComponentsFromItemStack(plan.assemble(input, regs));
        var heir = artisan.skills();
        // 300 practice buys ranks 1-4 (240); the donors' ranks 3 and 2 must not simply add up to five.
        h.assertTrue(heir.earned(SkillTrees.Skill.HARVEST) == 300 && heir.rank(node("harvest_rhythm")) == 4
                && heir.spent(SkillTrees.Skill.HARVEST) == 240 && near(artisan.talent("harvest_rhythm"), .20),
                "inheritance doubled or lost bought nodes: rank " + heir.rank(node("harvest_rhythm")) + ", spent " + heir.spent(SkillTrees.Skill.HARVEST));
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void boughtNodesChangeTheCompanionsActualWork(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.east().below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos.east(), Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(pos, StartContent.COBBLEFORGE.get().defaultBlockState());
        var forge = (CobbleforgeEntity) level.getBlockEntity(pos);
        var owner = IntegratedKilnGameTests.actor(h, pos.south());
        owner.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);

        int[] cuts = new int[2];
        for (int trained = 0; trained < 2; trained++) {
            var golem = CompanionContent.TYPE.get().create(level);
            golem.moveTo(pos.east(), 0, 0);
            golem.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
            golem.workshop().fit(OmniToolGameTests.fresh(), false);
            // Quarry Rhythm alone, without Mining practice, so the bought node is the only difference.
            if (trained == 1) {
                var tag = new CompoundTag();
                var talents = new CompoundTag();
                var spent = new CompoundTag(); spent.putLong("mining", 0);
                var ranks = new CompoundTag(); ranks.putInt("mining_rhythm", 5);
                talents.put("Spent", spent); talents.put("Ranks", ranks);
                tag.put(GolemSkills.TALENTS, talents);
                golem.workshop().skills.load(tag);
            }
            golem.assign(new CompanionWork(CompanionWork.COBBLEFORGE, level.dimension(), pos));
            long before = forge.xp(CobbleforgeEntity.Track.FORGING);
            for (int tick = 0; tick < 600; tick++) { golem.tickCount++; golem.workStep(level, owner); }
            cuts[trained] = (int) (forge.xp(CobbleforgeEntity.Track.FORGING) - before);
        }
        h.assertTrue(cuts[0] > 0 && cuts[1] > cuts[0], "Quarry Rhythm did not speed up cutting: " + cuts[0] + " vs " + cuts[1]);

        var fighter = CompanionContent.TYPE.get().create(level);
        fighter.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        fighter.workshop().skills.award(GUARDING, 360 + 360 + 384);
        h.assertTrue(near(fighter.workshop().skills.talent("combat_guard"), .15) && near(fighter.workshop().skills.talent("combat_slayer"), .15)
                && near(fighter.workshop().skills.talent("combat_execution"), .15), "fixture did not buy the combat nodes");
        var zombie = EntityType.ZOMBIE.create(level);
        h.assertTrue(near(fighter.strike(zombie), 1.15), "Monster Slayer missing from the strike");
        zombie.setHealth(zombie.getMaxHealth() * .3f);
        h.assertTrue(near(fighter.strike(zombie), 1.30), "Finishing Blow missing against a weakened monster");
        var plain = CompanionContent.TYPE.get().create(level);
        plain.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        float full = fighter.getHealth();
        fighter.hurt(level.damageSources().mobAttack(zombie), 10);
        plain.hurt(level.damageSources().mobAttack(zombie), 10);
        h.assertTrue(Math.abs((full - fighter.getHealth()) - 8.5f) < 1e-4 && Math.abs((full - plain.getHealth()) - 10) < 1e-4,
                "Battle Guard did not reduce monster damage: " + (full - fighter.getHealth()));

        var scout = CompanionContent.TYPE.get().create(level);
        scout.deploy(owner, new ItemStack(CompanionContent.COMPANION.get()));
        double base = scout.getAttributeValue(Attributes.MOVEMENT_SPEED);
        scout.workshop().skills.award(SCOUTING, 360);
        scout.stride();
        h.assertTrue(Math.abs(scout.getAttributeValue(Attributes.MOVEMENT_SPEED) - base * 1.10) < 1e-6, "Trail Stride did not speed up walking");

        var lines = GolemTalentPolicy.describe(fighter.workshop().skills);
        h.assertTrue(lines.stream().anyMatch(l -> l.contains("Battle Guard 5/5")) && lines.stream().anyMatch(l -> l.contains("Auto-buy"))
                && lines.getLast().contains("player-only"), "the tree summary is missing: " + lines);
        h.succeed();
    }
}
