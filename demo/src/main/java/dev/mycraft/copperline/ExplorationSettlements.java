package dev.mycraft.copperline;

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
    private static final String DIRECTORY = "mycraft:expedition/v1/";
    private static final String PLAINS = "minecraft:village/plains/";
    private final StructureTemplateManager templates;
    private final Registry<StructureTemplatePool> pools;
    private final StructurePiecesBuilder pieces;
    private final RandomSource random;
    // Everything a new building must not overlap: plaza, road lines, industry, lamps and the buildings so far.
    private final List<BoundingBox> solid = new ArrayList<>();
    // Every building placed so far, by pool element, so each job house appears once before any repeats.
    private final java.util.Set<String> built = new java.util.HashSet<>();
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
            layout.center(layout.pool("dungeons"), floor);
            var annex = VillageSchematics.get((seed & 1) == 0 ? "dungeon_cache" : "dungeon_supply");
            layout.place(rigid(annex.template().toString()), floor.offset(-25, 0, -25), Rotation.NONE);
        } else {
            layout.style = dev.mycraft.copperline.palette.Palettes.style(registries, villageStyle(environment)).orElse(null);
            layout.village(floor, environment, size);
        }
    }

    /** {@code mycraft:village_style/<world>}, a processor list in {@code data/mycraft/worldgen/processor_list/village_style/}. */
    static ResourceLocation villageStyle(WorldStarts.Kind kind) {
        return ResourceLocation.fromNamespaceAndPath("mycraft", "village_style/" + kind.name().toLowerCase(java.util.Locale.ROOT));
    }

    private StructurePoolElement styled(StructurePoolElement element) {
        return style == null ? element : dev.mycraft.copperline.palette.Palettes.styled(element, style);
    }

    private StructurePoolElement pool(String name) {
        return pools.getOrThrow(key(DIRECTORY + name)).getRandomTemplate(random);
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
                end = lane;
            }
            if (lanes > 0) lightTerminus(end, outward);
            if (arm <= size) industrialExtension(end, outward, size, arm);
        }
        plots.addAll(later);
        // Reserve food, the fitter and ordinary homes before a deep workshop
        // annex can claim neighboring space. Optional plots still use free().
        for (var plot : plots) if (plot.required()) building(plot, kind);
        for (var plot : plots) if (!plot.required()) building(plot, kind);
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

    private PoolElementStructurePiece road(StructurePoolElement element, StructureBlockInfo socket) {
        var piece = connect(element, socket, "street", Direction.NORTH);
        solid.add(strip(piece));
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
        var approach = connect(rigid("mycraft:village/v1/industrial_road"), end, "street", Direction.NORTH);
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
