package dev.zythis.coppermine;

import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundContainerClosePacket;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Finish an equipped-host pickup after its native click packet has completed against the old menu. */
@EventBusSubscriber(modid="coppermine")
final class BeltCursorInventoryTransition {
    private record Pending(AbstractContainerMenu source,ItemStack cursor) {}
    private static final Map<ServerPlayer,Pending> PENDING=new IdentityHashMap<>();

    private BeltCursorInventoryTransition(){}

    static void defer(ServerPlayer player,AbstractContainerMenu source,ItemStack cursor){
        if(player.containerMenu!=source||source.getCarried()!=cursor||!cursor.is(BeltContent.BELT.get()))return;
        PENDING.put(player,new Pending(source,cursor));
        // execute() may run inline on the server thread. tell() always queues, so the native handler
        // finishes applying this packet's changed slots and remote cursor to its original menu first.
        player.server.tell(new TickTask(player.server.getTickCount(),()->finishPending(player)));
    }

    static void finishPending(ServerPlayer player){
        var pending=PENDING.remove(player);
        if(pending==null||!player.isAlive()||player.isSpectator()||player.hasDisconnected()
                ||player.containerMenu!=pending.source()||pending.source().getCarried()!=pending.cursor()
                ||!player.inventoryMenu.getCarried().isEmpty()||!pending.cursor().is(BeltContent.BELT.get())
                ||pending.cursor().getCount()!=1)return;
        var source=pending.source();
        // Native removed() would otherwise insert/drop the cursor before transferState runs.
        source.setCarried(ItemStack.EMPTY);
        player.doCloseContainer();
        player.inventoryMenu.setCarried(pending.cursor());
        player.inventoryMenu.broadcastFullState();
        // Container zero accepts its authoritative contents while the old screen is still visible.
        // Close and reopen together so an intervening world-screen tick cannot retire a return visit.
        player.connection.send(new ClientboundBundlePacket(List.of(
                new ClientboundContainerClosePacket(source.containerId),
                new ClientboundCustomPayloadPacket(new BeltCursorInventoryPayload(source.containerId)))));
    }

    // Both native tick paths can close an invalid menu. These idempotent fallbacks preserve the cursor
    // even if a queued task has not run before the player's next entity or connection tick.
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    static void entityTick(EntityTickEvent.Pre event){
        if(event.getEntity() instanceof ServerPlayer player)finishPending(player);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    static void playerTick(PlayerTickEvent.Pre event){
        if(event.getEntity() instanceof ServerPlayer player)finishPending(player);
    }
    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event){PENDING.remove(event.getEntity());}
    @SubscribeEvent static void dimension(PlayerEvent.PlayerChangedDimensionEvent event){PENDING.remove(event.getEntity());}
    @SubscribeEvent static void stopped(ServerStoppedEvent event){PENDING.clear();}
}
