package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.zythis.coppermine.worldedit.server.undo.EditSession;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.WeakHashMap;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Moves a whole base to a searched destination in the same world, and keeps a snapshot so the move can be
 * reverted. The two sites swap contents: the base goes to the destination and the destination's untouched
 * ground fills the old site. The team's claims, home address, respawn points, nearby-village record and the
 * team's players inside the base move with it. Mobile golems must be docked first.
 */
@EventBusSubscriber(modid = "coppermine")
final class HomeRelocation {
    private static final TicketType<ChunkPos> TICKET = TicketType.create("coppermine_home_move",
        Comparator.comparingLong(ChunkPos::toLong), 1400);
    private static final int TICKETS_PER_TICK = 8;
    private static final int REVERT_TICKS = 2400;
    private static final Map<MinecraftServer, List<Revert>> REVERTS = new WeakHashMap<>();

    private HomeRelocation() {}

    /** A cuboid's blocks and block data, in y, z, x order. */
    record Region(BlockPos min, BlockPos max, BlockState[] states, Map<Integer, CompoundTag> data) {
        static Region capture(ServerLevel level, BlockPos min, BlockPos max) {
            var states = new BlockState[volume(min, max)];
            var data = new HashMap<Integer, CompoundTag>();
            var pos = new BlockPos.MutableBlockPos();
            int i = 0;
            for (int y = min.getY(); y <= max.getY(); y++)
                for (int z = min.getZ(); z <= max.getZ(); z++)
                    for (int x = min.getX(); x <= max.getX(); x++, i++) {
                        pos.set(x, y, z);
                        states[i] = level.getBlockState(pos);
                        var blockEntity = level.getBlockEntity(pos);
                        if (blockEntity != null) data.put(i, EditSession.capture(blockEntity));
                    }
            return new Region(min.immutable(), max.immutable(), states, data);
        }

        int indexAt(BlockPos at, BlockPos pos) {
            int x = pos.getX() - at.getX(), y = pos.getY() - at.getY(), z = pos.getZ() - at.getZ();
            int width = max.getX() - min.getX() + 1, depth = max.getZ() - min.getZ() + 1;
            if (x < 0 || x >= width || z < 0 || z >= depth || y < 0 || y > max.getY() - min.getY()) return -1;
            return (y * depth + z) * width + x;
        }

        /** Writes these contents with their lowest corner at {@code at}, the way a WorldEdit paste does. */
        void place(ServerLevel level, BlockPos at) {
            var session = EditSession.copy(level);
            var offset = at.subtract(min);
            int i = 0;
            for (int y = 0; y <= max.getY() - min.getY(); y++)
                for (int z = 0; z <= max.getZ() - min.getZ(); z++)
                    for (int x = 0; x <= max.getX() - min.getX(); x++, i++) {
                        var tag = data.get(i);
                        session.set(at.offset(x, y, z), states[i],
                            tag == null ? null : HomeLinks.forPaste(states[i], tag, offset));
                    }
            session.commit();
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putLong("Min", min.asLong());
            tag.putLong("Max", max.asLong());
            var palette = new IdentityHashMap<BlockState, Integer>();
            var paletteTag = new ListTag();
            var indices = new int[states.length];
            for (int i = 0; i < states.length; i++) {
                indices[i] = palette.computeIfAbsent(states[i], state -> {
                    paletteTag.add(NbtUtils.writeBlockState(state));
                    return paletteTag.size() - 1;
                });
            }
            tag.put("Palette", paletteTag);
            tag.putIntArray("Blocks", indices);
            var dataTag = new ListTag();
            data.forEach((index, blockData) -> {
                var entry = new CompoundTag();
                entry.putInt("I", index);
                entry.put("D", blockData);
                dataTag.add(entry);
            });
            tag.put("Data", dataTag);
            return tag;
        }

