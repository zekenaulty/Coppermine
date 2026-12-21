package dev.zythis.coppermine;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Disposable integrated-client checks only. This testmod source is excluded from the ordinary demo jar. */
@EventBusSubscriber(modid="coppermine")
public final class DungeonPlayReview {
    private static final String WORLD_NAME = "Underworks Trial Review";
    private DungeonPlayReview() {}

    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("dungeonplayreview").requires(source -> source.hasPermission(2))
            .then(Commands.literal("enter").executes(ctx -> enter(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("first").executes(ctx -> first(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("status").executes(ctx -> status(reviewPlayer(ctx.getSource().getPlayerOrException()))))
            .then(Commands.literal("spawning").executes(ctx -> spawning(reviewPlayer(ctx.getSource().getPlayerOrException())))));
    }

    private static ServerPlayer reviewPlayer(ServerPlayer player) throws CommandSyntaxException {
        require(player.server.isSingleplayer() && !player.server.isDedicatedServer()
            && player.server.isSingleplayerOwner(player.getGameProfile())
            && WORLD_NAME.equals(player.server.getWorldData().getLevelName()),
            "This helper is only for the owning player of the integrated world named exactly '" + WORLD_NAME + "'.");
        return player;
    }

    private static int enter(ServerPlayer player) throws CommandSyntaxException {
        var level = player.serverLevel();
        require(level.dimension() == Level.OVERWORLD && HubContent.isHub(level), "Start in the naturally generated Coppermine Hub.");
        var gate = HubBuilder.DUNGEON_GATE.offset(0, WorldStarts.START_Y, 0);
        require(level.getBlockState(gate).is(DungeonContent.GATE.get()), "The native Hub Dungeon Gate is missing; no replacement was placed.");
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        var held = player.getMainHandItem();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        try {
            player.teleportTo(level, gate.getX()+.5, gate.getY()+1, gate.getZ()-1.5, 0, 0);
            player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(gate), Direction.UP, gate, false));
        } finally {
            player.setItemInHand(InteractionHand.MAIN_HAND, held);
        }
        require(player.serverLevel().dimension() == DungeonContent.WORLD, "The real gate did not enter the Dungeon dimension.");
        var home = ownedHold(player);
        require(player.blockPosition().equals(home), "The gate did not arrive at the team's existing claimed Hold.");
        gear(player);
        say(player, "ENTRY PASS: actual Hub gate and team claim at " + home.toShortString()
            + ". QA iron equipment, food, Hearthstone and Survey Compass supplied; no progress was set by the helper.");
        return 1;
    }

    private static void gear(ServerPlayer player) {
        var previousHand = player.getMainHandItem().copy();
        player.setItemSlot(EquipmentSlot.HEAD, qa(Items.IRON_HELMET, 1));
        player.setItemSlot(EquipmentSlot.CHEST, qa(Items.IRON_CHESTPLATE, 1));
        player.setItemSlot(EquipmentSlot.LEGS, qa(Items.IRON_LEGGINGS, 1));
        player.setItemSlot(EquipmentSlot.FEET, qa(Items.IRON_BOOTS, 1));
        player.setItemInHand(InteractionHand.MAIN_HAND, qa(Items.IRON_SWORD, 1));
        player.setItemInHand(InteractionHand.OFF_HAND, qa(Items.SHIELD, 1));
        if (!previousHand.isEmpty()) give(player, previousHand);
        give(player, qa(Items.COOKED_BEEF, 24));
        give(player, qa(DungeonContent.HEARTHSTONE.get(), 1));
        give(player, qa(ExpeditionContent.COMPASS.get(), 1));
    }

