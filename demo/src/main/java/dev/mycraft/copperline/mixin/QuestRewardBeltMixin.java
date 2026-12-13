package dev.mycraft.copperline.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.mycraft.copperline.QuestRewardDelivery;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Route only FTB's already-authorized item grants; ordinary item giving keeps its existing behavior. */
@Pseudo
@Mixin(targets="dev.ftb.mods.ftbquests.quest.reward.ItemReward",remap=false)
public abstract class QuestRewardBeltMixin {
    @WrapOperation(method="claim(Lnet/minecraft/server/level/ServerPlayer;Z)Z",
            at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/player/Inventory;contains(Lnet/minecraft/world/item/ItemStack;)Z"),
            require=1)
    private boolean copperline$includeBeltForUniqueRewards(Inventory inventory,ItemStack item,Operation<Boolean> original){
        return original.call(inventory,item)
            ||inventory.player instanceof ServerPlayer player&&QuestRewardDelivery.beltContains(player,item);
    }

    // FTB Quests 2101.1.39, pinned in mods.lock.json, uses this consumer only for player claims.
    // Keep the exact descriptor and required match: an upstream change must be reviewed, not silently skipped.
    // Its grant event receives a copy and cannot replace a successful grant; this is the real delivery stack.
    @Inject(method="lambda$claim$4(Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;)V",
            at=@At("HEAD"),cancellable=true,require=1)
    private static void copperline$beltBeforeInventory(ServerPlayer player,ItemStack reward,CallbackInfo callback){
        var remainder=QuestRewardDelivery.offerToBelt(player,reward);
        reward.setCount(remainder.getCount());
        if(reward.isEmpty())callback.cancel();
        // Otherwise the original Architectury giveItem handles exactly the unaccepted remainder,
        // including normal inventory delivery and its existing full-inventory fallback.
    }
}
