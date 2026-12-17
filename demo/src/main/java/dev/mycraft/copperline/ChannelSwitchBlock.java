package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FaceAttachedHorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A lever with a dye channel. More switches fill a sixteen-socket panel on the same face. A conduit face set
 * to read from this block takes every channel at once; a covered wire takes only its own color; anything else
 * sees the strongest switch, like a lever. It never powers the block it is mounted on, so channels cannot leak
 * through a wall into a neighboring wire.
 */
public final class ChannelSwitchBlock extends FaceAttachedHorizontalDirectionalBlock implements EntityBlock, ChannelSource {
    public static final MapCodec<ChannelSwitchBlock> CODEC = simpleCodec(ChannelSwitchBlock::new);
    private static final Map<BlockState, VoxelShape> SHAPES = new ConcurrentHashMap<>();

    public ChannelSwitchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(FACE, AttachFace.WALL));
    }

    @Override protected MapCodec<? extends FaceAttachedHorizontalDirectionalBlock> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACE, FACING);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.computeIfAbsent(state, SwitchFrame::shape);
    }

    /** Conduits are not sturdy, but a panel may be mounted on one. */
    @Override protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        var support = pos.relative(getConnectedDirection(state).getOpposite());
        return level.getBlockEntity(support) instanceof CopperlineConduitEntity || super.canSurvive(state, level, pos);
    }

    @Override public ChannelSwitchEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ChannelSwitchEntity(pos, state);
    }

    /** The socket under a hit, or the whole face for a single switch. -1 is an empty socket. */
    public static int socketAt(ChannelSwitchEntity panel, BlockState state, BlockPos pos, Vec3 hit) {
        if (panel.single() >= 0) return panel.single();
        int socket = SwitchFrame.socket(SwitchFrame.local(state, pos, hit));
        return panel.installed(socket) ? socket : -1;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        boolean adding = stack.is(asItem());
        if (!(stack.getItem() instanceof DyeItem) && !adding || !(level.getBlockEntity(pos) instanceof ChannelSwitchEntity panel))
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !IntegrationContent.mayModify(sp, pos, hand)) return ItemInteractionResult.FAIL;
        if (adding) {
            var carried = stack.getOrDefault(LightingContent.SWITCH_PANEL.get(), ChannelSwitchEntity.Panel.SINGLE);
            int socket = panel.firstFree();
            if (carried.count() != 1 || socket < 0) {
                sp.displayClientMessage(Component.translatable(socket < 0 ? "block.mycraft.channel_switch.full"
                        : "block.mycraft.channel_switch.one_at_a_time"), true);
                return ItemInteractionResult.FAIL;
            }
            int from = Integer.numberOfTrailingZeros(carried.installed());
            // A plain switch takes a free color; a configured one keeps its own.
            int channel = stack.has(LightingContent.SWITCH_PANEL.get()) ? carried.channel(from) : panel.unusedChannel();
            panel.install(socket, channel, (carried.on() >> from & 1) != 0);
            stack.consume(1, player);
            level.playSound(null, pos, SoundEvents.COPPER_PLACE, SoundSource.BLOCKS, .8f, 1.2f);
            announce(sp, panel, socket);
            return ItemInteractionResult.CONSUME;
        }
        int socket = socketAt(panel, state, pos, hit.getLocation());
        if (socket < 0) return ItemInteractionResult.FAIL;
        // Dye configures without toggling and is not used up.
        panel.setChannel(socket, ((DyeItem) stack.getItem()).getDyeColor().getId());
        level.playSound(null, pos, SoundEvents.DYE_USE, SoundSource.BLOCKS, 1, 1);
        announce(sp, panel, socket);
        return ItemInteractionResult.CONSUME;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof ChannelSwitchEntity panel)) return InteractionResult.PASS;
        int socket = socketAt(panel, state, pos, hit.getLocation());
        if (socket < 0) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player.isSecondaryUseActive()) {
            if (!(player instanceof ServerPlayer sp) || !IntegrationContent.mayModify(sp, pos, InteractionHand.MAIN_HAND))
                return InteractionResult.FAIL;
            var taken = panel.remove(socket);
            if (taken == null) {
                sp.displayClientMessage(Component.translatable("block.mycraft.channel_switch.last"), true);
                return InteractionResult.CONSUME;
            }
            var item = new ItemStack(asItem());
            item.set(LightingContent.SWITCH_PANEL.get(), taken);
            if (!player.getInventory().add(item)) player.drop(item, false);
            level.playSound(null, pos, SoundEvents.COPPER_BREAK, SoundSource.BLOCKS, .8f, 1.2f);
            return InteractionResult.CONSUME;
        }
        panel.toggle(socket);
        boolean on = panel.isOn(socket);
        level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .3f, on ? .6f : .5f);
        if (player instanceof ServerPlayer sp) announce(sp, panel, socket);
        return InteractionResult.CONSUME;
    }

    private static void announce(ServerPlayer player, ChannelSwitchEntity panel, int socket) {
        var color = ChannelSwitchEntity.color(panel.channel(socket));
        player.displayClientMessage(Component.translatable("block.mycraft.channel_switch.status", socket + 1,
                Component.translatable("color.minecraft." + color.getName()), panel.channel(socket),
                Component.translatable(panel.isOn(socket) ? "block.mycraft.channel_switch.on" : "block.mycraft.channel_switch.off"))
                .withColor(color.getTextColor()), true);
    }

    @Override protected boolean isSignalSource(BlockState state) { return true; }

    @Override protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        if (!(level.getBlockEntity(pos) instanceof ChannelSwitchEntity panel)) return 0;
        var receiver = level.getBlockEntity(pos.relative(direction.getOpposite()));
        if (receiver instanceof CopperlineConduitEntity) return 0;
        if (receiver instanceof RedAlloyWireEntity wire && wire.cover() != null) return panel.level(wire.cover().getId());
        return panel.strongest();
    }

    @Override protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return 0;
    }

    @Override public int channelSignal(BlockGetter level, BlockPos pos, BlockState state, int channel) {
        return level.getBlockEntity(pos) instanceof ChannelSwitchEntity panel ? panel.level(channel) : 0;
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        boolean gone = !state.is(next.getBlock());
        super.onRemove(state, level, pos, next, moved);
        if (gone && !level.isClientSide) level.updateNeighborsAt(pos, this);
    }
}
