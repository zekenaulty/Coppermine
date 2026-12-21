package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid="coppermine")
public final class IntegratedKilnBlock extends AbstractFurnaceBlock {
    private static final MapCodec<IntegratedKilnBlock> CODEC=simpleCodec(IntegratedKilnBlock::new);
    public IntegratedKilnBlock(Properties props){super(props);}
    @Override protected MapCodec<IntegratedKilnBlock> codec(){return CODEC;}
    @Override public boolean canHarvestBlock(BlockState state,net.minecraft.world.level.BlockGetter view,BlockPos pos,Player player){
        // A pickaxe remains faster. Breaking the machine by hand also returns the machine and its work.
        return true;
    }
    @Override protected java.util.List<ItemStack> getDrops(BlockState state,net.minecraft.world.level.storage.loot.LootParams.Builder builder){
        return PackedWorkshop.packDrops(super.getDrops(state,builder),builder);
    }
    @Override public BlockState playerWillDestroy(Level level,BlockPos pos,BlockState state,Player player){
        PackedWorkshop.creativeDrop(level,pos,player);
        return super.playerWillDestroy(level,pos,state,player);
    }
    @Override public void setPlacedBy(Level level,BlockPos pos,BlockState state,net.minecraft.world.entity.LivingEntity placer,ItemStack stack){
        super.setPlacedBy(level,pos,state,placer,stack);
        if(!level.isClientSide&&PackedWorkshop.isPacked(stack)&&level.getBlockEntity(pos) instanceof IntegratedKilnEntity kiln)
            kiln.afterUnpacking();
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state){return new IntegratedKilnEntity(pos,state);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
        return l.isClientSide?null:createTickerHelper(type,IntegrationContent.KILN_ENTITY.get(),IntegratedKilnEntity::tick);
    }
    @Override protected void openContainer(Level level,BlockPos pos,Player p){
        if(p instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof IntegratedKilnEntity kiln)sp.openMenu(kiln,pos);
    }
    @Override protected int getAnalogOutputSignal(BlockState state,Level level,BlockPos pos){
        if(!(level.getBlockEntity(pos) instanceof IntegratedKilnEntity kiln))return 0;
        double filled=0;
        for(int bank=0;bank<3;bank++)for(int i=0;i<kiln.capacity();i++){
            var s=kiln.getItem(IntegratedKilnEntity.baySlot(bank,i));
            if(!s.isEmpty())filled+=Math.min(1.0,(double)s.getCount()/Math.max(1,kiln.getMaxStackSize(s)));
        }
        return filled==0?0:1+(int)Math.floor(14*filled/(3*kiln.capacity()));
    }
    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void fitLiner(PlayerInteractEvent.RightClickBlock e){
        if(!e.getEntity().isShiftKeyDown() || !e.getItemStack().is(IntegrationContent.LINER.get())
                || e.getUseBlock()==TriState.FALSE||e.getUseItem()==TriState.FALSE
                || !(e.getLevel().getBlockState(e.getPos()).getBlock() instanceof IntegratedKilnBlock))return;
        if(e.getEntity() instanceof ServerPlayer p && e.getLevel().getBlockEntity(e.getPos()) instanceof IntegratedKilnEntity k){
            if(p.canInteractWithBlock(e.getPos(),0) && IntegrationContent.mayModify(p,e.getPos(),e.getHand()) && k.canOpen(p)){
                if(k.installLiner(e.getItemStack())){
                    if(!p.getAbilities().instabuild)e.getItemStack().shrink(1);
                    Copperline.say(p,"Liner fitted. Each kiln bay now holds 59 stacks. The furnace still works one charge at a time.");
                    BuilderSkill.onWorkshopUpgrade(p,e.getPos(),10);
                } else Copperline.say(p,"This kiln already has a liner.");
            } else Copperline.say(p,"You need permission to modify this kiln before fitting a liner.");
        }
        e.setCancellationResult(InteractionResult.sidedSuccess(e.getLevel().isClientSide));e.setCanceled(true);
    }
    @Override protected void onRemove(BlockState state,Level level,BlockPos pos,BlockState replacement,boolean moving){
        if(!replacement.is(this)){
            // Survival playerDestroy builds the loot AFTER removal, with a retained reference to this entity.
            // AbstractFurnaceBlock.onRemove would already scatter all inventory and pay its XP bank.
            level.removeBlockEntity(pos);
            level.updateNeighbourForOutputSignal(pos,this);
        }
    }
}
