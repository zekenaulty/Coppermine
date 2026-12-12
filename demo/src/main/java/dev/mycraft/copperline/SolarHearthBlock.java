package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * A Solar Hearth: sealed solar panels lit by a glowstone core, a thermal cell and a heat emitter in one block. It
 * needs no sky: it makes the same heat day and night, underground or under a roof, and heats the Basin, Steam Boiler
 * or Integrated Kiln on top of it. It joins a conduit network like the parts inside it.
 *
 * <p>Redstone pauses the emitter and banks the heat in the cell. A wrench sets the most heat it will give, so the
 * rest charges the cell or goes to other receivers on the network.
 */
public final class SolarHearthBlock extends BaseEntityBlock implements ConduitConnectable, IWrenchable {
    public static final EnumProperty<HeatLevel> HEAT_LEVEL = BlazeBurnerBlock.HEAT_LEVEL;
    private static final MapCodec<SolarHearthBlock> CODEC = simpleCodec(p -> new SolarHearthBlock(p, SolarThermalContent.HEARTH_KW, 1));

    /** Steady output in kilowatts, and the base cells this hearth is worth. */
    public final int kilowatts, cells;

    public SolarHearthBlock(Properties properties, int kilowatts, int cells) {
        super(properties);
        this.kilowatts = kilowatts;
        this.cells = cells;
        registerDefaultState(stateDefinition.any().setValue(HEAT_LEVEL, HeatLevel.NONE));
    }

    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(HEAT_LEVEL); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new SolarHearthEntity(pos, state); }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, SolarThermalContent.HEARTH_ENTITY.get(), SolarHearthEntity::tickServer);
    }

    @Override
    public boolean canConnectConduit(BlockGetter level, BlockPos pos, BlockState state, Direction side, ConduitDomain domain) {
        return domain == ConduitDomain.HEAT && side != Direction.UP;
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (context.getLevel().getBlockEntity(context.getClickedPos()) instanceof SolarHearthEntity be) {
            if (!context.getLevel().isClientSide) {
                be.cycleCap();
                SolarThermalNetwork.markDirty(context.getLevel(), context.getClickedPos());
                if (context.getPlayer() instanceof ServerPlayer sp) sp.displayClientMessage(be.capLine(), true);
            }
            return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide && placer instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof SolarHearthEntity be) {
            be.setOwner(sp.getUUID());
            SolarThermalNetwork.markDirty(level, pos);
        }
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof SolarHearthEntity be) {
            var item = new ItemStack(this);
            item.applyComponents(be.collectComponents());
            if (item.has(FanModuleContent.CARGO.get())) Block.popResource(level, pos, item);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) { return true; }

    @Override
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
        super.onPlace(state, level, pos, oldState, movedByPiston);
        if (!level.isClientSide && !state.is(oldState.getBlock())) SolarThermalNetwork.markDirty(level, pos);
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighborBlock, BlockPos neighborPos, boolean movedByPiston) {
        super.neighborChanged(state, level, pos, neighborBlock, neighborPos, movedByPiston);
        if (!level.isClientSide) SolarThermalNetwork.markDirty(level, pos);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        super.onRemove(state, level, pos, newState, movedByPiston);
        if (!level.isClientSide && !state.is(newState.getBlock())) SolarThermalNetwork.markDirty(level, pos);
    }

    @Override protected boolean hasAnalogOutputSignal(BlockState state) { return true; }
    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof SolarHearthEntity be ? be.analogSignal() : 0;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && level instanceof ServerLevel sl && level.getBlockEntity(pos) instanceof SolarHearthEntity be) {
            SolarThermalNetwork.inspect(sl, pos);
            be.witnessIfKindled(sp);
            sp.displayClientMessage(be.status(), true);
            return InteractionResult.CONSUME;
        }
        return InteractionResult.PASS;
    }

    @Override
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        HeatLevel heat = state.getValue(HEAT_LEVEL);
        if (heat == HeatLevel.NONE || random.nextInt(3) != 0) return;
        double x = pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.45;
        double z = pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.45;
        var particle = heat == HeatLevel.SEETHING ? ParticleTypes.SOUL_FIRE_FLAME : heat.isAtLeast(HeatLevel.KINDLED) ? ParticleTypes.FLAME : ParticleTypes.SMOKE;
        level.addParticle(particle, x, pos.getY() + 1.02, z, 0.0, 0.015, 0.0);
    }
}
