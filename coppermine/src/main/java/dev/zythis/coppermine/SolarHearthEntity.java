package dev.zythis.coppermine;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.List;
import java.util.UUID;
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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * A Solar Hearth's glowstone-lit panels, store and emitter. On the heat network it is a steady source, a store and a
 * receiver at once. Mining it keeps its stored heat in the item, as a thermal cell does.
 */
public final class SolarHearthEntity extends BlockEntity implements ThermalStore, ThermalReceiver, KilnHeatProvider, IHaveGoggleInformation {
    private UUID owner;
    private long storedJoules;
    private HeatLevel cap = HeatLevel.SEETHING;
    private int lastSolarWatts, lastClearPanels, lastTotalPanels, lastNetWatts;
    private int lastComparator = -1, lastSyncedPct = -1;

    public SolarHearthEntity(BlockPos pos, BlockState state) {
        super(SolarThermalContent.HEARTH_ENTITY.get(), pos, state);
    }

    public static void tickServer(Level level, BlockPos pos, BlockState state, SolarHearthEntity be) {
        if (level instanceof ServerLevel server) {
            be.refreshComparator();
            SolarThermalNetwork.tickEndpoint(server, pos);
        }
    }

    void setOwner(UUID owner) { this.owner = owner; setChanged(); }

    private SolarHearthBlock block() { return getBlockState().getBlock() instanceof SolarHearthBlock b ? b : null; }
    public int watts() { var b = block(); return b == null ? 0 : b.kilowatts * 1000; }
    public int cells() { var b = block(); return b == null ? 1 : b.cells; }

