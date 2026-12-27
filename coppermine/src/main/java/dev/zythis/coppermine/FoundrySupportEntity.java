package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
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
                if (!seat(server, at) || FoundryStructure.occupied(server, at)
                        || RefineryHallFrame.paired(server, at, null)) return false;
            } else if (i == 2) {
                if (!(server.getBlockEntity(at) instanceof AdvancedRefineryEntity refinery) || refinery.isRemoved()
                        || refinery.getBlockState().getValue(DryRefinerBlock.FACING).getCounterClockWise() != across
                        || !refinery.table().canOpen(player)) return false;
            } else if (!server.isEmptyBlock(at) && !server.getBlockState(at).is(SolarThermalContent.CONDUIT.get())) return false;
        }
        var center = worldPosition.relative(across, 2);
        return IndustrialClearance.overlap(server, center,
                IndustrialClearance.hall(center, across.getClockWise())) == null;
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

    // The fitted support displays the motion. Only the real refinery holds paid work.
    private RefineryHall.Status status = RefineryHall.Status.LOOSE;
    private int progress;
    private float previous;
    private long received;
    public RefineryHall.Status hallStatus() { return status; }
    public float travel(float partialTick) {
        if (level == null || status != RefineryHall.Status.DRAWING && status != RefineryHall.Status.RETURN)
            return progress / 100f;
        float elapsed = level.getGameTime() - received + partialTick;
        return net.minecraft.util.Mth.clampedLerp(previous, progress / 100f, elapsed / 4);
    }
    public Direction across() { return getBlockState().getValue(FoundrySupportBlock.FACING); }
    public boolean fitted() { return getBlockState().getValue(FoundrySupportBlock.FITTED); }

    void refreshHall() {
        if (level instanceof ServerLevel && hasBedplate())
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider regs) {
        var tag = new CompoundTag();
        if (!hasBedplate() || !fitted() || !(level instanceof ServerLevel server)) return tag;
        var center = worldPosition.relative(across(), 2);
        if (Postmark.loaded(server, center) && server.getBlockEntity(center) instanceof AdvancedRefineryEntity plant
                && !plant.isRemoved() && plant.hall.formed() && plant.hall.frame(server).left().equals(worldPosition)) {
            var hall = plant.hall;
            tag.putString("Hall", hall.status().name());
            tag.putInt("Travel", hall.job.progress());
        }
        return tag;
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider regs) {
        boolean moving = status == RefineryHall.Status.DRAWING || status == RefineryHall.Status.RETURN;
        previous = travel(1);
        received = level == null ? 0 : level.getGameTime();
        status = tag.contains("Hall") ? RefineryHall.Status.valueOf(tag.getString("Hall")) : RefineryHall.Status.LOOSE;
        progress = tag.getInt("Travel");
        if (!moving || previous > progress / 100f) previous = progress / 100f;
    }

    @Override public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet,
                                       HolderLookup.Provider regs) {
        handleUpdateTag(packet.getTag(), regs);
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
