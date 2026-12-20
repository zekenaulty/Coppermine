package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/** The thermal graph alone commits heat. Never consume a cartridge just because the block ticked. */
public final class CompactReactorEntity extends BlockEntity {
    static final int FUEL = 0, CORE = 1, SPENT = 2, BONUS = 3;
    static final int MAX_XP = 16;
    private static final int BASE_JOULES = 12_000_000;
    private static final int STEPS_PER_SECOND = 20 / SolarThermalNetwork.STEP_TICKS;
    public enum Status { DISABLED, PAUSED, EMPTY, BLOCKED, READY, HEATING }

    private boolean enabled, restoring;
    private int remaining, xp, cycle, lastWatts;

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

    CompactReactorEntity(BlockPos pos, BlockState state) { super(CompactReactorContent.ENTITY.get(), pos, state); }

    static void tick(Level level, BlockPos pos, BlockState state, CompactReactorEntity reactor) {
        if (level instanceof ServerLevel server) SolarThermalNetwork.tickEndpoint(server, pos);
    }

    boolean enabled() { return enabled; }
    int remaining() { return remaining; }
    int xp() { return xp; }
    int lastWatts() { return lastWatts; }
    int mastery() { return xp / 4; }
    int fuelJoules() { return BASE_JOULES + mastery() * 600_000; }
    int ratedWatts() {
        int drive = rack.getStackInSlot(CORE).getItem() instanceof CogCoreItem cog ? cog.driveCredits() : 0;
        return 48_000 + Math.min(8, drive) * 6_000 + mastery() * 2_000;
    }
    int signal() { return lastWatts == 0 ? 0 : 15; }

    void setEnabled(boolean value) {
        enabled = value;
        if (!enabled) publish(0);
        setChanged();
    }

    private boolean returnFleck() { return mastery() > 0 && cycle == 3; }
    private boolean canOpen() {
        return rack.getStackInSlot(FUEL).is(CompactReactorContent.FUEL.get())
                && rack.getStackInSlot(SPENT).getCount() < rack.getSlotLimit(SPENT)
                && (!returnFleck() || rack.getStackInSlot(BONUS).getCount() < rack.getSlotLimit(BONUS));
    }
    private boolean paused() { return level == null || isRemoved() || SolarThermalNetwork.redstoneHold(level, worldPosition); }

    Status status() {
        if (!enabled) return Status.DISABLED;
        if (paused()) return Status.PAUSED;
        if (remaining == 0 && !canOpen()) return rack.getStackInSlot(FUEL).isEmpty() ? Status.EMPTY : Status.BLOCKED;
        return lastWatts > 0 ? Status.HEATING : Status.READY;
    }

    int offerWatts() {
        if (!enabled || paused()) return 0;
        return canOpen() ? ratedWatts() : Math.min(ratedWatts(), remaining * STEPS_PER_SECOND);
    }

    private void emit(int slot, ItemStack stack) {
        rack.setStackInSlot(slot, stack.copyWithCount(rack.getStackInSlot(slot).getCount() + 1));
    }

    // The shell is released on opening. XP is earned only after the last joule has been delivered.
    void deliver(int watts) {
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
        publish(watts);
    }

    private void publish(int watts) {
        lastWatts = watts;
        BlockState state = getBlockState();
        if (level != null && state.getValue(BlockStateProperties.LIT) != (watts > 0)) {
            level.setBlock(worldPosition, state.setValue(BlockStateProperties.LIT, watts > 0), Block.UPDATE_CLIENTS);
            level.updateNeighbourForOutputSignal(worldPosition, state.getBlock());
        }
    }

    private CompoundTag payload(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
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
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.merge(payload(registries));
        tag.putBoolean("Enabled", enabled);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        restore(tag, registries);
        enabled = tag.getBoolean("Enabled");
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
