package dev.zythis.coppermine;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Saved entry semantics and one real native village; actual home-dimension arrivals need the exported-server trial. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class NearbyVillageGameTests {
    private static final AtomicInteger RUNS=new AtomicInteger();

    @GameTest(template="test_room",batch="home_lookup")
    public static void aPersonalVisitCannotTakeThePartysFirstVillage(GameTestHelper h){
        var player=UUID.randomUUID();
        var other=UUID.randomUUID();
        var party=UUID.randomUUID();
        var team=Optional.of(party);
        var homes=new HubContent.Registry();
        for(var kind:List.of(HubContent.Home.OCEAN,HubContent.Home.WILDS)){
            var villages=new NearbyVillages.Registry();
            var own=homes.claim(player,kind);
            homes.setArrival(player,kind,own.origin().east(7));
            var personal=villages.request(player,own.origin());
            villages.complete(player,own.origin().below(),false);
            h.assertTrue(NearbyVillages.homeArrival(homes,kind,player,Optional.empty())==null
                    &&NearbyVillages.homeArrival(homes,kind,other,team)==null,
                "unavailable team or homeless teammate received an anchor");
            var visit=NearbyVillages.homeArrival(homes,kind,player,team);
            h.assertTrue(visit.personalFallback()&&visit.owner().equals(player)&&visit.anchor().equals(own.origin())
                    &&villages.request(visit.owner(),visit.anchor())==personal&&villages.get(party)==null,
                "personal fallback created a party village or followed a moved landing");
            var restored=NearbyVillages.Registry.load(villages.save(new CompoundTag(),h.getLevel().registryAccess()),
                h.getLevel().registryAccess());
            var shared=homes.claim(party,kind);
            var first=NearbyVillages.homeArrival(homes,kind,other,team);
            var next=NearbyVillages.homeArrival(homes,kind,player,team);
            h.assertTrue(first.equals(next)&&!first.personalFallback()&&first.owner().equals(party)
                    &&first.anchor().equals(shared.origin())&&!first.anchor().equals(own.origin()),
                "two teammates disagreed about the later registered home");
            var record=restored.request(first.owner(),first.anchor());
            h.assertTrue(record.anchor.equals(shared.origin())&&restored.get(player).anchor.equals(own.origin())
                    &&restored.get(player).status==NearbyVillages.Status.READY,
                "party founding reused or replaced the personal receipt");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=30)
    public static void firstAnchorAndReadyVillageSurviveRequestsRetriesAndSaving(GameTestHelper h) {
        var registry=new NearbyVillages.Registry();
        var owner=UUID.randomUUID();var other=UUID.randomUUID();var blocked=UUID.randomUUID();
        var mutable=new BlockPos.MutableBlockPos(-320,64,224);
        var anchor=mutable.immutable();var village=anchor.east(192).above(120);
        var entry=registry.request(owner,mutable);
        mutable.set(4000,90,4000);
        h.assertTrue(entry.owner.equals(owner)&&entry.anchor.equals(anchor),"a mutable caller moved the first-entry anchor");
        h.assertTrue(registry.request(owner,anchor.south(1000))==entry&&registry.nearest(anchor).isEmpty(),
            "a repeat request moved the anchor or advertised an unbuilt village");
        registry.complete(owner,village,true);
        h.assertTrue(entry.status==NearbyVillages.Status.READY&&village.equals(entry.village)&&entry.generated,
            "a completed village lost its persisted result");
        registry.retry(owner);
        h.assertTrue(entry.status==NearbyVillages.Status.READY&&entry.village.equals(village)&&entry.anchor.equals(anchor),
            "retrying a ready entry requested a second village");

        var pending=registry.request(other,anchor.south(32));
        pending.candidate=3;pending.probed=true;pending.placement=anchor.east(128);
        registry.request(blocked,anchor.north(32));registry.block(blocked,"Occupied workshop; preserve it");
        h.assertTrue(registry.get(blocked).status==NearbyVillages.Status.BLOCKED
                &&registry.nearest(anchor).orElseThrow().equals(village),
            "blocked or pending entries became compass bearings");
        var restored=NearbyVillages.Registry.load(registry.save(new CompoundTag(),h.getLevel().registryAccess()),h.getLevel().registryAccess());
        var loaded=restored.get(owner);
        h.assertTrue(loaded!=null&&loaded.owner.equals(owner)&&loaded.anchor.equals(anchor)&&village.equals(loaded.village)
                &&loaded.status==NearbyVillages.Status.READY&&loaded.generated,
            "save/load lost the first entry, result or provenance");
        h.assertTrue(restored.get(other).status==NearbyVillages.Status.PENDING
                &&restored.get(other).candidate==3&&restored.get(other).probed
                &&anchor.east(128).equals(restored.get(other).placement)
                &&restored.get(blocked).status==NearbyVillages.Status.BLOCKED
                &&restored.get(blocked).reason.equals("Occupied workshop; preserve it"),
            "save/load forgot an interrupted placement intent or the placement obstruction");
        restored.block(other,"Interrupted placement; inspect the original attempt");
        restored.retry(other);
        h.assertTrue(restored.get(other).status==NearbyVillages.Status.PENDING&&restored.get(other).candidate==3
                &&anchor.east(128).equals(restored.get(other).placement)&&!restored.get(other).probed,
            "retry changed the candidate or address of an interrupted placement instead of inspecting it");
        restored.retry(blocked);
        h.assertTrue(restored.get(blocked).status==NearbyVillages.Status.PENDING
                &&restored.get(blocked).anchor.equals(anchor.north(32)),"retry moved a blocked first-entry anchor");
        h.assertTrue(restored.request(owner,anchor.offset(500,0,500)).village.equals(village),
            "a later teammate request or moved home replaced the ready result");

        // A second per-dimension ledger may use the same team UUID without sharing its entry.
        var anotherDimension=new NearbyVillages.Registry();
        var elsewhere=anchor.offset(2048,0,-2048);
        anotherDimension.request(owner,elsewhere);
        h.assertTrue(anotherDimension.get(owner).anchor.equals(elsewhere)&&anotherDimension.get(owner).village==null
                &&restored.get(owner).anchor.equals(anchor),"independent dimension ledgers shared an anchor");
        var invalid=UUID.randomUUID();restored.request(invalid,anchor);
        try { restored.complete(invalid,anchor.east(193),false); }
        catch(IllegalArgumentException expected) { /* Rejection may be explicit; it must never become READY. */ }
        h.assertTrue(restored.get(invalid).status!=NearbyVillages.Status.READY&&restored.get(invalid).village==null,
            "a village outside the promised radius was accepted");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=30)
    public static void invalidSavedPlacementIsBlockedWithoutAProbeTargetOrVillageBearing(GameTestHelper h) {
        var lookup=h.getLevel().registryAccess();
        var anchor=new BlockPos(0,64,0);
        for(var status:List.of(NearbyVillages.Status.PENDING,NearbyVillages.Status.READY))for(int corruption=0;corruption<3;corruption++) {
            var owner=UUID.randomUUID();var source=new NearbyVillages.Registry();
            var entry=source.request(owner,anchor);
            entry.placement=anchor.east(96);
            if(status==NearbyVillages.Status.READY)source.complete(owner,anchor.south(32),true);
            var tag=source.save(new CompoundTag(),lookup);
            var row=tag.getList("Entries",10).getCompound(0);
            switch(corruption) {
                case 0->row.putLong("Placement",anchor.east(193).asLong());
                case 1->row.putString("Placement","0");
                default->row.putInt("Placement",0);
            }
            // Around this anchor, coercing malformed numeric/string data to BlockPos.ZERO would pass
            // a horizontal radius check. The persisted coordinate must actually be a packed long.
            var restored=NearbyVillages.Registry.load(tag,lookup);var invalid=restored.get(owner);
            h.assertTrue(invalid!=null&&invalid.owner.equals(owner)&&invalid.anchor.equals(anchor),
                "invalid placement lost the owning team or immutable entry anchor");
            h.assertTrue(invalid.status==NearbyVillages.Status.BLOCKED&&invalid.placement==null&&invalid.village==null
                    &&!invalid.reason.isBlank()&&restored.nearest(anchor).isEmpty(),
                "invalid placement retained a runnable probe or village bearing: "+status+" / "+corruption);
            var saved=restored.save(new CompoundTag(),lookup).getList("Entries",10).getCompound(0);
            h.assertTrue(!saved.contains("Placement")&&!saved.contains("Village"),
                "saving the blocked record reintroduced its invalid placement or ready address");
        }
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=30)
    public static void distanceIsHorizontalAndOrdinarySurveyGenerationRetainsItsDistribution(GameTestHelper h) throws Exception {
        var anchor=new BlockPos(-17,64,-33);
        h.assertTrue(NearbyVillages.RADIUS==192&&NearbyVillageLookup.RADIUS==192,"entry radius changed from twelve chunks");
        for(var target:List.of(anchor,anchor.east(192).above(200),anchor.west(192).below(100),anchor.offset(115,0,153)))
            h.assertTrue(NearbyVillages.within(anchor,target)&&NearbyVillageLookup.within(anchor,target),
                "valid horizontal radius rejected at "+target);
        for(var target:List.of(anchor.east(193),anchor.offset(192,0,1),anchor.offset(136,0,136),
                new BlockPos(Integer.MAX_VALUE,64,Integer.MIN_VALUE)))
            h.assertTrue(!NearbyVillages.within(anchor,target)&&!NearbyVillageLookup.within(anchor,target),
                "square/chunk distance or integer overflow escaped the horizontal circle at "+target);
        var set=h.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE_SET).getOrThrow(ExplorationSites.SET);
        h.assertTrue(set.placement() instanceof RandomSpreadStructurePlacement,"ordinary survey placement no longer uses random spread");
        var spread=(RandomSpreadStructurePlacement)set.placement();
        var placement=resource("/data/coppermine/worldgen/structure_set/survey_sites.json").getAsJsonObject("placement");
        h.assertTrue(spread.spacing()==23&&spread.separation()==13&&placement.get("salt").getAsInt()==32041417,
            "the local guarantee changed ordinary structure spacing, separation or salt");
        var distribution=resource("/data/coppermine/worldgen/structure/survey_site.json");
        h.assertTrue(distribution.get("village_percent").getAsInt()==43
                &&distribution.get("dungeon_percent").getAsInt()==26
                &&distribution.get("large_percent").getAsInt()==13,
            "the local guarantee changed ordinary village, dungeon or size weights");
        h.succeed();
    }

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=1000)
    public static void nativeVillagePreservesObstructionsAndHasOneDiscoverableLivingResult(GameTestHelper h) {
        var scope=new Scope(h);
        var level=scope.level;var plan=scope.plan;var center=plan.site().center();
        var anchor=center.west(128).above();
        var residentIds=new HashSet<UUID>();
        var player=scope.actor();
        h.startSequence().thenWaitUntil(scope::ready).thenExecute(()->{
            h.assertTrue(NearbyVillages.within(anchor,center),"native fixture lies outside the entry promise");
            h.assertTrue(NearbyVillageLookup.existing(level,anchor).isEmpty(),"pristine fixture already has a village");
            h.assertTrue(NearbyVillagePlacement.obstruction(level,plan,chunk->true).isEmpty(),
                "pristine high-air fixture rejected: "+NearbyVillagePlacement.obstruction(level,plan,chunk->true));
            scope.modified=true;
            var marker=center.above();
            level.setBlockAndUpdate(marker,Blocks.BARREL.defaultBlockState());
            var barrel=(BarrelBlockEntity)level.getBlockEntity(marker);
            barrel.setItem(0,new ItemStack(Items.EMERALD,7));
            var original=barrel.saveWithFullMetadata(level.registryAccess());
            h.assertTrue(!NearbyVillagePlacement.obstruction(level,plan,chunk->true).isEmpty(),
                "placement admitted a player's block entity and inventory");
            h.assertTrue(original.equals(barrel.saveWithFullMetadata(level.registryAccess()))
                    &&NearbyVillageLookup.startAt(level,center)==null,
                "preflight mutated the protected marker or published a partial village");
            level.removeBlockEntity(marker);level.setBlock(marker,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
            var denied=plan.chunks().getFirst();
            h.assertTrue(!NearbyVillagePlacement.obstruction(level,plan,chunk->!chunk.equals(denied)).isEmpty()
                    &&level.getBlockState(marker).isAir(),"a denied chunk caused partial placement");
            h.assertTrue(NearbyVillagePlacement.obstruction(level,plan,chunk->true).isEmpty(),"removed fixture obstruction remained");
            NearbyVillagePlacement.place(level,plan);
        }).thenWaitUntil(()->{
            scope.ready();
            h.assertTrue(NearbyVillageLookup.existing(level,anchor).filter(center::equals).isPresent(),
                "waiting for a complete native village with living adults, bed and meeting POIs");
        }).thenExecute(()->{
            h.assertTrue(NearbyVillageLookup.startAt(level,center)==plan.start(),"placement did not publish its actual native start");
            for(var chunk:plan.chunks())h.assertTrue(level.getChunkSource().getChunkNow(chunk.x,chunk.z)
                    .getReferencesForStructure(plan.start().getStructure()).contains(plan.start().getChunkPos().toLong()),
                "a generated footprint chunk lost its native structure reference: "+chunk);
            var towns=VillageCommissions.Villages.in(level);
            var island=towns.islandAt(level,center.above());
            h.assertTrue(!island.isEmpty() && !towns.site(island).getBoolean("Terraces"),"Missing independent village island");
            for (var resident : level.getEntitiesOfClass(Villager.class,AABB.of(plan.bounds())))
                h.assertTrue(island.equals(VillageCommissions.settlement(level,resident)), "Outer street formed a second settlement");
            var arrival=ExplorationSites.arrival(level,center.above()).orElseThrow();
            h.assertTrue(arrival.type()==ExplorationSites.Type.VILLAGE&&arrival.center().equals(center),
                "real arrival disagrees with the placed settlement");
            for(var resident:level.getEntitiesOfClass(Villager.class,AABB.of(plan.bounds())))residentIds.add(resident.getUUID());
            h.assertTrue(!residentIds.isEmpty(),"the native village has no actual residents");
            boolean vise=false;
            for(var chunk:plan.chunks()) {
                try(var pois=level.getPoiManager().getInChunk(type->type.is(LineFitter.SITE.getKey()),chunk,PoiManager.Occupancy.ANY)) {
                    if(pois.anyMatch(poi->plan.bounds().isInside(poi.getPos())
                            &&PoiTypes.forState(level.getBlockState(poi.getPos())).filter(type->type.is(LineFitter.SITE.getKey())).isPresent()))vise=true;
                }
            }
            h.assertTrue(vise,"the living settlement lacks its native Line Fitter worksite");
            var registry=NearbyVillages.registry(level);
            scope.owners.add(scope.owner);
            registry.request(scope.owner,anchor);registry.complete(scope.owner,center,true);
            var teammate=registry.request(scope.owner,anchor.east(1000));
            h.assertTrue(teammate.status==NearbyVillages.Status.READY&&teammate.anchor.equals(anchor),
                "repeat entry replaced the original anchor");
            var neighbor=UUID.randomUUID();scope.owners.add(neighbor);
            var neighborAnchor=center.south(100);
            registry.request(neighbor,neighborAnchor);
            registry.complete(neighbor,NearbyVillageLookup.existing(level,neighborAnchor).orElseThrow(),false);
            h.assertTrue(!registry.get(neighbor).generated&&registry.get(neighbor).village.equals(center),
                "another nearby team could not adopt the existing living settlement");
            h.assertTrue(ExplorationSites.nearest(level,anchor,ExplorationSites.Type.VILLAGE).filter(center::equals).isPresent(),
                "the guaranteed village is absent from the normal compass lookup");
            player.setPos(anchor.getX()+.5,anchor.getY(),anchor.getZ()+.5);
            var compass=new ItemStack(ExpeditionContent.COMPASS.get());
            CustomData.update(DataComponents.CUSTOM_DATA,compass,tag->tag.putString("SurveyMode","VILLAGE"));
            player.setItemInHand(InteractionHand.MAIN_HAND,compass);player.setShiftKeyDown(false);
            compass.use(level,player,InteractionHand.MAIN_HAND);
            var bearing=compass.get(DataComponents.LODESTONE_TRACKER);
            h.assertTrue(bearing!=null&&bearing.target().isPresent()&&bearing.target().get().dimension()==level.dimension()
                    &&bearing.target().get().pos().equals(center),"using the actual survey compass missed the ready village");

            var improvement=center.above(20);level.setBlock(improvement,Blocks.EMERALD_BLOCK.defaultBlockState(),Block.UPDATE_CLIENTS);
            registry.retry(scope.owner);registry.request(scope.owner,anchor.north(1000));
            boolean refused=false;
            try { NearbyVillagePlacement.place(level,plan); }
            catch(IllegalStateException expected) { refused=true; }
            h.assertTrue(refused&&level.getBlockState(improvement).is(Blocks.EMERALD_BLOCK),
                "a repeated placement overwrote post-success player construction");
            var now=new HashSet<UUID>();
            for(var resident:level.getEntitiesOfClass(Villager.class,AABB.of(plan.bounds())))now.add(resident.getUUID());
            h.assertTrue(now.equals(residentIds),"repeat entry or refused replay replaced/duplicated native residents");
        }).thenSucceed();
    }

    private static JsonObject resource(String path) throws Exception {
        try(var stream=NearbyVillageGameTests.class.getResourceAsStream(path)) {
            if(stream==null)throw new IllegalStateException("Missing generation resource "+path);
            try(var reader=new InputStreamReader(stream,StandardCharsets.UTF_8)) {
                return JsonParser.parseReader(reader).getAsJsonObject();
            }
        }
    }

    /** This explicit SKY helper fixture sits in pristine air above the ordinary flat test world. */
    private static final class Scope {
        final GameTestHelper h;
        final ServerLevel level;
        final NearbyVillagePlacement.Plan plan;
        final UUID owner=UUID.randomUUID();
        final Set<UUID> owners=new LinkedHashSet<>();
        final Set<ChunkPos> covered=new LinkedHashSet<>(),ownedTickets=new LinkedHashSet<>();
        final List<EmbeddedChannel> channels=new ArrayList<>();
        boolean modified,closed;
        Scope(GameTestHelper h) {
            this.h=h;level=h.getLevel();
            h.assertTrue(level.getChunkSource().getGenerator() instanceof FlatLevelSource,"village fixture requires the ordinary flat test world");
            var at=h.absolutePos(BlockPos.ZERO);
            var floor=new BlockPos((at.getX()&~15)+262144+RUNS.getAndIncrement()*512,200,(at.getZ()&~15)-262144);
            plan=NearbyVillagePlacement.plan(level,floor,WorldStarts.Kind.SKY,672941L);
            h.testInfo.addListener(new GameTestListener(){
                @Override public void testStructureLoaded(GameTestInfo info){}
                @Override public void testPassed(GameTestInfo info,GameTestRunner runner){close();}
                @Override public void testFailed(GameTestInfo info,GameTestRunner runner){close();}
                @Override public void testAddedForRerun(GameTestInfo previous,GameTestInfo next,GameTestRunner runner){close();}
            });
            // The Astra plan already includes the shore and apron. Match production's
            // ticket footprint instead of forcing an additional ring around the island.
            covered.addAll(plan.chunks());
            h.assertTrue(covered.size()<=196,"native village fixture exceeded its bounded chunk budget: "+covered.size());
            for(var chunk:covered) {
                if(ownedTickets.add(chunk))TestChunkHolds.hold(level,chunk.x,chunk.z);
                level.getChunk(chunk.x,chunk.z);
            }
        }
        void ready() {
            for(var chunk:covered) {
                boolean loaded=level.getChunkSource().getChunkNow(chunk.x,chunk.z)!=null;
                boolean entities=level.areEntitiesLoaded(chunk.toLong());
                boolean ticking=level.getChunkSource().isPositionTicking(chunk.toLong());
                h.assertTrue(loaded&&entities&&ticking,"waiting for village fixture "+chunk
                    +": loaded="+loaded+", entities="+entities+", ticking="+ticking);
            }
        }
        ServerPlayer actor() {
            var player=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"VillageSurveyor"));
            var connection=player.connection.getConnection();channels.add(new EmbeddedChannel(connection));
            NetworkRegistry.configureMockConnection(connection);
            player.connection=new ServerGamePacketListenerImpl(player.server,connection,player,
                new CommonListenerCookie(player.getGameProfile(),0,ClientInformation.createDefault(),false,ConnectionType.NEOFORGE));
            return player; // Not registered or used to bypass the production arrival eligibility check.
        }
        void close() {
            if(closed)return;closed=true;
            try {
                var registry=NearbyVillages.registry(level);
                for(var id:owners)registry.entries.remove(id);
                if(!owners.isEmpty())registry.setDirty();
                if(modified) {
                    for(var entity:level.getEntities((Entity)null,AABB.of(plan.bounds()).inflate(4),e->true))entity.discard();
                    for(var pos:plan.chunks()) {
                        var chunk=level.getChunkSource().getChunkNow(pos.x,pos.z);if(chunk==null)continue;
                        var writes=new ArrayList<BlockPos>();
                        chunk.findBlocks(state->!state.isAir(),(at,state)->{if(plan.bounds().isInside(at))writes.add(at.immutable());});
                        for(var at:writes) {
                            level.removeBlockEntity(at);level.setBlock(at,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
                        }
                        var references=new HashMap<>(chunk.getAllReferences());
                        var refs=references.get(plan.start().getStructure());
                        if(refs!=null) {
                            var remaining=new LongOpenHashSet(refs);remaining.remove(plan.start().getChunkPos().toLong());
                            if(remaining.isEmpty())references.remove(plan.start().getStructure());else references.put(plan.start().getStructure(),remaining);
                            chunk.setAllReferences(references);
                        }
                        if(chunk.getStartForStructure(plan.start().getStructure())==plan.start()) {
                            var starts=new HashMap<>(chunk.getAllStarts());starts.remove(plan.start().getStructure());chunk.setAllStarts(starts);
                            level.onStructureStartsAvailable(chunk);
                        }
                        chunk.setUnsaved(true);
                    }
                    for(var entity:level.getEntities((Entity)null,AABB.of(plan.bounds()).inflate(4),e->true))entity.discard();
                }
            } finally {
                try { for(var channel:channels)channel.finishAndReleaseAll(); }
                finally { for(var chunk:ownedTickets)TestChunkHolds.release(level,chunk.x,chunk.z);ownedTickets.clear(); }
            }
        }
    }
}
