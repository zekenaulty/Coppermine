package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.FrontAndTop;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.EmptyPoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

/** Rigid, socket-to-socket villages. Roads must follow the island floor even when the column heightmap is ocean or cave roof. */
final class ExplorationSettlements {
    private static final String DIRECTORY = "coppermine:expedition/v1/";
    private static final String PLAINS = "minecraft:village/plains/";
    private static final String WORKS = "coppermine:village/works/";
    private static final int REACH = 78;
    private final StructureTemplateManager templates;
    private final Registry<StructureTemplatePool> pools;
    private final StructurePiecesBuilder pieces;
    private final RandomSource random;
    // Everything a new building must not overlap: plaza, road lines, industry, lamps and the buildings so far.
    private final List<BoundingBox> streets = new ArrayList<>();
    private final List<BoundingBox> solid = new ArrayList<>();
    // Every building placed so far, by pool element, so each job house appears once before any repeats.
    private final java.util.Set<String> built = new java.util.HashSet<>();
    /** The settlement's centre on the ground plane, which its reach is measured from. */
    private BlockPos floor = BlockPos.ZERO;
    // The world's village style, or null for the plain vanilla look. Industry keeps its own commissioned palette.
    private net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorList> style;

    private ExplorationSettlements(StructureTemplateManager templates, RegistryAccess registries, StructurePiecesBuilder pieces, long seed) {
        this.templates = templates;
        this.pools = registries.registryOrThrow(Registries.TEMPLATE_POOL);
        this.pieces = pieces;
        this.random = RandomSource.create(seed);
    }

    static void addPieces(Structure.GenerationContext context, StructurePiecesBuilder pieces, BlockPos floor,
                          WorldStarts.Kind environment, boolean dungeon, int size, long seed) {
        addPieces(context.structureTemplateManager(), context.registryAccess(), pieces, floor, environment, dungeon, size, seed);
    }

    static void addPieces(StructureTemplateManager templates, RegistryAccess registries, StructurePiecesBuilder pieces, BlockPos floor,
                          WorldStarts.Kind environment, boolean dungeon, int size, long seed) {
        var layout = new ExplorationSettlements(templates, registries, pieces, seed);
        if (dungeon) {
            layout.court("dungeons", floor, seed);
        } else {
            layout.style = dev.zythis.coppermine.palette.Palettes.style(registries, villageStyle(environment)).orElse(null);
            layout.village(floor, environment, size);
        }
    }

    /** {@code coppermine:village_style/<world>}, a processor list in {@code data/coppermine/worldgen/processor_list/village_style/}. */
    static ResourceLocation villageStyle(WorldStarts.Kind kind) {
        return ResourceLocation.fromNamespaceAndPath("coppermine", "village_style/" + kind.name().toLowerCase(java.util.Locale.ROOT));
    }

    private StructurePoolElement styled(StructurePoolElement element) {
        return style == null ? element : dev.zythis.coppermine.palette.Palettes.styled(element, style);
    }

    static void addUnderworksCourt(StructureTemplateManager templates, RegistryAccess registries,
                                   StructurePiecesBuilder pieces, BlockPos floor, long seed) {
        addUnderworksCourt(templates, registries, pieces, floor, seed, null);
    }

    static void addUnderworksCourt(StructureTemplateManager templates, RegistryAccess registries,
                                   StructurePiecesBuilder pieces, BlockPos floor, long seed, ResourceLocation libraryRoom) {
        var settlement = new ExplorationSettlements(templates, registries, pieces, seed);
        if (libraryRoom == null) settlement.court("underworks_courts", floor, seed);
        else settlement.court(rigid(libraryRoom.toString()), floor, seed);
    }

    private void court(String poolName, BlockPos floor, long seed) {
        court(pool(poolName), floor, seed);
    }

    private void court(StructurePoolElement hall, BlockPos floor, long seed) {
        center(hall, floor);
        var annex = VillageSchematics.get((seed & 1) == 0 ? "dungeon_cache" : "dungeon_supply");
        place(rigid(annex.template().toString()), floor.offset(-25, 0, -25), Rotation.NONE);
    }

    private StructurePoolElement pool(String name) {
        return pools.getOrThrow(key(DIRECTORY + name)).getRandomTemplate(random);
    }

