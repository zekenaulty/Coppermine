package dev.zythis.coppermine;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.MinecraftServer;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.block.EntityBlock;

/**
 * Display-only inventory filters (#243). A view (a station drawer, a belt's drawer) keeps its own choices per player,
 * so they survive closing the screen, logging out and restarting, and never follow another player. Filters only
 * choose which groups a grid shows: crafting, reserves, logistics and stored counts never see them, and Reset brings
 * every item back. The client keeps its store in {@code config/coppermine-view-filters.json}.
 */
public final class ItemFilters {
    private ItemFilters() {}

    /** How one category filters: no effect, show only matching items, or hide matching items. */
    public enum Mode { ANY, ONLY, HIDE;
        public Mode next() { return values()[(ordinal() + 1) % values().length]; }
        String key() { return name().toLowerCase(Locale.ROOT); }
    }

    /**
     * Item categories, decided from the installed game's own data: the creative tabs as the player sees them, the
     * shared {@code c:} and vanilla item tags, and item components. An item may be in several; Other holds the rest.
     */
    public enum Category {
        BUILDING, ORES_METALS, MACHINERY, COMPONENTS, SEEDS_CROPS, FOOD, TOOLS, EQUIPMENT, MISC;
        public String key() { return name().toLowerCase(Locale.ROOT); }
        public Component label() { return Component.translatable("gui.coppermine.filters.category." + key()); }
        public Component help() { return Component.translatable("gui.coppermine.filters.category." + key() + ".help"); }
    }

    private static TagKey<Item> tag(String id) { return ItemTags.create(ResourceLocation.parse(id)); }
    private static final List<TagKey<Item>> BUILDING_TAGS = List.of(tag("minecraft:planks"), tag("minecraft:logs"),
        tag("minecraft:stairs"), tag("minecraft:slabs"), tag("minecraft:walls"), tag("minecraft:wool"),
        tag("minecraft:terracotta"), tag("c:stones"), tag("c:cobblestones"), tag("c:glass_blocks"), tag("c:sandstone_blocks"));
    private static final List<TagKey<Item>> METAL_TAGS = List.of(tag("c:ores"), tag("c:raw_materials"), tag("c:ingots"),
        tag("c:nuggets"), tag("c:storage_blocks"), tag("c:dusts"), tag("c:gems"), tag("minecraft:coals"));
    private static final List<TagKey<Item>> COMPONENT_TAGS = List.of(tag("c:plates"), tag("c:rods"), tag("c:gears"), tag("c:wires"));
    private static final List<TagKey<Item>> SEED_TAGS = List.of(tag("c:seeds"), tag("c:crops"),
        tag("minecraft:villager_plantable_seeds"), tag("minecraft:saplings"));
    private static final List<TagKey<Item>> FOOD_TAGS = List.of(tag("c:foods"));
    private static final List<TagKey<Item>> TOOL_TAGS = List.of(tag("c:tools"));
    private static final List<TagKey<Item>> EQUIPMENT_TAGS = List.of(tag("c:armors"), tag("minecraft:swords"), tag("c:tools/shield"));
    /** Mods whose loose parts count as machine parts when nothing more specific claims them. */
    private static final List<String> MACHINE_MODS = List.of("create", "coppermine");

    private static boolean any(ItemStack stack, List<TagKey<Item>> tags) {
        for (var tag : tags) if (stack.is(tag)) return true;
        return false;
    }

    /** The namespace an item is registered under, which is how the mod filter names it. */
    public static String mod(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace(); }

    /** Sorts items into categories. Build one per session; tags and creative tabs can change when a server sends its own. */
    public static final class Classifier {
        private final Map<Item, EnumSet<Category>> tabs = new HashMap<>();
        // Read by the integrated server's thread too (see forServer), so the cache must be concurrent.
        private final Map<Item, EnumSet<Category>> cache = new ConcurrentHashMap<>();
        private Classifier() {}

