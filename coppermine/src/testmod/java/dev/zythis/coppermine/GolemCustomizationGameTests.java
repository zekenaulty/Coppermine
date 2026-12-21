package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class GolemCustomizationGameTests {
    private static void use(ServerPlayer player, BlockPos pos, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.gameMode.useItemOn(player, player.serverLevel(), stack, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(pos).relative(Direction.UP, .5), Direction.UP, pos, false));
    }

    @GameTest(template = "test_room")
    public static void allFiveWorkersKeepPaintAndNameThroughSurvivalRelocation(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(at.below(), Blocks.STONE.defaultBlockState());
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        for (var block : List.of(GolemContent.ASSEMBLY_GOLEM.get(), ArtisanGolemContent.BLOCK.get(),
                ProcessGolemContent.MIXER.get(), ProcessGolemContent.PRESS.get(), GardenContent.GARDENER.get())) {
            level.setBlockAndUpdate(at, block.defaultBlockState());
            var golem = (AbstractMechanicalGolemEntity) level.getBlockEntity(at);
            var name = Component.literal("Pip").withStyle(net.minecraft.ChatFormatting.AQUA);
            var tag = new ItemStack(Items.NAME_TAG, 2);
            tag.set(DataComponents.CUSTOM_NAME, name);
            use(player, at, tag);
            use(player, at, tag);
            h.assertTrue(tag.getCount() == 1 && name.equals(golem.getName()), "name tag use failed for " + block);
            var dye = new ItemStack(Items.CYAN_DYE, 2);
            use(player, at, dye);
            use(player, at, dye);
            h.assertTrue(dye.getCount() == 1 && golem.paintColor() == DyeColor.CYAN, "dye use failed for " + block);

            var saved = golem.saveCustomOnly(level.registryAccess());
            var update = golem.getUpdateTag(level.registryAccess());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
            h.assertTrue(player.gameMode.destroyBlock(at), "could not mine " + block);
            var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1),
                    item -> item.getItem().is(block.asItem()));
            h.assertTrue(drops.size() == 1, "expected one packed " + block);
            var item = drops.getFirst().getItem().copy();
            drops.getFirst().discard();
            h.assertTrue(name.equals(item.getHoverName()) && item.getMaxStackSize() == 1
                    && item.get(DataComponents.BASE_COLOR) == DyeColor.CYAN, "lost personality in drop for " + block);
            use(player, at.below(), item);
            var placed = (AbstractMechanicalGolemEntity) level.getBlockEntity(at);
            h.assertTrue(placed != null && name.equals(placed.getCustomName()) && placed.paintColor() == DyeColor.CYAN,
                    "lost personality when placing " + block);
            level.removeBlock(at, false);
            level.setBlockAndUpdate(at, block.defaultBlockState());
            placed = (AbstractMechanicalGolemEntity) level.getBlockEntity(at);
            placed.loadCustomOnly(saved, level.registryAccess());
            h.assertTrue(name.equals(placed.getName()) && placed.paintColor() == DyeColor.CYAN, "lost personality on load");
            placed.read(new net.minecraft.nbt.CompoundTag(), level.registryAccess(), true);
            h.assertTrue(placed.getCustomName() == null && placed.paintColor() == null, "legacy golem inherited paint");
            placed.read(update, level.registryAccess(), true);
            h.assertTrue(name.equals(placed.getCustomName()) && placed.paintColor() == DyeColor.CYAN, "client update lost personality");
            level.removeBlock(at, false);
        }
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void paintRespectsBuildRightsAndCreativeAndCanBeWashedOff(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(at, GardenContent.GARDENER.get().defaultBlockState());
        var golem = (AbstractMechanicalGolemEntity) level.getBlockEntity(at);
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setShiftKeyDown(false);
        player.setGameMode(GameType.ADVENTURE);
        var dye = new ItemStack(Items.ORANGE_DYE);
        use(player, at, dye);
        h.assertTrue(golem.paintColor() == null && dye.getCount() == 1, "paint bypassed build permission");
        player.setGameMode(GameType.CREATIVE);
        use(player, at, dye);
        h.assertTrue(golem.paintColor() == DyeColor.ORANGE && dye.getCount() == 1, "creative paint consumed dye");
        var blank = new ItemStack(Items.NAME_TAG);
        use(player, at, blank);
        h.assertTrue(golem.getCustomName() == null && blank.getCount() == 1, "blank tag became a name");
        var sponge = new ItemStack(Items.WET_SPONGE);
        player.setGameMode(GameType.SURVIVAL);
        use(player, at, sponge);
        h.assertTrue(golem.paintColor() == null && sponge.getCount() == 1, "washing did not restore workshop finish");
        var kit = new ItemStack(GardenContent.GARDENER.get());
        kit.applyComponents(golem.collectComponents());
        h.assertTrue(kit.getMaxStackSize() == 64, "plain golem kept cosmetic components");
        h.succeed();
    }
}
