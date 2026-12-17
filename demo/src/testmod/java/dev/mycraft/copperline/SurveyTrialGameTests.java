package dev.mycraft.copperline;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Native templates, redstone ticks and server-owned encounters; no puzzle/defeat flags are injected. */
@GameTestHolder("mycraft")
@PrefixGameTestTemplate(false)
public final class SurveyTrialGameTests {
    private static final String[] NAMES={"tide_pump","relay_archive","lost_foundry"};
    private static final BlockPos TEMPLATE_SEAL=new BlockPos(35,3,14);

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=1600)
    public static void authoredReceiversAndButtonsWorkInEveryNativeRotation(GameTestHelper h) {
        var scope=new Scope(h,32768);
        var origin=scope.origin;
        scope.cover(origin.offset(-42,-1,-42),origin.offset(42,14,42));
        var inspector=scope.actor("RelayInspector",false);
        var current=new Room[1];
        var sequence=h.startSequence().thenWaitUntil(scope::ready);
        sequence.thenExecute(()->parserRejectsUnsafeDefinitions(h,template(h,NAMES[0])));
        for(var name:NAMES)for(var rotation:Rotation.values()) {
            sequence.thenExecute(()->{
                if(current[0]!=null)current[0].erase();
                var room=new Room(scope,name,origin,rotation);current[0]=room;room.place();
                var vault=room.vault();var definition=vault.definition();
                h.assertTrue(vault.rotation()==rotation,"seal lost native rotation in "+name+" / "+rotation);
                h.assertTrue(vault.getBlockState().getValue(SurveyVault.FACING)==rotation.rotate(Direction.NORTH),
                    "seal facing and schematic frame disagree");
                h.assertTrue(definition.guards()>=4&&definition.guards()<=12,"authored roster is missing or unbounded");
                h.assertTrue(vault.bounds().contains(Vec3.atCenterOf(room.at(definition.outlet()))),"rotated outlet left room");
                for(var input:definition.inputs()) {
                    h.assertTrue(!scope.level.hasNeighborSignal(room.at(input.offset())),"fresh receiver is already powered");
                    room.useInput(inspector,input.id());
                    h.assertTrue(scope.level.hasNeighborSignal(room.at(input.offset())),
                        name+" / "+rotation+" control does not power its real support: "+input.id());
                    for(var lamp:definition.indicators())if(lamp.signal().equals(input.id()))
                        h.assertTrue(scope.level.getBlockState(room.at(lamp.offset())).getValue(RedstoneLampBlock.LIT),
                            "native lamp is not connected to "+input.id());
                    if(scope.level.getBlockState(room.control(input.id())).is(Blocks.LEVER))room.useInput(inspector,input.id());
                }
                h.assertTrue(room.record()==null,"an unregistered inspection actor started an encounter");
            }).thenIdle(25).thenExecute(()->{
                var room=current[0];
                for(var input:room.definition().inputs()) {
                    h.assertTrue(!scope.level.hasNeighborSignal(room.at(input.offset())),
                        "native button release/lever off failed in "+room.name+" / "+room.rotation+": "+input.id());
                    for(var lamp:room.definition().indicators())if(lamp.signal().equals(input.id()))
                        h.assertTrue(!scope.level.getBlockState(room.at(lamp.offset())).getValue(RedstoneLampBlock.LIT),
                            "native input lamp stayed on after source released");
                }
            });
        }
        sequence.thenSucceed();
    }

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=1400)
    public static void sequenceEdgesAndTheFoundryClockSurviveReloadAndRetreat(GameTestHelper h) {
        var scope=new Scope(h,98304);
        var archive=new Room(scope,"relay_archive",scope.origin,Rotation.CLOCKWISE_90);
        var foundry=new Room(scope,"lost_foundry",scope.origin.offset(128,0,0),Rotation.COUNTERCLOCKWISE_90);
        archive.cover();foundry.cover();
        var player=scope.actor("SignalRestorer",true);
        int[] paused={0};
        h.startSequence().thenWaitUntil(scope::ready).thenExecute(()->{
            archive.place();foundry.place();archive.enter(player);
        }).thenWaitUntil(()->archive.assertStarted()).thenExecute(()->{
            archive.useInput(player,"index");
        }).thenIdle(6).thenExecute(()->{
            h.assertTrue(archive.counter("catalogued")==0&&!archive.flag("Solved"),"wrong first button advanced the catalogue");
        }).thenIdle(20).thenExecute(()->archive.useInput(player,"read")).thenIdle(6).thenExecute(()->{
            h.assertTrue(archive.counter("catalogued")==1,"READ did not begin the sequence");
        }).thenIdle(20).thenExecute(()->archive.useInput(player,"index")).thenIdle(6).thenExecute(()->{
            h.assertTrue(archive.counter("catalogued")==2,"INDEX did not follow READ");
            h.assertTrue(scope.level.getBlockState(archive.control("index")).getValue(BlockStateProperties.POWERED),
                "reload fixture missed the held button interval");
            archive.roundTrip();
        }).thenIdle(6).thenExecute(()->{
            h.assertTrue(archive.counter("catalogued")==2&&!archive.flag("Solved"),
                "a held second button became a new rising edge after block-entity/ledger reload");
        }).thenIdle(20).thenExecute(()->archive.useInput(player,"seal")).thenWaitUntil(()->{
            h.assertTrue(archive.flag("Solved"),"the native READ / INDEX / SEAL sequence did not solve");
        }).thenExecute(()->{
            h.assertTrue(!archive.flag("Won")&&!archive.record().claimed,"solving controls bypassed the finite guardians");
            archive.assertGateClosed();
            foundry.enter(player);
        }).thenWaitUntil(foundry::assertStarted).thenExecute(()->foundry.useInput(player,"draft"))
        .thenIdle(25).thenExecute(()->{
            h.assertTrue(!foundry.flag("Solved"),"the three-second draft completed in under thirty ticks");
            paused[0]=foundry.counter("heated");
            h.assertTrue(paused[0]>0&&paused[0]<60,"native powered draft did not accumulate bounded time");
            scope.retreat(player);
        }).thenIdle(80).thenExecute(()->{
            h.assertTrue(foundry.counter("heated")==paused[0]&&!foundry.flag("Solved"),
                "an empty room advanced its held draft during retreat");
            foundry.roundTrip();
            h.assertTrue(foundry.counter("heated")==paused[0],"loaded draft time was lost on serialization");
            foundry.enter(player);
        }).thenIdle(20).thenExecute(()->{
            h.assertTrue(!foundry.flag("Solved"),"the resumed draft counted the absent player's eighty ticks");
        }).thenWaitUntil(()->{
            h.assertTrue(foundry.flag("Solved"),"a resumed native draft never reached sixty active loaded ticks");
        }).thenExecute(()->{
            h.assertTrue(foundry.counter("heated")==60,"the delay escaped its authored bound");
            foundry.useInput(player,"draft");
        }).thenIdle(10).thenExecute(()->{
            h.assertTrue(foundry.flag("Solved"),"the completed heat latch was lost when the lever switched off");
            foundry.assertGateClosed();
        }).thenSucceed();
    }

    @GameTest(template="test_room",batch="world_starts",timeoutTicks=1400)
    public static void warningsBlockedAnchorsAndFiniteWavesLeadToOneExplicitSharedCache(GameTestHelper h) {
        var scope=new Scope(h,131072);
        var room=new Room(scope,"tide_pump",scope.origin,Rotation.CLOCKWISE_180);room.cover();
        var first=scope.actor("FirstRestorer",true);
        var second=scope.actor("LaterRestorer",true);
        var replaced=new LinkedHashMap<BlockPos,BlockState>();
        var preserved=new BlockPos[1];
        h.startSequence().thenWaitUntil(scope::ready).thenExecute(()->{
            h.assertTrue(scope.level.getDifficulty()!=Difficulty.PEACEFUL,"finite-wave fixture requires hostile difficulty");
            room.place();
            var anchor=room.at(room.definition().waves().getFirst().guards().getFirst().offset());
            for(var pos:BlockPos.betweenClosed(anchor.offset(-2,-1,-2),anchor.offset(2,3,2))) {
                var key=pos.immutable();replaced.put(key,scope.level.getBlockState(key));
                scope.level.setBlock(key,Blocks.STONE.defaultBlockState(),Block.UPDATE_CLIENTS);
            }
            preserved[0]=room.at(room.definition().gate().max());
            scope.level.setBlockAndUpdate(preserved[0],Blocks.COBBLESTONE.defaultBlockState());
            room.enter(first);
        }).thenWaitUntil(room::assertStarted).thenExecute(()->{
            h.assertTrue(room.record().issued==0&&room.record().fallen==0,"guardians appeared before their entry warning");
            h.assertTrue(room.record().trial.getInt("Warning")>0,"entry has no warning period");
        }).thenIdle(25).thenExecute(()->{
            h.assertTrue(room.record().issued==0,"the forty-tick entry warning was shortened");
        }).thenWaitUntil(()->{
            h.assertTrue(room.record().issued==2,"blocked anchor did not leave exactly the other first-wave guardian issued");
        }).thenExecute(()->{
            h.assertTrue(room.record().fallen==0&&room.record().roster==15,"blocked guardian was marked defeated or roster changed");
            room.useInput(first,"intake");room.useInput(first,"return");
            room.guard(1).kill();
        }).thenWaitUntil(()->{
            h.assertTrue(room.flag("Solved")&&room.record().fallen==2,"native valves or first guardian defeat did not persist");
        }).thenExecute(()->{
            h.assertTrue(room.record().trial.getInt("Wave")==0&&!room.flag("Won"),"missing guardian was skipped to advance a wave");
            replaced.forEach((pos,state)->scope.level.setBlockAndUpdate(pos,state));
            room.roundTrip();
        }).thenWaitUntil(()->{
            h.assertTrue((room.record().issued&1)!=0&&room.guard(0)!=null,"clearing a marked approach did not recover its guardian");
        }).thenExecute(()->{
            h.assertTrue(room.guard(1)==null&&room.record().fallen==2,"a defeated first-wave guardian returned after reload");
            room.guard(0).kill();
        }).thenWaitUntil(()->{
            h.assertTrue(room.record().trial.getInt("Wave")==1,"the restored works never started the final warning");
        }).thenExecute(()->{
            h.assertTrue((room.record().issued&12)==0&&room.record().trial.getInt("Warning")>0,
                "the final formation appeared without its warning");
        }).thenIdle(25).thenExecute(()->{
            h.assertTrue((room.record().issued&12)==0,"the final forty-tick warning was shortened");
        }).thenWaitUntil(()->{
            h.assertTrue((room.record().issued&12)==12,"final finite formation did not appear");
        }).thenExecute(()->{
            room.guard(2).kill();room.guard(3).kill();
        }).thenWaitUntil(()->h.assertTrue(room.flag("Won"),"all guardians fell but the site never became conquered"))
        .thenExecute(()->{
            h.assertTrue(!room.record().claimed&&scope.level.getBlockState(room.seal).is(ExpeditionContent.VAULT.get()),
                "victory automatically claimed or replaced the cache seal");
            h.assertTrue(room.record().fallen==15&&room.record().issued==15,"victory lost finite roster accounting");
            for(var local:BlockPos.betweenClosed(room.definition().gate().min(),room.definition().gate().max())) {
                var pos=room.at(local);
                h.assertTrue(pos.equals(preserved[0])?scope.level.getBlockState(pos).is(Blocks.COBBLESTONE):scope.level.getBlockState(pos).isAir(),
                    "victory removed a player replacement or left authored bars shut");
            }
            h.assertTrue(scope.level.getBlockState(room.at(room.definition().outlet())).is(Blocks.REDSTONE_BLOCK),
                "victory did not energize the reserved native outlet");
            scope.level.setBlockAndUpdate(room.at(room.definition().outlet()),Blocks.CHISELED_COPPER.defaultBlockState());
            scope.level.setBlockAndUpdate(room.at(room.definition().gate().min()),Blocks.IRON_BARS.defaultBlockState());
        }).thenIdle(15).thenExecute(()->{
            h.assertTrue(scope.level.getBlockState(room.at(room.definition().outlet())).is(Blocks.CHISELED_COPPER),
                "a conquered site's next tick minted a replacement redstone output");
            h.assertTrue(scope.level.getBlockState(room.at(room.definition().gate().min())).is(Blocks.IRON_BARS),
                "a conquered site erased newly rebuilt bars");
            scope.level.destroyBlock(room.at(room.definition().gate().min()),false);
            room.useSeal(first);
            h.assertTrue(scope.level.getBlockEntity(room.seal) instanceof BarrelBlockEntity,"explicit use did not release the cache");
            var barrel=(BarrelBlockEntity)scope.level.getBlockEntity(room.seal);
            h.assertTrue(room.record().claimed,"the released cache lost its durable claim");
            if(SurveyVault.lootr()) {
                // Lootr rolls a share per player from the table the barrel keeps.
                h.assertTrue(SurveyVault.CACHE.equals(barrel.getLootTable()),"the Lootr cache lost its loot table");
            } else {
                h.assertTrue(barrel.getLootTable()==null,"cache was left as a lazy loot table");
                int count=0;for(int slot=0;slot<barrel.getContainerSize();slot++)count+=barrel.getItem(slot).getCount();
                h.assertTrue(count>0,"the native shared cache produced no useful supplies");
            }
            barrel.clearContent();
            var saved=SurveyVault.Ledger.load(SurveyVault.Ledger.of(scope.level).save(new CompoundTag(),scope.level.registryAccess()),scope.level.registryAccess());
            h.assertTrue(saved.sites.get(room.seal.asLong()).claimed&&saved.sites.get(room.seal.asLong()).trial.getBoolean("Won"),
                "victory and claim did not survive ledger serialization");
            // Replacing the authored seal is not a new site; a later visitor must not mint another cache.
            scope.level.setBlockAndUpdate(room.seal,ExpeditionContent.VAULT.get().defaultBlockState()
                .setValue(SurveyVault.FACING,room.rotation.rotate(Direction.NORTH)));
            room.vault().configure(room.source);
            room.useSeal(second);
        }).thenIdle(50).thenExecute(()->{
            h.assertTrue(scope.level.getBlockState(room.seal).is(ExpeditionContent.VAULT.get())&&room.record().claimed,
                "a later visitor replayed the claimed cache");
            for(int slot=0;slot<4;slot++)h.assertTrue(room.guard(slot)==null,"a conquered guardian respawned");
            h.assertTrue(!Copperline.has(second,DungeonProgress.CONQUERED),"a later cache visitor received unearned conquest credit");
        }).thenSucceed();
    }

    private static StructureTemplate template(GameTestHelper h,String name) {
        return h.getLevel().getStructureManager().get(Copperline.id("expedition/v1/"+name)).orElseThrow();
    }
    private static void parserRejectsUnsafeDefinitions(GameTestHelper h,StructureTemplate template) {
        var blocks=template.filterBlocks(BlockPos.ZERO,new StructurePlaceSettings(),ExpeditionContent.VAULT.get());
        h.assertTrue(blocks.size()==1&&blocks.getFirst().nbt()!=null,"authored template lost its schematic block entity");
        var original=JsonParser.parseString(blocks.getFirst().nbt().getString("Schematic")).getAsJsonObject();
        var missing=original.deepCopy();missing.getAsJsonArray("nodes").get(0).getAsJsonObject().add("inputs",strings("absent"));
        rejected(h,missing,"unknown reference");
        var cyclic=original.deepCopy();var nodes=new JsonArray();
        for(var pair:List.of(new String[]{"loop_a","loop_b"},new String[]{"loop_b","loop_a"})) {
            var node=new JsonObject();node.addProperty("id",pair[0]);node.addProperty("op","and");node.add("inputs",strings(pair[1]));nodes.add(node);
        }
        cyclic.add("nodes",nodes);cyclic.addProperty("solution","loop_a");rejected(h,cyclic,"cyclic graph");
        var bounds=original.deepCopy();bounds.getAsJsonArray("bounds").set(0,new JsonPrimitive(64));rejected(h,bounds,"reversed bounds");
        for(Number bad:List.of(0.5,4294967296L)) {
            var numeric=original.deepCopy();numeric.getAsJsonArray("inputs").get(0).getAsJsonObject().getAsJsonArray("offset").set(0,new JsonPrimitive(bad));
            rejected(h,numeric,"fractional or wrapped coordinate "+bad);
        }
        var mob=original.deepCopy();mob.getAsJsonArray("waves").get(0).getAsJsonObject().getAsJsonArray("guards").get(0)
            .getAsJsonObject().addProperty("mob","minecraft:creeper");rejected(h,mob,"unsupported destructive guardian");
        // Operators not used by the three native fixtures still have a small explicit truth/edge contract.
        var logic=original.deepCopy();
        logic.add("nodes",JsonParser.parseString("""
            [{"id":"either","op":"or","inputs":["intake","return"]},
             {"id":"quiet","op":"not","inputs":["either"]},
             {"id":"different","op":"xor","inputs":["intake","return"]},
             {"id":"remembered","op":"toggle","inputs":["intake"]},
             {"id":"latched","op":"latch","inputs":["return"]}]
            """).getAsJsonArray());
        logic.addProperty("solution","latched");logic.add("indicators",new JsonArray());
        var definition=SurveySignals.read(logic.toString());var state=new CompoundTag();
        var initial=SurveySignals.evaluate(definition,Set.of(),state,5);
        h.assertTrue(initial.get("quiet")&&!initial.get("either")&&!initial.get("different"),"zero-input Boolean truth table failed");
        var one=SurveySignals.evaluate(definition,Set.of("intake"),state,5);
        h.assertTrue(one.get("either")&&!one.get("quiet")&&one.get("different")&&one.get("remembered"),"single rising edge truth table failed");
        state=state.copy();var held=SurveySignals.evaluate(definition,Set.of("intake"),state,5);
        h.assertTrue(held.get("remembered"),"serialized held input toggled a second time");
        var both=SurveySignals.evaluate(definition,Set.of("intake","return"),state,5);
        h.assertTrue(!both.get("different")&&both.get("latched"),"two-input XOR or latch failed");
        var released=SurveySignals.evaluate(definition,Set.of(),state,5);
        h.assertTrue(released.get("quiet")&&released.get("latched")&&released.get("remembered"),"release lost permanent circuit memory");
        var again=SurveySignals.evaluate(definition,Set.of("intake"),state,5);
        h.assertTrue(!again.get("remembered")&&again.get("latched"),"a second genuine edge did not toggle independently of latch");
    }
    private static JsonArray strings(String... values) { var result=new JsonArray();for(var value:values)result.add(value);return result; }
    private static void rejected(GameTestHelper h,JsonObject json,String label) {
        try { SurveySignals.read(json.toString()); }
        catch(IllegalArgumentException expected) { return; }
        h.fail("schematic parser admitted "+label);
    }

    static final class Room {
        final Scope scope;
        final String name,source;
        final BlockPos origin,seal;
        final Rotation rotation;
        final StructureTemplate template;
        final StructurePlaceSettings settings;
        final BoundingBox box;
        Room(Scope scope,String name,BlockPos origin,Rotation rotation) {
            this(scope,name,origin,rotation,template(scope.h,name),TEMPLATE_SEAL);
        }
        Room(Scope scope,String name,BlockPos origin,Rotation rotation,StructureTemplate room,BlockPos localSeal) {
            this.scope=scope;this.name=name;this.origin=origin;this.rotation=rotation;
            template=room;settings=new StructurePlaceSettings().setRotation(rotation).setIgnoreEntities(true);
            box=template.getBoundingBox(settings,origin);seal=origin.offset(localSeal.rotate(rotation));
            source=template.filterBlocks(BlockPos.ZERO,new StructurePlaceSettings(),ExpeditionContent.VAULT.get()).getFirst().nbt().getString("Schematic");
            scope.rooms.add(this);
        }
        void cover() { scope.cover(new BlockPos(box.minX()-2,box.minY(),box.minZ()-2),new BlockPos(box.maxX()+2,box.maxY(),box.maxZ()+2)); }
        void place() {
            erase();
            scope.h.assertTrue(template.placeInWorld(scope.level,origin,origin,settings,RandomSource.create(716492),Block.UPDATE_CLIENTS),
                "native structure placement failed: "+name+" / "+rotation);
            scope.h.assertTrue(vault().configured()&&vault().definition()!=null,"authored schematic rejected: "+vault().problem());
            scope.h.assertTrue(vault().definition().json().equals(source),"native placement changed embedded schematic");
        }
        void erase() {
            var host=scope.level.getEntity(DungeonArena.hostId(scope.level,seal));if(host!=null)host.discard();
            for(int slot=0;slot<12;slot++){var guard=guard(slot);if(guard!=null)guard.discard();}
            SurveyVault.Ledger.of(scope.level).sites.remove(seal.asLong());
            for(var pos:BlockPos.betweenClosed(new BlockPos(box.minX(),box.minY(),box.minZ()),new BlockPos(box.maxX(),box.maxY(),box.maxZ())))
                if(!scope.level.getBlockState(pos).isAir())scope.level.setBlock(pos,Blocks.AIR.defaultBlockState(),Block.UPDATE_CLIENTS);
        }
        SurveyVaultEntity vault() { return (SurveyVaultEntity)scope.level.getBlockEntity(seal); }
        SurveySignals.Definition definition() { return SurveySignals.read(source); }
        BlockPos at(BlockPos local) { return seal.offset(local.rotate(rotation)); }
        SurveyVault.Encounter record() { return SurveyVault.Ledger.of(scope.level).sites.get(seal.asLong()); }
        boolean flag(String key) { return record()!=null&&record().trial.getBoolean(key); }
        int counter(String key) { return record().trial.getCompound("Circuit").getCompound("Counters").getInt(key); }
        Mob guard(int slot) { var entity=scope.level.getEntity(SurveyVault.guardId(scope.level,seal,slot));return entity instanceof Mob mob?mob:null; }
        void assertStarted() { scope.h.assertTrue(flag("Started"),"player inside the actual entry volume did not start "+name); }
        void enter(ServerPlayer player) {
            var trigger=definition().trigger().at(seal,rotation);
            player.setPos((trigger.minX+trigger.maxX)/2,trigger.minY,(trigger.minZ+trigger.maxZ)/2);
            scope.h.assertTrue(SurveyVaultEntity.fullyInside(trigger,player.getBoundingBox()),"fixture actor is not fully inside trigger");
        }
        BlockPos control(String inputId) {
            var source=definition().inputs().stream().filter(input->input.id().equals(inputId)).findFirst().orElseThrow();
            var support=at(source.offset());
            for(var direction:Direction.values()) {
                var pos=support.relative(direction);var block=scope.level.getBlockState(pos).getBlock();
                if(block instanceof LeverBlock||block instanceof ButtonBlock)return pos;
            }
            throw new AssertionError("receiver has no adjacent native control: "+inputId);
        }
        void useInput(ServerPlayer player,String id) { use(player,control(id)); }
        void useSeal(ServerPlayer player) { use(player,seal); }
        void use(ServerPlayer player,BlockPos target) {
            var state=scope.level.getBlockState(target);
            var aim=state.getShape(scope.level,target).bounds().getCenter().add(Vec3.atLowerCornerOf(target));
            BlockHitResult hit=null;
            for(int y=target.getY()-1;y<=target.getY()&&hit==null;y++)
                for(int dx=-2;dx<=2&&hit==null;dx++)for(int dz=-2;dz<=2&&hit==null;dz++) {
                    if(dx==0&&dz==0)continue;
                    var feet=new BlockPos(target.getX()+dx,y,target.getZ()+dz);
                    if(!scope.level.getBlockState(feet.below()).isFaceSturdy(scope.level,feet.below(),Direction.UP))continue;
                    player.setPos(feet.getX()+.5,feet.getY(),feet.getZ()+.5);
                    if(!scope.level.noCollision(player,player.getBoundingBox()))continue;
                    var candidate=scope.level.clip(new ClipContext(player.getEyePosition(),aim,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
                    if(candidate.getType()==HitResult.Type.BLOCK&&candidate.getBlockPos().equals(target)
                        &&player.canInteractWithBlock(target,0))hit=candidate;
                }
            scope.h.assertTrue(hit!=null,"no legal standing interaction reaches "+state+" at "+target+" in "+name);
            player.setShiftKeyDown(false);player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
            scope.h.assertTrue(state.useWithoutItem(scope.level,player,hit).consumesAction(),"native block use was not accepted");
        }
        void assertGateClosed() {
            var gate=definition().gate();
            for(var pos:BlockPos.betweenClosed(gate.min(),gate.max()))scope.h.assertTrue(scope.level.getBlockState(at(pos)).is(Blocks.IRON_BARS),
                "a puzzle alone released the guarded cache");
        }
        void roundTrip() {
            var before=record();var state=before.trial.copy();int issued=before.issued,fallen=before.fallen;
            var ledger=SurveyVault.Ledger.of(scope.level);
            var saved=SurveyVault.Ledger.load(ledger.save(new CompoundTag(),scope.level.registryAccess()),scope.level.registryAccess());
            var restored=saved.sites.get(seal.asLong());
            scope.h.assertTrue(restored!=null&&restored.issued==issued&&restored.fallen==fallen&&restored.trial.equals(state),
                "ledger serialization changed the encounter's actual state");
            ledger.sites.put(seal.asLong(),restored);ledger.setDirty();
            var block=scope.level.getBlockState(seal);
            var tag=vault().saveWithFullMetadata(scope.level.registryAccess());
            var entity=BlockEntity.loadStatic(seal,block,tag,scope.level.registryAccess());
            scope.h.assertTrue(entity instanceof SurveyVaultEntity,"native block-entity deserialization lost survey seal type");
            scope.level.removeBlockEntity(seal);scope.level.setBlockEntity(entity);
            scope.h.assertTrue(vault().definition()!=null&&vault().definition().json().equals(source)&&vault().rotation()==rotation,
                "native block-entity reload lost the schematic or orientation");
        }
    }

    /** Own only tickets and fixture entities introduced here, including the failure/rerun paths. */
    static final class Scope {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos origin;
        final Set<ChunkPos> covered=new LinkedHashSet<>(),owned=new LinkedHashSet<>();
        final List<Room> rooms=new ArrayList<>();
        final List<ServerPlayer> players=new ArrayList<>();
        final List<EmbeddedChannel> channels=new ArrayList<>();
        boolean closed;
        Scope(GameTestHelper h,int offset) {
            this.h=h;level=h.getLevel();var at=h.absolutePos(BlockPos.ZERO);
            origin=new BlockPos((at.getX()&~15)+offset,192,(at.getZ()&~15)+offset);
            h.testInfo.addListener(new GameTestListener(){
                @Override public void testStructureLoaded(GameTestInfo info){}
                @Override public void testPassed(GameTestInfo info,GameTestRunner runner){close();}
                @Override public void testFailed(GameTestInfo info,GameTestRunner runner){close();}
                @Override public void testAddedForRerun(GameTestInfo previous,GameTestInfo next,GameTestRunner runner){close();}
            });
        }
        void cover(BlockPos min,BlockPos max) {
            var a=new ChunkPos(min);var b=new ChunkPos(max);
            for(int x=a.x;x<=b.x;x++)for(int z=a.z;z<=b.z;z++) {
                var chunk=new ChunkPos(x,z);if(!covered.add(chunk))continue;
                if(owned.add(chunk))TestChunkHolds.hold(level,x,z);
                level.getChunk(x,z);
            }
            h.assertTrue(covered.size()<=64,"trial fixture exceeded its bounded remote chunk budget");
        }
        void ready() {
            for(var chunk:covered) {
                boolean entities=level.areEntitiesLoaded(chunk.toLong()),ticking=level.getChunkSource().isPositionTicking(chunk.toLong());
                h.assertTrue(entities&&ticking,"waiting for trial chunk "+chunk+": entitiesLoaded="+entities+", ticking="+ticking);
            }
        }
        ServerPlayer actor(String name,boolean registered) {
            var player=CopperlineGameTests.actor(level,new GameProfile(UUID.randomUUID(),name));
            // Join listeners (including Curios) send their normal negotiated payloads. Use NeoForge's
            // native local-test setup, keeping the real packet listener and join events intact.
            var wire=player.connection.getConnection();
            channels.add(new EmbeddedChannel(wire));
            NetworkRegistry.configureMockConnection(wire);
            player.connection=new ServerGamePacketListenerImpl(player.server,wire,player,
                new CommonListenerCookie(player.getGameProfile(),0,ClientInformation.createDefault(),false,ConnectionType.NEOFORGE));
            player.setGameMode(GameType.SURVIVAL);player.setShiftKeyDown(false);player.setInvulnerable(true);player.setNoGravity(true);
            retreat(player);
            if(registered){players.add(player);level.addNewPlayer(player);}
            return player;
        }
        void retreat(ServerPlayer player) { player.setPos(origin.getX()-80.5,origin.getY()+30,origin.getZ()-80.5); }
        void close() {
            if(closed)return;closed=true;
            try {
                for(var player:players)level.removePlayerImmediately(player,Entity.RemovalReason.DISCARDED);
                for(var room:rooms)room.erase();
                SurveyVault.Ledger.of(level).setDirty();
            } finally {
                try {
                    for(var channel:channels)channel.finishAndReleaseAll();
                    channels.clear();
                } finally {
                    for(var chunk:owned)TestChunkHolds.release(level,chunk.x,chunk.z);
                    owned.clear();
                }
            }
        }
    }
}
