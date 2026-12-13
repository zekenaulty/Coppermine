package dev.mycraft.copperline;

import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.JigsawBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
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
        return pools.getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, ResourceLocation.parse(DIRECTORY + name))).getRandomTemplate(random);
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

    private PoolElementStructurePiece connect(StructurePoolElement child, StructureBlockInfo socket, String entrance, Direction localFace) {
        var entry = child.getShuffledJigsawBlocks(templates, BlockPos.ZERO, Rotation.NONE, random).stream()
            .filter(s -> s.nbt() != null && s.nbt().getString("name").equals("minecraft:" + entrance))
            .filter(s -> localFace == null || facing(s) == localFace).findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Missing " + entrance + " connector in " + child));
        var out = facing(socket);
        for (Rotation rotation : Rotation.values()) {
            if (rotation.rotate(facing(entry)) == out.getOpposite()) {
                return place(child, socket.pos().relative(out).subtract(entry.pos().rotate(rotation)), rotation);
            }
        }
        throw new IllegalArgumentException("Settlement entrance must face horizontally in " + child);
    }

    private static Direction facing(StructureBlockInfo socket) {
        return JigsawBlock.getFrontFacing(socket.state());
    }

    private void village(BlockPos floor, WorldStarts.Kind kind, int size) {
        var plaza = center(styled(pool("squares")), floor);
        var starts = sockets(plaza, "street");
        // The four guaranteed frontages give even the smallest settlement food, tools and spare beds.
        var frontages = List.of("fitter", "farm", "homes", "homes");
        for (int arm = 0; arm < starts.size(); arm++) {
            var source = starts.get(arm);
            var street = connect(styled(rigid(PLAINS + "streets/straight_02")), source, "street", Direction.NORTH);
            var entrance = sockets(street, "building_entrance").getFirst();
            building(entrance, frontages.get(arm), kind, arm == 2, true);
            if (size == 0 && arm == 0) industrialExtension(street, facing(source), 0, arm);
            if (size == 0 || (size == 1 && arm >= 2)) continue;

            var exit = sockets(street, "street").stream().filter(s -> facing(s) == facing(source)).findFirst().orElseThrow();
            var lane = connect(styled(rigid(PLAINS + "streets/straight_06")), exit, "street", Direction.NORTH);
            var doors = sockets(lane, "building_entrance");
            // Two plots on opposite sides of the lane. Mid-lane sockets leave both ends clear.
            for (var side : List.of(facing(source).getClockWise(), facing(source).getCounterClockWise())) {
                var door = doors.stream().filter(s -> facing(s) == side)
                    .min(Comparator.comparingDouble(s -> s.pos().distSqr(lane.getPosition().offset(new BlockPos(8, 1, 9).rotate(lane.getRotation()))))).orElseThrow();
                boolean housing = side == facing(source).getClockWise();
                building(door, housing ? "homes" : arm == 3 ? "farm" : "workshops", kind, housing && arm % 2 == 0, false);
            }
            lightTerminus(lane, facing(source));
            if (arm <= size) industrialExtension(lane, facing(source), size, arm);
        }
    }

    private void industrialExtension(PoolElementStructurePiece road, Direction outward, int size, int arm) {
        var end = sockets(road, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        var approach = connect(rigid("mycraft:village/v1/industrial_road"), end, "street", Direction.NORTH);
        var exit = sockets(approach, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        var choices = switch (arm) {
            case 0 -> size == 0 ? List.of("ore_mill", "quarry_station")
                : size == 1 ? List.of("ore_mill", "ore_crusher", "quarry_station")
                : List.of("ore_crusher", "wash_mill", "wash_crusher", "refinery_crew");
            case 1 -> List.of("dispatch_post", "freight_yard", "gardener_yard", "watch_store");
            default -> List.of("press_shed", "mixer_shed", "assay_archive", "contraption_bench", "power_gallery");
        };
        var plan = VillageSchematics.get(choices.get(random.nextInt(choices.size())));
        connect(rigid(plan.template().toString()), exit, "building_entrance", Direction.NORTH);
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
            connect(rigid(flank.template().toString()), flanks.get(n), "building_entrance", Direction.NORTH);
        }
    }

    private void lightTerminus(PoolElementStructurePiece road, Direction outward) {
        var end = sockets(road, "street").stream().filter(s -> facing(s) == outward).findFirst().orElseThrow();
        place(styled(rigid(DIRECTORY + "street_lamp")), end.pos().relative(outward).relative(outward.getClockWise(), 2), Rotation.NONE);
    }

    private void building(StructureBlockInfo socket, String group, WorldStarts.Kind kind, boolean populate, boolean requireAdult) {
        var element = switch (group) {
            case "fitter" -> rigid(DIRECTORY + "fitters_shop");
            case "farm" -> rigid(PLAINS + "houses/plains_small_farm_1");
            default -> pool(group);
        };
        var house = connect(styled(element), socket, "building_entrance", null);
        if (group.equals("farm") && kind == WorldStarts.Kind.STONE)
            place(styled(rigid(DIRECTORY + "farm_lights")), house.getPosition(), house.getRotation());
        if (populate) {
            // Use the house's real villager jigsaw. Force the first cottage adult so a new village has a farmer.
            var bed = sockets(house, "bottom").stream().filter(s -> s.nbt().getString("pool").equals(PLAINS + "villagers")).findFirst();
            bed.ifPresent(s -> {
                var resident = requireAdult ? rigid(PLAINS + "villagers/unemployed")
                    : pools.getOrThrow(ResourceKey.create(Registries.TEMPLATE_POOL, ResourceLocation.parse(PLAINS + "villagers"))).getRandomTemplate(random);
                place(resident, s.pos().above(), house.getRotation());
            });
        }
    }
}
