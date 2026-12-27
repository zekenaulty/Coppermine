package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/**
 * A Cobble Crucible's drill and a heat source sealed in one block: it drills stone and melts it into lava.
 * <p>
 * Both halves keep their own pace, and the shaft drives both. The drill makes one stone per {@link CrucibleCore#workRequired()}
 * of RPM-ticks, exactly as the Cobble Crucible it was built from. The melt makes {@link #lavaPerStone} mB of lava per
 * stone for {@link #meltWork} of RPM-ticks times the heat source's {@link #heatFactor}. The slower of the two sets the
 * output, so a faster shaft, a hotter source and a softer stone (a Nether core) all raise it.
 * <p>
 * At 64 RPM over a Solar Hearth a plain well gives one bucket every 512 ticks; the Stone Crucible's wood fire takes 1200.
 * Lava drains from any side (Create pipes, buckets, tanks) and is pushed into a fluid handler underneath.
 */
public final class LavaWellEntity extends KineticBlockEntity {
    public static final int TANK = 4000, STONE_BUFFER = 16, MELT_WORK = 4096, PUSH_COOLDOWN = 10, PUSH_AMOUNT = 1000;
    public static final String DEFAULT_HEAT = "coppermine:solar_hearth";
    /** Melt speed of each heat source that can be built into a well, relative to a Solar Hearth. */
    public static final Map<String, Integer> HEAT = Map.of(
            "create:blaze_burner", 1, "coppermine:solar_hearth", 1, "coppermine:concentrated_solar_hearth", 2,
            "coppermine:radiant_solar_hearth", 4, "coppermine:master_solar_hearth", 8);

    private CrucibleCore core = CrucibleCore.NONE;
    private String heat = DEFAULT_HEAT;
    private int stone, lava, drill, melt, pushCooldown, lastSyncedLava = -1;
    private final Tank tank = new Tank();
    private boolean delivering;

    public LavaWellEntity(BlockPos pos, BlockState state) {
        super(FirstLavaContent.LAVA_WELL_ENTITY.get(), pos, state);
    }

    /** Lava from one stone of this core: obsidian holds twice as much. */
    public static int lavaPerStone(CrucibleCore core) { return core == CrucibleCore.OBSIDIAN ? 250 : 125; }
    /** RPM-ticks to melt one stone at heat 1: netherrack melts readily, deepslate and obsidian slowly. */
    public static int meltWork(CrucibleCore core) {
        return switch (core) { case NETHER -> MELT_WORK / 2; case DEEPSLATE -> MELT_WORK * 3 / 2; case OBSIDIAN -> MELT_WORK * 2; default -> MELT_WORK; };
    }
    public static int heatFactor(String heat) { return HEAT.getOrDefault(heat, 1); }
    /** Ticks per bucket at {@code rpm}: the slower of drilling and melting the stone that bucket takes. */
    public static double ticksPerBucket(CrucibleCore core, String heat, int rpm) {
        if (rpm <= 0) return Double.POSITIVE_INFINITY;
        double stones = 1000.0 / lavaPerStone(core);
        double perStone = Math.max((double) core.workRequired() / rpm, (double) meltWork(core) / (rpm * heatFactor(heat)));
        return stones * perStone;
    }

    @Override
    public float calculateStressApplied() {
        double impact = BlockStressValues.getImpact(AllBlocks.MECHANICAL_DRILL.get());
        return lastStressApplied = (float) (2 * (impact > 0 ? impact : 4.0)); // the drill and the melt pump
    }

