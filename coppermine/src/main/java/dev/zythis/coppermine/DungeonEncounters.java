package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;

/** Ambient danger belongs outside the Hold and authored vault courts; trial guards use explicit triggers. */
@EventBusSubscriber(modid="coppermine")
public final class DungeonEncounters {
    private DungeonEncounters() {}
    static boolean warded(DungeonLayout layout,BlockPos pos) {
        int deck=Math.floorDiv(pos.getY()-DungeonLayout.LOWEST,DungeonLayout.DECK)*DungeonLayout.DECK+DungeonLayout.LOWEST;
        if(deck<DungeonLayout.LOWEST||deck>DungeonLayout.HIGHEST)return false;
        int x=Math.floorDiv(pos.getX(),DungeonLayout.ROOM),z=Math.floorDiv(pos.getZ(),DungeonLayout.ROOM);
        return layout.vault(x,deck,z)||DungeonLayout.reservedHome(x,z,deck);
    }
    @SubscribeEvent static void ambient(FinalizeSpawnEvent event) {
        if(!(event.getEntity() instanceof Enemy)||event.getLevel().getLevel().dimension()!=DungeonContent.WORLD)return;
        var type=event.getSpawnType();
        if(type==MobSpawnType.COMMAND||type==MobSpawnType.SPAWN_EGG||type==MobSpawnType.DISPENSER||type==MobSpawnType.BUCKET)return;
        if(warded(new DungeonLayout(event.getLevel().getLevel().getSeed()),event.getEntity().blockPosition()))event.setSpawnCancelled(true);
    }
    @SubscribeEvent static void preserveGuardian(LivingConversionEvent.Pre event) {
        // A guardian has one stable roster identity; water conversion must not create an untracked replacement.
        var data=event.getEntity().getPersistentData();
        if(data.contains(SurveyVault.MARK)&&data.getCompound(SurveyVault.MARK).getBoolean("Scripted"))event.setCanceled(true);
    }
}