        static Region load(CompoundTag tag, HolderGetter<Block> blocks) {
            var min = BlockPos.of(tag.getLong("Min"));
            var max = BlockPos.of(tag.getLong("Max"));
            var paletteTag = tag.getList("Palette", Tag.TAG_COMPOUND);
            var palette = new BlockState[paletteTag.size()];
            for (int i = 0; i < palette.length; i++) palette[i] = NbtUtils.readBlockState(blocks, paletteTag.getCompound(i));
            var indices = tag.getIntArray("Blocks");
            if (indices.length != volume(min, max)) throw new IllegalArgumentException("A saved site has the wrong size");
            var states = new BlockState[indices.length];
            for (int i = 0; i < indices.length; i++) states[i] = palette[indices[i]];
            var data = new HashMap<Integer, CompoundTag>();
            for (var entry : tag.getList("Data", Tag.TAG_COMPOUND)) {
                var compound = (CompoundTag) entry;
                data.put(compound.getInt("I"), compound.getCompound("D"));
            }
            return new Region(min, max, states, data);
        }
    }

    /** Everything a revert needs, written before the move changes anything. */
    static final class Record {
        UUID owner;
        ResourceKey<Level> dimension;
        BlockPos min, max, shift;
        Region source, target;
        List<CompoundTag> sourceEntities = List.of(), targetEntities = List.of();
        long[] claims = new long[0];
        @Nullable BlockPos home, origin;
        @Nullable BlockPos villageAnchor, village;
        boolean villageGenerated, villageReady;

        BlockPos targetMin() { return min.offset(shift); }
        BlockPos targetMax() { return max.offset(shift); }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putUUID("Owner", owner);
            tag.putString("Dimension", dimension.location().toString());
            tag.putLong("Min", min.asLong());
            tag.putLong("Max", max.asLong());
            tag.putLong("Shift", shift.asLong());
            tag.put("Source", source.save());
            tag.put("Target", target.save());
            tag.put("SourceEntities", list(sourceEntities));
            tag.put("TargetEntities", list(targetEntities));
            tag.put("Claims", new LongArrayTag(claims));
            if (home != null) tag.putLong("Home", home.asLong());
            if (origin != null) tag.putLong("Origin", origin.asLong());
            if (villageAnchor != null) {
                tag.putLong("VillageAnchor", villageAnchor.asLong());
                if (village != null) tag.putLong("Village", village.asLong());
                tag.putBoolean("VillageGenerated", villageGenerated);
                tag.putBoolean("VillageReady", villageReady);
            }
            return tag;
        }

