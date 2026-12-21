package dev.zythis.coppermine.client;

import dev.zythis.coppermine.ItemFilters;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

/**
 * This computer's side of the display filters (#243): choices are stored in {@code config/coppermine-view-filters.json}
 * under the signed-in profile, and items are sorted using the creative tabs this player sees.
 */
public final class InventoryFilters {
    private InventoryFilters() {}
    private static ItemFilters.Store store;
    private static ItemFilters.Classifier classifier;

    private static String player() {
        var id = Minecraft.getInstance().getUser().getProfileId();
        return id == null ? "local" : id.toString();
    }

    /** This player's filters for one view, such as "drawer" or "belt_drawer". */
    static ItemFilters.View view(String key) {
        if (store == null) store = new ItemFilters.Store(FMLPaths.CONFIGDIR.get().resolve("coppermine-view-filters.json"));
        return store.view(player(), key);
    }

    static ItemFilters.Classifier classifier() {
        if (classifier != null) return classifier;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null) return ItemFilters.Classifier.withoutTabs();
        classifier = ItemFilters.Classifier.of(player.connection.enabledFeatures(),
            player.canUseGameMasterBlocks() && mc.options.operatorItemsTab().get(), player.level().registryAccess());
        ItemFilters.share(classifier); // an integrated server sorts belt views with the same categories
        return classifier;
    }

    /** Categories come from tags and creative tabs, which change when a server sends its own. */
    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
    public static final class Refresh {
        private Refresh() {}
        @SubscribeEvent public static void tags(TagsUpdatedEvent event) {
            // The integrated server reloads its own tags on another thread; only the client's copy decides categories.
            if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) { classifier = null; ItemFilters.share(null); }
        }
        @SubscribeEvent public static void left(ClientPlayerNetworkEvent.LoggingOut event) { classifier = null; ItemFilters.share(null); }
    }
}
