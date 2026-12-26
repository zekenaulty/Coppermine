package dev.zythis.coppermine;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.util.FakePlayer;

/** A placed schematic has one persistent encounter in SurveyVault's existing world ledger. */
public final class SurveyVaultEntity extends BlockEntity {
    private String schematic="", problem="";
    private SurveySignals.Definition definition;
    private final ServerBossEvent bar=new ServerBossEvent(Component.empty(),BossEvent.BossBarColor.BLUE,BossEvent.BossBarOverlay.PROGRESS);
    private static final int STEP=5;

    public SurveyVaultEntity(BlockPos pos,BlockState state) { super(ExpeditionContent.VAULT_ENTITY.get(),pos,state); }
    boolean configured() { return !schematic.isEmpty(); }
    SurveySignals.Definition definition() { return definition; }
    String problem() { return problem; }
    void configure(String json) {
        schematic=json;definition=null;problem="";
        if(!json.isEmpty())try { definition=SurveySignals.read(json); }
        catch(RuntimeException error) { problem=error.getMessage()==null?"Invalid schematic":error.getMessage(); }
        setChanged();
    }
    Rotation rotation() {
        return rotation(getBlockState());
    }
    static Rotation rotation(BlockState state) {
        return switch(state.getValue(SurveyVault.FACING)) {
            case EAST -> Rotation.CLOCKWISE_90; case SOUTH -> Rotation.CLOCKWISE_180;
            case WEST -> Rotation.COUNTERCLOCKWISE_90; default -> Rotation.NONE;
        };
    }
    BlockPos at(BlockPos local) { return worldPosition.offset(local.rotate(rotation())); }
    AABB bounds() { return definition.bounds().at(worldPosition,rotation()); }
    static boolean fullyInside(AABB region,AABB actor) {
        return actor.minX>=region.minX && actor.maxX<=region.maxX && actor.minY>=region.minY
            && actor.maxY<=region.maxY && actor.minZ>=region.minZ && actor.maxZ<=region.maxZ;
    }
    static void tick(Level level,BlockPos pos,BlockState state,SurveyVaultEntity vault) {
        if(level instanceof ServerLevel server && Math.floorMod(level.getGameTime()+pos.asLong(),STEP)==0)vault.advance(server);
    }
    private List<ServerPlayer> occupants(ServerLevel level) {
        var area=bounds();
        return level.players().stream().filter(p->p.isAlive()&&!p.isSpectator()&&!(p instanceof FakePlayer))
            .filter(p->DungeonRehearsal.participant(level,worldPosition,p))
            .filter(p->fullyInside(area,p.getBoundingBox())).toList();
    }
    private boolean loaded(ServerLevel level) {
        // Native power sampling can inspect a neighboring conductor and its own neighbors.
        // A ticket for a pending FULL chunk is insufficient: use only already available block data.
        var area=bounds().inflate(2);
        for(int x=Math.floorDiv((int)area.minX,16);x<=Math.floorDiv((int)area.maxX-1,16);x++)
            for(int z=Math.floorDiv((int)area.minZ,16);z<=Math.floorDiv((int)area.maxZ-1,16);z++)
                if(level.getChunkSource().getChunkNow(x,z)==null)return false;
        return true;
    }
    SurveyVault.Encounter encounter(ServerLevel level) {
        var ledger=SurveyVault.Ledger.of(level);var encounter=ledger.sites.get(worldPosition.asLong());
        if(encounter==null) {
            encounter=new SurveyVault.Encounter(definition.guards());
            encounter.trial.putBoolean("Scripted",true);
            encounter.trial.putString("Schematic",schematic);
            ledger.sites.put(worldPosition.asLong(),encounter);ledger.setDirty();
        } else if(encounter.trial.getBoolean("Scripted")) {
            String pinned=encounter.trial.getString("Schematic");
            if(!pinned.isEmpty()&&!pinned.equals(schematic))configure(pinned);
        }
        return encounter;
    }
    private void begin(ServerLevel level,SurveyVault.Encounter encounter,List<ServerPlayer> players) {
        var state=encounter.trial;if(state.getBoolean("Started")||encounter.claimed)return;
        state.putBoolean("Started",true);state.putInt("Wave",0);state.putInt("Warning",definition.waves().getFirst().delay());
        for(var player:players)participate(state,player);
        var steward=DungeonArena.steward(definition.id());
        announce(level,players,steward==null ? definition.title()+" · the ward awakens. Watch the marked approaches."
            : steward.introduction(definition,0));
        level.playSound(null,worldPosition,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,1.1f,.55f);
        SurveyVault.Ledger.of(level).setDirty();
    }
    private static boolean participate(CompoundTag state,ServerPlayer player) {
        var participants=Copperline.child(state,"Participants");var key=player.getUUID().toString();
        if(participants.getBoolean(key))return false;
        participants.putBoolean(key,true);return true;
    }
    private static boolean participated(CompoundTag state,ServerPlayer player) {
        return state.getCompound("Participants").getBoolean(player.getUUID().toString());
    }

