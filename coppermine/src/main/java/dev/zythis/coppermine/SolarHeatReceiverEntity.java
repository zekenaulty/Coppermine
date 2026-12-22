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
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Focal heat exchanger driving Create Basins, Create Steam Boilers, and Copperline Integrated Kilns. */
public final class SolarHeatReceiverEntity extends BlockEntity implements KilnHeatProvider, IHaveGoggleInformation, ThermalReceiver {
    private UUID owner;
    private int lastSolarWatts;
    private int lastClearPanels;
    private int lastTotalPanels;
    private int lastCellPct = -1;
    private HeatLevel cap = HeatLevel.SEETHING;

    public SolarHeatReceiverEntity(BlockPos pos, BlockState state) {
        super(SolarThermalContent.RECEIVER_ENTITY.get(), pos, state);
    }

    public static void tickServer(Level level, BlockPos pos, BlockState state, SolarHeatReceiverEntity be) {
        if (level instanceof ServerLevel server) {
            SolarThermalNetwork.tickEndpoint(server, pos);
        }
    }

    public void setOwner(UUID owner) {
        this.owner = owner;
        setChanged();
    }

    public boolean isPaused() {
        return level != null && SolarThermalNetwork.redstoneHold(level, worldPosition);
    }

    @Override public HeatLevel heatCap() { return cap; }

