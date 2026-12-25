package dev.zythis.coppermine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import javax.annotation.Nullable;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import dev.zythis.coppermine.worldedit.server.template.TemplateBlocks;
import dev.zythis.coppermine.worldedit.server.template.WorldEditTemplates;
import net.minecraft.ResourceLocationException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.SignBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.common.IOUtilities;

/**
 * Getting buildings out of the Proving Ground and back into the game. An export writes the template and a JSON
 * hand-off (diff, ledger notes, owner script) to {@code qa/exports} in the game folder for an agent to pick up. A live
 * template is also written to the world save's generated folder, which Minecraft reads before any shipped template,
 * so villages generated afterwards use it at once. The agent can send templates back through {@code qa/inbox}.
 */
public final class ProvingGroundTemplates {
    private ProvingGroundTemplates() {}

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);
    // Entities an export keeps: fixtures of a building. Mobs and dropped items standing in a plot are not part of it.
    private static final Set<String> FIXTURES = Set.of("minecraft:item_frame", "minecraft:glow_item_frame", "minecraft:painting",
        "minecraft:armor_stand", "minecraft:block_display", "minecraft:item_display", "minecraft:text_display", "minecraft:leash_knot");
    static final int MAX_CHANGES = 5000;

    // ---------------------------------------------------------------- where things are

    /** The folder exports, history and the inbox live in: the configured folder, otherwise qa/ in the game folder. */
    public static Path root(MinecraftServer server) {
        String configured = CopperlineConfig.provingGroundFolder();
        if (configured != null && !configured.isBlank()) return Path.of(configured).toAbsolutePath().normalize();
        return server.getServerDirectory().toAbsolutePath().normalize().resolve("qa");
    }

    static Optional<Path> file(Path base, ResourceLocation id, String suffix) {
        if (WorldEditTemplates.safePath(id.getPath()).isEmpty() || WorldEditTemplates.safePath(id.getNamespace()).isEmpty()) return Optional.empty();
        var file = base.resolve(id.getNamespace()).resolve(id.getPath() + suffix).normalize();
        return file.startsWith(base) ? Optional.of(file) : Optional.empty();
    }

    /** Who builds a template, so the agent knows where a change belongs. */
    public record Owner(String kind, @Nullable String script, @Nullable String shipped, String advice) {
        public String summary() { return script != null ? script : kind.equals("vanilla") ? "Minecraft (vanilla template)" : kind.equals("new") ? "new building" : "hand-made template"; }
    }

    public static Owner owner(ResourceLocation id) {
        String path = id.getPath();
        String shipped = "coppermine/src/main/resources/data/" + id.getNamespace() + "/structure/" + path + ".nbt";
        if (id.getNamespace().equals("minecraft"))
            return new Owner("vanilla", null, null, "Minecraft's own template. Ship the change as " + shipped
                + " (it then replaces the vanilla building everywhere), or save it under coppermine: and point the pool at the copy.");
        if (!id.getNamespace().equals("coppermine"))
            return new Owner("other", null, null, "Another mod's template.");
        if (DungeonLibrary.isRoom(id))
            return new Owner("library", "scripts/dungeon_library.py", shipped,
                "Library rooms are versioned. Export the edit for review and compile a new room with its own ID.");
        if (DungeonDrafts.isDraft(id))
            return new Owner("draft", "scripts/underworks", null,
                "Review only. Apply feedback to the candidate plan and compile a new revision in the Underworks studio.");
        String script = path.startsWith("village/works/") ? "scripts/village_works.py"
            : path.startsWith("village/jobs/") ? "scripts/village_jobs.py"
            : path.startsWith("village/v1/") ? "scripts/village_schematics.py"
            : path.equals("expedition/v1/bellfoundry_ring") || path.equals("expedition/v1/cinder_exchange") ? "scripts/dungeon_arenas.py"
            : path.equals("expedition/v1/counterweight_gallery") ? "scripts/dungeon_puzzle.py"
            : path.startsWith("expedition/v1/") ? "scripts/expedition_templates.py, then scripts/structure_loot.py" : null;
        if (path.startsWith("expedition/v1/"))
            return new Owner("script", script, shipped, "Port edits into the source generator. Run scripts/expedition_templates.py followed by scripts/structure_loot.py to regenerate the shipped structures.");
        if (script != null)
            return new Owner("script", script, shipped, "Generated. Port the changes into " + script
                + " and run it; replacing the nbt alone is undone the next time the script runs.");
        return new Owner("hand", null, shipped, "Hand-made: replace " + shipped + " with the exported nbt.");
    }

    // ---------------------------------------------------------------- reading templates

    /** The template the mod ships, read from the data packs and ignoring any live template in the world. */
    public static Optional<StructureTemplate> shipped(MinecraftServer server, ResourceLocation id) {
        var resource = server.getResourceManager().getResource(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), "structure/" + id.getPath() + ".nbt"));
        if (resource.isEmpty()) return Optional.empty();
        try (var in = resource.get().open()) {
            var template = server.getStructureManager().readStructure(NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap()));
            // The world holds joined fences and panes, so an untouched building must compare equal to its file (#573).
            if (id.getNamespace().equals("coppermine")) BlockConnections.connect(template);
            return Optional.of(template);
        } catch (IOException failed) {
            return Optional.empty();
        }
    }

    private record Cell(BlockState state, @Nullable CompoundTag data) {}

    private static Map<BlockPos, Cell> cells(ServerLevel level, StructureTemplate template, BlockPos shift) {
        return cells(level, template, shift, true);
    }

    private static Map<BlockPos, Cell> cells(ServerLevel level, StructureTemplate template, BlockPos shift, boolean compare) {
        var blocks = TemplateBlocks.read(level, template);
        var out = new HashMap<BlockPos, Cell>();
        for (var block : blocks.blocks()) {
            var state = block.blockState(blocks.palette());
            out.put(block.pos().offset(shift), new Cell(state, compare ? normal(level, state, block.data()) : block.data()));
        }
        return out;
    }

    /** Block-entity data without the parts placement makes up afresh, and jigsaws without fields at their defaults. */
    private static @Nullable CompoundTag normal(ServerLevel level, BlockState state, @Nullable CompoundTag data) {
        if (data == null) return null;
        var copy = data.copy();
        copy.remove("LootTableSeed");
        if (state.getBlock() instanceof SignBlock) {
            var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var blank = SignText.DIRECT_CODEC.encodeStart(ops, new SignText()).getOrThrow();
            for (var side : List.of("front_text", "back_text")) {
                if (!copy.contains(side, Tag.TAG_COMPOUND)) continue;
                var face = copy.getCompound(side);
                // Minecraft accepts multiple component encodings. Its own codec also preserves styled and filtered lines.
                var encoded = SignText.DIRECT_CODEC.parse(ops, face).flatMap(t -> SignText.DIRECT_CODEC.encodeStart(ops, t)).result();
                if (encoded.orElse(null) instanceof CompoundTag known) {
                    for (var key : List.of("messages", "filtered_messages", "color", "has_glowing_text")) face.remove(key);
                    face.merge(known);
                    if (face.equals(blank)) copy.remove(side);
                }
            }
            if (!copy.getBoolean("is_waxed")) copy.remove("is_waxed");
            if (copy.getString("id").equals("minecraft:sign") || copy.getString("id").equals("minecraft:hanging_sign")) copy.remove("id");
        }
        if (state.is(Blocks.DECORATED_POT) && copy.getString("id").equals("minecraft:decorated_pot")) copy.remove("id");
        if (state.is(Blocks.JIGSAW)) {
            if (copy.getString("final_state").equals("minecraft:air")) copy.remove("final_state");
            String joint = JigsawBlock.getFrontFacing(state).getAxis().isHorizontal() ? "aligned" : "rollable";
            if (copy.getString("joint").equals(joint)) copy.remove("joint");
            for (var key : new String[] {"placement_priority", "selection_priority"}) if (copy.contains(key) && copy.getInt(key) == 0) copy.remove(key);
        }
        return copy.isEmpty() ? null : copy;
    }

    /** True when two templates hold the same blocks at the same places. */
    public static boolean sameBlocks(ServerLevel level, StructureTemplate a, StructureTemplate b) {
        return a.getSize().equals(b.getSize()) && cells(level, a, BlockPos.ZERO).equals(cells(level, b, BlockPos.ZERO));
    }

    /**
     * Reads a box as a template. Fixtures are kept, mobs and items are not. Where the shipped template has a gap
     * (leaves the ground alone) and the world still holds untouched ground, the export keeps the gap.
     * {@code shift} maps export coordinates onto the shipped template's.
     */
    public static StructureTemplate capture(ServerLevel level, BlockPos min, Vec3i size, @Nullable StructureTemplate shipped, BlockPos shift, int floor, String author) {
        var template = new StructureTemplate();
        template.fillFromWorld(level, min, size, true, Blocks.STRUCTURE_VOID);
        var tag = template.save(new CompoundTag());
        boolean dungeon = DungeonRoomEdits.configured(shipped) || DungeonRoomEdits.configured(template);
        var keep = new HashSet<>(FIXTURES);
        if (!dungeon && shipped != null) shipped.save(new CompoundTag()).getList("entities", Tag.TAG_COMPOUND)
            .forEach(e -> keep.add(((CompoundTag) e).getCompound("nbt").getString("id")));
        var entities = new ListTag();
        for (var e : tag.getList("entities", Tag.TAG_COMPOUND))
            if (keep.contains(((CompoundTag) e).getCompound("nbt").getString("id"))) entities.add(e);
        tag.put("entities", entities);
        if (shipped != null || dungeon) {
            var stored = shipped == null ? Map.<BlockPos, Cell>of() : cells(level, shipped, BlockPos.ZERO, false);
            var shippedSize = shipped == null ? Vec3i.ZERO : shipped.getSize();
            var palette = tag.getList("palette", Tag.TAG_COMPOUND);
            var blocks = new ListTag();
            for (var b : tag.getList("blocks", Tag.TAG_COMPOUND)) {
                var block = (CompoundTag) b;
                var pos = block.getList("pos", Tag.TAG_INT);
                var local = new BlockPos(pos.getInt(0), pos.getInt(1), pos.getInt(2));
                var there = local.offset(shift);
                boolean gap = there.getX() >= 0 && there.getY() >= 0 && there.getZ() >= 0 && there.getX() < shippedSize.getX()
                    && there.getY() < shippedSize.getY() && there.getZ() < shippedSize.getZ() && !stored.containsKey(there);
                var world = min.offset(local);
                if (gap && level.getBlockState(world) == ProvingGroundSite.baseline(level, floor, world.getY())) continue;
                if (block.contains("nbt", Tag.TAG_COMPOUND)) {
                    var state = level.getBlockState(world);
                    var original = stored.get(there);
                    if (dungeon) portableLoot(state, block, palette, original);
                    if (original != null && original.state().equals(state) && (state.getBlock() instanceof SignBlock || state.is(Blocks.DECORATED_POT))
                            && Objects.equals(normal(level, state, block.getCompound("nbt")), normal(level, state, original.data()))) {
                        if (original.data() == null) block.remove("nbt");
                        else block.put("nbt", original.data().copy());
                    }
                }
                blocks.add(block);
            }
            tag.put("blocks", blocks);
        }
        var out = level.getStructureManager().readStructure(tag);
        out.setAuthor(author);
        return out;
    }

    /** A sampled chest must generate fresh loot when placed. Personal Lootr identities and rolled items belong to the exhibit. */
    private static void portableLoot(BlockState state, CompoundTag block, ListTag palette, @Nullable Cell original) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        var vanilla = switch (id.toString()) {
            case "lootr:lootr_chest" -> Blocks.CHEST;
            case "lootr:lootr_trapped_chest" -> Blocks.TRAPPED_CHEST;
            case "lootr:lootr_barrel" -> Blocks.BARREL;
            default -> null;
        };
        var data = block.getCompound("nbt");
        String loot = data.getString("LootTable");
        if (loot.isEmpty() && original != null && original.data() != null
            && (state.is(original.state().getBlock()) || vanilla == original.state().getBlock()))
            loot = original.data().getString("LootTable");
        if (vanilla != null) {
            var nativeState = NbtUtils.writeBlockState(vanilla.withPropertiesOf(state));
            int index = palette.indexOf(nativeState);
            if (index < 0) { index = palette.size(); palette.add(nativeState); }
            block.putInt("state", index);
            var nativeData = new CompoundTag();
            nativeData.putString("id", BuiltInRegistries.BLOCK.getKey(vanilla).toString());
            if (data.contains("CustomName")) nativeData.put("CustomName", data.get("CustomName").copy());
            data = nativeData;
            block.put("nbt", data);
        }
        if (!loot.isEmpty()) {
            data.remove("Items");
            data.remove("LootTableSeed");
            data.putString("LootTable", loot);
        }
    }

    /** Every position whose block differs from the shipped template, in shipped coordinates, lowest layer first. */
    public static List<String> diff(ServerLevel level, @Nullable StructureTemplate shipped, StructureTemplate current, BlockPos shift) {
        var before = shipped == null ? Map.<BlockPos, Cell>of() : cells(level, shipped, BlockPos.ZERO);
        var after = cells(level, current, shift);
        var positions = new TreeSet<BlockPos>(Comparator.<BlockPos>comparingInt(p -> p.getY()).thenComparingInt(p -> p.getX()).thenComparingInt(p -> p.getZ()));
        positions.addAll(before.keySet());
        positions.addAll(after.keySet());
        var out = new ArrayList<String>();
        for (var pos : positions) {
            var a = before.get(pos);
            var b = after.get(pos);
            if (Objects.equals(a, b)) continue;
            String change = pos.getX() + " " + pos.getY() + " " + pos.getZ() + ": " + describe(a) + " -> " + describe(b);
            if (a != null && b != null && a.state().equals(b.state())) change += " (block entity data)";
            out.add(change);
        }
        return out;
    }

    private static String describe(@Nullable Cell cell) {
        if (cell == null) return "gap";
        var text = BlockStateParser.serialize(cell.state());
        if (cell.data() != null && !cell.state().is(Blocks.JIGSAW)) {
            var data = cell.data().toString();
            text += " " + (data.length() > 240 ? data.substring(0, 240) + "..." : data);
        } else if (cell.data() != null) {
            text += " " + cell.data().getString("name") + " -> " + cell.data().getString("pool");
        }
        return text;
    }

    /** The ledger in the plot's lectern, else a book and quill or written book in either hand. */
    static List<String> notes(ServerPlayer player, @Nullable ProvingGroundSite.Plot plot, int floor) {
        ItemStack book = ItemStack.EMPTY;
        if (plot != null && player.serverLevel().getBlockEntity(plot.lectern(floor)) instanceof LecternBlockEntity lectern && lectern.hasBook())
            book = lectern.getBook();
        for (var hand : InteractionHand.values())
            if (book.isEmpty() && (player.getItemInHand(hand).has(DataComponents.WRITABLE_BOOK_CONTENT) || player.getItemInHand(hand).has(DataComponents.WRITTEN_BOOK_CONTENT)))
                book = player.getItemInHand(hand);
        var out = new ArrayList<String>();
        var writable = book.get(DataComponents.WRITABLE_BOOK_CONTENT);
        if (writable != null) writable.getPages(false).forEach(out::add);
        var written = book.get(DataComponents.WRITTEN_BOOK_CONTENT);
        if (written != null) written.getPages(false).forEach(page -> out.add(page.getString()));
        return out;
    }

    // ---------------------------------------------------------------- exporting

    public record Export(ResourceLocation id, Path nbt, Path json, Vec3i size, int changes, @Nullable Path live) {}

    /**
     * Captures a box as {@code id} and writes qa/exports/&lt;namespace&gt;/&lt;path&gt;.nbt with its JSON hand-off, plus a copy
     * under qa/history. With {@code live} the template is also published to this world.
     */
    public static Export export(ServerPlayer player, ResourceLocation id, BlockPos min, Vec3i size, @Nullable ProvingGroundSite.Plot plot,
                                boolean live) throws IOException {
        var level = player.serverLevel();
        var server = player.server;
        int floor = ProvingGroundSite.floor(level);
        if (level.dimension() == ProvingGround.DIMENSION) {
            // Naming a draft changes its destination, never the plot the author is standing at and copying.
            var center = min.offset((size.getX()-1)/2, (size.getY()-1)/2, (size.getZ()-1)/2);
            var source = ProvingGroundSite.State.of(level).plotAt(center, floor).filter(p -> p.dungeon() && p.box().isInside(center));
            if (source.isPresent()) plot = source.get();
        }
        var shipped = shipped(server, plot == null ? id : plot.template()).orElse(null);
        var shift = plot == null ? BlockPos.ZERO : min.subtract(plot.origin());
        var template = capture(level, min, size, shipped, shift, floor, player.getGameProfile().getName());
        var tag = template.save(new CompoundTag());
        var root = root(server);
        var nbt = file(root.resolve("exports"), id, ".nbt").orElseThrow(() -> new IOException("Template " + id + " cannot be exported to that path."));
        var json = file(root.resolve("exports"), id, ".json").orElseThrow();
        var changes = diff(level, shipped, template, shift);
        if (live && plot != null && plot.dungeon() && !id.equals(plot.template())) DungeonRoomEdits.validate(template, true);
        Path published = live ? publish(server, id, tag) : null;
        var now = Instant.now();
        var sidecar = sidecar(player, id, min, size, plot, floor, shipped, shift, template, changes, notes(player, plot, floor), now, published != null);
        Files.createDirectories(nbt.getParent());
        IOUtilities.writeNbtCompressed(tag, nbt);
        Files.writeString(json, GSON.toJson(sidecar) + "\n", StandardCharsets.UTF_8);
        var history = file(root.resolve("history").resolve(STAMP.format(now)), id, ".nbt").orElseThrow();
        Files.createDirectories(history.getParent());
        Files.copy(nbt, history, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        Files.copy(json, history.resolveSibling(json.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        return new Export(id, nbt, json, template.getSize(), changes.size(), published);
    }

    private static JsonObject sidecar(ServerPlayer player, ResourceLocation id, BlockPos min, Vec3i size, @Nullable ProvingGroundSite.Plot plot,
                                      int floor, @Nullable StructureTemplate shipped, BlockPos shift, StructureTemplate template,
                                      List<String> changes, List<String> notes, Instant now, boolean live) {
        var json = new JsonObject();
        json.addProperty("template", id.toString());
        if (plot != null) {
            json.addProperty("sourceTemplate", plot.template().toString());
            json.addProperty("title", plot.entry().title());
            json.addProperty("group", plot.entry().group());
            var pools = new JsonArray();
            plot.entry().pools().forEach(p -> pools.add(p.toString()));
            json.add("pools", pools);
        }
        json.addProperty("exportedAt", now.toString());
        json.addProperty("player", player.getGameProfile().getName());
        json.addProperty("live", live);
        json.add("size", vector(template.getSize()));
        json.add("shippedSize", shipped == null ? null : vector(shipped.getSize()));
        var world = new JsonObject();
        world.addProperty("dimension", player.level().dimension().location().toString());
        world.add("min", vector(min));
        world.add("max", vector(min.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1)));
        world.addProperty("ground", floor);
        json.add("world", world);
        json.add("shift", vector(shift));
        json.addProperty("shiftMeans", "export position + shift = shipped template position");
        json.addProperty("firstLayer", min.getY() - floor);
        json.addProperty("firstLayerMeans", "blocks above the ground plane at which the template's first layer sits (negative is below)");
        var owner = owner(plot == null ? id : plot.template());
        var who = new JsonObject();
        boolean newBuilding = shipped == null && !owner.kind().equals("vanilla") && !owner.kind().equals("draft");
        who.addProperty("kind", newBuilding ? "new" : owner.kind());
        if (owner.script() != null) who.addProperty("script", owner.script());
        if (owner.shipped() != null) who.addProperty("shipped", owner.shipped());
        who.addProperty("advice", newBuilding
            ? "A new template: copy the nbt to " + owner.shipped() + " and add it to a village pool." : owner.advice());
        json.add("owner", who);
        var seals = DungeonRoomEdits.describe(template);
        if (!seals.isEmpty()) {
            json.add("surveySeals", seals);
            if (plot != null && plot.dungeon() && owner.kind().equals("script")) {
                var source = plot.template().getPath();
                who.addProperty("encounterSource", "coppermine/content/dungeons/" + source.substring(source.lastIndexOf('/') + 1) + ".json");
            }
        }
        var diff = new JsonObject();
        diff.addProperty("count", changes.size());
        diff.addProperty("truncated", changes.size() > MAX_CHANGES);
        var list = new JsonArray();
        changes.stream().limit(MAX_CHANGES).forEach(list::add);
        diff.add("changes", list);
        diff.addProperty("format", "x y z (shipped template coordinates): before -> after; gap means the template leaves that position alone");
        json.add("diff", diff);
        var jigsaws = new JsonArray();
        for (var info : template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.JIGSAW)) {
            var j = new JsonObject();
            j.add("pos", vector(info.pos()));
            j.addProperty("orientation", info.state().getValue(JigsawBlock.ORIENTATION).getSerializedName());
            if (info.nbt() != null) {
                j.addProperty("name", info.nbt().getString("name"));
                j.addProperty("target", info.nbt().getString("target"));
                j.addProperty("pool", info.nbt().getString("pool"));
            }
            jigsaws.add(j);
        }
        json.add("jigsaws", jigsaws);
        var ledger = new JsonArray();
        notes.forEach(ledger::add);
        json.add("ledger", ledger);
        return json;
    }

    static JsonArray vector(Vec3i v) {
        var out = new JsonArray();
        out.add(v.getX());
        out.add(v.getY());
        out.add(v.getZ());
        return out;
    }

    // ---------------------------------------------------------------- live templates

    /** Writes a template into the world save's generated folder and drops the cached copy, so the next village reads it. */
    public static Path publish(MinecraftServer server, ResourceLocation id, CompoundTag tag) throws IOException {
        if (DungeonLibrary.isRoom(id))
            throw new IOException("Library rooms are versioned. Export the edit under a new room ID.");
        var manager = server.getStructureManager();
        var courts = server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL).get(DungeonShowcase.POOL);
        boolean replacingRoom = courts != null && ProvingGroundSite.templatesOf(courts).contains(id);
        if (DungeonDrafts.isDraft(id)) DungeonDrafts.validate(manager.readStructure(tag));
        else DungeonRoomEdits.validate(manager.readStructure(tag), replacingRoom);
        Path file;
        try {
            file = manager.createAndValidatePathToGeneratedStructure(id, ".nbt");
        } catch (ResourceLocationException invalid) {
            throw new IOException("Invalid template id " + id + ": " + invalid.getMessage());
        }
        Files.createDirectories(file.getParent());
        IOUtilities.writeNbtCompressed(tag, file);
        manager.remove(id);
        return file;
    }

    /** Removes a live template, so the shipped one applies again. False when there was none. */
    public static boolean revert(MinecraftServer server, ResourceLocation id) throws IOException {
        var manager = server.getStructureManager();
        Path file;
        try {
            file = manager.createAndValidatePathToGeneratedStructure(id, ".nbt");
        } catch (ResourceLocationException invalid) {
            return false;
        }
        boolean existed = Files.deleteIfExists(file);
        manager.remove(id);
        return existed;
    }

    public record Live(ResourceLocation id, Path file, boolean shipped, boolean same) {}

    /** The ids and files of the live templates in this world save. */
    public static Map<ResourceLocation, Path> liveFiles(MinecraftServer server) {
        var generated = server.getWorldPath(LevelResource.GENERATED_DIR).normalize();
        var out = new java.util.TreeMap<ResourceLocation, Path>(Comparator.comparing(ResourceLocation::toString));
        if (!Files.isDirectory(generated)) return out;
        try (Stream<Path> namespaces = Files.list(generated)) {
            for (var namespace : namespaces.filter(Files::isDirectory).toList()) {
                var structures = namespace.resolve("structures");
                if (!Files.isDirectory(structures)) continue;
                try (Stream<Path> files = Files.walk(structures)) {
                    for (var file : files.filter(f -> f.toString().endsWith(".nbt")).toList()) {
                        String path = structures.relativize(file).toString().replace('\\', '/');
                        var id = ResourceLocation.tryBuild(namespace.getFileName().toString(), path.substring(0, path.length() - 4));
                        if (id != null) out.put(id, file);
                    }
                }
            }
        } catch (IOException failed) {
            return out;
        }
        return out;
    }

    /** Every live template in this world save, and whether it still differs from the one the mod ships. */
    public static List<Live> overrides(ServerLevel level) {
        var server = level.getServer();
        var out = new ArrayList<Live>();
        liveFiles(server).forEach((id, file) -> {
            var shipped = shipped(server, id);
            boolean same = false;
            if (shipped.isPresent()) {
                try {
                    var live = server.getStructureManager().readStructure(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
                    if (id.getNamespace().equals("coppermine")) BlockConnections.connect(live);
                    same = sameBlocks(level, shipped.get(), live);
                } catch (IOException unreadable) {
                    same = false;
                }
            }
            out.add(new Live(id, file, shipped.isPresent(), same));
        });
        return out;
    }

    /** Publishes every template the agent left in qa/inbox, then files them under qa/inbox/applied. */
    public static List<ResourceLocation> importInbox(MinecraftServer server, List<String> problems) throws IOException {
        var inbox = root(server).resolve("inbox");
        var out = new ArrayList<ResourceLocation>();
        if (!Files.isDirectory(inbox)) {
            Files.createDirectories(inbox);
            return out;
        }
        var applied = inbox.resolve("applied").resolve(STAMP.format(Instant.now()));
        List<Path> files;
        try (Stream<Path> walk = Files.walk(inbox)) {
            files = walk.filter(f -> f.toString().endsWith(".nbt") && !inbox.relativize(f).startsWith("applied")).sorted().toList();
        }
        for (var file : files) {
            var relative = inbox.relativize(file).toString().replace('\\', '/');
            int slash = relative.indexOf('/');
            var id = slash < 0 ? null : ResourceLocation.tryBuild(relative.substring(0, slash), relative.substring(slash + 1, relative.length() - 4));
            if (id == null || WorldEditTemplates.safePath(id.getPath()).isEmpty()) {
                problems.add(relative + ": put templates at qa/inbox/<namespace>/<path>.nbt");
                continue;
            }
            try {
                var tag = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
                var template = server.getStructureManager().readStructure(tag);
                if (template.getSize().getX() <= 0 || template.getSize().getY() <= 0 || template.getSize().getZ() <= 0) {
                    problems.add(relative + ": the template is empty");
                    continue;
                }
                publish(server, id, tag);
                var moved = applied.resolve(relative).normalize();
                Files.createDirectories(moved.getParent());
                Files.move(file, moved, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                out.add(id);
            } catch (IOException | RuntimeException failed) {
                problems.add(relative + ": " + failed.getMessage());
            }
        }
        return out;
    }
}
