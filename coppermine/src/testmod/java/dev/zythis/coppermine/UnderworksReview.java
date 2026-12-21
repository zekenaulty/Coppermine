package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import net.minecraft.commands.Commands;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/** Exercises the real client/server boundary while keeping test commands out of the shipped jar. */
@EventBusSubscriber(modid="coppermine")
public final class UnderworksReview {
    @SubscribeEvent static void register(net.neoforged.neoforge.event.RegisterCommandsEvent event) {
        var command = Commands.literal("underworksreview").requires(source -> source.hasPermission(2));
        command.then(Commands.literal("enter").executes(ctx -> {
            var player = reviewPlayer(ctx.getSource().getPlayerOrException());
            check(player.serverLevel().dimension() == Level.OVERWORLD, "Start from the hub");
            enter(player);
            return 1;
        }));
        command.then(Commands.literal("return").executes(ctx -> {
            var player = reviewPlayer(ctx.getSource().getPlayerOrException());
            check(player.serverLevel().dimension() == DungeonContent.WORLD, "Enter the dungeon first");
            var origin = HubBuilder.DUNGEON_GATE.offset(0, WorldStarts.START_Y, 0);
            finish(player, player.server.overworld(), origin, player.blockPosition());
            ctx.getSource().sendSuccess(() -> Component.literal("UNDERWORKS PASS: actual entry gate, FTB claim, item-use return, dungeon exit"), false);
            return 1;
        }));
        event.getDispatcher().register(command);
    }

    private static ServerPlayer reviewPlayer(ServerPlayer player) {
        check(player.server.getPort() == 25579 && player.server.getWorldPath(LevelResource.ROOT).toAbsolutePath()
            .normalize().getFileName().toString().equals("underworks-review"), "Wrong review world");
        return player;
    }

    private static void enter(ServerPlayer player) {
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        var origin=HubBuilder.DUNGEON_GATE.offset(0,WorldStarts.START_Y,0);
        var homeWorld=player.serverLevel();
        player.teleportTo(homeWorld,origin.getX()+.5,origin.getY()+1,origin.getZ()-1.5,0,0);
        click(player,origin);
        check(player.level().dimension()==DungeonContent.WORLD,"Entry did not reach dungeon");
        var dungeon=player.serverLevel();
        var home=player.blockPosition();
        var claim=FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(dungeon,home));
        check(claim!=null&&claim.getTeamData().isTeamMember(player.getUUID()),"No real team claim at the arrival");
    }

    private static void finish(ServerPlayer player, net.minecraft.server.level.ServerLevel homeWorld, BlockPos origin, BlockPos home) {
        var dungeon=player.serverLevel();
        var away=home.north(6);
        player.teleportTo(dungeon,away.getX()+.5,away.getY(),away.getZ()+.5,0,0);
        player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(DungeonContent.HEARTHSTONE.get()));
        player.gameMode.useItem(player,dungeon,player.getMainHandItem(),InteractionHand.MAIN_HAND);
        check(player.blockPosition().equals(home),"Item did not restore the home position");
        player.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        player.teleportTo(dungeon,home.getX()+.5,home.getY(),home.getZ()+2.5,0,0);
        click(player,home.south(4));
        check(player.serverLevel()==homeWorld&&player.blockPosition().equals(origin.above()),"Exit did not restore entry gate");
    }

    private static void click(ServerPlayer player, BlockPos at) {
        player.gameMode.useItemOn(player,player.serverLevel(),player.getMainHandItem(),InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false));
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new IllegalStateException(message);
    }
}
