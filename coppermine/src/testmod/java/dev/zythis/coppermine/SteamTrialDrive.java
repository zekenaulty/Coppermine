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
        private int remaining, spent;
        private boolean armed, turning;
        private long lastTick = Long.MIN_VALUE;

        private Drive(BlockPos pos, BlockState state) { super(driveType, pos, state); }

        private boolean live() {
            return level instanceof ServerLevel server && !isRemoved() && server.hasChunkAt(worldPosition)
                    && server.getBlockEntity(worldPosition) == this;
        }

        int fill(int mB) {
            if (mB <= 0 || !live()) return 0;
            int accepted = Math.min(mB, CAPACITY - remaining);
            remaining += accepted;
            return accepted;
        }

        int remaining() { return remaining; }
        int spent() { return spent; }

        void arm(boolean enabled) {
            if (!live()) return;
            armed = enabled;
            if (!enabled) turn(false);
        }

        @Override public void tick() {
            super.tick();
            if (!live() || lastTick == level.getGameTime()) return;
            lastTick = level.getGameTime();
            boolean paid = armed && remaining >= PER_TICK;
            if (paid) {
                remaining -= PER_TICK;
                spent += PER_TICK;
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

        @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
            super.read(tag, registries, packet);
            if (packet) return;
            // A trial lasts one placement. Never restore Create's saved speed without a paid tick.
            clearKineticInformation();
            armed = turning = false;
            remaining = spent = 0;
        }
    }
}
