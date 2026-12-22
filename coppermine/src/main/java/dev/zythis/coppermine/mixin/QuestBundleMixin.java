package dev.zythis.coppermine.mixin;

import dev.zythis.coppermine.QuestBundles;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

/**
 * FTB Quests reads its book from one config folder, fixed when the server has started (#432). Point it at the bundle built
 * for this world's industrial profile. Every later save, translation and file removal follows the same folder.
 */
@Pseudo
@Mixin(targets="dev.ftb.mods.ftbquests.quest.ServerQuestFile",remap=false)
public abstract class QuestBundleMixin {
    @Shadow @Final public MinecraftServer server;

    // FTB Quests 2101.1.39, pinned in mods.lock.json, sets the folder in load(boolean, boolean) from this constant alone.
    // Keep the required match: an upstream change must be reviewed, not silently skipped.
    @ModifyConstant(method="load(ZZ)V",constant=@Constant(stringValue="ftbquests/quests"),require=1)
    private String copperline$profileBundle(String folder){
        return QuestBundles.forServer(server);
    }
}
