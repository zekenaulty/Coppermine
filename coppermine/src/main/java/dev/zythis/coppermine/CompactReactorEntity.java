package dev.zythis.coppermine;

import dev.zythis.coppermine.StationSignals.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/** The thermal graph alone commits heat. Never consume a cartridge just because the block ticked. */
public final class CompactReactorEntity extends BlockEntity implements StationSignalHost {
    static final int FUEL = 0, CORE = 1, SPENT = 2, BONUS = 3;
    static final int MAX_XP = 16;
    private static final int BASE_JOULES = 12_000_000;
    private static final int STEPS_PER_SECOND = 20 / SolarThermalNetwork.STEP_TICKS;
    public enum Status { DISABLED, PAUSED, EMPTY, BLOCKED, READY, HEATING, UNLINKED, JACKET, BONUS_HELD, SHORTFALL }

    final ReactorJacket jacket = new ReactorJacket(this);
    private boolean enabled, restoring;
    // Telemetry from the latest paid step only. Never saved, packed or used to allocate heat.
    private boolean shortfall;
    private int remaining, xp, cycle, lastWatts;
    private int missedOutputs;
    private long outputDue;

    static class Rack extends ItemStackHandler {
        Rack() { super(4); }
        @Override public int getSlotLimit(int slot) { return slot == CORE ? 1 : 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return switch (slot) {
                case FUEL -> stack.is(CompactReactorContent.FUEL.get());
                case CORE -> stack.getItem() instanceof CogCoreItem;
                default -> false;
            };
        }
    }
    final Rack rack = new Rack() {
        @Override protected void onContentsChanged(int slot) { if (!restoring) setChanged(); }
    };

