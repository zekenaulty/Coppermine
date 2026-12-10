package dev.mycraft.copperline;

import com.simibubi.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Directional Precision-Age Mechanical Assembly Golem block.
 * Connects rotational shafts at the rear or underneath and operates on a Project Table placed in front.
 */
public final class AssemblyGolemBlock extends AbstractMechanicalGolemBlock implements IBE<AssemblyGolemEntity> {
    public AssemblyGolemBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected void openGolemMenu(ServerPlayer player, BlockPos pos, AbstractMechanicalGolemEntity golem) {
        if (golem instanceof AssemblyGolemEntity assembly) {
            player.openMenu(new SimpleMenuProvider(
                    (id, inv, user) -> new AssemblyGolemMenu(id, inv, assembly),
                    assembly.menuTitle()), pos);
        }
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof AssemblyGolemEntity be ? be.analogSignal() : 0;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        super.animateTick(state, level, pos, random);
        if (!state.getValue(ACTIVE) || random.nextInt(5) != 0) return;
        Direction front = state.getValue(FACING);
        double x = pos.getX() + 0.5 + front.getStepX() * 0.65 + (random.nextDouble() - 0.5) * 0.25;
        double y = pos.getY() + 0.92;
        double z = pos.getZ() + 0.5 + front.getStepZ() * 0.65 + (random.nextDouble() - 0.5) * 0.25;
        level.addParticle(ParticleTypes.CRIT, x, y, z, 0, 0.04, 0);
    }

    @Override
    public Class<AssemblyGolemEntity> getBlockEntityClass() {
        return AssemblyGolemEntity.class;
    }

    @Override
    public BlockEntityType<? extends AssemblyGolemEntity> getBlockEntityType() {
        return GolemContent.ASSEMBLY_GOLEM_ENTITY.get();
    }
}