        /** Tags and components only. */
        public static Classifier withoutTabs() { return new Classifier(); }

        /** Also the creative tabs, rebuilt as a player with these features and permissions would see them. */
        public static Classifier of(FeatureFlagSet features, boolean operator, HolderLookup.Provider registries) {
            var classifier = new Classifier();
            CreativeModeTabs.tryRebuildTabContents(features, operator, registries);
            classifier.tab(CreativeModeTabs.BUILDING_BLOCKS, Category.BUILDING);
            classifier.tab(CreativeModeTabs.COLORED_BLOCKS, Category.BUILDING);
            classifier.tab(CreativeModeTabs.FUNCTIONAL_BLOCKS, Category.MACHINERY);
            classifier.tab(CreativeModeTabs.REDSTONE_BLOCKS, Category.MACHINERY);
            classifier.tab(CreativeModeTabs.INGREDIENTS, Category.COMPONENTS);
            classifier.tab(CreativeModeTabs.FOOD_AND_DRINKS, Category.FOOD);
            classifier.tab(CreativeModeTabs.TOOLS_AND_UTILITIES, Category.TOOLS);
            classifier.tab(CreativeModeTabs.COMBAT, Category.EQUIPMENT);
            return classifier;
        }
        private void tab(ResourceKey<CreativeModeTab> key, Category category) {
            var tab = BuiltInRegistries.CREATIVE_MODE_TAB.get(key);
            if (tab == null) return;
            for (var stack : tab.getDisplayItems())
                tabs.computeIfAbsent(stack.getItem(), ignored -> EnumSet.noneOf(Category.class)).add(category);
        }

        public EnumSet<Category> categories(ItemStack stack) {
            if (stack.isEmpty()) return EnumSet.noneOf(Category.class);
            return EnumSet.copyOf(cache.computeIfAbsent(stack.getItem(), item -> classify(stack.copyWithCount(1))));
        }

        private EnumSet<Category> classify(ItemStack stack) {
            var item = stack.getItem();
            var inTabs = tabs.get(item);
            var found = inTabs == null ? EnumSet.noneOf(Category.class) : inTabs.clone();
            if (any(stack, BUILDING_TAGS)) found.add(Category.BUILDING);
            if (any(stack, METAL_TAGS)) found.add(Category.ORES_METALS);
            if (any(stack, SEED_TAGS)) found.add(Category.SEEDS_CROPS);
            if (stack.has(DataComponents.FOOD) || any(stack, FOOD_TAGS)) found.add(Category.FOOD);
            if (stack.has(DataComponents.TOOL) || any(stack, TOOL_TAGS)) found.add(Category.TOOLS);
            var slot = stack.getEquipmentSlot();
            if (item instanceof ProjectileWeaponItem || any(stack, EQUIPMENT_TAGS)
                    || slot != null && slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) found.add(Category.EQUIPMENT);
            if (any(stack, COMPONENT_TAGS)) found.add(Category.COMPONENTS);
            if (item instanceof BlockItem block && block.getBlock() instanceof EntityBlock) found.add(Category.MACHINERY);
            if (MACHINE_MODS.contains(BuiltInRegistries.ITEM.getKey(item).getNamespace()) && found.isEmpty())
                found.add(item instanceof BlockItem ? Category.MACHINERY : Category.COMPONENTS);
            // Seeds and saplings sit in the natural blocks tab, not building: keep them out of Building unless tagged so.
            if (found.contains(Category.SEEDS_CROPS) && !any(stack, BUILDING_TAGS)) found.remove(Category.BUILDING);
            if (found.isEmpty()) found.add(Category.MISC);
            return found;
        }
    }

    /** One player's choices for one view. Changes are saved at once. */
    public static final class View {
        private final Store store;
        private final String player, key;
        private final EnumMap<Category, Mode> modes = new EnumMap<>(Category.class);
        private final TreeSet<String> hiddenMods = new TreeSet<>();
        private View(Store store, String player, String key) { this.store = store; this.player = player; this.key = key; }

