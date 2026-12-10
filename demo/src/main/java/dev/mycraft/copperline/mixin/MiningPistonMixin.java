package dev.mycraft.copperline.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.mycraft.copperline.MiningSkill;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(PistonBaseBlock.class)
abstract class MiningPistonMixin {
    // Vanilla has accepted the move. Its list includes honey/slime branches and sticky pulls.
    @ModifyExpressionValue(method="moveBlocks",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/piston/PistonStructureResolver;getToPush()Ljava/util/List;"))
    private List<BlockPos> copperline$movePlacedRock(List<BlockPos> moved,Level level,BlockPos piston,Direction facing,boolean extending){
        if(level instanceof ServerLevel server) MiningSkill.movePlaced(server,moved,extending?facing:facing.getOpposite());
        return moved;
    }
}
