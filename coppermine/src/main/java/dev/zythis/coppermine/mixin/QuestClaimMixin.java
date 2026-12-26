package dev.zythis.coppermine.mixin;

import dev.ftb.mods.ftblibrary.snbt.SNBTCompoundTag;
import dev.ftb.mods.ftbquests.quest.TeamData;
import dev.ftb.mods.ftbquests.quest.reward.Reward;
import dev.zythis.coppermine.QuestClaims;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** FTB 2101.1.39 saves shared claims under NIL_UUID. Preserve the collector only as presentation metadata. */
@Pseudo
@Mixin(targets = "dev.ftb.mods.ftbquests.quest.TeamData", remap = false)
public abstract class QuestClaimMixin implements QuestClaims {
    @Unique private final CompoundTag coppermine$collectors = new CompoundTag();

    @Inject(method = "markRewardAsClaimed", at = @At("RETURN"))
    private void coppermine$remember(UUID player, Reward reward, long time, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() || !reward.isTeamReward()) return;
        var receipt = new CompoundTag();
        receipt.putUUID("by", player);
        receipt.putLong("at", time);
        coppermine$collectors.put(Long.toString(reward.id), receipt);
    }

    @Override public UUID coppermine$collector(Reward reward) {
        var receipt = coppermine$collectors.getCompound(Long.toString(reward.id));
        // A reset, old save or team merge can leave no matching witness. Never infer a player from membership.
        if (!receipt.hasUUID("by")) return null;
        var time = ((TeamData) (Object) this).getRewardClaimTime(net.minecraft.Util.NIL_UUID, reward);
        return time.isPresent() && time.get().getTime() == receipt.getLong("at") ? receipt.getUUID("by") : null;
    }

    @Inject(method = "serializeNBT", at = @At("RETURN"))
    private void coppermine$write(CallbackInfoReturnable<SNBTCompoundTag> result) {
        if (!coppermine$collectors.isEmpty())
            result.getReturnValue().put("coppermine_collectors", coppermine$collectors.copy());
    }

    @Inject(method = "deserializeNBT", at = @At("TAIL"))
    private void coppermine$read(SNBTCompoundTag tag, CallbackInfo ci) {
        coppermine$collectors.getAllKeys().clear();
        coppermine$collectors.merge(tag.getCompound("coppermine_collectors"));
    }
}
