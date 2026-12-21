package dev.zythis.coppermine;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** One bond survives packing, travel and recovery. Each issued packed item has a revocable ticket. */
@EventBusSubscriber(modid = "coppermine")
final class CompanionRecovery extends SavedData {
    static final String LOST = "homestead/companion_lost", RECLAIMED = "homestead/companion_reclaimed";
    static final String BOND = "Bond", TICKET = "BondTicket";
    private static final String DROP_BOND = "CopperlineCompanionDrop";
    private static final String DROP_DESTROYED = "CopperlineCompanionDestroyed";

    private enum State { ACTIVE, PACKED, DROPPED, LOST }
    private record Entry(UUID owner, UUID ticket, State state, UUID entity, ItemStack snapshot) {}
    private final Map<UUID, Entry> entries = new LinkedHashMap<>();

    static CompanionRecovery of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(CompanionRecovery::new, CompanionRecovery::load, null), "coppermine_companions");
    }

    static CompanionRecovery load(CompoundTag root, HolderLookup.Provider registries) {
        var data = new CompanionRecovery();
        for (var tag : root.getList("Bonds", Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) tag;
            if (!saved.hasUUID(BOND) || !saved.hasUUID(TICKET) || !saved.hasUUID("Owner")) continue;
            State state;
            try { state = State.valueOf(saved.getString("State")); }
            catch (IllegalArgumentException ignored) { continue; }
            var snapshot = ItemStack.parseOptional(registries, saved.getCompound("Snapshot"));
            data.entries.put(saved.getUUID(BOND), new Entry(saved.getUUID("Owner"), saved.getUUID(TICKET), state,
                    saved.hasUUID("Entity") ? saved.getUUID("Entity") : null, snapshot));
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
        var list = new ListTag();
        entries.forEach((bond, entry) -> {
            var saved = new CompoundTag();
            saved.putUUID(BOND, bond);
            saved.putUUID(TICKET, entry.ticket());
            saved.putUUID("Owner", entry.owner());
            saved.putString("State", entry.state().name());
            if (entry.entity() != null) saved.putUUID("Entity", entry.entity());
            if (!entry.snapshot().isEmpty()) saved.put("Snapshot", entry.snapshot().save(registries));
            list.add(saved);
        });
        root.put("Bonds", list);
        return root;
    }

    private void put(UUID bond, Entry entry) {
        entries.put(bond, entry);
        setDirty();
    }

    static boolean mayDeploy(ServerPlayer player, ItemStack item) {
        var packed = item.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!packed.hasUUID(BOND)) return true;
        var entry = of(player.server).entries.get(packed.getUUID(BOND));
        return entry != null && entry.owner().equals(player.getUUID()) && entry.state() == State.PACKED
                && packed.hasUUID(TICKET) && entry.ticket().equals(packed.getUUID(TICKET));
    }

    static void deployed(ServerLevel level, CompanionGolem golem) {
        golem.ensureBond();
        of(level.getServer()).put(golem.bond(), new Entry(golem.operator(), golem.ticket(), State.ACTIVE,
                golem.getUUID(), ItemStack.EMPTY));
    }

    static boolean active(ServerLevel level, CompanionGolem golem) {
        if (golem.operator() == null) return true;
        golem.ensureBond();
        var entry = of(level.getServer()).entries.get(golem.bond());
        if (entry == null) {
            // Existing worlds first register their already-deployed companions here.
            deployed(level, golem);
            return true;
        }
        return matches(golem, entry);
    }

    private static boolean matches(CompanionGolem golem, Entry entry) {
        return entry != null && entry.state() == State.ACTIVE && entry.owner().equals(golem.operator())
                && entry.ticket().equals(golem.ticket()) && golem.getUUID().equals(entry.entity());
    }

    static ItemStack pack(ServerLevel level, CompanionGolem golem) {
        if (golem.operator() == null) return golem.packedSnapshot();
        if (!active(level, golem)) return ItemStack.EMPTY;
        golem.renewTicket();
        var item = golem.packedSnapshot();
        of(level.getServer()).put(golem.bond(), new Entry(golem.operator(), golem.ticket(), State.PACKED, null, item.copy()));
        return item;
    }

    static void failedDrop(ServerLevel level, CompanionGolem golem, ItemStack snapshot) {
        var data = of(level.getServer());
        var entry = data.entries.get(golem.bond());
        if (entry != null && entry.state() == State.PACKED && entry.ticket().equals(golem.ticket()))
            data.markLost(level.getServer(), golem.bond(), entry, snapshot);
    }

    @SubscribeEvent static void trackDrop(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ItemEntity drop)
                || !drop.getItem().is(CompanionContent.COMPANION.get())) return;
        var packed = drop.getItem().getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        if (!packed.hasUUID(BOND) || !packed.hasUUID(TICKET)) return;
        var data = of(level.getServer());
        var bond = packed.getUUID(BOND);
        var entry = data.entries.get(bond);
        if (entry == null || !entry.ticket().equals(packed.getUUID(TICKET))) return;
        if (entry.state() == State.PACKED) {
            data.put(bond, new Entry(entry.owner(), entry.ticket(), State.DROPPED, drop.getUUID(), drop.getItem().copy()));
        } else if (entry.state() != State.DROPPED || !drop.getUUID().equals(entry.entity())) return;
        drop.getPersistentData().putUUID(DROP_BOND, bond);
    }

    static void markDestroyed(ItemEntity drop) {
        if (!drop.level().isClientSide()) drop.getPersistentData().putBoolean(DROP_DESTROYED, true);
    }

    @SubscribeEvent static void removed(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var reason = event.getEntity().getRemovalReason();
        if (reason == null || !reason.shouldDestroy()) return;
        if (event.getEntity() instanceof ItemEntity drop && drop.getPersistentData().hasUUID(DROP_BOND)) {
            var data = of(level.getServer());
            var bond = drop.getPersistentData().getUUID(DROP_BOND);
            var entry = data.entries.get(bond);
            if (entry == null || entry.state() != State.DROPPED || !drop.getUUID().equals(entry.entity())) return;
            // Collectors can copy a stack into storage and discard the original entity with its stack intact.
            // Require damage, explicit death, expiration, or the same void boundary used by Entity.checkBelowWorld.
            boolean destroyed = reason == Entity.RemovalReason.KILLED || drop.getPersistentData().getBoolean(DROP_DESTROYED)
                    || drop.getAge() >= drop.lifespan || drop.getY() < level.getMinBuildHeight() - 64;
            if (!drop.getItem().isEmpty() && destroyed) data.markLost(level.getServer(), bond, entry, drop.getItem());
            else data.put(bond, new Entry(entry.owner(), entry.ticket(), State.PACKED, null, entry.snapshot()));
        } else if (event.getEntity() instanceof CompanionGolem golem && golem.operator() != null) {
            var data = of(level.getServer());
            var entry = data.entries.get(golem.bond());
            if (matches(golem, entry)) data.markLost(level.getServer(), golem.bond(), entry, golem.packedSnapshot());
        }
    }

    private void markLost(MinecraftServer server, UUID bond, Entry entry, ItemStack snapshot) {
        put(bond, new Entry(entry.owner(), entry.ticket(), State.LOST, null, snapshot.copy()));
        var player = server.getPlayerList().getPlayer(entry.owner());
        if (player != null) notifyLoss(player);
    }

    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && of(player.server).hasLoss(player)) notifyLoss(player);
    }

    boolean hasLoss(ServerPlayer player) {
        return entries.values().stream().anyMatch(entry -> entry.state() == State.LOST && entry.owner().equals(player.getUUID()));
    }

    private static void notifyLoss(ServerPlayer player) {
        Copperline.record(player, LOST);
        Copperline.say(player, "Your companion's bond is recoverable. See The Homestead or use /coppermine companion.");
    }

    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("companion")
                .executes(c -> list(c.getSource().getPlayerOrException()))
                .then(Commands.literal("reclaim").executes(c -> reclaim(c.getSource().getPlayerOrException(), ""))
                        .then(Commands.argument("bond", StringArgumentType.word()).executes(c ->
                                reclaim(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "bond")))))));
    }

    private static int list(ServerPlayer player) {
        var data = of(player.server);
        if (!data.hasLoss(player)) {
            Copperline.say(player, "There are no lost companion bonds to reclaim.");
            return 0;
        }
        data.entries.forEach((bond, entry) -> {
            if (entry.state() == State.LOST && entry.owner().equals(player.getUUID())) {
                Copperline.say(player, entry.snapshot().getHoverName().getString()+" · /coppermine companion reclaim "+bond);
            }
        });
        return 1;
    }

    static int reclaim(ServerPlayer player, String requested) {
        return of(player.server).issue(player, requested);
    }

    int issue(ServerPlayer player, String requested) {
        var matches = entries.entrySet().stream().filter(pair -> pair.getValue().state() == State.LOST
                && pair.getValue().owner().equals(player.getUUID())
                && (requested.isBlank() || pair.getKey().toString().equalsIgnoreCase(requested))).toList();
        if (matches.size() != 1 || !matches.getFirst().getValue().snapshot().is(CompanionContent.COMPANION.get())) {
            Copperline.say(player, "Use /coppermine companion to see which bonds you can reclaim.");
            return 0;
        }
        int slot = player.getInventory().getFreeSlot();
        if (slot < 0 || player.isSpectator() || !player.isAlive()) {
            Copperline.say(player, "Reclaim your companion while alive with an open inventory slot.");
            return 0;
        }
        var match = matches.getFirst();
        var bond = match.getKey();
        var entry = match.getValue();
        var ticket = UUID.randomUUID();
        var item = entry.snapshot().copy();
        CustomData.update(DataComponents.CUSTOM_DATA, item, tag -> tag.putUUID(TICKET, ticket));
        put(bond, new Entry(entry.owner(), ticket, State.PACKED, null, item.copy()));
        player.getInventory().setItem(slot, item);
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        Copperline.record(player, RECLAIMED);
        Copperline.say(player, item.getHoverName().getString()+" returned from the last packed snapshot.");
        return 1;
    }
}
