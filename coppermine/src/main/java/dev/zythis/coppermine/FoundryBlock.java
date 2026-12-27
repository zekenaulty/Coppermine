package dev.zythis.coppermine;

import com.simibubi.create.content.kinetics.base.HorizontalKineticBlock;
import com.simibubi.create.foundation.block.IBE;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

public final class FoundryBlock extends HorizontalKineticBlock implements IBE<FoundryEntity> {
    static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    static final BooleanProperty ACTIVE = DryRefinerBlock.ACTIVE;

    FoundryBlock(Properties props) {
        super(props);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(ACTIVE, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(ACTIVE);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(FACING, ctx.getHorizontalDirection().getOpposite());
    }
    @Override public Direction.Axis getRotationAxis(BlockState state) { return state.getValue(FACING).getAxis(); }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
        return face == state.getValue(FACING).getOpposite();
    }
    @Override public Class<FoundryEntity> getBlockEntityClass() { return FoundryEntity.class; }
    @Override public BlockEntityType<? extends FoundryEntity> getBlockEntityType() { return FoundryContent.ENTITY.get(); }

    @Override public InteractionResult onWrenched(BlockState state, UseOnContext ctx) {
        if (ctx.getLevel().getBlockEntity(ctx.getClickedPos()) instanceof FoundryEntity e && e.formed()) {
            if (ctx.getPlayer() instanceof ServerPlayer player)
                player.displayClientMessage(Component.literal("Release the Foundry before turning it."), true);
            // A refused rotation must not count as Engineering work.
            return InteractionResult.FAIL;
        }
        return super.onWrenched(state, ctx);
    }

    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext ctx) {
        if (ctx.getPlayer() != null && ctx.getPlayer().isCreative()) return InteractionResult.FAIL;
        return super.onSneakWrenched(state, ctx);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack held, BlockState state, Level level, BlockPos pos,
                                                        Player player, InteractionHand hand, BlockHitResult hit) {
        // Smart first offers the block its contextual action. Explicit wrench, Ctrl and packing keep their meanings.
        if (hand == InteractionHand.MAIN_HAND && !player.isShiftKeyDown() && !OmniWrench.ctrlDown(player)
                && OmniTool.is(held) && !OmniTool.broken(held) && OmniTool.mode(held) == OmniTool.Mode.SMART
                && level.getBlockEntity(pos) instanceof FoundryEntity device) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (player instanceof ServerPlayer sp && sp.canInteractWithBlock(pos, 0)
                    && sp.mayUseItemAt(pos, hit.getDirection(), held)) {
                if (device.formed())
                    sp.displayClientMessage(Component.translatable("gui.coppermine.foundry.seated"), true);
                else if (device.form(sp))
                    sp.displayClientMessage(Component.translatable("gui.coppermine.foundry.test"), true);
            }
            return ItemInteractionResult.CONSUME;
        }
        if (!held.is(FoundryContent.MOLD.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (player instanceof ServerPlayer sp && sp.canInteractWithBlock(pos, 0)
                && level.getBlockEntity(pos) instanceof FoundryEntity e) {
            if (e.mold(sp, hand)) sp.displayClientMessage(Component.literal("Bed mold fitted · Load 4 iron blocks and a water bucket on the left."), true);
            else if (!e.formed()) sp.displayClientMessage(Component.literal("Open the controller empty-handed and select Form."), true);
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos,
                                                         Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer sp) || !sp.canInteractWithBlock(pos, 0)
                || !Copperline.canUse(sp, pos, InteractionHand.MAIN_HAND)
                || !(level.getBlockEntity(pos) instanceof FoundryEntity e)) return InteractionResult.FAIL;
        if (sp.isShiftKeyDown()) e.mold(sp, InteractionHand.MAIN_HAND);
        else sp.openMenu(new SimpleMenuProvider((id, inv, p) -> new FoundryMenu(id, inv, e), getName()), pos);
        return InteractionResult.CONSUME;
    }

    @Override public boolean canHarvestBlock(BlockState state, BlockGetter view, BlockPos pos, Player player) { return true; }

    @Override protected List<ItemStack> getDrops(BlockState state, LootParams.Builder context) {
        var stack = new ItemStack(this);
        if (context.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof FoundryEntity e)
            stack.applyComponents(e.collectComponents());
        return List.of(stack);
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && player.isCreative() && level.getBlockEntity(pos) instanceof FoundryEntity e && e.charge().loaded()) {
            var stack = new ItemStack(this);
            stack.applyComponents(e.collectComponents());
            Block.popResource(level, pos, stack);
        }
        return super.playerWillDestroy(level, pos, state, player);
    }
}