        public Mode mode(Category category) { return modes.getOrDefault(category, Mode.ANY); }
        public void set(Category category, Mode mode) {
            if (mode == Mode.ANY) modes.remove(category); else modes.put(category, mode);
            store.save(this);
        }
        public boolean hidden(String mod) { return hiddenMods.contains(mod); }
        public void hide(String mod, boolean hide) {
            if (hide ? hiddenMods.add(mod) : hiddenMods.remove(mod)) store.save(this);
        }
        public boolean active() { return !modes.isEmpty() || !hiddenMods.isEmpty(); }
        public void reset() {
            if (!active()) return;
            modes.clear(); hiddenMods.clear(); store.save(this);
        }

        /**
         * Whether a grid shows this item: with any category set to Only it must be in one of them; it must be in no
         * category set to Hide; and its mod must not be hidden. Hide wins over Only.
         */
        public boolean shows(ItemStack stack, Classifier classifier) { return rules().shows(stack, classifier); }
        /** A snapshot of these choices, which a server can apply to a view it lays out itself. */
        public Rules rules() { return new Rules(modes, hiddenMods); }

        private JsonObject json() {
            var out = new JsonObject();
            var categories = new JsonObject();
            modes.forEach((category, mode) -> categories.addProperty(category.key(), mode.key()));
            out.add("categories", categories);
            var mods = new JsonArray();
            hiddenMods.forEach(mods::add);
            out.add("hidden_mods", mods);
            return out;
        }
        private void read(JsonObject in) {
            if (in.has("categories") && in.get("categories").isJsonObject())
                for (var entry : in.getAsJsonObject("categories").entrySet()) {
                    // Names from another version that this one does not know are skipped rather than guessed.
                    Category category = null; Mode mode = null;
                    for (var c : Category.values()) if (c.key().equals(entry.getKey())) category = c;
                    for (var m : Mode.values())
                        if (entry.getValue().isJsonPrimitive() && m.key().equals(entry.getValue().getAsString())) mode = m;
                    if (category != null && mode != null && mode != Mode.ANY) modes.put(category, mode);
                }
            // A hidden mod that is no longer installed stays listed, so it is hidden again if it comes back.
            if (in.has("hidden_mods") && in.get("hidden_mods").isJsonArray())
                for (var mod : in.getAsJsonArray("hidden_mods")) if (mod.isJsonPrimitive()) hiddenMods.add(mod.getAsString());
        }
    }

    /** Filter choices as plain data: what a client sends when the server lays out the filtered view. */
    public record Rules(Map<Category, Mode> modes, Set<String> hiddenMods) {
        public static final Rules NONE = new Rules(Map.of(), Set.of());
        private static final int MAX_MODS = 256;
        public Rules {
            var kept = new EnumMap<Category, Mode>(Category.class);
            modes.forEach((category, mode) -> { if (mode != Mode.ANY) kept.put(category, mode); });
            modes = java.util.Collections.unmodifiableMap(kept);
            hiddenMods = Set.copyOf(hiddenMods);
        }
        public boolean active() { return !modes.isEmpty() || !hiddenMods.isEmpty(); }
        public Mode mode(Category category) { return modes.getOrDefault(category, Mode.ANY); }

        /**
         * Whether a grid shows this item: with any category set to Only it must be in one of them; it must be in no
         * category set to Hide; and its mod must not be hidden. Hide wins over Only.
         */
        public boolean shows(ItemStack stack, Classifier classifier) {
            if (stack.isEmpty()) return false;
            if (!active()) return true;
            if (hiddenMods.contains(mod(stack))) return false;
            var in = classifier.categories(stack);
            boolean only = false, matched = false;
            for (var entry : modes.entrySet()) {
                if (entry.getValue() == Mode.HIDE && in.contains(entry.getKey())) return false;
                if (entry.getValue() == Mode.ONLY) { only = true; matched |= in.contains(entry.getKey()); }
            }
            return !only || matched;
        }

