package dev.mycraft.copperline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.EnumSet;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Non-ticking metadata node for Copperline Conduit segments.
 * Tracks enabled transport domains (default HEAT; extensible to ITEM, ENERGY, ROTATION)
 * and per-face wrench isolation masks.
 */
public final class CopperlineConduitEntity extends BlockEntity implements IHaveGoggleInformation {
    private final EnumSet<ConduitDomain> domains = EnumSet.of(ConduitDomain.HEAT,ConduitDomain.ITEM);
    private int closedMask;
    private int itemOutlets;
    public boolean itemOutlet(Direction side){return (itemOutlets & (1<<side.ordinal()))!=0;}
    public void toggleItemOutlet(Direction side){itemOutlets^=1<<side.ordinal();setChanged();syncClient();}
    private String syncedTelemetry = "";

    public CopperlineConduitEntity(BlockPos pos, BlockState state) {
        super(SolarThermalContent.CONDUIT_ENTITY.get(), pos, state);
    }

    public boolean supportsDomain(ConduitDomain domain) {
        return domains.contains(domain);
    }

    public void enableDomain(ConduitDomain domain) {
        if (domains.add(domain)) setChanged();
    }

    public EnumSet<ConduitDomain> activeDomains() {
        return EnumSet.copyOf(domains);
    }

    public String domainSummary() {
        return domains.stream().map(ConduitDomain::label).collect(Collectors.joining(", "));
    }

    public boolean isSideClosed(Direction side) {
        return side != null && (closedMask & (1 << side.ordinal())) != 0;
    }

    public void setSideClosed(Direction side, boolean closed) {
        if (side == null) return;
        int bit = 1 << side.ordinal();
        int next = closed ? (closedMask | bit) : (closedMask & ~bit);
        if (next != closedMask) {
            closedMask = next;
            setChanged();
            syncClient();
        }
    }

    public boolean toggleSideClosed(Direction side) {
        boolean next = !isSideClosed(side);
        setSideClosed(side, next);
        return next;
    }

    void applyNetworkSummary(SolarThermalNetwork.Summary summary) {
        String line = summary.formatLine("Copperline Conduit [" + domainSummary() + "]").getString();
        if (!line.equals(syncedTelemetry)) {
            syncedTelemetry = line;
            syncClient();
        }
    }

    private void syncClient() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    Copperline Conduit").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    Channels: " + domainSummary()).withStyle(ChatFormatting.AQUA));
        if (!syncedTelemetry.isEmpty()) {
            tooltip.add(Component.literal("    " + syncedTelemetry).withStyle(ChatFormatting.GRAY));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("ItemOutlets",itemOutlets);
        if (closedMask != 0) tag.putInt("ClosedSides", closedMask);
        ListTag list = new ListTag();
        for (ConduitDomain d : domains) list.add(StringTag.valueOf(d.getSerializedName()));
        tag.put("Domains", list);
        if (!syncedTelemetry.isEmpty()) tag.putString("Telemetry", syncedTelemetry);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        closedMask = tag.getInt("ClosedSides") & 63;
        itemOutlets=tag.getInt("ItemOutlets")&63;
        domains.clear();
        for (Tag entry : tag.getList("Domains", Tag.TAG_STRING)) {
            ConduitDomain d = ConduitDomain.byId(entry.getAsString());
            if (d != null) domains.add(d);
        }
        if (domains.isEmpty()) domains.add(ConduitDomain.HEAT);
        domains.add(ConduitDomain.ITEM);
        syncedTelemetry = tag.getString("Telemetry");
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
