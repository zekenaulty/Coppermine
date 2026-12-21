package dev.zythis.coppermine;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Successful rod catches join Harvesting; native fishing loot and rod costs retain their own transaction. */
@EventBusSubscriber(modid = "coppermine")
public final class HarvestFishing {
    private static final String CREDITED = "CoppermineHarvestCatchCredited";
    private record Catch(ServerPlayer player, BlockPos position, ItemFishedEvent event, List<ItemStack> loot) { }
    private static final Map<FishingHook, Catch> PENDING = new IdentityHashMap<>();

    private HarvestFishing() { }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void caught(ItemFishedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !PassiveSkillEffects.eligible(player)
                || event.getHookEntity().getPlayerOwner() != player
                || event.getHookEntity().getPersistentData().getBoolean(CREDITED)
                || event.getDrops().stream().allMatch(ItemStack::isEmpty)) return;
        // Native dropped entities share the event's stack objects and may be merged or collected before the tick ends.
        var loot = event.getDrops().stream().filter(stack -> !stack.isEmpty()).map(ItemStack::copy).toList();
        PENDING.putIfAbsent(event.getHookEntity(), new Catch(player, event.getHookEntity().blockPosition(), event, loot));
    }

    @SubscribeEvent public static void finish(ServerTickEvent.Post event) {
        var catches = List.copyOf(PENDING.values());
        PENDING.clear();
        for (var caught : catches) {
            var hook = caught.event().getHookEntity();
            // Even a later LOWEST listener may cancel this catch. Never edit or duplicate the native loot list.
            if (caught.event().isCanceled() || !PassiveSkillEffects.eligible(caught.player())
                    || hook.getPlayerOwner() != caught.player() || hook.getPersistentData().getBoolean(CREDITED)) continue;
            hook.getPersistentData().putBoolean(CREDITED, true);
            HarvestSkill.onFishing(caught.player(), caught.position(), caught.loot());
        }
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        PENDING.values().removeIf(caught -> caught.player() == event.getEntity());
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { PENDING.clear(); }
}