    static void discovery(StructureTemplateManager templates, RegistryAccess registries, StructurePiecesBuilder pieces,
                          ExplorationSites.Site site, String name) {
        var layout = new ExplorationSettlements(templates,registries,pieces,site.seed());
        layout.center(rigid("coppermine:"+name),site.center());
    }

    // Coordinates are the north-west corners of the sockets in landfall/green. Choose
    // only at founding. Minecraft persists the individual pieces and their rotations.
    record CottagePlan(List<String> homes, String landmark, String relic) {}

    static CottagePlan cottages(ExplorationSites.Site site) {
        boolean sky = site.environment() == WorldStarts.Kind.SKY;
        var random = RandomSource.create(site.seed() ^ net.minecraft.util.Mth.getSeed(site.center())
            ^ (sky ? 0x6dcf10a9L : 0x76ba55c3L));
        var homes = new ArrayList<String>();
        homes.add(random.nextBoolean() ? "farmer" : "fisherman");
        homes.add(List.of("cartographer", "toolsmith", "mason", "armorer").get(random.nextInt(4)));
        var candidates = new ArrayList<>(List.of("farmer", "fisherman", "cartographer", "toolsmith", "mason",
            "armorer", "shepherd", "librarian", "fletcher"));
        candidates.removeAll(homes);
        homes.add(candidates.get(random.nextInt(candidates.size())));
        for (int i = homes.size() - 1; i > 0; i--) java.util.Collections.swap(homes, i, random.nextInt(i + 1));
        String relic = switch (random.nextInt(12)) {
            case 0 -> "watchtower";
            case 1 -> "ruin";
            default -> "";
        };
        return new CottagePlan(List.copyOf(homes), sky ? "windmill" : "boathouse", relic);
    }

    static void commons(ServerLevel level, StructurePiecesBuilder pieces, ExplorationSites.Site site) {
        var plan = cottages(site);
        var layout = new ExplorationSettlements(level.getStructureManager(), level.registryAccess(), pieces, site.seed());
        var floor = site.center();
        layout.place(rigid("coppermine:landfall/green"), floor.offset(-34, 0, -34), Rotation.NONE);
        for (int i = 0; i < 3; i++)
            layout.place(rigid("coppermine:landfall/" + plan.homes().get(i)), floor.offset(-30 + i * 24, 0, -34), Rotation.NONE);
        layout.place(rigid("coppermine:landfall/" + plan.landmark()), floor.offset(-34, 0, 12), Rotation.NONE);
        if (!plan.relic().isEmpty())
            layout.place(rigid("coppermine:landfall/" + plan.relic()), floor.offset(24, 0, 5), Rotation.NONE);
    }

    private static StructurePoolElement rigid(String name) {
        return StructurePoolElement.single(name).apply(StructureTemplatePool.Projection.RIGID);
    }

    private PoolElementStructurePiece place(StructurePoolElement element, BlockPos origin, Rotation rotation) {
        var box = element.getBoundingBox(templates, origin, rotation);
        var piece = new PoolElementStructurePiece(templates, element, origin, element.getGroundLevelDelta(), rotation, box, LiquidSettings.IGNORE_WATERLOGGING);
        pieces.addPiece(piece);
        return piece;
    }

    private PoolElementStructurePiece center(StructurePoolElement element, BlockPos floor) {
        var rotation = Rotation.getRandom(random);
        var box = element.getBoundingBox(templates, BlockPos.ZERO, rotation);
        var pivot = box.getCenter();
        return place(element, floor.offset(-pivot.getX(), -box.minY(), -pivot.getZ()), rotation);
    }

    private List<StructureBlockInfo> sockets(PoolElementStructurePiece parent, String name) {
        return parent.getElement().getShuffledJigsawBlocks(templates, parent.getPosition(), parent.getRotation(), random).stream()
            .filter(s -> s.nbt() != null && s.nbt().getString("name").equals("minecraft:" + name)).toList();
    }

    private record Fit(StructurePoolElement element, BlockPos origin, Rotation rotation, BoundingBox box) {}

    private PoolElementStructurePiece connect(StructurePoolElement child, StructureBlockInfo socket, String entrance, Direction localFace) {
        var fit = fit(child, socket, entrance, localFace);
        return place(fit.element(), fit.origin(), fit.rotation());
    }

