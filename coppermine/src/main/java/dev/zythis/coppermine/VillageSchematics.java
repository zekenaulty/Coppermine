package dev.zythis.coppermine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** A versioned asset has one address, layout and production checklist across all consumers. */
public final class VillageSchematics {
    public record Cell(BlockPos offset, ResourceLocation block, Map<String, String> properties, boolean workshopStorage) {
        BlockState state() {
            var blockType = BuiltInRegistries.BLOCK.getOptional(block).orElseThrow(
                () -> new IllegalStateException("Unknown schematic block " + block));
            var state = blockType.defaultBlockState();
            for (var entry : properties.entrySet()) {
                var property = blockType.getStateDefinition().getProperty(entry.getKey());
                if (property == null) throw new IllegalStateException("Unknown property " + entry.getKey() + " on " + block);
                state = withValue(state, property, entry.getValue());
            }
            return state;
        }

        private static <T extends Comparable<T>> BlockState withValue(BlockState state,
                net.minecraft.world.level.block.state.properties.Property<T> property, String value) {
            return state.setValue(property, property.getValue(value).orElseThrow());
        }

        boolean matches(net.minecraft.world.level.Level level, BlockPos origin, Rotation rotation) {
            var pos = at(origin, offset, rotation);
            var expected = state().rotate(rotation);
            if (workshopStorage) return WorkshopStorage.fits(level, pos, expected, properties.keySet());
            return VillageSchematics.matches(level.getBlockState(pos), expected, properties.keySet());
        }
    }

    static boolean matches(BlockState actual, BlockState expected, java.util.Set<String> properties) {
        if (!actual.is(expected.getBlock())) return false;
        for (String key : properties) {
            var field = expected.getBlock().getStateDefinition().getProperty(key);
            if (!actual.getValue(field).equals(expected.getValue(field))) return false;
        }
        return true;
    }

    public static Direction facing(Rotation rotation) {
        return rotation.rotate(Direction.SOUTH);
    }

    public record Proof(BlockPos offset, String stage) {}
    public record Plan(String id, String title, String district, ResourceLocation template, BlockPos size,
                       List<Cell> cells, List<Proof> proof, BlockPos dropoff) {}

    // The works quarter's buildings (scripts/village_works.py) are industrial plans too.
    private static final Map<String, Plan> PLANS = merge(load("schematic_dictionary.json"), load("works_dictionary.json"));
    // Frozen before the workshop-house redesign. Existing v1 buildings and active
    // commissions retain their complete original inspection contract.
    private static final Map<String, Plan> LEGACY_PLANS = load("schematic_dictionary_legacy_v1.json");
    private VillageSchematics() {}

    public static List<Plan> plans() { return List.copyOf(PLANS.values()); }
    public static Plan get(String id) { return PLANS.get(id); }
    static Plan legacy(String id) { return LEGACY_PLANS.get(id); }
    public static int version() { return 1; }

    /** Select one complete layout. Combining individually matching cells would admit unfinished buildings. */
    static Plan matchingPlan(ServerLevel level, String id, BlockPos origin, Rotation rotation) {
        var current = get(id);
        if (matchesPlan(level, current, origin, rotation)) return current;
        var legacy = legacy(id);
        return matchesPlan(level, legacy, origin, rotation) ? legacy : null;
    }

    private static boolean matchesPlan(ServerLevel level, Plan plan, BlockPos origin, Rotation rotation) {
        return plan != null && plan.cells().stream().allMatch(cell -> {
            var pos = at(origin, cell.offset(), rotation);
            return !level.isOutsideBuildHeight(pos) && level.hasChunkAt(pos) && cell.matches(level, origin, rotation);
        });
    }

    public static BlockPos at(BlockPos origin, BlockPos offset, Rotation rotation) {
        return origin.offset(StructureTemplate.transform(offset, net.minecraft.world.level.block.Mirror.NONE, rotation, BlockPos.ZERO));
    }

    static Rotation rotation(Direction forward) {
        return switch (forward) {
            case SOUTH -> Rotation.NONE;
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> throw new IllegalArgumentException("The entry must face horizontally");
        };
    }

    static long completed(BlockEntity machine, String stage) {
        if (machine == null || !(machine.getLevel() instanceof ServerLevel level)) return 0;
        var data = machine.getPersistentData().getCompound("VillageProduction");
        return atMachine(machine, level, data) ? data.getLong(stage) : 0;
    }