        public static final StreamCodec<FriendlyByteBuf, Rules> CODEC = StreamCodec.of((buf, rules) -> {
            buf.writeVarInt(rules.modes.size());
            rules.modes.forEach((category, mode) -> { buf.writeByte(category.ordinal()); buf.writeByte(mode.ordinal()); });
            var mods = rules.hiddenMods.stream().sorted().limit(MAX_MODS).toList();
            buf.writeVarInt(mods.size());
            for (var mod : mods) buf.writeUtf(mod, 64);
        }, buf -> {
            int n = buf.readVarInt();
            if (n < 0 || n > Category.values().length) throw new DecoderException("Too many filter categories: " + n);
            var modes = new EnumMap<Category, Mode>(Category.class);
            for (int i = 0; i < n; i++) {
                int category = buf.readByte(), mode = buf.readByte();
                if (category < 0 || category >= Category.values().length || mode < 0 || mode >= Mode.values().length)
                    throw new DecoderException("Unknown filter choice " + category + "/" + mode);
                modes.put(Category.values()[category], Mode.values()[mode]);
            }
            int m = buf.readVarInt();
            if (m < 0 || m > MAX_MODS) throw new DecoderException("Too many hidden mods: " + m);
            var mods = new TreeSet<String>();
            for (int i = 0; i < m; i++) mods.add(buf.readUtf(64));
            return new Rules(modes, mods);
        });
    }

