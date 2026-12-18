package dev.mycraft.copperline;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Bounded, same-world random travel. Never constructs a landing site. */
@EventBusSubscriber(modid="mycraft")
public final class RandomTeleport {
    private RandomTeleport() {}
    static final int MIN_DISTANCE=32, MAX_DISTANCE=128, ATTEMPTS=48, COOLDOWN=20*30;

    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("copperline")
            .then(Commands.literal("rtp").executes(c -> travel(c.getSource().getPlayerOrException()))));
    }

    static boolean supported(ServerLevel level) {
        return !HubContent.isHub(level) &&
            (level.dimension()==Level.OVERWORLD || HubContent.Home.of(level.dimension())!=null);
    }

    static boolean safe(ServerLevel level, BlockPos feet) {
        if (feet.getY()<=level.getMinBuildHeight() || feet.getY()>=level.getMaxBuildHeight()-1
            || !level.getWorldBorder().isWithinBounds(feet)) return false;
        var floor=feet.below();
        var state=level.getBlockState(floor);
        if (!state.isFaceSturdy(level,floor,Direction.UP) || !state.getFluidState().isEmpty()
            || state.is(Blocks.MAGMA_BLOCK) || state.is(Blocks.CACTUS)
            || state.is(Blocks.CAMPFIRE) || state.is(Blocks.SOUL_CAMPFIRE)
            || state.is(Blocks.POWDER_SNOW) || state.is(Blocks.POINTED_DRIPSTONE)
            || state.is(net.minecraft.tags.BlockTags.LEAVES)) return false;
        // Air-only landing cells conservatively exclude fire, berries, powder snow and portals.
        return level.getBlockState(feet).isAir() && level.getBlockState(feet.above()).isAir();
    }

    static BlockPos findColumn(ServerLevel level, int x, int z, int nearY, boolean underground) {
        var column=new BlockPos(x,nearY,z);
        if (!level.getWorldBorder().isWithinBounds(column) || !level.hasChunkAt(column)) return null;
        if (!underground) {
            var feet=new BlockPos(x,level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z),z);
            return safe(level,feet)?feet:null;
        }
        // Stone worlds have a solid roof; look for an existing cavity near the player's elevation.
        for (int d=0;d<=24;d++) {
            var above=column.above(d);
            if (safe(level,above)) return above;
            if (d>0 && safe(level,column.below(d))) return column.below(d);
        }
        return null;
    }

    static int travel(ServerPlayer player) {
        var level=player.serverLevel();
        if (!supported(level) || player.isSpectator() || player.isPassenger() || player.isSleeping()) {
            player.sendSystemMessage(Component.literal("Random teleport is unavailable here or in your current state."));
            return 0;
        }
        var data=Copperline.data(player);
        long now=level.getGameTime();
        long last=data.getLong("RandomTeleportAttempt");
        if (data.contains("RandomTeleportAttempt") && now>=last && now-last<COOLDOWN) {
            player.sendSystemMessage(Component.literal("Random teleport is cooling down."));
            return 0;
        }
        data.putLong("RandomTeleportAttempt",now);
        var origin=player.blockPosition();
        boolean underground=HubContent.Home.of(level.dimension())==HubContent.Home.STONE
            || WorldStarts.kindOf(level)==WorldStarts.Kind.STONE;
        for (int attempt=0;attempt<ATTEMPTS;attempt++) {
            int dx=level.random.nextInt(MAX_DISTANCE*2+1)-MAX_DISTANCE;
            int dz=level.random.nextInt(MAX_DISTANCE*2+1)-MAX_DISTANCE;
            int distance=dx*dx+dz*dz;
            if (distance<MIN_DISTANCE*MIN_DISTANCE || distance>MAX_DISTANCE*MAX_DISTANCE) continue;
            var feet=findColumn(level,origin.getX()+dx,origin.getZ()+dz,origin.getY(),underground);
            if (feet==null || !IntegrationContent.mayModify(player,feet,InteractionHand.MAIN_HAND)
                || !safe(level,feet)) continue;
            player.teleportTo(level,feet.getX()+.5,feet.getY(),feet.getZ()+.5,player.getYRot(),player.getXRot());
            player.fallDistance=0;
            player.sendSystemMessage(Component.literal("Teleported to "+feet.getX()+", "+feet.getY()+", "+feet.getZ()+"."));
            return 1;
        }
        player.sendSystemMessage(Component.literal("No safe destination found in nearby loaded terrain. Try again after 30 seconds."));
        return 0;
    }
}