    public CrucibleCore core() { return core; }
    public String heat() { return heat; }
    public int lava() { return lava; }
    public int stone() { return stone; }
    public IFluidHandler tank() { return tank; }
    boolean delivering() { return delivering; }
    public boolean isPaused() { return level != null && level.hasNeighborSignal(worldPosition); }
    Component heatName() {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(heat));
        return new ItemStack(item).getHoverName();
    }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide) return;
        boolean paused = isPaused();
        if (!paused && --pushCooldown <= 0) { pushCooldown = PUSH_COOLDOWN; pushDown(); }
        int speed = Math.round(Math.abs(getSpeed()));
        if (paused || speed <= 0 || isOverStressed()) { setActive(false); sync(); return; }
        boolean working = false;
        if (stone < STONE_BUFFER) {
            drill += speed; working = true;
            int goal = core.workRequired();
            while (drill >= goal && stone < STONE_BUFFER) { drill -= goal; stone++; }
            if (stone >= STONE_BUFFER) drill = 0;
        }
        int yield = lavaPerStone(core), goal = meltWork(core);
        if (stone > 0 && lava + yield <= TANK) {
            melt += speed * heatFactor(heat); working = true;
            while (melt >= goal && stone > 0 && lava + yield <= TANK) { melt -= goal; stone--; lava += yield; }
        }
        if (lava + yield > TANK) melt = 0;
        setActive(working);
        setChanged();
        sync();
    }

    private void pushDown() {
        if (lava <= 0) return;
        var below = worldPosition.below();
        if (!level.hasChunkAt(below)) return;
        var target = level.getCapability(Capabilities.FluidHandler.BLOCK, below, Direction.UP);
        if (target == null) return;
        tank.deliverTo(new FluidStack(Fluids.LAVA, Math.min(lava, PUSH_AMOUNT)), target);
    }

    private void setActive(boolean active) {
        var state = getBlockState();
        if (state.hasProperty(LavaWellBlock.ACTIVE) && state.getValue(LavaWellBlock.ACTIVE) != active)
            level.setBlock(worldPosition, state.setValue(LavaWellBlock.ACTIVE, active), 3);
    }

    private void sync() {
        if (lava / 125 != lastSyncedLava) {
            lastSyncedLava = lava / 125;
            sendData();
            level.updateNeighbourForOutputSignal(worldPosition, getBlockState().getBlock());
        }
    }

    public int analogSignal() { return lava <= 0 ? 0 : 1 + 14 * lava / TANK; }

    boolean exchangeCore(ServerPlayer player, InteractionHand hand, boolean remove) {
        if (isRemoved() || player.level() != level || !player.canInteractWithBlock(worldPosition, 0)
                || !IntegrationContent.mayModify(player, worldPosition, hand)) return false;
        ItemStack held = player.getItemInHand(hand);
        CrucibleCore incoming = remove ? CrucibleCore.NONE : CrucibleCore.of(held);
        if (remove ? core == CrucibleCore.NONE || !held.isEmpty() : incoming == CrucibleCore.NONE || held.getCount() != 1) return false;
        if (incoming == core) { player.displayClientMessage(Component.translatable("message.coppermine.lava_well.same_core"), true); return true; }
        ItemStack returned = core.coreStack();
        core = incoming;
        drill = 0; melt = 0; stone = 0; // the old stone bed is cleared with the old core
        player.setItemInHand(hand, returned);
        setChanged(); sendData();
        level.playSound(null, worldPosition, remove ? SoundEvents.ANVIL_STEP : SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, .45f, remove ? 1.1f : 1.25f);
        player.displayClientMessage(Component.translatable("message.coppermine.lava_well.core", new ItemStack(core.product()).getHoverName()), true);
        return true;
    }

    public Component status() {
        int rpm = Math.round(Math.abs(getSpeed()));
        String condition = isPaused() ? "paused" : isOverStressed() ? "overstressed" : rpm == 0 ? "stopped"
                : lava + lavaPerStone(core) > TANK ? "full" : "working";
        return Component.translatable("message.coppermine.lava_well.status", new ItemStack(core.product()).getHoverName(), heatName(), rpm,
                stone, STONE_BUFFER, lava, TANK, Component.translatable("message.coppermine.lava_well." + condition));
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        super.addToGoggleTooltip(tooltip, isPlayerSneaking);
        tooltip.add(Component.literal("    ").append(Component.translatable("goggles.coppermine.lava_well.source", new ItemStack(core.product()).getHoverName(), heatName())).withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    ").append(Component.translatable("goggles.coppermine.lava_well.stored", stone, STONE_BUFFER, lava, TANK)).withStyle(ChatFormatting.GOLD));
        int rpm = Math.round(Math.abs(getSpeed()));
        if (rpm > 0) tooltip.add(Component.literal("    ").append(Component.translatable("goggles.coppermine.lava_well.rate",
                String.format(java.util.Locale.ROOT, "%.1f", ticksPerBucket(core, heat, rpm) / 20))).withStyle(ChatFormatting.AQUA));
        return true;
    }

    private CompoundTag payload() {
        var tag = new CompoundTag();
        if (core != CrucibleCore.NONE) tag.putString("Core", core.getSerializedName());
        if (!heat.equals(DEFAULT_HEAT)) tag.putString("Heat", heat);
        if (lava > 0) tag.putInt("Lava", lava);
        if (stone > 0) tag.putInt("Stone", stone);
        if (drill > 0) tag.putInt("Drill", drill);
        if (melt > 0) tag.putInt("Melt", melt);
        return tag;
    }

    private void restore(CompoundTag tag) {
        core = CrucibleCore.fromName(tag.getString("Core"));
        heat = HEAT.containsKey(tag.getString("Heat")) ? tag.getString("Heat") : DEFAULT_HEAT;
        lava = Mth.clamp(tag.getInt("Lava"), 0, TANK);
        stone = Mth.clamp(tag.getInt("Stone"), 0, STONE_BUFFER);
        drill = Math.max(0, tag.getInt("Drill"));
        melt = Math.max(0, tag.getInt("Melt"));
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        super.write(tag, regs, packet);
        tag.put("LavaWell", payload());
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        super.read(tag, regs, packet);
        restore(tag.getCompound("LavaWell"));
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        var data = payload();
        if (!data.isEmpty()) builder.set(FanModuleContent.CARGO.get(), CustomData.of(data));
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var data = input.get(FanModuleContent.CARGO.get());
        if (data != null) { restore(data.copyTag()); setChanged(); }
    }

    /** Drain-only lava tank. Fill is refused, so a pipe cannot push lava (or anything else) back in. */
    private final class Tank implements ConduitFluidOutlet {
        private boolean available() {
            return !delivering && !isRemoved() && level != null && level.hasChunkAt(worldPosition)
                    && level.getBlockEntity(worldPosition) == LavaWellEntity.this;
        }

        private boolean matches(FluidStack request) {
            return !request.isEmpty() && FluidStack.isSameFluidSameComponents(request, new FluidStack(Fluids.LAVA, 1));
        }

        @Override public int deliverTo(FluidStack request, IFluidHandler receiver) {
            if (!available() || level.isClientSide || !matches(request) || request.getAmount() > lava) return 0;
            // Lock the whole outlet, including the downward push, through the resulting comparator update.
            delivering = true;
            try {
                int amount = request.getAmount();
                int filled = Mth.clamp(receiver.fill(request.copy(), FluidAction.EXECUTE), 0, amount);
                if (filled > 0) {
                    lava -= filled;
                    setChanged();
                    sync();
                }
                return filled;
            } finally {
                delivering = false;
            }
        }

        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int t) { return t == 0 && lava > 0 ? new FluidStack(Fluids.LAVA, lava) : FluidStack.EMPTY; }
        @Override public int getTankCapacity(int t) { return t == 0 ? TANK : 0; }
        @Override public boolean isFluidValid(int t, FluidStack s) { return t == 0 && s.is(Fluids.LAVA); }
        @Override public int fill(FluidStack s, FluidAction a) { return 0; }
        @Override public FluidStack drain(FluidStack s, FluidAction a) {
            return matches(s) ? drain(s.getAmount(), a) : FluidStack.EMPTY;
        }
        @Override public FluidStack drain(int amount, FluidAction a) {
            int n = Math.min(amount, lava);
            if (n <= 0 || !available()) return FluidStack.EMPTY;
            if (a.execute()) { lava -= n; setChanged(); sync(); }
            return new FluidStack(Fluids.LAVA, n);
        }
    }
}
