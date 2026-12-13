package dev.mycraft.copperline.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.mycraft.copperline.BeltQuestDetection;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets="dev.ftb.mods.ftbquests.quest.task.ItemTask",remap=false)
public abstract class QuestItemBeltMixin {
    @Shadow public abstract long getMaxProgress();
    @Shadow public abstract boolean test(ItemStack stack);

    // Pinned FTB 2101.1.39 calls this only after rejecting task-screen-only/completed tasks,
    // in the non-consuming, non-crafting-only branch. Never add virtual stacks to payment code.
    @ModifyExpressionValue(method="submitTask(Ldev/ftb/mods/ftbquests/quest/TeamData;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/world/item/ItemStack;)V",
            at=@At(value="INVOKE",target="Ldev/ftb/mods/ftbquests/quest/task/ItemTask;countMatchingItems(Ljava/util/Collection;)J"),require=1)
    private long copperline$includeOwnedBeltStock(long ordinary,@Local(argsOnly=true) ServerPlayer player){
        return BeltQuestDetection.includeBelt(player,this::test,ordinary,getMaxProgress());
    }
}
