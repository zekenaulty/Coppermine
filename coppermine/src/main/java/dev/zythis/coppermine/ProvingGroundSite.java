package dev.zythis.coppermine;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.slf4j.Logger;

import com.mojang.logging.LogUtils;

import dev.zythis.coppermine.palette.Palettes;
import dev.zythis.coppermine.worldedit.server.template.TemplateBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;

/**
 * The Proving Ground's layout: one village of the largest size at the origin, the Drafting Hall south of it, and the
 * showcase further south, where every village building stands alone on flat ground inside a ring of survey markers.
 * Everything here is rebuilt by queued jobs that load their chunks with tickets and spend a few milliseconds a tick.
 */
public final class ProvingGroundSite {
    private static final Logger LOGGER = LogUtils.getLogger();
    private ProvingGroundSite() {}

    /** The largest village a survey site lays out. */
    public static final int VILLAGE_SIZE = 2;
    /** Half the side of the square a village rebuild clears. A survey village stays within 126 blocks of its center. */
    public static final int VILLAGE_CLEAR = 136;
    /** How far above the ground a village rebuild clears: above the tallest piece, the sky and ocean Astra tower (top at 43). */
    static final int CLEAR_HEIGHT = 48;
    /** The Drafting Hall's center, south of the village. */
    public static final int HALL_Z = 160;
    /** The showcase's north-west corner and the width of one row. */
    public static final int SHOWCASE_X = -160, SHOWCASE_Z = 200, ROW_WIDTH = 320;
    /** Blocks between two plots' template boxes, and the strip in front of each box for its ledger and sign. */
    public static final int GAP = 20, FRONT = 6;
    public static final String[] STYLES = {"plain", "sky", "stone", "ocean"};
    static final long DEFAULT_SEED = 0x50A7E5L;
    private static final long BUDGET_NANOS = 30_000_000L;
    private static final int TICKET_WINDOW = 48;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("coppermine_proving_ground", Comparator.comparingLong(ChunkPos::toLong));

    // Village rows retain their saved layout. The Underworks has a separate, additive wing.
    static final List<String> GROUPS = List.of("squares", "homes", "workshops", "jobs", "works", "yards", "greens", "decor");
    // Pieces the settlement places by name rather than from a pool.
    static final List<String> PIECES = List.of("minecraft:village/plains/streets/straight_02", "minecraft:village/plains/streets/straight_06",
        "coppermine:village/works/works_street", "coppermine:village/works/works_road", "coppermine:village/v1/industrial_road",
        "coppermine:expedition/v1/street_lamp", "coppermine:expedition/v1/farm_lights", "coppermine:expedition/v1/fitters_shop");

    // ---------------------------------------------------------------- the catalog

    /** One building in the showcase. */
    public record Entry(ResourceLocation template, String group, List<ResourceLocation> pools, String title) {}

