package dev.zythis.coppermine;

import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** A visit leases a cell, never the storage. Only the return address survives a disconnect. */
@EventBusSubscriber(modid = "coppermine")
public final class FoldGallery {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, Copperline.id("fold_gallery"));
    private static final String ADA = "FoldGalleryAda";
    private static final String RETURN = "coppermine_gallery_return";
    private static final int DURATION = 90 * 20;
    // Radius zero is FULL (level 33), below block/entity ticking. Each visitor releases only their own lease.
    private static final TicketType<UUID> SOURCE = TicketType.create("coppermine_gallery_source", UUID::compareTo, DURATION);
    private static final Map<UUID, Visit> VISITS = new HashMap<>();
    private static final Map<UUID, Invitation> OFFERS = new HashMap<>();
    private static ServerPlayer crossing;

    private FoldGallery() {}

    public static boolean inside(Player player) { return player.level().dimension() == DIMENSION; }
    static boolean crossing(ServerPlayer player) { return crossing == player; }

    /** Both an unclaimed public site and a player's own claim must stay in the original permission state. */
    record Source(ServerLevel level, BlockPos pos, TieredStorageEntity barrel, long lifetime, UUID claim) {
        boolean valid(ServerPlayer player) {
            if (level != player.server.getLevel(level.dimension()) || !Postmark.loaded(level, pos)
                    || !level.getWorldBorder().isWithinBounds(pos) || !level.mayInteract(player, pos)
                    || barrel.isRemoved() || level.getBlockEntity(pos) != barrel || lifetime != barrel.galleryLifetime()
                    || !(barrel.getBlockState().getBlock() instanceof TieredBarrelBlock)
                    || barrel.getLootTable() != null || barrel.getContainerSize() > GalleryView.LIMIT
                    || player.isSpectator() || !barrel.canOpen(player)
                    || !FTBChunksAPI.api().isManagerLoaded()) return false;
            var manager = FTBChunksAPI.api().getManager();
            var current = manager.getChunk(new ChunkDimPos(level, pos));
            if (current == null) return claim == null;
            return current.getTeamData().getTeam().getId().equals(claim)
                    && manager.getOrCreateData(player).getTeam().getId().equals(claim);
        }
    }
    private record Invitation(Source source, int expires) {}
    private record Visit(Source source, BlockPos center, int expires) {}

    private static void release(UUID id) {
        var visit = VISITS.remove(id);
        if (visit == null) return;
        var source = visit.source();
        source.level().getChunkSource().removeRegionTicket(SOURCE, new ChunkPos(source.pos()), 0, id);
    }

    static Source source(ServerPlayer p, BlockPos pos) {
        var level = p.serverLevel();
        if (!Postmark.loaded(level, pos) || !(level.getBlockEntity(pos) instanceof TieredStorageEntity barrel)
                || !FTBChunksAPI.api().isManagerLoaded() || !Copperline.canUse(p, pos, InteractionHand.MAIN_HAND)
                || !p.canInteractWithBlock(pos, 0) || HubContent.guarded(p, level)) return null;
        var claim = FTBChunksAPI.api().getManager().getChunk(new ChunkDimPos(level, pos));
        var source = new Source(level, pos.immutable(), barrel, barrel.galleryLifetime(),
                claim == null ? null : claim.getTeamData().getTeam().getId());
        return source.valid(p) ? source : null;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void offer(PlayerInteractEvent.RightClickBlock event) {
        var player = event.getEntity();
        if (event.getHand() != InteractionHand.MAIN_HAND || !player.isShiftKeyDown()
                || !player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty()
                || !(event.getLevel().getBlockState(event.getPos()).getBlock() instanceof TieredBarrelBlock)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.SUCCESS);
        if (!(player instanceof ServerPlayer p) || p instanceof FakePlayer) return;
        var source = source(p, event.getPos());
        if (source == null) { fail(p, "The seam stays shut. Check access and open the barrel normally first."); return; }
        OFFERS.put(p.getUUID(), new Invitation(source, p.server.getTickCount() + 300));
        p.sendSystemMessage(Component.literal("Two short marks don't quite meet. ")
                .append(Component.literal("[Step inside]").withStyle(style -> style.withColor(ChatFormatting.GOLD)
                        .withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine fold"))))
                .append(" Read only, 90 s. Exit at either light."));
    }

    private static boolean accept(ServerPlayer player) {
        var offer = OFFERS.remove(player.getUUID());
        if (offer == null || offer.expires() < player.server.getTickCount()
                || !(player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(offer.source().pos())
                || !offer.source().equals(source(player, hit.getBlockPos())))
            return fail(player, "Crouch and use a barrel with both hands empty, then look at it and choose Step inside.");
        return enter(player, offer.source());
    }

    private static boolean fail(ServerPlayer p, String message) {
        p.displayClientMessage(Component.literal(message), true);
        return false;
    }

    static boolean enter(ServerPlayer p, Source source) {
        if (source == null || p instanceof FakePlayer || !p.isAlive() || p.isSpectator() || p.isCreative()
                || inside(p) || MonsterArena.inside(p) || MonsterArena.active(p) || ProvingGround.inside(p)
                || p.isChangingDimension() || p.level() != source.level() || VISITS.containsKey(p.getUUID())
                || !source.valid(p)) return false;
        if (!p.getShoulderEntityLeft().isEmpty() || !p.getShoulderEntityRight().isEmpty())
            return fail(p, "Let your shoulder passengers down before stepping inside.");
        if (!p.onGround() || p.fallDistance > 0 || p.getAbilities().flying || FlightHarness.active(p)
                || p.isPassenger() || p.isVehicle() || p.isSleeping() || p.isFallFlying() || p.isUsingItem()
                || p.isOnFire() || p.hurtTime > 0 || (p.getLastHurtByMob() != null && p.tickCount - p.getLastHurtByMobTimestamp() < 200) || !p.getActiveEffects().isEmpty()
                || p.containerMenu != p.inventoryMenu || !p.inventoryMenu.getCarried().isEmpty()
                || !p.inventoryMenu.getCraftSlots().isEmpty() || !p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty()
                || !safe(p, p.serverLevel(), p.position()))
            return fail(p, "Stand on safe ground out of combat with empty hands, no effects and an empty crafting grid.");
        var gallery = p.server.getLevel(DIMENSION);
        if (gallery == null) return fail(p, "The gallery dimension is unavailable.");
        var outside = p.server.overworld();
        var rescue = nearby(p, outside, outside.getSharedSpawnPos(), true);
        if (rescue == null) return fail(p, "No safe emergency exit is available at world spawn.");
        BlockPos center = null;
        for (int i = 0; i < GalleryShell.LIMIT; i++) {
            var spot = GalleryShell.center(i);
            if (VISITS.values().stream().noneMatch(v -> v.center().equals(spot))
                    && gallery.players().stream().noneMatch(other -> other.distanceToSqr(Vec3.atCenterOf(spot)) < 1024)
                    && GalleryShell.prepare(gallery, spot)) {
                center = spot;
                break;
            }
        }
        if (center == null || !source.valid(p))
            return fail(p, "No protected aisle is available right now.");

        var address = new CompoundTag();
        address.putString("World", p.level().dimension().location().toString());
        address.putDouble("X", p.getX()); address.putDouble("Y", p.getY()); address.putDouble("Z", p.getZ());
        address.putFloat("Yaw", p.getYRot()); address.putFloat("Pitch", p.getXRot());
        address.putLong("Rescue", BlockPos.containing(rescue.at()).asLong());
        address.putUUID("Visit", UUID.randomUUID());
        p.getPersistentData().put(RETURN, address);
        source.level().getChunkSource().addRegionTicket(SOURCE, new ChunkPos(source.pos()), 0, p.getUUID());
        VISITS.put(p.getUUID(), new Visit(source, center, p.server.getTickCount() + DURATION));
        if (!move(p, gallery, Vec3.atBottomCenterOf(center.offset(0, 0, -9)), 0, 0)) {
            release(p.getUUID());
            if (!inside(p)) p.getPersistentData().remove(RETURN);
            return fail(p, "The crossing was interrupted.");
        }
        // Recheck after travel hooks, before the only stock read of this visit.
        if (!source.valid(p) || !VISITS.containsKey(p.getUUID())) {
            leave(p);
            return false;
        }
        var view = new GalleryView(address.getUUID("Visit"), center, Copperline.data(p).getBoolean(ADA),
                GalleryView.inspect(source.barrel()));
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p, view);
        p.sendSystemMessage(Component.literal("Two threads a finger apart outside. Twenty paces here."));
        return true;
    }

    private static boolean move(ServerPlayer player, ServerLevel world, Vec3 at, float yaw, float pitch) {
        if (crossing != null) return false;
        crossing = player;
        try {
            player.changeDimension(new DimensionTransition(world, at, Vec3.ZERO, yaw, pitch, DimensionTransition.DO_NOTHING));
            if (player.level() != world || player.position().distanceToSqr(at) > .0001) return false;
            player.fallDistance = 0;
            player.setDeltaMovement(Vec3.ZERO);
            return true;
        } finally { crossing = null; }
    }

    private static boolean safe(ServerPlayer p, ServerLevel level, Vec3 pos) {
        var feet = BlockPos.containing(pos);
        if (!level.getWorldBorder().isWithinBounds(feet) || level.isOutsideBuildHeight(feet)
                || !HubContent.safeHome(level, feet) || !level.getBlockState(feet).isAir()
                || !level.getBlockState(feet.above()).isAir()) return false;
        // A dry open trapdoor has full height but no floor underneath a centered player.
        // Also reject a return above a low ledge when the saved feet would miss it.
        var below = feet.below();
        var floor = level.getBlockState(below).getCollisionShape(level, below);
        double x = pos.x - below.getX(), z = pos.z - below.getZ();
        if (floor.toAabbs().stream().noneMatch(b -> b.maxY >= .5 && b.maxY <= 1
                && b.minX <= x && b.maxX >= x && b.minZ <= z && b.maxZ >= z)) return false;
        var box = p.getBoundingBox().move(pos.subtract(p.position()));
        return level.noCollision(p, box) && level.getEntities(p, box, e -> e instanceof Player).isEmpty();
    }

    private record Landing(ServerLevel world, Vec3 at) {}
    private static Landing landing(ServerPlayer p, CompoundTag address) {
        var id = ResourceLocation.tryParse(address.getString("World"));
        var world = id == null ? null : p.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        var pos = new Vec3(address.getDouble("X"), address.getDouble("Y"), address.getDouble("Z"));
        if (world != null && world.dimension() != DIMENSION && world.dimension() != MonsterArena.DIMENSION
                && world.dimension() != ProvingGround.DIMENSION && address.hasUUID("Visit")
                && Math.abs(pos.x) < 30_000_000 && Math.abs(pos.z) < 30_000_000 && Double.isFinite(pos.y)
                && !world.isOutsideBuildHeight(BlockPos.containing(pos))) {
            // Load only to land a returning player. Authorization of a visit never loads the source chunk.
            var original = BlockPos.containing(pos);
            world.getChunk(original);
            if (safe(p, world, pos) && StationEndpoint.canAccess(p, world, original, InteractionHand.MAIN_HAND))
                return new Landing(world, pos);
            var nearby = nearby(p, world, original, false);
            if (nearby != null) return nearby;
        }
        var outside = p.server.overworld();
        if (address.contains("Rescue", net.minecraft.nbt.Tag.TAG_LONG)) {
            var rescue = BlockPos.of(address.getLong("Rescue"));
            if (rescue.closerThan(outside.getSharedSpawnPos(), 12) && mayLandAtSpawn(p, outside, rescue)
                    && safe(p, outside, Vec3.atBottomCenterOf(rescue)))
                return new Landing(outside, Vec3.atBottomCenterOf(rescue));
        }
        return nearby(p, outside, outside.getSharedSpawnPos(), true);
    }

    // Vanilla spawn protection restricts building. It does not make the public spawn a forbidden arrival.
    static boolean mayLandAtSpawn(ServerPlayer p, ServerLevel level, BlockPos at) {
        if (!FTBChunksAPI.api().isManagerLoaded()) return false;
        var manager = FTBChunksAPI.api().getManager();
        var claim = manager.getChunk(new ChunkDimPos(level, at));
        return claim == null || ServerClaims.owns(level, at)
                || claim.getTeamData().getTeam().getId().equals(manager.getOrCreateData(p).getTeam().getId());
    }

    private static Landing nearby(ServerPlayer p, ServerLevel world, BlockPos origin, boolean spawn) {
        for (int r = 0; r <= 6; r++) for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
            for (int dy : new int[] {0, 1, -1, 2, -2, 3, -3}) {
                var at = origin.offset(dx, dy, dz);
                var candidate = Vec3.atBottomCenterOf(at);
                if (safe(p, world, candidate) && (spawn ? mayLandAtSpawn(p, world, at)
                        : StationEndpoint.canAccess(p, world, at, InteractionHand.MAIN_HAND)))
                    return new Landing(world, candidate);
            }
        }
        return null;
    }

    static boolean leave(ServerPlayer p) {
        if (!inside(p) || !p.isAlive() || crossing != null) return false;
        release(p.getUUID());
        var address = p.getPersistentData().getCompound(RETURN);
        var to = landing(p, address);
        float yaw = address.getFloat("Yaw"), pitch = address.getFloat("Pitch");
        if (to == null || !move(p, to.world(), to.at(), Float.isFinite(yaw) ? yaw : 0, Float.isFinite(pitch) ? pitch : 0))
            return fail(p, "Return blocked. Retrying automatically. You can also use /coppermine unfold.");
        p.getPersistentData().remove(RETURN);
        p.inventoryMenu.sendAllDataToRemote();
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(p.getInventory().selected));
        return true;
    }

    static void tick(ServerPlayer p, int now) {
        var visit = VISITS.get(p.getUUID());
        if (!inside(p)) {
            if (visit != null) release(p.getUUID());
            p.getPersistentData().remove(RETURN);
            return;
        }
        if (visit == null) {
            if (now % 20 == 0) leave(p);
            return;
        }
        if (now >= visit.expires() || !GalleryShell.contains(visit.center(), p.position())
                || Math.abs(p.getZ() - visit.center().getZ() - .5) > 10.5
                || !visit.source().valid(p) || p.containerMenu != p.inventoryMenu) {
            leave(p);
            return;
        }
        int remaining = (visit.expires() - now) / 20;
        if (remaining <= 15 && now % 20 == 0) p.displayClientMessage(Component.literal("Returning in " + remaining + " s").withStyle(ChatFormatting.GOLD), true);
    }

    @SubscribeEvent static void tick(ServerTickEvent.Post event) {
        int now = event.getServer().getTickCount();
        OFFERS.values().removeIf(o -> o.expires() < now);
        for (var p : event.getServer().getPlayerList().getPlayers())
            if (inside(p) || VISITS.containsKey(p.getUUID())) tick(p, now);
    }
    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        var id = event.getEntity().getUUID();
        release(id);
        OFFERS.remove(id);
    }
    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !inside(p)) p.getPersistentData().remove(RETURN);
    }
    @SubscribeEvent static void stopping(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
        java.util.List.copyOf(VISITS.keySet()).forEach(FoldGallery::release);
    }

    @SubscribeEvent static void stopped(ServerStoppedEvent event) { VISITS.clear(); OFFERS.clear(); }
    private static int toggleAda(ServerPlayer player) {
        var data = Copperline.data(player);
        boolean enabled = !data.getBoolean(ADA);
        data.putBoolean(ADA, enabled);
        player.sendSystemMessage(Component.literal(enabled ? "Gallery captions from Ada are on." : "Gallery captions from Ada are off."));
        return 1;
    }

    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND)
                .then(Commands.literal("fold").executes(c -> accept(c.getSource().getPlayerOrException()) ? 1 : 0)
                        .then(Commands.literal("ada").executes(c -> toggleAda(c.getSource().getPlayerOrException()))))
                .then(Commands.literal("unfold").executes(c -> leave(c.getSource().getPlayerOrException()) ? 1 : 0)));
    }
}