    static String machineStamp(BlockEntity machine) {
        if (machine == null || !(machine.getLevel() instanceof ServerLevel level)) return "";
        var data = machine.getPersistentData().getCompound("VillageProduction");
        return atMachine(machine, level, data) && data.hasUUID("Stamp") ? data.getUUID("Stamp").toString() : "";
    }

    static void produced(BlockEntity machine, String stage, long units) {
        produced(machine, stage, units, null);
    }

    /** The general production count includes every completed batch, even during a sample-specific trial. */
    static void produced(BlockEntity machine, String stage, long units, Item output) {
        if (units <= 0 || !(machine.getLevel() instanceof ServerLevel level)) return;
        var data = machine.getPersistentData();
        var counters = data.getCompound("VillageProduction");
        if (!atMachine(machine, level, counters)) {
            counters = new net.minecraft.nbt.CompoundTag();
            counters.putLong("Position", machine.getBlockPos().asLong());
            counters.putString("Dimension", level.dimension().location().toString());
            data.put("VillageProduction", counters);
        }
        if (!counters.hasUUID("Stamp")) counters.putUUID("Stamp", java.util.UUID.randomUUID());
        counters.putLong(stage, Math.min(Long.MAX_VALUE - units, counters.getLong(stage)) + units);
        if (data.contains(WorkshopTrial.KEY)) WorkshopTrial.produced(machine, stage, output, units);
        machine.setChanged();
    }

    private static boolean atMachine(BlockEntity machine, ServerLevel level, net.minecraft.nbt.CompoundTag data) {
        return data.getLong("Position") == machine.getBlockPos().asLong()
            && data.getString("Dimension").equals(level.dimension().location().toString());
    }

    private static Map<String, Plan> load(String resource) {
        try (var stream = VillageSchematics.class.getResourceAsStream("/data/coppermine/copperline/" + resource)) {
            if (stream == null) throw new IllegalStateException("Missing village schematic dictionary " + resource);
            var root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            if (root.get("version").getAsInt() != version()) throw new IllegalStateException("Unsupported schematic version");
            var result = new LinkedHashMap<String, Plan>();
            for (var value : root.getAsJsonArray("schematics")) {
                var entry = value.getAsJsonObject();
                // Keep historic contracts, non-production buildings and signed delivery addresses exact.
                boolean workshop = !resource.equals("schematic_dictionary_legacy_v1.json")
                    && !entry.getAsJsonArray("proof").isEmpty();
                var dropoff = entry.get("dropoff").isJsonNull() ? null : pos(entry, "dropoff");
                var cells = entry.getAsJsonArray("cells").asList().stream().map(raw -> {
                    var cell = raw.getAsJsonObject();
                    var properties = new LinkedHashMap<String, String>();
                    cell.getAsJsonObject("state").entrySet().forEach(pair ->
                        properties.put(pair.getKey(), pair.getValue().getAsString()));
                    var offset = pos(cell, "at");
                    var block = ResourceLocation.parse(cell.get("block").getAsString());
                    boolean storage = workshop && !offset.equals(dropoff) && (block.equals(ResourceLocation.withDefaultNamespace("barrel"))
                        || block.equals(ResourceLocation.withDefaultNamespace("chest")));
                    return new Cell(offset, block, Map.copyOf(properties), storage);
                }).toList();
                var proof = entry.getAsJsonArray("proof").asList().stream().map(raw -> {
                    var step = raw.getAsJsonObject();
                    return new Proof(pos(step, "at"), step.get("stage").getAsString());
                }).toList();
                var id = entry.get("id").getAsString();
                var plan = new Plan(id, entry.get("title").getAsString(), entry.get("district").getAsString(),
                    ResourceLocation.parse(entry.get("template").getAsString()), pos(entry, "size"), cells, proof,
                    dropoff);
                if (result.put(id, plan) != null) throw new IllegalStateException("Duplicate schematic " + id);
            }
            return java.util.Collections.unmodifiableMap(result);
        } catch (java.io.IOException ex) {
            throw new java.io.UncheckedIOException(ex);
        }
    }

    private static Map<String, Plan> merge(Map<String, Plan> first, Map<String, Plan> second) {
        var result = new LinkedHashMap<>(first);
        for (var entry : second.entrySet())
            if (result.put(entry.getKey(), entry.getValue()) != null) throw new IllegalStateException("Duplicate schematic " + entry.getKey());
        return java.util.Collections.unmodifiableMap(result);
    }

    private static BlockPos pos(JsonObject entry, String name) {
        var arr = entry.getAsJsonArray(name);
        return new BlockPos(arr.get(0).getAsInt(), arr.get(1).getAsInt(), arr.get(2).getAsInt());
    }
}
