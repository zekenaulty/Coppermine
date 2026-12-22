package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.CompoundContainer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;

/**
 * Upgrades a placed chest or barrel one tier in place (#392). Every check runs before anything changes; a declined
 * upgrade changes nothing and keeps the kit. A successful one keeps contents, item components, the name, the lock,
 * facing and waterlogging, and the block stays where automation already reaches it.
 */
public final class StorageUpgrade {
    public enum Result { UPGRADED, NOT_STORAGE, DOUBLE_CHEST, WRONG_TIER, LOOT, IN_USE, FAILED }

    private StorageUpgrade() {}

    /** The tier of a container a kit can work on: plain vanilla chests and barrels count as wood. Null for anything else. */
    public static StorageTier tierOf(BlockState state) {
        if (state.is(Blocks.CHEST) || state.is(Blocks.BARREL)) return StorageTier.WOOD;
        return state.getBlock() instanceof TieredStorageBlock block ? block.tier() : null;
    }

    private static boolean chest(BlockState state) {
        return state.is(Blocks.CHEST) || state.getBlock() instanceof TieredChestBlock;
    }

    public static Result upgrade(Level level, BlockPos pos, StorageTier target) {
        return upgrade(level, pos, target, null);
    }

    /**
     * Raises the container one tier where it stands. The new tier takes the kit's finish (#426); a kit without one,
     * or with another tier's, leaves the tier's own look, whatever finish the old tier had.
     */
    public static Result upgrade(Level level, BlockPos pos, StorageTier target, StorageFinish finish) {
        BlockState state = level.getBlockState(pos);
        StorageTier from = tierOf(state);
        if (from == null) return Result.NOT_STORAGE;
        if (state.is(Blocks.CHEST) && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) return Result.DOUBLE_CHEST;
        if (target.previous() != from) return Result.WRONG_TIER;
        if (!(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity old)) return Result.NOT_STORAGE;
        // Upgrading an unopened loot container would bypass its loot, including Lootr's per-player loot.
        if (old.getLootTable() != null) return Result.LOOT;
        if (inUse(level, old)) return Result.IN_USE;

        BlockState next = chest(state)
                ? TieredStorageContent.chest(target).defaultBlockState()
                        .setValue(TieredChestBlock.FACING, state.getValue(BlockStateProperties.HORIZONTAL_FACING))
                        .setValue(TieredChestBlock.WATERLOGGED, state.getValue(BlockStateProperties.WATERLOGGED))
                : TieredStorageContent.barrel(target).defaultBlockState()
                        .setValue(TieredBarrelBlock.FACING, state.getValue(BlockStateProperties.FACING));
        // Contents travel inside the components, so the old block must not drop them as it goes.
        DataComponentPatch kept = patch(old.collectComponents());
        old.clearContent();
        if (level.setBlock(pos, next, Block.UPDATE_ALL) && level.getBlockEntity(pos) instanceof TieredStorageEntity fresh) {
            fresh.applyComponents(DataComponentMap.EMPTY, kept);
            fresh.setFinish(StorageFinish.forTier(target, finish));
            fresh.setChanged();
            return Result.UPGRADED;
        }
        // Something refused the new block: put the original back with everything it held.
        if (level.getBlockState(pos) != state) level.setBlock(pos, state, Block.UPDATE_ALL);
        BlockEntity restored = level.getBlockEntity(pos);
        if (restored != null) {
            restored.applyComponents(DataComponentMap.EMPTY, kept);
            restored.setChanged();
        }
        return Result.FAILED;
    }

    private static DataComponentPatch patch(DataComponentMap components) {
        var patch = DataComponentPatch.builder();
        for (TypedDataComponent<?> component : components) patch.set(component);
        return patch.build();
    }

    /** True while anyone has a screen open on this container, so nothing can move mid-upgrade. */
    static boolean inUse(Level level, BlockEntity container) {
        // The containers' own viewer counts, then any player screen holding its slots.
        if (container instanceof TieredStorageEntity storage && storage.viewers() > 0) return true;
        if (container instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
                && net.minecraft.world.level.block.entity.ChestBlockEntity.getOpenCount(level, container.getBlockPos()) > 0) return true;
        BlockState state = container.getBlockState();
        if (state.hasProperty(BlockStateProperties.OPEN) && state.getValue(BlockStateProperties.OPEN)) return true;
        for (Player player : level.players()) {
            var menu = player.containerMenu;
            if (menu instanceof TieredStorageMenu storage && storage.storage() == container) return true;
            for (Slot slot : menu.slots)
                if (slot.container == container || slot.container instanceof CompoundContainer both
                        && container instanceof Container c && both.contains(c)) return true;
        }
        return false;
    }

    static net.minecraft.network.chat.MutableComponent message(Result result, StorageTier kit) {
        String key = "message.coppermine.storage_upgrade." + result.name().toLowerCase(java.util.Locale.ROOT);
        return Component.translatable(key, tierName(kit.previous()));
    }

    static Component tierName(StorageTier tier) {
        return Component.translatable("storage_tier.coppermine." + tier.id());
    }

    /** One kit per step. It works on either family: a chest stays a chest and a barrel stays a barrel. */
    public static final class Kit extends Item {
        private final StorageTier tier;

        public Kit(Properties properties, StorageTier tier) {
            super(properties);
            this.tier = tier;
        }

        public StorageTier tier() { return tier; }

        @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
            Level level = context.getLevel();
            BlockPos pos = context.getClickedPos();
            if (tierOf(level.getBlockState(pos)) == null) return InteractionResult.PASS;
            if (level.isClientSide) return InteractionResult.SUCCESS;
            Player player = context.getPlayer();
            Result result = upgrade(level, pos, tier, stack.get(TieredStorageContent.FINISH.get()));
            if (result == Result.UPGRADED) {
                if (player == null || !player.getAbilities().instabuild) stack.shrink(1);
                level.playSound(null, pos, SoundEvents.SMITHING_TABLE_USE, SoundSource.BLOCKS, 0.8f, 1f);
                return InteractionResult.SUCCESS;
            }
            if (player != null) player.displayClientMessage(message(result, tier).withStyle(ChatFormatting.GOLD), true);
            return InteractionResult.FAIL;
        }

        @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.coppermine.storage_upgrade.use", tierName(tier.previous()), tierName(tier), tier.slots())
                    .withStyle(ChatFormatting.GRAY));
            lines.add(Component.translatable("item.coppermine.storage_upgrade.keeps").withStyle(ChatFormatting.DARK_GRAY));
            TieredStorageContent.finishLine(stack, lines);
        }
    }
}