    // ---------------- store ----------------
    @Override public long storedJoules() { return storedJoules; }
    @Override public long capacity() { return SolarThermalNetwork.CELL_CAPACITY_JOULES * cells(); }
    @Override public long maxChargeWatts() { return (long) SolarThermalNetwork.CELL_MAX_CHARGE_WATTS * cells(); }
    @Override public long maxDischargeWatts() { return (long) SolarThermalNetwork.CELL_MAX_DISCHARGE_WATTS * cells(); }
    @Override public long standbyLossJoules() { return SolarThermalNetwork.CELL_STANDBY_LOSS_JOULES * cells(); }
    @Override public boolean isHoldingReserve() { return isPaused(); }
    public void setStoredJoules(long joules) { storedJoules = Mth.clamp(joules, 0L, capacity()); onChargeChanged(); }
    @Override public long insertJoules(long amount) {
        long added = Math.min(Math.max(0, amount), capacity() - storedJoules);
        if (added > 0) { storedJoules += added; onChargeChanged(); }
        return added;
    }
    @Override public long extractJoules(long amount) {
        long taken = Math.min(Math.max(0, amount), storedJoules);
        if (taken > 0) { storedJoules -= taken; onChargeChanged(); }
        return taken;
    }
    @Override public void applyNetworkSummary(SolarThermalNetwork.Summary summary) {
        if (lastNetWatts != summary.netCellWatts()) { lastNetWatts = summary.netCellWatts(); sync(true); }
    }
    public int analogSignal() { return storedJoules <= 0 ? 0 : 1 + (int) ((14L * storedJoules) / capacity()); }
    private void onChargeChanged() { setChanged(); refreshComparator(); sync(false); }
    private void refreshComparator() {
        if (level == null || level.isClientSide) return;
        int sig = analogSignal();
        if (sig != lastComparator) { lastComparator = sig; level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock()); }
    }
    private void sync(boolean force) {
        if (level == null || level.isClientSide) return;
        int pct = percent();
        if (force || pct != lastSyncedPct) { lastSyncedPct = pct; level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS); }
    }
    public int percent() { return (int) Math.round(100.0 * storedJoules / capacity()); }

    // ---------------- emitter ----------------
    @Override public boolean isPaused() { return level != null && SolarThermalNetwork.redstoneHold(level, worldPosition); }
    @Override public HeatLevel heatCap() { return cap; }
    public void setCap(HeatLevel c) { cap = c; setChanged(); sync(true); }
    void cycleCap() {
        setCap(ThermalReceiver.nextCap(cap));
    }
    Component capLine() { return Component.literal("Solar Hearth · gives at most " + SolarThermalNetwork.heatLabel(cap)); }
    public HeatLevel heatLevel() {
        BlockState s = getBlockState();
        return s.hasProperty(SolarHearthBlock.HEAT_LEVEL) ? s.getValue(SolarHearthBlock.HEAT_LEVEL) : HeatLevel.NONE;
    }
    @Override public boolean suppliesHeat() { return !isRemoved() && !isPaused() && heatLevel().isAtLeast(HeatLevel.KINDLED); }
    @Override public void showHeat(boolean used) {}

    @Override
    public void applyNetworkResult(HeatLevel next, SolarThermalNetwork.Summary summary) {
        if (level == null || level.isClientSide) return;
        BlockState cur = getBlockState();
        boolean changed = false;
        if (cur.hasProperty(SolarHearthBlock.HEAT_LEVEL) && cur.getValue(SolarHearthBlock.HEAT_LEVEL) != next) {
            level.setBlock(worldPosition, cur.setValue(SolarHearthBlock.HEAT_LEVEL, next), Block.UPDATE_ALL);
            if (level.getBlockEntity(worldPosition.above()) instanceof BasinBlockEntity basin) basin.notifyChangeOfContents();
            changed = true;
        }
        if (changed || lastSolarWatts != summary.solarWatts() || lastClearPanels != summary.clearPanels() || lastTotalPanels != summary.totalPanels()) {
            lastSolarWatts = summary.solarWatts();
            lastClearPanels = summary.clearPanels();
            lastTotalPanels = summary.totalPanels();
            setChanged();
            sync(true);
        }
        if (next.isAtLeast(HeatLevel.KINDLED) && level instanceof ServerLevel sl) {
            // Only an actual paid network step can advance a pour. The displayed heat may be stale.
            if (sl.getBlockEntity(worldPosition.above()) instanceof FoundryEntity foundry)
                foundry.paidHeat(this);
            if (owner != null) {
                var ownerPlayer = sl.getServer().getPlayerList().getPlayer(owner);
                if (SolarThermalContent.passiveWitness(ownerPlayer, owner, sl, worldPosition)) witnessIfKindled(ownerPlayer);
            }
            for (ServerPlayer nearby : sl.getEntitiesOfClass(ServerPlayer.class, new AABB(worldPosition).inflate(24.0)))
                if (SolarThermalContent.passiveWitness(nearby, owner, sl, worldPosition)) witnessIfKindled(nearby);
        }
    }

    /** A hearth holds a Solar Heat Receiver: reaching Kindled teaches the same solar lesson. */
    public void witnessIfKindled(ServerPlayer player) {
        if (player == null || player.getAbilities().instabuild || player.isSpectator()) return;
        if (HubContent.exhibit(level, worldPosition)) return; // Hub hearths demonstrate; they sign nothing (#387)
        if (heatLevel().isAtLeast(HeatLevel.KINDLED) && !Copperline.has(player, SolarThermalContent.SOLAR_KINDLED)) {
            Copperline.record(player, SolarThermalContent.SOLAR_KINDLED);
            Copperline.say(player, "Skyfire focused · Your Solar Hearth reached Kindled heat for Brass and Diamond work.");
            Copperline.ring(player.serverLevel(), worldPosition, 1.25f);
        }
    }

    public Component status() {
        String heat = isPaused() ? "Paused by redstone, holding its heat" : SolarThermalNetwork.heatLabel(heatLevel());
        String flow = lastNetWatts > 0 ? String.format(java.util.Locale.ROOT, " +%.1f kW", lastNetWatts / 1000.0)
                : lastNetWatts < 0 ? String.format(java.util.Locale.ROOT, " %.1f kW", lastNetWatts / 1000.0) : "";
        return Component.literal("Solar Hearth • " + heat + " • glowstone core " + watts() / 1000 + " kW"
                + (lastSolarWatts > watts() ? String.format(java.util.Locale.ROOT, " (network %.1f kW)", lastSolarWatts / 1000.0) : "")
                + " • store " + percent() + "%" + flow
                + (cap != HeatLevel.SEETHING ? " • capped at " + SolarThermalNetwork.heatLabel(cap) : ""));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    Solar Hearth").withStyle(ChatFormatting.GOLD));
        HeatLevel h = heatLevel();
        tooltip.add(Component.literal("    Output: " + (isPaused() ? "Paused by redstone" : SolarThermalNetwork.heatLabel(h)))
                .withStyle(h == HeatLevel.SEETHING ? ChatFormatting.AQUA : h.isAtLeast(HeatLevel.KINDLED) ? ChatFormatting.GOLD
                        : h == HeatLevel.SMOULDERING ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        if (cap != HeatLevel.SEETHING) tooltip.add(Component.literal("    Capped at " + SolarThermalNetwork.heatLabel(cap)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    Glowstone core: " + watts() / 1000 + " kW, day and night").withStyle(ChatFormatting.GRAY));
        if (lastSolarWatts > watts())
            tooltip.add(Component.literal(String.format(java.util.Locale.ROOT, "    Network: %.1f kW", lastSolarWatts / 1000.0)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    Stored Heat: " + storedJoules / 1000L + " / " + capacity() / 1000L + " kJ (" + percent() + "%)")
                .withStyle(storedJoules > 0 ? ChatFormatting.YELLOW : ChatFormatting.GRAY));
        return true;
    }

    // ---------------- saving ----------------
    private CompoundTag cargoPayload() {
        var tag = new CompoundTag();
        if (storedJoules > 0) tag.putLong("StoredJoules", storedJoules);
        if (cap != HeatLevel.SEETHING) tag.putString("Cap", cap.getSerializedName());
        return tag;
    }
    private void restoreCargo(CompoundTag tag) {
        storedJoules = Mth.clamp(tag.getLong("StoredJoules"), 0L, capacity());
        cap = ThermalReceiver.readCap(tag.getString("Cap"));
    }
    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.merge(cargoPayload());
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putInt("SolarWatts", lastSolarWatts);
        tag.putInt("ClearPanels", lastClearPanels);
        tag.putInt("TotalPanels", lastTotalPanels);
        if (lastNetWatts != 0) tag.putInt("NetWatts", lastNetWatts);
    }
    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restoreCargo(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        lastSolarWatts = tag.getInt("SolarWatts");
        lastClearPanels = tag.getInt("ClearPanels");
        lastTotalPanels = tag.getInt("TotalPanels");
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
        if (data != null) { restoreCargo(data.copyTag()); setChanged(); }
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
