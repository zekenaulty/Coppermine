package dev.zythis.coppermine;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

/** One paid fuel store. Automatic pushes and external pulls share the same five-tick output limit. */
public final class FuelGeneratorEntity extends BlockEntity implements Nameable, IHaveGoggleInformation {
    private static final String KEY = "block.coppermine.fuel_generator.";
    private final FuelGeneratorStore store;
    private final IItemHandler input = new StockPort(true), recovery = new StockPort(false);
    private final IEnergyStorage output = new Output();
    private Component customName;
    private long window = Long.MIN_VALUE;
    private int dispatched, lastComparator = -1;
    private boolean pushing, paused, sync = true;

    public FuelGeneratorEntity(BlockPos pos, BlockState state) {
        super(PowerContent.FUEL_GENERATOR_ENTITY.get(), pos, state);
        store = new FuelGeneratorStore(((FuelGeneratorBlock) state.getBlock()).tier);
    }

    public FuelGeneratorStore store() { return store; }
    @Override public Component getCustomName() { return customName; }
    @Override public Component getName() { return customName == null ? getBlockState().getBlock().getName() : customName; }
    public int analogSignal() { return store.energy() == 0 ? 0 : 1 + 14 * store.energy() / store.capacity(); }

    @Override public void onLoad() {
        super.onLoad();
        FeNetwork.invalidate(level);
    }

    private boolean current() {
        return level instanceof ServerLevel server && !isRemoved() && Postmark.loaded(server, worldPosition)
                && server.getBlockEntity(worldPosition) == this;
    }

    private void changed() {
        level.blockEntityChanged(worldPosition);
        sync = true;
    }

    private boolean held() {
        return level instanceof ServerLevel ? SolarThermalNetwork.redstoneHold(level, worldPosition) : paused;
    }

    IItemHandler itemPort(Direction side) {
        return side == Direction.UP ? input : side == Direction.DOWN ? recovery : null;
    }

    private final class StockPort implements IItemHandler {
        private final boolean feed;
        StockPort(boolean feed) { this.feed = feed; }
        @Override public int getSlots() { return current() ? 1 : 0; }
        @Override public int getSlotLimit(int slot) { return slot == 0 && current() ? 64 : 0; }
        @Override public ItemStack getStackInSlot(int slot) { return slot == 0 && current() ? store.stock() : ItemStack.EMPTY; }
        @Override public boolean isItemValid(int slot, ItemStack stack) {
            return feed && slot == 0 && current() && FuelGeneratorStore.accepts(stack);
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (!isItemValid(slot, stack)) return stack;
            var rest = store.insert(stack, simulate);
            if (!simulate && rest.getCount() != stack.getCount()) changed();
            return rest;
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            if (feed || slot != 0 || amount <= 0 || !current()) return ItemStack.EMPTY;
            var result = store.take(amount, simulate);
            if (!simulate && !result.isEmpty()) changed();
            return result;
        }
    }

    IEnergyStorage powerPort(Direction side) {
        return side != null && side.getAxis().isHorizontal() ? output : null;
    }

    private int limit() { return store.rate() * FeNetwork.STEP; }
    private long now() { return Math.floorDiv(level.getGameTime(), FeNetwork.STEP); }
    private int remaining() { return limit() - (window == now() ? dispatched : 0); }

    private int dispatch(int amount) {
        int sent = store.extract(amount, false);
        if (sent > 0) {
            long step = now();
            dispatched = (step == window ? dispatched : 0) + sent;
            window = step;
            changed();
        }
        return sent;
    }

    private final class Output implements IEnergyStorage {
        @Override public boolean canReceive() { return false; }
        @Override public int receiveEnergy(int max, boolean simulate) { return 0; }
        @Override public int getEnergyStored() { return current() ? store.energy() : 0; }
        @Override public int getMaxEnergyStored() { return store.capacity(); }
        @Override public boolean canExtract() { return !pushing && current() && !held(); }
        @Override public int extractEnergy(int max, boolean simulate) {
            if (max <= 0 || !canExtract()) return 0;
            int amount = Math.min(max, remaining());
            return simulate ? store.extract(amount, true) : dispatch(amount);
        }
    }

