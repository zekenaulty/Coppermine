package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Native rewards and combat verify independent investments, optional discoveries and forty-rank progression. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class SkillMasteryOptionsGameTests {
    /** Keep all eight practice-funded disciplines under the original allocation/refund contract. */
    private static java.util.List<SkillTrees.Skill> disciplines() {
        return java.util.Arrays.stream(SkillTrees.Skill.values()).filter(skill -> skill != SkillTrees.Skill.GENERAL).toList();
    }
    private static ServerPlayer actor(GameTestHelper h) {
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(UUID.randomUUID(), "MasteryTester"));
        var wire = player.connection.getConnection(); new io.netty.channel.embedded.EmbeddedChannel(wire);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(player.server, wire, player,
            net.minecraft.server.network.CommonListenerCookie.createInitial(player.getGameProfile(), false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> outbound) { }
        };
        player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false); player.setNoGravity(true);
        var at = h.absolutePos(new BlockPos(3, 4, 2)); player.setPos(at.getX() + .5, at.getY(), at.getZ() + .5);
        player.setYRot(0); player.setXRot(0); player.setOnGround(true); player.getFoodData().setFoodLevel(17);
        return player;
    }
    private static void fund(ServerPlayer player, SkillTrees.Skill skill, long amount) {
        var data = Copperline.child(Copperline.data(player), skill.ledger());
        if (skill == SkillTrees.Skill.EXPLORATION) data.putLong("Charted", amount / 4); else data.putLong("Marks", amount);
    }
    private static void buy(GameTestHelper h, ServerPlayer player, String id, int count) {
        for (int i = 0; i < count; i++) {
            var result = SkillTrees.purchase(player, id);
            h.assertTrue(result.success(), id + ": " + result.message());
        }
    }
    private static void branches(GameTestHelper h, ServerPlayer player, SkillTrees.Skill skill, int advanced) {
        var nodes = SkillTrees.nodes(skill);
        buy(h, player, nodes.get(0).id(), 2); buy(h, player, nodes.get(1).id(), 2);
        buy(h, player, nodes.get(2).id(), advanced); buy(h, player, nodes.get(3).id(), advanced);
    }
    private static void known(GameTestHelper h, ServerPlayer player, String fact) {
        var advancement = player.server.getAdvancements().get(Copperline.id(fact));
        h.assertTrue(advancement != null, "discovery references missing progression fact: " + fact);
        for (var criterion : advancement.value().criteria().keySet()) player.getAdvancements().award(advancement, criterion);
    }
    private static void close(GameTestHelper h, double actual, double expected, String reason) {
        h.assertTrue(Math.abs(actual - expected) < .003, reason + ": expected " + expected + ", got " + actual);
    }
    private static void ready(ServerPlayer player) {
        player.setSprinting(false); player.fallDistance = 0;
        for (int i = 0; i < 30; i++) player.doTick();
        player.setOnGround(true); player.setDeltaMovement(Vec3.ZERO);
    }
    private static Zombie enemy(GameTestHelper h) {
        var target = EntityType.ZOMBIE.create(h.getLevel()); var at = h.absolutePos(new BlockPos(3, 4, 5));
        target.setPos(at.getX() + .5, at.getY(), at.getZ() + .5); target.setNoAi(true); target.setNoGravity(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100); target.setHealth(100);
        target.getAttribute(Attributes.ARMOR).setBaseValue(0);
        target.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CARVED_PUMPKIN));
        h.assertTrue(h.getLevel().addFreshEntity(target), "hostile fixture failed to spawn"); return target;
    }

    @GameTest(template = "test_room")
    public static void appendedMasteriesKeepLegacyIdsIndependentPurchasesAndSavedRefunds(GameTestHelper h) {
        String[] legacy = {"mining_mastery", "harvest_mastery", "building_mastery", "exploration_mastery",
            "combat_mastery", "sword_mastery", "marksmanship_mastery", "defense_mastery"};
        h.assertTrue(SkillTrees.nodes().size() == 75 && SkillTrees.nodes().size() < SkillTreeMenu.RESET_BASE,
            "new purchase IDs collide with reset commands");
        for (int i = 0; i < legacy.length; i++) h.assertTrue(SkillTrees.node(i * 5 + 4).id().equals(legacy[i]),
            "a legacy mastery moved to another protocol index");
        var player = actor(h);
        for (var skill : disciplines()) {
            fund(player, skill, 2_000_000); branches(h, player, skill, 3);
            var masteries = SkillTrees.nodes(skill).stream().filter(SkillTrees.Node::mastery).toList();
            h.assertTrue(masteries.size() == (skill.ordinal() < 6 ? 3 : 1), "unexpected mastery expansion for " + skill);
            for (var mastery : masteries) {
                if (mastery.id().equals(HeartProgress.STRENGTH)) buy(h, player, HeartProgress.COUNT, 20);
                buy(h, player, mastery.id(), 1);
                h.assertTrue(mastery.nextCost(0) == 128 && mastery.nextCost(1) == 512
                    && (mastery.id().equals(HeartProgress.STRENGTH) ? mastery.value(2) == 2 : mastery.value(Integer.MAX_VALUE) < mastery.amount()), "mastery prices or cap changed");
            }
            h.assertTrue(SkillTrees.nodes(skill).stream().filter(SkillTrees::sideTalent).allMatch(n -> SkillTrees.rank(player, n) == 0),
                "a mastery required or silently purchased an optional side talent");
        }
        var saved = player.saveWithoutId(new CompoundTag()); var loaded = actor(h); loaded.load(saved);
        for (var skill : disciplines()) {
            long spent = SkillTrees.spent(player, skill);
            h.assertTrue(SkillTrees.spent(loaded, skill) == spent, "native save lost allocated XP");
            for (var node : SkillTrees.nodes(skill)) h.assertTrue(SkillTrees.rank(loaded, node) == SkillTrees.rank(player, node),
                "native save lost an independently ranked mastery");
            var refund = SkillTrees.reset(loaded, skill);
            h.assertTrue(refund.success() && refund.amount() == spent && SkillTrees.available(loaded, skill) == 2_000_000,
                "refund lost actual spending or lifetime practice");
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void optionalDiscoveryPurchasesSpanFiveFifteenTwentyFiveAndFortyWithMaterialGates(GameTestHelper h) {
        var player = actor(h); var skill = SkillTrees.Skill.MINING;
        fund(player, skill, 1024); branches(h, player, skill, 1); buy(h, player, "mining_discoveries", 1);
        var node = SkillTrees.node("mining_discoveries").orElseThrow();
        h.assertTrue(SkillTrees.rewardMilestones(node, 1, 1024).getFirst().unlocked()
            && SkillTrees.activeDiscoveries(player, skill) == 0 && SkillTrees.rank(player, "mining_mastery") == 0,
            "first discovery missed the mastery gate or bypassed its material introduction");
        known(h, player, "assay/first_quartz_chips");
        h.assertTrue(SkillTrees.activeDiscoveries(player, skill) == 1, "known first specimen did not activate its paid milestone");
        long before = SkillTrees.spent(player, skill);
        h.assertTrue(!SkillTrees.purchase(player, node.id()).success() && SkillTrees.spent(player, skill) == before,
            "next discovery bypassed its lifetime gate or spent points on rejection");
        fund(player, skill, TradeRanks.START[14]); buy(h, player, node.id(), 1);
        for (int rank : new int[]{20, 21}) {
            fund(player, skill, TradeRanks.START[rank - 1]);
            h.assertTrue(MiningSkill.rank(player) == rank && SkillTrees.miningRank(SkillTrees.earned(player, skill)) == rank
                && !SkillTrees.purchase(player, node.id()).success(), "rank 20/21 was clamped to ten or opened level-25 discovery");
        }
        fund(player, skill, TradeRanks.START[24]); buy(h, player, node.id(), 1);
        fund(player, skill, TradeRanks.START[39]); buy(h, player, node.id(), 1);
        h.assertTrue(SkillTrees.miningMaxRank() == 40 && MiningSkill.rank(player) == 40
            && !SkillTrees.purchase(player, node.id()).success() && node.nextCost(4) == SkillTrees.UNPAYABLE,
            "level forty discovery did not terminate after exactly four purchases");
        known(h, player, "assay/first_luminous_grit"); known(h, player, "assay/first_lapis_concentrate");
        known(h, player, "shop/discovered/coppermine/tin_ingot");
        h.assertTrue(SkillTrees.activeDiscoveries(player, skill) == 15, "fully paid and introduced specimen pool is incomplete");
        before = SkillTrees.spent(player, skill);
        var saved = player.saveWithoutId(new CompoundTag()); var loaded = actor(h); loaded.load(saved);
        h.assertTrue(SkillTrees.rank(loaded, node.id()) == 4 && SkillTrees.spent(loaded, skill) == before,
            "discovery milestones failed native persistence");
        TradeRanks.add(Copperline.child(Copperline.data(player), "Mining"), 10);
        h.assertTrue(MiningSkill.rank(player) == 40 && SkillTrees.available(player, skill) == TradeRanks.START[39] + 10L - before,
            "practice stopped funding investments at maximum mining level");
        var refund = SkillTrees.reset(player, skill);
        h.assertTrue(refund.amount() == before && SkillTrees.activeDiscoveries(player, skill) == 0
            && SkillTrees.discoveryMask(player, skill) == 15 && MiningSkill.rank(player) == 40,
            "refund left rewards enabled or erased independently earned material discoveries");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void nativeMenuKeepsMaterialIntroductionBitsSeparateFromBoughtDiscoveryRanks(GameTestHelper h) {
        var player = actor(h);
        for (var skill : new SkillTrees.Skill[]{SkillTrees.Skill.MINING, SkillTrees.Skill.HARVEST}) {
            fund(player, skill, 2_000_000); branches(h, player, skill, 1);
            buy(h, player, skill == SkillTrees.Skill.MINING ? "mining_discoveries" : "harvest_discoveries", 1);
        }
        var server = new SkillTreeMenu(17, player.getInventory(), SkillTrees.Skill.MINING);
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess()); wire.writeVarInt(SkillTrees.Skill.MINING.ordinal());
        var mirror = new SkillTreeMenu(17, player.getInventory(), wire); wire.release();
        server.addSlotListener(new ContainerListener() {
            @Override public void slotChanged(AbstractContainerMenu menu, int slot, ItemStack stack) { }
            @Override public void dataChanged(AbstractContainerMenu menu, int field, int value) { mirror.setData(field, (short)value); }
        });
        server.broadcastChanges();
        h.assertTrue(mirror.rank("mining_discoveries") == 1 && mirror.rank("harvest_discoveries") == 1
            && mirror.discoveryMask(SkillTrees.Skill.MINING) == 0 && mirror.discoveryMask(SkillTrees.Skill.HARVEST) == 13,
            "bought discovery ranks or introduction bits crossed fields during native menu synchronization");
        known(h, player, "assay/first_luminous_grit"); server.broadcastChanges();
        h.assertTrue(mirror.discoveryMask(SkillTrees.Skill.MINING) == 2 && SkillTrees.activeDiscoveries(player, SkillTrees.Skill.MINING) == 0,
            "introducing an unpurchased later material activated the first specimen or set the wrong bit");
        known(h, player, "assay/first_quartz_chips"); known(h, player, "village/garden"); server.broadcastChanges();
        h.assertTrue(mirror.discoveryMask(SkillTrees.Skill.MINING) == 3 && mirror.discoveryMask(SkillTrees.Skill.HARVEST) == 15
            && mirror.earned(SkillTrees.Skill.MINING) == 2_000_000 && mirror.earned(SkillTrees.Skill.HARVEST) == 2_000_000,
            "new introduction flags corrupted lifetime XP or the other discovery pool");
        SkillTrees.reset(player, SkillTrees.Skill.MINING); server.broadcastChanges();
        h.assertTrue(mirror.rank("mining_discoveries") == 0 && mirror.discoveryMask(SkillTrees.Skill.MINING) == 3
            && mirror.rank("harvest_discoveries") == 1 && mirror.available(SkillTrees.Skill.MINING) == 2_000_000,
            "live refund erased a material receipt, another skill, or left stale paid discovery ranks");
        h.succeed();
    }

    private static long pocket(GameTestHelper h, ServerPlayer player, int seed) {
        var at = h.absolutePos(new BlockPos(6, 12, 6));
        var ledger = Copperline.child(Copperline.data(player), "Mining");
        ledger.putInt("Dry", 30); ledger.remove("LastStroke"); player.getRandom().setSeed(seed);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        h.getLevel().setBlockAndUpdate(at, Blocks.IRON_ORE.defaultBlockState());
        h.assertTrue(player.gameMode.destroyBlock(at), "native pocket mining failed");
        return player.getInventory().countItem(Items.RAW_IRON);
    }

    @GameTest(template = "test_room")
    public static void nativeMiningSpecimensAreAdditiveBoundedAndNeverMultiplyPractice(GameTestHelper h) {
        var player = actor(h); fund(player, SkillTrees.Skill.MINING, 2_000_000);
        branches(h, player, SkillTrees.Skill.MINING, 3); buy(h, player, "mining_discoveries", 4);
        known(h, player, "assay/first_quartz_chips"); known(h, player, "assay/first_luminous_grit");
        known(h, player, "assay/first_lapis_concentrate"); known(h, player, "shop/discovered/coppermine/tin_ingot");
        buy(h, player, "mining_mastery", 20); buy(h, player, "mining_streamcraft_mastery", 20);
        close(h, PassiveSkillEffects.miningYield(player, true), .55, "pickaxe pocket received the hand-sifting investment");
        close(h, PassiveSkillEffects.handSiftingYield(player, true), .65, "mesh pocket omitted its focused yield");
        close(h, PassiveSkillEffects.handSiftingYield(player, false), .35, "guaranteed sifting materials included pocket-only yield");
        var items = List.of("quartz_chips", "luminous_grit", "lapis_concentrate", "tin_fines").stream()
            .map(id -> BuiltInRegistries.ITEM.get(Copperline.id(id))).toList();
        h.assertTrue(items.stream().noneMatch(item -> item == Items.AIR), "a specimen does not exist in the running registry");
        long marks = MiningSkill.marks(player); int found = 0;
        for (int i = 0; i < 64; i++) {
            player.getInventory().clearContent(); pocket(h, player, i * 7919 + 7);
            h.assertTrue(player.getInventory().countItem(Items.RAW_IRON) >= 3, "optional specimen replaced the original ore pocket");
            for (var item : items) {
                int count = player.getInventory().countItem(item);
                h.assertTrue(count <= 4, "additive specimen exceeded the shared double-yield cap"); found += count;
            }
        }
        h.assertTrue(found > 0 && MiningSkill.marks(player) == marks + 64 * 3,
            "native discoveries never paid or multiplied their block's skill practice");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 220)
    public static void paidFiberMeshAppliesStreamcraftToGuaranteedMaterialsWithoutChangingInputOrCooldown(GameTestHelper h) {
        var source = h.absolutePos(new BlockPos(2, 15, 3)); var stream = source.east();
        HydraulicRigGameTests.flume(h.getLevel(), source, Direction.EAST, 1, 4);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(h.getLevel().getFluidState(stream).getFlow(h.getLevel(), stream)
                .horizontalDistanceSqr() > .01, "waiting for running water"))
            .thenExecute(() -> {
                var player = actor(h); fund(player, SkillTrees.Skill.MINING, 2_000_000);
                buy(h, player, "mining_rhythm", 2); buy(h, player, "mining_deep_work", 3);
                buy(h, player, "mining_streamcraft_mastery", 20);
                player.setPos(stream.getX() + .5, stream.getY() + 1.05, stream.getZ() + .5); player.setXRot(90);
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(RefinerContent.FIBER_MESH.get()));
                player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 8));
                known(h, player, "quarry/first_hand_sift");
                long seed = 0;
                while (RandomSource.create(seed).nextDouble() >= .10) seed++;
                player.getRandom().setSeed(seed);
                var ledger = Copperline.child(Copperline.data(player), "Mining"); ledger.putInt("Dry", 30);
                long marks = MiningSkill.marks(player);
                player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
                h.assertTrue(player.getInventory().countItem(Items.ANDESITE) == 2 && player.getOffhandItem().getCount() == 4
                    && MiningSkill.marks(player) == marks + 2, "focused guaranteed sift yield failed or changed four-cobble payment");
                h.assertTrue(player.getInventory().countItem(FoldstoneContent.GRAIN.get()) == 1,
                    "streamcraft should multiply the guaranteed andesite without multiplying the discovery");
                int andesite = player.getInventory().countItem(Items.ANDESITE);
                player.gameMode.useItem(player, player.serverLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND);
                h.assertTrue(player.getOffhandItem().getCount() == 4 && MiningSkill.marks(player) == marks + 2
                    && player.getInventory().countItem(Items.ANDESITE) == andesite, "mastery bypassed native mesh cooldown");
            }).thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void frequencyInvestmentsAddProbabilityWithoutTrainingOrChangingYield(GameTestHelper h) {
        var player = actor(h);
        String[][] paths = {{"mining_prospector", "mining_prospecting_mastery"},
            {"harvest_gleaner", "harvest_forester_mastery"}, {"harvest_gleaner", "harvest_fieldkeeper_mastery"},
            {"building_craft", "building_workshop_mastery"}};
        for (var skill : new SkillTrees.Skill[]{SkillTrees.Skill.MINING, SkillTrees.Skill.HARVEST, SkillTrees.Skill.BUILDING}) {
            fund(player, skill, 2_000_000); branches(h, player, skill, 3);
        }
        for (var path : paths) {
            var skill = SkillTrees.node(path[0]).orElseThrow().skill(); long practice = SkillTrees.earned(player, skill);
            var base = RandomSource.create(3917); var improved = RandomSource.create(3917);
            int before = 0, after = 0;
            for (int i = 0; i < 10000; i++) if (PassiveSkillEffects.find(player, path[0], base, 5)) before++;
            buy(h, player, path[1], 20);
            for (int i = 0; i < 10000; i++) if (PassiveSkillEffects.find(player, path[0], improved, 5, path[1])) after++;
            h.assertTrue(after - before > 850 && after - before < 1150 && SkillTrees.earned(player, skill) == practice,
                "frequency investment did not add its ten percentage points or minted practice: " + path[1]);
        }
        h.assertTrue(SkillTrees.value(player, "mining_mastery") == 0 && SkillTrees.value(player, "harvest_mastery") == 0
            && SkillTrees.value(player, "building_mastery") == 0, "frequency investments bought a yield mastery");
        h.succeed();
    }

    private static long chanceSeed(double minimum, double maximum) {
        for (long seed = 0; ; seed++) {
            double value = RandomSource.create(seed).nextDouble();
            if (value > minimum && value < maximum) return seed;
        }
    }
    private static void freshRoll(ServerPlayer player, String ledger, long seed) {
        var data = Copperline.child(Copperline.data(player), ledger);
        data.putInt("Dry", 0); data.putBoolean("Found", true); data.remove("LastStroke"); player.getRandom().setSeed(seed);
    }
    private static boolean nativeHarvestFind(GameTestHelper h, ServerPlayer player, boolean timber, long seed) {
        var at = h.absolutePos(new BlockPos(5, 12, 5));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        freshRoll(player, "Harvest", seed);
        h.getLevel().setBlockAndUpdate(at.below(), timber ? Blocks.DIRT.defaultBlockState() : Blocks.FARMLAND.defaultBlockState());
        h.getLevel().setBlockAndUpdate(at, timber ? Blocks.OAK_LOG.defaultBlockState()
            : Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
        h.assertTrue(player.gameMode.destroyBlock(at), "native frequency harvest failed");
        return Copperline.data(player).getCompound("Harvest").getInt("Dry") == 0;
    }
    private static boolean nativeCraftFind(GameTestHelper h, ServerPlayer player, long seed) {
        var at = h.absolutePos(new BlockPos(5, 12, 2)); h.getLevel().setBlockAndUpdate(at, Blocks.CRAFTING_TABLE.defaultBlockState());
        var menu = new CraftingMenu(10, player.getInventory(), ContainerLevelAccess.create(h.getLevel(), at)); player.containerMenu = menu;
        for (int slot : new int[]{1, 2, 3, 4, 6, 7, 8, 9}) menu.getSlot(slot).set(new ItemStack(Items.COBBLESTONE));
        menu.broadcastChanges(); freshRoll(player, "Building", seed); menu.clicked(0, 0, ClickType.PICKUP, player);
        h.assertTrue(menu.getCarried().is(Items.FURNACE), "native frequency craft failed");
        player.containerMenu = player.inventoryMenu;
        return Copperline.data(player).getCompound("Building").getInt("Dry") == 0;
    }

    @GameTest(template = "test_room")
    public static void nativeFrequencyRoutesApplyOnlyTheirTimberFieldAndWorkshopInvestments(GameTestHelper h) {
        var player = actor(h);
        for (var skill : new SkillTrees.Skill[]{SkillTrees.Skill.MINING, SkillTrees.Skill.HARVEST, SkillTrees.Skill.BUILDING}) {
            fund(player, skill, 2_000_000); branches(h, player, skill, 3);
        }
        long miningSeed = chanceSeed(.24, .34); var at = h.absolutePos(new BlockPos(2, 12, 5));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
        freshRoll(player, "Mining", miningSeed); h.getLevel().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        h.assertTrue(player.gameMode.destroyBlock(at) && Copperline.data(player).getCompound("Mining").getInt("Dry") == 1,
            "baseline mineral-pocket seed was not outside the finite chance");
        buy(h, player, "mining_prospecting_mastery", 20);
        freshRoll(player, "Mining", miningSeed); h.getLevel().setBlockAndUpdate(at, Blocks.STONE.defaultBlockState());
        h.assertTrue(player.gameMode.destroyBlock(at) && Copperline.data(player).getCompound("Mining").getInt("Dry") == 0,
            "Prospecting was not connected to the native mining reward path");
        long seed = chanceSeed(.29, .39);
        buy(h, player, "harvest_forester_mastery", 20);
        h.assertTrue(nativeHarvestFind(h, player, true, seed) && !nativeHarvestFind(h, player, false, seed),
            "Forester chance did not distinguish timber from fieldwork");
        buy(h, player, "harvest_fieldkeeper_mastery", 20);
        h.assertTrue(nativeHarvestFind(h, player, false, seed)
            && !nativeHarvestFind(h, player, true, chanceSeed(.39, .49)), "Fieldkeeper missed fieldwork or doubled timber chance");
        h.assertTrue(!nativeCraftFind(h, player, seed), "baseline workshop seed unexpectedly paid a dividend");
        buy(h, player, "building_workshop_mastery", 20);
        h.assertTrue(nativeCraftFind(h, player, seed), "Workshop was not connected to the native crafting transaction");
        var placement = h.absolutePos(new BlockPos(2, 12, 2)); h.getLevel().setBlockAndUpdate(placement.below(), Blocks.STONE.defaultBlockState());
        player.setPos(placement.getX() + .5, placement.getY(), placement.getZ() + 2.5);
        // Fund the separate placement pool to make this a real roll, even on the first placed block.
        var building = Copperline.child(Copperline.data(player), "Building");
        var profile = IndustrialProfile.active(player.server);
        var bricks = Blocks.STONE_BRICKS.defaultBlockState();
        for (int i = 0; i < 4; i++) new BuilderRewards.Reserve(building, profile, bricks, 25);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE_BRICKS)); freshRoll(player, "Building", seed);
        player.gameMode.useItemOn(player, h.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(placement.below()).add(0, .5, 0), Direction.UP, placement.below(), false));
        h.assertTrue(h.getLevel().getBlockState(placement).is(Blocks.STONE_BRICKS)
            && building.getInt("Dry") == 0 && building.getInt("ReserveDry") == 1,
            "Workshop chance leaked into a funded placement or the placement advanced the workshop counter");
        h.assertTrue(MiningSkill.marks(player) == 2_000_002 && HarvestSkill.marks(player) == 2_000_008
            && BuilderSkill.marks(player) == 2_000_007, "frequency choices changed the actual work's practice awards");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void harvestDiscoveriesFollowActivitiesGardenGateAndRealCropFinds(GameTestHelper h) {
        var player = actor(h); fund(player, SkillTrees.Skill.HARVEST, 2_000_000);
        branches(h, player, SkillTrees.Skill.HARVEST, 1); buy(h, player, "harvest_discoveries", 4);
        h.assertTrue(SkillTrees.discoveryMask(player, SkillTrees.Skill.HARVEST) == 13, "flax bypassed the existing growing-bed introduction");
        known(h, player, "village/garden");
        h.assertTrue(SkillTrees.activeDiscoveries(player, SkillTrees.Skill.HARVEST) == 15, "introduced harvest discovery did not activate");
        var flax = BuiltInRegistries.ITEM.get(Copperline.id("flax_seeds"));
        h.assertTrue(flax != Items.AIR, "flax seed reward is not registered");
        boolean bone = false, seed = false, honey = false, moss = false;
        long marks = HarvestSkill.marks(player);
        for (int i = 0; i < 128; i++) {
            player.getRandom().setSeed(i * 1237L + 3);
            var field = HarvestSkill.discoveryReward(player, Blocks.WHEAT.defaultBlockState(), false, false);
            h.assertTrue(!field.is(Items.HONEYCOMB), "fieldwork granted a timber-only honeycomb");
            bone |= field.is(Items.BONE_MEAL); seed |= field.is(flax); moss |= field.is(Items.MOSS_BLOCK);
            var timber = HarvestSkill.discoveryReward(player, Blocks.OAK_LOG.defaultBlockState(), false, false);
            h.assertTrue(!timber.is(Items.BONE_MEAL) && !timber.is(flax), "timber granted field-only supplies");
            honey |= timber.is(Items.HONEYCOMB);
            h.assertTrue(HarvestSkill.discoveryReward(player, Blocks.CRIMSON_STEM.defaultBlockState(), false, false).isEmpty()
                && HarvestSkill.discoveryReward(player, Blocks.OAK_LOG.defaultBlockState(), false, true).isEmpty(),
                "Nether stems or shearing received overworld discovery supplies");
            var fishing = HarvestSkill.discoveryReward(player, Blocks.WATER.defaultBlockState(), true, false);
            h.assertTrue(fishing.isEmpty() || fishing.is(Items.BONE_MEAL) || fishing.is(Items.MOSS_BLOCK),
                "fishing discovery supplied timber or field-only materials");
        }
        h.assertTrue(bone && seed && honey && moss && HarvestSkill.marks(player) == marks,
            "a paid harvest reward type was unreachable or generating supplies trained practice");
        var at = h.absolutePos(new BlockPos(6, 12, 6)); int supplies = 0;
        for (int i = 0; i < 32; i++) {
            player.getInventory().clearContent(); player.getRandom().setSeed(i * 1237L + 3);
            var ledger = Copperline.child(Copperline.data(player), "Harvest"); ledger.putInt("Dry", 30); ledger.remove("LastStroke");
            h.getLevel().setBlockAndUpdate(at.below(), Blocks.FARMLAND.defaultBlockState());
            h.getLevel().setBlockAndUpdate(at, Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7));
            h.assertTrue(player.gameMode.destroyBlock(at), "native crop harvest failed");
            h.assertTrue(player.getInventory().countItem(Items.WHEAT) > 0 && player.getInventory().countItem(Items.WHEAT_SEEDS) > 0,
                "discovery replaced the original crop find");
            supplies += player.getInventory().countItem(Items.BONE_MEAL) + player.getInventory().countItem(flax)
                + player.getInventory().countItem(Items.MOSS_BLOCK);
        }
        h.assertTrue(supplies > 0 && HarvestSkill.marks(player) == marks + 64, "native crop discovery failed or changed practice");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void precisionFinisherAndEnduranceRespectNativeChargeTargetsAndDamageCaps(GameTestHelper h) {
        var player = actor(h); fund(player, SkillTrees.Skill.COMBAT, 2_000_000); fund(player, SkillTrees.Skill.SWORDSMANSHIP, 2_000_000);
        // ServerPlayer.tick ages spawn protection; ready() uses doTick only to prepare native attack charge.
        for (int i = 0; i < 61; i++) player.tick();
        branches(h, player, SkillTrees.Skill.COMBAT, 3); branches(h, player, SkillTrees.Skill.SWORDSMANSHIP, 3);
        buy(h, player, "combat_finisher_mastery", 20); buy(h, player, "combat_endurance_mastery", 20);
        buy(h, player, "sword_precision_mastery", 20);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)); ready(player);
        double base = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var target = enemy(h); player.attack(target);
        close(h, 100 - target.getHealth(), base * 1.345, "full-health charged sword included finisher or lost precision");
        target.setHealth(30); target.invulnerableTime = 0; ready(player); player.attack(target);
        close(h, 30 - target.getHealth(), base * 1.57, "low-health strike omitted the additive finisher investment");
        target.setHealth(100); target.invulnerableTime = 0; ready(player); player.resetAttackStrengthTicker();
        double charge = player.getAttackStrengthScale(.5f); player.attack(target);
        close(h, 100 - target.getHealth(), base * (.2 + charge * charge * .8) * 1.12,
            "uncharged sword received precision mastery");
        double health = player.getHealth(); player.invulnerableTime = 0;
        h.assertTrue(player.hurt(h.getLevel().damageSources().mobAttack(target), 4), "native hostile damage was rejected before mitigation");
        close(h, health - player.getHealth(), 4 * .83, "hostile mitigation did not add guard, sword guard and endurance");
        health = player.getHealth(); player.invulnerableTime = 0;
        h.assertTrue(player.hurt(h.getLevel().damageSources().generic(), 2), "native environmental damage was rejected");
        close(h, health - player.getHealth(), 2, "hostile endurance leaked to environmental damage");
        buy(h, player, "combat_guard", 3); buy(h, player, "sword_guard", 3);
        fund(player, SkillTrees.Skill.DEFENSE, 10000); buy(h, player, "defense_guard", 5);
        var ranks = Copperline.child(Copperline.child(Copperline.child(Copperline.data(player), "SkillTrees"), "combat"), "Ranks");
        ranks.putInt("combat_endurance_mastery", Integer.MAX_VALUE);
        health = player.getHealth(); player.invulnerableTime = 0;
        h.assertTrue(player.hurt(h.getLevel().damageSources().mobAttack(target), 4), "native hostile damage was rejected before the combined guard cap");
        close(h, health - player.getHealth(), 2, "combined guards exceeded or missed the shared fifty-percent cap");
        target.discard(); h.succeed();
    }

    @GameTest(template = "test_room")
    public static void travelScaffoldTempoAndCartographyComposeWithoutFundingTheirOwnPractice(GameTestHelper h) {
        var player = actor(h);
        for (var skill : new SkillTrees.Skill[]{SkillTrees.Skill.BUILDING, SkillTrees.Skill.EXPLORATION, SkillTrees.Skill.SWORDSMANSHIP}) {
            fund(player, skill, 2_000_000); branches(h, player, skill, 3);
        }
        buy(h, player, "building_scaffold_mastery", 20); buy(h, player, "exploration_trailcraft_mastery", 20);
        buy(h, player, "exploration_cartography_mastery", 20); buy(h, player, "sword_tempo_mastery", 20);
        close(h, player.getAttributeValue(Attributes.MOVEMENT_SPEED), .1 * 1.09, "trailcraft omitted movement or doubled its roots");
        close(h, player.getAttributeValue(NeoForgeMod.SWIM_SPEED), 1.225, "trailcraft omitted swim scaling");
        double reach = player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.STONE_BRICKS)); PassiveSkillEffects.refresh(player);
        close(h, player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), reach + 1.1, "scaffold investment did not follow an offhand block");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY); PassiveSkillEffects.refresh(player);
        close(h, player.getAttributeValue(Attributes.BLOCK_INTERACTION_RANGE), reach, "scaffold reach remained without a block");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)); ready(player);
        close(h, player.getAttributeValue(Attributes.ATTACK_SPEED), 1.6 * 1.18, "tempo used the wrong native weapon speed");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STICK)); ready(player);
        close(h, player.getAttributeValue(Attributes.ATTACK_SPEED), 4, "tempo leaked to a non-sword");
        long practice = SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION); int money = player.totalExperience;
        for (int i = 0; i < 5; i++) {
            var at = h.absolutePos(new BlockPos(i + 1, 30, 5));
            h.assertTrue(ExplorationSkill.discover(player, ExplorationSites.Type.LANDFORM, at, "mastery survey")
                && !ExplorationSkill.discover(player, ExplorationSites.Type.LANDFORM, at, "mastery survey"), "site paid more than once");
        }
        h.assertTrue(player.totalExperience == money + 76 && SkillTrees.earned(player, SkillTrees.Skill.EXPLORATION) == practice + 80,
            "cartography did not add ninety-percent vanilla survey XP or multiplied lifetime practice");
        h.succeed();
    }
}