    // Expose only consumables and products. No insertion to outputs or pipe access to installed cores.
    final IItemHandler port = new IItemHandler() {
        private final int[] slots = { FUEL, SPENT, BONUS };
        @Override public int getSlots() { return slots.length; }
        @Override public ItemStack getStackInSlot(int slot) {
            return isRemoved() ? ItemStack.EMPTY : rack.getStackInSlot(slots[slot]);
        }
        @Override public int getSlotLimit(int slot) { return rack.getSlotLimit(slots[slot]); }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return !isRemoved() && rack.isItemValid(slots[slot], stack);
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return isItemValid(slot, stack) ? rack.insertItem(slots[slot], stack, simulate) : stack;
        }
        @Override public ItemStack extractItem(int slot, int count, boolean simulate) {
            return isRemoved() || slot == 0 ? ItemStack.EMPTY : rack.extractItem(slots[slot], count, simulate);
        }
    };

    private final StationChannels channels = new StationChannels(this);
    private final StationSignals signals = new StationSignals(this);

    CompactReactorEntity(BlockPos pos, BlockState state) {
        super(CompactReactorContent.ENTITY.get(), pos, state);
        channels.addWriter(signals);
    }

    @Override public StationChannels channels() { return channels; }
    @Override public StationSignals signals() { return signals; }
    @Override public Direction front() { return getBlockState().getValue(BlockStateProperties.HORIZONTAL_FACING); }
    @Override public boolean offersSignal(Role role) {
        return role == Role.PAUSE || role == Role.PAUSED || role == Role.RUNNING || role == Role.OUTPUT_HELD;
    }
    @Override public boolean canViewChannels(Player player) {
        return player instanceof ServerPlayer server && player.isAlive() && !player.isSpectator()
                && !isRemoved() && player.level() == level && level.hasChunkAt(worldPosition)
                && player.canInteractWithBlock(worldPosition, 4) && level.getBlockEntity(worldPosition) == this
                && IntegrationContent.mayModify(server, worldPosition, InteractionHand.MAIN_HAND);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) {
            ConduitRedstone.invalidate(server);
            ReactorOutput.track(server, worldPosition, 0, missedOutputs);
        }
    }

    @Override public void setRemoved() {
        if (level instanceof ServerLevel server) ReactorOutput.track(server, worldPosition, missedOutputs, 0);
        super.setRemoved();
    }

    /** A channel may add a stop, never override the local safety interlock or arm a packed reactor. */
    @Override public boolean pauseRequested(ServerLevel server, int endpoint) {
        if (SolarThermalNetwork.redstoneHold(server, worldPosition)) return true;
        if (endpoint == StationSignals.UNBOUND) return false;
        return missingStopLink(endpoint) || StationSignalHost.super.pauseRequested(server, endpoint);
    }

    private boolean missingStopLink(int endpoint) {
        if (endpoint == StationSignals.UNBOUND) return false;
        var face = StationChannels.face(endpoint);
        return !channels.linked(face) || !channels.connectedNow(face);
    }

    static void tick(Level level, BlockPos pos, BlockState state, CompactReactorEntity reactor) {
        if (!(level instanceof ServerLevel server)) return;
        SolarThermalNetwork.tickEndpoint(server, pos);
        reactor.signals.plant(reactor.outputSignals());
        reactor.signals.tick(server);
        reactor.channels.tick(server);
    }

    private int outputSignals() {
        // The last paid step can heat the line and request service for the next one.
        int running = lastWatts > 0 ? Role.RUNNING.bit() : 0;
        return switch (status()) {
            case HEATING, EMPTY -> running;
            case BLOCKED, BONUS_HELD -> running | Role.OUTPUT_HELD.bit();
            default -> 0;
        };
    }

    boolean enabled() { return enabled; }
    int remaining() { return remaining; }
    int xp() { return xp; }
    int lastWatts() { return lastWatts; }
    int mastery() { return xp / 4; }
    int fuelJoules() { return BASE_JOULES + mastery() * 600_000; }
    int ratedWatts() {
        int drive = rack.getStackInSlot(CORE).getItem() instanceof CogCoreItem cog ? cog.driveCredits() : 0;
        return 48_000 + jacket.watts() + Math.min(8, drive) * 6_000 + mastery() * 2_000;
    }
    int signal() { return lastWatts == 0 ? 0 : 15; }

    void setEnabled(boolean value) {
        enabled = value;
        if (!enabled) publish(0);
        setChanged();
    }

    private boolean returnFleck() { return mastery() > 0 && cycle == 3; }
    private Status openingHold() {
        if (!rack.getStackInSlot(FUEL).is(CompactReactorContent.FUEL.get())) return Status.EMPTY;
        if (rack.getStackInSlot(SPENT).getCount() >= rack.getSlotLimit(SPENT)) return Status.BLOCKED;
        if (returnFleck() && rack.getStackInSlot(BONUS).getCount() >= rack.getSlotLimit(BONUS)) return Status.BONUS_HELD;
        return null;
    }
    private boolean paused() {
        return !(level instanceof ServerLevel server) || isRemoved() || signals.readPause(server);
    }

    Status status() {
        if (!enabled) return Status.DISABLED;
        if (jacket.held()) return Status.JACKET;
        if (paused()) return missingStopLink(signals.endpoint(Role.PAUSE)) ? Status.UNLINKED : Status.PAUSED;
        // Remaining credit can still charge storage or support a lighter load. Request the
        // next cartridge only when demand was unmet and the credit limits our offer.
        if (remaining == 0 || (shortfall && remaining * STEPS_PER_SECOND < ratedWatts())) {
            Status hold = openingHold();
            if (hold != null) return hold;
        }
        if (lastWatts > 0) return Status.HEATING;
        return shortfall ? Status.SHORTFALL : Status.READY;
    }

    int offerWatts() {
        if (!enabled || !(level instanceof ServerLevel server) || isRemoved()) return 0;
        if (!jacket.available(server)) return 0;
        // Another thermal endpoint may quote this reactor before its own ticker, even on the first tick after load.
        int endpoint = signals.endpoint(Role.PAUSE);
        if (endpoint != StationSignals.UNBOUND) channels.sample(server, StationChannels.face(endpoint));
        if (paused()) return 0;
        return openingHold() == null ? ratedWatts() : Math.min(ratedWatts(), remaining * STEPS_PER_SECOND);
    }

    private void emit(int slot, ItemStack stack) {
        rack.setStackInSlot(slot, stack.copyWithCount(rack.getStackInSlot(slot).getCount() + 1));
    }

    // The shell is released on opening. XP is earned only after the last joule has been delivered.
    void deliver(int watts) { deliver(watts, false); }

    void deliver(int watts, boolean receiversCold) {
        if (watts > 0) {
            int joules = Math.ceilDiv(watts, STEPS_PER_SECOND);
            if (remaining > 0) {
                int paid = Math.min(remaining, joules);
                remaining -= paid;
                joules -= paid;
                if (remaining == 0) xp = Math.min(MAX_XP, xp + 1);
            }
            if (joules > 0) {
                rack.extractItem(FUEL, 1, false);
                emit(SPENT, new ItemStack(CompactReactorContent.SPENT.get()));
                if (returnFleck()) emit(BONUS, new ItemStack(CompactReactorContent.FLECK.get()));
                cycle = (cycle + 1) % 4;
                remaining = fuelJoules() - joules;
            }
            setChanged();
        }
        publish(watts, receiversCold && watts == 0);
    }

    void publish(int watts) { publish(watts, false); }

    // BlockEntity.setChanged also walks through conductors, even for a rack edit.
    @Override public void setChanged() {
        if (!(level instanceof ServerLevel server)) {
            super.setChanged();
            return;
        }
        server.blockEntityChanged(worldPosition);
        if (!getBlockState().isAir()) ReactorOutput.notify(server, worldPosition, getBlockState().getBlock(), false);
    }

    private void notifyOutputs(ServerLevel server) {
        int missed = ReactorOutput.notify(server, worldPosition, getBlockState().getBlock(), true);
        if (isRemoved()) return;
        ReactorOutput.track(server, worldPosition, missedOutputs, missed);
        if ((missedOutputs & missed) == 0) outputDue = server.getGameTime() + 2;
        missedOutputs = missed;
    }

    void refreshOutput(ServerLevel server, Direction side) {
        int bit = 1 << side.get2DDataValue();
        if ((missedOutputs & bit) == 0 || isRemoved()) return;
        missedOutputs &= ~bit;
        server.blockEntityChanged(worldPosition);
        int delay = (int) Mth.clamp(outputDue - server.getGameTime(), 0L, 2L);
        ReactorOutput.resample(server, worldPosition, side, delay, signal());
    }

    private void publish(int watts, boolean insufficient) {
        shortfall = insufficient;
        lastWatts = watts;
        BlockState state = getBlockState();
        boolean signalChanged = state.getValue(BlockStateProperties.LIT) != (watts > 0);
        if (level != null && (signalChanged || state.getValue(CompactReactorBlock.JACKET) != jacket.mask())) {
            CompactReactorBlock.publishState(level, worldPosition, state.setValue(BlockStateProperties.LIT, watts > 0)
                    .setValue(CompactReactorBlock.JACKET, jacket.mask()));
            if (signalChanged && level instanceof ServerLevel server) notifyOutputs(server);
        }
    }

    private CompoundTag payload(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        channels.save(tag);
        signals.save(tag);
        if (xp > 0) tag.putInt("Completed", xp);
        if (cycle > 0) tag.putInt("Cycle", cycle);
        if (remaining > 0) tag.putInt("Credit", remaining);
        for (int i = 0; i < rack.getSlots(); i++) {
            ItemStack item = rack.getStackInSlot(i);
            if (!item.isEmpty()) tag.put("Slot" + i, item.save(registries));
        }
        return tag;
    }

    private void restore(CompoundTag tag, HolderLookup.Provider registries) {
        channels.load(tag);
        signals.load(tag);
        xp = Mth.clamp(tag.getInt("Completed"), 0, MAX_XP);
        cycle = Mth.clamp(tag.getInt("Cycle"), 0, 3);
        remaining = Mth.clamp(tag.getInt("Credit"), 0, fuelJoules());
        restoring = true;
        try {
            for (int i = 0; i < rack.getSlots(); i++) {
                rack.setStackInSlot(i, ItemStack.parseOptional(registries, tag.getCompound("Slot" + i)));
            }
        } finally {
            restoring = false;
        }
        lastWatts = 0;
        shortfall = false;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.merge(payload(registries));
        tag.putBoolean("Enabled", enabled);
        if (missedOutputs != 0) {
            tag.putInt("MissedOutputs", missedOutputs);
            tag.putLong("OutputDue", outputDue);
        }
        jacket.save(tag);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restore(tag, registries);
        enabled = tag.getBoolean("Enabled");
        missedOutputs = tag.getInt("MissedOutputs") & 15;
        outputDue = tag.getLong("OutputDue");
        jacket.load(tag);
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (level == null) return;
        var data = payload(level.registryAccess());
        if (!data.isEmpty()) builder.set(FanModuleContent.CARGO.get(), CustomData.of(data));
    }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(FanModuleContent.CARGO.get());
        if (data != null && level != null) {
            restore(data.copyTag(), level.registryAccess());
            enabled = false;
            setChanged();
        }
    }
}
