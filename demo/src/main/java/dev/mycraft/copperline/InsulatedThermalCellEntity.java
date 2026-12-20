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
import net.minecraft.util.Mth;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Stores up to 1,800 kJ of concentrated solar thermal energy with packed-cargo item persistence. */
public final class InsulatedThermalCellEntity extends BlockEntity implements IHaveGoggleInformation, ThermalStore {
    private long storedJoules;
    private int lastNetWatts;
    private int lastComparator = -1;
    private int lastSyncedPct = -1;

    public InsulatedThermalCellEntity(BlockPos pos, BlockState state) {
        super(SolarThermalContent.CELL_ENTITY.get(), pos, state);
    }

    public static void tickServer(Level level, BlockPos pos, BlockState state, InsulatedThermalCellEntity be) {
        if (level instanceof ServerLevel server) {
            be.refreshVisuals();
            SolarThermalNetwork.tickEndpoint(server, pos);
        }
    }

    public int multiplier() {
        return getBlockState().getBlock() instanceof InsulatedThermalCellBlock b ? b.multiplier : 1;
    }
    public long capacity() { return SolarThermalNetwork.CELL_CAPACITY_JOULES * multiplier(); }
    public long maxChargeWatts() { return (long) SolarThermalNetwork.CELL_MAX_CHARGE_WATTS * multiplier(); }
    public long maxDischargeWatts() { return (long) SolarThermalNetwork.CELL_MAX_DISCHARGE_WATTS * multiplier(); }
    public long standbyLossJoules() { return SolarThermalNetwork.CELL_STANDBY_LOSS_JOULES * multiplier(); }

    public long storedJoules() {
        return storedJoules;
    }

    public void setStoredJoules(long joules) {
        long clamped = Mth.clamp(joules, 0L, capacity());
        if (clamped != storedJoules) {
            storedJoules = clamped;
            onChargeChanged();
        }
    }

    public boolean isHoldingReserve() {
        return level != null && SolarThermalNetwork.redstoneHold(level, worldPosition);
    }

    public long insertJoules(long amount) {
        if (amount <= 0) return 0L;
        long space = capacity() - storedJoules;
        long added = Math.min(space, amount);
        if (added > 0) {
            storedJoules += added;
            onChargeChanged();
        }
        return added;
    }

    public long extractJoules(long amount) {
        if (amount <= 0 || storedJoules <= 0) return 0L;
        long taken = Math.min(storedJoules, amount);
        storedJoules -= taken;
        onChargeChanged();
        return taken;
    }

    public int chargeTier() {
        if (storedJoules <= 0) return 0;
        double ratio = (double) storedJoules / capacity();
        return ratio >= 0.80 ? 3 : ratio >= 0.40 ? 2 : 1;
    }

    public int analogSignal() {
        if (storedJoules <= 0) return 0;
        return 1 + (int) ((14L * storedJoules) / capacity());
    }

    @Override public void applyNetworkSummary(SolarThermalNetwork.Summary summary) {
        if (lastNetWatts != summary.netCellWatts()) {
            lastNetWatts = summary.netCellWatts();
            syncClientIfNeeded(true);
        }
    }

    private void onChargeChanged() {
        setChanged();
        refreshVisuals();
    }

    private void refreshVisuals() {
        if (level == null || level.isClientSide) return;
        BlockState s = getBlockState();
        int tier = chargeTier();
        if (s.hasProperty(InsulatedThermalCellBlock.CHARGE) && s.getValue(InsulatedThermalCellBlock.CHARGE) != tier) {
            level.setBlock(worldPosition, s.setValue(InsulatedThermalCellBlock.CHARGE, tier), Block.UPDATE_ALL);
        }
        int sig = analogSignal();
        if (sig != lastComparator) {
            lastComparator = sig;
            level.updateNeighbourForOutputSignal(worldPosition, s.getBlock());
        }
        syncClientIfNeeded(false);
    }

    private void syncClientIfNeeded(boolean force) {
        if (level == null || level.isClientSide) return;
        int pct = (int) Math.round(100.0 * storedJoules / capacity());
        if (force || pct != lastSyncedPct) {
            lastSyncedPct = pct;
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    public Component status() {
        long kj = storedJoules / 1000L;
        long capKj = capacity() / 1000L;
        int pct = (int) Math.round(100.0 * storedJoules / capacity());
        String state = isHoldingReserve() ? "holding reserve (redstone)"
                : lastNetWatts > 0 ? String.format(java.util.Locale.ROOT, "charging +%.1f kW", lastNetWatts / 1000.0)
                : lastNetWatts < 0 ? String.format(java.util.Locale.ROOT, "discharging %.1f kW", lastNetWatts / 1000.0)
                : storedJoules > 0 ? "standby" : "cold";
        return Component.literal("Insulated Thermal Cell • " + kj + "/" + capKj + " kJ (" + pct + "%) • " + state);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    Insulated Thermal Cell").withStyle(ChatFormatting.GOLD));
        long kj = storedJoules / 1000L;
        long capKj = capacity() / 1000L;
        int pct = (int) Math.round(100.0 * storedJoules / capacity());
        tooltip.add(Component.literal("    Stored Heat: " + kj + " / " + capKj + " kJ (" + pct + "%)")
                .withStyle(storedJoules > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        if (isHoldingReserve()) {
            tooltip.add(Component.literal("    Mode: Holding reserve (redstone)").withStyle(ChatFormatting.RED));
        } else if (lastNetWatts != 0) {
            tooltip.add(Component.literal(String.format(java.util.Locale.ROOT,
                    "    Bus Flow: %+.1f kW", lastNetWatts / 1000.0))
                    .withStyle(lastNetWatts > 0 ? ChatFormatting.GREEN : ChatFormatting.GOLD));
        }
        return true;
    }

    private CompoundTag cargoPayload() {
        var tag = new CompoundTag();
        if (storedJoules > 0) tag.putLong("StoredJoules", storedJoules);
        return tag;
    }

    private void restoreCargo(CompoundTag tag) {
        storedJoules = Mth.clamp(tag.getLong("StoredJoules"), 0L, capacity());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (storedJoules > 0) tag.putLong("StoredJoules", storedJoules);
        if (lastNetWatts != 0) tag.putInt("NetWatts", lastNetWatts);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restoreCargo(tag);
        lastNetWatts = tag.getInt("NetWatts");
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        var data = cargoPayload();
        if (!data.isEmpty()) builder.set(FanModuleContent.CARGO.get(), CustomData.of(data));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(FanModuleContent.CARGO.get());
        if (data != null) {
            restoreCargo(data.copyTag());
            setChanged();
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
