package dev.zythis.coppermine;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Offline work reads existing signed assignments. Only delivered totals and completed
 * assignment IDs belong to the world. Never rewrite a player file or replace a live ledger. */
@EventBusSubscriber(modid = "coppermine")
final class GolemOrders extends SavedData {
    private final CompoundTag receipts;
    private final Map<UUID, Owner> owners = new HashMap<>();

    private GolemOrders(CompoundTag receipts) { this.receipts = receipts; }

    private static final Factory<GolemOrders> FACTORY = new Factory<>(
                () -> new GolemOrders(new CompoundTag()), (tag, lookup) -> new GolemOrders(tag.getCompound("Pending")),
                null);
    private static final String KEY = "coppermine_golem_orders";

    static GolemOrders of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, KEY);
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider lookup) {
        tag.put("Pending", receipts.copy());
        return tag;
    }

    private static final class Owner {
        CompoundTag data;
        boolean builder;
        long retry, lastUsed;
        final Map<ServerLevel, GolemOperator> actors = new HashMap<>();
    }

    GolemOperator operator(ServerLevel level, UUID id, ServerPlayer live) {
        var state = owners.computeIfAbsent(id, ignored -> new Owner());
        long now = level.getServer().overworld().getGameTime();
        state.lastUsed = now;
        if (live != null) {
            if (!live.isAlive() || !live.mayBuild() || live.isSpectator()) return null;
            var data = Copperline.data(live);
            boolean builder = !live.isCreative();
            if (state.data != data || state.builder != builder) state.actors.clear();
            state.data = data;
            state.builder = builder;
        } else if (state.data == null) {
            if (now < state.retry) return null;
            state.retry = now + 200;
            if (!read(level.getServer(), id, state)) return null;
        }
        return state.actors.computeIfAbsent(level, here -> new GolemOperator(here, id, state.data, state.builder));
    }

    /** One bounded read on first use after logout or server start, including pre-existing worlds.
     * Never use the backup generation: it might still authorize a cancelled assignment. */
    private boolean read(MinecraftServer server, UUID id, Owner state) {
        var file = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(id + ".dat");
        try {
            var tag = NbtIo.readCompressed(file, NbtAccounter.create(64L << 20));
            if (!tag.hasUUID("UUID") || !id.equals(tag.getUUID("UUID")) || !tag.contains("playerGameType", Tag.TAG_INT)
                    || !tag.getCompound("abilities").getBoolean("mayBuild") || !(tag.getFloat("Health") > 0)) return false;
            int mode = tag.getInt("playerGameType");
            if (mode != GameType.SURVIVAL.getId() && mode != GameType.CREATIVE.getId()) return false;
            var data = tag.getCompound("NeoForgeData").getCompound(Player.PERSISTED_NBT_TAG).getCompound("CoppermineCopperline");
            reconcile(id, data.getCompound("VillageCommissions"));
            state.data = data;
            state.builder = mode == GameType.SURVIVAL.getId();
            return true;
        } catch (IOException | net.minecraft.nbt.NbtAccounterException | net.minecraft.ReportedException unreadable) {
            return false;
        }
    }

    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.isFakePlayer()) return;
        var orders = of(player.server);
        var id = player.getUUID();
        orders.owners.remove(id);
        if (!orders.receipts.contains(id.toString())) return;
        orders.reconcile(id, VillageCommissions.ledger(player));
        for (var item : orders.receipts.getCompound(id.toString()).getList("Change", Tag.TAG_COMPOUND))
            ItemStack.parse(player.registryAccess(), item).ifPresent(player.getInventory()::placeItemBackInInventory);
        orders.receipts.remove(id.toString());
        orders.setDirty();
    }

    // Otherwise every owner who ever ran a job could retain a player and a ledger until restart.
    // Receipts are independent of the actor cache and will be applied again on a cache miss.
    @SubscribeEvent static void expire(ServerTickEvent.Post event) {
        var level = event.getServer().overworld();
        long now = level.getGameTime();
        if (now % 1200 != 0) return;
        var orders = level.getDataStorage().get(FACTORY, KEY);
        if (orders != null) orders.owners.values().removeIf(owner -> now - owner.lastUsed >= 1200);
    }

    @SubscribeEvent static void unload(LevelEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var world = level.getServer().overworld();
        if (world == null || world == level) return;
        var orders = world.getDataStorage().get(FACTORY, KEY);
        if (orders != null) orders.owners.values().forEach(state -> state.actors.remove(level));
    }

    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !player.isFakePlayer())
            of(player.server).owners.remove(player.getUUID());
    }

    private static CompoundTag pending(ServerPlayer actor) {
        if (!(actor instanceof GolemOperator) || actor.server.getPlayerList().getPlayer(actor.getUUID()) != null) return null;
        var orders = of(actor.server);
        orders.setDirty();
        return Copperline.child(orders.receipts, actor.getStringUUID());
    }

    /** The drawer normally takes all change. If a placement hook filled it, preserve the
     * same fallback as a live build. A worksite inventory must never carry items into a job. */
    static void returnChange(ServerPlayer actor) {
        if (!(actor instanceof GolemOperator) || actor.getInventory().isEmpty()) return;
        var live = actor.server.getPlayerList().getPlayer(actor.getUUID());
        var receipt = pending(actor);
        var change = receipt == null ? new ListTag() : receipt.getList("Change", Tag.TAG_COMPOUND);
        for (int slot = 0; slot < actor.getInventory().getContainerSize(); slot++) {
            var item = actor.getInventory().removeItemNoUpdate(slot);
            if (item.isEmpty()) continue;
            if (live != null) live.getInventory().placeItemBackInInventory(item);
            else change.add(item.save(actor.registryAccess()));
        }
        if (receipt != null) receipt.put("Change", change);
    }

    static void delivered(ServerPlayer actor, UUID project, UUID worker, int total) {
        var pending = pending(actor);
        if (pending == null) return;
        var entry = Copperline.child(pending, project.toString());
        entry.putUUID("Worker", worker);
        entry.putInt("Delivered", total);
    }

    static void finished(ServerPlayer actor, CompoundTag plot, boolean personal) {
        if (!plot.hasUUID("ConstructionAssignment")) return;
        var pending = pending(actor);
        if (pending != null) pending.putBoolean(plot.getUUID("ConstructionAssignment").toString(), personal);
    }

    private void reconcile(UUID id, CompoundTag ledger) {
        var entries = receipts.getCompound(id.toString());
        if (entries.isEmpty()) return;
        for (var entry : VillageProjects.all(ledger).toList()) {
            var plot = entry.data();
            if (entry.slot().equals(VillageIndustry.ACTIVE) && plot.hasUUID("Id") && plot.hasUUID("Worker")) {
                var trip = entries.getCompound(plot.getUUID("Id").toString());
                if (trip.hasUUID("Worker") && trip.getUUID("Worker").equals(plot.getUUID("Worker")))
                    plot.putInt("Delivered", Math.max(plot.getInt("Delivered"), trip.getInt("Delivered")));
            }
            if (!plot.hasUUID("ConstructionAssignment")) continue;
            var token = plot.getUUID("ConstructionAssignment").toString();
            if (!entries.contains(token, Tag.TAG_BYTE)) continue;
            if (entry.slot().equals(Blueprints.PERSONAL) && entries.getBoolean(token)) {
                VillageProjects.remove(ledger, plot);
            } else if (entry.commission() && !entries.getBoolean(token)) {
                plot.putBoolean("Built", true);
                plot.putBoolean("Consumed", true);
                plot.remove("OriginalSheet");
            }
        }
    }
}
