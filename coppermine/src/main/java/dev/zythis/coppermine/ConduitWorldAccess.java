package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import java.util.UUID;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.util.FakePlayer;

/** A fitting can act only for its live installer, at its original arm and under the same claims. */
record ConduitWorldAccess(UUID owner, ResourceLocation dimension, BlockPos hub, Direction face,
                          Claim origin, Claim mouth, Claim rear) {
    static ConduitWorldAccess grant(ServerPlayer owner, BlockPos hub, Direction face, boolean eject) {
        if (!permitted(owner, hub)) return null;
        var level = owner.serverLevel();
        var front = hub.relative(face);
        var back = hub.relative(face.getOpposite());
        if (!permitted(owner, front) || !level.areEntitiesLoaded(ChunkPos.asLong(front))
                || !level.isPositionEntityTicking(front) || eject && !permitted(owner, back)) return null;
        return new ConduitWorldAccess(owner.getUUID(), level.dimension().location(), hub.immutable(), face,
                Claim.at(level, hub), Claim.at(level, front), eject ? Claim.at(level, back) : null);
    }

    ServerPlayer resolve(ServerLevel level, BlockPos hub, Direction face, boolean eject) {
        if (!dimension.equals(level.dimension().location()) || !this.hub.equals(hub)
                || this.face != face || (rear != null) != eject
                || !(level.getEntity(owner) instanceof ServerPlayer player) || player.serverLevel() != level) return null;
        return equals(grant(player, hub, face, eject)) ? player : null;
    }

    boolean ownedBy(ServerPlayer player) {
        return owner.equals(player.getUUID()) && !(player instanceof FakePlayer);
    }

    /** FTB reads the player's level and the block state. Check availability before asking its silent policy. */
    static boolean permitted(ServerPlayer player, BlockPos at) {
        if (player == null || player instanceof FakePlayer || !player.isAlive()) return false;
        var level = player.serverLevel();
        return level.getEntity(player.getUUID()) == player && !level.isOutsideBuildHeight(at)
                && level.getWorldBorder().isWithinBounds(at) && Postmark.loaded(level, at)
                && FTBTeamsAPI.api().isManagerLoaded() && FTBChunksAPI.api().isManagerLoaded()
                && IntegrationContent.mightModify(player, at, InteractionHand.MAIN_HAND);
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putUUID("Owner", owner);
        tag.putString("Dimension", dimension.toString());
        tag.putLong("Hub", hub.asLong());
        tag.putString("Face", face.getSerializedName());
        tag.putBoolean("Eject", rear != null);
        tag.put("Origin", origin.save());
        tag.put("Mouth", mouth.save());
        if (rear != null) tag.put("Rear", rear.save());
        return tag;
    }

    static ConduitWorldAccess load(CompoundTag tag) {
        if (tag == null || !tag.hasUUID("Owner") || tag.getString("Dimension").isBlank()
                || !tag.contains("Hub", Tag.TAG_LONG) || !tag.contains("Eject", Tag.TAG_BYTE)) return null;
        var dimension = ResourceLocation.tryParse(tag.getString("Dimension"));
        var face = Direction.byName(tag.getString("Face"));
        var origin = Claim.load(tag.getCompound("Origin"));
        var mouth = Claim.load(tag.getCompound("Mouth"));
        var rear = Claim.load(tag.getCompound("Rear"));
        if (dimension == null || face == null || origin == null || mouth == null
                || tag.getBoolean("Eject") != (rear != null)) return null;
        return new ConduitWorldAccess(tag.getUUID("Owner"), dimension, BlockPos.of(tag.getLong("Hub")),
                face, origin, mouth, rear);
    }

    /** FTB persists the acquisition time, so reclaiming a cell with the same team also requires a new grant. */
    private record Claim(UUID team, long since) {
        private static final Claim UNCLAIMED = new Claim(Util.NIL_UUID, 0);

        static Claim at(ServerLevel level, BlockPos pos) {
            var claim = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, pos));
            return claim == null ? UNCLAIMED : new Claim(claim.getTeamData().getTeam().getId(), claim.getTimeClaimed());
        }

        CompoundTag save() {
            var tag = new CompoundTag();
            tag.putUUID("Team", team);
            tag.putLong("Since", since);
            return tag;
        }

        static Claim load(CompoundTag tag) {
            return tag.hasUUID("Team") && tag.contains("Since", Tag.TAG_LONG)
                    ? new Claim(tag.getUUID("Team"), tag.getLong("Since")) : null;
        }
    }
}
