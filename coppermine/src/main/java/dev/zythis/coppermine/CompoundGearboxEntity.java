package dev.zythis.coppermine;

import java.math.BigDecimal;
import java.util.List;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import com.simibubi.create.infrastructure.config.AllConfigs;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;

/** Uses Create's own propagation, speed limits and shared stress network. */
public final class CompoundGearboxEntity extends SplitShaftBlockEntity {
    public CompoundGearboxEntity(BlockPos pos, BlockState state) {
        super(CompoundGearboxContent.ENTITY.get(), pos, state);
    }

    public CompoundGearboxBlock gearbox() { return (CompoundGearboxBlock) getBlockState().getBlock(); }

    @Override
    public void tick() {
        super.tick();
        if (level == null || level.isClientSide || isRemoved()) return;
        // Native propagation checks attached neighbours. The final cog is also present inside
        // this housing when HIGH is unconnected, so it must obey the same limit on its own.
        float highSpeed = getTheoreticalSpeed() * getRotationSpeedModifier(gearbox().highSpeedFace(getBlockState()));
        if (Math.abs(highSpeed) > AllConfigs.server().kinetics.maxRotationSpeed.get())
            level.destroyBlock(worldPosition, true);
    }

    @Override
    public float getRotationSpeedModifier(Direction face) {
        var block = gearbox();
        if (face.getAxis() != block.getRotationAxis(getBlockState())) return 0;
        // An unattached split shaft initially adopts the speed of whichever end is driven.
        if (!hasSource()) return 1;
        var input = getSourceFacing();
        if (face == input) return 1;
        float direction = (block.stages() & 1) == 0 ? 1 : -1;
        return input == block.lowSpeedFace(getBlockState())
                ? direction * block.ratio() : direction / block.ratio();
    }

    /** Actual signed shaft speed, including the native overstress stop. */
    public float shaftSpeed(Direction face) { return getSpeed() * getRotationSpeedModifier(face); }

    private static String rpm(float speed) {
        // Reverse gearing can produce fractions; do not round a turning shaft down to zero.
        return speed == 0 ? "0" : new BigDecimal(Float.toString(speed)).stripTrailingZeros().toPlainString();
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> lines, boolean crouching) {
        super.addToGoggleTooltip(lines, crouching);
        var block = gearbox();
        lines.add(Component.translatable("block.coppermine.compound_gearbox.ratio", block.stages(), block.ratio())
                .withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("block.coppermine.compound_gearbox.low_speed",
                rpm(shaftSpeed(block.lowSpeedFace(getBlockState())))).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("block.coppermine.compound_gearbox.high_speed",
                rpm(shaftSpeed(block.highSpeedFace(getBlockState())))).withStyle(ChatFormatting.GRAY));
        return true;
    }
}
