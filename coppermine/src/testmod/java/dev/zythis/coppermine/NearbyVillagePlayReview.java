package dev.zythis.coppermine;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.logging.LogUtils;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Explicit disposable-client review commands, excluded from the ordinary demo jar. Home travel calls the
 * normal game path; visit teleports only for inspection. Mark supplies one gold block and a barrel holding
 * seventeen quartz. Neither assisted travel nor supplied markers establish earned Survival progression.
 */
@EventBusSubscriber(modid = "coppermine")
public final class NearbyVillagePlayReview {
    private static final String WORLD_NAME = "Copperline Nearby Village Review";
    private static final String RECORDS = "NearbyVillagePlayReview";

    private NearbyVillagePlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        var command = Commands.literal("nearby_review").requires(source -> source.hasPermission(2));
        command.then(Commands.literal("status").executes(c -> status(reviewPlayer(c.getSource().getPlayerOrException()))));
        command.then(Commands.literal("visit").executes(c -> visit(reviewPlayer(c.getSource().getPlayerOrException()))));
        command.then(Commands.literal("snapshot").executes(c -> snapshot(reviewPlayer(c.getSource().getPlayerOrException()), false)));
        command.then(Commands.literal("mark").executes(c -> snapshot(reviewPlayer(c.getSource().getPlayerOrException()), true)));
        command.then(Commands.literal("verify").executes(c -> verify(reviewPlayer(c.getSource().getPlayerOrException()))));
        var home = Commands.literal("home");
        for (var destination : HubContent.Home.values())
            home.then(Commands.literal(destination.name().toLowerCase(java.util.Locale.ROOT))
                .executes(c -> home(reviewPlayer(c.getSource().getPlayerOrException()), destination)));
        event.getDispatcher().register(command.then(home));
    }

    private static ServerPlayer reviewPlayer(ServerPlayer player) throws CommandSyntaxException {
        require(player.server.isSingleplayer() && !player.server.isDedicatedServer()
            && player.server.isSingleplayerOwner(player.getGameProfile())
            && WORLD_NAME.equals(player.server.getWorldData().getLevelName()),
            "This helper is only for the owning player of the integrated world named exactly '" + WORLD_NAME + "'.");
        return player;
    }

    private static UUID owner(ServerPlayer player) throws CommandSyntaxException {
        if (!ModList.get().isLoaded("ftbteams")) return player.getUUID();
        try {
            var team = FTBTeamsAPI.api().getManager().getTeamForPlayer(player);
            require(team.isPresent(), "Wait for the real FTB team to finish loading.");
            return team.orElseThrow().getId();
        } catch (RuntimeException | LinkageError notReady) {
            throw new SimpleCommandExceptionType(Component.literal("The real FTB team is not ready.")).create();
        }
    }

    private static NearbyVillages.Entry entry(ServerPlayer player) throws CommandSyntaxException {
        var id = owner(player);
        var home = HubContent.Home.of(player.level().dimension());
        if (home != null) {
            var arrival = NearbyVillages.homeArrival(HubContent.Registry.of(player.server), home,
                player.getUUID(), java.util.Optional.of(id));
            require(arrival != null, "No accessible home in this dimension.");
            id = arrival.owner();
        }
        var entry = NearbyVillages.registry(player.serverLevel()).get(id);
        require(entry != null, "No first-entry record yet; wait in a supported start or enter a founded home.");
        return entry;
    }

    private static NearbyVillages.Entry readyEntry(ServerPlayer player) throws CommandSyntaxException {
        var entry = entry(player);
        require(entry.status == NearbyVillages.Status.READY && entry.village != null,
            "The guarantee is " + entry.status + ": " + entry.reason);
        return entry;
    }

    private static int home(ServerPlayer player, HubContent.Home destination) throws CommandSyntaxException {
        require(HubContent.isHub(player.server.overworld()), "Use a Coppermine Hub review save for home travel.");
        var before = owner(player);
        require(HubContent.goHome(player, destination), "Normal home travel refused; no alternate teleport was attempted.");
        var registered = HubContent.homeOf(player, destination);
        boolean arrived = player.level().dimension() == destination.dimension && registered != null
            && player.blockPosition().equals(registered.pos());
        say(player, "HOME normal HubContent.goHome -> " + destination + " requestAccepted=true arrived=" + arrived
            + " owner=" + before + " dimension=" + player.level().dimension().location()
            + " position=" + player.blockPosition().toShortString()
            + NearbyWildsHomes.status(player).map(detail -> " pending=" + detail).orElse("")
            + "; command-assisted request, not a clicked gate or earned journey. An accepted Wilds request may still be preparing its home.");
        return 1;
    }

    private static int visit(ServerPlayer player) throws CommandSyntaxException {
        var entry = readyEntry(player);
        var level = player.serverLevel();
        var at = BlockPos.findClosestMatch(entry.village.above(), 12, 3, p -> safeStanding(level, p)).orElse(null);
        require(at != null, "No already-loaded safe standing surface near the village; approach it normally first.");
        player.teleportTo(level, at.getX() + .5, at.getY(), at.getZ() + .5, player.getYRot(), player.getXRot());
        player.fallDistance = 0;
        say(player, "VISIT command-assisted inspection at " + at.toShortString()
            + "; no chunks forced and no arrival/discovery facts set by this helper. Native travel listeners may observe the teleport.");
        return 1;
    }

    private static boolean safeStanding(ServerLevel level, BlockPos at) {
        var chunk = level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4);
        if (chunk == null || !level.areEntitiesLoaded(chunk.getPos().toLong())) return false;
        var floor = chunk.getBlockState(at.below());
        if (floor.is(Blocks.MAGMA_BLOCK) || floor.is(Blocks.CACTUS) || floor.is(Blocks.CAMPFIRE)
                || floor.is(Blocks.SOUL_CAMPFIRE) || !floor.getFluidState().isEmpty()) return false;
        var shape = floor.getCollisionShape(level, at.below());
        if (shape.toAabbs().stream().noneMatch(b -> b.maxY >= .5 && b.maxY <= 1
                && b.minX <= .5 && b.maxX >= .5 && b.minZ <= .5 && b.maxZ >= .5)) return false;
        for (var p : new BlockPos[]{at, at.above()}) {
            var state = chunk.getBlockState(p);
            if (!state.getFluidState().isEmpty() || !state.getCollisionShape(level, p).isEmpty()) return false;
        }
        return true;
    }

    private record Observation(StructureStart start, int loaded, int entitiesReady, int references, int total,
            List<UUID> adults, List<UUID> residents, int children, int bells, int beds, int fitters) {
        boolean complete() { return start != null && total > 0 && loaded == total && entitiesReady == total && references == total; }
    }

    private static Observation observe(ServerLevel level, BlockPos center) throws CommandSyntaxException {
        var start = reviewStart(level, center);
        if (start == null) return new Observation(null, 0, 0, 0, 0, List.of(), List.of(), 0, 0, 0, 0);
        var bounds = start.getBoundingBox();
        var chunks = bounds.intersectingChunks().toList();
        require(chunks.size() <= 289, "Unexpected native envelope; this observer will not scan it.");
        int loaded = 0, entitiesReady = 0, references = 0, bells = 0, beds = 0, fitters = 0;
        for (var pos : chunks) {
            var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
            if (chunk == null) continue;
            loaded++;
            if (level.areEntitiesLoaded(pos.toLong())) entitiesReady++;
            if (chunk.getReferencesForStructure(start.getStructure()).contains(start.getChunkPos().toLong())) references++;
            try (var records = level.getPoiManager().getInChunk(type -> type.is(PoiTypes.MEETING)
                    || type.is(PoiTypes.HOME) || type.is(LineFitter.SITE.getKey()), pos, PoiManager.Occupancy.ANY)) {
                var iterator = records.iterator();
                while (iterator.hasNext()) {
                    var record = iterator.next();
                    if (!bounds.isInside(record.getPos())) continue;
                    var actual = PoiTypes.forState(chunk.getBlockState(record.getPos()));
                    if (actual.filter(type -> type.equals(record.getPoiType())).isEmpty()) continue;
                    if (record.getPoiType().is(PoiTypes.MEETING)) bells++;
                    if (record.getPoiType().is(PoiTypes.HOME)) beds++;
                    if (record.getPoiType().is(LineFitter.SITE.getKey())) fitters++;
                }
            }
        }
        var residents = level.getEntitiesOfClass(Villager.class, AABB.of(bounds), v -> v.isAlive() && !v.isRemoved());
        var adults = residents.stream().filter(v -> !v.isBaby()).map(Entity::getUUID)
            .sorted(java.util.Comparator.comparing(UUID::toString)).toList();
        var identities = residents.stream().map(Entity::getUUID).sorted(java.util.Comparator.comparing(UUID::toString)).toList();
        return new Observation(start, loaded, entitiesReady, references, chunks.size(), adults, identities,
            (int)residents.stream().filter(Villager::isBaby).count(), bells, beds, fitters);
    }

    /** The Wilds address is a real bell, which can lie in a different chunk from its native start. */
    private static StructureStart reviewStart(ServerLevel level, BlockPos center) {
        var survey = NearbyVillageLookup.startAt(level, center);
        if (survey != null) return survey;
        var chunk = level.getChunkSource().getChunkNow(center.getX() >> 4, center.getZ() >> 4);
        if (chunk == null || !chunk.getBlockState(center).is(Blocks.BELL)) return null;
        var references = new java.util.TreeSet<Long>();
        for (var refs : chunk.getAllReferences().values()) for (long reference : refs) references.add(reference);
        for (long reference : references) {
            var start = NearbyVanillaVillages.startAt(level, new ChunkPos(reference));
            if (start != null && start.getBoundingBox().isInside(center)) return start;
        }
        return null;
    }

    private static int status(ServerPlayer player) throws CommandSyntaxException {
        var pending = NearbyWildsHomes.status(player);
        if (pending.isPresent()) {
            say(player, "HOME_PENDING owner=" + owner(player) + " dimension=" + player.level().dimension().location()
                + " position=" + player.blockPosition().toShortString() + " detail=" + pending.get());
            return 1;
        }
        var entry = entry(player);
        var level = player.serverLevel();
        String detail = "";
        if (entry.village != null) {
            var view = observe(level, entry.village);
            double distance = Math.hypot((long)entry.village.getX() - entry.anchor.getX(), (long)entry.village.getZ() - entry.anchor.getZ());
            detail = " village=" + entry.village.toShortString() + " horizontal=" + String.format(java.util.Locale.ROOT, "%.3f", distance)
                + " nativeStart=" + (view.start != null) + " pieces=" + (view.start == null ? 0 : view.start.getPieces().size())
                + " villageKind=" + (view.start == null ? "unloaded" : view.start.getStructure() instanceof SurveyStructure ? "survey" : "vanilla")
                + " loaded=" + view.loaded + "/" + view.total + " entitiesReady=" + view.entitiesReady + "/" + view.total
                + " references=" + view.references + "/" + view.total + " adults=" + view.adults.size() + " children=" + view.children
                + " bellPOIs=" + view.bells + " bedPOIs=" + view.beds + " visePOIs=" + view.fitters
                + " surveyArrival=" + ExplorationSites.arrival(level, entry.village.above()).isPresent()
                + " compass=" + ExplorationSites.nearest(level, player.blockPosition(), ExplorationSites.Type.VILLAGE)
                    .map(BlockPos::toShortString).orElse("none");
        }
        say(player, "STATUS dimension=" + level.dimension().location() + " owner=" + entry.owner
            + " anchor=" + entry.anchor.toShortString() + " status=" + entry.status + " generated=" + entry.generated
            + " ownerRecords=" + NearbyVillages.registry(level).entries.size() + detail + " reason=" + entry.reason);
        return 1;
    }

    private static String key(ServerPlayer player, NearbyVillages.Entry entry) {
        return player.level().dimension().location() + "/" + entry.owner;
    }

    private static int snapshot(ServerPlayer player, boolean mark) throws CommandSyntaxException {
        var entry = readyEntry(player);
        var records = Copperline.child(Copperline.data(player), RECORDS);
        String key = key(player, entry);
        require(!records.contains(key), "A baseline already exists for this owner and dimension; use verify. It was not replaced.");
        var view = observe(player.serverLevel(), entry.village);
        requireUsable(view);
        BlockPos marker = mark ? mark(player.serverLevel(), entry.village, view.start) : null;
        var baseline = capture(player, entry, view, null, null, marker);
        records.put(key, baseline);
        say(player, "SNAPSHOT owner=" + entry.owner + " dimension=" + player.level().dimension().location()
            + " anchor=" + entry.anchor.toShortString() + " village=" + entry.village.toShortString()
            + " signature=" + signature(baseline) + " residentUUIDs=" + view.residents + " fixedSamples=" + baseline.getList("Samples", 10).size()
            + (marker == null ? "; observation only." : "; supplied GOLD_BLOCK floor=" + marker.toShortString()
                + " and BARREL at " + marker.above().toShortString() + " holding exactly 17 QUARTZ. Explicit QA intervention."));
        return 1;
    }

    private static int verify(ServerPlayer player) throws CommandSyntaxException {
        var entry = readyEntry(player);
        var records = Copperline.data(player).getCompound(RECORDS);
        String key = key(player, entry);
        require(records.contains(key), "No stored baseline for this owner and dimension; use snapshot or mark first.");
        var baseline = records.getCompound(key);
        var view = observe(player.serverLevel(), entry.village);
        requireUsable(view);
        BlockPos marker = baseline.contains("Marker") ? BlockPos.of(baseline.getLong("Marker")) : null;
        if (marker != null) verifyMarker(player.serverLevel(), marker);
        boolean legacyAdults = baseline.contains("Adults", 9) && !baseline.contains("Residents");
        var identities = baseline.getList(legacyAdults ? "Adults" : "Residents", 8);
        var current = capture(player, entry, view, baseline.getList("Samples", 10), identities, marker);
        if (legacyAdults) {
            // Compare against the private fixture schema that created this baseline, without migrating it.
            current.put("Adults", current.get("Residents").copy());
            current.remove("Residents");
        }
        require(baseline.equals(current), "Preservation mismatch: baseline=" + signature(baseline)
            + " observed=" + signature(current) + ". No baseline or world data was rewritten.");
        say(player, "VERIFY PASS owner=" + entry.owner + " dimension=" + player.level().dimension().location()
            + " anchor=" + entry.anchor.toShortString() + " village=" + entry.village.toShortString()
            + " signature=" + signature(current) + (legacyAdults ? " originalAdultUUIDs=" : " originalResidentUUIDs=") + identities
            + " localAdults=" + view.adults.size() + " references=" + view.references + "/" + view.total
            + "; address, fixed blocks, " + (legacyAdults ? "original adult identities (legacy adult-only baseline; children not covered)" : "original resident identities")
            + " and native POIs preserved"
            + (marker == null ? "." : "; gold marker and 17 QUARTZ preserved."));
        return 1;
    }

    private static void requireUsable(Observation view) throws CommandSyntaxException {
        require(view.complete() && !view.adults.isEmpty() && view.bells > 0 && view.beds > 0,
            "Wait or approach normally: the whole native village, entity data, references, adult residents and actual bell/bed POIs must be loaded.");
    }

    private static CompoundTag capture(ServerPlayer player, NearbyVillages.Entry entry, Observation view,
            ListTag previousSamples, ListTag originalResidents, BlockPos marker) throws CommandSyntaxException {
        var tag = new CompoundTag();
        tag.putUUID("Owner", entry.owner); tag.putString("Dimension", player.level().dimension().location().toString());
        tag.putLong("Anchor", entry.anchor.asLong()); tag.putLong("Village", entry.village.asLong());
        tag.putBoolean("Generated", entry.generated); tag.putInt("Pieces", view.start.getPieces().size());
        tag.putInt("References", view.references); tag.putInt("Bells", view.bells); tag.putInt("Beds", view.beds); tag.putInt("Vises", view.fitters);
        var residents = new ListTag();
        if (originalResidents == null) view.residents.forEach(id -> residents.add(StringTag.valueOf(id.toString())));
        else {
            var expected = new java.util.HashSet<UUID>();
            for (int index = 0; index < originalResidents.size(); index++) {
                UUID id = UUID.fromString(originalResidents.getString(index));
                var entity = player.serverLevel().getEntity(id);
                require(entity instanceof Villager && entity.isAlive() && !entity.isRemoved(),
                    "Original resident " + id + " is not currently available alive. Approach its location before verifying; no chunks were forced.");
                expected.add(id); residents.add(StringTag.valueOf(id.toString()));
            }
            // Residents may walk beyond the envelope. Existing children may mature without changing identity;
            // new children are normal play. An additional adult during this short fixture needs inspection.
            require(expected.containsAll(view.adults), "An additional adult is present; inspect for replay or a separate arrival before claiming preservation.");
        }
        tag.put("Residents", residents);
        var samples = new ListTag(); var level = player.serverLevel();
        if (previousSamples != null) {
            for (var raw : previousSamples) samples.add(sample(level, BlockPos.of(((CompoundTag)raw).getLong("Pos"))));
        } else {
            for (var pos : BlockPos.betweenClosed(entry.village.offset(-24, 0, -24), entry.village.offset(24, 8, 24))) {
                if (!view.start.getBoundingBox().isInside(pos)) continue;
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                if (chunk != null && inert(chunk.getBlockState(pos))) samples.add(sample(level, pos));
                if (samples.size() == 32) break;
            }
        }
        require(!samples.isEmpty(), "No fixed structural block samples were available.");
        tag.put("Samples", samples);
        if (marker != null) tag.putLong("Marker", marker.asLong());
        return tag;
    }

    private static CompoundTag sample(ServerLevel level, BlockPos pos) throws CommandSyntaxException {
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        require(chunk != null, "A recorded sample chunk is not loaded; no chunk was requested.");
        var tag = new CompoundTag(); tag.putLong("Pos", pos.asLong()); tag.putString("State", chunk.getBlockState(pos).toString()); return tag;
    }

    private static boolean inert(BlockState state) {
        return state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS) || state.is(Blocks.STONE)
            || state.is(Blocks.COBBLESTONE) || state.is(Blocks.MOSSY_COBBLESTONE) || state.is(Blocks.STONE_BRICKS)
            || state.is(Blocks.DEEPSLATE_BRICKS) || state.is(Blocks.POLISHED_ANDESITE)
            || state.is(Blocks.SANDSTONE) || state.is(Blocks.SMOOTH_SANDSTONE) || state.is(Blocks.CUT_SANDSTONE)
            || state.is(Blocks.CHISELED_SANDSTONE);
    }

    private static BlockPos mark(ServerLevel level, BlockPos center, StructureStart start) throws CommandSyntaxException {
        boolean vanilla = !(start.getStructure() instanceof SurveyStructure);
        for (var feet : BlockPos.betweenClosed(center.offset(-12, vanilla ? -3 : 1, -12), center.offset(12, vanilla ? 4 : 1, 12))) {
            var floor = feet.below();
            if (!start.getBoundingBox().isInside(floor) || !start.getBoundingBox().isInside(feet.above())) continue;
            var chunk = level.getChunkSource().getChunkNow(feet.getX() >> 4, feet.getZ() >> 4);
            if (chunk == null || !chunk.getBlockState(feet).isAir() || !chunk.getBlockState(feet.above()).isAir()) continue;
            var ground = chunk.getBlockState(floor);
            if (!(ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.DIRT) || ground.is(Blocks.STONE))) continue;
            if (!level.getEntities((Entity)null, new AABB(feet).expandTowards(0, 1, 0), e -> !e.isRemoved()).isEmpty()) continue;
            level.setBlockAndUpdate(floor, Blocks.GOLD_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(feet, Blocks.BARREL.defaultBlockState());
            if (!(level.getBlockEntity(feet) instanceof BarrelBlockEntity)) {
                level.setBlockAndUpdate(feet, Blocks.AIR.defaultBlockState()); level.setBlockAndUpdate(floor, ground);
                require(false, "The QA barrel could not be installed; the two original blocks were restored.");
            }
            var barrel = (BarrelBlockEntity)level.getBlockEntity(feet);
            barrel.setItem(0, new ItemStack(Items.QUARTZ, 17)); barrel.setChanged();
            return floor.immutable();
        }
        require(false, "No clear natural-floor marker spot was found within 12 blocks of the village center.");
        return null;
    }

    private static void verifyMarker(ServerLevel level, BlockPos marker) throws CommandSyntaxException {
        var chunk = level.getChunkSource().getChunkNow(marker.getX() >> 4, marker.getZ() >> 4);
        require(chunk != null && chunk.getBlockState(marker).is(Blocks.GOLD_BLOCK), "The QA gold marker is missing or unloaded.");
        require(level.getBlockEntity(marker.above()) instanceof BarrelBlockEntity, "The QA marker barrel is missing.");
        var barrel = (BarrelBlockEntity)level.getBlockEntity(marker.above());
        require(barrel.getItem(0).is(Items.QUARTZ) && barrel.getItem(0).getCount() == 17, "The QA quartz payload changed.");
        for (int slot = 1; slot < barrel.getContainerSize(); slot++) require(barrel.getItem(slot).isEmpty(), "Unexpected contents in the QA barrel.");
    }

    private static String signature(CompoundTag tag) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(tag.toString().getBytes(StandardCharsets.UTF_8))); }
        catch (NoSuchAlgorithmException unavailable) { throw new IllegalStateException(unavailable); }
    }

    private static void say(ServerPlayer player, String text) {
        LogUtils.getLogger().info("NEARBY_REVIEW {}", text);
        player.sendSystemMessage(Component.literal("NEARBY_REVIEW " + text));
    }

    private static void require(boolean valid, String message) throws CommandSyntaxException {
        if (!valid) throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