    private static volatile Classifier shared;
    private static Classifier dedicated;
    /** The client publishes its classifier so an integrated server sorts exactly as its screens do. */
    public static void share(Classifier classifier) { shared = classifier; }
    /**
     * The classifier a server uses for views it lays out itself. A dedicated server builds its own from the creative
     * tabs; an integrated server must not rebuild them under the client's feet, so it borrows the client's, falling
     * back to tags and components alone until the client has built one.
     */
    public static Classifier forServer(MinecraftServer server) {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isDedicatedServer()) {
            var borrowed = shared;
            return borrowed != null ? borrowed : Classifier.withoutTabs();
        }
        synchronized (ItemFilters.class) {
            if (dedicated == null)
                dedicated = Classifier.of(server.getWorldData().enabledFeatures(), false, server.registryAccess());
            return dedicated;
        }
    }
    /** Tags changed: rebuild on next use. */
    public static void forgetServer() { synchronized (ItemFilters.class) { dedicated = null; } }
    @net.neoforged.fml.common.EventBusSubscriber(modid = "coppermine")
    public static final class ServerRefresh {
        private ServerRefresh() {}
        @net.neoforged.bus.api.SubscribeEvent
        public static void tags(net.neoforged.neoforge.event.TagsUpdatedEvent event) {
            if (event.getUpdateCause() == net.neoforged.neoforge.event.TagsUpdatedEvent.UpdateCause.SERVER_DATA_LOAD) forgetServer();
        }
    }

    /** Saved filter choices: {@code players.<profile id>.<view key>} in one JSON file. */
    public static final class Store {
        private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
        private final Path path;
        private final Map<String, View> views = new HashMap<>();
        private JsonObject file;
        public Store(Path path) { this.path = path; }

        public View view(String player, String key) {
            return views.computeIfAbsent(player + "\u0000" + key, ignored -> {
                var view = new View(this, player, key);
                var players = load().getAsJsonObject("players");
                if (players.has(player) && players.get(player).isJsonObject()) {
                    var mine = players.getAsJsonObject(player);
                    if (mine.has(key) && mine.get(key).isJsonObject()) view.read(mine.getAsJsonObject(key));
                }
                return view;
            });
        }

        private JsonObject load() {
            if (file != null) return file;
            file = new JsonObject();
            try {
                if (Files.exists(path)) {
                    var parsed = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8));
                    if (parsed.isJsonObject()) file = parsed.getAsJsonObject();
                }
            } catch (IOException | RuntimeException ignored) {
                // A damaged file starts empty; the next change rewrites it.
            }
            if (!file.has("players") || !file.get("players").isJsonObject()) file.add("players", new JsonObject());
            file.addProperty("version", 1);
            return file;
        }

        private void save(View view) {
            var players = load().getAsJsonObject("players");
            var mine = players.has(view.player) && players.get(view.player).isJsonObject()
                ? players.getAsJsonObject(view.player) : new JsonObject();
            if (view.active()) mine.add(view.key, view.json()); else mine.remove(view.key);
            if (mine.size() == 0) players.remove(view.player); else players.add(view.player, mine);
            try {
                if (path.getParent() != null) Files.createDirectories(path.getParent());
                Files.writeString(path, GSON.toJson(file), StandardCharsets.UTF_8);
            } catch (IOException ignored) {
                // Filters still apply for this session; they just will not survive a restart.
            }
        }
    }

    /**
     * What a filtered drawer shows. {@code matches} are the occupied cells that pass Find and the filters, in drawer
     * order; {@code shown} is what the pages lay out, which with no Find text tops the last page up with empty cells
     * so there is always somewhere to drop an item; {@code hidden} counts occupied cells the filters alone remove.
     */
    public record Visible(List<Integer> matches, List<Integer> shown, int hidden) {}

    public static Visible visible(List<ItemStack> drawer, Predicate<ItemStack> find, Rules rules, Classifier classifier, int page) {
        var matches = new ArrayList<Integer>();
        var free = new ArrayList<Integer>();
        int hidden = 0;
        for (int i = 0; i < drawer.size(); i++) {
            var item = drawer.get(i);
            if (item.isEmpty()) { free.add(i); continue; }
            boolean kept = rules.shows(item, classifier);
            if (!kept) hidden++;
            if (kept && (find == null || find.test(item))) matches.add(i);
        }
        var shown = new ArrayList<>(matches);
        if (find == null) {
            int room = shown.isEmpty() ? page : (page - shown.size() % page) % page;
            shown.addAll(free.subList(0, Math.min(room, free.size())));
        }
        return new Visible(List.copyOf(matches), List.copyOf(shown), hidden);
    }

    /**
     * Lays a filtered view out again after its stock changed, without moving what the player can see (#250).
     * A cell that is still shown, or that emptied, keeps its place. A cell that now holds something the view hides
     * goes to a newly matching group, and further new matches go at the end. With top-up on, as {@link #visible}
     * does for filters alone, the last page is filled with free cells. Only new rules lay the view out from scratch.
     */
    public static List<Integer> settle(List<Integer> before, Visible now, List<ItemStack> drawer, int page, boolean topUp) {
        var wanted = new java.util.HashSet<>(now.shown());
        var seen = new java.util.HashSet<>(before);
        var arrivals = new java.util.ArrayDeque<Integer>();
        for (int i : now.matches()) if (!seen.contains(i)) arrivals.add(i);
        var out = new ArrayList<Integer>(before.size() + arrivals.size());
        for (int i : before) {
            boolean present = i >= 0 && i < drawer.size();
            if (present && (wanted.contains(i) || drawer.get(i).isEmpty())) out.add(i);
            else if (!arrivals.isEmpty()) out.add(arrivals.poll());
        }
        out.addAll(arrivals);
        if (topUp) {
            var placed = new java.util.HashSet<>(out);
            int room = out.isEmpty() ? page : (page - out.size() % page) % page;
            for (int i = 0; i < drawer.size() && room > 0; i++)
                if (drawer.get(i).isEmpty() && placed.add(i)) { out.add(i); room--; }
        }
        return List.copyOf(out);
    }
}