    void advance(ServerLevel level) {
        if(isRemoved())return;
        if(DungeonRoomEdits.isExhibit(level,worldPosition)||!DungeonRehearsal.activeSeal(level,worldPosition)) { bar.removeAllPlayers();return; }
        var ledger=SurveyVault.Ledger.of(level);var encounter=ledger.sites.get(worldPosition.asLong());
        if(encounter!=null) {
            // Old shared rosters keep their original contract even if an administrator replaces their seal.
            if(!encounter.trial.getBoolean("Scripted")) { bar.removeAllPlayers();return; }
            String pinned=encounter.trial.getString("Schematic");
            if(!pinned.isEmpty()&&!pinned.equals(schematic))configure(pinned);
        }
        if(definition==null) { bar.removeAllPlayers();return; }
        var steward=DungeonArena.steward(definition.id());
        if(steward!=null && Math.floorMod(level.getGameTime()+worldPosition.asLong(),20)==0
            && level.players().stream().anyMatch(p->bounds().contains(p.position())))
            DungeonArena.attend(level,this,steward);
        var players=occupants(level);
        if(players.isEmpty()||!loaded(level)) { bar.removeAllPlayers();return; }
        for(var player:players)DungeonProgress.entered(player,worldPosition,definition.title());
        if(encounter==null||!encounter.trial.getBoolean("Started")) {
            if(steward!=null)return;
            var trigger=definition.trigger().at(worldPosition,rotation());
            if(players.stream().noneMatch(p->fullyInside(trigger,p.getBoundingBox())))return;
            encounter=encounter(level);begin(level,encounter,players);
        }
        if(encounter.claimed) { bar.removeAllPlayers();return; }
        var state=encounter.trial;
        if(!state.getBoolean("Won"))for(var player:players)if(participate(state,player))ledger.setDirty();
        var circuit=Copperline.child(state,"Circuit");var before=circuit.copy();
        var powered=new HashSet<String>();
        for(var input:definition.inputs())if(level.hasNeighborSignal(at(input.offset())))powered.add(input.id());
        var signals=SurveySignals.evaluate(definition,powered,circuit,STEP);
        boolean solved=signals.getOrDefault(definition.solution(),false);
        if(solved&&!state.getBoolean("Solved")) {
            state.putBoolean("Solved",true);
            ledger.setDirty();
            announce(level,players,"The relays answer. The inner ward is now exposed.");
            level.playSound(null,worldPosition,SoundEvents.IRON_DOOR_OPEN,SoundSource.BLOCKS,.75f,.7f);
        }
        if(!before.equals(circuit))ledger.setDirty();
        indicators(level,signals);
        for(var player:players)if(participated(state,player)) {
            if(state.getBoolean("Solved"))DungeonProgress.signal(player,worldPosition);
            if(state.getBoolean("Won"))DungeonProgress.conquered(player,worldPosition,definition.title());
        }
        if(state.getBoolean("Won")) { victoryEffects(level,encounter);show(players,definition.title()+" · secured",1,BossEvent.BossBarColor.GREEN);return; }
        if(level.getDifficulty()==Difficulty.PEACEFUL) {
            String message=steward==null?"restore the relays, then use a survey compass":"raise the lever, then show "+steward.name+" a compass";
            if (hasRuinGate()) message = state.getBoolean("Solved") ? "use a compass on the iron bars" : "restore the relays";
            show(players,definition.title()+" · "+message,solved?1:0,BossEvent.BossBarColor.BLUE);
            return;
        }
        int wave=Math.clamp(state.getInt("Wave"),0,definition.waves().size()-1);
        int mask=definition.waveMask(wave);
        if((encounter.fallen&mask)==mask) {
            if(!state.getBoolean("Solved")) {
                show(players,definition.title()+" · "+(steward==null?"guardians fallen; restore the relays":"round cleared · raise the floor lever"),.5f,BossEvent.BossBarColor.BLUE);return;
            }
            if(wave+1==definition.waves().size()) { win(level,encounter,players);return; }
            wave++;mask=definition.waveMask(wave);state.putInt("Wave",wave);
            state.putInt("Warning",definition.waves().get(wave).delay());
            announce(level,players,steward==null?"The inner ward stirs · another guardian formation is waking."
                :steward.introduction(definition,wave));
            level.playSound(null,worldPosition,SoundEvents.ANVIL_LAND,SoundSource.BLOCKS,.45f,.65f);ledger.setDirty();
        }
        int warning=state.getInt("Warning");
        if(warning>0) {
            state.putInt("Warning",Math.max(0,warning-STEP));ledger.setDirty();
            for(var guard:definition.waves().get(wave).guards()) {
                var p=at(guard.offset());level.sendParticles(ParticleTypes.WAX_ON,p.getX()+.5,p.getY()+.2,p.getZ()+.5,2,.3,.1,.3,0);
            }
            String cue=steward==null?"guardians waking":"round "+(wave+1)+" in "+((warning+19)/20)+"s";
            show(players,definition.title()+" · "+cue,warning/(float)definition.waves().get(wave).delay(),BossEvent.BossBarColor.YELLOW);return;
        }
        int first=definition.firstSlot(wave);
        var roster=definition.waves().get(wave).guards();
        for(int index=0;index<roster.size();index++) {
            int slot=first+index,bit=1<<slot;
            if((encounter.fallen&bit)==0&&(encounter.issued&bit)==0&&spawn(level,roster.get(index),slot)) {
                encounter.issued|=bit;ledger.setDirty();
            }
        }
        int remaining=Integer.bitCount(mask&~encounter.fallen);
        String phase=(encounter.issued&mask)!=mask?"clear the marked approaches"
            :remaining+(remaining==1?" guard remains":" guards remain");
        show(players,definition.title()+" · "+(wave+1)+"/"+definition.waves().size()+" · "+phase,
            remaining/(float)roster.size(),BossEvent.BossBarColor.RED);
    }