    public void setCap(HeatLevel value) {
        cap = ThermalReceiver.readCap(value == null ? "" : value.getSerializedName());
        setChanged();
        if (level != null && !level.isClientSide) {
            SolarThermalNetwork.markDirty(level, worldPosition);
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    void cycleCap() { setCap(ThermalReceiver.nextCap(cap)); }

    Component capLine() {
        return Component.literal("Solar Heat Receiver · gives at most " + SolarThermalNetwork.heatLabel(cap));
    }

    public HeatLevel heatLevel() {
        BlockState s = getBlockState();
        return s.hasProperty(SolarHeatReceiverBlock.HEAT_LEVEL) ? s.getValue(SolarHeatReceiverBlock.HEAT_LEVEL) : HeatLevel.NONE;
    }

    @Override
    public boolean suppliesHeat() {
        return !isRemoved() && !isPaused() && heatLevel().isAtLeast(HeatLevel.KINDLED);
    }

    @Override
    public void showHeat(boolean used) {
        // Solar focal glow is driven directly by HEAT_LEVEL.
    }

    @Override public void applyNetworkResult(HeatLevel nextLevel, SolarThermalNetwork.Summary summary) {
        if (level == null || level.isClientSide) return;
        BlockState cur = getBlockState();
        boolean changedState = false;
        if (cur.hasProperty(SolarHeatReceiverBlock.HEAT_LEVEL) && cur.getValue(SolarHeatReceiverBlock.HEAT_LEVEL) != nextLevel) {
            level.setBlock(worldPosition, cur.setValue(SolarHeatReceiverBlock.HEAT_LEVEL, nextLevel), Block.UPDATE_ALL);
            if (level.getBlockEntity(worldPosition.above()) instanceof BasinBlockEntity basin) {
                basin.notifyChangeOfContents();
            }
            changedState = true;
        }

        int pct = summary.capacityJoules() > 0
                ? (int) Math.round(100.0 * summary.storedJoules() / summary.capacityJoules())
                : -1;
        if (changedState || lastSolarWatts != summary.solarWatts()
                || lastClearPanels != summary.clearPanels()
                || lastTotalPanels != summary.totalPanels()
                || lastCellPct != pct) {
            lastSolarWatts = summary.solarWatts();
            lastClearPanels = summary.clearPanels();
            lastTotalPanels = summary.totalPanels();
            lastCellPct = pct;
            setChanged();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }

        if (nextLevel.isAtLeast(HeatLevel.KINDLED) && level instanceof ServerLevel sl) {
            if (owner != null) {
                ServerPlayer ownerPlayer = sl.getServer().getPlayerList().getPlayer(owner);
                if (SolarThermalContent.passiveWitness(ownerPlayer, owner, sl, worldPosition)) witnessIfKindled(ownerPlayer);
            }
            for (ServerPlayer nearby : sl.getEntitiesOfClass(ServerPlayer.class, new AABB(worldPosition).inflate(24.0))) {
                if (SolarThermalContent.passiveWitness(nearby, owner, sl, worldPosition)) witnessIfKindled(nearby);
            }
        }
    }

    public void witnessIfKindled(ServerPlayer player) {
        if (player == null || player.getAbilities().instabuild || player.isSpectator()) return;
        if (HubContent.exhibit(level, worldPosition)) return; // the Hub's receiver demonstrates; it signs nothing (#387)
        if (heatLevel().isAtLeast(HeatLevel.KINDLED) && !Copperline.has(player, SolarThermalContent.SOLAR_KINDLED)) {
            Copperline.record(player, SolarThermalContent.SOLAR_KINDLED);
            Copperline.say(player, "Skyfire focused · Your Solar Heat Receiver reached Kindled heat for Brass and Diamond work.");
            Copperline.ring(player.serverLevel(), worldPosition, 1.25f);
        }
    }

    public Component status() {
        HeatLevel h = heatLevel();
        String stateLabel = isPaused() ? "Paused by redstone" : SolarThermalNetwork.heatLabel(h);
        String kw = String.format(java.util.Locale.ROOT, "%.1f kW", lastSolarWatts / 1000.0);
        String cellText = lastCellPct >= 0 ? " • Cell reserve " + lastCellPct + "%" : "";
        return Component.literal("Solar Heat Receiver • " + stateLabel + " • "
                + lastClearPanels + "/" + lastTotalPanels + " sun panels • network " + kw + cellText
                + " • limit " + SolarThermalNetwork.heatLabel(cap));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    Solar Heat Receiver").withStyle(ChatFormatting.GOLD));
        HeatLevel h = heatLevel();
        ChatFormatting heatColor = h == HeatLevel.SEETHING ? ChatFormatting.AQUA
                : h.isAtLeast(HeatLevel.KINDLED) ? ChatFormatting.GOLD
                : h == HeatLevel.SMOULDERING ? ChatFormatting.YELLOW
                : ChatFormatting.GRAY;
        tooltip.add(Component.literal("    Output: " + (isPaused() ? "Paused by redstone" : SolarThermalNetwork.heatLabel(h))).withStyle(heatColor));
        tooltip.add(Component.literal("    Heat limit: " + SolarThermalNetwork.heatLabel(cap)).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    Wrench to change the heat limit").withStyle(ChatFormatting.DARK_GRAY));
        tooltip.add(Component.literal(String.format(java.util.Locale.ROOT,
                "    Network %.1f kW • %d/%d sun panels", lastSolarWatts / 1000.0, lastClearPanels, lastTotalPanels))
                .withStyle(ChatFormatting.GRAY));
        if (lastCellPct >= 0) {
            tooltip.add(Component.literal("    Thermal Reserve: " + lastCellPct + "%").withStyle(ChatFormatting.YELLOW));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.putInt("SolarWatts", lastSolarWatts);
        tag.putInt("ClearPanels", lastClearPanels);
        tag.putInt("TotalPanels", lastTotalPanels);
        tag.putInt("CellPct", lastCellPct);
        if (cap != HeatLevel.SEETHING) tag.putString("Cap", cap.getSerializedName());
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        lastSolarWatts = tag.getInt("SolarWatts");
        lastClearPanels = tag.getInt("ClearPanels");
        lastTotalPanels = tag.getInt("TotalPanels");
        lastCellPct = tag.contains("CellPct") ? tag.getInt("CellPct") : -1;
        cap = ThermalReceiver.readCap(tag.getString("Cap"));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (cap != HeatLevel.SEETHING) {
            var data = new CompoundTag();
            data.putString("Cap", cap.getSerializedName());
            builder.set(FanModuleContent.CARGO.get(), CustomData.of(data));
        }
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(FanModuleContent.CARGO.get());
        if (data != null) setCap(ThermalReceiver.readCap(data.copyTag().getString("Cap")));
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
