package dev.mycraft.copperline.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.mycraft.copperline.HarvestSkill;
import dev.mycraft.copperline.OmniHarvest;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(ServerPlayerGameMode.class)
abstract class HarvestInteractionMixin {
    @WrapMethod(method="useItemOn")
    private InteractionResult copperline$trackRightClickHarvest(ServerPlayer player,Level level,ItemStack stack,InteractionHand hand,BlockHitResult hit,Operation<InteractionResult> original){
        var prev=HarvestSkill.beginRightClick(player);
        try(var harvest=OmniHarvest.begin(player,stack,hit)){return original.call(player,level,stack,hand,hit);}
        finally{HarvestSkill.endRightClick(prev);}
    }
}