    private void indicators(ServerLevel level,Map<String,Boolean> signals) {
        for(var indicator:definition.indicators()) {
            var pos=at(indicator.offset());var state=level.getBlockState(pos);boolean on=signals.getOrDefault(indicator.signal(),false);
            if(state.is(Blocks.REDSTONE_LAMP)&&state.getValue(RedstoneLampBlock.LIT)!=on)
                level.setBlock(pos,state.setValue(RedstoneLampBlock.LIT,on),Block.UPDATE_CLIENTS);
        }
    }
    private boolean spawn(ServerLevel level,SurveySignals.Guard entry,int slot) {
        UUID id=SurveyVault.guardId(level,worldPosition,slot);
        if(level.getEntity(id)!=null)return true;
        var entity=BuiltInRegistries.ENTITY_TYPE.get(entry.mob()).create(level);
        if(!(entity instanceof Mob guard))return false;
        var anchor=at(entry.offset());var area=bounds();
        int[][] offsets={{0,0},{1,0},{-1,0},{0,1},{0,-1},{1,1},{-1,-1},{1,-1},{-1,1},{2,0},{-2,0},{0,2},{0,-2}};
        for(int y:new int[]{0,1,-1})for(var offset:offsets) {
            var pos=anchor.offset(offset[0],y,offset[1]);
            guard.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            if(!fullyInside(area,guard.getBoundingBox())||level.getChunkSource().getChunkNow(pos.getX()>>4,pos.getZ()>>4)==null
                ||!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(pos.getX()>>4,pos.getZ()>>4))
                ||!level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)
                ||!level.getFluidState(pos).isEmpty()||!level.getFluidState(pos.above()).isEmpty())continue;
            if(!level.noCollision(guard)
                ||level.players().stream().anyMatch(p->p.isAlive()&&!p.isSpectator()&&p.distanceToSqr(guard)<4))continue;
            guard.setUUID(id);guard.setPersistenceRequired();guard.setCanPickUpLoot(false);guard.restrictTo(worldPosition,28);
            if(guard instanceof Raider raider)raider.setCanJoinRaid(false);
            String kind=entry.mob().getPath();
            var weapon=switch(kind) {
                case "skeleton","stray" -> Items.BOW;
                case "pillager","ratchet_marksman" -> Items.CROSSBOW;
                case "vindicator","rivet_axeman" -> Items.IRON_AXE;
                default -> Items.AIR;
            };
            guard.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(weapon));
            for(var equipment:List.of(EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND,EquipmentSlot.FEET,
                EquipmentSlot.LEGS,EquipmentSlot.CHEST,EquipmentSlot.HEAD))guard.setDropChance(equipment,0);
            if(!entry.name().isEmpty()) { guard.setCustomName(Component.literal(entry.name()));guard.setCustomNameVisible(true); }
            var marker=new CompoundTag();marker.putString("World",level.dimension().location().toString());
            marker.putLong("Seal",worldPosition.asLong());marker.putInt("Slot",slot);marker.putBoolean("Scripted",true);
            guard.getPersistentData().put(SurveyVault.MARK,marker);
            if(level.addFreshEntity(guard)) {
                level.sendParticles(ParticleTypes.POOF,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,14,.35,.5,.35,0);
                return true;
            }
            return false;
        }
        return false;
    }
    private void win(ServerLevel level,SurveyVault.Encounter encounter,List<ServerPlayer> players) {
        if(encounter.trial.getBoolean("Won"))return;
        encounter.trial.putBoolean("Won",true);SurveyVault.Ledger.of(level).setDirty();victoryEffects(level,encounter);
        for(var player:players)if(participated(encounter.trial,player))DungeonProgress.conquered(player,worldPosition,definition.title());
        announce(level,players,DungeonRehearsal.inBay(level,worldPosition) ? "Rehearsal complete. Inspect the open gate or restart the room."
            : "The ward is quiet. The cache is yours to open; this site's guardians will not return.");
        level.playSound(null,worldPosition,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,1.2f,1.35f);
        level.sendParticles(ParticleTypes.WAX_ON,worldPosition.getX()+.5,worldPosition.getY()+1,worldPosition.getZ()+.5,28,.7,.8,.7,0);
        show(players,definition.title()+" · secured",1,BossEvent.BossBarColor.GREEN);
    }
    private void victoryEffects(ServerLevel level,SurveyVault.Encounter encounter) {
        if(encounter.trial.getBoolean("EffectsApplied"))return;
        var gate=definition.gate();
        for(var local:BlockPos.betweenClosed(gate.min(),gate.max())) {
            var pos=at(local);
            // This mechanism owns only its authored iron bars, never an arbitrary replacement block.
            if(level.getBlockState(pos).is(Blocks.IRON_BARS))level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
        }
        var outlet=at(definition.outlet());var state=level.getBlockState(outlet);
        if(state.is(Blocks.CHISELED_COPPER)||state.is(Blocks.WAXED_CHISELED_COPPER))
            level.setBlockAndUpdate(outlet,Blocks.REDSTONE_BLOCK.defaultBlockState());
        // Record the original transition once. Rebuilding here must not mint another outlet or erase new bars.
        encounter.trial.putBoolean("EffectsApplied",true);SurveyVault.Ledger.of(level).setDirty();
    }
    // These three shipped rooms have a completely enclosed seal. Keep the existing gate, including in played worlds.
    private static final SurveySignals.Box RUIN_GATE = new SurveySignals.Box(new BlockPos(-2, 0, -1), new BlockPos(-2, 2, 1));

    private boolean hasRuinGate() {
        return definition != null && RUIN_GATE.equals(definition.gate()) && switch (definition.id()) {
            case "coppermine:tide_pump", "coppermine:relay_archive", "coppermine:lost_foundry" -> true;
            default -> false;
        };
    }

    static boolean witnessAtGate(ServerPlayer player, InteractionHand hand, BlockHitResult hit) {
        var server = player.serverLevel();
        var bars = hit.getBlockPos();
        if (!player.canInteractWithBlock(bars, 0) || !Postmark.loaded(server, bars)
                || !server.getBlockState(bars).is(Blocks.IRON_BARS) || !Copperline.canUse(player, bars, hand)) return false;

        // Reverse the nine authored offsets in each possible orientation. Never search unloaded rooms.
        for (var rotation : Rotation.values()) {
            for (var offset : BlockPos.betweenClosed(RUIN_GATE.min(), RUIN_GATE.max())) {
                var seal = bars.subtract(offset.rotate(rotation));
                if (!Postmark.loaded(server, seal) || !server.getBlockState(seal).is(ExpeditionContent.VAULT.get())
                        || !(server.getBlockEntity(seal) instanceof SurveyVaultEntity vault)
                        || vault.rotation() != rotation || !vault.hasRuinGate()) continue;
                if (!Copperline.canUse(player, seal, hand) || !vault.loaded(server)
                        || DungeonRoomEdits.isExhibit(server, seal) || !DungeonRehearsal.activeSeal(server, seal)) return false;
                var record = SurveyVault.Ledger.of(server).sites.get(seal.asLong());
                if (record == null || record.claimed || !record.trial.getBoolean("Scripted")
                        || !record.trial.getString("Schematic").equals(vault.schematic)
                        || !record.trial.getBoolean("Started") || !record.trial.getBoolean("Solved")
                        || record.trial.getBoolean("Won")) return false;
                var players = vault.occupants(server);
                if (!players.contains(player) || !participated(record.trial, player)) return false;
                var eye = player.getEyePosition();
                var end = hit.getLocation().add(hit.getLocation().subtract(eye).normalize().scale(.01));
                var target = server.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
                if (target.getType() != HitResult.Type.BLOCK || !target.getBlockPos().equals(bars)) return false;
                // Witnessing the circuit opens the bars. Only a later use of the seal can release the cache.
                record.fallen = record.roster;
                vault.win(server, record, players);
                return true;
            }
        }
        return false;
    }

    String speakToSteward(ServerPlayer player) {
        if(DungeonRoomEdits.isExhibit(player.serverLevel(),worldPosition))return DungeonRoomEdits.EXHIBIT_MESSAGE;
        var steward=DungeonArena.steward(definition.id());
        var server=player.serverLevel();
        var players=occupants(server);
        if(!players.contains(player))return "You're welcome to watch. Only living survival or adventure crews can enter the ring.";
        if(!loaded(server))return "Hold a moment while the ring clears.";
        var record=SurveyVault.Ledger.of(server).sites.get(worldPosition.asLong());
        if(record!=null && record.claimed)return "I already paid out that purse.";
        if(record==null || !record.trial.getBoolean("Started")) {
            if(!player.isShiftKeyDown())
                return steward.offer+" "+definition.waves().size()+" rounds. The purse is in the strongroom. Sneak and use me to enter. You can retreat through the entry hall.";
            record=encounter(server);
            begin(server,record,players);
            return server.getDifficulty()==Difficulty.PEACEFUL
                ?"A silent bout today. Raise the floor lever, then show me a compass to witness the circuit."
                :steward.control+" Everyone in the hall may fight.";
        }
        if(record.trial.getBoolean("Won"))return "You earned the purse. Open the survey seal in the strongroom.";
        if(server.getDifficulty()==Difficulty.PEACEFUL) {
            if(!record.trial.getBoolean("Solved"))return steward.control+" Show me a compass once the lamps answer.";
            if(!SurveyCompass.canReadPostmarks(player.getMainHandItem())&&!SurveyCompass.canReadPostmarks(player.getOffhandItem()))
                return "Show me a compass and I'll witness the circuit.";
            // Non-hostile sentinels can outlive a difficulty change. Retire them before recording the silent victory.
            for(int i=0;i<definition.guards();i++) {
                var guard=server.getEntity(SurveyVault.guardId(server,worldPosition,i));
                if(guard!=null && guard.getPersistentData().contains(SurveyVault.MARK))guard.discard();
            }
            record.fallen=record.roster;
            win(server,record,players);
            return "Witnessed and signed. The strongroom is open.";
        }
        int wave=Math.clamp(record.trial.getInt("Wave"),0,definition.waves().size()-1);
        int remaining=Integer.bitCount(definition.waveMask(wave)&~record.fallen);
        if(remaining==0 && !record.trial.getBoolean("Solved"))return steward.control;
        return "Round "+(wave+1)+" of "+definition.waves().size()+". "+remaining+" still on the card. Your crew can leave and return.";
    }

    String open(ServerPlayer player) {
        if(!(level instanceof ServerLevel server))return "";
        if(definition==null)return "This seal's mechanism is damaged. The ordinary exit remains open.";
        var steward=DungeonArena.steward(definition.id());
        if(steward!=null) {
            var record=SurveyVault.Ledger.of(server).sites.get(worldPosition.asLong());
            if(record==null || !record.trial.getBoolean("Started"))
                return "This purse is sealed. Speak with "+steward.name+" in the entrance hall to enter the bout.";
            if(!record.trial.getBoolean("Won") && server.getDifficulty()==Difficulty.PEACEFUL)
                return "Raise the floor lever, then show "+steward.name+" a compass.";
        }
        var encounter=encounter(server);
        if(encounter.claimed)return "This expedition cache has already been claimed.";
        if(!loaded(server))return "The ward is still settling. Try the seal again in a moment.";
        var players=occupants(server);begin(server,encounter,players);
        if(!encounter.trial.getBoolean("Won")&&server.getDifficulty()==Difficulty.PEACEFUL
            &&encounter.trial.getBoolean("Solved")&&(SurveyCompass.canReadPostmarks(player.getMainHandItem())||SurveyCompass.canReadPostmarks(player.getOffhandItem()))) {
            encounter.fallen=encounter.roster;win(server,encounter,players);
        }
        if(!encounter.trial.getBoolean("Won")) {
            if(!encounter.trial.getBoolean("Solved"))return "The seal waits for its relays. Read the room's clues; the way back remains open.";
            if(server.getDifficulty()==Difficulty.PEACEFUL)return "The restored seal bears a survey mark. Use a compass to release its silent ward.";
            return "The inner ward still holds. Defeat this site's remaining guardians.";
        }
        victoryEffects(server,encounter);return SurveyVault.release(server,worldPosition,encounter);
    }
    private void show(List<ServerPlayer> players,String name,float progress,BossEvent.BossBarColor color) {
        bar.setName(Component.literal(name));bar.setProgress(Math.clamp(progress,0,1));bar.setColor(color);
        for(var previous:List.copyOf(bar.getPlayers()))if(!players.contains(previous))bar.removePlayer(previous);
        for(var player:players)bar.addPlayer(player);
    }
    private static void announce(ServerLevel level,List<ServerPlayer> players,String message) {
        for(var player:players)player.displayClientMessage(Component.literal(message),false);
    }
    @Override public void setRemoved() { bar.removeAllPlayers();super.setRemoved(); }
    @Override protected void saveAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.saveAdditional(tag,registries);if(!schematic.isEmpty())tag.putString("Schematic",schematic);
    }
    @Override protected void loadAdditional(CompoundTag tag,HolderLookup.Provider registries) {
        super.loadAdditional(tag,registries);configure(tag.getString("Schematic"));
    }
}
