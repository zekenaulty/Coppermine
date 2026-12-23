package dev.zythis.coppermine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.item.crafting.RecipeManager;
import net.neoforged.fml.ModList;

/** A fixed, required pack for this open world. All consumers see the ordinary native recipe and ID. */
public final class IndustrialRecipePack extends AbstractPackResources {
    private static final String ID = "coppermine:industrial_profile";
    private static final Set<String> TYPES = Set.of("minecraft:crafting_shaped", "minecraft:crafting_shapeless", "coppermine:integration");
    /** Types a profile may add under a new ID instead of replacing a base recipe: Expert and Extreme's pre-wheel grit (#432). */
    static final Set<String> ADDITIONS = Set.of("create:milling");
    private final IndustrialProfile profile;
    private final Map<ResourceLocation, byte[]> recipes;
    private final Set<String> namespaces;

    private IndustrialRecipePack(PackLocationInfo info, IndustrialProfile profile, Map<ResourceLocation, byte[]> recipes) {
        super(info);
        this.profile = profile;
        this.recipes = recipes;
        namespaces = recipes.keySet().stream().map(ResourceLocation::getNamespace).collect(Collectors.toUnmodifiableSet());
    }

    /** Called for dedicated and local saves, never for generic pack discovery or an in-game reload. */
    public static void attach(Path world, PackRepository repository) {
        var mode = ProfileJournal.read(world).next();
        if (mode == IndustrialProfile.NORMAL) return;
        var pack = pack(mode);
        repository.addPackFinder(accept -> accept.accept(pack));
    }

    static Pack pack(IndustrialProfile mode) {
        var root = ModList.get().getModFileById("coppermine").getFile()
                .findResource("data", "coppermine", "industrial_profiles", mode.id());
        var files = new LinkedHashMap<ResourceLocation, byte[]>();
        try (var paths = Files.walk(root)) {
            for (var file : paths.filter(Files::isRegularFile).sorted().toList()) {
                if (!file.toString().endsWith(".json")) continue;
                var relative = root.relativize(file);
                String namespace = relative.getName(0).toString();
                String name = relative.subpath(1, relative.getNameCount()).toString().replace('\\', '/');
                var path = ResourceLocation.fromNamespaceAndPath(namespace, "recipe/" + name);
                files.put(path, Files.readAllBytes(file));
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Cannot read Coppermine profile " + mode.id(), ex);
        }
        if (files.isEmpty()) throw new IllegalStateException("Missing Coppermine recipes for " + mode.id());
        var title = Component.literal("Coppermine • " + mode.id());
        var info = new PackLocationInfo(ID, title, PackSource.BUILT_IN, Optional.empty());
        var supplier = new Pack.ResourcesSupplier() {
            @Override public PackResources openPrimary(PackLocationInfo location) {
                return new IndustrialRecipePack(location, mode, files);
            }
            @Override public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                return openPrimary(location);
            }
        };
        var metadata = new Pack.Metadata(title, PackCompatibility.COMPATIBLE, FeatureFlagSet.of(), java.util.List.of(), true);
        return new Pack(info, supplier, metadata, new PackSelectionConfig(true, Pack.Position.TOP, true));
    }

    @Override public IoSupplier<InputStream> getRootResource(String... path) { return null; }
    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation path) {
        var data = type == PackType.SERVER_DATA ? recipes.get(path) : null;
        return data == null ? null : () -> new ByteArrayInputStream(data);
    }
    @Override public void listResources(PackType type, String namespace, String dir, ResourceOutput out) {
        if (type != PackType.SERVER_DATA) return;
        for (var path : recipes.keySet()) {
            if (namespace.equals(path.getNamespace()) && (dir.isEmpty() || path.getPath().startsWith(dir + "/")))
                out.accept(path, getResource(type, path));
        }
    }
    @Override public Set<String> getNamespaces(PackType type) { return type == PackType.SERVER_DATA ? namespaces : Set.of(); }
    @Override public void close() {}

    static IndustrialProfile profile(ResourceManager resources) {
        return resources.listPacks().filter(IndustrialRecipePack.class::isInstance)
                .map(pack -> ((IndustrialRecipePack) pack).profile).findFirst().orElse(IndustrialProfile.NORMAL);
    }

    /**
     * Do not activate a mixture of settings when a pack shadows or removes an industrial recipe. Each profile file either
     * replaces a base recipe with the same type and product, or adds a recipe of an {@link #ADDITIONS} type under an ID
     * no other pack uses.
     */
    static void verify(ResourceManager resources, RecipeManager manager) {
        resources.listPacks().filter(IndustrialRecipePack.class::isInstance).forEach(source -> {
            var pack = (IndustrialRecipePack) source;
            for (var path : pack.recipes.keySet()) {
                var stack = resources.getResourceStack(path);
                var id = path.withPath(p -> p.substring("recipe/".length(), p.length() - ".json".length()));
                if (stack.size() == 1 && stack.getLast().source() == pack && manager.byKey(id).isPresent()) {
                    checkAddition(id, read(stack.getLast()));
                    continue;
                }
                if (stack.size() < 2 || stack.getLast().source() != pack || manager.byKey(id).isEmpty())
                    throw new IllegalStateException("Missing or conflicting " + pack.profile.id() + " recipe " + id
                            + " from " + stack.stream().map(Resource::sourcePackId).toList());
                checkReplacement(id, read(stack.get(stack.size() - 2)), read(stack.getLast()));
            }
        });
    }

    private static JsonObject read(Resource resource) {
        try (var reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** A profile-only recipe must be of a type a profile may add; anything else should have replaced a base recipe. */
    static void checkAddition(ResourceLocation id, JsonObject recipe) {
        var type = recipe.get("type");
        if (type == null || !ADDITIONS.contains(type.getAsString()))
            throw new IllegalStateException("Industrial recipe " + id + " has no base recipe to replace");
    }

    static void checkReplacement(ResourceLocation id, JsonObject base, JsonObject override) {
        String type = base.get("type").getAsString();
        boolean integration = type.equals("coppermine:integration");
        if (!TYPES.contains(type) || !base.get("type").equals(override.get("type"))
                || !java.util.Objects.equals(base.get("receipt"), override.get("receipt")))
            throw new IllegalStateException("Industrial recipe " + id + " changes type or receipt");
        var before = (integration ? base.getAsJsonObject("assembly") : base).getAsJsonObject("result").deepCopy();
        var after = (integration ? override.getAsJsonObject("assembly") : override).getAsJsonObject("result").deepCopy();
        if (!before.has("count")) before.addProperty("count", 1);
        if (!after.has("count")) after.addProperty("count", 1);
        if (!before.equals(after)) throw new IllegalStateException("Industrial recipe " + id + " changes its product");
    }
}