        static Record load(CompoundTag tag, HolderGetter<Block> blocks) {
            var record = new Record();
            record.owner = tag.getUUID("Owner");
            record.dimension = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(tag.getString("Dimension")));
            record.min = BlockPos.of(tag.getLong("Min"));
            record.max = BlockPos.of(tag.getLong("Max"));
            record.shift = BlockPos.of(tag.getLong("Shift"));
            record.source = Region.load(tag.getCompound("Source"), blocks);
            record.target = Region.load(tag.getCompound("Target"), blocks);
            record.sourceEntities = compounds(tag.getList("SourceEntities", Tag.TAG_COMPOUND));
            record.targetEntities = compounds(tag.getList("TargetEntities", Tag.TAG_COMPOUND));
            record.claims = tag.getLongArray("Claims");
            if (tag.contains("Home")) record.home = BlockPos.of(tag.getLong("Home"));
            if (tag.contains("Origin", Tag.TAG_LONG)) record.origin = BlockPos.of(tag.getLong("Origin"));
            if (tag.contains("VillageAnchor")) {
                record.villageAnchor = BlockPos.of(tag.getLong("VillageAnchor"));
                if (tag.contains("Village")) record.village = BlockPos.of(tag.getLong("Village"));
                record.villageGenerated = tag.getBoolean("VillageGenerated");
                record.villageReady = tag.getBoolean("VillageReady");
            }
            return record;
        }

        private static ListTag list(List<CompoundTag> tags) {
            var list = new ListTag();
            list.addAll(tags);
            return list;
        }

        private static List<CompoundTag> compounds(ListTag list) {
            var tags = new ArrayList<CompoundTag>();
            for (var tag : list) tags.add((CompoundTag) tag);
            return tags;
        }
    }

    static Path file(MinecraftServer server, UUID owner) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("coppermine_home_moves").resolve(owner + ".dat");
    }

    static boolean hasRecord(MinecraftServer server, UUID owner) {
        return Files.exists(file(server, owner));
    }

    /**
     * Moves the base in {@code min..max} so {@code origin} lands on {@code target}. The x and z shift must be whole
     * chunks so claims move one for one. Every chunk of both sites must be loaded. Empty means it moved.
     */
    static Optional<String> move(ServerLevel level, UUID owner, BlockPos origin, BlockPos min, BlockPos max,
            BlockPos target, @Nullable BlockPos village) {
        return move(level, owner, origin, min, max, target, village, null);
    }

    static Optional<String> move(ServerLevel level, UUID owner, BlockPos origin, BlockPos min, BlockPos max,
            BlockPos target, @Nullable BlockPos village, @Nullable ServerPlayer requester) {
        var shift = target.subtract(origin);
        if ((shift.getX() & 15) != 0 || (shift.getZ() & 15) != 0) return Optional.of("the destination is not chunk-aligned");
        if (reverting(level.getServer(), owner)) return Optional.of("your base is already moving back");
        if (box(min, max).intersects(box(min.offset(shift), max.offset(shift))))
            return Optional.of("the two sites overlap");
        var homes = HubContent.Registry.of(level.getServer());
        var homestead = homes.get(owner, HubContent.Home.WILDS);
        if (homestead == null || !homestead.origin().equals(origin))
            return Optional.of("the registered home has changed since the search started");
        if (!box(min, max).contains(homestead.pos().getCenter()))
            return Optional.of("the arrival point is outside the base");
        var record = new Record();
        record.origin = origin.immutable();
        record.owner = owner;
        record.dimension = level.dimension();
        record.min = min.immutable();
        record.max = max.immutable();
        record.shift = shift.immutable();
        if (!loaded(level, record)) return Optional.of("both sites must be loaded");
        var refusal = refusal(level, record);
        if (refusal.isPresent()) return refusal;

        record.source = Region.capture(level, record.min, record.max);
        record.target = Region.capture(level, record.targetMin(), record.targetMax());
        record.home = homestead.pos();
        var blocked = HomeTerrain.refusal(level, record, false)
            .or(() -> landingRefusal(level, requester, record, false));
        if (blocked.isPresent()) return blocked;
        record.sourceEntities = save(level, box(record.min, record.max));
        record.targetEntities = save(level, box(record.targetMin(), record.targetMax()));
        var nearby = NearbyVillages.registry(level);
        var entry = nearby.get(owner);
        if (entry != null) {
            record.villageAnchor = entry.anchor;
            record.village = entry.village;
            record.villageGenerated = entry.generated;
            record.villageReady = entry.status == NearbyVillages.Status.READY;
        }
        var respawns = OfflineHomeRespawns.prepare(level.getServer(), record, false);
        if (respawns.isEmpty()) return Optional.of("the team's offline respawns could not be checked");
        try (var claims = new HomeClaimTransfer(level)) {
            var denied = claims.apply(record, false);
            if (denied.isPresent()) return denied;
            try {
                write(level.getServer(), record);
            } catch (IOException failure) {
                LogUtils.getLogger().error("Could not save a home move for revert", failure);
                return Optional.of("the move could not be saved for revert, so nothing was changed");
            }

            try {
                // Entities leave before the blocks change, so nothing hanging drops mid-swap.
                discard(level, box(record.min, record.max));
                discard(level, box(record.targetMin(), record.targetMax()));
                record.source.place(level, record.targetMin());
                record.target.place(level, record.min);
                spawn(level, record.sourceEntities, shift);
                spawn(level, record.targetEntities, BlockPos.ZERO.subtract(shift));
                homes.relocate(owner, HubContent.Home.WILDS, target, homestead.arrivalAt(target));
                if (village != null) {
                    nearby.entries.put(owner, new NearbyVillages.Entry(owner, target));
                    nearby.complete(owner, village, false);
                }
                carryPlayers(level, owner, box(record.min, record.max), shift);
            } catch (RuntimeException failure) {
                LogUtils.getLogger().error("A home move failed part way; restoring both sites", failure);
                restore(level, record);
                delete(level.getServer(), owner);
                return Optional.of("the move failed part way and both sites were restored");
            }
            claims.commit();
            respawns.get().commit();
        }
        return Optional.empty();
    }

    /** Puts both sites back as they were before the last move. Both must be loaded. Empty means it reverted. */
    static Optional<String> revert(ServerLevel level, UUID owner) {
        return revert(level, owner, null);
    }

    static Optional<String> revert(ServerLevel level, UUID owner, @Nullable ServerPlayer requester) {
        Record record;
        try {
            record = read(level.getServer(), owner, level.holderLookup(Registries.BLOCK));
        } catch (IOException | RuntimeException failure) {
            LogUtils.getLogger().error("Could not read a home move record", failure);
            return Optional.of("the saved move could not be read");
        }
        if (record == null) return Optional.of("there is no move to revert");
        if (!record.dimension.equals(level.dimension())) return Optional.of("the move was made in another world");
        if (!record.owner.equals(owner)) return Optional.of("the saved move belongs to a different team");
        if (!loaded(level, record)) return Optional.of("both sites must be loaded");
        var home = HubContent.Registry.of(level.getServer()).get(owner, HubContent.Home.WILDS);
        // Before separate origins, a team could change the arrival after moving. Its migrated
        // center may be anywhere inside the moved box. New snapshots have an exact address.
        if (home == null || record.home == null || (record.origin == null
                ? !box(record.targetMin(), record.targetMax()).contains(home.origin().getCenter())
                : !record.origin.offset(record.shift).equals(home.origin())))
            return Optional.of("your registered home is no longer at the moved site");
        var refusal = refusal(level, record);
        if (refusal.isPresent()) return refusal;
        var blocked = HomeTerrain.refusal(level, record, true)
            .or(() -> landingRefusal(level, requester, record, true));
        if (blocked.isPresent()) return blocked;
        var respawns = OfflineHomeRespawns.prepare(level.getServer(), record, true);
        if (respawns.isEmpty()) return Optional.of("the team's offline respawns could not be checked");
        try (var claims = new HomeClaimTransfer(level)) {
            var denied = claims.apply(record, true);
            if (denied.isPresent()) return denied;
            restore(level, record);
            claims.commit();
            respawns.get().commit();
        }
        delete(level.getServer(), owner);
        return Optional.empty();
    }

    private static boolean loaded(ServerLevel level, Record record) {
        return chunks(record.min, record.max).stream().allMatch(pos -> NearbyWildsHomes.ready(level, pos))
            && chunks(record.targetMin(), record.targetMax()).stream().allMatch(pos -> NearbyWildsHomes.ready(level, pos));
    }

    private static void restore(ServerLevel level, Record record) {
        var back = BlockPos.ZERO.subtract(record.shift);
        discard(level, box(record.min, record.max));
        discard(level, box(record.targetMin(), record.targetMax()));
        record.source.place(level, record.min);
        record.target.place(level, record.targetMin());
        spawn(level, record.sourceEntities, BlockPos.ZERO);
        spawn(level, record.targetEntities, BlockPos.ZERO);
        if (record.home != null)
            HubContent.Registry.of(level.getServer()).relocate(record.owner, HubContent.Home.WILDS,
                record.origin == null ? record.home : record.origin, record.home);
        var nearby = NearbyVillages.registry(level);
        if (record.villageAnchor != null) {
            nearby.entries.put(record.owner, new NearbyVillages.Entry(record.owner, record.villageAnchor));
            if (record.villageReady && record.village != null) nearby.complete(record.owner, record.village, record.villageGenerated);
            nearby.setDirty();
        }
        carryPlayers(level, record.owner, box(record.targetMin(), record.targetMax()), back);
    }

    /**
     * What already stops this base from moving, asked before the long destination search. The move asks again.
     * A base that is not fully loaded yet is left to that later check.
     */
    static Optional<String> refusalBeforeSearch(ServerLevel level, UUID owner, BlockPos min, BlockPos max) {
        for (var pos : chunks(min, max))
            if (level.getChunkSource().getChunkNow(pos.x, pos.z) == null || !level.areEntitiesLoaded(pos.toLong())) return Optional.empty();
        var site = box(min, max);
        return golems(level, site)
            .or(() -> level.players().stream().anyMatch(p -> site.contains(p.position()) && !HubContent.owner(p).equals(owner))
                ? Optional.of("another team's player is inside the base") : Optional.empty())
            .or(() -> HomeLinks.refusal(level, min, max))
            .or(() -> HomeClaimTransfer.forceLoaded(level, min, max));
    }

    private static Optional<String> refusal(ServerLevel level, Record record) {
        var owner = record.owner;
        var source = box(record.min, record.max);
        var target = box(record.targetMin(), record.targetMax());
        var golems = golems(level, source, target);
        if (golems.isPresent()) return golems;
        for (var player : level.players())
            if ((source.contains(player.position()) || target.contains(player.position())) && !HubContent.owner(player).equals(owner))
                return Optional.of("another team's player is inside one of the sites");
        return HomeLinks.refusal(level, record.min, record.max)
            .or(() -> HomeLinks.refusal(level, record.targetMin(), record.targetMax()));
    }

    private static Optional<String> golems(ServerLevel level, AABB... boxes) {
        for (var box : boxes)
            if (!level.getEntitiesOfClass(MobileGolem.class, box).isEmpty())
                return Optional.of("dock or pick up the mobile golems in the base first");
        return Optional.empty();
    }

    static AABB box(BlockPos min, BlockPos max) {
        return new AABB(min.getX(), min.getY(), min.getZ(), max.getX() + 1, max.getY() + 1, max.getZ() + 1);
    }

    private static int volume(BlockPos min, BlockPos max) {
        return (max.getX() - min.getX() + 1) * (max.getY() - min.getY() + 1) * (max.getZ() - min.getZ() + 1);
    }

    static List<ChunkPos> chunks(BlockPos min, BlockPos max) {
        return ChunkPos.rangeClosed(new ChunkPos(min), new ChunkPos(max)).toList();
    }

    private static boolean movable(Entity entity) {
        return !(entity instanceof Player) && entity.getVehicle() == null && !entity.isRemoved();
    }

    private static List<CompoundTag> save(ServerLevel level, AABB box) {
        var saved = new ArrayList<CompoundTag>();
        for (var entity : level.getEntities((Entity) null, box, HomeRelocation::movable)) {
            var tag = new CompoundTag();
            if (entity.saveAsPassenger(tag)) saved.add(tag);
        }
        return saved;
    }

    private static void discard(ServerLevel level, AABB box) {
        for (var entity : level.getEntities((Entity) null, box, HomeRelocation::movable))
            entity.getSelfAndPassengers().filter(e -> !(e instanceof Player)).toList().forEach(Entity::discard);
    }

    private static void spawn(ServerLevel level, List<CompoundTag> saved, BlockPos shift) {
        for (var tag : saved) {
            var entity = EntityType.loadEntityRecursive(shifted(tag.copy(), shift), level, loaded -> loaded);
            if (entity != null && !level.tryAddFreshEntityWithPassengers(entity))
                LogUtils.getLogger().warn("A moved {} could not be placed again", entity.getType());
        }
    }

    /** Moves an entity's saved position, its attachment block (frames, paintings) and its passengers. */
    static CompoundTag shifted(CompoundTag tag, BlockPos shift) {
        if (shift.equals(BlockPos.ZERO)) return tag;
        var pos = tag.getList("Pos", Tag.TAG_DOUBLE);
        if (pos.size() == 3) {
            var moved = new ListTag();
            moved.add(DoubleTag.valueOf(pos.getDouble(0) + shift.getX()));
            moved.add(DoubleTag.valueOf(pos.getDouble(1) + shift.getY()));
            moved.add(DoubleTag.valueOf(pos.getDouble(2) + shift.getZ()));
            tag.put("Pos", moved);
        }
        if (tag.contains("TileX", Tag.TAG_INT)) {
            tag.putInt("TileX", tag.getInt("TileX") + shift.getX());
            tag.putInt("TileY", tag.getInt("TileY") + shift.getY());
            tag.putInt("TileZ", tag.getInt("TileZ") + shift.getZ());
        }
        var attached = tag.getIntArray("block_pos");
        if (attached.length == 3)
            tag.put("block_pos", new IntArrayTag(new int[] {
                attached[0] + shift.getX(), attached[1] + shift.getY(), attached[2] + shift.getZ()}));
        for (var passenger : tag.getList("Passengers", Tag.TAG_COMPOUND)) shifted((CompoundTag) passenger, shift);
        return tag;
    }

    /** The team's players inside the site go with it, and respawn points inside it follow. */
    private static void carryPlayers(ServerLevel level, UUID owner, AABB site, BlockPos shift) {
        for (var player : List.copyOf(level.getServer().getPlayerList().getPlayers())) {
            if (!HubContent.owner(player).equals(owner)) continue;
            carryPlayer(player, level, site, shift);
        }
    }

    /** Read the two pastes in their final coordinates, including the saved source on undo. */
    private record SwappedBlocks(ServerLevel level, Record record, BlockPos sourceAt, BlockPos targetAt)
            implements BlockGetter {
        @Override public int getHeight() { return level.getHeight(); }
        @Override public int getMinBuildHeight() { return level.getMinBuildHeight(); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) {
            // A lid just outside the paste can reach in. Inside, replacing the contents of the
            // same shulker block keeps its live opening progress, which isn't saved in its tag.
            var chunk = level.getChunkForCollisions(pos.getX() >> 4, pos.getZ() >> 4);
            var live = chunk instanceof LevelChunk loaded ? loaded.getBlockEntities().get(pos) : null;
            if (live instanceof ShulkerBoxBlockEntity && getBlockState(pos).is(live.getBlockState().getBlock()))
                return live;
            int source = record.source.indexAt(sourceAt, pos);
            if (source >= 0) return copiedEntity(record.source, source, pos);
            int target = record.target.indexAt(targetAt, pos);
            if (target >= 0) return copiedEntity(record.target, target, pos);
            return live;
        }

        private @Nullable BlockEntity copiedEntity(Region region, int index, BlockPos pos) {
            var data = region.data.get(index);
            return data == null ? null : BlockEntity.loadStatic(pos.immutable(), region.states[index], data.copy(),
                level.registryAccess());
        }

        @Override public BlockState getBlockState(BlockPos pos) {
            int source = record.source.indexAt(sourceAt, pos);
            if (source >= 0) return record.source.states[source];
            int target = record.target.indexAt(targetAt, pos);
            if (target >= 0) return record.target.states[target];
            // A shoulder may extend outside the paste. Never load new chunks to check it.
            var chunk = level.getChunkForCollisions(pos.getX() >> 4, pos.getZ() >> 4);
            return chunk == null ? Blocks.BARRIER.defaultBlockState() : chunk.getBlockState(pos);
        }

        boolean obstructed(ServerPlayer player, AABB body) {
            // Use the future feet height for shapes such as scaffolding without moving the player.
            var context = new EntityCollisionContext(player.isDescending(), body.minY, player.getMainHandItem(),
                player::canStandOnFluid, player) {};
            var bounds = Shapes.create(body);
            var min = BlockPos.containing(body.minX - 1, body.minY - 1, body.minZ - 1);
            var max = BlockPos.containing(body.maxX + 1, body.maxY + 1, body.maxZ + 1);
            for (var pos : BlockPos.betweenClosed(min, max)) {
                var shape = getBlockState(pos).getCollisionShape(this, pos, context);
                if (!shape.isEmpty() && Shapes.joinIsNotEmpty(bounds, shape.move(pos.getX(), pos.getY(), pos.getZ()),
                        BooleanOp.AND)) return true;
            }
            return false;
        }
    }

    private static Optional<String> landingRefusal(ServerLevel level, @Nullable ServerPlayer player, Record record,
            boolean undo) {
        if (player == null || record.home == null) return Optional.empty();
        var departing = undo ? box(record.targetMin(), record.targetMax()) : box(record.min, record.max);
        if (!travelsWithBase(player, level, departing)) return Optional.empty();
        var shift = undo ? BlockPos.ZERO.subtract(record.shift) : record.shift;
        var blocks = new SwappedBlocks(level, record, undo ? record.min : record.targetMin(),
            undo ? record.targetMin() : record.min);
        var body = player.getBoundingBox();
        if (!blocks.obstructed(player, body.move(shift))) return Optional.empty();
        // A neighboring shape can reach into the centered arrival even when both entrance cells are clear.
        var entrance = undo ? record.home : record.home.offset(record.shift);
        var centered = body.move(Vec3.atBottomCenterOf(entrance).subtract(player.position()));
        if (!HubContent.safeHome(blocks, entrance) || blocks.obstructed(player, centered))
            return Optional.of("your landing and home entrance are both blocked. Stand somewhere clear and try again");
        return Optional.empty();
    }

    /** Decide where the requester belongs just before the swap. Run only after it succeeds. */
    static Runnable arrivalAfterSwap(ServerPlayer player, ServerLevel level, AABB departing, Runnable visitHome) {
        if (!travelsWithBase(player, level, departing)) return visitHome;
        return () -> {
            // Undo can fill a new hole, and the player's body can extend beyond the copied edge.
            // Keep the offset unless the finished terrain requires the usual checked home trip.
            if (!level.noBlockCollision(player, player.getBoundingBox())) visitHome.run();
        };
    }

    private static boolean travelsWithBase(ServerPlayer player, ServerLevel level, AABB site) {
        return player.serverLevel() == level && site.contains(player.position());
    }

    static void carryPlayer(ServerPlayer player, ServerLevel level, AABB site, BlockPos shift) {
        if (travelsWithBase(player, level, site))
            player.teleportTo(level, player.getX() + shift.getX(), player.getY() + shift.getY(),
                player.getZ() + shift.getZ(), player.getYRot(), player.getXRot());
        var respawn = player.getRespawnPosition();
        if (respawn != null && player.getRespawnDimension() == level.dimension() && site.contains(respawn.getCenter()))
            player.setRespawnPosition(level.dimension(), respawn.offset(shift), player.getRespawnAngle(),
                player.isRespawnForced(), false);
    }

    private static void write(MinecraftServer server, Record record) throws IOException {
        var path = file(server, record.owner);
        Files.createDirectories(path.getParent());
        var temporary = path.resolveSibling(record.owner + ".tmp");
        NbtIo.writeCompressed(record.save(), temporary);
        Files.move(temporary, path, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    @Nullable
    private static Record read(MinecraftServer server, UUID owner, HolderGetter<Block> blocks) throws IOException {
        var path = file(server, owner);
        if (!Files.exists(path)) return null;
        return Record.load(NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap()), blocks);
    }

    private static void delete(MinecraftServer server, UUID owner) {
        try {
            Files.deleteIfExists(file(server, owner));
        } catch (IOException failure) {
            LogUtils.getLogger().warn("Could not delete a reverted home move record", failure);
        }
    }

    static boolean reverting(MinecraftServer server, UUID owner) {
        return REVERTS.getOrDefault(server, List.of()).stream().anyMatch(job -> job.owner.equals(owner));
    }

    /** An undo waiting for its player to confirm it. A later move saves a new file, so its time tells the two apart. */
    private record AskedUndo(UUID owner, FileTime saved, int deadline) {}
    private static final Map<UUID, AskedUndo> ASKED = new HashMap<>();

    /** Asks first; once {@code confirmed}, loads both sites of the team's last move, then reverts it. */
    static int startRevert(ServerPlayer player, boolean confirmed) {
        var asked = ASKED.remove(player.getUUID());
        var owner = HubContent.owner(player);
        var level = player.server.getLevel(WildsContent.WILDS);
        if (level == null || !hasRecord(player.server, owner)) {
            Copperline.say(player, "Your team has no base move to revert.");
            return 0;
        }
        if (NearbyWildsHomes.status(player).isPresent()) {
            Copperline.say(player, "Wait for the current Wilds search to finish before reverting.");
            return 0;
        }
        var active = REVERTS.computeIfAbsent(player.server, ignored -> new ArrayList<>());
        if (active.stream().anyMatch(revert -> revert.owner.equals(owner))) {
            Copperline.say(player, "Your base is already moving back.");
            return 0;
        }
        Record record;
        FileTime saved;
        try {
            saved = Files.getLastModifiedTime(file(player.server, owner));
            record = read(player.server, owner, level.holderLookup(Registries.BLOCK));
        } catch (IOException | RuntimeException failure) {
            LogUtils.getLogger().error("Could not read a home move record", failure);
            Copperline.say(player, "The saved move could not be read.");
            return 0;
        }
        if (record == null || !record.owner.equals(owner) || !record.dimension.equals(level.dimension())) return 0;
        if (!confirmed) {
            ASKED.put(player.getUUID(), new AskedUndo(owner, saved, player.server.getTickCount() + HomeClone.CONFIRM_TICKS));
            Copperline.say(player, "Undo your last base move? Your base goes back to " + record.min.toShortString() + " to "
                + record.max.toShortString() + ", and both sites return to how they were before the move. Anything built,"
                + " stored or used at either site since then is lost, and this can't be undone.");
            HomeClone.offer(player, "[Undo move]", "/coppermine rtp home revert confirm");
            return 1;
        }
        if (asked == null || player.server.getTickCount() > asked.deadline || !asked.owner.equals(owner) || !asked.saved.equals(saved)) {
            Copperline.say(player, "There is no undo to confirm, or it waited longer than a minute. Run /coppermine rtp home revert first.");
            return 0;
        }
        var wanted = new ArrayList<>(chunks(record.min, record.max));
        wanted.addAll(chunks(record.targetMin(), record.targetMax()));
        active.add(new Revert(level, owner, player.getUUID(), wanted,
            box(record.targetMin(), record.targetMax()), level.getGameTime() + REVERT_TICKS));
        Copperline.say(player, "Moving your base back: loading both sites. Both are restored exactly as they were"
            + " before the move, so anything built at either site since then is replaced.");
        return 1;
    }

    private static final class Revert {
        final ServerLevel level;
        final UUID owner, playerId;
        final List<ChunkPos> wanted;
        final AABB departing;
        final long deadline;
        int requested;

        Revert(ServerLevel level, UUID owner, UUID playerId, List<ChunkPos> wanted, AABB departing, long deadline) {
            this.level = level;
            this.owner = owner;
            this.playerId = playerId;
            this.wanted = wanted;
            this.departing = departing;
            this.deadline = deadline;
        }

        void tell(String text) {
            var player = level.getServer().getPlayerList().getPlayer(playerId);
            if (player != null) Copperline.say(player, text);
        }

        boolean step() {
            var player = level.getServer().getPlayerList().getPlayer(playerId);
            if (player == null || !player.hasPermissions(2) || !FTBTeamsAPI.api().isManagerLoaded()
                    || FTBTeamsAPI.api().getManager().getTeamForPlayer(player).filter(team -> owner.equals(team.getId())).isEmpty()) {
                tell("The revert stopped because your team or permissions changed.");
                return true;
            }
            if (level.getGameTime() > deadline) {
                tell("Both sites did not load in time; your base was not moved back. Try again.");
                return true;
            }
            for (int end = Math.min(wanted.size(), requested + TICKETS_PER_TICK); requested < end; requested++) {
                var pos = wanted.get(requested);
                level.getChunkSource().addRegionTicket(TICKET, pos, 2, pos);
            }
            if (requested < wanted.size() || !wanted.stream().allMatch(pos -> NearbyWildsHomes.ready(level, pos))) return false;
            // Check at commit, since the requester can walk while the two sites load.
            var arrival = arrivalAfterSwap(player, level, departing,
                () -> HubContent.goHome(player, HubContent.Home.WILDS, false));
            var failure = revert(level, owner, player);
            tell(failure.map(reason -> "Your base was not moved back: " + reason + ".")
                .orElse("Your base is back where it was. The other site is as it was before the move."));
            if (failure.isEmpty()) arrival.run();
            return true;
        }

        void release() {
            for (int i = 0; i < requested; i++) level.getChunkSource().removeRegionTicket(TICKET, wanted.get(i), 2, wanted.get(i));
        }
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        var active = REVERTS.get(event.getServer());
        if (active == null) return;
        for (var revert : List.copyOf(active)) {
            boolean done;
            try {
                done = revert.step();
            } catch (RuntimeException failure) {
                LogUtils.getLogger().error("A home move revert failed", failure);
                revert.tell("Moving your base back failed; the saved move was kept. Tell an operator.");
                done = true;
            }
            if (done) {
                revert.release();
                active.remove(revert);
            }
        }
        if (active.isEmpty()) REVERTS.remove(event.getServer());
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        ASKED.clear();
        var active = REVERTS.remove(event.getServer());
        if (active != null) active.forEach(Revert::release);
    }
}
