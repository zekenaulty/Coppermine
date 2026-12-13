package dev.mycraft.copperline;

import java.util.ArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.WrittenBookContent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

@EventBusSubscriber(modid = "mycraft")
final class GolemRadio {
    private GolemRadio() {}

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void workshop(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown() || event.getHand() != InteractionHand.MAIN_HAND
                || event.getUseItem() == TriState.FALSE || event.getUseBlock() == TriState.FALSE) return;
        var item = event.getItemStack();
        boolean pairing = item.is(CompanionContent.RADIO.get());
        if (!pairing && !item.is(Items.BOOK)) return;
        var pos = event.getPos();
        var table = ProjectTableEntity.at(event.getLevel(), pos);
        if (table == null || !table.hasModule(StationModule.SURVEY_RECEIVER)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (!player.canInteractWithBlock(pos, 0) || !table.canOpen(player)
                || !IntegrationContent.mayModify(player, pos, event.getHand())) {
            Copperline.say(player, "This workshop's survey receiver is protected.");
            return;
        }
        if (pairing) {
            pair(player, table, item);
            Copperline.say(player, "Radio paired. Use it on your Companion Golem or a docked worker.");
        } else {
            collect(player, table, item);
        }
    }

    static void pair(ServerPlayer player, ProjectTableEntity table, ItemStack radio) {
        var tag = new CompoundTag();
        tag.putString("World", player.level().dimension().location().toString());
        tag.putLong("Pos", table.getBlockPos().asLong());
        tag.putUUID("Receiver", table.survey.pair());
        tag.putUUID("Operator", player.getUUID());
        radio.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        table.setChanged();
    }

    static boolean paired(ItemStack radio, ServerPlayer player) {
        var link = link(radio);
        return link.hasUUID("Receiver") && link.hasUUID("Operator")
                && link.getUUID("Operator").equals(player.getUUID()) && link.contains("Pos", Tag.TAG_LONG);
    }

    private static CompoundTag link(ItemStack radio) {
        return radio.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
    }

    static ProjectTableEntity receiver(ServerPlayer player, ItemStack radio) {
        var link = link(radio);
        if (!radio.is(CompanionContent.RADIO.get()) || !link.hasUUID("Receiver") || !link.hasUUID("Operator")
                || !link.getUUID("Operator").equals(player.getUUID()) || !link.contains("Pos", Tag.TAG_LONG)) return null;
        var world = ResourceLocation.tryParse(link.getString("World"));
        if (world == null) return null;
        var level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, world));
        var pos = BlockPos.of(link.getLong("Pos"));
        if (level == null || !level.hasChunkAt(pos) || !StationEndpoint.canAccess(player, level, pos, InteractionHand.MAIN_HAND)) return null;
        var table = ProjectTableEntity.at(level, pos);
        return table != null && table.hasModule(StationModule.SURVEY_RECEIVER) && table.canOpen(player)
                && link.getUUID("Receiver").equals(table.survey.receiver()) ? table : null;
    }

    static boolean transmit(ServerPlayer player, ItemStack radio, WorkshopSurvey pending) {
        long now = WorkshopSurvey.now(player.serverLevel());
        pending.prune(now);
        var entries = pending.entries(now).reversed();
        if (entries.isEmpty()) return false;
        var table = receiver(player, radio);
        if (table == null) return false;
        boolean changed = false;
        // Drain older readings first so fresh traffic cannot starve a queued waypoint.
        for (var entry : entries.stream().limit(8).toList()) {
            changed |= table.survey.put(entry, WorkshopSurvey.STATION_LIMIT, now);
            pending.discard(entry.address());
        }
        if (changed) table.setChanged();
        return true;
    }

    private static void collect(ServerPlayer player, ProjectTableEntity table, ItemStack blank) {
        long now = WorkshopSurvey.now(player.serverLevel());
        var entries = table.survey.entries(now);
        if (entries.isEmpty()) {
            Copperline.say(player, "No current survey sightings. Pair a radio and take a golem exploring.");
            return;
        }
        var pages = new ArrayList<Filterable<Component>>();
        pages.add(Filterable.passThrough(Component.literal("Workshop survey\n\n" + entries.size()
                + " recent readings. See the trail in travel order. Named waypoints and sights list time left in the live cache. This book is a snapshot.")));
        addPages(pages, entries.stream().filter(entry -> entry.address().kind() == WorkshopSurvey.Kind.WAYPOINT).toList(), "Waypoints", now);
        addPages(pages, entries.stream().filter(entry -> entry.address().kind() == WorkshopSurvey.Kind.TRAIL).toList().reversed(), "Explore trail", now);
        addPages(pages, entries.stream().filter(entry -> entry.address().kind() == WorkshopSurvey.Kind.BLOCK).toList(), "Key blocks", now);
        var book = new ItemStack(Items.WRITTEN_BOOK);
        book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("Workshop Survey"),
                player.getGameProfile().getName(), 0, pages, true));
        if (!player.getAbilities().instabuild) blank.shrink(1);
        player.getInventory().placeItemBackInInventory(book);
        Copperline.say(player, "Collected " + entries.size() + " readings in a Workshop Survey.");
    }

    private static void addPages(ArrayList<Filterable<Component>> pages, java.util.List<WorkshopSurvey.Observation> entries,
            String title, long now) {
        for (int i = 0; i < entries.size(); i += 2) {
            var page = Component.literal(title + "\n\n");
            for (var entry : entries.subList(i, Math.min(i + 2, entries.size()))) {
                long minutes = Math.ceilDiv(WorkshopSurvey.LIFETIME - (now - entry.seen()), 1200);
                page.append(entry.block() == null ? Component.literal(entry.label()) : BuiltInRegistries.BLOCK.get(entry.block()).getName());
                page.append("\n" + entry.address().position().toShortString() + "\n"
                        + entry.address().dimension() + "\n" + minutes + " min remaining\n\n");
            }
            pages.add(Filterable.passThrough(page));
        }
    }
}