    private void push(ServerLevel server) {
        int offer = Math.min(store.energy(), remaining());
        if (offer <= 0) return;
        // A receiver may probe or pull from this same generator in its receiveEnergy callback.
        pushing = true;
        try {
            dispatch(FeNetwork.push(server, worldPosition, offer, false));
        } finally {
            pushing = false;
        }
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FuelGeneratorEntity generator) {
        if (!(level instanceof ServerLevel server) || !generator.current()) return;
        boolean held = generator.held();
        if (generator.paused != held) {
            generator.paused = held;
            generator.sync = true;
        }
        int made = held ? 0 : generator.store.generate();
        if (made > 0) generator.changed();
        if (!held && (level.getGameTime() + pos.asLong()) % FeNetwork.STEP == 0) generator.push(server);
        if (!generator.current()) return;
        boolean lit = made > 0;
        if (state.getValue(FuelGeneratorBlock.LIT) != lit)
            level.setBlock(pos, state.setValue(FuelGeneratorBlock.LIT, lit), Block.UPDATE_CLIENTS);
        int signal = generator.analogSignal();
        if (signal != generator.lastComparator) {
            generator.lastComparator = signal;
            level.updateNeighbourForOutputSignal(pos, state.getBlock());
        }
        if (generator.sync && level.getGameTime() % 10 == 0) {
            generator.sync = false;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    private static String exact(int n) { return String.format(Locale.ROOT, "%,d", n); }

    private static MutableComponent fuel(FuelGeneratorStore store) {
        var stack = store.stock();
        var stock = stack.isEmpty() ? Component.literal("—") : Component.literal(stack.getCount() + " × ").append(stack.getHoverName());
        return Component.translatable(KEY + "stock", stock, exact(store.credit()));
    }
    private static MutableComponent energy(FuelGeneratorStore store) {
        return Component.translatable(KEY + "energy", exact(store.energy()), exact(store.capacity()));
    }
    static void addDetails(List<Component> lines, ItemStack stack, HolderLookup.Provider regs) {
        var store = FuelGeneratorStore.fromItem(stack, regs != null ? regs : vanillaRegistries());
        if (store == null) return;
        lines.add(Component.translatable(KEY + "rate", exact(store.rate())).withStyle(ChatFormatting.DARK_AQUA));
        lines.add(fuel(store).withStyle(ChatFormatting.GRAY));
        lines.add(energy(store).withStyle(ChatFormatting.GOLD));
    }
    Component status() {
        var message = fuel(store).append(" · ").append(energy(store));
        return held() ? message.append(" · ").append(Component.translatable(KEY + "paused")) : message;
    }

    @Override public boolean addToGoggleTooltip(List<Component> lines, boolean sneaking) {
        lines.add(Component.literal("    ").append(getName()).withStyle(ChatFormatting.GOLD));
        lines.add(Component.literal("    ").append(fuel(store)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.literal("    ").append(energy(store)).withStyle(ChatFormatting.YELLOW));
        if (paused) lines.add(Component.literal("    ").append(Component.translatable(KEY + "paused")).withStyle(ChatFormatting.RED));
        return true;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.saveAdditional(tag, regs);
        tag.merge(store.save(regs));
        tag.putLong("LastWindow", window);
        tag.putInt("Dispatched", dispatched);
        if (customName != null) tag.putString("CustomName", Component.Serializer.toJson(customName, regs));
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.loadAdditional(tag, regs);
        store.load(tag, regs);
        window = tag.contains("LastWindow") ? tag.getLong("LastWindow") : Long.MIN_VALUE;
        dispatched = Math.clamp(tag.getInt("Dispatched"), 0, limit());
        customName = tag.contains("CustomName", 8) ? parseCustomNameSafe(tag.getString("CustomName"), regs) : null;
        paused = tag.getBoolean("Paused");
    }

    // Detached loot snapshots and item tooltips can still hold the three vanilla fuel items.
    private static HolderLookup.Provider vanillaRegistries() {
        return RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY);
    }
    private HolderLookup.Provider registries() {
        return level != null ? level.registryAccess() : vanillaRegistries();
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (customName != null) builder.set(DataComponents.CUSTOM_NAME, customName);
        if (!store.empty()) builder.set(FanModuleContent.CARGO.get(), CustomData.of(store.save(registries())));
    }
    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        customName = input.get(DataComponents.CUSTOM_NAME);
        var cargo = input.get(FanModuleContent.CARGO.get());
        if (cargo != null) store.load(cargo.copyTag(), registries());
        if (level instanceof ServerLevel) changed();
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider regs) {
        var tag = saveWithoutMetadata(regs);
        tag.putBoolean("Paused", paused);
        return tag;
    }
    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
