package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Test-only shaft load trial (#681). The fixture supplies already-paid steam, measured in mB. */
@EventBusSubscriber(modid = "coppermine", bus = EventBusSubscriber.Bus.MOD)
public final class SteamTrialDrive extends KineticBlock implements IBE<SteamTrialDrive.Drive> {
    private static SteamTrialDrive block;
    private static BlockEntityType<Drive> driveType;

    private SteamTrialDrive() { super(Properties.of().noLootTable()); }

    @SubscribeEvent
    public static void register(RegisterEvent event) {
        var id = Copperline.id("qa_steam_trial_drive");
        event.register(Registries.BLOCK, id, () -> block = new SteamTrialDrive());
        event.register(Registries.BLOCK_ENTITY_TYPE, id,
                () -> driveType = BlockEntityType.Builder.of(Drive::new, block).build(null));
    }

    static Drive place(ServerLevel level, BlockPos pos) {
        if (!level.setBlockAndUpdate(pos, block.defaultBlockState()) || !(level.getBlockEntity(pos) instanceof Drive drive))
            throw new IllegalStateException("Could not place a fresh steam trial drive at " + pos);
        return drive;
    }

    @Override public Direction.Axis getRotationAxis(BlockState state) { return Direction.Axis.Z; }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face.getAxis() == Direction.Axis.Z;
    }
    @Override public Class<Drive> getBlockEntityClass() { return Drive.class; }
    @Override public BlockEntityType<Drive> getBlockEntityType() { return driveType; }

    static final class Drive extends GeneratingKineticBlockEntity {
        private static final int CAPACITY = 8_000, PER_TICK = 20, RPM = 64;
        private static final int AUTO_VENT = -1;
        private static final String PREPAID = "QAQuarryPrepaid";
        private int remaining, spent, exhaust;
        private int exhaustCapacity = AUTO_VENT;
        private boolean armed, turning;
        private long lastTick = Long.MIN_VALUE;
        private SteamCheckpoint checkpoint;

        private Drive(BlockPos pos, BlockState state) { super(driveType, pos, state); }

        private boolean live() {
            return level instanceof ServerLevel server && !isRemoved() && server.hasChunkAt(worldPosition)
                    && server.getBlockEntity(worldPosition) == this;
        }

        SteamCheckpoint commission(InsulatedThermalCellEntity cell) {
            if (!live() || checkpoint != null || armed || turning || remaining != 0 || spent != 0
                    || exhaustCapacity != AUTO_VENT) throw new IllegalStateException("Expected a fresh drive");
            checkpoint = SteamCheckpoint.purchase(this, cell);
            exhaustCapacity = PER_TICK;
            recordPayment();
            return checkpoint;
        }

        SteamCheckpoint checkpoint() { return checkpoint; }
        boolean accepts(SteamQuarryTransfer path) { return checkpoint == null || checkpoint.owns(path); }
        private boolean connected() { return checkpoint == null || checkpoint.live(); }
        void recordPayment() { if (checkpoint != null) checkpoint.record(); }

        int room() { return live() && connected() ? CAPACITY - remaining : 0; }

        int fill(int mB) {
            if (mB <= 0 || (checkpoint != null && !checkpoint.receiving())) return 0;
            int accepted = Math.min(mB, room());
            remaining += accepted;
            return accepted;
        }

        int remaining() { return remaining; }
        int spent() { return spent; }
        int exhaust() { return exhaust; }
        int vented() { return spent - exhaust; }

        // Warmup vents freely. Once connected, a full receiver must stop the shaft.
        void capture(int capacity) {
            if (!live()) return;
            if (capacity < 0) throw new IllegalArgumentException("Negative exhaust capacity");
            if (exhaustCapacity != AUTO_VENT) throw new IllegalStateException("Receiver already connected");
            exhaustCapacity = capacity;
        }

        int vent(int mB) {
            if (mB <= 0 || !live() || !connected()) return 0;
            int released = Math.min(mB, exhaust);
            exhaust -= released;
            if (released > 0) recordPayment();
            return released;
        }

        void arm(boolean enabled) {
            if (!live()) return;
            armed = enabled && connected();
            if (!armed) turn(false);
        }

        boolean stopped() { return !armed && !turning; }
        boolean release() { return checkpoint != null && checkpoint.release(); }

        @Override public void tick() {
            super.tick();
            if (!live() || lastTick == level.getGameTime()) return;
            lastTick = level.getGameTime();
            if (armed && !connected()) armed = false;
            boolean bounded = exhaustCapacity != AUTO_VENT;
            boolean paid = armed && remaining >= PER_TICK && spent <= Integer.MAX_VALUE - PER_TICK
                    && (!bounded || exhaustCapacity - exhaust >= PER_TICK);
            if (paid) {
                remaining -= PER_TICK;
                spent += PER_TICK;
                if (bounded) exhaust += PER_TICK;
                recordPayment();
            }
            // The last complete payment buys this tick. A partial balance waits for a refill.
            turn(paid);
        }

        private void turn(boolean next) {
            if (turning == next) return;
            turning = next;
            updateGeneratedRotation();
        }

        @Override public float getGeneratedSpeed() { return turning ? RPM : 0; }
        @Override public float calculateAddedStressCapacity() { return lastCapacityProvided = 16_384f / RPM; }

        @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
            super.write(tag, registries, packet);
            if (!packet && checkpoint != null) {
                tag.putBoolean(PREPAID, true);
                tag.put(SteamCheckpoint.KEY, checkpoint.save(lastTick));
            }
        }

        @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
            var saved = !packet && tag.contains(SteamCheckpoint.KEY) ? tag.getCompound(SteamCheckpoint.KEY) : null;
            if (!packet && ((saved != null) != tag.getBoolean(PREPAID) || (checkpoint != null && saved == null)))
                throw new IllegalArgumentException("Missing prepaid trial data");
            var restored = saved == null ? null : SteamCheckpoint.restore(this, saved);
            super.read(tag, registries, packet);
            if (packet) return;
            // Ordinary trials still last one placement. The opt-in trial restores no motion.
            clearKineticInformation();
            armed = turning = false;
            remaining = spent = exhaust = 0;
            exhaustCapacity = AUTO_VENT;
            lastTick = Long.MIN_VALUE;
            checkpoint = restored;
            if (checkpoint != null) {
                remaining = saved.getInt("Inlet");
                spent = saved.getInt("Spent");
                exhaust = saved.getInt("Exhaust");
                exhaustCapacity = PER_TICK;
                lastTick = saved.getLong("LastTick");
            }
        }
    }
}