    /** A showcase plot: the template placed unrotated with its first layer {@code offset} blocks above the ground. */
    public record Plot(Entry entry, BlockPos origin, Vec3i size, int offset, boolean westFront) {
        public Plot(Entry entry, BlockPos origin, Vec3i size, int offset) {
            this(entry, origin, size, offset, false);
        }
        public ResourceLocation template() { return entry.template(); }
        boolean dungeon() { return entry.group().equals(DungeonShowcase.GROUP); }
        public BoundingBox box() {
            return new BoundingBox(origin.getX(), origin.getY(), origin.getZ(),
                origin.getX() + size.getX() - 1, origin.getY() + size.getY() - 1, origin.getZ() + size.getZ() - 1);
        }
        /** The ledger's lectern and the name sign, in front of the box's south-west corner. */
        public BlockPos lectern(int floor) {
            return westFront() ? new BlockPos(origin.getX()-2, floor+1, origin.getZ()+size.getZ()/2+3)
                : new BlockPos(origin.getX(), floor + 1, origin.getZ() + size.getZ() + 2);
        }
        public BlockPos sign(int floor) { return westFront() ? lectern(floor).south() : lectern(floor).east(); }
        /** The Schematic Table beside the name sign, framing the plot's markers. */
        public BlockPos table(int floor) { return westFront() ? lectern(floor).south(2) : lectern(floor).east(2); }
        /** The marker at the box's south-west corner, the one the table frames by. */
        public BlockPos marker(int floor) { return new BlockPos(origin.getX() - 1, floor + 1, origin.getZ() + size.getZ()); }
        /** Where a visitor stands to read the ledger, facing the building. */
        public BlockPos front(int floor) {
            return westFront() ? new BlockPos(origin.getX()-5, floor+1, origin.getZ()+size.getZ()/2)
                : new BlockPos(origin.getX() + size.getX() / 2, floor + 1, origin.getZ() + size.getZ() + 4);
        }
        /** Everything a rebuild of this plot clears and restores: the box, its markers and the strip in front. */
        public BoundingBox cell(int floor) {
            var box = box();
            return new BoundingBox(box.minX() - 3, Math.min(box.minY(), floor - 3), box.minZ() - 3,
                box.maxX() + 3, Math.max(box.maxY(), floor + 3) + 4, box.maxZ() + FRONT + 1);
        }
        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putString("Template", entry.template().toString());
            tag.putString("Group", entry.group());
            tag.putString("Title", entry.title());
            var pools = new ListTag();
            entry.pools().forEach(p -> pools.add(StringTag.valueOf(p.toString())));
            tag.put("Pools", pools);
            tag.putLong("Origin", origin.asLong());
            tag.putIntArray("Size", new int[] {size.getX(), size.getY(), size.getZ()});
            tag.putInt("Offset", offset);
            if (westFront) tag.putBoolean("WestFront", true);
            return tag;
        }
        static Optional<Plot> load(CompoundTag tag) {
            var id = ResourceLocation.tryParse(tag.getString("Template"));
            int[] size = tag.getIntArray("Size");
            if (id == null || size.length != 3) return Optional.empty();
            var pools = new ArrayList<ResourceLocation>();
            for (var p : tag.getList("Pools", Tag.TAG_STRING)) {
                var pool = ResourceLocation.tryParse(p.getAsString());
                if (pool != null) pools.add(pool);
            }
            return Optional.of(new Plot(new Entry(id, tag.getString("Group"), List.copyOf(pools), tag.getString("Title")),
                BlockPos.of(tag.getLong("Origin")), new Vec3i(size[0], size[1], size[2]), tag.getInt("Offset"), tag.getBoolean("WestFront")));
        }
    }

    /** Every building a survey village can place, grouped by pool, without dungeons. */
    public static List<Entry> catalog(MinecraftServer server) {
        var templates = server.getStructureManager();
        var registry = server.registryAccess().registryOrThrow(Registries.TEMPLATE_POOL);
        var groups = new LinkedHashMap<ResourceLocation, String>();
        var titles = new HashMap<ResourceLocation, String>();
        var pools = new HashMap<ResourceLocation, List<ResourceLocation>>();
        var dungeon = new HashSet<ResourceLocation>();
        for (var group : GROUPS) {
            var key = Copperline.id("expedition/v1/" + group);
            var pool = registry.get(key);
            if (pool == null) continue;
            for (var id : templatesOf(pool)) {
                pools.computeIfAbsent(id, k -> new ArrayList<>()).add(key);
                groups.putIfAbsent(id, group);
            }
        }
        var dungeons = registry.get(Copperline.id("expedition/v1/dungeons"));
        if (dungeons != null) dungeon.addAll(templatesOf(dungeons));
        var courts = registry.get(DungeonShowcase.POOL);
        if (courts != null) dungeon.addAll(templatesOf(courts));
        for (var plan : VillageSchematics.plans().stream().sorted(Comparator.comparing(VillageSchematics.Plan::id)).toList()) {
            if (plan.id().startsWith("dungeon")) { dungeon.add(plan.template()); continue; }
            groups.putIfAbsent(plan.template(), "industry");
            titles.putIfAbsent(plan.template(), plan.title());
        }
        for (var piece : PIECES) groups.putIfAbsent(ResourceLocation.parse(piece), "pieces");
        templates.listTemplates()
            .filter(id -> id.getNamespace().equals("coppermine") && (id.getPath().startsWith("village/") || id.getPath().startsWith("expedition/v1/")))
            .filter(id -> !dungeon.contains(id) && !groups.containsKey(id))
            .sorted(Comparator.comparing(ResourceLocation::toString))
            .forEach(id -> groups.put(id, "other"));
        var order = new ArrayList<String>(GROUPS);
        order.addAll(List.of("industry", "pieces", "other"));
        var out = new ArrayList<Entry>();
        for (var group : order) {
            groups.entrySet().stream().filter(e -> e.getValue().equals(group)).map(Map.Entry::getKey)
                .filter(id -> !dungeon.contains(id) && templates.get(id).isPresent())
                .sorted(Comparator.comparing(ResourceLocation::toString))
                .forEach(id -> out.add(new Entry(id, group, List.copyOf(pools.getOrDefault(id, List.of())),
                    titles.getOrDefault(id, title(id)))));
        }
        return out;
    }

    static List<ResourceLocation> templatesOf(StructureTemplatePool pool) {
        return pool.getShuffledTemplates(RandomSource.create(0)).stream().map(ProvingGroundSite::template)
            .flatMap(Optional::stream).distinct().toList();
    }

    static Optional<ResourceLocation> template(StructurePoolElement element) {
        return element instanceof SinglePoolElement single ? Palettes.location(single) : Optional.empty();
    }

    static String title(ResourceLocation id) {
        var name = id.getPath().substring(id.getPath().lastIndexOf('/') + 1).replace('_', ' ');
        return name.isEmpty() ? id.toString() : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /**
     * How far above the ground plane each template's first layer sits in a village, read from real layouts.
     * A template the sample never placed takes its entrance jigsaw's height from the commonest street socket.
     */
    public static Map<ResourceLocation, Integer> offsets(MinecraftServer server, List<Entry> entries) {
        var templates = server.getStructureManager();
        var seen = new HashMap<ResourceLocation, Map<Integer, Integer>>();
        for (int size = 0; size <= VILLAGE_SIZE; size++) for (int n = 0; n < 8; n++) {
            var builder = new StructurePiecesBuilder();
            try {
                ExplorationSettlements.addPieces(templates, server.registryAccess(), builder, BlockPos.ZERO, WorldStarts.Kind.WILDS,
                    false, size, DEFAULT_SEED + 7919L * n + size);
            } catch (RuntimeException failed) {
                LOGGER.warn("A sample village for the proving ground's heights failed", failed);
                continue;
            }
            for (var piece : builder.build().pieces())
                if (piece instanceof PoolElementStructurePiece pool)
                    template(pool.getElement()).ifPresent(id -> seen.computeIfAbsent(id, k -> new HashMap<>())
                        .merge(pool.getPosition().getY(), 1, Integer::sum));
        }
        var out = new HashMap<ResourceLocation, Integer>();
        var sockets = new HashMap<Integer, Integer>();
        seen.forEach((id, counts) -> {
            int offset = commonest(counts);
            out.put(id, offset);
            templates.get(id).flatMap(ProvingGroundSite::entranceY).ifPresent(y -> sockets.merge(offset + y, 1, Integer::sum));
        });
        int socket = sockets.isEmpty() ? 0 : commonest(sockets);
        for (var entry : entries)
            if (!out.containsKey(entry.template()))
                out.put(entry.template(), templates.get(entry.template()).flatMap(ProvingGroundSite::entranceY).map(y -> socket - y).orElse(0));
        return out;
    }

    private static int commonest(Map<Integer, Integer> counts) {
        return counts.entrySet().stream().max(Map.Entry.<Integer, Integer>comparingByValue()
            .thenComparing(Map.Entry.comparingByKey(Comparator.reverseOrder()))).orElseThrow().getKey();
    }

    static Optional<Integer> entranceY(StructureTemplate template) {
        return template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), Blocks.JIGSAW).stream()
            .filter(info -> info.nbt() != null && info.nbt().getString("name").equals("minecraft:building_entrance"))
            .map(info -> info.pos().getY()).min(Integer::compare);
    }

    /** Rows of plots from the showcase corner, a new row for each group and whenever a row is full. */
    public static List<Plot> layout(StructureTemplateManager templates, List<Entry> entries, Map<ResourceLocation, Integer> offsets, int floor) {
        return layout(templates, entries, offsets, floor, List.of());
    }

    private static List<Plot> layout(StructureTemplateManager templates, List<Entry> entries, Map<ResourceLocation, Integer> offsets,
                                     int floor, List<BoundingBox> reserved) {
        var plots = new ArrayList<Plot>();
        int x = SHOWCASE_X, z = SHOWCASE_Z, depth = 0;
        String group = null;
        for (var entry : entries) {
            var template = templates.get(entry.template());
            if (template.isEmpty()) continue;
            var size = template.get().getSize();
            if (size.getX() <= 0 || size.getY() <= 0 || size.getZ() <= 0) continue;
            boolean full = x > SHOWCASE_X && x + size.getX() > SHOWCASE_X + ROW_WIDTH;
            if (group != null && (full || !group.equals(entry.group()))) {
                z += depth + FRONT + GAP;
                x = SHOWCASE_X;
                depth = 0;
            }
            group = entry.group();
            int offset = offsets.getOrDefault(entry.template(), 0);
            Plot plot = new Plot(entry, new BlockPos(x, floor + offset, z), size, offset);
            // A migrated dungeon can sit among the old village rows. Keep its entire editing cell free.
            while (reserved.stream().anyMatch(plot.cell(floor).inflatedBy(6)::intersects)) {
                z += Math.max(depth, size.getZ()) + FRONT + GAP;
                x = SHOWCASE_X;
                depth = 0;
                plot = new Plot(entry, new BlockPos(x, floor + offset, z), size, offset);
            }
            plots.add(plot);
            x += size.getX() + GAP;
            depth = Math.max(depth, size.getZ());
        }
        return plots;
    }

    // ---------------------------------------------------------------- ground

    /** The ground plane: the top layer of a flat world, otherwise sea level. */
    public static int floor(ServerLevel level) {
        if (level.getChunkSource().getGenerator() instanceof FlatLevelSource flat) {
            int height = 0;
            for (var layer : flat.settings().getLayersInfo()) height += layer.getHeight();
            if (height > 0) return level.getMinBuildHeight() + height - 1;
        }
        return level.getSeaLevel();
    }

    /** What the untouched ground holds at height {@code y}. */
    static BlockState baseline(ServerLevel level, int floor, int y) {
        if (y > floor) return Blocks.AIR.defaultBlockState();
        if (level.getChunkSource().getGenerator() instanceof FlatLevelSource flat) {
            int offset = level.getMinBuildHeight();
            for (var layer : flat.settings().getLayersInfo()) {
                if (y < offset + layer.getHeight()) return layer.getBlockState();
                offset += layer.getHeight();
            }
        }
        return y == floor ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.DIRT.defaultBlockState();
    }

    /** Returns a box to the untouched ground and removes everything but players standing in it. */
    static void wipe(ServerLevel level, BoundingBox box, int floor) {
        int minY = Math.max(box.minY(), level.getMinBuildHeight() + 1), maxY = Math.min(box.maxY(), level.getMaxBuildHeight() - 1);
        var at = new BlockPos.MutableBlockPos();
        for (int y = maxY; y >= minY; y--) {
            var expected = baseline(level, floor, y);
            for (int x = box.minX(); x <= box.maxX(); x++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
                var state = level.getBlockState(at.set(x, y, z));
                if (state == expected) continue;
                if (level.getBlockEntity(at) instanceof Container container) container.clearContent();
                level.setBlock(at, expected, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            }
        }
        var area = new AABB(box.minX(), minY, box.minZ(), box.maxX() + 1, maxY + 1, box.maxZ() + 1);
        for (var entity : level.getEntities((Entity) null, area, e -> !(e instanceof Player))) entity.discard();
    }

    // ---------------------------------------------------------------- the showcase

    /** Places one plot: the template exactly as stored, survey markers outside its corners, its ledger, name and table. */
    public static void placePlot(ServerLevel level, Plot plot, int floor) {
        tryPlacePlot(level, plot, floor);
    }

    static boolean tryPlacePlot(ServerLevel level, Plot plot, int floor) {
        // Pack reloads may happen while the plot's chunks load. Resolve again before clearing.
        boolean draft = DungeonDrafts.isDraft(plot.template());
        var template = draft ? DungeonDrafts.resolve(level, plot.template()) : level.getStructureManager().get(plot.template());
        if (draft && (template.isEmpty() || !template.get().getSize().equals(plot.size()))) return false;
        wipe(level, plot.cell(floor), floor);
        if (template.isEmpty()) return false;
        var settings = new StructurePlaceSettings().setKnownShape(true).setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        template.get().placeInWorld(level, plot.origin(), plot.origin(), settings, RandomSource.create(plot.template().hashCode()), flags);
        // Positions the template leaves alone hold structure voids, so an export keeps them as gaps rather than air.
        var stored = new HashSet<BlockPos>();
        for (var block : TemplateBlocks.read(level, template.get()).blocks()) stored.add(block.pos());
        var box = plot.box();
        var at = new BlockPos.MutableBlockPos();
        for (int x = 0; x < plot.size().getX(); x++) for (int y = 0; y < plot.size().getY(); y++) for (int z = 0; z < plot.size().getZ(); z++) {
            if (stored.contains(new BlockPos(x, y, z))) continue;
            at.set(box.minX() + x, box.minY() + y, box.minZ() + z);
            if (at.getY() > floor || level.getBlockState(at).isAir()) level.setBlock(at, Blocks.STRUCTURE_VOID.defaultBlockState(), flags);
        }
        // Markers on the ground outside the corners frame exactly the template box; the table beside the sign exports it.
        SurveyContent.frame(level, box, floor + 1, plot.template().toString());
        SurveyContent.table(level, plot.table(floor), plot.marker(floor));
        var lectern = plot.lectern(floor);
        level.setBlock(lectern, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, plot.westFront() ? Direction.WEST : Direction.SOUTH)
            .setValue(LecternBlock.HAS_BOOK, true), Block.UPDATE_ALL);
        if (level.getBlockEntity(lectern) instanceof LecternBlockEntity be) be.setBook(ProvingGroundBooks.ledger(plot, floor));
        var name = plot.template().getPath().substring(plot.template().getPath().lastIndexOf('/') + 1);
        sign(level, plot.sign(floor), plot.westFront() ? 4 : 0, plot.entry().group(), name.length() > 15 ? name.substring(0, 15) : name,
            name.length() > 15 ? name.substring(15) : "", plot.size().getX() + "x" + plot.size().getY() + "x" + plot.size().getZ());
        if (plot.origin().getX() == SHOWCASE_X)
            sign(level, new BlockPos(SHOWCASE_X - 8, floor + 1, plot.origin().getZ()), "Row", plot.entry().group(), "", "");
        return true;
    }

    static void sign(ServerLevel level, BlockPos pos, String... lines) {
        sign(level, pos, 0, lines);
    }
    static void sign(ServerLevel level, BlockPos pos, int rotation, String... lines) {
        level.setBlock(pos, Blocks.OAK_SIGN.defaultBlockState().setValue(StandingSignBlock.ROTATION, rotation), Block.UPDATE_ALL);
        write(level, pos, lines);
    }

    private static void write(ServerLevel level, BlockPos pos, String... lines) {
        if (!(level.getBlockEntity(pos) instanceof SignBlockEntity sign)) return;
        var text = new SignText();
        for (int i = 0; i < Math.min(lines.length, SignText.LINES); i++) text = text.setMessage(i, Component.literal(lines[i]));
        sign.setText(text, true);
        sign.setWaxed(true);
    }

    // ---------------------------------------------------------------- the Drafting Hall

    /** The hall's floor center in the Proving Ground. */
    public static BlockPos hallCenter(int floor) { return new BlockPos(0, floor, HALL_Z); }
    /** Where a visitor stands in the hall, facing the lecterns. */
    public static BlockPos hallStand(BlockPos center) { return center.offset(0, 1, 1); }
    /** The hall's return gate. */
    public static BlockPos hallGate(BlockPos center) { return center.offset(0, 1, 3); }
    /** The guide lecterns, west to east. */
    public static List<BlockPos> hallLecterns(BlockPos center) {
        var out = new ArrayList<BlockPos>();
        int count = ProvingGroundBooks.guides().size();
        for (int i = 0; i < count; i++) out.add(center.offset(2 * i - (count - 1), 1, -2));
        return out;
    }

    /** An open pavilion: the guides on lecterns before a wall of shelves, lanterns at the corners and a gate out. */
    public static void placeHall(ServerLevel level, BlockPos center, int floor) {
        wipe(level, new BoundingBox(center.getX() - 11, floor - 1, center.getZ() - 7, center.getX() + 11, floor + 8, center.getZ() + 7), floor);
        int flags = Block.UPDATE_ALL;
        for (int x = -8; x <= 8; x++) for (int z = -4; z <= 4; z++) {
            boolean edge = Math.abs(x) == 8 || Math.abs(z) == 4;
            level.setBlock(center.offset(x, 0, z), (edge ? Blocks.STONE_BRICKS : Blocks.POLISHED_ANDESITE).defaultBlockState(), flags);
        }
        for (int x = -8; x <= 8; x++) for (int y = 1; y <= 3; y++)
            level.setBlock(center.offset(x, y, -4), (y == 3 ? Blocks.SPRUCE_PLANKS : Blocks.BOOKSHELF).defaultBlockState(), flags);
        for (int[] corner : new int[][] {{-8, 4}, {8, 4}}) {
            for (int y = 1; y <= 2; y++) level.setBlock(center.offset(corner[0], y, corner[1]), Blocks.SPRUCE_FENCE.defaultBlockState(), flags);
            level.setBlock(center.offset(corner[0], 3, corner[1]), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false), flags);
        }
        var guides = ProvingGroundBooks.guides();
        var lecterns = hallLecterns(center);
        for (int i = 0; i < lecterns.size(); i++) {
            var pos = lecterns.get(i);
            level.setBlock(pos, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH)
                .setValue(LecternBlock.HAS_BOOK, i < guides.size()), flags);
            if (i < guides.size() && level.getBlockEntity(pos) instanceof LecternBlockEntity be) be.setBook(guides.get(i).copy());
            var label = pos.offset(0, 1, -1);
            level.setBlock(label, Blocks.SPRUCE_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, Direction.SOUTH), flags);
            write(level, label, i < guides.size() ? ProvingGroundBooks.signLines(i) : new String[0]);
        }
        var gate = hallGate(center);
        level.setBlock(gate, ProvingGround.GATE.get().defaultBlockState(), flags);
        sign(level, gate.east(), "Proving Gate", "empty hand:", "back where you", "came from");
        sign(level, gate.west(), "Village: north", "Showcase: south", "Dungeons: east", "/coppermine qa");
    }

    // ---------------------------------------------------------------- the village

    /** Lays out the village pieces for a style and seed, ending with the survey foundation and seam passes. */
    static List<StructurePiece> village(ServerLevel level, int floor, String style, long seed) {
        var builder = new StructurePiecesBuilder();
        ExplorationSettlements.addPieces(level.getStructureManager(), level.registryAccess(), builder, new BlockPos(0, floor, 0),
            kind(style), false, VILLAGE_SIZE, seed);
        var footprint = builder.getBoundingBox();
        builder.addPiece(new SurveyFoundationPiece(footprint, floor));
        builder.addPiece(new SurveySeamPiece(footprint));
        return List.copyOf(builder.build().pieces());
    }

    /** A world type whose village style restyles the buildings, or the plain look for {@code plain}. */
    static WorldStarts.Kind kind(String style) {
        return switch (style) {
            case "sky" -> WorldStarts.Kind.SKY;
            case "stone" -> WorldStarts.Kind.STONE;
            case "ocean" -> WorldStarts.Kind.OCEAN;
            // The Wilds have no village style of their own, so they keep the plain look the templates are built in.
            default -> WorldStarts.Kind.WILDS;
        };
    }

    static void placeVillageChunk(ServerLevel level, List<StructurePiece> pieces, ChunkPos chunk, long seed) {
        if (pieces.isEmpty()) return;
        var first = pieces.get(0).getBoundingBox();
        var pivot = new BlockPos(first.getCenter().getX(), first.minY(), first.getCenter().getZ());
        int minY = pieces.stream().mapToInt(p -> p.getBoundingBox().minY()).min().orElse(0);
        int maxY = pieces.stream().mapToInt(p -> p.getBoundingBox().maxY()).max().orElse(0);
        var clip = new BoundingBox(chunk.getMinBlockX(), minY, chunk.getMinBlockZ(), chunk.getMaxBlockX(), maxY, chunk.getMaxBlockZ());
        var generator = level.getChunkSource().getGenerator();
        var random = RandomSource.create(seed ^ chunk.toLong());
        for (var piece : pieces)
            if (piece.getBoundingBox().intersects(clip))
                piece.postProcess(level, level.structureManager(), generator, random, clip, chunk, pivot);
    }

    /** The nearest safe standing spot to the village center. */
    static BlockPos arrival(ServerLevel level, int floor) {
        for (int r = 0; r <= 48; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, dx, dz);
            var pos = new BlockPos(dx, y, dz);
            if (y <= floor + 3 && HubContent.safeHome(level, pos)) return pos;
        }
        return new BlockPos(0, floor + 1, 0);
    }

    // ---------------------------------------------------------------- saved state

    /** What has been built in this Proving Ground and where its plots stand. Kept in the Proving Ground's own level. */
    public static final class State extends SavedData {
        static final String NAME = "coppermine_proving_ground_site";
        boolean hallReady, villageReady, showcaseReady;
        int rehearsalBays;
        String style = "plain";
        long seed = DEFAULT_SEED;
        BlockPos arrival;
        final List<Plot> plots = new ArrayList<>();

        public static State of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(State::new, State::load, null), NAME);
        }
        public List<Plot> plots() { return List.copyOf(plots); }
        public Optional<Plot> plot(ResourceLocation template) {
            return plots.stream().filter(p -> p.template().equals(template)).findFirst();
        }
        /** The plot whose cell holds the position, if any. */
        public Optional<Plot> plotAt(BlockPos pos, int floor) {
            return plots.stream().filter(p -> {
                var cell = p.cell(floor);
                return pos.getX() >= cell.minX() - 4 && pos.getX() <= cell.maxX() + 4 && pos.getZ() >= cell.minZ() - 4 && pos.getZ() <= cell.maxZ() + 4;
            }).findFirst();
        }
        void replace(Plot plot) {
            for (int i = 0; i < plots.size(); i++) if (plots.get(i).template().equals(plot.template())) { plots.set(i, plot); setDirty(); return; }
            plots.add(plot);
            setDirty();
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putBoolean("Hall", hallReady);
            tag.putBoolean("Village", villageReady);
            tag.putBoolean("Showcase", showcaseReady);
            tag.putInt("RehearsalBays", rehearsalBays);
            tag.putString("Style", style);
            tag.putLong("Seed", seed);
            if (arrival != null) tag.putLong("Arrival", arrival.asLong());
            var list = new ListTag();
            plots.forEach(p -> list.add(p.save()));
            tag.put("Plots", list);
            return tag;
        }
        static State load(CompoundTag tag, HolderLookup.Provider registries) {
            var state = new State();
            state.hallReady = tag.getBoolean("Hall");
            state.villageReady = tag.getBoolean("Village");
            state.showcaseReady = tag.getBoolean("Showcase");
            state.rehearsalBays = tag.getInt("RehearsalBays");
            state.style = tag.contains("Style") ? tag.getString("Style") : "plain";
            state.seed = tag.contains("Seed") ? tag.getLong("Seed") : DEFAULT_SEED;
            state.arrival = tag.contains("Arrival") ? BlockPos.of(tag.getLong("Arrival")) : null;
            for (var p : tag.getList("Plots", Tag.TAG_COMPOUND)) Plot.load((CompoundTag) p).ifPresent(state.plots::add);
            return state;
        }
    }

    // ---------------------------------------------------------------- queued rebuilds

    /** One step of a rebuild and the chunks it needs loaded, with their entities. */
    record Task(List<ChunkPos> chunks, Runnable work) {}

    static final class Job {
        final String name;
        final ResourceKey<net.minecraft.world.level.Level> dimension;
        final List<Task> tasks;
        final Runnable done;
        final Set<ChunkPos> ticketed = new HashSet<>();
        int next, waited;
        Job(String name, ServerLevel level, List<Task> tasks, Runnable done) {
            this.name = name;
            this.dimension = level.dimension();
            this.tasks = tasks;
            this.done = done;
        }
    }

    private static final Deque<Job> JOBS = new ArrayDeque<>();
    private static Job running;

    public static boolean busy(String name) { return JOBS.stream().anyMatch(j -> j.name.equals(name)); }
    public static boolean busy() { return !JOBS.isEmpty(); }
    public static List<String> queued() { return JOBS.stream().map(j -> j.name + " " + j.next + "/" + j.tasks.size()).toList(); }

    static void queue(Job job) { JOBS.add(job); }
    /** One interactive land check may run between rebuild steps, with only the current job holding chunk tickets. */
    static void queueReview(Job job) { JOBS.addFirst(job); }

    static void clearJobs(MinecraftServer server) {
        for (var job : JOBS) release(server.getLevel(job.dimension), job, Set.of());
        JOBS.clear();
        running = null;
    }

    static List<ChunkPos> chunks(BoundingBox box) {
        var out = new ArrayList<ChunkPos>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++)
            out.add(new ChunkPos(cx, cz));
        return out;
    }

    /** Runs queued rebuild steps for a few milliseconds, loading each step's chunks a little ahead of it. */
    static void tick(MinecraftServer server) {
        var job = JOBS.peek();
        if (job == null) return;
        if (running != null && running != job) release(server.getLevel(running.dimension), running, Set.of());
        running = job;
        var level = server.getLevel(job.dimension);
        if (level == null) { JOBS.poll(); return; }
        var wanted = new LinkedHashSet<ChunkPos>();
        for (int i = job.next; i < job.tasks.size() && wanted.size() < TICKET_WINDOW; i++) wanted.addAll(job.tasks.get(i).chunks());
        release(level, job, wanted);
        for (var chunk : wanted) if (job.ticketed.add(chunk)) level.getChunkSource().addRegionTicket(TICKET, chunk, 1, chunk);
        long deadline = System.nanoTime() + BUDGET_NANOS;
        while (job.next < job.tasks.size() && System.nanoTime() < deadline) {
            var task = job.tasks.get(job.next);
            boolean ready = task.chunks().stream().allMatch(c -> level.getChunkSource().getChunkNow(c.x, c.z) != null && level.areEntitiesLoaded(c.toLong()));
            if (!ready && ++job.waited < 600) break;
            if (!ready) LOGGER.warn("Proving Ground {}: chunks did not load for step {}; building without them", job.name, job.next);
            job.waited = 0;
            try {
                task.work().run();
            } catch (RuntimeException failed) {
                LOGGER.error("Proving Ground {}: step {} failed", job.name, job.next, failed);
            }
            job.next++;
        }
        if (job.next >= job.tasks.size()) {
            JOBS.remove(job);
            release(level, job, Set.of());
            running = null;
            try {
                job.done.run();
            } catch (RuntimeException failed) {
                LOGGER.error("Proving Ground {}: finishing failed", job.name, failed);
            }
        }
    }

    private static void release(ServerLevel level, Job job, Set<ChunkPos> keep) {
        var iterator = job.ticketed.iterator();
        while (iterator.hasNext()) {
            var chunk = iterator.next();
            if (keep.contains(chunk)) continue;
            if (level != null) level.getChunkSource().removeRegionTicket(TICKET, chunk, 1, chunk);
            iterator.remove();
        }
    }

    /** Clears the village square and lays the village out again, then finds the arrival on its plaza. */
    public static void rebuildVillage(ServerLevel level, String style, long seed) {
        var state = State.of(level);
        state.style = style.toLowerCase(Locale.ROOT);
        state.seed = seed;
        state.villageReady = false;
        state.setDirty();
        int floor = floor(level);
        var pieces = village(level, floor, state.style, seed);
        var tasks = new ArrayList<Task>();
        var square = new BoundingBox(-VILLAGE_CLEAR, floor - 3, -VILLAGE_CLEAR, VILLAGE_CLEAR, floor + CLEAR_HEIGHT, VILLAGE_CLEAR);
        var footprint = BoundingBox.encapsulatingBoxes(pieces.stream().map(StructurePiece::getBoundingBox).toList()).orElse(square);
        var cleared = BoundingBox.encapsulatingBoxes(List.of(square, footprint.inflatedBy(2))).orElseThrow();
        for (var chunk : chunks(cleared)) {
            var columns = new BoundingBox(chunk.getMinBlockX(), cleared.minY(), chunk.getMinBlockZ(), chunk.getMaxBlockX(), cleared.maxY(), chunk.getMaxBlockZ());
            tasks.add(new Task(List.of(chunk), () -> wipe(level, columns, floor)));
        }
        for (var chunk : chunks(footprint)) tasks.add(new Task(List.of(chunk), () -> placeVillageChunk(level, pieces, chunk, seed)));
        tasks.add(new Task(chunks(new BoundingBox(-48, floor, -48, 48, floor, 48)), () -> {
            // Placing into a live world can pop a block or two that generation never would; sweep the loose items.
            level.getEntities(net.minecraft.world.entity.EntityType.ITEM, AABB.of(cleared), e -> true).forEach(Entity::discard);
            state.arrival = arrival(level, floor);
            state.villageReady = true;
            state.setDirty();
        }));
        queue(new Job("village", level, tasks, () -> ProvingGround.announce(level, "The village is ready.", "/coppermine qa village")));
    }

    /** Clears every plot and lays the showcase out again from the current templates, overrides included. */
    public static void rebuildShowcase(ServerLevel level) {
        var state = State.of(level);
        int floor = floor(level);
        var server = level.getServer();
        DungeonShowcase.adoptPriorPlots(state, DungeonShowcase.entries(level));
        var entries = catalog(server);
        var reserved = state.plots.stream().filter(Plot::dungeon).map(p -> p.cell(floor)).toList();
        var plots = layout(server.getStructureManager(), entries, offsets(server, entries), floor, reserved);
        var tasks = new ArrayList<Task>();
        for (var old : state.plots) if (!old.dungeon()) tasks.add(new Task(chunks(old.cell(floor)), () -> wipe(level, old.cell(floor), floor)));
        // Row signs stand west of the rows; clear the strip they stand in.
        var rows = new BoundingBox(SHOWCASE_X - 9, floor - 1, SHOWCASE_Z - 4, SHOWCASE_X - 7, floor + 3,
            Math.max(SHOWCASE_Z, state.plots.stream().filter(p -> !p.dungeon()).mapToInt(p -> p.cell(floor).maxZ()).max().orElse(SHOWCASE_Z)));
        tasks.add(new Task(chunks(rows), () -> wipe(level, rows, floor)));
        for (var plot : plots) tasks.add(new Task(chunks(plot.cell(floor)), () -> placePlot(level, plot, floor)));
        state.plots.removeIf(plot -> !plot.dungeon());
        state.plots.addAll(plots);
        state.showcaseReady = false;
        state.setDirty();
        queue(new Job("showcase", level, tasks, () -> {
            state.showcaseReady = true;
            state.setDirty();
            ProvingGround.announce(level, "The showcase is ready: " + plots.size() + " buildings.", "/coppermine qa hall");
        }));
    }

    /** Places one plot again from its current template, which may have changed size. */
    public static Optional<Plot> rebuildPlot(ServerLevel level, ResourceLocation template) {
        var state = State.of(level);
        var old = state.plot(template);
        if (old.isEmpty()) return Optional.empty();
        int floor = floor(level);
        if (DungeonDrafts.isDraft(template)) {
            var plot = old.get();
            // A different footprint gets a new revision id and an unoccupied site.
            if (DungeonDrafts.resolve(level, template).filter(t -> t.getSize().equals(plot.size())).isEmpty())
                return Optional.empty();
            queue(new Job("plot " + template, level, List.of(new Task(chunks(plot.cell(floor)), () ->
                placePlot(level, plot, floor))), () -> {}));
            return old;
        }
        var current = level.getStructureManager().get(template);
        var plot = current.map(t -> new Plot(old.get().entry(), old.get().origin(), t.getSize(), old.get().offset(), old.get().westFront())).orElse(old.get());
        state.replace(plot);
        var cleared = BoundingBox.encapsulatingBoxes(List.of(old.get().cell(floor), plot.cell(floor))).orElseThrow();
        queue(new Job("plot " + template, level, List.of(new Task(chunks(cleared), () -> {
            wipe(level, old.get().cell(floor), floor);
            placePlot(level, plot, floor);
        })), () -> {}));
        return Optional.of(plot);
    }

    /** Builds the hall at once: it is small, and newcomers arrive in it while the village is being raised. */
    public static void buildHall(ServerLevel level) {
        int floor = floor(level);
        placeHall(level, hallCenter(floor), floor);
        var state = State.of(level);
        state.hallReady = true;
        state.setDirty();
    }

    /** Queues whatever has never been built. */
    public static void ensureBuilt(ServerLevel level) {
        var state = State.of(level);
        if (!state.hallReady) buildHall(level);
        else {
            // Update only the original direction sign in an existing hall; leave custom sign text alone.
            var pos = hallGate(hallCenter(floor(level))).west();
            if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
                var text = sign.getFrontText();
                if (text.getMessage(0, false).getString().equals("Village: north")
                    && text.getMessage(1, false).getString().equals("Showcase: south")
                    && text.getMessage(2, false).getString().isEmpty()
                    && text.getMessage(3, false).getString().equals("/coppermine qa"))
                    sign.setText(text.setMessage(2, Component.literal("Dungeons: east")), true);
            }
        }
        if (!state.villageReady && !busy("village")) rebuildVillage(level, state.style, state.seed);
        DungeonShowcase.ensure(level);
        if (!state.showcaseReady && !busy("showcase")) rebuildShowcase(level);
    }
}
