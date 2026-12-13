package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.EnumMap;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemHandlerHelper;

/**
 * Enclosed stone spring driven by one Mechanical Drill (4 SU/RPM) over sealed lava and water pockets,
 * buffered by a 27-slot barrel and discharged downward by an integrated hopper/chute.
 * Swappable CrucibleCore upgrades shift production between Cobblestone, Cobbled Deepslate, Netherrack, and Obsidian.
 */
public final class CobbleCrucibleEntity extends KineticBlockEntity {
    public static final int SLOTS = 27;
    public static final int CAPACITY = SLOTS * 64;
    public static final int WORK_PER_COBBLE = 2048;
    public static final int TRANSFER_COOLDOWN = 8;

    private final NonNullList<ItemStack> barrel = NonNullList.withSize(SLOTS, ItemStack.EMPTY);
    private final EnumMap<Direction, Port> ports = new EnumMap<>(Direction.class);
    private final Port unsidedPort = new Port(null);
    private final Container containerView = new BarrelView();
    private CrucibleCore core = CrucibleCore.NONE;
    private int drillProgress;
    private int pushCooldown;
    private int lastSyncedCount = -1;

    public CobbleCrucibleEntity(BlockPos pos, BlockState state) {
        super(FirstLavaContent.COBBLE_CRUCIBLE_ENTITY.get(), pos, state);
        if (state.hasProperty(CobbleCrucibleBlock.CORE)) {
            core = state.getValue(CobbleCrucibleBlock.CORE);
        }
        for (Direction d : Direction.values()) ports.put(d, new Port(d));
    }

    @Override
    public float calculateStressApplied() {
        double impact = BlockStressValues.getImpact(AllBlocks.MECHANICAL_DRILL.get());
        return lastStressApplied = (float) (impact > 0 ? impact : 4.0);
    }

    public CrucibleCore installedCore() {
        return core;
    }

    public Item targetProduct() {
        return core.product();
    }

    public int workRequired() {
        return core.workRequired();
    }

    public Component menuTitle() {
        return core == CrucibleCore.NONE
                ? Component.translatable("block.mycraft.cobble_crucible")
                : Component.literal("Cobble Crucible · ").append(new ItemStack(targetProduct()).getHoverName());
    }

    public boolean isPaused() {
        return level != null && level.hasNeighborSignal(worldPosition);
    }

    public int drillProgress() {
        return drillProgress;
    }

    public int totalCobble() {
        int total = 0;
        for (ItemStack s : barrel) if (!s.isEmpty()) total += s.getCount();
        return total;
    }

    public int countProduct(Item item) {
        int total = 0;
        for (ItemStack s : barrel) if (s.is(item)) total += s.getCount();
        return total;
    }

    public Container barrelContainer() {
        return containerView;
    }

    public int analogSignal() {
        return AbstractContainerMenu.getRedstoneSignalFromContainer(containerView);
    }

    private boolean live() {
        return !isRemoved() && level != null
                && level.getChunkSource().getChunkNow(worldPosition.getX() >> 4, worldPosition.getZ() >> 4) != null
                && level.getBlockEntity(worldPosition) == this;
    }

    public IItemHandler itemPort(Direction side) {
        if (side == null) return unsidedPort;
        if (side.getAxis() == getBlockState().getValue(CobbleCrucibleBlock.FACING).getClockWise().getAxis()) {
            return null; // Side bearings are reserved for Create shafts.
        }
        return ports.get(side);
    }