    private Fit fit(StructurePoolElement child, StructureBlockInfo socket, String entrance, Direction localFace) {
        var entry = child.getShuffledJigsawBlocks(templates, BlockPos.ZERO, Rotation.NONE, random).stream()
            .filter(s -> s.nbt() != null && s.nbt().getString("name").equals("minecraft:" + entrance))
            .filter(s -> localFace == null || facing(s) == localFace).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Missing " + entrance + " connector in " + child));
        var out = facing(socket);
        for (Rotation rotation : Rotation.values()) {
            if (rotation.rotate(facing(entry)) == out.getOpposite()) {
                var origin = socket.pos().relative(out).subtract(entry.pos().rotate(rotation));
                // Vanilla street sockets sit above the paving. Copperline roads embed theirs in the floor.
                if (entrance.equals("street") && entry.pos().getY() == 0) origin = origin.atY(floor.getY());
                return new Fit(child, origin, rotation, child.getBoundingBox(templates, origin, rotation));
            }
        }
        throw new IllegalArgumentException("Settlement entrance must face horizontally in " + child);
    }

    private static Direction facing(StructureBlockInfo socket) {
        return JigsawBlock.getFrontFacing(socket.state());
    }

    /** A plot to fill: a doorway socket, the group it draws from, and the road it may touch. */
    private record Plot(StructureBlockInfo socket, String group, BoundingBox road, boolean required, boolean adult) {}

    // Second frontage on the open side of each plaza street, and the lane groups by arm.
    private static final List<String> FAR_SIDE = List.of("workshops", "yards", "homes", "greens");

