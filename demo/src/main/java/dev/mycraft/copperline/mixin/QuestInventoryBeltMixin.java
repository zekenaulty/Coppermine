package dev.mycraft.copperline.mixin;

import dev.mycraft.copperline.BeltQuestDetection;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Let FTB retain its own dependency, team, lock, progress and inventory-summary handling. */
@Pseudo
@Mixin(targets="dev.ftb.mods.ftbquests.util.DeferredInventoryDetection",remap=false)
public abstract class QuestInventoryBeltMixin {
    @Shadow static void scheduleInventoryCheck(ServerPlayer player,int delay){throw new AssertionError();}

    @Inject(method="tick(Lnet/minecraft/server/MinecraftServer;)V",at=@At("HEAD"),require=1)
    private static void copperline$detectChangedBelt(MinecraftServer server,CallbackInfo callback){
        if(server.getTickCount()%20==0)
            BeltQuestDetection.poll(server.getPlayerList().getPlayers(),player->scheduleInventoryCheck(player,0));
    }
}
