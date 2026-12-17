package dev.mycraft.copperline;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid="mycraft")
public final class ProjectTableBlock extends BaseEntityBlock {
    private static final MapCodec<ProjectTableBlock> CODEC = simpleCodec(ProjectTableBlock::new);
    public ProjectTableBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }
    @Override protected MapCodec<ProjectTableBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, ctx.getHorizontalDirection().getOpposite());
    }
    @Override protected BlockState rotate(BlockState s, Rotation r) {
        return s.setValue(BlockStateProperties.HORIZONTAL_FACING, r.rotate(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }
    @Override protected BlockState mirror(BlockState s, Mirror m) {
        return rotate(s, m.getRotation(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
    }
    @Override protected RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ProjectTableEntity(pos, state); }
    // Only a face with a direct transfer does any work; every other table returns at once (#159).
    @Override public <T extends BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(Level level,
            BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, ProjectTableContent.ENTITY.get(), (l, p, s, table) -> table.transferTick());
    }
    @Override public void appendHoverText(net.minecraft.world.item.ItemStack stack, net.minecraft.world.item.Item.TooltipContext ctx,
            java.util.List<net.minecraft.network.chat.Component> lines, net.minecraft.world.item.TooltipFlag flag) {
        super.appendHoverText(stack, ctx, lines, flag);
        lines.add(net.minecraft.network.chat.Component.translatable("block.mycraft.project_table.tooltip")
                .withStyle(net.minecraft.ChatFormatting.GRAY));
    }
    @Override protected InteractionResult useWithoutItem(BlockState s, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ProjectTableEntity table) player.openMenu(table, pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void fitDrawer(PlayerInteractEvent.RightClickBlock event) {
        if(!event.getEntity().isShiftKeyDown() || ProjectTableEntity.drawerUnits(event.getItemStack())==0
                || event.getUseItem()==TriState.FALSE || event.getUseBlock()==TriState.FALSE
                || ProjectTableEntity.at(event.getLevel(),event.getPos())==null) return;
        var table=ProjectTableEntity.at(event.getLevel(),event.getPos());
        if(event.getEntity() instanceof ServerPlayer p && table!=null){
            if(!p.canInteractWithBlock(event.getPos(),0) || !IntegrationContent.mayModify(p,event.getPos(),event.getHand()) || !table.canOpen(p))
                Copperline.say(p,"You need permission to modify this Project Table before fitting a drawer.");
            else if(table.installDrawer(event.getItemStack())){
                int fittedUnits=ProjectTableEntity.drawerUnits(event.getItemStack());
                if(!p.getAbilities().instabuild) event.getItemStack().shrink(1);
                Copperline.say(p,"Drawer fitted. This Project Table now holds "+table.drawerSlots()+" drawer stacks.");
                BuilderSkill.onWorkshopUpgrade(p,event.getPos(),fittedUnits==1?6:16);
            } else {
                int free=ProjectTableEntity.maxPages()-table.drawerSlots()/ProjectTableEntity.PAGE;
                Copperline.say(p,free==0 ? "This Project Table is full. All "+ProjectTableEntity.maxPages()+" drawer pages are fitted."
                        : "Only "+free+" barrel space"+(free==1?" remains":"s remain")+". This packed drawer needs four.");
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }
    /** Crouch-use Storage Matrices to fill the currently open grade on a table or refinery. */
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void feedMatrix(PlayerInteractEvent.RightClickBlock event) {
        if(!event.getEntity().isShiftKeyDown() || !(event.getItemStack().getItem() instanceof StorageMatrixItem)
                || event.getUseItem()==TriState.FALSE || event.getUseBlock()==TriState.FALSE) return;
        var table=ProjectTableEntity.at(event.getLevel(),event.getPos());if(table==null) return;
        if(event.getEntity() instanceof ServerPlayer p){
            if(!p.canInteractWithBlock(event.getPos(),0) || !IntegrationContent.mayModify(p,event.getPos(),event.getHand()) || !table.canOpen(p))
                Copperline.say(p,"You need permission to modify this Project Table before feeding it a Storage Matrix.");
            else {
                int fed=table.feedMatrices(event.getItemStack());
                if(fed>0&&!p.getAbilities().instabuild)event.getItemStack().shrink(fed);
                int next=table.nextMatrixTier();
                String progress="All nine storage grades are full.";
                if(next<ProjectTableContent.MATRICES.size()){
                    var grade=ProjectTableContent.MATRICES.get(next).get();
                    int remaining=Math.ceilDiv(StorageMatrixItem.threshold(next+1)-(int)table.matrixStacks(),grade.stacks);
                    progress="Next: "+remaining+" × "+grade.getDescription().getString()+".";
                }
                String capacity=String.format(java.util.Locale.ROOT,"%,d",table.capacity(new ItemStack(net.minecraft.world.item.Items.COBBLESTONE)));
                Copperline.say(p,(fed>0?"Installed "+fed+". ":"")+capacity+" cobblestone per slot. "+progress);
            }
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }
    @Override protected java.util.List<ItemStack> getDrops(BlockState state, LootParams.Builder builder) {
        var be = builder.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.BLOCK_ENTITY);
        if (be instanceof ProjectTableEntity table) table.clearWorkerLeasesForPacking();
        return PackedWorkshop.packDrops(super.getDrops(state,builder),builder);
    }
    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level.getBlockEntity(pos) instanceof ProjectTableEntity table) table.clearWorkerLeasesForPacking();
        PackedWorkshop.creativeDrop(level,pos,player);
        return super.playerWillDestroy(level,pos,state,player);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(this)) level.updateNeighbourForOutputSignal(pos,this);
        super.onRemove(state,level,pos,next,moving);
    }
}
