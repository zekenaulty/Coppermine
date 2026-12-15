package dev.mycraft.copperline;

import com.simibubi.create.content.kinetics.base.GeneratingKineticBlockEntity;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * Makes FE every tick into a small buffer and pushes it into the network every {@link FeNetwork#STEP} ticks.
 * While it makes power it also turns its bottom shaft at {@link #RPM}, with {@link #SU_PER_FE} SU of capacity
 * for every FE/t, the same ratio as a water dynamo. Solar capacity follows the sun in eighths, so a passing
 * cloud does not rebuild the kinetic network every tick.
 */
public final class PowerGeneratorEntity extends GeneratingKineticBlockEntity {
    public static final int RPM = 32, SU_PER_FE = 32;
    private int energy;
    private int lastOutput;
    private int rotationSu;

    public PowerGeneratorEntity(BlockPos pos, BlockState state) {
        super(PowerContent.GENERATOR_ENTITY.get(), pos, state);
    }

    private PowerGeneratorBlock block() {
        return (PowerGeneratorBlock) getBlockState().getBlock();
    }
    public int buffer() { return Math.max(1000, block().fePerTick * FeNetwork.STEP * 4); }
    public int energy() { return energy; }
    public int lastOutput() { return lastOutput; }
    public int rotationSu() { return rotationSu; }

    @Override
    public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server)) return;
        var pos = worldPosition;
        int made = block().output(level, pos);
        energy = Math.min(buffer(), energy + made);
        if ((level.getGameTime() + pos.asLong()) % FeNetwork.STEP == 0 && energy > 0)
            energy -= FeNetwork.push(server, pos, energy, false);
        if (made != lastOutput) {
            boolean sync = (made > 0) != (lastOutput > 0) || level.getGameTime() % 20 == 0;
            lastOutput = made;
            setChanged();
            if (sync) sendData();
        }
        var state = getBlockState();
        boolean lit = made > 0;
        if (state.getValue(PowerGeneratorBlock.LIT) != lit) level.setBlock(pos, state.setValue(PowerGeneratorBlock.LIT, lit), Block.UPDATE_ALL);
        if (level.getGameTime() % 20 == 0 || (rotationSu > 0) != lit) updateRotation(made);
    }

    private void updateRotation(int made) {
        int max = block().fePerTick;
        // Eighths of full output, rounded up so a weak sun still turns the shaft.
        int eighths = made <= 0 ? 0 : Math.max(1, Math.round(8f * made / max));
        int su = eighths * max * SU_PER_FE / 8;
        if (su == rotationSu) return;
        rotationSu = su;
        updateGeneratedRotation();
        setChanged();
    }

    @Override public float getGeneratedSpeed() { return rotationSu > 0 ? RPM : 0; }

    @Override
    public float calculateAddedStressCapacity() {
        // Create multiplies this by the generated speed.
        return lastCapacityProvided = (rotationSu > 0 ? rotationSu : block().fePerTick * SU_PER_FE) / (float) RPM;
    }

    /** Foreign cables may also draw from the buffer. */
    public final IEnergyStorage port = new IEnergyStorage() {
        @Override public int receiveEnergy(int max, boolean simulate) { return 0; }
        @Override public int extractEnergy(int max, boolean simulate) {
            int n = Math.min(max, energy);
            if (!simulate && n > 0) { energy -= n; setChanged(); }
            return n;
        }
        @Override public int getEnergyStored() { return energy; }
        @Override public int getMaxEnergyStored() { return buffer(); }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    };

    public Component status() {
        var b = block();
        String where = b.glowstone ? "glowstone core, day and night" : SolarThermalNetwork.panelSeesSky(level, worldPosition) ? "open sky" : "no sky above";
        return Component.literal(getBlockState().getBlock().getName().getString() + " • " + lastOutput + " / " + b.fePerTick + " FE/t • "
                + rotationSu + " SU at " + RPM + " RPM • " + where);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        super.addToGoggleTooltip(tooltip, sneaking);
        var b = block();
        tooltip.add(Component.literal("    Output: " + lastOutput + " / " + b.fePerTick + " FE/t")
                .withStyle(lastOutput > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        if (!b.glowstone && lastOutput == 0)
            tooltip.add(Component.literal("    Needs open sky and daylight").withStyle(ChatFormatting.GRAY));
        return true;
    }

    @Override protected void write(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        super.write(tag, regs, packet);
        if (energy > 0) tag.putInt("Energy", energy);
        if (lastOutput > 0) tag.putInt("Output", lastOutput);
        if (rotationSu > 0) tag.putInt("RotationSu", rotationSu);
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider regs, boolean packet) {
        energy = Math.max(0, tag.getInt("Energy"));
        lastOutput = tag.getInt("Output");
        rotationSu = Math.max(0, tag.getInt("RotationSu"));
        super.read(tag, regs, packet);
    }
}
