package dev.zythis.coppermine.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.zythis.coppermine.HarvestSkill;
import dev.zythis.coppermine.OmniHarvest;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(Level.class)
abstract class HarvestBlockResetMixin {
    @WrapMethod(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z")
    private boolean copperline$creditRightClickCropReset(BlockPos pos,BlockState newState,int flags,int recursionLeft,Operation<Boolean> original){
        var player=HarvestSkill.activeRightClickHarvester();
        if(player==null||!((Object)this instanceof ServerLevel server))return original.call(pos,newState,flags,recursionLeft);
        var oldState=server.getBlockState(pos);
        boolean changed=original.call(pos,newState,flags,recursionLeft);
        if(changed&&HarvestSkill.isRightClickReset(oldState,newState))HarvestSkill.creditHarvest(server,pos,oldState,player);
        else if(changed)OmniHarvest.shearedBlock(server,pos,oldState,newState,player);
        return changed;
    }
}
