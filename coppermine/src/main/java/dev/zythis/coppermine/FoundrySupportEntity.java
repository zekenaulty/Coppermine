package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** An installed one-piece bed rests on the refinery's left end. The other end never owns a copy. */
public final class FoundrySupportEntity extends BlockEntity {
    private ItemStack plate = ItemStack.EMPTY;

    FoundrySupportEntity(BlockPos pos, BlockState state) {
        super(FoundryContent.END.get(), pos, state);
    }

    boolean hasBedplate() { return !plate.isEmpty(); }

    private static boolean seat(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FoundrySupportEntity end && !end.isRemoved()
                && !end.hasBedplate() && !end.getBlockState().getValue(FoundrySupportBlock.FITTED);
    }

    /** Check from the left support, across the existing refinery, to a separate right support. */
    private boolean fits(ServerPlayer player, InteractionHand hand, Direction across) {
        var server = player.serverLevel();
        for (int i = 0; i <= 4; i++) {
            var at = worldPosition.relative(across, i);
            if (!Postmark.loaded(server, at) || !IntegrationContent.mayModify(player, at, hand)
                    || !Copperline.canUse(player, at, hand)) return false;
            if (i == 0 || i == 4) {
                if (!seat(server, at) || FoundryStructure.occupied(server, at)) return false;
            } else if (i == 2) {
                if (!(server.getBlockEntity(at) instanceof AdvancedRefineryEntity refinery) || refinery.isRemoved()
                        || refinery.getBlockState().getValue(DryRefinerBlock.FACING).getCounterClockWise() != across
                        || !refinery.table().canOpen(player)) return false;
            } else if (!server.isEmptyBlock(at)) return false;
        }
        return true;
    }

    boolean install(ServerPlayer player, InteractionHand hand) {
        var held = player.getItemInHand(hand);
        if (hasBedplate() || !held.is(FoundryContent.BEDPLATE.get()) || held.getCount() != 1
                || level != player.serverLevel() || !player.canInteractWithBlock(worldPosition, 0)
                || isRemoved() || level.getBlockEntity(worldPosition) != this) return false;
        for (var across : Direction.Plane.HORIZONTAL) {
            if (!fits(player, hand, across)) continue;
            plate = held.copy();
            held.consume(1, player);
            setChanged();
            level.setBlock(worldPosition, getBlockState().setValue(FoundrySupportBlock.FITTED, true)
                    .setValue(FoundrySupportBlock.FACING, across), Block.UPDATE_ALL);
            return true;
        }
        return false;
    }

    ItemStack detach() {
        var stack = plate;
        plate = ItemStack.EMPTY;
        setChanged();
        return stack;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.saveAdditional(tag, regs);
        if (hasBedplate()) tag.put("Bedplate", plate.save(regs));
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.loadAdditional(tag, regs);
        plate = ItemStack.parseOptional(regs, tag.getCompound("Bedplate"));
    }
}
