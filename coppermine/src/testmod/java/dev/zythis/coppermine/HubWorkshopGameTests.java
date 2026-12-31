package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import com.simibubi.create.content.kinetics.gauge.StressGaugeBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkLevel;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class HubWorkshopGameTests {
    @GameTest(template="test_room",batch="home_travel")
    public static void gateUseLeavesThePlayerAtTheClickedBlockUntilThePacketFinishes(GameTestHelper h){
        var level=h.getLevel();
        var player=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"GateVisitor"));
        var at=h.absolutePos(new BlockPos(2,2,2));
        var stand=Vec3.atBottomCenterOf(at.south(2));
        player.setPos(stand);
        var hub=HubContent.HUB_GATE.get();
        level.setBlockAndUpdate(at,hub.defaultBlockState());
        var hit=new BlockHitResult(at.getCenter(),Direction.SOUTH,at,false);
        var result=hub.useWithoutItem(level.getBlockState(at),level,at,player,hit);
        h.assertTrue(result.consumesAction()&&player.serverLevel()==level&&player.position().equals(stand),
            "vanilla's post-click check would read the source gate in the destination");
        hub.useWithoutItem(level.getBlockState(at),level,at,player,hit);
        h.assertTrue(HomeTravel.cancel(player)&&!HomeTravel.cancel(player),
            "duplicate gate clicks must leave exactly one cancellable action before travel");
        var island=HubContent.OCEAN_GATE.get();
        level.setBlockAndUpdate(at,island.defaultBlockState());
        var owner=Optional.of(UUID.randomUUID());
        var homes=new HubContent.Registry();
        var address=homes.claim(owner.get(),island.home);
        var use=new HomeTravel.GateUse(player,level,at,island,owner,address);
        h.assertTrue(use.valid(player,owner,homes)&&!use.valid(null,owner,homes)
                &&!use.valid(player,Optional.of(player.getUUID()),homes),"gate lost caller or team checks");
        homes.setArrival(owner.get(),island.home,address.pos().east());
        h.assertFalse(use.valid(player,owner,homes),"pending gate followed a changed address");
        homes.setArrival(owner.get(),island.home,address.pos());
        level.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        h.assertFalse(use.valid(player,owner,homes),"departed through a removed gate");
        h.succeed();
    }

    @GameTest(template="test_room",batch="home_travel")
    public static void firstHomeMovementUsesTheLandingInsteadOfTheOldWorldsFloor(GameTestHelper h){
        var level=h.getLevel();
        var player=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"HomeFooting"));
        var feet=h.absolutePos(new BlockPos(2,2,2));
        // Warm control. Capture actual support, then reposition the same player as in a portal trip.
        var from=h.absolutePos(new BlockPos(4,2,2));
        level.setBlockAndUpdate(from.below(),Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(feet.below(),Blocks.STONE.defaultBlockState());
        player.setPos(Vec3.atBottomCenterOf(from));
        player.setOnGround(true);
        var support=player.mainSupportingBlockPos.orElseThrow();
        player.setPos(Vec3.atBottomCenterOf(feet));
        var before=player.getBlockPosBelowThatAffectsMyMovement();
        HubContent.HOME_ARRIVAL.onTransition(player);
        var after=player.getBlockPosBelowThatAffectsMyMovement();
        h.assertTrue(support.equals(from.below())&&before.equals(support)&&after.equals(feet.below()),
            "source support "+support+", movement lookup "+before+" before and "+after+" after landing at "+feet);

        // Cold control. Never invoke the uncorrected lookup at a remote position.
        var old=feet.below().offset(16000,0,16000);
        var chunks=level.getChunkSource();
        h.assertTrue(chunks.getChunkNow(old.getX()>>4,old.getZ()>>4)==null,"test needs a cold source column");
        player.setPos(Vec3.atBottomCenterOf(feet));
        player.mainSupportingBlockPos=Optional.of(old);
        HubContent.HOME_ARRIVAL.onTransition(player);
        h.assertTrue(player.mainSupportingBlockPos.isEmpty(),"arrival kept the old world's support");
        h.assertTrue(player.getBlockPosBelowThatAffectsMyMovement().equals(feet.below()),
            "first movement sampled a different column");
        h.assertTrue(chunks.getChunkNow(old.getX()>>4,old.getZ()>>4)==null,"arrival loaded the old coordinates");
        var denied=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,
                new GameProfile(UUID.randomUUID(),"VetoHome"),net.minecraft.server.level.ClientInformation.createDefault()){
            net.minecraft.network.chat.Component notice;
            @Override public void displayClientMessage(net.minecraft.network.chat.Component message,boolean overlay){
                notice=message;
            }
            @Override public net.minecraft.world.entity.Entity changeDimension(
                    net.minecraft.world.level.portal.DimensionTransition transition){return null;}
        };
        var registry=new HubContent.Registry();
        var destination=registry.claim(denied.getUUID(),HubContent.Home.OCEAN);
        var previous=registry.claim(denied.getUUID(),HubContent.Home.WILDS);
        h.assertFalse(HubContent.land(denied,level,destination,0,registry,denied.getUUID()),"veto reported arrival");
        h.assertTrue(net.minecraft.network.chat.Component.translatable("message.coppermine.home_gate.travel.cancelled").equals(denied.notice),
            "a vetoed trip still looks like it is loading");
        h.assertTrue(registry.get(denied.getUUID()).equals(previous)&&denied.getRespawnPosition()==null,
            "failed trip replaced the player's active home or forced respawn");
        h.succeed();
    }

    @GameTest(template="test_room",batch="home_travel")
    public static void pendingHomeTravelCannotDeliverAStaleOrFailedTrip(GameTestHelper h){
        var level=h.getLevel();
        int requested=ChunkLevel.byStatus(FullChunkStatus.FULL)-HomeTravel.RADIUS;
        h.assertTrue(ChunkLevel.isEntityTicking(requested),"arrival ticket cannot prepare the first player tick");
        var distant=h.absolutePos(BlockPos.ZERO).offset(16000,0,16000);
        var cold=new HubContent.Homestead(HubContent.Home.WILDS,distant);
        h.assertFalse(HomeTravel.loaded(level,cold),"cold destination reported ready");
        h.assertTrue(level.getChunkSource().getChunkNow(distant.getX()>>4,distant.getZ()>>4)==null,
            "checking readiness loaded a cold chunk");
        var profile=new GameProfile(UUID.randomUUID(),"ColdHome");
        var player=CopperlineGameTests.actor(level,profile);
        var registry=new HubContent.Registry();
        var owner=Optional.of(player.getUUID());
        var home=registry.claim(player.getUUID(),HubContent.Home.WILDS);
        var trip=new HomeTravel.Trip(player,level,player.position(),owner,home,20,level,UUID.randomUUID());
        h.assertTrue(trip.state(player,21,false)==HomeTravel.State.WAIT&&trip.stillOwns(owner,registry),
            "unfinished chunk should wait without moving the caller");
        h.assertTrue(trip.state(null,21,true)==HomeTravel.State.CANCELLED
            &&trip.state(CopperlineGameTests.actor(level,profile),21,true)==HomeTravel.State.CANCELLED,
            "logout or a new session inherited a trip");
        h.assertTrue(trip.state(player,20+RandomTeleport.TIMEOUT,true)==HomeTravel.State.FAILED,
            "unbounded home wait");
        h.assertFalse(trip.stillOwns(Optional.of(UUID.randomUUID()),registry),
            "team change kept a trip alive via personal fallback");
        h.assertTrue(trip.state(player,22,true)==HomeTravel.State.READY,"completed chunk never became eligible");
        registry.setArrival(player.getUUID(),HubContent.Home.WILDS,home.pos().east());
        h.assertFalse(trip.stillOwns(owner,registry),"changed address accepted a stale arrival");
        player.setPos(trip.start().add(5,0,0));
        h.assertTrue(trip.state(player,24,true)==HomeTravel.State.CANCELLED,"trip followed a departing player");
        h.succeed();
    }

    @GameTest(template="test_room",batch="home_travel")
    public static void homeTicketsAreIndependentAndReleasedOnEveryOutcome(GameTestHelper h) throws Exception {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,3));
        var home=new HubContent.Homestead(HubContent.Home.WILDS,at);
        var owner=Optional.of(UUID.randomUUID());
        var first=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"TicketFirst"));
        var second=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"TicketSecond"));
        var a=new HomeTravel.Trip(first,level,first.position(),owner,home,0,level,UUID.randomUUID());
        var b=new HomeTravel.Trip(second,level,second.position(),owner,home,0,level,UUID.randomUUID());
        var queue=new java.util.HashMap<UUID,HomeTravel.Trip>();
        // Inspect the pinned server's ticket table without loading or modifying any chunks.
        var manager=level.getChunkSource().chunkMap.getDistanceManager();
        var field=net.minecraft.server.level.DistanceManager.class.getDeclaredField("tickets");
        field.setAccessible(true);
        var tickets=(java.util.Map<?,?>)field.get(manager);
        java.util.function.IntSupplier count=()->tickets.get(ChunkPos.asLong(at)) instanceof java.util.Collection<?> list
            ? list.size() : 0;
        int baseline=count.getAsInt();
        try {
            queue.put(first.getUUID(),a);a.acquire();
            queue.put(second.getUUID(),b);b.acquire();
            b.settle(queue,b.state(second,1,false),ignored->h.fail("delivered an unfinished trip"));
            h.assertTrue(count.getAsInt()==baseline+2,"teammates shared one ticket");
            a.settle(queue,a.state(null,1,false),s->h.assertTrue(s==HomeTravel.State.CANCELLED,"logout"));
            h.assertTrue(count.getAsInt()==baseline+1&&queue.containsValue(b),"logout released a teammate's ticket");
            b.settle(queue,b.state(second,2,true),s->h.assertTrue(s==HomeTravel.State.READY
                &&count.getAsInt()==baseline+1,"trip lost its ticket before the landing"));
            h.assertTrue(queue.isEmpty()&&count.getAsInt()==baseline,"arrival leaked a ticket");
            queue.put(first.getUUID(),a);a.acquire();
            a.settle(queue,a.state(first,RandomTeleport.TIMEOUT,false),s->h.assertTrue(s==HomeTravel.State.FAILED,"timeout"));
            h.assertTrue(queue.isEmpty()&&count.getAsInt()==baseline,"deadline leaked a ticket");
            queue.put(first.getUUID(),a);a.acquire();
            a.settle(queue,HomeTravel.State.CANCELLED,ignored->{});
            h.assertTrue(queue.isEmpty()&&count.getAsInt()==baseline,"cancellation leaked a ticket");
        } finally {
            queue.values().forEach(HomeTravel.Trip::release);
        }
        h.succeed();
    }

    @GameTest(template="test_room",batch="home_lookup")
    public static void checkingOceanUsesOnlyCurrentTeamAndPersonalHomesWithoutAllocating(GameTestHelper h){
        var regs=h.getLevel().registryAccess();
        var registry=new HubContent.Registry();
        var world=HubContent.Home.OCEAN;
        var player=UUID.randomUUID();
        var party=UUID.randomUUID();
        var former=UUID.randomUUID();
        var original=registry.claim(former,world);
        var before=registry.save(new CompoundTag(),regs);
        h.assertTrue(HubContent.lookup(registry,world,player,Optional.of(former)).address()==original,
            "current party's Ocean home was unavailable");
        var solo=HubContent.lookup(registry,world,player,Optional.of(player));
        var grouped=HubContent.lookup(registry,world,player,Optional.of(party));
        var waiting=HubContent.lookup(registry,world,player,Optional.empty());
        h.assertTrue(solo.address()==null&&solo.binding()==HubContent.Binding.UNFOUNDED
            &&grouped.address()==null&&grouped.binding()==HubContent.Binding.NO_TEAM_HOME
            &&waiting.address()==null&&waiting.binding()==HubContent.Binding.WAITING,
            "missing or loading team looked like a usable former address");
        h.assertTrue(before.equals(registry.save(new CompoundTag(),regs)),"a check changed the registry or allocated a plot");

        var personal=registry.claim(player,world);
        registry.claim(player,HubContent.Home.STONE);
        var fallback=HubContent.lookup(registry,world,player,Optional.of(party));
        var loading=HubContent.lookup(registry,world,player,Optional.empty());
        h.assertTrue(fallback.address()==personal&&fallback.binding()==HubContent.Binding.FALLBACK
            &&loading.address()==personal&&loading.binding()==HubContent.Binding.WAITING_PERSONAL
            &&HubContent.lookup(registry,world,player,Optional.of(player)).binding()==HubContent.Binding.PERSONAL,
            "lost the personal Ocean fallback");
        var team=registry.claim(party,world);
        var restored=HubContent.Registry.load(registry.save(new CompoundTag(),regs),regs);
        var lookup=HubContent.lookup(restored,world,player,Optional.of(party));
        h.assertTrue(lookup.binding()==HubContent.Binding.TEAM&&team.equals(lookup.address())
            &&personal.equals(restored.get(player,world))&&original.equals(restored.get(former,world))
            &&restored.get(player).home()==HubContent.Home.STONE&&restored.founded(world)==3,
            "team lookup changed personal travel, plots or existing homes after reload");
        h.succeed();
    }

    @GameTest(template="test_room",timeoutTicks=60)
    public static void theWildsStartKeepsTheSharedHomesteadAndHostileSpawns(GameTestHelper h){
        var level=h.getLevel();
        var at=WorldStartGameTests.high(h,1100);
        for(int x=-10;x<=10;x++)for(int z=-10;z<=10;z++){
            level.setBlockAndUpdate(at.offset(x,-1,z),Blocks.GRASS_BLOCK.defaultBlockState());
        }
        var marker=at.offset(10,-1,0);
        level.setBlockAndUpdate(marker,Blocks.COARSE_DIRT.defaultBlockState());
        h.assertTrue(WildsHomestead.suitable(level,at),"the dry clearing was rejected");
        level.setBlockAndUpdate(at.offset(2,0,2),Blocks.BARREL.defaultBlockState());
        h.assertTrue(!WildsHomestead.suitable(level,at),"the search accepted an existing storage block");
        level.setBlockAndUpdate(at.offset(2,0,2),Blocks.AIR.defaultBlockState());
        var spawn=HubContent.found(level,at,HubContent.Home.WILDS);
        var founder=UUID.randomUUID();
        h.assertTrue(new HubContent.Registry().settle(level,new HubContent.Founders(founder,Set.of(founder)),
            HubContent.Home.WILDS,spawn,true,false),"the verified Wilds landing could not be stocked");
        checkKit(h,(BarrelBlockEntity)level.getBlockEntity(spawn.offset(StartBuilder.BARREL)),true);
        h.assertTrue(spawn.equals(at)&&HubContent.safeHome(level,at),"wilds arrival is unsafe");
        h.assertTrue(level.getBlockState(at.offset(StartBuilder.HUB_GATE)).is(HubContent.HUB_GATE.get())
                &&level.getBlockState(at.offset(-1,0,6)).is(ProjectTableContent.BLOCK.get())
                &&level.getBlockState(at.offset(StartBuilder.WHEAT_SPRING)).is(StartContent.SPRING.get())
                &&level.getBlockState(marker).is(Blocks.COARSE_DIRT),"the shared template, return or natural margin is missing");
        WorldStartGameTests.checkWildsFort(h,spawn);
        h.assertTrue(!WorldStarts.peacefulDimension(WildsContent.WILDS)&&WorldStarts.peacefulDimension(HubContent.Home.SKY.dimension)
                &&WildsContent.otherSide(WildsContent.WILDS)==net.minecraft.world.level.Level.OVERWORLD,"the Wilds became peaceful or linked to itself");
        h.succeed();
    }
    private static void checkKit(GameTestHelper h,BarrelBlockEntity barrel,boolean pair){
        h.assertTrue(barrel!=null,"missing homestead barrel");
        int count=pair?1:0;
        h.assertTrue(barrel.countItem(CompanionContent.COMPANION.get())==count
            && barrel.countItem(ToolmakingContent.OMNI_TOOL.get())==count,"wrong number of starter pairs");
        h.assertTrue(barrel.countItem(Items.STONE_PICKAXE)==1 && barrel.countItem(StartContent.STONE_HAMMER.get())==1
            && barrel.countItem(Items.STONE_AXE)==1 && barrel.countItem(Items.BUCKET)==1
            && barrel.countItem(Items.WHEAT_SEEDS)==8 && barrel.countItem(Items.BREAD)==12
            && barrel.countItem(StartContent.SPRING_ITEM.get())==1,"starter essentials changed");
        h.assertTrue(barrel.countItem(ExpeditionContent.SEEDS.get())==2 && barrel.countItem(Items.KELP)==2,
            "the Peaceful belt route lost its flax or kelp");
        h.assertTrue(barrel.countItem(FoldstoneContent.GRAIN.get())==0 && barrel.countItem(FoldstoneContent.FITTING.get())==0,
            "a starter barrel bypassed hand sifting");
    }

    @GameTest(template="test_room")
    public static void starterPairSurvivesModeChangesRegroupingAndDelayedLandings(GameTestHelper h){
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,3));
        var spawn=at.subtract(StartBuilder.BARREL);
        level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState());
        var barrel=(BarrelBlockEntity)level.getBlockEntity(at);
        var registry=new HubContent.Registry();
        var a=UUID.randomUUID();
        var b=UUID.randomUUID();
        var party=new HubContent.Founders(UUID.randomUUID(),Set.of(a,b));
        registry.reservePlot(HubContent.Home.OCEAN);
        barrel.setItem(0,new ItemStack(Items.APPLE));
        h.assertFalse(registry.settle(level,party,HubContent.Home.OCEAN,spawn,true,false),"overwrote a changed barrel");
        h.assertTrue(registry.get(party.owner())==null && barrel.countItem(Items.APPLE)==1,"failed landing spent the kit");
        barrel.clearContent();
        h.assertTrue(registry.settle(level,party,HubContent.Home.SKY,spawn,true,false),"first founding failed");
        checkKit(h,barrel,true);
        barrel.clearContent();
        registry=HubContent.Registry.load(registry.save(new CompoundTag(),level.registryAccess()),level.registryAccess());
        h.assertFalse(registry.settle(level,party,HubContent.Home.SKY,spawn,false,false),"Easy refilled a visited home");
        h.assertTrue(barrel.isEmpty(),"repeat visit restocked the home");
        h.assertTrue(registry.settle(level,party,HubContent.Home.OCEAN,spawn,true,false),"second founding failed");
        checkKit(h,barrel,false);
        barrel.clearContent();
        var split=new HubContent.Founders(UUID.randomUUID(),Set.of(b));
        h.assertTrue(registry.settle(level,split,HubContent.Home.STONE,spawn,true,false),"split party could not found a home");
        checkKit(h,barrel,false);
        barrel.clearContent();
        var newcomer=new HubContent.Founders(UUID.randomUUID(),Set.of(a,UUID.randomUUID()));
        h.assertTrue(registry.settle(level,newcomer,HubContent.Home.STONE,spawn,true,false),"new party could not found a home");
        checkKit(h,barrel,true);
        h.succeed();
    }

    @GameTest(template="test_room")
    public static void legacyAndDirectStartsCountWhileEasyKeepsAPairPerNewHome(GameTestHelper h){
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,2,3));
        var spawn=at.subtract(StartBuilder.BARREL);
        level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState());
        var barrel=(BarrelBlockEntity)level.getBlockEntity(at);
        var owner=UUID.randomUUID();
        var party=new HubContent.Founders(owner,Set.of(owner));
        var legacy=new CompoundTag();
        var homes=new ListTag();
        var entry=new CompoundTag();
        entry.putUUID("Owner",owner);
        entry.putString("Home","STONE");
        entry.putLong("Pos",HubContent.plot(0).asLong());
        homes.add(entry);
        legacy.put("Homes",homes);
        var registry=HubContent.Registry.load(legacy,level.registryAccess());
        h.assertTrue(registry.settle(level,party,HubContent.Home.SKY,spawn,true,false),"legacy team could not expand");
        checkKit(h,barrel,false);
        barrel.clearContent();
        var fresh=new HubContent.Founders(UUID.randomUUID(),Set.of(UUID.randomUUID()));
        h.assertTrue(new HubContent.Registry().settle(level,fresh,HubContent.Home.WILDS,spawn,true,true),"direct start blocked travel");
        checkKit(h,barrel,false);
        for(var home:List.of(HubContent.Home.OCEAN,HubContent.Home.WILDS)){
            barrel.clearContent();
            h.assertTrue(registry.settle(level,fresh,home,spawn,false,false),"Easy founding failed");
            checkKit(h,barrel,true);
        }
        barrel.clearContent();
        var regrouped=new HubContent.Founders(UUID.randomUUID(),fresh.members());
        h.assertTrue(registry.settle(level,regrouped,HubContent.Home.SKY,spawn,true,false),"profile change blocked expansion");
        checkKit(h,barrel,false);
        h.succeed();
    }

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=80)
    public static void freshHomesAcceptTheirSharedDirtPathsAndRejectObstructedArrivals(GameTestHelper h){
        int offset=900;
        for(var kind:WorldStarts.Kind.values()){
            var origin=WorldStartGameTests.high(h,offset);offset+=80;
            var spawn=WorldStarts.build(h.getLevel(),origin,kind);
            checkKit(h,(BarrelBlockEntity)h.getLevel().getBlockEntity(spawn.offset(StartBuilder.BARREL)),true);
            h.assertTrue(h.getLevel().getBlockState(spawn.offset(-1,0,6)).is(ProjectTableContent.BLOCK.get())
                    && h.getLevel().getBlockState(spawn.offset(0,0,6)).is(Blocks.FURNACE),
                    kind+" lost the host table or the furnace for curing leather");
            for(var at:BlockPos.betweenClosed(origin.offset(2,0,-3),origin.offset(8,1,3))){
                var state=h.getLevel().getBlockState(at);
                h.assertTrue(!state.is(BlockTags.FENCES)&&!state.is(BlockTags.FENCE_GATES),kind+" fenced the wheat at "+at);
                if(state.is(Blocks.LANTERN))h.assertTrue(state.canSurvive(h.getLevel(),at),kind+" has an unsupported field lamp at "+at);
            }
            h.assertTrue(HubContent.safeHome(h.getLevel(),origin.offset(2,0,0)),kind+" blocks the path into the wheat");
            for(var crop:BlockPos.betweenClosed(origin.offset(3,0,-2),origin.offset(7,0,2)))
                h.assertTrue(h.getLevel().getBlockState(crop).is(crop.equals(origin.offset(5,0,0))?Blocks.LILY_PAD:Blocks.WHEAT),
                        kind+" lost part of the sown field at "+crop);
            var face=origin.offset(StartBuilder.GEN_SPOT);
            h.assertTrue(h.getLevel().getBlockState(face).is(StartContent.COBBLEFORGE.get())
                    &&h.getLevel().getBlockEntity(face) instanceof CobbleforgeEntity,kind+" needs an immediately usable Cobbleforge");
            for(var at:BlockPos.betweenClosed(face.offset(-1,0,-1),face.offset(2,1,1)))
                h.assertTrue(h.getLevel().getFluidState(at).isEmpty(),kind+" retained a generator fluid at "+at);
            h.assertTrue(h.getLevel().isEmptyBlock(face.south())&&h.getLevel().isEmptyBlock(face.above()),
                    kind+" obstructed the mining face");
            h.assertTrue(HubContent.safeHome(h.getLevel(),spawn),"fresh "+kind+" start was rejected as unsafe");
            h.assertTrue(HubContent.arrivalAt(Vec3.atBottomCenterOf(spawn).add(0,-1/16.0,0)).equals(spawn),"feet on a dirt path saved the path block as the arrival");
            h.getLevel().setBlockAndUpdate(spawn.above(),Blocks.STONE.defaultBlockState());
            h.assertTrue(!HubContent.safeHome(h.getLevel(),spawn),"obstructed headroom was accepted");
            h.getLevel().removeBlock(spawn.above(),false);h.getLevel().setBlockAndUpdate(spawn.below(),Blocks.STONE_SLAB.defaultBlockState());
            h.assertTrue(HubContent.safeHome(h.getLevel(),HubContent.arrivalAt(Vec3.atBottomCenterOf(spawn).add(0,-.5,0))),"a safe slab arrival was rejected");
        }
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void homeArrivalsAcceptDryWaterloggedLandingsButRejectImmersionAndHazards(GameTestHelper h){
        var level=h.getLevel();var arrival=h.absolutePos(new BlockPos(3,3,3));var floor=arrival.below();
        level.setBlockAndUpdate(arrival,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(arrival.above(),Blocks.AIR.defaultBlockState());
        var topSlab=Blocks.SMOOTH_SANDSTONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE,SlabType.TOP);
        var stair=Blocks.SANDSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.EAST);
        for(boolean waterlogged:new boolean[]{false,true}){
            level.setBlockAndUpdate(floor,topSlab.setValue(SlabBlock.WATERLOGGED,waterlogged));
            h.assertTrue(HubContent.safeHome(level,arrival),"a dry top-slab landing was rejected, waterlogged="+waterlogged);
            level.setBlockAndUpdate(floor,stair.setValue(StairBlock.WATERLOGGED,waterlogged));
            h.assertTrue(HubContent.safeHome(level,arrival),"a dry stair landing was rejected, waterlogged="+waterlogged);
        }
        level.setBlockAndUpdate(floor,topSlab.setValue(SlabBlock.TYPE,SlabType.BOTTOM).setValue(SlabBlock.WATERLOGGED,true));
        h.assertTrue(!HubContent.safeHome(level,arrival),"a submerged bottom slab was accepted");
        level.setBlockAndUpdate(floor,Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN,true)
            .setValue(TrapDoorBlock.WATERLOGGED,true));
        h.assertTrue(!HubContent.safeHome(level,arrival),"a waterlogged open trapdoor with no centered footing was accepted");
        level.setBlockAndUpdate(floor,topSlab.setValue(SlabBlock.WATERLOGGED,true));
        level.setBlockAndUpdate(arrival,Blocks.WATER.defaultBlockState());
        h.assertTrue(!HubContent.safeHome(level,arrival),"water at the arrival's feet was accepted");
        level.setBlockAndUpdate(arrival,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(arrival.above(),Blocks.WATER.defaultBlockState());
        h.assertTrue(!HubContent.safeHome(level,arrival),"water at the arrival's head was accepted");
        level.setBlockAndUpdate(arrival.above(),Blocks.STONE.defaultBlockState());
        h.assertTrue(!HubContent.safeHome(level,arrival),"obstructed landing headroom was accepted");
        level.setBlockAndUpdate(arrival.above(),Blocks.AIR.defaultBlockState());
        for(var hazard:new net.minecraft.world.level.block.Block[]{Blocks.CACTUS,Blocks.MAGMA_BLOCK,Blocks.CAMPFIRE,Blocks.SOUL_CAMPFIRE}){
            level.setBlockAndUpdate(floor,hazard.defaultBlockState());
            h.assertTrue(!HubContent.safeHome(level,arrival),"hazardous landing support was accepted: "+hazard);
        }
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void eachTeamKeepsThreeIndependentHomesAndLegacyAddresses(GameTestHelper h){
        var regs=h.getLevel().registryAccess();var owner=UUID.randomUUID();var legacy=new CompoundTag();var entry=new CompoundTag();
        entry.putUUID("Owner",owner);entry.putString("Home","STONE");entry.putLong("Pos",HubContent.plot(7).asLong());
        var list=new ListTag();list.add(entry);legacy.put("Homes",list);legacy.putIntArray("Next",new int[]{2,8,3});
        var data=HubContent.Registry.load(legacy,regs);
        h.assertTrue(data.get(owner).pos().equals(HubContent.plot(7)) && data.get(owner).origin().equals(HubContent.plot(7)),"legacy home moved");
        var sky=data.claim(owner,HubContent.Home.SKY);var ocean=data.claim(owner,HubContent.Home.OCEAN);
        h.assertTrue(sky.pos().equals(HubContent.plot(2))&&ocean.pos().equals(HubContent.plot(3)),"per-world plot allocation changed");
        h.assertTrue(data.claim(owner,HubContent.Home.SKY)==sky&&data.founded(HubContent.Home.SKY)==3,"repeat visit allocated another plot");
        data.setArrival(owner,HubContent.Home.OCEAN,ocean.pos().east(40));data.visit(owner,HubContent.Home.STONE);
        var restored=HubContent.Registry.load(data.save(new CompoundTag(),regs),regs);
        h.assertTrue(restored.get(owner,HubContent.Home.STONE).pos().equals(HubContent.plot(7))&&restored.get(owner,HubContent.Home.SKY).equals(sky)
            &&restored.get(owner,HubContent.Home.OCEAN).origin().equals(ocean.pos())
            &&restored.get(owner,HubContent.Home.OCEAN).pos().equals(ocean.pos().east(40))&&restored.get(owner).home()==HubContent.Home.STONE,"multi-home save or active return address lost");
        h.succeed();
    }
    @GameTest(template="test_room",timeoutTicks=20)
    public static void anOmniToolMovesAllGatesAndReleasesTheOldWildPair(GameTestHelper h){
        var level=h.getLevel();var at=h.absolutePos(new BlockPos(3,2,3));
        var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"GateMover"));
        p.setPos(Vec3.atBottomCenterOf(at.south()));p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ToolmakingContent.OMNI_TOOL.get()));
        for(var block:new net.minecraft.world.level.block.Block[]{HubContent.SKY_GATE.get(),HubContent.STONE_GATE.get(),HubContent.OCEAN_GATE.get(),HubContent.HUB_GATE.get(),WildsContent.GATE.get()}){
            level.setBlockAndUpdate(at,block.defaultBlockState());
            if(level.getBlockEntity(at) instanceof WildsContent.GateEntity wild){
                var backPos=at.east(2);level.setBlockAndUpdate(backPos,block.defaultBlockState());
                var back=(WildsContent.GateEntity)level.getBlockEntity(backPos);back.link=at;back.linkDim=level.dimension();wild.link=backPos;wild.linkDim=level.dimension();
            }
            int before=p.getInventory().countItem(block.asItem());
            p.gameMode.useItemOn(p,level,p.getMainHandItem(),InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(at),Direction.SOUTH,at,false));
            h.assertTrue(level.getBlockState(at).isAir()&&p.getInventory().countItem(block.asItem())==before+1,"gate was lost or not picked up: "+block);
        }
        h.assertTrue(((WildsContent.GateEntity)level.getBlockEntity(at.east(2))).link()==null,"abandoned Wild Gate still points at the old location");
        h.assertTrue(p.getMainHandItem().is(ToolmakingContent.OMNI_TOOL.get()),"the tool was consumed");p.discard();h.succeed();
    }

    // GameTestInfo reports the failing sequence on the first tick past its budget.
    private static String hubExpiry(GameTestHelper h, ChunkPos chunk, long waitStarted) {
        long tick = h.getTick();
        if (tick <= h.testInfo.getTimeoutTicks()) return "";
        var level = h.getLevel();
        return ", tick=" + tick + ", waitUs=" + (System.nanoTime() - waitStarted) / 1000
            + ", forced=" + hubValue(() -> level.getForcedChunks().contains(chunk.toLong()))
            + ", missingFull=" + hubValue(() -> missingHubTerrain(level, chunk))
            + ", entityFuture=" + hubValue(() -> hubPromotion(level, chunk))
            + ", entitiesTicking=" + hubValue(() -> level.isPositionEntityTicking(chunk.getMiddleBlockPosition(level.getMinBuildHeight())));
    }

    private static String hubValue(Supplier<?> read) {
        try {
            return String.valueOf(read.get());
        } catch (RuntimeException unavailable) {
            // A failed future must not replace the original readiness assertion or hide the other fields.
            return "unavailable";
        }
    }

    // Block ticking needs the inner 3x3. Entity ticking also needs the outer ring. Only inspect visible holders.
    private static String missingHubTerrain(ServerLevel level, ChunkPos chunk) {
        var map = level.getChunkSource().chunkMap;
        int inner = 0, outer = 0;
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
            var near = map.getVisibleChunkIfPresent(ChunkPos.asLong(chunk.x + x, chunk.z + z));
            if (near != null && near.getChunkIfPresent(ChunkStatus.FULL) != null) continue;
            if (Math.max(Math.abs(x), Math.abs(z)) == 2) outer++;
            else inner++;
        }
        return inner + "/9+" + outer + "/16";
    }

    private static String hubPromotion(ServerLevel level, ChunkPos chunk) {
        var holder = level.getChunkSource().chunkMap.getVisibleChunkIfPresent(chunk.toLong());
        if (holder == null) return "absent";
        var future = holder.getEntityTickingChunkFuture();
        if (!future.isDone()) return "pending";
        if (future.isCompletedExceptionally()) return "exception";
        return future.getNow(ChunkHolder.UNLOADED_LEVEL_CHUNK).isSuccess() ? "ready" : "unavailable";
    }

    @GameTest(template="test_room",batch="hub_workshop",timeoutTicks=900)
    public static void theExhibitsHaveRealWaterPowerAndCanTeachTheWheelLessons(GameTestHelper h){
        var level=h.getLevel();var origin=h.absolutePos(new BlockPos(0,70,0)).east(1200);
        long oldTime=level.getDayTime();boolean[] changedTime={false};
        Set<ChunkPos> owned=new HashSet<>(),covered=new HashSet<>();
        h.testInfo.addListener(new GameTestListener(){
            private void release(){
                if(changedTime[0]){level.setDayTime(oldTime);changedTime[0]=false;}
                for(var chunk:owned)TestChunkHolds.release(level,chunk.x,chunk.z);owned.clear();
            }
            @Override public void testStructureLoaded(GameTestInfo info){}
            @Override public void testPassed(GameTestInfo info,GameTestRunner runner){release();}
            @Override public void testFailed(GameTestInfo info,GameTestRunner runner){release();}
            @Override public void testAddedForRerun(GameTestInfo previous,GameTestInfo next,GameTestRunner runner){release();}
        });
        // Remote exhibits need ticking chunks before placement; forcing alone does not finish entity loading.
        var min=new ChunkPos(origin.offset(-HubBuilder.RADIUS,0,-HubBuilder.RADIUS));
        var max=new ChunkPos(origin.offset(HubBuilder.RADIUS,0,HubBuilder.RADIUS));
        for(int x=min.x;x<=max.x;x++)for(int z=min.z;z<=max.z;z++){
            var chunk=new ChunkPos(x,z);covered.add(chunk);
            if(owned.add(chunk))TestChunkHolds.hold(level,x,z);
            level.getChunk(x,z);
        }
        long waitStarted=System.nanoTime();
        h.startSequence().thenWaitUntil(()->{
            for(var chunk:covered){
                boolean entities=level.areEntitiesLoaded(chunk.toLong()),ticking=level.getChunkSource().isPositionTicking(chunk.toLong());
                h.assertTrue(entities&&ticking,"waiting for hub chunk "+chunk+": entitiesLoaded="+entities+", ticking="+ticking
                    + (entities&&ticking ? "" : hubExpiry(h,chunk,waitStarted)));
            }
        }).thenExecute(()->{
            level.setDayTime(6000);changedTime[0]=true;
            var spawn=HubBuilder.build(level,origin);
            h.assertTrue(HubContent.safeHome(level,spawn),"unsafe arrival");
            h.assertTrue(level.getBlockState(origin.offset(-24,0,-16)).is(Blocks.PRISMARINE_BRICKS),"the demonstrator replaced the flume end wall");
            for(var pos:BlockPos.betweenClosed(origin.offset(-HubBuilder.RADIUS,-2,-HubBuilder.RADIUS),origin.offset(HubBuilder.RADIUS,24,HubBuilder.RADIUS))){
                var block=level.getBlockState(pos).getBlock();
                h.assertTrue(block!=AdvancedWorksContent.REFINERY.get(),"a refinery appeared in the hub");
            }
            var unjoined=BlockConnectionGameTests.stale(level,new net.minecraft.world.level.levelgen.structure.BoundingBox(
                origin.getX()-HubBuilder.RADIUS,origin.getY()-2,origin.getZ()-HubBuilder.RADIUS,
                origin.getX()+HubBuilder.RADIUS,origin.getY()+40,origin.getZ()+HubBuilder.RADIUS));
            h.assertTrue(unjoined.isEmpty(),"hub bars or fences don't join: "+unjoined);
        }).thenWaitUntil(()->{
            var wheel=(WaterWheelBlockEntity)level.getBlockEntity(origin.offset(HubBuilder.WHEEL));
            var gauge=(StressGaugeBlockEntity)level.getBlockEntity(origin.offset(HubBuilder.GAUGE));
            var mill=(MillstoneBlockEntity)level.getBlockEntity(origin.offset(HubBuilder.MILLSTONE));
            h.assertTrue(wheel!=null&&Math.abs(wheel.getGeneratedSpeed())==8&&gauge!=null&&Math.abs(gauge.getSpeed())==256,"reference drive is not real water-powered 8 -> 256 RPM: wheel="+(wheel==null?"missing":wheel.getGeneratedSpeed())+" gauge="+(gauge==null?"missing":gauge.getSpeed()));
            var crown=(com.simibubi.create.content.kinetics.base.KineticBlockEntity)level.getBlockEntity(origin.offset(1,29,-1));
            var mixer=(com.simibubi.create.content.kinetics.base.KineticBlockEntity)level.getBlockEntity(origin.offset(19,3,18));
            var sourcePos=origin.offset(20,4,20);var source=(CompactWaterMillEntity)level.getBlockEntity(sourcePos);var sourceChunk=new ChunkPos(sourcePos);
            var receiver=(SolarHeatReceiverEntity)level.getBlockEntity(origin.offset(HubBuilder.SOLAR_RECEIVER));
            h.assertTrue(crown!=null&&crown.getSpeed()!=0,"the crown gear is disconnected from its real water mill");
            h.assertTrue(mixer!=null&&Math.abs(mixer.getSpeed())>=32&&!mixer.isOverStressed(),"solar gallery mixer is not shaft-powered: mixerState="+level.getBlockState(origin.offset(19,3,18))
                +" mixerSpeed="+(mixer==null?"missing":mixer.getSpeed())+" mixerOverstressed="+(mixer!=null&&mixer.isOverStressed())
                +" sourceState="+level.getBlockState(sourcePos)+" sourceSpeed="+(source==null?"missing":source.getSpeed())
                +" sourceGenerated="+(source==null?"missing":source.getGeneratedSpeed())+" sourceSelected="+(source==null?"missing":source.selectedRpm())
                +" sourceOverstressed="+(source!=null&&source.isOverStressed())+" sourceEntitiesLoaded="+level.areEntitiesLoaded(sourceChunk.toLong())
                +" sourceTicking="+level.getChunkSource().isPositionTicking(sourceChunk.toLong()));
            h.assertTrue(receiver!=null&&receiver.heatLevel().isAtLeast(com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel.KINDLED),"nine-panel solar circuit failed to reach Kindled at noon");
            h.assertTrue(mill!=null&&mill.outputInv.getStackInSlot(0).is(Items.SAND),"compact mill failed to process its real sample");
            var table=(ProjectTableEntity)level.getBlockEntity(origin.offset(HubBuilder.ASSAY_TABLE));
            var kiln=(IntegratedKilnEntity)level.getBlockEntity(origin.offset(HubBuilder.SHOWCASE_KILN));
            var crusher=origin.offset(HubBuilder.ASSAY_CRUSHER);
            var belt=(com.simibubi.create.content.kinetics.belt.BeltBlockEntity)level.getBlockEntity(crusher.below(3));
            var column=(MillingColumnEntity)level.getBlockEntity(crusher.above(3));
            var crucible=(CobbleCrucibleEntity)level.getBlockEntity(crusher.above(5));
            h.assertTrue(table!=null&&table.drawerSlots()>=200,"assay exhibit lacks expanded storage");
            h.assertTrue(table.countItem(AdvancedWorksGameTests.item("coppermine:iron_fines"))>0,
                "no native assay reached table. Source "+crucible.getSpeed()+"/"+crucible.totalCobble()
                +", column "+column.getSpeed()+", wheels "+level.getBlockState(crusher)+", belt "+(belt==null?"missing":belt.getMovementFacing()));
            h.assertTrue(kiln!=null&&kiln.countItem(Items.STONE)>0&&kiln.heatMode()==IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY,"fuel-free fan kiln did not smelt native cobble");
        }).thenExecute(()->{
            var p=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),"HubStudent"));p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.COPPER_INGOT));
            p.setPos(Vec3.atBottomCenterOf(origin.offset(HubBuilder.WHEEL).west(3).below()));Copperline.inspect(p,origin.offset(HubBuilder.WHEEL),InteractionHand.MAIN_HAND);
            p.setPos(Vec3.atBottomCenterOf(origin.offset(HubBuilder.GAUGE).south(2)));Copperline.inspect(p,origin.offset(HubBuilder.GAUGE),InteractionHand.MAIN_HAND);
            h.assertTrue(Copperline.has(p,"hydraulics/first_turn")&&Copperline.has(p,"hydraulics/geared_line"),"the working exhibits did not teach real wheel lessons");p.discard();
        }).thenSucceed();
    }
}