    void syncCoreBlockState() {
        if (level == null || level.isClientSide || isRemoved()) return;
        var state = getBlockState();
        if (state.hasProperty(CobbleCrucibleBlock.CORE) && state.getValue(CobbleCrucibleBlock.CORE) != core) {
            level.setBlock(worldPosition, state.setValue(CobbleCrucibleBlock.CORE, core),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
    }

    boolean exchangeCore(ServerPlayer player, InteractionHand hand, boolean remove) {
        if (!live() || player.level() != level || !player.canInteractWithBlock(worldPosition, 0)
                || !IntegrationContent.mayModify(player, worldPosition, hand)) {
            return false;
        }
        ItemStack held = player.getItemInHand(hand);
        if (remove) {
            if (!player.isShiftKeyDown() || !player.getMainHandItem().isEmpty()
                    || !player.getOffhandItem().isEmpty() || core == CrucibleCore.NONE) {
                return false;
            }
        } else {
            CrucibleCore incoming = CrucibleCore.of(held);
            if (player.isShiftKeyDown() || held.getCount() != 1 || incoming == CrucibleCore.NONE) {
                return false;
            }
            if (incoming == core) {
                player.displayClientMessage(Component.literal("That crucible core is already fitted."), true);
                return true;
            }
        }

        CrucibleCore previous = core;
        ItemStack returned = previous.coreStack();
        core = remove ? CrucibleCore.NONE : CrucibleCore.of(held);
        drillProgress = 0;
        player.setItemInHand(hand, returned);
        syncCoreBlockState();
        setChanged();
        sendData();
        level.playSound(null, worldPosition,
                remove ? SoundEvents.ANVIL_STEP : SoundEvents.ANVIL_PLACE,
                SoundSource.BLOCKS, 0.45f, remove ? 1.1f : 1.25f);

        if (!remove && !player.getAbilities().instabuild && !player.isSpectator()) {
            if (!Copperline.has(player, FirstLavaContent.FITTED_CRUCIBLE_CORE)) {
                Copperline.record(player, FirstLavaContent.FITTED_CRUCIBLE_CORE);
            }
            if (previous == CrucibleCore.NONE) {
                BuilderSkill.onWorkshopUpgrade(player, worldPosition, 8);
            }
        }

        String msg = remove
                ? "Removed " + returned.getHoverName().getString() + " · Crucible returned to Cobblestone."
                : "Fitted " + core.coreStack().getHoverName().getString() + " · Crucible now drills "
                        + new ItemStack(targetProduct()).getHoverName().getString() + ".";
        player.displayClientMessage(Component.literal(msg), true);
        return true;
    }

    public void setActive(boolean active) {
        if (level == null || level.isClientSide || isRemoved()) return;
        var state = getBlockState();
        if (state.hasProperty(CobbleCrucibleBlock.ACTIVE) && state.getValue(CobbleCrucibleBlock.ACTIVE) != active) {
            level.setBlock(worldPosition, state.setValue(CobbleCrucibleBlock.ACTIVE, active), 3);
        }
    }

    private boolean hasRoomForTarget() {
        Item target = targetProduct();
        for (ItemStack s : barrel) {
            if (s.isEmpty()) return true;
            if (s.is(target) && s.getCount() < s.getMaxStackSize()) return true;
        }
        return false;
    }

    private boolean storeProduct(Item productItem, int count) {
        int remaining = count;
        for (int phase = 0; phase <= 1 && remaining > 0; phase++) {
            for (int i = 0; i < SLOTS && remaining > 0; i++) {
                ItemStack s = barrel.get(i);
                if (phase == 0) {
                    if (!s.isEmpty() && s.is(productItem) && s.getCount() < s.getMaxStackSize()) {
                        int add = Math.min(remaining, s.getMaxStackSize() - s.getCount());
                        s.grow(add);
                        remaining -= add;
                    }
                } else if (s.isEmpty()) {
                    int add = Math.min(remaining, 64);
                    barrel.set(i, new ItemStack(productItem, add));
                    remaining -= add;
                }
            }
        }
        if (remaining != count) {
            onBarrelChanged();
            return true;
        }
        return false;
    }

    private ItemStack extractSlot(int slot, int amount, boolean simulate) {
        if (slot < 0 || slot >= SLOTS || amount <= 0 || !live()) return ItemStack.EMPTY;
        ItemStack cur = barrel.get(slot);
        if (cur.isEmpty()) return ItemStack.EMPTY;
        int take = Math.min(amount, cur.getCount());
        ItemStack out = cur.copyWithCount(take);
        if (!simulate) {
            cur.shrink(take);
            if (cur.isEmpty()) barrel.set(slot, ItemStack.EMPTY);
            onBarrelChanged();
        }
        return out;
    }

    private void onBarrelChanged() {
        setChanged();
        if (level != null && !level.isClientSide) {
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
            syncCountIfChanged();
        }
    }

    private void syncCountIfChanged() {
        int total = totalCobble();
        if (total != lastSyncedCount) {
            lastSyncedCount = total;
            sendData();
        }
    }

    private void pushDownward() {
        if (level == null || level.isClientSide) return;
        BlockPos belowPos = worldPosition.below();
        if (level.isOutsideBuildHeight(belowPos) || !level.hasChunkAt(belowPos)) return;
        IItemHandler target = level.getCapability(Capabilities.ItemHandler.BLOCK, belowPos, Direction.UP);
        if (target == null) return;
        // Drain any older off-grade stone first, then current product, without blocking on an unaccepted stack.
        Item currentItem = targetProduct();
        for (int pass = 0; pass < 2; pass++) {
            for (int i = 0; i < SLOTS; i++) {
                ItemStack s = barrel.get(i);
                if (s.isEmpty()) continue;
                boolean matchesCurrent = s.is(currentItem);
                if ((pass == 0) == matchesCurrent) continue;
                ItemStack single = s.copyWithCount(1);
                if (ItemHandlerHelper.insertItemStacked(target, single, true).isEmpty()) {
                    ItemStack rem = ItemHandlerHelper.insertItemStacked(target, single, false);
                    if (rem.isEmpty()) {
                        s.shrink(1);
                        if (s.isEmpty()) barrel.set(i, ItemStack.EMPTY);
                        onBarrelChanged();
                        return;
                    }
                }
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        syncCoreBlockState();

        boolean paused = isPaused();
        if (!paused) {
            if (pushCooldown > 0) pushCooldown--;
            if (pushCooldown <= 0 && totalCobble() > 0) {
                pushCooldown = TRANSFER_COOLDOWN;
                pushDownward();
            }
        }

        int speed = Math.round(Math.abs(getSpeed()));
        boolean room = hasRoomForTarget();
        if (paused || speed <= 0 || !room || isOverStressed()) {
            setActive(false);
            syncCountIfChanged();
            return;
        }

        setActive(true);
        int goal = workRequired();
        Item product = targetProduct();
        drillProgress += speed;
        while (drillProgress >= goal && hasRoomForTarget()) {
            drillProgress -= goal;
            storeProduct(product, 1);
            if (product == net.minecraft.world.item.Items.COBBLESTONE) VillageSchematics.produced(this, "quarry", 1);
        }
        if (!hasRoomForTarget()) {
            drillProgress = 0;
            setActive(false);
        }
        setChanged();
        syncCountIfChanged();
    }

    public Component status() {
        float rpm = Math.abs(getSpeed());
        int su = Math.round(Math.abs(getTheoreticalSpeed()) * calculateStressApplied());
        int stored = totalCobble();
        String rockName = new ItemStack(targetProduct()).getHoverName().getString();
        String condition = isPaused() ? "paused by redstone"
                : isOverStressed() ? "shaft overstressed"
                : rpm == 0 ? "shaft stopped"
                : !hasRoomForTarget() ? "barrel full"
                : "drilling";
        return Component.literal("Cobble Crucible [" + rockName + "] • " + (int) rpm + " RPM • " + su + " SU • "
                + stored + "/" + CAPACITY + " stored • " + condition);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        tooltip.add(status());
        return true;
    }

    private CompoundTag payload(HolderLookup.Provider regs) {
        var tag = new CompoundTag();
        ContainerHelper.saveAllItems(tag, barrel, false, regs);
        if (core != CrucibleCore.NONE) tag.putString("Core", core.getSerializedName());
        if (drillProgress > 0) tag.putInt("DrillProgress", drillProgress);
        return tag;
    }

    private void restore(CompoundTag tag, HolderLookup.Provider regs) {
        barrel.clear();
        ContainerHelper.loadAllItems(tag, barrel, regs);
        for (int i = 0; i < SLOTS; i++) {
            ItemStack s = barrel.get(i);
            if (!s.isEmpty() && !CrucibleCore.isValidProduct(s)) barrel.set(i, ItemStack.EMPTY);
        }
        core = CrucibleCore.fromName(tag.getString("Core"));
        drillProgress = Mth.clamp(tag.getInt("DrillProgress"), 0, Math.max(1, workRequired() - 1));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        super.write(tag, regs, packet);
        tag.put("CopperlineCrucible", payload(regs));
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        super.read(tag, regs, packet);
        restore(tag.getCompound("CopperlineCrucible"), regs);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        if (level == null) return;
        var data = payload(level.registryAccess());
        if (!data.isEmpty()) builder.set(FanModuleContent.CARGO.get(), CustomData.of(data));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(FanModuleContent.CARGO.get());
        if (data != null && level != null) {
            restore(data.copyTag(), level.registryAccess());
            syncCoreBlockState();
            setChanged();
        }
    }

    private final class Port implements IItemHandler {
        private final Direction side;
        Port(Direction side) { this.side = side; }
        @Override public int getSlots() { return live() && itemPort(side) == this ? SLOTS : 0; }
        @Override public ItemStack getStackInSlot(int slot) {
            return slot >= 0 && slot < getSlots() ? barrel.get(slot).copy() : ItemStack.EMPTY;
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return side != null && itemPort(side) != this ? ItemStack.EMPTY : extractSlot(slot, amount, simulate);
        }
        @Override public int getSlotLimit(int slot) { return slot >= 0 && slot < getSlots() ? 64 : 0; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return false; }
    }

    private final class BarrelView implements Container {
        private int viewers;
        @Override public int getContainerSize() { return SLOTS; }
        @Override public boolean isEmpty() { return totalCobble() == 0; }
        @Override public ItemStack getItem(int slot) { return slot >= 0 && slot < SLOTS ? barrel.get(slot) : ItemStack.EMPTY; }
        @Override public ItemStack removeItem(int slot, int amount) {
            if (slot < 0 || slot >= SLOTS || amount <= 0) return ItemStack.EMPTY;
            ItemStack out = ContainerHelper.removeItem(barrel, slot, amount);
            if (!out.isEmpty()) onBarrelChanged();
            return out;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) {
            if (slot < 0 || slot >= SLOTS) return ItemStack.EMPTY;
            ItemStack out = ContainerHelper.takeItem(barrel, slot);
            if (!out.isEmpty()) onBarrelChanged();
            return out;
        }
        @Override public void setItem(int slot, ItemStack stack) {
            if (slot < 0 || slot >= SLOTS) return;
            if (!stack.isEmpty() && !CrucibleCore.isValidProduct(stack)) return;
            barrel.set(slot, stack);
            if (stack.getCount() > getMaxStackSize()) stack.setCount(getMaxStackSize());
            onBarrelChanged();
        }
        @Override public void setChanged() { onBarrelChanged(); }
        @Override public boolean stillValid(Player player) { return Container.stillValidBlockEntity(CobbleCrucibleEntity.this, player); }
        @Override public boolean canPlaceItem(int slot, ItemStack stack) { return false; }
        @Override public void clearContent() { barrel.clear(); onBarrelChanged(); }
        @Override public void startOpen(Player player) {
            if (!player.isSpectator() && level != null && !level.isClientSide && viewers++ == 0) {
                level.playSound(null, worldPosition, SoundEvents.BARREL_OPEN, SoundSource.BLOCKS, 0.5f, level.random.nextFloat() * 0.1f + 0.9f);
            }
        }
        @Override public void stopOpen(Player player) {
            if (!player.isSpectator() && level != null && !level.isClientSide && --viewers <= 0) {
                viewers = 0;
                level.playSound(null, worldPosition, SoundEvents.BARREL_CLOSE, SoundSource.BLOCKS, 0.5f, level.random.nextFloat() * 0.1f + 0.9f);
            }
        }
    }
}
