package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A read-only receipt for personal fabrication lessons. One gauge or depot can sign several in one tick. */
@EventBusSubscriber(modid = "coppermine")
final class PlanUnlocks {
    private record Change(int before, int after) {}
    private static final Map<ServerPlayer, Change> PENDING = new IdentityHashMap<>();

    private PlanUnlocks() {}

    static void changed(ServerPlayer player, int before, int after) {
        PENDING.merge(player, new Change(before, after), (first, last) -> new Change(first.before(), last.after()));
    }

    /** Login also recovers knowledge from old fabrication receipts. Those plans are already the player's. */
    static void baseline(ServerPlayer player) {
        IntegrationPlan.Mastery.earned(player);
        PENDING.remove(player);
    }

    static List<Item> take(ServerPlayer player) {
        var change = PENDING.remove(player);
        if (change == null) return List.of();
        // Use the active profile's plans. Alternative layouts for an already available output teach nothing new.
        var opened = new HashSet<Item>();
        var known = new HashSet<Item>();
        for (var holder : player.serverLevel().getRecipeManager().getAllRecipesFor(IntegrationContent.PLANS.get())) {
            var plan = (IntegrationPlan) holder.value();
            if (plan.missing(change.after()) != 0) continue;
            var item = plan.getResultItem(player.registryAccess()).getItem();
            if (plan.missing(change.before()) == 0) known.add(item);
            else opened.add(item);
        }
        opened.removeAll(known);
        return opened.stream().sorted(Comparator.comparing(BuiltInRegistries.ITEM::getKey)).toList();
    }

    static Component notice(List<Item> plans) {
        var names = new ArrayList<Component>();
        var tiers = CompoundGearboxContent.TIERS;
        boolean series = tiers.stream().allMatch(tier -> plans.contains(tier.get().asItem()));
        if (series) names.add(Component.literal("Compound Gearbox (" + tiers.getFirst().get().ratio()
                + "×–" + tiers.getLast().get().ratio() + "×)"));
        for (var item : plans) {
            if (series && tiers.stream().anyMatch(tier -> item == tier.get().asItem())) continue;
            names.add(item.getDescription());
        }
        var line = Component.literal("New Project Table " + (plans.size() == 1 ? "plan" : "plans") + " · ")
                .withStyle(ChatFormatting.GOLD);
        for (int i = 0; i < Math.min(4, names.size()); i++) {
            if (i > 0) line.append(", ");
            line.append(names.get(i).copy().withStyle(ChatFormatting.AQUA));
        }
        if (names.size() > 4) line.append(Component.literal(" + " + (names.size() - 4) + " more · see quest book")
                .withStyle(ChatFormatting.GRAY));
        return line;
    }

    @SubscribeEvent static void flush(ServerTickEvent.Post event) {
        if (PENDING.isEmpty()) return;
        for (var player : List.copyOf(PENDING.keySet())) {
            if (event.getServer().getPlayerList().getPlayer(player.getUUID()) != player) {
                PENDING.remove(player);
                continue;
            }
            if (net.neoforged.fml.ModList.get().isLoaded("ftbquests"))
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player,
                    new QuestClaims.Knowledge(PENDING.get(player).after()));
            var plans = take(player);
            if (!plans.isEmpty()) player.sendSystemMessage(notice(plans));
        }
    }

    @SubscribeEvent static void stopped(ServerStoppedEvent event) { PENDING.clear(); }
}
