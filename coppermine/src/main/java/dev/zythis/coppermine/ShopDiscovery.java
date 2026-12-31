package dev.zythis.coppermine;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent.AdvancementProgressEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Personal first-possession facts. Discovery never spends, removes, or manufactures the witnessed item. */
@EventBusSubscriber(modid="coppermine")
public final class ShopDiscovery {
    private static final String PREFIX="obtained:";
    private static final Set<ResourceLocation> TRACKED=MiningShop.STOCK.stream()
        .flatMap(offer->offer.unlock().stream()).flatMap(java.util.Collection::stream)
        .filter(condition->condition.startsWith(PREFIX))
        .map(condition->ResourceLocation.parse(condition.substring(PREFIX.length())))
        .collect(Collectors.toUnmodifiableSet());

    private ShopDiscovery() {}

    /** Shared with the generated inventory_changed advancements; namespaces cannot collide. */
    static String fact(ResourceLocation item){return "shop/discovered/"+item.getNamespace()+"/"+item.getPath();}
    static boolean known(ServerPlayer player,ResourceLocation item){return Copperline.has(player,fact(item));}
    private static boolean eligible(ServerPlayer player){
        return !(player instanceof FakePlayer)&&player.isAlive()&&!player.isSpectator();
    }

    /** Only successful native acquisition/delivery paths call this with the actual accepted item. */
    static boolean observe(ServerPlayer player,ItemStack stack){
        if(!eligible(player)||stack.isEmpty())return false;
        var item=BuiltInRegistries.ITEM.getKey(stack.getItem());
        if(!TRACKED.contains(item))return false;
        var advancement=player.server.getAdvancements().get(Copperline.id(fact(item)));
        return advancement!=null&&player.getAdvancements().award(advancement,"witnessed");
    }

    /** Read only actual held/worn Stock, never a preview copy, filter, paid process queue, or nested carrier. */
    static int observeBelt(ServerPlayer player,ItemStack belt){
        if(!eligible(player)||!belt.is(BeltContent.BELT.get())
                ||belt!=BeltContent.equipped(player)&&belt!=player.getMainHandItem()&&belt!=player.getOffhandItem())return 0;
        var stock=BeltContent.storage(BeltContent.read(belt),player.registryAccess());
        int fresh=0;
        for(int slot=0;slot<stock.size();slot++)
            if(stock.count(slot)>0&&observe(player,stock.preview(slot)))fresh++;
        return fresh;
    }

    /** Backfills existing saves and synchronizes direct buy/show requests before checking a gate. */
    static int reconcile(ServerPlayer player){
        if(!eligible(player))return 0;
        WorksCredit.sync(player);
        int fresh=0;
        for(int slot=0;slot<player.getInventory().getContainerSize();slot++)
            if(observe(player,player.getInventory().getItem(slot)))fresh++;
        if(observe(player,player.containerMenu.getCarried()))fresh++;
        Set<ItemStack> belts=Collections.newSetFromMap(new IdentityHashMap<>());
        belts.add(BeltContent.equipped(player));belts.add(player.getMainHandItem());belts.add(player.getOffhandItem());
        for(var belt:belts)fresh+=observeBelt(player,belt);
        return fresh;
    }

    @SubscribeEvent static void crafted(PlayerEvent.ItemCraftedEvent event){
        if(event.getEntity() instanceof ServerPlayer player)observe(player,event.getCrafting());
    }
    @SubscribeEvent static void smelted(PlayerEvent.ItemSmeltedEvent event){
        if(event.getEntity() instanceof ServerPlayer player)observe(player,event.getSmelting());
    }
    @SubscribeEvent static void pickedUp(ItemEntityPickupEvent.Post event){
        if(event.getPlayer() instanceof ServerPlayer player
                &&event.getOriginalStack().getCount()>event.getCurrentStack().getCount())
            observe(player,event.getOriginalStack());
    }
    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent event){
        if(event.getEntity() instanceof ServerPlayer player&&eligible(player)){
            reconcile(player);MiningShop.restock(player);
        }
    }
    @SubscribeEvent static void discovered(AdvancementProgressEvent event){
        var id=event.getAdvancement().id();
        if(event.getProgressType()==AdvancementProgressEvent.ProgressType.GRANT&&event.getAdvancementProgress().isDone()
                &&id.getNamespace().equals("coppermine")&&id.getPath().startsWith("shop/discovered/")
                &&event.getEntity() instanceof ServerPlayer player&&eligible(player))MiningShop.restock(player);
    }
}
