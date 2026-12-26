package dev.zythis.coppermine;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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

/** Only the kiln above can spend this buffer. It never advertises heat to other machines. */
public final class ElectricKilnHeaterEntity extends BlockEntity implements IHaveGoggleInformation {
    public static final int CAPACITY = 16_384, COST = 64;
    private static final int MAX_STEPS = 2, INTAKE_LIMIT = MAX_STEPS * COST * FeNetwork.STEP;
    private static final String ENERGY = "StoredEnergy";
    private int energy, received;
    private long receiveWindow = Long.MIN_VALUE, lastPaid = Long.MIN_VALUE;
    private int lastComparator = -1, lastSynced = -1;
    private Port port;
    private boolean syncedHold;

    public ElectricKilnHeaterEntity(BlockPos pos, BlockState state) {
        super(PowerContent.HEATER_ENTITY.get(), pos, state);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) FeNetwork.invalidate(server);
    }

    public int energy() { return energy; }
    public boolean inhibited() {
        if (level == null || level.isClientSide) return syncedHold;
        return SolarThermalNetwork.redstoneHold(level, worldPosition);
    }
    public int analogSignal() { return energy == 0 ? 0 : 1 + 14 * energy / CAPACITY; }

    private boolean current() {
        return level instanceof ServerLevel server && !isRemoved() && Postmark.loaded(server, worldPosition)
                && server.getBlockEntity(worldPosition) == this;
    }

    public int availableSteps() {
        if (!current() || inhibited() || lastPaid == level.getGameTime()) return 0;
        return Math.min(MAX_STEPS, energy / COST);
    }

    /** The kiln has staged a matching advance. Defer comparator and light notifications until it commits. */
    public boolean pay(int units) {
        if (units < 1 || units > availableSteps() || !current()) return false;
        lastPaid = level.getGameTime();
        energy -= units * COST;
        level.blockEntityChanged(worldPosition);
        return true;
    }

    public void showHeat(boolean active) {
        if (!current()) return;
        var state = getBlockState();
        boolean lit = active && lastPaid == level.getGameTime();
        if (state.getValue(ElectricKilnHeaterBlock.LIT) != lit)
            level.setBlock(worldPosition, state.setValue(ElectricKilnHeaterBlock.LIT, lit), Block.UPDATE_CLIENTS);
        publishComparator();
    }

    private void publishComparator() {
        int signal = analogSignal();
        if (signal == lastComparator) return;
        lastComparator = signal;
        level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ElectricKilnHeaterEntity heater) {
        // The kiln may tick before or after us. Extinguish a stale light when it stops calling showHeat.
        if (state.getValue(ElectricKilnHeaterBlock.LIT) && heater.lastPaid < level.getGameTime() - 1)
            heater.showHeat(false);
        else heater.publishComparator();
        if (level.getGameTime() % 10 == 0 && heater.current()
                && (heater.lastSynced != heater.energy || heater.syncedHold != heater.inhibited())) {
            heater.syncedHold = heater.inhibited();
            heater.lastSynced = heater.energy;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /** FeNetwork deduplicates by identity. A rotation retires all old handles without resetting the allowance. */
    IEnergyStorage port(Direction side) {
        var state = getBlockState();
        if (!ElectricKilnHeaterBlock.input(state, side)) return null;
        var facing = state.getValue(ElectricKilnHeaterBlock.FACING);
        if (port == null || port.facing != facing) port = new Port(facing);
        return port;
    }

    private final class Port implements IEnergyStorage {
        private final Direction facing;
        Port(Direction facing) { this.facing = facing; }

        @Override public boolean canReceive() {
            return port == this && current() && getBlockState().getValue(ElectricKilnHeaterBlock.FACING) == facing;
        }
        @Override public int receiveEnergy(int max, boolean simulate) {
            if (max <= 0 || !canReceive()) return 0;
            long window = Math.floorDiv(level.getGameTime(), FeNetwork.STEP);
            int used = window == receiveWindow ? received : 0;
            int accepted = Math.min(max, Math.min(INTAKE_LIMIT - used, CAPACITY - energy));
            if (!simulate && accepted > 0) {
                receiveWindow = window;
                received = used + accepted;
                energy += accepted;
                level.blockEntityChanged(worldPosition);
            }
            return accepted;
        }
        @Override public int extractEnergy(int max, boolean simulate) { return 0; }
        @Override public boolean canExtract() { return false; }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return CAPACITY; }
    }

    static MutableComponent charge(int stored) {
        return Component.translatable("block.coppermine.electric_kiln_heater.charge",
                String.format(Locale.ROOT, "%,d", stored), String.format(Locale.ROOT, "%,d", CAPACITY));
    }

    Component status() {
        String mode = inhibited() ? "paused" : getBlockState().getValue(ElectricKilnHeaterBlock.LIT) ? "active"
                : energy < COST ? "low" : "idle";
        return charge(energy).append(" · ").append(Component.translatable("block.coppermine.electric_kiln_heater." + mode));
    }

    @Override public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        tooltip.add(Component.literal("    ").append(getBlockState().getBlock().getName()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    ").append(status()).withStyle(ChatFormatting.YELLOW));
        return true;
    }

    static int readEnergy(CompoundTag tag) { return Math.clamp(tag.getInt(ENERGY), 0, CAPACITY); }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.saveAdditional(tag, regs);
        tag.putInt(ENERGY, energy);
        tag.putLong("ReceiveWindow", receiveWindow);
        tag.putInt("Received", received);
        tag.putLong("LastPaid", lastPaid);
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.loadAdditional(tag, regs);
        energy = readEnergy(tag);
        syncedHold = tag.getBoolean("Hold");
        receiveWindow = tag.contains("ReceiveWindow") ? tag.getLong("ReceiveWindow") : Long.MIN_VALUE;
        received = Math.clamp(tag.getInt("Received"), 0, INTAKE_LIMIT);
        lastPaid = tag.contains("LastPaid") ? tag.getLong("LastPaid") : Long.MIN_VALUE;
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (energy > 0) {
            var tag = new CompoundTag();
            tag.putInt(ENERGY, energy);
            builder.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
        }
    }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var cargo = input.get(FanModuleContent.CARGO.get());
        if (cargo != null) {
            energy = readEnergy(cargo.copyTag());
            setChanged();
        }
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider regs) {
        var tag = new CompoundTag();
        tag.putInt(ENERGY, energy);
        tag.putBoolean("Hold", inhibited());
        return tag;
    }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
