package dev.zythis.coppermine.mixin;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.crank.HandCrankBlock;
import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import dev.zythis.coppermine.BuilderSkill;
import dev.zythis.coppermine.incident.BasinWatch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=HandCrankBlock.class,remap=false)
abstract class HandCrankSkillMixin {
    @Inject(method="useItemOn",at=@At("RETURN"))
    private void copperline$creditCranking(ItemStack stack,BlockState state,Level level,BlockPos pos,
                                         Player player,InteractionHand hand,BlockHitResult hit,
                                         CallbackInfoReturnable<ItemInteractionResult> cir){
        if(cir.getReturnValue()==ItemInteractionResult.SUCCESS&&player instanceof ServerPlayer p
            &&AllBlocks.HAND_CRANK.has(state)
            &&level.getBlockEntity(pos) instanceof HandCrankBlockEntity crank&&crank.inUse>0) {
            BuilderSkill.onHandCrank(p,pos);
            BasinWatch.crank(p,pos,hand,hit);
        }
    }
}
