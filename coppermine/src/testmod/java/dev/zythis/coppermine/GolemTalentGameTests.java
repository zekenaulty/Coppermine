package dev.zythis.coppermine;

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
import static dev.zythis.coppermine.GolemSkills.Discipline.*;

@GameTestHolder("coppermine")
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
        // Prospector comes next now that companion strokes roll pockets (#259); Deep Work has no golem path.
        skills.award(MINING, 50);
        h.assertTrue(skills.rank(rhythm) == 5 && skills.rank(node("mining_prospector")) == 1 && skills.available(SkillTrees.Skill.MINING) == 26
                && near(skills.talent("mining_prospector"), .02), "a capped node was overbought, or Prospector was not bought next");
        h.assertTrue(skills.talent("mining_deep_work") == 0 && skills.rank(node("mining_deep_work")) == 0
                && GolemTalentPolicy.reason(skills, node("mining_deep_work")).equals("Not available to golems."),
                "an underwater node was bought or offered");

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
        // Building buys only its dividend nodes (#259): Workshop Insight 5 and Reserve 3; Workshop Mastery waits for 1,024 XP.
        h.assertTrue(other.earned(SkillTrees.Skill.BUILDING) == 1000 && other.spent(SkillTrees.Skill.BUILDING) == 744
                && other.rank(node("building_craft")) == 5 && other.rank(node("building_reserve")) == 3
                && other.rank(node("building_place")) == 0 && other.rank(node("building_reach")) == 0,
                "Salvage funded a tree or Building bought an unsupported node");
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
        forged.getCompound(GolemSkills.TALENTS).getCompound("Ranks").putInt("mining_deep_work", 3);
        var loaded = new GolemSkills();
        loaded.load(forged);
        h.assertTrue(loaded.rank(node("mining_deep_work")) == 0 && loaded.talent("mining_deep_work") == 0, "an unsupported saved node was kept");

        // Two trained Artisans merge: practice adds up, bought nodes are bought again from the total, not added.
        var plan = (IntegrationPlan) h.getLevel().getRecipeManager().byKey(Copperline.id("integration/artisan_golem")).orElseThrow().value();
        var parts = plan.getIngredients().stream().map(i -> i.isEmpty() ? ItemStack.EMPTY : i.getItems()[0].copy()).toList();
        var one = new GolemSkills(); one.award(WOODCUTTING, 200);
        // A donor's pocket ledger (#259) neither blocks the merge nor passes to the heir.
        one.record(MiningSkill.GOLEM_POCKETS, new GolemSkills.Ledger(true, 3));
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
        // 300 practice buys Woodland Rhythm 1-4 (240) and Gleaner 1 (24, #259); the donors' Rhythm 3 and 2 must not simply add up to five.
        h.assertTrue(heir.earned(SkillTrees.Skill.HARVEST) == 300 && heir.rank(node("harvest_rhythm")) == 4
                && heir.rank(node("harvest_gleaner")) == 1
                && heir.spent(SkillTrees.Skill.HARVEST) == 264 && near(artisan.talent("harvest_rhythm"), .20),
                "inheritance doubled or lost bought nodes: rank " + heir.rank(node("harvest_rhythm")) + ", spent " + heir.spent(SkillTrees.Skill.HARVEST));
        h.assertTrue(heir.ledger(MiningSkill.GOLEM_POCKETS).equals(GolemSkills.Ledger.NEW), "the heir inherited a donor's pocket ledger");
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

    /** Skills with the given bought ranks and no practice, as a save would hold them. */
    private static GolemSkills bought(java.util.Map<String, Integer> nodes) {
        var tag = new CompoundTag();
        var talents = new CompoundTag();
        var ranks = new CompoundTag();
        nodes.forEach(ranks::putInt);
        talents.put("Spent", new CompoundTag());
        talents.put("Ranks", ranks);
        tag.put(GolemSkills.TALENTS, talents);
        var skills = new GolemSkills();
        skills.load(tag);
        return skills;
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void golemsBuyThePocketNodesInOrderAndTheyChangeTheRoll(GameTestHelper h) {
        // Quarry Rhythm 360, Prospector 360, Rich Seams 64+128+192, then Prospecting Mastery at 1024 lifetime XP: 128, 512, 1152, 2048.
        var skills = new GolemSkills();
        skills.award(MINING, 1103);
        h.assertTrue(skills.rank(node("mining_prospector")) == 5 && skills.rank(node("mining_rich_seams")) == 2
                && skills.rank(node("mining_prospecting_mastery")) == 0, "the pocket nodes were bought out of order");
        skills.award(MINING, 1);
        h.assertTrue(skills.rank(node("mining_rich_seams")) == 3 && skills.available(SkillTrees.Skill.MINING) == 0,
                "Rich Seams 3 was not bought with the 1104th point");
        skills.award(MINING, 5000 - 1104);
        h.assertTrue(skills.rank(node("mining_rhythm")) == 5 && skills.rank(node("mining_prospecting_mastery")) == 4
                && skills.available(SkillTrees.Skill.MINING) == 56 && skills.rank(node("mining_mastery")) == 0
                && skills.rank(node("mining_discoveries")) == 0, "Prospecting Mastery or an unsupported node was bought wrongly");
        h.assertTrue(near(skills.talent("mining_prospector"), .10) && near(skills.talent("mining_rich_seams"), .30)
                && near(skills.talent("mining_prospecting_mastery"), .20 * 4 / 24), "a pocket node's value differs from the player's");
        var lines = GolemTalentPolicy.describe(skills);
        h.assertTrue(lines.stream().anyMatch(l -> l.contains("Prospector 5/5")) && lines.stream().anyMatch(l -> l.contains("Rich Seams 3/3")),
                "the tree summary does not show the pocket nodes: " + lines);

        // The find chance is the player's: base odds from the golem's rank plus the bought points. Seeded, so exact.
        h.assertTrue(MiningSkill.pocketOdds(0) == 16 && MiningSkill.pocketOdds(5000) == 8, "the rank odds moved");
        var state = StartContent.COBBLEFORGE.get().defaultBlockState();
        int rolls = 20000;
        double expected = 1.0 / 8 + .10 + .20 * 4 / 24;
        var rand = net.minecraft.util.RandomSource.create(259);
        skills.record(MiningSkill.GOLEM_POCKETS, new GolemSkills.Ledger(true, 0));
        int finds = 0;
        for (int i = 0; i < rolls; i++) if (MiningSkill.rollPocket(skills, rand, ItemStack.EMPTY, state, classic(skills)).found()) finds++;
        h.assertTrue(Math.abs(finds / (double) rolls - expected) < .01, "pocket rate " + finds / (double) rolls + ", expected " + expected);
        var untrained = new GolemSkills();
        untrained.record(MiningSkill.GOLEM_POCKETS, new GolemSkills.Ledger(true, 0));
        finds = 0;
        for (int i = 0; i < rolls; i++) if (MiningSkill.rollPocket(untrained, rand, ItemStack.EMPTY, state, classic(untrained)).found()) finds++;
        h.assertTrue(Math.abs(finds / (double) rolls - 1.0 / 16) < .01, "untrained pocket rate " + finds / (double) rolls);

        // Rich Seams adds 10% per rank to what a pocket holds. A dry streak at its limit makes every roll a find.
        var seams = bought(java.util.Map.of("mining_rich_seams", 3));
        var plain = new GolemSkills();
        h.assertTrue(near(seams.talent("mining_rich_seams"), .30) && seams.experience(MINING) == 0, "fixture ranks did not load");
        long[] items = new long[2];
        for (int pass = 0; pass < 2; pass++) {
            var who = pass == 0 ? plain : seams;
            who.record(MiningSkill.GOLEM_POCKETS, new GolemSkills.Ledger(false, 11));
            var roll = net.minecraft.util.RandomSource.create(2590);
            for (int i = 0; i < 4000; i++) {
                var pocket = MiningSkill.rollPocket(who, roll, ItemStack.EMPTY, state, classic(who));
                h.assertTrue(pocket.found(), "a roll at the dry limit missed");
                items[pass] += pocket.gift().getCount();
            }
        }
        double ratio = items[1] / (double) items[0];
        h.assertTrue(Math.abs(ratio - 1.30) < .03, "Rich Seams 3 changed pocket yield by " + ratio + ", expected 1.30");

        // The ledger round-trips with the rest of the skills.
        var copy = new GolemSkills();
        copy.load(skills.save());
        h.assertTrue(copy.save().equals(skills.save()) && copy.ledger(MiningSkill.GOLEM_POCKETS).equals(new GolemSkills.Ledger(true, 0)),
                "a reload changed the pocket ledger");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void golemsBuyTheHarvestFindNodesInOrderAndTheyChangeTheRoll(GameTestHelper h) {
        // Bought greedily in policy order, as the player's prices, caps, gates and prerequisites allow (#259).
        var skills = new GolemSkills();
        skills.award(GARDENING, 5000);
        h.assertTrue(skills.rank(node("harvest_rhythm")) == 5 && skills.rank(node("harvest_gleaner")) == 5
                && skills.rank(node("harvest_bounty")) == 3 && skills.rank(node("harvest_fieldwork")) == 3
                && skills.rank(node("harvest_discoveries")) == 1 && skills.rank(node("harvest_mastery")) == 3
                && skills.rank(node("harvest_fieldkeeper_mastery")) == 2 && skills.rank(node("harvest_forester_mastery")) == 2
                && skills.spent(SkillTrees.Skill.HARVEST) == 4816, "the harvest nodes were bought out of order: " + skills.save());
        h.assertTrue(near(skills.talent("harvest_gleaner"), .10) && near(skills.talent("harvest_bounty"), .60)
                && near(skills.talent("harvest_fieldwork"), .60) && near(skills.talent("harvest_mastery"), .40 * 3 / 23)
                && near(skills.talent("harvest_fieldkeeper_mastery"), .20 * 2 / 22), "a harvest node's value differs from the player's");
        h.assertTrue(GolemTalentPolicy.describe(skills).getLast().contains("player-only"), "stale summary line");

        // The find chance is the player's: rank odds (1 in 7 at 5,000) plus Gleaner and the activity's mastery. Seeded.
        h.assertTrue(HarvestSkill.findOdds(0) == 14 && HarvestSkill.findOdds(5000) == 7, "the rank odds moved");
        var crop = net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState()
                .setValue(net.minecraft.world.level.block.CropBlock.AGE, 7);
        var log = net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState();
        skills.record(HarvestSkill.GOLEM_FINDS, new GolemSkills.Ledger(true, 0));
        int rolls = 20000;
        double expected = 1.0 / 7 + .10 + .20 * 2 / 22;
        var rand = net.minecraft.util.RandomSource.create(2591);
        int finds = 0;
        for (int i = 0; i < rolls; i++) if (HarvestSkill.golemFind(skills, rand, ItemStack.EMPTY, crop).found()) finds++;
        h.assertTrue(Math.abs(finds / (double) rolls - expected) < .01, "find rate " + finds / (double) rolls + ", expected " + expected);

        // At the dry limit every roll finds. Harvest Discoveries rank 1 opens bone meal on a quarter of field finds, never timber.
        skills.record(HarvestSkill.GOLEM_FINDS, new GolemSkills.Ledger(false, 9));
        int meal = 0, timberMeal = 0;
        for (int i = 0; i < 4000; i++) {
            var field = HarvestSkill.golemFind(skills, rand, ItemStack.EMPTY, crop);
            var wood = HarvestSkill.golemFind(skills, rand, ItemStack.EMPTY, log);
            h.assertTrue(field.found() && wood.found(), "a roll at the dry limit missed");
            if (field.gifts().stream().anyMatch(g -> g.is(net.minecraft.world.item.Items.BONE_MEAL))) meal++;
            if (wood.gifts().stream().anyMatch(g -> g.is(net.minecraft.world.item.Items.BONE_MEAL))) timberMeal++;
        }
        h.assertTrue(Math.abs(meal / 4000.0 - .25) < .025 && timberMeal == 0, "discovery share " + meal / 4000.0 + ", timber " + timberMeal);

        // Field Bounty 3 adds 60% to a crop find. A golem without it, at the same rank, gets the player's base table.
        var bounty = bought(java.util.Map.of("harvest_bounty", 3));
        var plain = new GolemSkills();
        long[] items = new long[2];
        for (int pass = 0; pass < 2; pass++) {
            var who = pass == 0 ? plain : bounty;
            who.record(HarvestSkill.GOLEM_FINDS, new GolemSkills.Ledger(false, 9));
            var roll = net.minecraft.util.RandomSource.create(25910);
            for (int i = 0; i < 4000; i++) for (var gift : HarvestSkill.golemFind(who, roll, ItemStack.EMPTY, crop).gifts()) items[pass] += gift.getCount();
        }
        double ratio = items[1] / (double) items[0];
        h.assertTrue(Math.abs(ratio - 1.60) < .04, "Field Bounty 3 changed find yield by " + ratio + ", expected 1.60");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 400)
    public static void anArtisansCraftPaysNoDividendWhileTheSwitchIsOff(GameTestHelper h) {
        // The GameTest server keeps golem craft dividends off (GolemDividendFixture); the setting stops the roll itself.
        var t = WorkshopPlanningGameTests.table(h, new BlockPos(3, 2, 3));
        var g = ArtisanGolemGameTests.artisan(h, t, net.minecraft.core.Direction.NORTH);
        AdvancedWorksGameTests.put(t, "minecraft:oak_planks", 8);
        g.skills().record(BuilderSkill.GOLEM_DIVIDENDS, new GolemSkills.Ledger(false, 9));
        g.select(new ItemStack(net.minecraft.world.item.Items.CHEST), null);
        h.succeedWhen(() -> {
            h.assertTrue(t.countItem(net.minecraft.world.item.Items.CHEST) >= 1, "waiting for a chest · " + g.status());
            h.assertTrue(!CopperlineConfig.golemCraftDividends()
                    && g.skills().ledger(BuilderSkill.GOLEM_DIVIDENDS).equals(new GolemSkills.Ledger(false, 9)), "a craft rolled a dividend while off");
        });
    }

    private static MiningPockets classic(GolemSkills skills) {
        return new MiningPockets(ProgressionConfig.defaults(IndustrialProfile.EASY),
                MiningSkill.rank(skills.experience(MINING)), true, false, false);
    }
}
