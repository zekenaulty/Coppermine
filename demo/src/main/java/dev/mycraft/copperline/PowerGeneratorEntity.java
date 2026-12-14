package dev.mycraft.copperline;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Makes FE every tick into a small buffer and pushes it into the network every {@link FeNetwork#STEP} ticks. */
public final class PowerGeneratorEntity extends BlockEntity implements IHaveGoggleInformation {
    private int energy;
    private int lastOutput;
    private int lastSynced = -1;

    public PowerGeneratorEntity(BlockPos pos, BlockState state) {
        super(PowerContent.GENERATOR_ENTITY.get(), pos, state);
    }

    private PowerGeneratorBlock block() {
        return (PowerGeneratorBlock) getBlockState().getBlock();
    }
    public int buffer() { return Math.max(1000, block().fePerTick * FeNetwork.STEP * 4); }
    public int energy() { return energy; }
    public int lastOutput() { return lastOutput; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, PowerGeneratorEntity be) {
        if (!(level instanceof ServerLevel server)) return;
        int made = be.block().output(level, pos);
        be.energy = Math.min(be.buffer(), be.energy + made);
        if ((level.getGameTime() + pos.asLong()) % FeNetwork.STEP == 0 && be.energy > 0) {
            be.energy -= FeNetwork.push(server, pos, be.energy, false);
        }
        if (made != be.lastOutput) {
            be.lastOutput = made;
            be.setChanged();
        }
        boolean lit = made > 0;
        if (state.getValue(PowerGeneratorBlock.LIT) != lit) level.setBlock(pos, state.setValue(PowerGeneratorBlock.LIT, lit), Block.UPDATE_ALL);
        if (be.lastSynced != made && level.getGameTime() % 20 == 0) {
            be.lastSynced = made;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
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
        return Component.literal(getBlockState().getBlock().getName().getString() + " • " + lastOutput + " / " + b.fePerTick + " FE/t • " + where);
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean sneaking) {
        var b = block();
        tooltip.add(Component.literal("    " + getBlockState().getBlock().getName().getString()).withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    Output: " + lastOutput + " / " + b.fePerTick + " FE/t")
                .withStyle(lastOutput > 0 ? ChatFormatting.GREEN : ChatFormatting.GRAY));
        if (!b.glowstone && lastOutput == 0)
            tooltip.add(Component.literal("    Needs open sky and daylight").withStyle(ChatFormatting.GRAY));
        return true;
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.saveAdditional(tag, regs);
        if (energy > 0) tag.putInt("Energy", energy);
        if (lastOutput > 0) tag.putInt("Output", lastOutput);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider regs) {
        super.loadAdditional(tag, regs);
        energy = Math.max(0, tag.getInt("Energy"));
        lastOutput = tag.getInt("Output");
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider regs) { return saveWithoutMetadata(regs); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
