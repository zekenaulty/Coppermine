package dev.zythis.coppermine;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import com.simibubi.create.foundation.block.IBE;
import net.neoforged.neoforge.fluids.FluidUtil;

public final class ArtisanGolemBlock extends AbstractMechanicalGolemBlock implements IBE<ArtisanGolemEntity>{
    public ArtisanGolemBlock(Properties p){super(p);}
    @Override public Class<ArtisanGolemEntity> getBlockEntityClass(){return ArtisanGolemEntity.class;}
    @Override public BlockEntityType<? extends ArtisanGolemEntity> getBlockEntityType(){return ArtisanGolemContent.ENTITY.get();}
    @Override protected void openGolemMenu(ServerPlayer p,BlockPos pos,AbstractMechanicalGolemEntity be){
        var e=(ArtisanGolemEntity)be;p.openMenu(new SimpleMenuProvider((id,inv,user)->new ArtisanGolemMenu(id,inv,e),e.getName()),pos);
    }
    @Override protected ItemInteractionResult useWorkItem(ItemStack s,BlockState state,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(s.getItem() instanceof com.simibubi.create.content.equipment.wrench.WrenchItem)return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l.isClientSide)return ItemInteractionResult.SUCCESS;
        if(!(p instanceof ServerPlayer sp)||!IntegrationContent.mayModify(sp,pos,hand))return ItemInteractionResult.FAIL;
        var e=getBlockEntity(l,pos);if(e==null)return ItemInteractionResult.FAIL;
        if (hand == InteractionHand.MAIN_HAND && (s.is(CompanionContent.ROTOR.get())
                || e.builder.fitted() && s.is(net.minecraft.world.item.Items.SHEARS))) {
            if (!sp.canInteractWithBlock(pos, 0)) return ItemInteractionResult.FAIL;
            e.builder.fit(sp, s);
            return ItemInteractionResult.CONSUME;
        }
        if(hand==InteractionHand.MAIN_HAND && s.is(net.minecraft.world.item.Items.PAPER) && s.isComponentsPatchEmpty()){
            if(!sp.canInteractWithBlock(pos,0))return ItemInteractionResult.FAIL;
            e.assignConstruction(sp);
            return ItemInteractionResult.CONSUME;
        }
        if(FluidUtil.interactWithFluidHandler(p,hand,e.tank))return ItemInteractionResult.CONSUME;
        // Use an axe or saw on it to fit it, when the tool slot is free.
        if(ArtisanGolemEntity.isTool(s)&&e.fittedTool().isEmpty()){
            e.tool.setStackInSlot(0,s.copyWithCount(1));if(!p.getAbilities().instabuild)s.shrink(1);return ItemInteractionResult.CONSUME;
        }
        openGolemMenu(sp,pos,e);return ItemInteractionResult.CONSUME;
    }
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder ctx){
        var out=new ItemStack(this);
        if(ctx.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof ArtisanGolemEntity e)out.applyComponents(e.collectComponents());
        return List.of(out);
    }
}
