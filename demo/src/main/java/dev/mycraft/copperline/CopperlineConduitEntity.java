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
    private final EnumSet<ConduitDomain> domains = EnumSet.of(ConduitDomain.HEAT,ConduitDomain.ITEM,ConduitDomain.ENERGY);
    private int closedMask;
    /** What a face does with the inventory it touches. Faces start OFF, so a heat line never starts moving items by itself. */
    public enum ItemMode {
        OFF("off"), INSERT("insert"), EXTRACT("extract"), BOTH("insert and extract");
        private final String label;
        ItemMode(String label) { this.label = label; }
        public String label() { return label; }
        public boolean inserts() { return this == INSERT || this == BOTH; }
        public boolean extracts() { return this == EXTRACT || this == BOTH; }
    }
    /** Ticks between pulls. Each extracting face moves at most one stack per pull. */
    public static final int EXTRACT_INTERVAL = 20;
    private int itemModes;
    private int targetCursor;
    public ItemMode itemMode(Direction side) { return ItemMode.values()[(itemModes >> (2 * side.ordinal())) & 3]; }
    public void setItemMode(Direction side, ItemMode mode) {
        int shift = 2 * side.ordinal();
        int next = (itemModes & ~(3 << shift)) | (mode.ordinal() << shift);
        if (next != itemModes) { itemModes = next; setChanged(); syncClient(); }
    }
    public ItemMode cycleItemMode(Direction side) {
        var next = ItemMode.values()[(itemMode(side).ordinal() + 1) % ItemMode.values().length];
        setItemMode(side, next);
        return next;
    }
    public boolean insertsItems(Direction side) { return itemMode(side).inserts(); }
    boolean anyExtracting() {
        for (var d : Direction.values()) if (itemMode(d).extracts()) return true;
        return false;
    }

    /** Extracting faces pull one stack each and hand it, in turn, to the network's inserting faces. */
    public static void serverTick(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, CopperlineConduitEntity be) {
        if (be.itemModes == 0 || (level.getGameTime() + pos.asLong()) % EXTRACT_INTERVAL != 0) return;
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl) || !be.anyExtracting() || level.hasNeighborSignal(pos)) return;
        for (var side : Direction.values()) {
            if (!be.itemMode(side).extracts() || be.isSideClosed(side)) continue;
            var sourcePos = pos.relative(side);
            if (!level.hasChunkAt(sourcePos)) continue;
            var source = level.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.BLOCK, sourcePos, side.getOpposite());
            if (source == null) continue;
            var targets = ConduitItemRouting.targets(sl, pos, null, sourcePos);
            if (targets.isEmpty()) continue;
            be.pull(level, pos, source, targets);
        }
    }

    private void pull(net.minecraft.world.level.Level level, BlockPos pos, net.neoforged.neoforge.items.IItemHandler source, List<ConduitItemRouting.Target> targets) {
        for (int slot = 0; slot < source.getSlots(); slot++) {
            var offered = source.extractItem(slot, 64, true);
            if (offered.isEmpty()) continue;
            for (int n = 0; n < targets.size(); n++) {
                int index = Math.floorMod(targetCursor + n, targets.size());
                var target = targets.get(index).handler();
                int accepted = offered.getCount() - net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(target, offered, true).getCount();
                if (accepted <= 0) continue;
                var taken = source.extractItem(slot, accepted, false);
                if (taken.isEmpty()) return;
                var rest = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(target, taken, false);
                // A target that changed its mind between the check and the move hands the rest back; nothing is lost.
                if (!rest.isEmpty()) rest = net.neoforged.neoforge.items.ItemHandlerHelper.insertItemStacked(source, rest, false);
                if (!rest.isEmpty()) Block.popResource(level, pos, rest);
                targetCursor = (index + 1) % targets.size();
                setChanged();
                return;
            }
        }
    }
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
    public void onLoad() {
        super.onLoad();
        // Conduits saved before item ports load without arms. One tick redraws them from their neighbours.
        if (level != null && !level.isClientSide) level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    Copperline Conduit").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    Channels: " + domainSummary()).withStyle(ChatFormatting.AQUA));
        for (var d : Direction.values()) {
            if (itemMode(d) != ItemMode.OFF)
                tooltip.add(Component.literal("    Items " + d.getName() + ": " + itemMode(d).label()).withStyle(ChatFormatting.GRAY));
        }
        if (!syncedTelemetry.isEmpty()) {
            tooltip.add(Component.literal("    " + syncedTelemetry).withStyle(ChatFormatting.GRAY));
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("ItemModes", itemModes);
        if (targetCursor != 0) tag.putInt("ItemCursor", targetCursor);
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
        if (tag.contains("ItemModes")) itemModes = tag.getInt("ItemModes") & 0xFFF;
        else {
            // Before per-face modes a face was either off or an item outlet, which is INSERT.
            int outlets = tag.getInt("ItemOutlets") & 63;
            itemModes = 0;
            for (var d : Direction.values()) if ((outlets & (1 << d.ordinal())) != 0) itemModes |= ItemMode.INSERT.ordinal() << (2 * d.ordinal());
        }
        targetCursor = tag.getInt("ItemCursor");
        domains.clear();
        for (Tag entry : tag.getList("Domains", Tag.TAG_STRING)) {
            ConduitDomain d = ConduitDomain.byId(entry.getAsString());
            if (d != null) domains.add(d);
        }
        if (domains.isEmpty()) domains.add(ConduitDomain.HEAT);
        domains.add(ConduitDomain.ITEM);
        domains.add(ConduitDomain.ENERGY);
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
