package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** Actual units manufactured for a player. The shared world ledger can receive a paid order while its author is offline. */
@EventBusSubscriber(modid = "coppermine")
public final class ProductionMastery extends SavedData {
    private static final Factory<ProductionMastery> FACTORY = new Factory<>(ProductionMastery::new, ProductionMastery::load, null);
    private static final ResourceLocation CUT_SHAFTS = ResourceLocation.parse("create:cutting/andesite_alloy");
    private final Map<Credit, Integer> counts = new HashMap<>();

    private static final class Catalog {
        static final Set<ResourceLocation> ITEMS = MiningShop.STOCK.stream()
                .filter(o -> o.shelf() == MiningShop.Shelf.PARTS || o.shelf() == MiningShop.Shelf.MACHINES
                        || o.shelf() == MiningShop.Shelf.GOLEMS)
                .map(MiningShop.Offer::itemId).collect(Collectors.toUnmodifiableSet());
    }

    static boolean tracks(ResourceLocation item) { return Catalog.ITEMS.contains(item); }

    static ProductionMastery of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "coppermine_production_mastery");
    }

    static int count(ServerPlayer player, ResourceLocation item) {
        return count(player, item, IndustrialProfile.active(player.server));
    }

    static int count(ServerPlayer player, ResourceLocation item, IndustrialProfile profile) {
        return of(player.server).units(new Credit(player.getUUID(), profile, item));
    }

    /** Capture the issuer from the server interaction. Never infer the purchaser from a nearby machine or item pickup. */
    static UUID issuer(ServerPlayer player) {
        return player instanceof FakePlayer || player.isCreative() || player.isSpectator() || !player.isAlive()
                ? null : player.getUUID();
    }

    int units(Credit credit) { return counts.getOrDefault(credit, 0); }

    boolean prove(Credit proof) {
        if (!proof(proof.item()) || counts.putIfAbsent(proof, 1) != null) return false;
        setDirty();
        return true;
    }

    /** Entries that record one real event instead of counting units. */
    private static boolean proof(ResourceLocation item) { return MiningProof.key(item) || WorksCredit.key(item); }

    /** A demonstration holds in every difficulty. */
    boolean proven(UUID maker, ResourceLocation proof) {
        for (var profile : IndustrialProfile.values()) if (units(new Credit(maker, profile, proof)) > 0) return true;
        return false;
    }

    private void add(Credit credit, long units) {
        if (units <= 0) return;
        int previous = counts.getOrDefault(credit, 0);
        if (previous == Integer.MAX_VALUE) return;
        counts.put(credit, (int) Math.min(Integer.MAX_VALUE, previous + units));
        setDirty();
    }

    /** Native crafting and Project Table (including the belt) both publish this event once for each paid grid. */
    @SubscribeEvent static void crafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var output = event.getCrafting();
        if (output.isEmpty() || !tracks(BuiltInRegistries.ITEM.getKey(output.getItem()))) return;
        var grid = event.getInventory();
        int inputs = 0;
        for (int slot = 0; slot < grid.getContainerSize(); slot++) {
            var input = grid.getItem(slot);
            if (input.isEmpty()) continue;
            if (input.is(output.getItem())) return;
            inputs++;
        }
        // One-cell conversions include unpacking purchased alloy blocks and rotating gearboxes.
        if (inputs >= 2) made(player, output);
    }

    /** Called only after Create consumed the held ingredient for an in-world application. */
    public static void applied(ServerPlayer player, BlockState result) {
        if (AllBlocks.ANDESITE_CASING.has(result) || AllBlocks.BRASS_CASING.has(result)
                || AllBlocks.COPPER_CASING.has(result)) made(player, new ItemStack(result.getBlock()));
    }

    private static void made(ServerPlayer player, ItemStack output) {
        var maker = issuer(player);
        var item = BuiltInRegistries.ITEM.getKey(output.getItem());
        if (maker != null && tracks(item))
            of(player.server).add(new Credit(maker, IndustrialProfile.active(player.server), item), output.getCount());
    }

    /** Capture attribution at payment. Blocked output, reselection and a later mode change cannot transfer it. */
    static Credit paid(ServerLevel level, UUID issuer, WorkshopPlanner.Producer producer) {
        if (issuer == null || producer == null || producer.outputs().size() != 1) return null;
        var output = producer.outputs().getFirst();
        var item = BuiltInRegistries.ITEM.getKey(output.getItem());
        if (WorkshopRecipePolicy.consumesGoal(producer, output)) return null;
        var proof = MiningProof.workshop(producer, output);
        if (proof == null) proof = WorksCredit.workshop(producer);
        if (proof != null) item = proof;
        // The saw genuinely processes one alloy into shafts. Every other supported construction consumes multiple inputs.
        else if (!tracks(item) || producer.inputs().size() < 2 && !producer.id().equals(CUT_SHAFTS)) return null;
        var online = level.getServer().getPlayerList().getPlayer(issuer);
        if (online != null && issuer(online) == null) return null;
        return new Credit(issuer, IndustrialProfile.active(level.getServer()), item);
    }

    record Credit(UUID maker, IndustrialProfile profile, ResourceLocation item) {
        void delivered(ServerLevel level, List<ItemStack> products, int runs) {
            if (WorksCredit.key(item)) {
                if (runs > 0 && products.stream().anyMatch(stack -> !stack.isEmpty()) && of(level.getServer()).prove(this))
                    WorksCredit.announce(level.getServer(), maker);
                return;
            }
            if (MiningProof.key(item)) {
                if (runs > 0 && products.stream().anyMatch(stack -> !stack.isEmpty() && MiningProof.matches(item, stack)))
                    of(level.getServer()).prove(this);
                return;
            }
            long units = 0;
            for (var stack : products)
                if (!stack.isEmpty() && item.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()))) units += stack.getCount();
            of(level.getServer()).add(this, units * runs);
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putUUID("Maker", maker);
            tag.putString("Profile", profile.id());
            tag.putString("Item", item.toString());
            return tag;
        }

        static Credit read(CompoundTag tag) {
            if (!tag.hasUUID("Maker")) return null;
            var item = ResourceLocation.tryParse(tag.getString("Item"));
            if (item == null || !tracks(item) && !proof(item)) return null;
            for (var profile : IndustrialProfile.values())
                if (profile.id().equals(tag.getString("Profile"))) return new Credit(tag.getUUID("Maker"), profile, item);
            return null;
        }
    }

    static ProductionMastery load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new ProductionMastery();
        for (var row : tag.getList("Production", Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) row;
            var credit = Credit.read(saved);
            int units = saved.getInt("Units");
            if (credit != null && units > 0) data.counts.merge(credit, units, Math::max);
        }
        return data;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var rows = new ListTag();
        counts.forEach((credit, units) -> {
            var row = credit.save();
            row.putInt("Units", units);
            rows.add(row);
        });
        tag.put("Production", rows);
        return tag;
    }
}
