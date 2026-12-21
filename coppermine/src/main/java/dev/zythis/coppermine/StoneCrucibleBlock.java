package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.BlockHitResult;

public final class StoneCrucibleBlock extends BaseEntityBlock {
    static final IntegerProperty PHASE=IntegerProperty.create("phase",0,2);
    private static final MapCodec<StoneCrucibleBlock> CODEC=simpleCodec(StoneCrucibleBlock::new);
    StoneCrucibleBlock(Properties properties){super(properties);registerDefaultState(stateDefinition.any().setValue(PHASE,0));}
    @Override protected MapCodec<StoneCrucibleBlock> codec(){return CODEC;}
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState>b){b.add(PHASE);}
    @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new StoneCrucibleEntity(p,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
        return l.isClientSide||s.getValue(PHASE)!=1?null:createTickerHelper(type,FirstLavaContent.ENTITY.get(),(world,pos,state,be)->be.advance());
    }
    // Vanilla restores packed BE data after this hook. Reconcile the visuals and ticker next tick.
    @Override protected void onPlace(BlockState s,Level l,BlockPos pos,BlockState prev,boolean move){
        super.onPlace(s,l,pos,prev,move);if(!l.isClientSide&&!s.is(prev.getBlock()))l.scheduleTick(pos,this,1);
    }
    @Override protected void tick(BlockState s,ServerLevel l,BlockPos pos,RandomSource r){
        if(l.getBlockEntity(pos) instanceof StoneCrucibleEntity be)be.publish();
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos pos,Player user,BlockHitResult hit){
        if(user instanceof ServerPlayer p&&l.getBlockEntity(pos) instanceof StoneCrucibleEntity be&&may(p,pos,InteractionHand.MAIN_HAND))
            be.inspect(p,p.isShiftKeyDown()&&p.getOffhandItem().isEmpty());
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
    private static boolean may(ServerPlayer p,BlockPos pos,InteractionHand h){return p.canInteractWithBlock(pos,0)&&IntegrationContent.mayModify(p,pos,h);}
    @Override protected ItemInteractionResult useItemOn(ItemStack held,BlockState s,Level l,BlockPos pos,Player user,InteractionHand hand,BlockHitResult hit){
        if(!held.is(Items.COBBLESTONE)&&!held.is(ItemTags.LOGS_THAT_BURN)&&!held.is(Items.BUCKET)&&!held.is(FirstLavaContent.STARTER.get()))
            return held.isEmpty()?ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION:ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if(user instanceof ServerPlayer p&&l.getBlockEntity(pos) instanceof StoneCrucibleEntity be&&may(p,pos,hand))be.use(p,hand);
        return ItemInteractionResult.sidedSuccess(l.isClientSide);
    }
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder builder){return PackedWorkshop.packDrops(super.getDrops(s,builder),builder);}
    // A pickaxe is faster, but a completed survival break always returns the machine and its stock.
    @Override public boolean canHarvestBlock(BlockState state,net.minecraft.world.level.BlockGetter view,BlockPos pos,Player player){return true;}
    @Override public BlockState playerWillDestroy(Level l,BlockPos pos,BlockState s,Player p){PackedWorkshop.creativeDrop(l,pos,p);return super.playerWillDestroy(l,pos,s,p);}
    @Override public void appendHoverText(ItemStack s,Item.TooltipContext c,List<Component> lines,TooltipFlag f){
        lines.add(Component.translatable("block.coppermine.stone_crucible.hint").withStyle(ChatFormatting.GRAY));
    }
}
