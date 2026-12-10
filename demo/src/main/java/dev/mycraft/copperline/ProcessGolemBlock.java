package dev.mycraft.copperline;

import java.util.List;
import net.minecraft.core.*;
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

public final class ProcessGolemBlock extends AbstractMechanicalGolemBlock implements IBE<ProcessGolemEntity>{
    public ProcessGolemBlock(Properties p){super(p);}
    @Override public Class<ProcessGolemEntity> getBlockEntityClass(){return ProcessGolemEntity.class;}
    @Override public BlockEntityType<? extends ProcessGolemEntity> getBlockEntityType(){return ProcessGolemContent.ENTITY.get();}
    @Override protected void openGolemMenu(ServerPlayer p,BlockPos pos,AbstractMechanicalGolemEntity be){var e=(ProcessGolemEntity)be;p.openMenu(new SimpleMenuProvider((id,inv,user)->new ProcessGolemMenu(id,inv,e),e.menuTitle()),pos);}
    @Override protected ItemInteractionResult useItemOn(ItemStack s,BlockState state,Level l,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
        if(s.getItem() instanceof com.simibubi.create.content.equipment.wrench.WrenchItem)return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if(l.isClientSide)return ItemInteractionResult.SUCCESS;
        if(!(p instanceof ServerPlayer sp)||!IntegrationContent.mayModify(sp,pos,hand))return ItemInteractionResult.FAIL;
        var e=getBlockEntity(l,pos);if(e==null)return ItemInteractionResult.FAIL;
        if(FluidUtil.interactWithFluidHandler(p,hand,e.tank))return ItemInteractionResult.CONSUME;
        openGolemMenu(sp,pos,e);return ItemInteractionResult.CONSUME;
    }
    @Override protected List<ItemStack> getDrops(BlockState s,LootParams.Builder ctx){var out=new ItemStack(this);if(ctx.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof ProcessGolemEntity e)out.applyComponents(e.collectComponents());return List.of(out);}
}
