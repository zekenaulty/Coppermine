package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.LockCode;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.*;
import java.util.function.Consumer;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class PassengerGameTests {
    private static final String PASSAGE="resonance/passage";
    private static final List<Direction> SIDES=List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST);
    private static final class Line implements AutoCloseable {
        final GameTestHelper h;
        final ServerLevel l;
        final GameProfile profile=new GameProfile(UUID.randomUUID(),"TicketKeeper");
        final ServerPlayer p;
        final BlockPos home, field;
        final Map<BlockPos, BlockState> original=new LinkedHashMap<>();
        final Set<ChunkPos> tickets=new HashSet<>();
        Line(GameTestHelper h) {this(h,128);}
        Line(GameTestHelper h,int distance) {
            this.h=h; l=h.getLevel(); p=CopperlineGameTests.actor(l,profile);
            home=h.absolutePos(new BlockPos(3,4,3)).above(35);
            field=home.north(distance);
            // These two stations are test-owned. The separate unavailable-chunk test never prepares its receiver.
            for(var at:List.of(home,field)) {
                l.getChunkAt(at);
                remember(at); remember(at.above());
                CopperlineGameTests.station(l,at);
                for(var side:SIDES){
                    var dest=at.relative(side);
                    set(dest.below(),Blocks.STONE.defaultBlockState());
                    set(dest,Blocks.AIR.defaultBlockState());set(dest.above(),Blocks.AIR.defaultBlockState());
                }
                CopperlineGameTests.use(p,at,Items.COPPER_INGOT,1);
            }
            h.assertTrue(Copperline.has(p,Copperline.SURVEY),"ordinary copper registration must sign both ends");
            // Kiln, press and tuning are exercised in twoAgesAndReturnFreight. Start from that existing service.
            Copperline.record(p,Copperline.AGE); Copperline.record(p,Copperline.TUNED);
            Copperline.data(p).putBoolean("attuned",true);
            var pkg=new ItemStack(Items.COPPER_INGOT,8);
            pkg.set(DataComponents.CUSTOM_NAME,Component.literal("Sample case"));
            barrel(home).setItem(0,pkg);
        }
        void remember(BlockPos at){original.putIfAbsent(at,l.getBlockState(at));}
        void set(BlockPos at,BlockState s){remember(at);l.setBlockAndUpdate(at,s);}
        BarrelBlockEntity barrel(BlockPos at){return (BarrelBlockEntity)l.getBlockEntity(at);}
        void send(BlockPos at){h.assertTrue(CopperlineGameTests.use(p,at,Items.REDSTONE,1)==0,"expected normal freight dispatch");}
        void stamp(){send(home);send(field);h.assertTrue(Copperline.has(p,Copperline.RETURN_FREIGHT),"real reverse freight grant is missing");}
        void onlyLanding(BlockPos at,Direction side){
            for(var d:SIDES) set(at.relative(d).above(),(d==side?Blocks.AIR:Blocks.STONE).defaultBlockState());
        }
        List<ItemStack> cargo(){var result=new ArrayList<ItemStack>();for(var b:List.of(barrel(home),barrel(field)))for(int i=0;i<b.getContainerSize();i++)result.add(b.getItem(i).copy());return result;}
        void equalCargo(List<ItemStack> saved){h.assertTrue(ItemStack.listMatches(saved,cargo()),"a passenger trip touched a barrel inventory");}
        @Override public void close(){for(var at:List.of(home,field))if(barrel(at)!=null)barrel(at).clearContent();for(var e:original.entrySet())l.setBlockAndUpdate(e.getKey(),e.getValue());for(var c:tickets)TestChunkHolds.release(l,c.x,c.z);}
    }
    // Keep the setup explicit. The service itself must never wake either station or the intervening terrain.
    static void withTrackedLine(GameTestHelper h,int distance,Consumer<Line> scenario){
        var f=new Line(h,distance);var chunks=new HashSet<ChunkPos>();
        for(var at:List.of(f.home,f.field))for(var dir:SIDES)chunks.add(new ChunkPos(at.relative(dir)));
        for(var c:chunks)if(f.tickets.add(c))TestChunkHolds.hold(f.l,c.x,c.z);
        h.startSequence().thenWaitUntil(()->{
            for(var c:chunks)h.assertTrue(f.l.areEntitiesLoaded(c.toLong())&&f.l.getChunkSource().getChunkNow(c.x,c.z)!=null,"waiting for station entity data");
        }).thenExecute(()->{try(f){scenario.accept(f);}});
    }
    static void holdBy(ServerPlayer p, BlockPos at){
        p.setPos(at.getX()+.5,at.getY(),at.getZ()+1.5);p.setShiftKeyDown(true);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.PAPER,3));
    }
    static boolean click(ServerPlayer p,BlockPos at,InteractionHand hand,boolean denied){
        var event=new PlayerInteractEvent.RightClickBlock(p,hand,at,new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false));
        if(denied)event.setUseBlock(TriState.FALSE);
        NeoForge.EVENT_BUS.post(event);
        return event.isCanceled();
    }
    static void refused(Line f, ServerPlayer p, String why, Runnable op){
        Vec3 before=p.position();var hand=p.getMainHandItem().copy();var cargo=f.cargo();
        var state=Copperline.data(p).copy();boolean wasStamped=Copperline.has(p,PASSAGE);
        op.run();
        f.h.assertTrue(p.position().equals(before),why+" moved the player");
        f.h.assertTrue(ItemStack.matches(p.getMainHandItem(),hand),why+" charged fare");
        f.h.assertTrue(Copperline.data(p).equals(state)&&wasStamped==Copperline.has(p,PASSAGE),why+" changed the journal or the passenger advancement");
        f.equalCargo(cargo);
    }
    static void ride(GameTestHelper h,ServerPlayer p,BlockPos expected,int remaining){
        h.assertTrue(p.position().distanceToSqr(Vec3.atBottomCenterOf(expected))<0.00001,"player did not arrive centered on the prepared landing: "+p.position());
        h.assertTrue(p.getMainHandItem().is(Items.PAPER)&&p.getMainHandItem().getCount()==remaining,"wrong survival fare");
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void oldFreightKeeperCanRideBothWays(GameTestHelper h){
        withTrackedLine(h,128,f->{
            holdBy(f.p,f.home);
            refused(f,f.p,"before first cargo",()->Copperline.inspect(f.p,f.home,InteractionHand.MAIN_HAND));
            f.send(f.home);
            holdBy(f.p,f.home);
            refused(f,f.p,"outbound only",()->Copperline.inspect(f.p,f.home,InteractionHand.MAIN_HAND));
            f.send(f.field);
            h.assertTrue(Copperline.has(f.p,Copperline.RETURN_FREIGHT),"original return stamp not earned");
            // Reconstruct the pre-passenger shape from actual freight state and reload the real advancement from disk.
            var serialized=f.p.saveWithoutId(new CompoundTag()); f.p.getAdvancements().save();
            var p=CopperlineGameTests.actor(f.l,f.profile);p.load(serialized);p.getAdvancements().reload(f.l.getServer().getAdvancements());
            var data=Copperline.data(p);
            h.assertTrue(!data.contains("rides")&&!Copperline.has(p,PASSAGE)&&Copperline.has(p,Copperline.RETURN_FREIGHT),"old keeper precondition failed");
            var previousCargo=f.cargo();int freightTrips=data.getInt("trips");
            f.onlyLanding(f.field,Direction.WEST);f.onlyLanding(f.home,Direction.EAST);
            holdBy(p,f.home);p.setYRot(19f);p.setXRot(11f);p.setDeltaMovement(.25,-1,.125);p.fallDistance=14;
            Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND);
            ride(h,p,f.field.west(),2);
            h.assertTrue(Copperline.has(p,PASSAGE)&&data.getInt("rides")==1&&data.getLong("lastPassengerSite")==f.field.asLong(),"no first passenger receipt");
            h.assertTrue(Math.abs(p.getYRot()-19)<.01 && Math.abs(p.getXRot()-11)<.01 && p.fallDistance==0 && p.getDeltaMovement().lengthSqr()<.0001,"arrival changed view or retained fall momentum");
            f.equalCargo(previousCargo);
            p.setShiftKeyDown(true);click(p,f.field,InteractionHand.MAIN_HAND,false); // No setPos or entity transfer between legs.
            ride(h,p,f.home.east(),1);f.equalCargo(previousCargo);
            h.assertTrue(data.getInt("rides")==2&&data.getLong("lastPassengerSite")==f.home.asLong()&&data.getInt("trips")==freightTrips,"passenger and freight counters or return receipt incorrect");
            h.succeed();
        });
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void failedTicketLeavesKeeperFareAndCargoInPlace(GameTestHelper h){
        withTrackedLine(h,192,f->{
            var p=f.p;f.stamp();holdBy(p,f.home);
            var d=Copperline.data(p);
            p.setShiftKeyDown(false);refused(f,p,"ordinary use",()->click(p,f.home,InteractionHand.MAIN_HAND,false));p.setShiftKeyDown(true);
            p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.PAPER));
            refused(f,p,"off-hand use",()->click(p,f.home,InteractionHand.OFF_HAND,false));
            h.assertTrue(p.getOffhandItem().getCount()==1,"off-hand paper was consumed");
            refused(f,p,"denied click",()->click(p,f.home,InteractionHand.MAIN_HAND,true));
            var stranger=CopperlineGameTests.actor(f.l,new GameProfile(UUID.randomUUID(),"OtherRider"));
            // Even a player who already earned the stamp cannot use a copied address or someone else's barrel.
            Copperline.data(stranger).merge(d.copy());Copperline.record(stranger,Copperline.RETURN_FREIGHT);holdBy(stranger,f.home);
            refused(f,stranger,"another keeper's departure",()->Copperline.inspect(stranger,f.home,InteractionHand.MAIN_HAND));
            var owner=f.barrel(f.field).getPersistentData();owner.putUUID(Copperline.OWNER,stranger.getUUID());
            refused(f,p,"another keeper's receiver",()->Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND));owner.putUUID(Copperline.OWNER,p.getUUID());
            var receivingBarrel=f.barrel(f.field);
            var original=receivingBarrel.saveCustomOnly(f.l.registryAccess());var locked=original.copy();
            new LockCode("Private station key").addToTag(locked);receivingBarrel.loadCustomOnly(locked,f.l.registryAccess());
            h.assertTrue(!receivingBarrel.canOpen(p),"control barrel must actually be locked");
            refused(f,p,"locked receiver",()->Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND));
            receivingBarrel.loadCustomOnly(original,f.l.registryAccess());h.assertTrue(receivingBarrel.canOpen(p),"could not unlock control barrel");
            d.putBoolean("attuned",false);refused(f,p,"released or detuned route",()->Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND));d.putBoolean("attuned",true);
            var rod=f.l.getBlockState(f.field.above());f.set(f.field.above(),Blocks.AIR.defaultBlockState());
            refused(f,p,"missing receiver rod",()->Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND));f.set(f.field.above(),rod);
            f.onlyLanding(f.field,null);
            refused(f,p,"all four standing spaces blocked at head height",()->Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND));
            f.onlyLanding(f.field,Direction.EAST);
            // GameTest tracks entities in the template's own chunk. A synchronously fetched far chunk
            // can have block data before entity tracking starts, so use the near stop as receiver here.
            f.onlyLanding(f.home,Direction.EAST);holdBy(p,f.field);
            var place=Vec3.atBottomCenterOf(f.home.east());var occupant=new ArmorStand(f.l,place.x,place.y,place.z);
            h.assertTrue(f.l.addFreshEntity(occupant),"control armor stand could not enter the level");
            try {
                h.assertTrue(f.l.getEntities(p,occupant.getBoundingBox(),e->e==occupant).contains(occupant),"control armor stand must be visible to the collision query");
                refused(f,p,"only landing occupied",()->Copperline.inspect(p,f.field,InteractionHand.MAIN_HAND));
            }
            finally {occupant.discard();}
            holdBy(p,f.home);
            f.set(f.field.east().below(),Blocks.MAGMA_BLOCK.defaultBlockState());
            refused(f,p,"only floor is burning magma",()->Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND));
            f.set(f.field.east().below(),Blocks.STONE.defaultBlockState());f.set(f.field.east(),Blocks.WATER.defaultBlockState());
            refused(f,p,"only landing contains water",()->Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND));
            var unknown=new BlockPos(12_897_440,f.home.getY(),-13_477_872);var chunk=new ChunkPos(unknown);
            var source=f.l.getChunkSource();
            h.assertTrue(!source.hasChunk(chunk.x,chunk.z)&&source.chunkMap.read(chunk).join().isEmpty(),"unavailable control already exists");
            d.putLong(Copperline.FIELD,unknown.asLong());
            refused(f,p,"unloaded receiver",()->Copperline.inspect(p,f.home,InteractionHand.MAIN_HAND));
            h.runAfterDelay(20,()->{
                h.assertTrue(!source.hasChunk(chunk.x,chunk.z)&&source.getChunkNow(chunk.x,chunk.z)==null&&source.chunkMap.read(chunk).join().isEmpty(),
                    "attempt to ride created or loaded the missing chunk");
                h.succeed();
            });
        });
    }
    @GameTest(template="test_room",timeoutTicks=120)
    public static void receiverWithoutIndexedEntitiesCannotIssueTicket(GameTestHelper h){
        try(var f=new Line(h,2048)){
            f.stamp();f.onlyLanding(f.field,Direction.EAST);holdBy(f.p,f.home);
            var at=f.field.east();var c=new ChunkPos(at);
            h.assertTrue(f.l.getChunkSource().getChunkNow(c.x,c.z)!=null&&!f.l.areEntitiesLoaded(c.toLong()),
                    "negative control needs a block-loaded chunk with pending entity data");
            // Freshly spawned entities can be queryable even while saved entities are still loading.
            // Leave the square physically clear: only the missing world data should refuse this ride.
            var body=f.p.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(at));
            h.assertTrue(f.l.noCollision(f.p,body) && f.l.getEntities(f.p,body,e->e.isAlive()&&!e.isSpectator()).isEmpty(),
                    "negative control must have an apparently clear platform");
            refused(f,f.p,"receiver's entity data still pending",()->Copperline.inspect(f.p,f.home,InteractionHand.MAIN_HAND));
        }
        h.succeed();
    }
}