    private static ItemStack qa(Item item, int count) {
        var stack = new ItemStack(item, count);
        stack.set(DataComponents.CUSTOM_NAME, Component.literal("QA · ").append(item.getDescription()));
        return stack;
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    private static int first(ServerPlayer player) throws CommandSyntaxException {
        var level = dungeon(player);
        var home = ownedHold(player);
        var court = new DungeonLayout(level.getSeed()).firstVault(Math.floorDiv(home.getX(),64), Math.floorDiv(home.getZ(),64));
        player.setGameMode(GameType.SPECTATOR);
        // The ordinary teleport loads the nearby native court; no blocks or structure pieces are installed here.
        player.teleportTo(level, court.getX()-22.5, court.getY()+5, court.getZ()-22.5, -45, 12);
        say(player, "First native court center: " + court.toShortString()
            + ". Spectator exterior camera; use Survival when ready to enter the real encounter.");
        return 1;
    }

    private static int status(ServerPlayer player) throws CommandSyntaxException {
        var level = dungeon(player);
        var vault = nearestLoadedVault(level, player.blockPosition(), 64);
        require(vault != null, "No loaded survey seal within 64 blocks. A claimed seal may already be a barrel.");
        // Read an existing ledger only. Never call encounter(), which creates or pins a trial record.
        var ledger = level.getDataStorage().get(new SavedData.Factory<>(SurveyVault.Ledger::new, SurveyVault.Ledger::load),
            "coppermine_survey_vaults");
        var encounter = ledger == null ? null : ledger.sites.get(vault.getBlockPos().asLong());
        var definition = vault.definition();
        String id = definition == null ? "unconfigured" : definition.id();
        if (encounter == null) {
            say(player, "id=" + id + " position=" + vault.getBlockPos().toShortString()
                + " record=absent Started=false Solved=false Wave=0 issued=0 fallen=0 Won=false claimed=false");
        } else {
            var state = encounter.trial;
            say(player, "id=" + id + " position=" + vault.getBlockPos().toShortString()
                + " Started=" + state.getBoolean("Started") + " Solved=" + state.getBoolean("Solved")
                + " Wave=" + state.getInt("Wave") + " issued=" + encounter.issued + " fallen=" + encounter.fallen
                + " Won=" + state.getBoolean("Won") + " claimed=" + encounter.claimed);
        }
        if (!vault.problem().isEmpty()) say(player, "Schematic problem: " + vault.problem());
        return 1;
    }

    private static int spawning(ServerPlayer player) throws CommandSyntaxException {
        var level = dungeon(player);
        require(level.getDifficulty() != Difficulty.PEACEFUL, "Use a non-Peaceful review world for the outside-ward hostile-spawn check.");
        var home = ownedHold(player);
        var layout = new DungeonLayout(level.getSeed());
        var center = layout.firstVault(Math.floorDiv(home.getX(),64), Math.floorDiv(home.getZ(),64));
        var vault = nearestLoadedVault(level, center, 40);
        require(vault != null && Math.floorDiv(vault.getBlockPos().getX(),64) == Math.floorDiv(center.getX(),64)
            && Math.floorDiv(vault.getBlockPos().getZ(),64) == Math.floorDiv(center.getZ(),64)
            && DungeonLayout.deckAt(vault.getBlockPos().getY()) == DungeonLayout.deckAt(center.getY())
            && vault.definition() != null, "The first native court is not loaded yet. Visit it with 'first', let it load, and retry.");
        var court = center.offset(-24,0,0);
        var ordinary = ordinaryFloor(level, layout, player.blockPosition());
        require(loadedStandingFloor(level, home), "The actual Hold arrival is not loaded and clear; visit it and retry.");
        require(loadedStandingFloor(level, court), "The native court approach is not loaded and clear yet.");
        require(ordinary != null, "No loaded ordinary-purpose room with a clear native floor within two cells; move along the passages and retry.");
        var targets = List.of(home,court,ordinary);
        var before = new HashSet<UUID>();
        for (var entity : level.getAllEntities()) before.add(entity.getUUID());
        try {
            require(EntityType.ZOMBIE.spawn(level, home, MobSpawnType.NATURAL) == null, "FAIL: a natural zombie entered the Hold ward.");
            require(EntityType.ZOMBIE.spawn(level, court, MobSpawnType.NATURAL) == null, "FAIL: a natural zombie entered the native vault court.");
            require(EntityType.ZOMBIE.spawn(level, ordinary, MobSpawnType.NATURAL) != null, "FAIL: the ordinary room rejected an ambient zombie.");
            require(EntityType.ZOMBIE.spawn(level, court, MobSpawnType.SPAWN_EGG) != null, "FAIL: the vault court rejected an explicit spawn egg.");
        } finally {
            // Also clean up a newly created jockey vehicle, while preserving every pre-existing entity.
            var created = new ArrayList<Entity>();
            for (var entity : level.getAllEntities()) if (!before.contains(entity.getUUID())
                && targets.stream().anyMatch(at -> entity.distanceToSqr(Vec3.atCenterOf(at)) < 100)) created.add(entity);
            for (var entity : created) entity.discard();
        }
        say(player, "SPAWNING PASS: actual NATURAL calls blocked at Hold " + home.toShortString()
            + " and court " + court.toShortString() + ", allowed in " + layout.profile(Math.floorDiv(ordinary.getX(),64),
                DungeonLayout.deckAt(ordinary.getY()),Math.floorDiv(ordinary.getZ(),64)) + " at " + ordinary.toShortString()
            + "; explicit SPAWN_EGG allowed in court. All test mobs removed.");
        return 1;
    }

    private static BlockPos ordinaryFloor(ServerLevel level, DungeonLayout layout, BlockPos from) {
        int rx=Math.floorDiv(from.getX(),64), rz=Math.floorDiv(from.getZ(),64), deck=DungeonLayout.deckAt(from.getY());
        BlockPos nearest=null;double best=Double.POSITIVE_INFINITY;
        for(int x=rx-2;x<=rx+2;x++)for(int z=rz-2;z<=rz+2;z++) {
            var purpose=layout.profile(x,deck,z);
            if(purpose==DungeonLayout.Profile.HOLD||purpose==DungeonLayout.Profile.VAULT||purpose==DungeonLayout.Profile.STAIRWELL)continue;
            var at=new BlockPos(x*64+32,deck+1,z*64+32);
            double distance=at.distSqr(from);
            if(distance<best&&loadedStandingFloor(level,at)){nearest=at;best=distance;}
        }
        return nearest;
    }

    private static boolean loadedStandingFloor(ServerLevel level, BlockPos at) {
        int x=Math.floorDiv(at.getX(),16),z=Math.floorDiv(at.getZ(),16);
        if(level.getChunkSource().getChunkNow(x,z)==null
            ||!level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(x,z)))return false;
        return level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP)
            &&level.getBlockState(at).getCollisionShape(level,at).isEmpty()&&level.getFluidState(at).isEmpty()
            &&level.getBlockState(at.above()).getCollisionShape(level,at.above()).isEmpty()&&level.getFluidState(at.above()).isEmpty();
    }

    private static SurveyVaultEntity nearestLoadedVault(ServerLevel level, BlockPos from, int radius) {
        SurveyVaultEntity nearest=null;double best=radius*(double)radius;
        for(int x=Math.floorDiv(from.getX()-radius,16);x<=Math.floorDiv(from.getX()+radius,16);x++)
            for(int z=Math.floorDiv(from.getZ()-radius,16);z<=Math.floorDiv(from.getZ()+radius,16);z++) {
                var chunk=level.getChunkSource().getChunkNow(x,z);
                if(chunk==null)continue;
                for(var entity:chunk.getBlockEntities().values())if(entity instanceof SurveyVaultEntity vault&&!vault.isRemoved()
                    &&DungeonLayout.deckAt(vault.getBlockPos().getY())==DungeonLayout.deckAt(from.getY())) {
                    double distance=vault.getBlockPos().distSqr(from);
                    if(distance<best){nearest=vault;best=distance;}
                }
            }
        return nearest;
    }

    private static BlockPos ownedHold(ServerPlayer player) throws CommandSyntaxException {
        var level=dungeon(player);var api=FTBChunksAPI.api();
        require(api.isManagerLoaded(),"FTB claim data is unavailable.");
        var homes=level.getDataStorage().get(new SavedData.Factory<>(DungeonContent.Homes::new,DungeonContent.Homes::load,null),
            "coppermine_dungeon_homes");
        Integer index=homes==null?null:homes.plots.get(HubContent.owner(player));
        require(index!=null,"Enter through the real Hub Dungeon Gate to found the team's Hold first.");
        var at=DungeonContent.plot(index);var claim=api.getManager().getChunk(new ChunkDimPos(level,at));
        require(claim!=null&&claim.getTeamData().isTeamMember(player.getUUID()),"The existing Hold no longer has the player's real team claim.");
        return at;
    }

    private static ServerLevel dungeon(ServerPlayer player) throws CommandSyntaxException {
        require(player.serverLevel().dimension()==DungeonContent.WORLD,"Enter the actual Dungeon dimension first.");
        return player.serverLevel();
    }

    private static void say(ServerPlayer player,String text) { player.sendSystemMessage(Component.literal(text)); }
    private static void require(boolean valid,String message) throws CommandSyntaxException {
        if(!valid)throw new SimpleCommandExceptionType(Component.literal(message)).create();
    }
}
