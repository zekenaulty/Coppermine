package dev.zythis.coppermine;

import com.mojang.serialization.MapCodec;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** One shared expedition cache and a fixed roster. Only using a generated vault can commission its guards. */
@EventBusSubscriber(modid="coppermine")
public class SurveyVault extends BaseEntityBlock {
    private static final MapCodec<SurveyVault> CODEC=simpleCodec(SurveyVault::new);
    static final DirectionProperty FACING=BlockStateProperties.HORIZONTAL_FACING;
    static final String MARK = "CopperlineVaultGuard";
    static final ResourceKey<net.minecraft.world.level.storage.loot.LootTable> CACHE =
        ResourceKey.create(Registries.LOOT_TABLE, Copperline.id("chests/survey_vault"));
    SurveyVault(Properties props) { super(props); registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH)); }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(FACING); }
    @Override protected BlockState rotate(BlockState state,Rotation rotation) { return state.setValue(FACING,rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state,Mirror mirror) { return rotate(state,mirror.getRotation(state.getValue(FACING))); }
    @Override public BlockEntity newBlockEntity(BlockPos pos,BlockState state) { return new SurveyVaultEntity(pos,state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level,BlockState state,BlockEntityType<T> type) {
        return level.isClientSide?null:createTickerHelper(type,ExpeditionContent.VAULT_ENTITY.get(),SurveyVaultEntity::tick);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (player instanceof ServerPlayer p && Copperline.canUse(p, pos, InteractionHand.MAIN_HAND)) {
            p.displayClientMessage(Component.literal(open(p.serverLevel(), pos, p)), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void witnessAtBars(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || event.getUseBlock() == TriState.FALSE
                || event.getUseItem() == TriState.FALSE || player.level().getDifficulty() != Difficulty.PEACEFUL
                || !SurveyCompass.canReadPostmarks(event.getItemStack())) return;
        if (SurveyVaultEntity.witnessAtGate(player, event.getHand(), event.getHitVec())) {
            event.setCancellationResult(InteractionResult.CONSUME);
            event.setCanceled(true);
        }
    }

    static final class Encounter {
        int roster, issued, fallen;
        boolean claimed;
        CompoundTag trial=new CompoundTag();
        Encounter(int guards) { roster = (1 << guards) - 1; }
    }
    static class Ledger extends SavedData {
        final Map<Long,Encounter> sites = new HashMap<>();
        static Ledger of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(new Factory<>(Ledger::new, Ledger::load), "coppermine_survey_vaults");
        }
        static Ledger load(CompoundTag tag, HolderLookup.Provider registries) {
            var ledger = new Ledger();
            for (var entry : tag.getList("Sites",10)) {
                var n = (CompoundTag)entry;
                var site = new Encounter(0);
                site.roster = n.getInt("Roster"); site.issued = n.getInt("Issued"); site.fallen = n.getInt("Fallen"); site.claimed = n.getBoolean("Claimed");
                site.trial=n.getCompound("Trial").copy();
                ledger.sites.put(n.getLong("Pos"), site);
            }
            return ledger;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ListTag entries = new ListTag();
            sites.forEach((pos,site) -> {
                var n = new CompoundTag();
                n.putLong("Pos",pos); n.putInt("Roster",site.roster); n.putInt("Issued",site.issued);
                n.putInt("Fallen",site.fallen); n.putBoolean("Claimed",site.claimed);
                if(!site.trial.isEmpty())n.put("Trial",site.trial.copy());
                entries.add(n);
            });
            tag.put("Sites",entries);
            return tag;
        }
    }
    static String open(ServerLevel level, BlockPos pos, ServerPlayer player) {
        if (!level.getBlockState(pos).is(ExpeditionContent.VAULT.get())) return "The seal has already opened.";
        if (DungeonRoomEdits.isExhibit(level, pos)) return DungeonRoomEdits.EXHIBIT_MESSAGE;
        if (DungeonRehearsal.inBay(level, pos) && !DungeonRehearsal.participant(level, pos, player))
            return "This rehearsal belongs to its author.";
        var ledger = Ledger.of(level);
        var encounter = ledger.sites.get(pos.asLong());
        if(level.getBlockEntity(pos) instanceof SurveyVaultEntity vault && vault.configured()
            &&(encounter==null||encounter.trial.getBoolean("Scripted")))return vault.open(player);
        boolean peaceful = level.getDifficulty() == Difficulty.PEACEFUL;
        if (peaceful && !SurveyCompass.canReadPostmarks(player.getMainHandItem()) && !SurveyCompass.canReadPostmarks(player.getOffhandItem()))
            return "The silent vault bears a survey mark. Use it with a compass to open the cache.";
        if (encounter == null) {
            int guards = level.getDifficulty() == Difficulty.HARD ? 3 : 2;
            encounter = new Encounter(guards);
            ledger.sites.put(pos.asLong(),encounter);
            ledger.setDirty();
        }
        if (encounter.claimed) return "This expedition cache has already been claimed.";
        if (peaceful) { encounter.fallen = encounter.roster; ledger.setDirty(); }
        for (int i=0; i<3 && !peaceful; i++) {
            int bit = 1<<i;
            if ((encounter.roster & bit) == 0 || (encounter.issued & bit) != 0) continue;
            if (spawnGuard(level,pos,i)) { encounter.issued |= bit; ledger.setDirty(); }
        }
        if (encounter.fallen != encounter.roster) {
            if (encounter.issued != encounter.roster) return "The vault needs clear floor space around its seal. Clear the approach and try again.";
            return "The vault seal is holding · " + Integer.bitCount(encounter.roster & ~encounter.fallen) + " guards remain.";
        }
        return release(level,pos,encounter);
    }
    static String release(ServerLevel level,BlockPos pos,Encounter encounter) {
        if (DungeonRehearsal.inBay(level, pos)) return "Rehearsal complete. The live room would pay its purse here.";
        if(encounter.claimed)return "This expedition cache has already been claimed.";
        var loot=CACHE;
        if(encounter.trial.getBoolean("Scripted") && level.getBlockEntity(pos) instanceof SurveyVaultEntity vault
                && vault.definition()!=null) {
            String table=switch(vault.definition().id()) {
                case "coppermine:bellfoundry_ring" -> "chests/bellfoundry_hoard";
                case "coppermine:cinder_exchange" -> "chests/cinder_hoard";
                default -> null;
            };
            if(table!=null)loot=ResourceKey.create(Registries.LOOT_TABLE,Copperline.id(table));
        }
        if (!level.setBlockAndUpdate(pos,Blocks.BARREL.defaultBlockState()) || !(level.getBlockEntity(pos) instanceof BarrelBlockEntity barrel))
            return "The cache is jammed. Try the seal again.";
        encounter.claimed = true;
        Ledger.of(level).setDirty();
        long seed = level.getSeed() ^ pos.asLong();
        if (lootr()) {
            // Lootr claims a container the moment it gets a loot table and gives every player their own copy,
            // so each member of the crew opens a full share of the cache.
            barrel.setLootTable(loot, seed);
            barrel.setChanged();
            return loot.equals(CACHE) ? "The survey seal opens. Each member of your crew can open their own share of the supplies."
                : "The strongroom opens. Each member of your crew can collect their own share and champion's trophy.";
        }
        // Without Lootr, roll the supplies now as one shared reward for the whole crew.
        var params = new net.minecraft.world.level.storage.loot.LootParams.Builder(level)
            .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN, net.minecraft.world.phys.Vec3.atCenterOf(pos))
            .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        level.getServer().reloadableRegistries().getLootTable(loot).fill(barrel, params, seed);
        barrel.setChanged();
        return loot.equals(CACHE) ? "The survey seal opens. Your crew can share the supplies inside."
            : "The strongroom opens. Share the purse and take the champion's trophy.";
    }
    static boolean lootr() { return net.neoforged.fml.ModList.get().isLoaded("lootr"); }
    static UUID guardId(ServerLevel level, BlockPos pos, int slot) {
        return UUID.nameUUIDFromBytes((level.dimension().location()+"/"+pos.asLong()+"/"+slot).getBytes(StandardCharsets.UTF_8));
    }
    private static boolean spawnGuard(ServerLevel level, BlockPos seal, int slot) {
        UUID id = guardId(level,seal,slot);
        if (level.getEntity(id) != null) return true;
        var type = slot == 1 ? EntityType.PILLAGER : EntityType.VINDICATOR;
        Raider guard = type.create(level);
        if (guard == null) return false;
        for (int y : new int[]{0,1,-1}) for (int n=0;n<16;n++) {
            double angle = (n+slot*5) * Math.PI / 8;
            BlockPos p = seal.offset((int)Math.round(3*Math.cos(angle)),y,(int)Math.round(3*Math.sin(angle)));
            if (!level.hasChunkAt(p) || !level.getBlockState(p.below()).isFaceSturdy(level,p.below(),Direction.UP)
                    || !level.getFluidState(p).isEmpty()) continue;
            guard.moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,0,0);
            if (!level.noCollision(guard)) continue;
            guard.setUUID(id);
            guard.setPersistenceRequired();
            guard.setCanJoinRaid(false);
            guard.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(slot == 1 ? Items.CROSSBOW : Items.IRON_AXE));
            guard.setDropChance(EquipmentSlot.MAINHAND,0);
            guard.restrictTo(seal,12);
            var marker = new CompoundTag();
            marker.putString("World",level.dimension().location().toString()); marker.putLong("Seal",seal.asLong()); marker.putInt("Slot",slot);
            guard.getPersistentData().put(MARK,marker);
            return level.addFreshEntity(guard);
        }
        return false;
    }
    private static ServerLevel origin(ServerLevel level, CompoundTag marker) {
        var id = ResourceLocation.tryParse(marker.getString("World"));
        return id == null ? null : level.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,id));
    }
    @SubscribeEvent static void removed(EntityLeaveLevelEvent event) {
        var guard = event.getEntity();
        if (!(event.getLevel() instanceof ServerLevel level) || !guard.getPersistentData().contains(MARK)) return;
        var reason = guard.getRemovalReason();
        if (reason != Entity.RemovalReason.KILLED && reason != Entity.RemovalReason.DISCARDED) return;
        var marker = guard.getPersistentData().getCompound(MARK);
        var home = origin(level,marker);
        if (home == null) return;
        var ledger = Ledger.of(home);
        var encounter = ledger.sites.get(marker.getLong("Seal"));
        int slot=marker.getInt("Slot");
        if (encounter != null && slot>=0 && slot<12 && (encounter.roster & (1<<slot))!=0) {
            // Unloading is ignored above. A discarded authored guardian is not a combat victory.
            if(reason==Entity.RemovalReason.DISCARDED&&encounter.trial.getBoolean("Scripted"))encounter.issued&=~(1<<slot);
            else encounter.fallen|=1<<slot;
            ledger.setDirty();
        }
    }
    @SubscribeEvent static void returned(EntityJoinLevelEvent event) {
        if (!event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level) || !event.getEntity().getPersistentData().contains(MARK)) return;
        var marker = event.getEntity().getPersistentData().getCompound(MARK);
        var home = origin(level,marker);
        if (home == null) return;
        var record = Ledger.of(home).sites.get(marker.getLong("Seal"));
        if (record != null && (record.fallen & (1 << marker.getInt("Slot"))) != 0) event.setCanceled(true);
    }
}
