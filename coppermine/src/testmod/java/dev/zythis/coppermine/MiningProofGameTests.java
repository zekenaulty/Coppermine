package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MiningProofGameTests {
    @GameTest(template = "test_room")
    public static void proofRequiresRealOreAndRealDropsEvenWithInventoryDiscovery(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(2, 15, 2));
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        RewardDelivery.give(player, new ItemStack(Items.DIAMOND));
        RewardDelivery.give(player, new ItemStack(Items.GOLD_INGOT));
        RewardDelivery.give(player, new ItemStack(AdvancedWorksGameTests.item("coppermine:fired_carbon_pellet")));
        ShopDiscovery.reconcile(player);
        h.assertTrue(!MiningProof.diamond(player) && !MiningProof.gold(player) && !MiningProof.carbon(player),
                "possession signed a mining operation");
        var main = InteractionHand.MAIN_HAND;
        level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
        player.setItemInHand(main, new ItemStack(Items.DIAMOND_ORE));
        player.gameMode.useItemOn(player, level, player.getMainHandItem(), main,
                new BlockHitResult(Vec3.atCenterOf(at.below()).add(0, .5, 0), Direction.UP, at.below(), false));
        h.assertTrue(level.getBlockState(at).is(Blocks.DIAMOND_ORE), "failed to place ore");
        player.setItemInHand(main, new ItemStack(Items.IRON_PICKAXE));
        h.assertTrue(player.gameMode.destroyBlock(at) && !MiningProof.diamond(player), "recycled placed diamond ore");

        var silk = new ItemStack(Items.IRON_PICKAXE);
        silk.enchant(level.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SILK_TOUCH), 1);
        player.setItemInHand(main, silk);
        level.setBlockAndUpdate(at, Blocks.GOLD_ORE.defaultBlockState());
        h.assertTrue(player.gameMode.destroyBlock(at) && !MiningProof.gold(player), "silk-touched gold signed the proof");
        player.setItemInHand(main, new ItemStack(Items.IRON_PICKAXE));
        level.setBlockAndUpdate(at, Blocks.DEEPSLATE_GOLD_ORE.defaultBlockState());
        h.assertTrue(player.gameMode.destroyBlock(at) && MiningProof.gold(player), "missed mined raw gold");
        level.setBlockAndUpdate(at, Blocks.DIAMOND_ORE.defaultBlockState());
        h.assertTrue(player.gameMode.destroyBlock(at) && MiningProof.diamond(player), "missed mined diamond");
        h.assertTrue(!MiningProof.diamond(IntegratedKilnGameTests.actor(h, at)) && !MiningProof.carbon(player),
                "ore knowledge leaked to a different operator or lesson");
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void onlyAPaidHandRinseCanProveARecoveredGoldFine(GameTestHelper h) {
        var level = h.getLevel();
        var source = h.absolutePos(new BlockPos(2, 15, 3));
        var stream = source.east();
        HydraulicRigGameTests.flume(level, source, Direction.EAST, 1, 4);
        var player = IntegratedKilnGameTests.actor(h, stream);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        player.setPos(stream.getX() + .5, stream.getY() + 1.05, stream.getZ() + .5);
        player.setXRot(90);
        player.setYRot(0);
        player.setItemInHand(InteractionHand.MAIN_HAND, RefineryMesh.GOLD.sample());
        h.startSequence().thenWaitUntil(() -> h.assertTrue(
                level.getFluidState(stream).getFlow(level, stream).horizontalDistanceSqr() > .01, "waiting for water"))
                .thenExecute(() -> {
                    player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COBBLESTONE, 3));
                    HandSifting.use(level, player, InteractionHand.MAIN_HAND);
                    h.assertTrue(!MiningProof.gold(player) && player.getOffhandItem().getCount() == 3, "unpaid rinse counted");
                    player.getOffhandItem().grow(1);
                    HandSifting.use(level, player, InteractionHand.MAIN_HAND);
                    h.assertTrue(MiningProof.gold(player) && player.getOffhandItem().isEmpty()
                            && player.getInventory().countItem(AdvancedWorksGameTests.item("coppermine:gold_fines")) > 0,
                            "a paid gold fine missed its personal proof");
                }).thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void carbonDiamondCreditRequiresOriginalProfileAndActualProduct(GameTestHelper h) {
        var level = h.getLevel();
        var owner = IntegratedKilnGameTests.actor(h, h.absolutePos(new BlockPos(2, 2, 2)));
        owner.setGameMode(GameType.SURVIVAL);
        var uid = owner.getUUID();
        var unpack = WorkshopPlanner.producer(level, ResourceLocation.withDefaultNamespace("diamond"));
        h.assertTrue(unpack != null && ProductionMastery.paid(level, uid, unpack) == null, "a block unpack granted diamond credit");
        var press = WorkshopPlanner.producer(level, Copperline.id("compacting/diamond_from_carbon"));
        var credit = ProductionMastery.paid(level, uid, press);
        h.assertTrue(credit != null && !MiningProof.diamond(owner), "missing charge or early proof");
        var pending = credit.save();
        var earlier = IndustrialProfile.active(owner.server) == IndustrialProfile.EASY
                ? IndustrialProfile.NORMAL : IndustrialProfile.EASY;
        pending.putString("Profile", earlier.id());
        var restored = ProductionMastery.Credit.read(pending);
        restored.delivered(level, List.of(new ItemStack(Items.QUARTZ)), 1);
        h.assertTrue(ProductionMastery.of(owner.server).units(restored) == 0, "wrong delivery signed the charge");
        restored.delivered(level, List.of(new ItemStack(Items.DIAMOND)), 1);
        var saved = ProductionMastery.of(owner.server).save(new net.minecraft.nbt.CompoundTag(), level.registryAccess());
        var ledger = ProductionMastery.load(saved, level.registryAccess());
        h.assertTrue(!MiningProof.diamond(owner) && ledger.units(restored) == 1 && ledger.units(credit) == 0
                && !ProductionMastery.tracks(ResourceLocation.withDefaultNamespace("diamond")),
                "a paid delivery crossed profiles, changed the shop catalog or lost its proof");
        h.succeed();
    }
}
