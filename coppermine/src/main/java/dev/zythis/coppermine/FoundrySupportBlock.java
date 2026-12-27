package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;

public final class FoundrySupportBlock extends Block implements EntityBlock {
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty FITTED = BooleanProperty.create("fitted");
    private static final VoxelShape SADDLE = Block.box(0, 0, 0, 16, 12, 16);

    FoundrySupportBlock(Properties props) {
        super(props);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(FITTED, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, FITTED); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FoundrySupportEntity(pos, state); }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        return s.getValue(FITTED) ? Shapes.block() : SADDLE;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                                        Player player, InteractionHand hand, BlockHitResult hit) {
        if (!held.is(FoundryContent.BEDPLATE.get()) && !held.is(Items.IRON_BLOCK) && !held.is(Items.WATER_BUCKET)
                && !held.is(Items.BUCKET)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level instanceof ServerLevel server && player instanceof ServerPlayer sp
                && level.getBlockEntity(pos) instanceof FoundrySupportEntity end) {
            if (held.is(FoundryContent.BEDPLATE.get())) {
                sp.displayClientMessage(Component.literal(end.install(sp, hand)
                        ? "Bedplate seated · Empty hand on right for the Hall, left to lift the plate."
                        : "Fit the left support · Advanced Refinery 2 blocks right, second support 4 blocks right."), true);
            } else {
                var e = FoundryStructure.controller(server, pos);
                if (e == null || !e.service(sp, hand, pos))
                    sp.displayClientMessage(Component.literal("Use the left end of a formed, idle Foundry with iron blocks or one bucket."), true);
                else sp.displayClientMessage(Component.literal(e.charge().iron() + "/4 iron blocks · " + e.charge().water() + " mB water"), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                         Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !sp.canInteractWithBlock(pos, 0)
                || !IntegrationContent.mayModify(sp, pos, InteractionHand.MAIN_HAND)
                || !Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)
                || !(level.getBlockEntity(pos) instanceof FoundrySupportEntity end)) return InteractionResult.FAIL;
        if (end.hasBedplate()) {
            sp.setItemInHand(InteractionHand.MAIN_HAND, end.detach());
            level.setBlock(pos, state.setValue(FITTED, false), Block.UPDATE_ALL);
        } else {
            var e = FoundryStructure.controller(sp.serverLevel(), pos);
            if (e == null && RefineryHallMenu.open(sp, end)) return InteractionResult.CONSUME;
            if (e == null || !e.service(sp, InteractionHand.MAIN_HAND, pos))
                sp.displayClientMessage(Component.literal("Foundry · load left, collect right. Hall · fit a bedplate left, open right."), true);
        }
        return InteractionResult.CONSUME;
    }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder context) {
        return List.of(new ItemStack(this));
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moved) {
        if (!state.is(next.getBlock()) && !level.isClientSide
                && level.getBlockEntity(pos) instanceof FoundrySupportEntity end && end.hasBedplate())
            Block.popResource(level, pos, end.detach());
        super.onRemove(state, level, pos, next, moved);
    }
}
