package dev.zythis.coppermine.worldedit.server.meta;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.zythis.coppermine.worldedit.server.clipboard.ClipboardData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.saveddata.SavedData;

public final class WorldEditStructureInstancesSavedData extends SavedData {
    public static final String DATA_NAME = "coppermine_worldedit_instances";

    private static final Codec<InstanceData> INSTANCE_CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.fieldOf("templateId").forGetter(InstanceData::templateId),
            Codec.STRING.fieldOf("dimension").forGetter(InstanceData::dimension),
            Codec.INT.fieldOf("originX").forGetter(InstanceData::originX),
            Codec.INT.fieldOf("originY").forGetter(InstanceData::originY),
            Codec.INT.fieldOf("originZ").forGetter(InstanceData::originZ),
            Codec.INT.fieldOf("sizeX").forGetter(InstanceData::sizeX),
            Codec.INT.fieldOf("sizeY").forGetter(InstanceData::sizeY),
            Codec.INT.fieldOf("sizeZ").forGetter(InstanceData::sizeZ),
            Codec.STRING.optionalFieldOf("rotation", "unknown").forGetter(InstanceData::rotation),
            Codec.STRING.optionalFieldOf("mirror", "unknown").forGetter(InstanceData::mirror),
            Codec.list(Codec.STRING).optionalFieldOf("entities", List.of()).forGetter(InstanceData::entities),
            Codec.LONG.optionalFieldOf("createdAt", 0L).forGetter(InstanceData::createdAt)
    ).apply(instance, InstanceData::new));

    private static final Codec<Map<String, InstanceData>> INSTANCE_MAP_CODEC =
            Codec.unboundedMap(Codec.STRING, INSTANCE_CODEC);

    public static final Codec<WorldEditStructureInstancesSavedData> CODEC =
            RecordCodecBuilder.create(instance -> instance.group(
                    INSTANCE_MAP_CODEC.optionalFieldOf("instances", Map.of()).forGetter(data -> data.instances)
            ).apply(instance, WorldEditStructureInstancesSavedData::new));

    public static final SavedData.Factory<WorldEditStructureInstancesSavedData> FACTORY =
            new SavedData.Factory<>(WorldEditStructureInstancesSavedData::new, WorldEditStructureInstancesSavedData::load, null);

    private final Map<String, InstanceData> instances;

    public WorldEditStructureInstancesSavedData() {
        this(Map.of());
    }

    private WorldEditStructureInstancesSavedData(Map<String, InstanceData> instances) {
        this.instances = new HashMap<>(instances);
    }

    public static WorldEditStructureInstancesSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    private static WorldEditStructureInstancesSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        return CODEC.parse(NbtOps.INSTANCE, tag).result().orElseGet(WorldEditStructureInstancesSavedData::new);
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CODEC.encodeStart(NbtOps.INSTANCE, this).result()
                .ifPresent(encoded -> tag.merge((CompoundTag) encoded));
        return tag;
    }

    public static InstanceRecord recordTemplatePaste(
            ServerLevel level,
            ResourceLocation templateId,
            BlockPos origin,
            ClipboardData clipboard) {
        if (level == null || templateId == null || origin == null || clipboard == null) {
            return null;
        }
        BlockPos size = sizeFromClipboard(clipboard);
        WorldEditStructureInstancesSavedData data = get(level.getServer());
        return data.addInstance(templateId, level.dimension().location().toString(), origin, size);
    }

    public Optional<InstanceRecord> find(UUID instanceId) {
        if (instanceId == null) {
            return Optional.empty();
        }
        InstanceData data = instances.get(instanceId.toString());
        if (data == null) {
            return Optional.empty();
        }
        return Optional.of(new InstanceRecord(instanceId, data));
    }

    public List<InstanceRecord> listNear(ServerLevel level, BlockPos center, int radius) {
        if (level == null || center == null || radius <= 0) {
            return List.of();
        }
        String dimension = level.dimension().location().toString();
        long radiusSq = (long) radius * radius;
        List<InstanceRecord> results = new ArrayList<>();
        for (Map.Entry<String, InstanceData> entry : instances.entrySet()) {
            InstanceData data = entry.getValue();
            if (!dimension.equals(data.dimension())) {
                continue;
            }
            long dx = (long) data.originX() - center.getX();
            long dy = (long) data.originY() - center.getY();
            long dz = (long) data.originZ() - center.getZ();
            long distSq = dx * dx + dy * dy + dz * dz;
            if (distSq <= radiusSq) {
                results.add(new InstanceRecord(UUID.fromString(entry.getKey()), data));
            }
        }
        return results;
    }

    private InstanceRecord addInstance(ResourceLocation templateId, String dimension, BlockPos origin, BlockPos size) {
        UUID id = UUID.randomUUID();
        String dim = dimension == null ? "unknown" : dimension;
        InstanceData data = new InstanceData(
                templateId.toString(),
                dim,
                origin.getX(),
                origin.getY(),
                origin.getZ(),
                Math.max(1, size.getX()),
                Math.max(1, size.getY()),
                Math.max(1, size.getZ()),
                "unknown",
                "unknown",
                List.of(),
                System.currentTimeMillis());
        instances.put(id.toString(), data);
        setDirty();
        return new InstanceRecord(id, data);
    }

    private static BlockPos sizeFromClipboard(ClipboardData clipboard) {
        BlockPos maxOffset = clipboard.getMaxOffset();
        return new BlockPos(maxOffset.getX() + 1, maxOffset.getY() + 1, maxOffset.getZ() + 1);
    }

    public record InstanceRecord(UUID id, InstanceData data) {
    }

    public record InstanceData(
            String templateId,
            String dimension,
            int originX,
            int originY,
            int originZ,
            int sizeX,
            int sizeY,
            int sizeZ,
            String rotation,
            String mirror,
            List<String> entities,
            long createdAt) {
    }
}
