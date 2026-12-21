package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.HashSet;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ServerboundContainerButtonClickPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native wallet, player persistence, movement, food use, breathing and landing exercise the General boundary. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class GeneralSkillGameTests {
    private static final SkillTrees.Skill GENERAL = SkillTrees.Skill.GENERAL;

    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "GeneralTester"));
        var wire = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) { }
        };
        player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false); player.setNoGravity(true);
        var at = h.absolutePos(new BlockPos(3, 4, 3)); player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setOnGround(true); player.getFoodData().setFoodLevel(17); player.getFoodData().setExhaustion(0);
        return player;
    }

    private static void buy(GameTestHelper h, ServerPlayer player, String id, int count) {
        for (int i = 0; i < count; i++) {
            var result = SkillTrees.purchase(player, id);
            h.assertTrue(result.success(), id + ": " + result.message());
        }
    }

    private static void close(GameTestHelper h, double actual, double expected, String reason) {
        h.assertTrue(Math.abs(actual - expected) < .0001, reason + ": expected " + expected + ", got " + actual);
    }

    private static Vec3 pool(GameTestHelper h) {
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) for (int y = 2; y <= 5; y++)
            h.setBlock(new BlockPos(x, y, z), Blocks.WATER);
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        return new Vec3(at.getX() + .5, at.getY(), at.getZ() + .5);
    }

    private static void waterTick(ServerPlayer player, Vec3 at) {
        player.setPos(at); player.setDeltaMovement(Vec3.ZERO); player.doTick();
    }

    @GameTest(template = "test_room")
    public static void generalPurchasesDebitOnlySpendableVanillaXpAndRejectAtomically(GameTestHelper h) {
        String[] ids = {"general_breath", "general_water_breathing", "general_clear_water", "general_conditioning",
            "general_gentle_steps", "general_quick_meal"};
        int[] ranks = {3, 1, 2, 3, 1, 3};
        long[] firstPrices = {64, 1536, 128, 96, 128, 96};
        h.assertTrue(SkillTrees.nodes().size() == 75 && GENERAL.ordinal() == 8, "General moved legacy skill or purchase IDs");
        for (int i = 0; i < ids.length; i++) {
            var node = SkillTrees.node(55 + i);
            h.assertTrue(node.id().equals(ids[i]) && node.skill() == GENERAL && node.maxRank() == ranks[i]
                && !node.mastery() && node.requiredEarned() == 0 && node.nextCost(0) == firstPrices[i]
                && node.nextCost(ranks[i]) == SkillTrees.UNPAYABLE, "General finite catalog or price mismatch for " + ids[i]);
        }
        var player = actor(h);
        for (var skill : SkillTrees.Skill.values()) if (skill != GENERAL) {
            var ledger = Copperline.child(Copperline.data(player), skill.ledger());
            ledger.putLong(skill == SkillTrees.Skill.EXPLORATION ? "Charted" : "Marks", 2000);
        }
        var practice = Copperline.data(player).copy();
        player.giveExperiencePoints(63); player.totalExperience = 1_000_000;
        var denied = SkillTrees.purchase(player, "general_breath");
        h.assertTrue(!denied.success() && MiningShop.points(player) == 63 && practice.equals(Copperline.data(player))
            && SkillTrees.earned(player, GENERAL) == 0, "historical totalExperience or discipline practice funded a General purchase");
        player.giveExperiencePoints(1); buy(h, player, "general_breath", 1);
        h.assertTrue(MiningShop.points(player) == 0 && SkillTrees.available(player, GENERAL) == 0
            && SkillTrees.spent(player, GENERAL) == 64 && SkillTrees.rank(player, "general_breath") == 1,
            "the paid rank did not debit exactly 64 spendable Minecraft XP");
        var before = Copperline.data(player).copy();
        h.assertTrue(!SkillTrees.purchase(player, "general_breath").success() && before.equals(Copperline.data(player)),
            "an unaffordable next rank partly changed its allocation");
        player.giveExperiencePoints(2048);
        before = Copperline.data(player).copy(); long wallet = MiningShop.points(player);
        denied = SkillTrees.purchase(player, "general_water_breathing");
        h.assertTrue(!denied.success() && denied.message().contains("Long Breath rank 3")
            && wallet == MiningShop.points(player) && before.equals(Copperline.data(player)),
            "water breathing bypassed its prerequisite or debited a rejected purchase");
        buy(h, player, "general_breath", 2); buy(h, player, "general_water_breathing", 1);
        wallet = MiningShop.points(player); before = Copperline.data(player).copy();
        for (String id : new String[]{"general_breath", "general_water_breathing"})
            h.assertTrue(!SkillTrees.purchase(player, id).success(), "a capped node accepted a duplicate rank");
        h.assertTrue(wallet == MiningShop.points(player) && before.equals(Copperline.data(player)),
            "duplicate requests consumed XP or changed stored ranks");
        h.assertTrue(!SkillTrees.reset(player, GENERAL).success() && wallet == MiningShop.points(player)
            && before.equals(Copperline.data(player)), "General reset created a refundable XP bank");
        for (var skill : SkillTrees.Skill.values()) if (skill != GENERAL)
            h.assertTrue(practice.getCompound(skill.ledger()).equals(Copperline.data(player).getCompound(skill.ledger()))
                && SkillTrees.spent(player, skill) == 0, "General changed the " + skill.title() + " progression budget");
        player.setGameMode(GameType.CREATIVE);
        h.assertTrue(!SkillTrees.purchase(player, "general_gentle_steps").success()
            && !GeneralSkills.toggle(player, "general_breath").success(), "creative mode changed permanent survival purchases");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nativeSaveAndDeathKeepPermanentRanksSpendingAndIndependentEffectToggles(GameTestHelper h) {
        var player = actor(h); player.giveExperiencePoints(9728);
        Copperline.child(Copperline.data(player), "Mining").putLong("Marks", 2000);
        buy(h, player, "mining_rhythm", 1);
        for (var node : SkillTrees.nodes(GENERAL)) buy(h, player, node.id(), node.maxRank());
        h.assertTrue(MiningShop.points(player) == 512 && SkillTrees.spent(player, GENERAL) == 9216,
            "fully learning all finite perks charged the wrong total");
        h.assertTrue(GeneralSkills.CLARITY.value().isClientSyncable() && GeneralSkills.QUICK_MEAL.value().isClientSyncable(),
            "fog and food prediction attributes do not use native client synchronization");
        close(h, GeneralSkills.clarity(player), .7, "two Clear Water ranks did not sync their 70% benefit");
        close(h, player.getAttributeValue(GeneralSkills.QUICK_MEAL), .3, "three food ranks did not sync their benefit");
        h.assertTrue(GeneralSkills.toggle(player, "general_clear_water").success()
            && GeneralSkills.toggle(player, "general_breath").success(), "learned effects could not be disabled");
        close(h, GeneralSkills.clarity(player), 0, "disabled clarity left a stale native attribute");
        h.assertTrue(SkillTrees.rank(player, "general_clear_water") == 2 && SkillTrees.value(player, "general_breath") == 0
            && SkillTrees.value(player, "general_water_breathing") == 1, "effect toggling erased ranks or disabled a separately learned capstone");
        var stored = player.saveWithoutId(new CompoundTag()); var loaded = actor(h); loaded.load(stored);
        var clone = CopperlineGameTests.actor(h.getLevel(), player.getGameProfile()); clone.restoreFrom(player, false);
        for (var restored : new ServerPlayer[]{loaded, clone}) {
            GeneralSkills.refresh(restored);
            h.assertTrue(SkillTrees.earned(restored, GENERAL) == 0 && SkillTrees.spent(restored, GENERAL) == 9216
                && SkillTrees.earned(restored, SkillTrees.Skill.MINING) == 2000
                && SkillTrees.spent(restored, SkillTrees.Skill.MINING) == 24,
                "native player persistence lost or crossed a General/discipline ledger");
            for (var node : SkillTrees.nodes(GENERAL))
                h.assertTrue(SkillTrees.rank(restored, node) == node.maxRank(), "native save/death lost " + node.id());
            h.assertTrue(!GeneralSkills.enabled(restored, "general_clear_water") && !GeneralSkills.enabled(restored, "general_breath")
                && GeneralSkills.enabled(restored, "general_water_breathing"), "native save/death lost independent disabled flags");
            long wallet = MiningShop.points(restored);
            h.assertTrue(!SkillTrees.reset(restored, GENERAL).success() && MiningShop.points(restored) == wallet,
                "a restored General allocation cashed out into Minecraft XP");
            h.assertTrue(GeneralSkills.toggle(restored, "general_clear_water").success()
                && MiningShop.points(restored) == wallet && SkillTrees.spent(restored, GENERAL) == 9216,
                "re-enabling an owned effect charged or refunded currency");
            close(h, GeneralSkills.clarity(restored), .7, "restored clarity did not re-enable immediately");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void nativeBreathingScalesRemainingAirCostAndPreservesRespirationAquaAffinityAndPotions(GameTestHelper h) {
        var at = pool(h); var plain = actor(h); var learner = actor(h); learner.giveExperiencePoints(4096);
        waterTick(plain, at); waterTick(learner, at);
        h.assertTrue(plain.isEyeInFluid(FluidTags.WATER) && learner.isEyeInFluid(FluidTags.WATER), "breathing fixtures are not submerged");
        for (int rank = 1; rank <= 3; rank++) {
            buy(h, learner, "general_breath", 1); plain.setAirSupply(300); learner.setAirSupply(300);
            for (int tick = 0; tick < 140; tick++) { waterTick(plain, at); waterTick(learner, at); }
            h.assertTrue(plain.getAirSupply() == 160 && learner.getAirSupply() == 300 - 560 / (4 + rank),
                "native Long Breath rank " + rank + " did not extend air by 25% per rank: " + learner.getAirSupply());
        }
        var enchantments = h.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var helmet = new ItemStack(Items.DIAMOND_HELMET);
        helmet.enchant(enchantments.getOrThrow(Enchantments.RESPIRATION), 3);
        helmet.enchant(enchantments.getOrThrow(Enchantments.AQUA_AFFINITY), 1);
        plain.setItemSlot(EquipmentSlot.HEAD, helmet.copy()); learner.setItemSlot(EquipmentSlot.HEAD, helmet.copy());
        plain.setAirSupply(300); learner.setAirSupply(300);
        for (int tick = 0; tick < 140; tick++) {
            plain.getRandom().setSeed(984127L + tick); learner.getRandom().setSeed(984127L + tick);
            waterTick(plain, at); waterTick(learner, at);
        }
        int nativeCost = 300 - plain.getAirSupply();
        h.assertTrue(nativeCost > 0 && nativeCost < 140 && 300 - learner.getAirSupply() == nativeCost * 4 / 7,
            "Long Breath replaced Respiration or consumed its random roll twice: native cost=" + nativeCost
                + ", perk cost=" + (300 - learner.getAirSupply()));
        learner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE)); learner.setOnGround(true);
        double affinity = learner.getDigSpeed(Blocks.STONE.defaultBlockState(), learner.blockPosition());
        h.assertTrue(GeneralSkills.toggle(learner, "general_breath").success(), "breath could not be toggled");
        close(h, learner.getDigSpeed(Blocks.STONE.defaultBlockState(), learner.blockPosition()), affinity,
            "Long Breath interfered with Aqua Affinity's native mining rate");
        learner.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 600)); learner.setAirSupply(80);
        for (int tick = 0; tick < 40; tick++) waterTick(learner, at);
        h.assertTrue(learner.getAirSupply() == 80 && learner.hasEffect(MobEffects.WATER_BREATHING),
            "disabled General breath altered a vanilla water-breathing potion");
        buy(h, learner, "general_water_breathing", 1);
        h.assertTrue(GeneralSkills.toggle(learner, "general_water_breathing").success(), "water breathing could not be disabled");
        learner.setAirSupply(80); waterTick(learner, at);
        h.assertTrue(learner.getAirSupply() == 80 && learner.hasEffect(MobEffects.WATER_BREATHING),
            "disabling a paid perk removed the independently sourced potion");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void togglingPerksCannotEraseFractionalAirCostsAndWaterBreathingRemainsWaterOnly(GameTestHelper h) {
        var at = pool(h); var control = actor(h); var toggler = actor(h);
        for (var player : new ServerPlayer[]{control, toggler}) {
            waterTick(player, at); player.giveExperiencePoints(4096);
            buy(h, player, "general_breath", 1); buy(h, player, "general_clear_water", 1); player.setAirSupply(300);
        }
        for (int tick = 0; tick < 100; tick++) {
            for (String id : new String[]{"general_clear_water", "general_breath"}) {
                h.assertTrue(GeneralSkills.toggle(toggler, id).success() && GeneralSkills.toggle(toggler, id).success(),
                    "the air-fraction regression did not perform both toggles");
            }
            waterTick(control, at); waterTick(toggler, at);
        }
        h.assertTrue(control.getAirSupply() == 220 && toggler.getAirSupply() == control.getAirSupply(),
            "rapid effect toggles refunded fractional air and created unlimited breathing");
        // ServerPlayer.doTick advances breathing, but spawn protection expires in the separate native tick.
        // Expire it before testing either the purchased protection or vanilla drowning damage.
        for (int tick = 0; tick < 61; tick++) toggler.tick();
        buy(h, toggler, "general_breath", 2); buy(h, toggler, "general_water_breathing", 1);
        toggler.setAirSupply(1); float health = toggler.getHealth();
        for (int tick = 0; tick < 360; tick++) waterTick(toggler, at);
        h.assertTrue(toggler.getAirSupply() == toggler.getMaxAirSupply() && toggler.getHealth() == health
            && !toggler.hasEffect(MobEffects.WATER_BREATHING), "permanent native breathing failed or replaced potion state");
        h.assertTrue(GeneralSkills.toggle(toggler, "general_water_breathing").success()
            && GeneralSkills.toggle(toggler, "general_breath").success()
            && !GeneralSkills.enabled(toggler, "general_water_breathing") && !GeneralSkills.enabled(toggler, "general_breath"),
            "native drowning control did not disable both purchased breathing effects");
        toggler.setAirSupply(1);
        for (int tick = 0; tick < 21; tick++) waterTick(toggler, at);
        h.assertTrue(toggler.getHealth() < health, "disabling both breathing perks left drowning immunity behind: air="
            + toggler.getAirSupply() + ", health=" + toggler.getHealth() + ", previous health=" + health);
        GeneralSkills.toggle(toggler, "general_water_breathing"); toggler.invulnerableTime = 0;
        health = toggler.getHealth(); toggler.hurt(toggler.damageSources().inWall(), 2);
        h.assertTrue(toggler.getHealth() < health, "Water Breathing also granted immunity to suffocation damage");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void conditioningChangesNativeSprintSwimAndSprintJumpCostsWithoutDiscountingOtherActions(GameTestHelper h) {
        var player = actor(h); player.giveExperiencePoints(4096); player.setSprinting(true); player.setOnGround(true);
        player.checkMovementStatistics(10, 0, 0);
        close(h, player.getFoodData().getExhaustionLevel(), 1, "native sprint control expense");
        for (int rank = 1; rank <= 3; rank++) {
            buy(h, player, "general_conditioning", 1); player.getFoodData().setExhaustion(0);
            player.checkMovementStatistics(10, 0, 0);
            close(h, player.getFoodData().getExhaustionLevel(), 1 - .05 * rank, "Conditioning rank " + rank + " sprint cost");
        }
        player.getFoodData().setExhaustion(0); player.jumpFromGround();
        close(h, player.getFoodData().getExhaustionLevel(), .17, "sprint-jump cost escaped movement conditioning");
        player.setSprinting(false); player.getFoodData().setExhaustion(0); player.jumpFromGround();
        close(h, player.getFoodData().getExhaustionLevel(), .05, "an ordinary jump received a sprint discount");
        var at = pool(h); waterTick(player, at); player.setSwimming(true); player.getFoodData().setExhaustion(0);
        player.checkMovementStatistics(10, 0, 0);
        close(h, player.getFoodData().getExhaustionLevel(), .085, "native swimming did not receive its 15% reduction");
        GeneralSkills.toggle(player, "general_conditioning"); player.getFoodData().setExhaustion(0);
        player.checkMovementStatistics(10, 0, 0);
        close(h, player.getFoodData().getExhaustionLevel(), .1, "disabled Conditioning still discounted swimming");
        GeneralSkills.toggle(player, "general_conditioning");
        var dry = h.absolutePos(new BlockPos(3, 8, 3)); player.setPos(dry.getX() + .5, dry.getY(), dry.getZ() + .5);
        player.setSwimming(false); player.setSprinting(false); player.setDeltaMovement(Vec3.ZERO);
        for (int tick = 0; tick < 25; tick++) player.doTick();
        var stone = h.absolutePos(new BlockPos(3, 8, 4)); h.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE)); player.getFoodData().setExhaustion(0);
        h.assertTrue(player.gameMode.destroyBlock(stone), "native mining control could not break stone");
        close(h, player.getFoodData().getExhaustionLevel(), .005, "Conditioning discounted mining exhaustion");
        var target = EntityType.ZOMBIE.create(h.getLevel()); target.setPos(player.position().add(0, 0, 2));
        target.setNoAi(true); target.setNoGravity(true); target.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        h.assertTrue(h.getLevel().addFreshEntity(target), "native attack target could not spawn");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)); player.getFoodData().setExhaustion(0);
        player.attack(target); h.assertTrue(target.getHealth() < target.getMaxHealth(), "native attack control missed");
        close(h, player.getFoodData().getExhaustionLevel(), .1, "Conditioning discounted combat exhaustion"); target.discard();
        var plain = actor(h);
        for (var subject : new ServerPlayer[]{plain, player}) {
            subject.setHealth(10); subject.getFoodData().setFoodLevel(20); subject.getFoodData().setSaturation(6);
            subject.getFoodData().setExhaustion(0);
            for (int tick = 0; tick < 10; tick++) subject.getFoodData().tick(subject);
        }
        h.assertTrue(plain.getHealth() > 10 && player.getHealth() > 10, "native regeneration control did not heal");
        close(h, player.getFoodData().getExhaustionLevel(), plain.getFoodData().getExhaustionLevel(),
            "Conditioning discounted natural-regeneration hunger");
        close(h, player.getFoodData().getExhaustionLevel(), 6, "native saturated-regeneration control expense");
        h.succeed();
    }

    /** Follow the native server movement/fall entry point used for a landing packet, after a real jump. */
    private static void landOnFarmland(GameTestHelper h, ServerPlayer player, BlockPos field) {
        h.getLevel().setBlockAndUpdate(field, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7));
        player.setPos(field.getX() + .5, field.getY() + .9375, field.getZ() + .5);
        player.setOnGround(true); player.setSprinting(false); player.fallDistance = 0; player.setDeltaMovement(Vec3.ZERO);
        player.jumpFromGround(); h.assertTrue(player.getDeltaMovement().y > 0, "native farmland jump did not start");
        player.move(MoverType.SELF, new Vec3(0, 2, 0)); player.setOnGround(false);
        player.doCheckFallDamage(0, -2, 0, false);
        player.move(MoverType.SELF, new Vec3(0, -2.1, 0)); player.doCheckFallDamage(0, -2.1, 0, true);
    }

    @GameTest(template = "test_room")
    public static void gentleStepsCancelsOnlyTheLearnedPlayersNativeFarmlandLanding(GameTestHelper h) {
        var field = h.absolutePos(new BlockPos(3, 2, 3)); var player = actor(h); var other = actor(h);
        landOnFarmland(h, player, field);
        h.assertTrue(h.getLevel().getBlockState(field).is(Blocks.DIRT), "untrained native landing did not trample the control field");
        player.giveExperiencePoints(128); buy(h, player, "general_gentle_steps", 1); landOnFarmland(h, player, field);
        h.assertTrue(h.getLevel().getBlockState(field).is(Blocks.FARMLAND), "learned Gentle Steps still trampled farmland");
        landOnFarmland(h, other, field);
        h.assertTrue(h.getLevel().getBlockState(field).is(Blocks.DIRT), "another player inherited Gentle Steps");
        GeneralSkills.toggle(player, "general_gentle_steps"); landOnFarmland(h, player, field);
        h.assertTrue(h.getLevel().getBlockState(field).is(Blocks.DIRT), "disabled Gentle Steps still protected farmland");
        h.succeed();
    }

    private static int beginUse(GameTestHelper h, ServerPlayer player, ItemStack item) {
        player.setItemInHand(InteractionHand.MAIN_HAND, item);
        h.assertTrue(player.gameMode.useItem(player, player.level(), item, InteractionHand.MAIN_HAND).consumesAction()
            && player.isUsingItem(), "native item use did not start: " + item);
        return player.getUseItemRemainingTicks();
    }

    @GameTest(template = "test_room")
    public static void strideUsesNaturalCollisionsAndOnlyHelpsOnTheWayUpALadder(GameTestHelper h) {
        var player = actor(h);
        var ranks = Copperline.child(SkillTrees.allocation(player, GENERAL), "Ranks");
        ranks.putInt("general_step", 1);
        ranks.putInt("general_ladder", 1);
        GeneralSkills.refresh(player);
        var step = player.getAttribute(Attributes.STEP_HEIGHT);
        double ordinary = step.getValue();
        close(h, player.maxUpStep(), 1, "step is not one block");
        player.setShiftKeyDown(true);
        close(h, player.maxUpStep(), ordinary, "sneaking did not restore precision");
        player.setShiftKeyDown(false);
        var id = Copperline.id("spring_anklet");
        step.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id, .5,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE));
        close(h, player.maxUpStep(), ordinary + .5, "step stacked with or clipped the anklet");
        step.removeModifier(id);
        var feet = new BlockPos(3, 4, 3);
        var start = player.position();
        h.setBlock(feet.below(), Blocks.STONE);
        h.setBlock(feet.east(), Blocks.STONE);
        player.setOnGround(true);
        player.move(MoverType.SELF, new Vec3(.8, 0, 0));
        close(h, player.getY(), start.y + 1, "native collision failed to climb a full ledge");
        GeneralSkills.toggle(player, "general_step");
        close(h, player.maxUpStep(), ordinary, "disabled step kept changing height");
        h.setBlock(feet.south(), Blocks.STONE);
        h.setBlock(feet, Blocks.LADDER);
        player.setPos(start);
        player.setNoGravity(false);
        player.setDeltaMovement(Vec3.ZERO);
        player.setJumping(true);
        double impulse = player.handleRelativeFrictionAndCalculateMovement(Vec3.ZERO, .6f).y;
        close(h, impulse - player.getGravity(), (.2 - player.getGravity()) * 1.25, "wrong net ladder ascent");
        player.setShiftKeyDown(true);
        close(h, player.handleRelativeFrictionAndCalculateMovement(Vec3.ZERO, .6f).y, .2, "sneak ladder override");
        player.setShiftKeyDown(false);
        GeneralSkills.toggle(player, "general_ladder");
        close(h, player.handleRelativeFrictionAndCalculateMovement(Vec3.ZERO, .6f).y, .2, "disabled ladder still boosted ascent");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void mobileMealsOnlyRestoreFoodMovementAndKeepTheUseTimer(GameTestHelper h) {
        var player = actor(h);
        Copperline.child(SkillTrees.allocation(player, GENERAL), "Ranks").putInt("general_mobile_meal", 1);
        GeneralSkills.refresh(player);
        var bread = new ItemStack(Items.BREAD, 2);
        int duration = beginUse(h, player, bread);
        close(h, duration, bread.getUseDuration(player), "walking perk shortened eating");
        close(h, GeneralSkills.mealInputScale(player) * .2, .5, "meal input");
        GeneralSkills.toggle(player, "general_mobile_meal");
        close(h, GeneralSkills.mealInputScale(player), 1, "disabled perk boosted eating");
        player.stopUsingItem();
        GeneralSkills.toggle(player, "general_mobile_meal");
        player.getInventory().setItem(1, new ItemStack(Items.ARROW, 3));
        for (var item : new net.minecraft.world.item.Item[]{Items.SHIELD, Items.BOW, Items.CROSSBOW, Items.POTION, Items.HONEY_BOTTLE}) {
            beginUse(h, player, new ItemStack(item));
            close(h, GeneralSkills.mealInputScale(player), 1, "movement increased while using " + item);
            player.stopUsingItem();
        }
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 160)
    public static void quickMealChangesActualFoodDurationWithoutChangingNutritionOrNonFoodUse(GameTestHelper h) {
        var player = actor(h); player.giveExperiencePoints(4096);
        int ordinary = new ItemStack(Items.BREAD).getUseDuration(player);
        for (int rank = 1; rank <= 3; rank++) {
            buy(h, player, "general_quick_meal", 1);
            player.getFoodData().setFoodLevel(2); player.getFoodData().setSaturation(0); player.getFoodData().setExhaustion(0);
            var bread = new ItemStack(Items.BREAD, 2); var nutrition = bread.get(DataComponents.FOOD);
            int duration = beginUse(h, player, bread);
            h.assertTrue(duration == (int)Math.ceil(ordinary * (1 - .1 * rank)), "food use started with the wrong rank duration");
            int ticks = 0;
            while (player.isUsingItem() && ticks <= ordinary + 1) { player.doTick(); ticks++; }
            h.assertTrue(!player.isUsingItem() && ticks == duration && player.getMainHandItem().getCount() == 1,
                "native food consumption did not finish exactly once at its shortened duration");
            h.assertTrue(player.getFoodData().getFoodLevel() == 2 + nutrition.nutrition(), "Quick Meal changed food nutrition");
            close(h, player.getFoodData().getSaturationLevel(), nutrition.saturation(), "Quick Meal changed food saturation");
        }
        player.getFoodData().setFoodLevel(2); GeneralSkills.toggle(player, "general_quick_meal");
        h.assertTrue(beginUse(h, player, new ItemStack(Items.BREAD, 2)) == ordinary, "disabled Quick Meal still shortened food");
        player.releaseUsingItem(); GeneralSkills.toggle(player, "general_quick_meal");
        player.getInventory().setItem(1, new ItemStack(Items.ARROW, 3));
        for (var item : new ItemStack[]{new ItemStack(Items.BOW), new ItemStack(Items.CROSSBOW), new ItemStack(Items.POTION), new ItemStack(Items.MILK_BUCKET)}) {
            int duration = beginUse(h, player, item);
            h.assertTrue(duration == item.getUseDuration(player), "Quick Meal shortened a non-food use: " + item);
            player.stopUsingItem();
        }
        h.succeed();
    }

    private static ServerboundContainerButtonClickPacket wireButton(int container, int button) {
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        ServerboundContainerButtonClickPacket.STREAM_CODEC.encode(wire, new ServerboundContainerButtonClickPacket(container, button));
        var packet = ServerboundContainerButtonClickPacket.STREAM_CODEC.decode(wire); wire.release(); return packet;
    }

    @GameTest(template = "test_room")
    public static void nativeMenuSyncsActualLongWalletAndTogglesThroughDisjointOwnedActions(GameTestHelper h) {
        var player = actor(h); player.setExperienceLevels(1_000_000); player.experienceProgress = .625f;
        long wallet = MiningShop.points(player);
        var server = new SkillTreeMenu(19, player.getInventory(), GENERAL); player.containerMenu = server;
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess()); wire.writeVarInt(GENERAL.ordinal());
        var mirror = new SkillTreeMenu(19, player.getInventory(), wire); wire.release();
        server.addSlotListener(new ContainerListener() {
            @Override public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack stack) { }
            @Override public void dataChanged(AbstractContainerMenu menu, int field, int value) { mirror.setData(field, (short)value); }
        });
        server.broadcastChanges();
        h.assertTrue(wallet > Integer.MAX_VALUE && mirror.minecraftXp() == wallet && mirror.available(GENERAL) == wallet
            && mirror.earned(GENERAL) == 0 && mirror.spent(GENERAL) == 0, "General menu truncated or fabricated its Minecraft XP wallet");
        var actions = new HashSet<Integer>();
        for (var node : SkillTrees.nodes()) h.assertTrue(actions.add(SkillTreeMenu.purchaseButton(node)), "purchase action collision");
        for (var skill : SkillTrees.Skill.values()) h.assertTrue(actions.add(SkillTreeMenu.resetButton(skill)), "reset action collision");
        for (var node : SkillTrees.nodes(GENERAL)) h.assertTrue(actions.add(SkillTreeMenu.toggleButton(node)), "toggle action collision");
        for (int action : actions) h.assertTrue(wireButton(19, action).buttonId() == action, "native button codec changed an action ID");
        var breath = SkillTrees.node("general_breath").orElseThrow();
        h.assertTrue(!server.clickMenuButton(player, SkillTreeMenu.toggleButton(breath)), "unowned perk accepted a toggle");
        wireButton(19, breath.index()).handle(player.connection); server.broadcastChanges();
        h.assertTrue(mirror.rank(breath) == 1 && mirror.enabled(breath) && mirror.minecraftXp() == wallet - 64
            && mirror.spent(GENERAL) == 64, "native purchase packet failed to debit and synchronize one rank");
        wireButton(19, SkillTreeMenu.toggleButton(breath)).handle(player.connection); server.broadcastChanges();
        h.assertTrue(mirror.rank(breath) == 1 && !mirror.enabled(breath) && mirror.value(breath) == 0
            && mirror.minecraftXp() == wallet - 64, "native toggle packet charged XP or erased its rank");
        var saved = Copperline.data(player).copy();
        for (int bad : new int[]{-1, SkillTrees.nodes().size(), SkillTreeMenu.RESET_BASE - 1, 95, 102, SkillTreeMenu.TOGGLE_BASE + 13, Integer.MAX_VALUE})
            h.assertTrue(!server.clickMenuButton(player, bad), "out-of-range General action was accepted: " + bad);
        h.assertTrue(!server.clickMenuButton(player, SkillTreeMenu.resetButton(GENERAL))
            && saved.equals(Copperline.data(player)) && MiningShop.points(player) == wallet - 64,
            "a reset or malformed action changed the permanent purchase ledger");
        var wayback = SkillTrees.node("general_wayback").orElseThrow();
        wireButton(19, wayback.index()).handle(player.connection); server.broadcastChanges();
        h.assertTrue(wayback.index() > 63 && mirror.enabled(wayback) && !mirror.enabled(breath)
            && mirror.minecraftXp() == wallet - 1088, "extended catalog ID changed a reset action or earlier enabled bit");
        wireButton(19, SkillTreeMenu.toggleButton(wayback)).handle(player.connection); server.broadcastChanges();
        h.assertTrue(!mirror.enabled(wayback) && mirror.rank(wayback) == 1 && mirror.spent(GENERAL) == 1088,
            "upper toggle bit was lost or charged again");
        var other = actor(h); other.containerMenu = server;
        h.assertTrue(!server.clickMenuButton(other, SkillTreeMenu.toggleButton(breath)), "a different player toggled the owner's perk");
        player.containerMenu = player.inventoryMenu;
        h.assertTrue(!server.clickMenuButton(player, SkillTreeMenu.toggleButton(breath)), "a closed menu toggled a perk");
        player.containerMenu = mirror;
        h.assertTrue(!mirror.clickMenuButton(player, SkillTreeMenu.toggleButton(breath)), "a client mirror mutated the server allocation");
        h.succeed();
    }
}
