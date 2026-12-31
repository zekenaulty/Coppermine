package dev.zythis.coppermine;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;

/** Same-type substitutes for authored workshop storage only. No substitution for stations or survey palettes. */
final class WorkshopStorage {
    private WorkshopStorage() {}

    static List<Block> options(BlockState sample) {
        if (sample.is(Blocks.BARREL)) return StorageTier.UPGRADES.stream().<Block>map(TieredStorageContent::barrel).toList();
        if (sample.is(Blocks.CHEST) && sample.getValue(ChestBlock.TYPE) == ChestType.SINGLE)
            return StorageTier.UPGRADES.stream().<Block>map(TieredStorageContent::chest).toList();
        return List.of();
    }

    static boolean fits(Level level, BlockPos pos, BlockState expected, Set<String> properties) {
        var actual = level.getBlockState(pos);
        if (expected.is(Blocks.CHEST)) {
            if (expected.getValue(ChestBlock.TYPE) != ChestType.SINGLE || TieredChestBlock.blocked(level, pos)) return false;
            if (actual.is(Blocks.CHEST)) {
                if (actual.getValue(ChestBlock.TYPE) != ChestType.SINGLE) return false;
            } else if (!(actual.getBlock() instanceof TieredChestBlock)) return false;
        } else if (!expected.is(Blocks.BARREL) || !barrel(actual)) return false;
        for (String key : properties) {
            var field = expected.getBlock().getStateDefinition().getProperty(key);
            // Upgraded chests are always single.
            if (field == ChestBlock.TYPE && actual.getBlock() instanceof TieredChestBlock) continue;
            if (!actual.hasProperty(field) || !actual.getValue(field).equals(expected.getValue(field))) return false;
        }
        return true;
    }

    static boolean barrel(BlockState state) {
        return state.is(Blocks.BARREL) || state.getBlock() instanceof TieredBarrelBlock;
    }

    static boolean barrel(BlockEntity entity) {
        return entity instanceof BarrelBlockEntity || entity instanceof TieredStorageEntity && barrel(entity.getBlockState());
    }

    /** Fast tower paths use only native containers. Never unpack loot or enter a swap or recovery. */
    static RandomizableContainerBlockEntity bin(Level level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || StorageUpgrade.changing(level, pos)) return null;
        var entity = level.getBlockEntity(pos);
        if (!(entity instanceof RandomizableContainerBlockEntity bin) || !barrel(entity) || bin.getLootTable() != null)
            return null;
        if (bin instanceof TieredStorageEntity tier && (!tier.available() || tier.protectedStock() && tier.stock() == null))
            return null;
        return bin;
    }
}