    private void village(BlockPos floor, WorldStarts.Kind kind, int size) {
        var plaza = center(styled(pool("squares")), floor);
        solid.add(plaza.getBoundingBox());
        var starts = sockets(plaza, "street");
        // The four guaranteed frontages give even the smallest settlement food, tools and spare beds.
        var frontages = List.of("fitter", "farm", "homes", "homes");
        var plots = new ArrayList<Plot>();
        var later = new ArrayList<Plot>();
        var laneRoads = new ArrayList<PoolElementStructurePiece>();
        var outwards = new ArrayList<Direction>();
        var ends = new ArrayList<End>();
        this.floor = floor;
        // Roads and industry are fixed first. Buildings then take whatever plots still fit, so a big house never
        // clips a neighbor, an industrial plan or another road.
        for (int arm = 0; arm < starts.size(); arm++) {
            var source = starts.get(arm);
            var outward = facing(source);
            var street = road(styled(rigid(PLAINS + "streets/straight_02")), source);
            var entrance = sockets(street, "building_entrance").getFirst();
            plots.add(new Plot(entrance, frontages.get(arm), strip(street), true, arm == 2));
            later.add(new Plot(opposite(entrance, street), FAR_SIDE.get(arm % FAR_SIDE.size()), strip(street), false, false));

            var end = street;
            // Five working trades need more than the four substantial plots on
            // one lane. Give the smallest village two separate one-lane arms;
            // this adds frontage without extending its existing radial reach.
            int lanes = size == 0 ? (arm == 1 || arm == 2 ? 1 : 0) : size;
            for (int n = 0; n < lanes; n++) {
                var exit = sockets(end, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
                var lane = road(styled(rigid(PLAINS + "streets/straight_06")), exit);
                lanePlots(lane, outward, arm, n, plots);
                laneRoads.add(lane);
                outwards.add(outward);
                end = lane;
            }
            if (arm <= size) {
                if (lanes > 0) lightTerminus(end, outward);
                industrialExtension(end, outward, size, arm);
            } else {
                // An open road end may become a works street later. Its lamp's ground is held until then.
                var lamp = lanes > 0 ? lamp(end, outward) : null;
                if (lamp != null) solid.add(lamp.box());
                ends.add(new End(end, outward, lamp));
            }
        }
        plots.addAll(later);
        // Each lane's clockwise middle doorway waits: the works quarter takes it once every house has its ground.
        var doors = worksDoors(laneRoads, outwards);
        var waiting = plots.stream().filter(plot -> doors.contains(plot.socket())).toList();
        plots.removeAll(waiting);
        // Reserve food, the fitter and ordinary homes before a deep workshop
        // annex can claim neighboring space. Optional plots still use free().
        for (var plot : plots) if (plot.required()) building(plot, kind);
        for (var plot : plots) if (!plot.required()) building(plot, kind);
        for (var end : ends) worksStreet(end);
        var used = works(laneRoads, doors);
        for (var plot : waiting) if (!used.contains(plot.socket())) building(plot, kind);
        if (kind == WorldStarts.Kind.SKY || kind == WorldStarts.Kind.OCEAN) islandEstates(size);
    }

    // Grow outwards after all mandatory jobs have claimed their plots. Rotate a
    // north-facing estate and its front step together around the village bell.
    private void islandEstates(int size) {
        var plots = new ArrayList<>(AstraVillage.book().plots().entrySet());
        plots.sort(java.util.Map.Entry.comparingByKey());
        int offset = random.nextInt(plots.size());
        int turn = random.nextInt(4);
        int count = 0;
        for (int i = 0; i < 4 && count <= size; i++) {
            var rotation = Rotation.values()[(i + turn) % 4];
            var entry = plots.get((offset + count) % plots.size());
            var element = rigid("coppermine:astra/" + entry.getKey());
            var local = element.getBoundingBox(templates, BlockPos.ZERO, Rotation.NONE);
            int x = REACH + 1 - local.getXSpan();
            int z = REACH + 1 - local.getZSpan();
            var at = floor.offset(new BlockPos(x, -entry.getValue().grade(), z).rotate(rotation));
            var box = element.getBoundingBox(templates, at, rotation);
            if (!inside(box) || !free(box.inflatedBy(1, 1, 1), null)) continue;
            var step = floor.offset(new BlockPos(x + 22, 0, z - 1).rotate(rotation));
            var path = approach(step, box);
            if (path.isEmpty()) continue;
            commit(new Fit(element, at, rotation, box));
            pave(path);
            count++;
        }
        // The combined bounding rectangle can enclose large blank corners.
        // Use only clear ground inside the existing deck. Never grow it for scenery.
        var deck = pieces.getBoundingBox();
        var occupied = pieces.build().pieces().stream().map(p -> p.getBoundingBox()).toList();
        var commons = List.of("orchard", "allotment", "grove", "well", "orchard", "grove");
        for (int x = deck.minX()+2; x+16 <= deck.maxX(); x+=18) {
            for (int z = deck.minZ()+2; z+16 <= deck.maxZ(); z+=18) {
                if (random.nextInt(5)==0) continue;
                var at = new BlockPos(x+random.nextInt(3), floor.getY(), z+random.nextInt(3));
                var area = new BoundingBox(at.getX()-1, floor.getY()-2, at.getZ()-1,
                    at.getX()+13, floor.getY()+12, at.getZ()+13);
                if (!inside(area) || occupied.stream().anyMatch(area::intersects)) continue;
                String key = commons.get(random.nextInt(commons.size()));
                place(rigid("coppermine:astra_lane/"+key), at, Rotation.NONE);
            }
        }
    }

    // Work on the floor projection only. Never request neighboring chunks
    // during structure planning or run a footpath through a machine basement.
    private List<BlockPos> approach(BlockPos step, BoundingBox plot) {
        int width = REACH * 2 + 1;
        var cells = new byte[width * width];
        for (var box : solid) mark(cells, box, streets.contains(box) ? (byte)2 : (byte)1);
        mark(cells, plot, (byte)1);
        int start = (step.getZ() - floor.getZ() + REACH) * width + step.getX() - floor.getX() + REACH;
        if (cells[start] != 0) return List.of();
        int[] queue = new int[cells.length], parent = new int[cells.length];
        int tail = 0;
        queue[tail++] = start;
        parent[start] = -1;
        cells[start] = 1;
        int[] moves = {-width, -1, width, 1};
        for (int head = 0; head < tail; head++) {
            int current = queue[head];
            for (int delta : moves) {
                int next = current + delta;
                if (next < 0 || next >= cells.length || Math.abs(next % width - current % width) > 1) continue;
                if (cells[next] == 2) {
                    var path = new ArrayList<BlockPos>();
                    for (int at = current; at >= 0; at = parent[at])
                        path.add(floor.offset(at % width - REACH, 0, at / width - REACH));
                    return path;
                }
                if (cells[next] != 0) continue;
                cells[next] = 1;
                parent[next] = current;
                queue[tail++] = next;
            }
        }
        return List.of();
    }

    private void mark(byte[] cells, BoundingBox box, byte value) {
        int width = 2 * REACH + 1;
        int left = Math.max(0, box.minX() - floor.getX() + REACH);
        int right = Math.min(width - 1, box.maxX() - floor.getX() + REACH);
        if (left > right) return;
        for (int z = Math.max(0, box.minZ() - floor.getZ() + REACH);
             z <= Math.min(width - 1, box.maxZ() - floor.getZ() + REACH); z++)
            java.util.Arrays.fill(cells, z * width + left, z * width + right + 1, value);
    }

    private void pave(List<BlockPos> path) {
        for (int i = 0; i < path.size();) {
            var start = path.get(i);
            int length = 1;
            var rotation = Rotation.NONE;
            if (i + 1 < path.size()) {
                var delta = path.get(i + 1).subtract(start);
                for (var r : Rotation.values()) if (new BlockPos(0, 0, 1).rotate(r).equals(delta)) rotation = r;
                while (length < 8 && i + length < path.size()
                        && path.get(i + length).equals(start.offset(delta.multiply(length)))) length++;
            }
            int run = length >= 8 ? 8 : length >= 4 ? 4 : 1;
            var piece = place(rigid("coppermine:astra_lane/path_" + run), start, rotation);
            solid.add(piece.getBoundingBox());
            streets.add(piece.getBoundingBox());
            i += run;
        }
    }

    /** Six doorways per lane: both ends first, then the middle, which only a small yard or a green usually fits. */
    private void lanePlots(PoolElementStructurePiece lane, Direction outward, int arm, int index, List<Plot> plots) {
        var doors = sockets(lane, "building_entrance");
        var road = strip(lane);
        var middle = new ArrayList<Plot>();
        for (int z : new int[]{3, 14, 9}) {
            for (var side : List.of(outward.getClockWise(), outward.getCounterClockWise())) {
                var target = lane.getPosition().offset(new BlockPos(8, 1, z).rotate(lane.getRotation()));
                var door = doors.stream().filter(s -> facing(s) == side)
                    .min(Comparator.comparingDouble(s -> s.pos().distSqr(target))).orElseThrow();
                boolean housing = side == outward.getClockWise();
                String group = z == 9 ? "greens"
                    : housing ? (index == 1 && arm % 2 == 0 ? "yards" : "homes")
                    : index == 0 ? (arm == 3 ? "yards" : "workshops")
                    : (arm < 2 ? "yards" : "workshops");
                (z == 9 ? middle : plots).add(new Plot(door, group, road, false, false));
            }
        }
        plots.addAll(middle);
    }

    /** An open road end with no industry past it, and the lamp that would light it. */
    private record End(PoolElementStructurePiece road, Direction outward, Fit lamp) {}

    /**
     * A works street runs on outward from an open road end, one segment at a time, while it stays free and inside the
     * settlement's reach. Each segment has a works doorway on either side. Segments past the last works building are
     * not laid, and the end's lamp moves out to light the street's end instead.
     */
    private void worksStreet(End end) {
        var outward = end.outward();
        var socket = sockets(end.road(), "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        if (end.lamp() != null) solid.remove(end.lamp().box());
        var segments = new ArrayList<Fit>();
        var buildings = new ArrayList<Fit>();
        int last = -1;
        var exempt = strip(end.road());
        while (true) {
            var segment = fit(rigid(WORKS + "works_street"), socket, "street", Direction.NORTH);
            if (!inside(segment.box()) || !free(segment.box(), exempt)) break;
            solid.add(segment.box());
            segments.add(segment);
            for (var door : sockets(segment, "building_entrance")) {
                for (var candidate : shuffled("works")) {
                    if (candidate instanceof EmptyPoolElement || built.contains(candidate.toString())) continue;
                    var fit = fit(candidate, door, "building_entrance", null);
                    if (inside(fit.box()) && free(fit.box(), segment.box())) {
                        built.add(candidate.toString());
                        solid.add(fit.box());
                        buildings.add(fit);
                        last = segments.size() - 1;
                        break;
                    }
                }
            }
            exempt = segment.box();
            socket = sockets(segment, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        }
        for (int i = segments.size() - 1; i > last; i--) solid.remove(segments.get(i).box());
        for (int i = 0; i <= last; i++) place(segments.get(i).element(), segments.get(i).origin(), segments.get(i).rotation());
        for (var fit : buildings) place(fit.element(), fit.origin(), fit.rotation());
        if (end.lamp() == null) return;
        if (last < 0) {
            solid.add(end.lamp().box());
            place(end.lamp().element(), end.lamp().origin(), end.lamp().rotation());
            return;
        }
        var far = sockets(segments.get(last), "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        var lamp = lamp(far, outward);
        if (inside(lamp.box()) && free(lamp.box(), null)) commit(lamp);
    }

    /** A street lamp one step past a road's outward end, two blocks to its clockwise side. */
    private Fit lamp(PoolElementStructurePiece road, Direction outward) {
        return lamp(sockets(road, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow(), outward);
    }

    private Fit lamp(StructureBlockInfo end, Direction outward) {
        var element = styled(rigid(DIRECTORY + "street_lamp"));
        var origin = end.pos().relative(outward).relative(outward.getClockWise(), 2).atY(floor.getY() + 1);
        return new Fit(element, origin, Rotation.NONE, element.getBoundingBox(templates, origin, Rotation.NONE));
    }

    private List<StructureBlockInfo> sockets(Fit fit, String name) {
        return fit.element().getShuffledJigsawBlocks(templates, fit.origin(), fit.rotation(), random).stream()
            .filter(s -> s.nbt() != null && s.nbt().getString("name").equals("minecraft:" + name)).toList();
    }

    /** Inside the reach a settlement may take: two blocks short of the island's eighty-block limit. */
    private boolean inside(BoundingBox box) {
        return box.minX() >= floor.getX() - REACH && box.maxX() <= floor.getX() + REACH
            && box.minZ() >= floor.getZ() - REACH && box.maxZ() <= floor.getZ() + REACH;
    }

    /** The doorway in the middle of each lane on its clockwise side, where a works road may branch off. */
    private List<StructureBlockInfo> worksDoors(List<PoolElementStructurePiece> lanes, List<Direction> outwards) {
        var doors = new ArrayList<StructureBlockInfo>();
        for (int i = 0; i < lanes.size(); i++) {
            var lane = lanes.get(i);
            var side = outwards.get(i).getClockWise();
            var target = lane.getPosition().offset(new BlockPos(8, 1, 9).rotate(lane.getRotation()));
            doors.add(sockets(lane, "building_entrance").stream().filter(s -> facing(s) == side)
                .min(Comparator.comparingDouble(s -> s.pos().distSqr(target))).orElseThrow());
        }
        return doors;
    }

    /**
     * The works quarter. A lane's middle doorway on the clockwise side opens a works road into the open ground between
     * two arms, and a works building stands at its head. It comes after the houses, so it never takes a job house's
     * ground. Each works building is built once; a road is laid only where an unbuilt one fits, so a lane keeps its
     * doorway for a green otherwise. Returns the doorways it used.
     */
    private List<StructureBlockInfo> works(List<PoolElementStructurePiece> lanes, List<StructureBlockInfo> doors) {
        var used = new ArrayList<StructureBlockInfo>();
        for (int i = 0; i < lanes.size(); i++) {
            var door = doors.get(i);
            var road = fit(styled(rigid(WORKS + "works_road")), door, "street", Direction.NORTH);
            if (!inside(road.box()) || !free(road.box(), strip(lanes.get(i)))) continue;
            var head = road.element().getShuffledJigsawBlocks(templates, road.origin(), road.rotation(), random).stream()
                .filter(s -> s.nbt() != null && s.nbt().getString("name").equals("minecraft:building_entrance")).findFirst().orElseThrow();
            solid.add(road.box());
            Fit chosen = null;
            for (var candidate : shuffled("works")) {
                if (candidate instanceof EmptyPoolElement || built.contains(candidate.toString())) continue;
                var fit = fit(candidate, head, "building_entrance", null);
                if (inside(fit.box()) && free(fit.box(), road.box())) {
                    chosen = fit;
                    break;
                }
            }
            if (chosen == null) {
                solid.removeLast();
                continue;
            }
            place(road.element(), road.origin(), road.rotation());
            built.add(chosen.element().toString());
            commit(chosen);
            used.add(door);
        }
        return used;
    }

    private PoolElementStructurePiece road(StructurePoolElement element, StructureBlockInfo socket) {
        var piece = connect(element, socket, "street", Direction.NORTH);
        var line = strip(piece);
        streets.add(line);
        solid.add(line);
        return piece;
    }

    /** The paved line between a street's own connectors, one block wider on each side but not past its ends. */
    private BoundingBox strip(PoolElementStructurePiece street) {
        var ends = sockets(street, "street");
        var line = BoundingBox.encapsulatingPositions(ends.stream().map(StructureBlockInfo::pos).toList()).orElseThrow();
        return facing(ends.getFirst()).getAxis() == Direction.Axis.Z ? line.inflatedBy(1, 0, 0) : line.inflatedBy(0, 0, 1);
    }

    /** The plaza streets have doorways on one side only. The other side mirrors it across the three-wide road. */
    private static StructureBlockInfo opposite(StructureBlockInfo door, PoolElementStructurePiece street) {
        var across = facing(door).getOpposite();
        var state = door.state().setValue(JigsawBlock.ORIENTATION, FrontAndTop.fromFrontAndTop(across, Direction.UP));
        return new StructureBlockInfo(door.pos().relative(across, 2), state, door.nbt());
    }

    private void industrialExtension(PoolElementStructurePiece road, Direction outward, int size, int arm) {
        var end = sockets(road, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        var approach = connect(rigid("coppermine:village/v1/industrial_road"), end, "street", Direction.NORTH);
        solid.add(approach.getBoundingBox());
        var exit = sockets(approach, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        var choices = switch (arm) {
            case 0 -> size == 0 ? List.of("ore_mill", "quarry_station")
                : size == 1 ? List.of("ore_mill", "ore_crusher", "quarry_station")
                : List.of("ore_crusher", "wash_mill", "wash_crusher", "refinery_crew");
            case 1 -> List.of("dispatch_post", "freight_yard", "gardener_yard", "watch_store");
            default -> List.of("press_shed", "mixer_shed", "assay_archive", "contraption_bench", "power_gallery");
        };
        var plan = VillageSchematics.get(choices.get(random.nextInt(choices.size())));
        solid.add(connect(rigid(plan.template().toString()), exit, "building_entrance", Direction.NORTH).getBoundingBox());
        if (size == 0) return;
        var districts = switch (arm) {
            case 0 -> List.of("press_shed", "quarry_station", "assay_archive");
            case 1 -> List.of("gardener_yard", "freight_yard", "dispatch_post");
            default -> List.of("mixer_shed", "watch_store", "power_gallery");
        };
        var flankPlans = districts.stream().filter(id -> !id.equals(plan.id())).toList();
        var flanks = sockets(approach, "building_entrance");
        int index = random.nextInt(flankPlans.size());
        for (int n = 0; n < size; n++) {
            String id = flankPlans.get((index + n) % flankPlans.size());
            var flank = VillageSchematics.get(id);
            solid.add(connect(rigid(flank.template().toString()), flanks.get(n), "building_entrance", Direction.NORTH).getBoundingBox());
        }
    }

    private void lightTerminus(PoolElementStructurePiece road, Direction outward) {
        var end = sockets(road, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        solid.add(place(styled(rigid(DIRECTORY + "street_lamp")), end.pos().relative(outward).relative(outward.getClockWise(), 2), Rotation.NONE).getBoundingBox());
    }

    private void building(Plot plot, WorldStarts.Kind kind) {
        var house = settle(plot, plot.group(), kind);
        if (house == null && !plot.required()) house = settle(plot, "greens", kind);
        if (house == null) return;
        String name = house.getElement().toString();
        if (name.contains("plains_small_farm_1") && kind == WorldStarts.Kind.STONE)
            place(styled(rigid(DIRECTORY + "farm_lights")), house.getPosition(), house.getRotation());
        boolean resident = plot.group().equals("homes");
        for (var s : sockets(house, "bottom")) {
            String from = s.nbt().getString("pool");
            if (from.equals(PLAINS + "villagers")) {
                if (!resident) continue;
                resident = false;
                // Use the house's real villager jigsaw. Force the first cottage adult so a new village has a farmer.
                var villager = plot.adult() ? rigid(PLAINS + "villagers/unemployed") : vanilla(from).getRandomTemplate(random);
                place(villager, s.pos().above(), house.getRotation());
            } else if (from.equals("minecraft:village/common/animals") || from.equals("minecraft:village/common/butcher_animals")
                    || from.equals("minecraft:village/common/sheep")) {
                var animal = vanilla(from).getRandomTemplate(random);
                if (!(animal instanceof EmptyPoolElement)) place(animal, s.pos().above(), house.getRotation());
            } else if (from.equals(PLAINS + "decor")) {
                decorate(styled(pool("decor")), s, house);
            }
        }
    }

    /** The first building from the group that fits the plot, or the first at all when the plot is required. */
    private PoolElementStructurePiece settle(Plot plot, String group, WorldStarts.Kind kind) {
        var candidates = switch (group) {
            case "fitter" -> List.of(rigid(DIRECTORY + "fitters_shop"));
            case "farm" -> List.of(rigid(PLAINS + "houses/plains_small_farm_1"));
            case "workshops" -> jobsFirst(shuffled("workshops"), true);
            // A job house is a home too. The plaza homes stay vanilla: they bring the first adult and spare beds.
            case "homes" -> plot.required() || plot.adult() ? shuffled("homes") : jobsFirst(shuffled("homes"), false);
            default -> shuffled(group).stream()
                // A cavern is too dim for the open field; the small farm brings its own lights.
                .filter(e -> !(kind == WorldStarts.Kind.STONE && e.toString().contains("plains_large_farm"))).toList();
        };
        Fit first = null;
        for (var candidate : candidates) {
            if (candidate instanceof EmptyPoolElement) continue;
            var fit = fit(styled(candidate), plot.socket(), "building_entrance", null);
            if (first == null) first = fit;
            if (free(fit.box(), plot.road())) {
                built.add(candidate.toString());
                return commit(fit);
            }
        }
        return plot.required() && first != null ? commit(first) : null;
    }

    private List<StructurePoolElement> shuffled(String group) {
        return pools.getOrThrow(key(DIRECTORY + group)).getShuffledTemplates(random).stream().distinct().toList();
    }

    /**
     * Copperline job houses not built yet, then the plot's own group. A workshop plot may repeat a job house,
     * but only when nothing else fits it.
     */
    private List<StructurePoolElement> jobsFirst(List<StructurePoolElement> group, boolean repeat) {
        var houses = shuffled("jobs");
        var order = new ArrayList<StructurePoolElement>(houses.stream().filter(e -> !built.contains(e.toString())).toList());
        order.addAll(group);
        if (repeat) order.addAll(houses.stream().filter(e -> built.contains(e.toString())).toList());
        return order;
    }

    private void decorate(StructurePoolElement element, StructureBlockInfo socket, PoolElementStructurePiece parent) {
        if (element instanceof EmptyPoolElement) return;
        var foot = element.getShuffledJigsawBlocks(templates, BlockPos.ZERO, parent.getRotation(), random).stream()
            .filter(j -> j.nbt() != null && j.nbt().getString("name").equals("minecraft:bottom")).findFirst();
        var origin = socket.pos().above().subtract(foot.map(StructureBlockInfo::pos).orElse(BlockPos.ZERO));
        var box = element.getBoundingBox(templates, origin, parent.getRotation());
        // Lamps and hay stay inside their own yard and off every road and neighbor.
        if (!free(box, parent.getBoundingBox())) return;
        place(element, origin, parent.getRotation());
    }

    private PoolElementStructurePiece commit(Fit fit) {
        var piece = place(fit.element(), fit.origin(), fit.rotation());
        solid.add(piece.getBoundingBox());
        return piece;
    }

    private boolean free(BoundingBox box, BoundingBox exempt) {
        for (var taken : solid) if (!taken.equals(exempt) && taken.intersects(box)) return false;
        return true;
    }

    private StructureTemplatePool vanilla(String name) {
        return pools.getOrThrow(key(name));
    }

    private static ResourceKey<StructureTemplatePool> key(String name) {
        return ResourceKey.create(Registries.TEMPLATE_POOL, ResourceLocation.parse(name));
    }
}
