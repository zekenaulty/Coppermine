package dev.zythis.coppermine;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;

/**
 * Blocking a mob's spawn without leaving it seated on anything (#388).
 *
 * <p>NeoForge's {@code setSpawnCancelled} keeps a mob out of the level but still runs its {@code finalizeSpawn}. A baby
 * zombie's seats it on a chicken: a nearby one it marks as a jockey, or a new one it adds to the level. The chicken then
 * carries a rider that never joined. Nothing shows until the chunk saves, when the chicken writes the rider into its
 * passengers, and the next load brings back a real chicken jockey. {@link #block} skips that setup as well, and a refused
 * mob always lets go of its mount and its riders, whoever seated it.
 */
@EventBusSubscriber(modid = "coppermine")
public final class BlockedSpawns {
    private BlockedSpawns() {}

    /** Keeps the event's mob out of the level and skips its own setup, which could seat it on a mount that does join. */
    public static void block(FinalizeSpawnEvent event) {
        event.setSpawnCancelled(true);
        event.setCanceled(true);
    }

    /**
     * NeoForge refuses a spawn-cancelled mob when it tries to join. Some callers seat it first (the skeleton-horse trap
     * seats its blocked riders after their setup), so it must not stay on a mount, or keep riders, that join.
     */
    @SubscribeEvent(priority = EventPriority.LOWEST, receiveCanceled = true)
    static void refused(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Mob mob) || !mob.isSpawnCancelled()) return;
        letGo(mob);
        mob.ejectPassengers();
    }

    /** Unseats {@code rider}. A chicken it rode as a jockey becomes an ordinary chicken again, so it no longer despawns. */
    static void letGo(Entity rider) {
        if (rider.getVehicle() instanceof Chicken chicken && chicken.isChickenJockey()) chicken.setChickenJockey(false);
        rider.stopRiding();
    }
}
