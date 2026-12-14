package dev.mycraft.copperline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Holds FE, saved in the dropped item as {@code StoredEnergy} like a thermal cell's stored heat. */
public final class PowerBatteryEntity extends BlockEntity implements IHaveGoggleInformation {
    private int energy;
    private int lastComparator = -1;
    private int lastSyncedPct = -1;

    public PowerBatteryEntity(BlockPos pos, BlockState state) {
        super(PowerContent.BATTERY_ENTITY.get(), pos, state);
    }

    private PowerBatteryBlock block() { return (PowerBatteryBlock) getBlockState().getBlock(); }
    public int capacity() { return block().capacity(); }
    public int rate() { return block().rate(); }
    public int energy() { return energy; }
    public void setEnergy(int value) { energy = Math.clamp(value, 0, capacity()); changed(); }
    public boolean isHoldingReserve() { return level != null && level.hasNeighborSignal(worldPosition); }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PowerBatteryEntity be) {
        if (!(level instanceof ServerLevel server)) return;
        if ((level.getGameTime() + pos.asLong()) % FeNetwork.STEP == 0 && be.energy > 0 && !be.isHoldingReserve()) {
            int sent = FeNetwork.push(server, pos, Math.min(be.energy, be.rate() * FeNetwork.STEP), true);
            if (sent > 0) { be.energy -= sent; be.changed(); }
        }
        be.refreshVisuals();
    }

    /** Takes and gives at most its rate per tick, counted over one network step. */
    public final class Port implements IEnergyStorage, FeNetwork.Storage {
        @Override public int receiveEnergy(int max, boolean simulate) {
            int n = Math.min(Math.min(max, rate() * FeNetwork.STEP), capacity() - energy);
            if (n <= 0) return 0;
            if (!simulate) { energy += n; changed(); }
            return n;
        }
        @Override public int extractEnergy(int max, boolean simulate) {
            if (isHoldingReserve()) return 0;
            int n = Math.min(Math.min(max, rate() * FeNetwork.STEP), energy);
            if (n <= 0) return 0;
            if (!simulate) { energy -= n; changed(); }
            return n;
        }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return capacity(); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return true; }
    }
    public final Port port = new Port();

    private void changed() { setChanged(); }

    public int chargeTier() {
        if (energy <= 0) return 0;
        double ratio = (double) energy / capacity();
        return ratio >= 0.80 ? 3 : ratio >= 0.40 ? 2 : 1;
    }
    public int analogSignal() { return energy <= 0 ? 0 : 1 + (int) ((14L * energy) / capacity()); }

    private void refreshVisuals() {
        if (level == null || level.isClientSide) return;
        var s = getBlockState();
        int tier = chargeTier();
        if (s.getValue(PowerBatteryBlock.CHARGE) != tier) level.setBlock(worldPosition, s.setValue(PowerBatteryBlock.CHARGE, tier), Block.UPDATE_ALL);
        int sig = analogSignal();
        if (sig != lastComparator) { lastComparator = sig; level.updateNeighbourForOutputSignal(worldPosition, s.getBlock()); }
        int pct = (int) Math.round(100.0 * energy / capacity());
        if (pct != lastSyncedPct && level.getGameTime() % 10 == 0) {
            lastSyncedPct = pct;
            level.sendBlockUpdated(worldPosition, s, s, Block.UPDATE_CLIENTS);
        }
    }

    public Component status() {
        int pct = (int) Math.round(100.0 * energy / capacity());
        return Component.literal(getBlockState().getBlock().getName().getString() + " • " + FeNetwork.fe(energy) + " / " + FeNetwork.fe(capacity())
                + " FE (" + pct + "%) • " + (isHoldingReserve() ? "holding reserve (redstone)" : "up to " + FeNetwork.fe(rate()) + " FE/t"));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    " + getBlockState().getBlock().getName().getString()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    Stored: " + FeNetwork.fe(energy) + " / " + FeNetwork.fe(capacity()) + " FE")
                .withStyle(energy > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        if (isHoldingReserve()) tooltip.add(Component.literal("    Mode: Holding reserve (redstone)").withStyle(ChatFormatting.RED));
        return true;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.saveAdditional(tag, regs);
        if (energy > 0) tag.putInt("StoredEnergy", energy);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.loadAdditional(tag, regs);
        energy = Math.max(0, tag.getInt("StoredEnergy"));
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (energy > 0) {
            var tag = new CompoundTag();
            tag.putInt("StoredEnergy", energy);
            builder.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
        }
    }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(FanModuleContent.CARGO.get());
        if (data != null) {
            energy = Math.clamp(data.copyTag().getInt("StoredEnergy"), 0, capacity());
            setChanged();
        }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider regs) { return saveWithoutMetadata(regs); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
