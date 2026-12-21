package dev.zythis.coppermine;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Authoring sandboxes have no live override, campaign payout or persistent residency. */
@EventBusSubscriber(modid = "coppermine")
final class DungeonRehearsal {
    static final int BAYS = 4;
    private static final int WIDTH = DungeonArchitecture.COURT_MAX - DungeonArchitecture.COURT_MIN + 1;
    private static final int HEIGHT = DungeonArchitecture.COURT_HEADROOM + 1;
    private static final String RETURN = "RoomRehearsalReturn", GENERATION = "CopperlineRoomRehearsal";
    private static final Map<ServerLevel, Map<Integer, Run>> active = new WeakHashMap<>();
    private static final Map<ServerLevel, Map<UUID, UUID>> pending = new WeakHashMap<>();

    private record Run(UUID owner, UUID generation, BlockPos back, Direction facing, StructureTemplate draft, BlockPos seal) {}
    private DungeonRehearsal() {}

    static BlockPos origin(int slot) { return new BlockPos(32768 + slot * 192, 160, 32768); }

    static BoundingBox frame(int slot) {
        var o = origin(slot);
        return BoundingBox.fromCorners(o, o.offset(WIDTH - 1, HEIGHT - 1, WIDTH - 1));
    }

    static int slotAt(BlockPos pos) {
        int slot = Math.floorDiv(pos.getX() - 32768 + 12, 192);
        if (slot < 0 || slot >= BAYS) return -1;
        return frame(slot).inflatedBy(12).isInside(pos) ? slot : -1;
    }

    static boolean inBay(ServerLevel level, BlockPos pos) {
        if (level.dimension() != ProvingGround.DIMENSION) return false;
        int slot = slotAt(pos);
        return slot >= 0 && claimed(ProvingGroundSite.State.of(level), slot);
    }

    private static boolean claimed(ProvingGroundSite.State state, int slot) { return (state.rehearsalBays & (1 << slot)) != 0; }

    private static Run at(ServerLevel level, BlockPos pos) {
        return active.getOrDefault(level, Map.of()).get(slotAt(pos));
    }

    static boolean activeSeal(ServerLevel level, BlockPos seal) {
        if (!inBay(level, seal)) return true;
        var run = at(level, seal);
        return run != null && run.seal.equals(seal);
    }

    static boolean participant(ServerLevel level, BlockPos seal, ServerPlayer player) {
        if (!inBay(level, seal)) return !player.isCreative();
        var run = at(level, seal);
        return run != null && run.seal.equals(seal) && run.owner.equals(player.getUUID()) && player.isCreative();
    }

    private static boolean otherAuthorsBay(ServerPlayer player, BlockPos pos) {
        if (!inBay(player.serverLevel(), pos)) return false;
        var run = at(player.serverLevel(), pos);
        return run == null || !run.owner.equals(player.getUUID()) || !player.isCreative();
    }

    @SubscribeEvent static void useBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && otherAuthorsBay(player, event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent static void breakBlock(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && otherAuthorsBay(player, event.getPos())) event.setCanceled(true);
    }

    @SubscribeEvent static void damage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !ProvingGround.inside(player)) return;
        var target = event.getEntity();
        var marker = target.getPersistentData().getCompound(SurveyVault.MARK);
        var home = marker.contains("Seal") ? BlockPos.of(marker.getLong("Seal")) : target.blockPosition();
        if (otherAuthorsBay(player, home)) event.setCanceled(true);
    }

    @SubscribeEvent static void loot(LivingDropsEvent event) {
        if (event.getEntity().getPersistentData().hasUUID(GENERATION)) event.setCanceled(true);
    }

    @SubscribeEvent static void experience(LivingExperienceDropEvent event) {
        if (event.getEntity().getPersistentData().hasUUID(GENERATION)) event.setCanceled(true);
    }

    static String start(ServerPlayer player, ProvingGroundSite.Plot source, StructureTemplate draft) {
        var level = player.serverLevel();
        if (!ProvingGround.inside(player) || !ProvingGround.allowed(player) || !player.isCreative() || !source.dungeon()
            || !ProvingGroundSite.State.of(level).plots.contains(source))
            return "Visit a dungeon plot's Schematic Table in Proving Ground Creative to try your edits.";
        try { DungeonRoomEdits.validate(draft, true); }
        catch (IOException error) { return error.getMessage(); }
        var slots = active.computeIfAbsent(level, ignored -> new HashMap<>());
        if (slots.values().stream().anyMatch(run -> run.owner.equals(player.getUUID())))
            return "Your tryout is already open. Use /coppermine qa tryout restart or leave.";
        var requests = pending.computeIfAbsent(level, ignored -> new HashMap<>());
        if (requests.containsKey(player.getUUID())) return "An empty rehearsal site is already being checked.";
        var state = ProvingGroundSite.State.of(level);
        for (int i = 0; i < BAYS; i++)
            if (!slots.containsKey(i) && claimed(state, i)) return openCopy(level, player, source, draft, i);
        var request = UUID.randomUUID();
        requests.put(player.getUUID(), request);
        return findSite(player, source, draft, request, 0);
    }

    private static String findSite(ServerPlayer player, ProvingGroundSite.Plot source, StructureTemplate draft, UUID request, int first) {
        var level = player.serverLevel();
        var requests = pending.get(level);
        var slots = active.get(level);
        for (int i = first; i < BAYS; i++) {
            if (slots.containsKey(i)) continue;
            final int slot = i;
            var box = frame(slot).inflatedBy(12);
            var chunks = ProvingGroundSite.chunks(box);
            // Loading blocks alone misses old armor stands and other saved entities. Use the drafting queue's chunk tickets.
            var work = new ProvingGroundSite.Task(chunks, () -> {
                if (!request.equals(requests.get(player.getUUID()))) return;
                if (player.isRemoved() || player.serverLevel() != level || !player.isCreative() || !ProvingGround.allowed(player)
                    || player.distanceToSqr(Vec3.atCenterOf(source.table(ProvingGroundSite.floor(level)))) > 16 * 16) {
                    requests.remove(player.getUUID());
                    if (!player.isRemoved() && player.serverLevel() == level)
                        player.sendSystemMessage(Component.literal("Rehearsal cancelled. Use Try room again in Creative at the Schematic Table."));
                    return;
                }
                String message;
                if (!slots.containsKey(slot) && reserve(level, ProvingGroundSite.State.of(level), slot, box)) {
                    requests.remove(player.getUUID());
                    // Commit first ownership before placing blocks. An interrupted copy can then be rebuilt on restart.
                    level.getDataStorage().save();
                    message = openCopy(level, player, source, draft, slot);
                } else message = findSite(player, source, draft, request, slot + 1);
                player.sendSystemMessage(Component.literal(message));
            });
            ProvingGroundSite.queueReview(new ProvingGroundSite.Job("room rehearsal", level, List.of(work), () -> {}));
            return "Checking for a clear rehearsal site. Stay near the Schematic Table.";
        }
        requests.remove(player.getUUID());
        return "All four rehearsal sites are in use, already built on, or unavailable. Existing builds were preserved.";
    }

    /** A missing bit in an older save means this is ordinary player land. Fail closed on unloaded entity sections. */
    static boolean reserve(ServerLevel level, ProvingGroundSite.State state, int slot, BoundingBox box) {
        if (claimed(state, slot)) return true;
        for (var chunk : ProvingGroundSite.chunks(box))
            if (level.getChunkSource().getChunkNow(chunk.x, chunk.z) == null || !level.areEntitiesLoaded(chunk.toLong())) return false;
        var area = AABB.of(box);
        if (!level.getEntities((Entity)null, area, e -> true).isEmpty()) return false;
        for (var pos : BlockPos.betweenClosed(box.minX(),box.minY(),box.minZ(),box.maxX(),box.maxY(),box.maxZ()))
            if (!level.getBlockState(pos).isAir()) return false;
        state.rehearsalBays |= 1 << slot;
        state.setDirty();
        return true;
    }

    private static String openCopy(ServerLevel level, ServerPlayer player, ProvingGroundSite.Plot source, StructureTemplate draft, int slot) {
        var seal = draft.filterBlocks(origin(slot),new StructurePlaceSettings(),ExpeditionContent.VAULT.get()).getFirst().pos();
        var run = new Run(player.getUUID(),UUID.randomUUID(), source.front(ProvingGroundSite.floor(level)),
            source.westFront() ? Direction.EAST : Direction.NORTH, draft, seal);
        return install(level,player,active.get(level),slot,run);
    }

    private static String install(ServerLevel level, ServerPlayer player, Map<Integer, Run> slots, int slot, Run run) {
        if (!claimed(ProvingGroundSite.State.of(level), slot)) return "This site is outside the reserved rehearsal grounds.";
        var previous = slots.remove(slot);
        if (previous != null) discardRoster(level, previous.seal);
        clear(level, slot);
        slots.put(slot, run);
        var o = origin(slot);
        var vault = placeCopy(level, o, run.seal, run.draft);
        if (vault == null) {
            slots.remove(slot);
            clear(level, slot);
            returnToPlot(player);
            return "The test copy could not load its survey seal.";
        }
        BlockPos spawn = entrance(level, vault);
        if (spawn == null) {
            slots.remove(slot);
            clear(level, slot);
            returnToPlot(player);
            return "The trigger has no clear standing space over a solid floor. Check the room's entrance.";
        }
        ProvingGround.saved(player).putLong(RETURN, run.back.asLong());
        ProvingGround.saved(player).putFloat(RETURN + "Yaw", run.facing.toYRot());
        player.closeContainer();
        float yaw = vault.rotation().rotate(Direction.EAST).toYRot();
        if (DungeonArena.steward(vault.definition().id()) != null) {
            var host = vault.at(DungeonArena.LECTERN);
            yaw = (float)Math.toDegrees(Math.atan2(spawn.getX()-host.getX(), host.getZ()-spawn.getZ()));
        }
        player.teleportTo(level, spawn.getX() + .5, spawn.getY(), spawn.getZ() + .5, yaw, 0);
        var actions = Component.literal("Room rehearsal  ").append(action("[Restart]", "restart")).append("  ").append(action("[Return to plot]", "leave"));
        player.sendSystemMessage(actions);
        return "Testing your current edits in Creative. Work the relays and waves here. The campaign purse stays sealed.";
    }

    static SurveyVaultEntity placeCopy(ServerLevel level, BlockPos origin, BlockPos seal, StructureTemplate draft) {
        boolean placed = draft.placeInWorld(level, origin, origin, new StructurePlaceSettings().setIgnoreEntities(true),
            level.random, Block.UPDATE_CLIENTS);
        return placed && level.getBlockEntity(seal) instanceof SurveyVaultEntity vault && vault.definition() != null ? vault : null;
    }

    static BlockPos entrance(ServerLevel level, SurveyVaultEntity vault) {
        var area = vault.definition().trigger().at(vault.getBlockPos(), vault.rotation());
        var host = DungeonArena.steward(vault.definition().id()) == null ? null : vault.at(DungeonArena.LECTERN);
        var center = host == null ? area.getCenter() : Vec3.atCenterOf(host.relative(vault.rotation().rotate(Direction.WEST), 3));
        BlockPos best = null;
        double closest = Double.MAX_VALUE;
        for (var pos : BlockPos.betweenClosed(BlockPos.containing(area.minX,area.minY,area.minZ),
                BlockPos.containing(area.maxX - 1,area.maxY - 1,area.maxZ - 1))) {
            double distance = pos.distToCenterSqr(center);
            if (host != null && Math.hypot(host.getX()-pos.getX(),host.getZ()-pos.getZ()) < 2) continue;
            if (distance >= closest || !level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)
                || !level.getFluidState(pos).isEmpty() || !level.getFluidState(pos.above()).isEmpty()) continue;
            var body = new AABB(pos.getX()+.2,pos.getY(),pos.getZ()+.2,pos.getX()+.8,pos.getY()+1.8,pos.getZ()+.8);
            if (SurveyVaultEntity.fullyInside(area, body) && level.noCollision(body)) {
                best = pos.immutable();
                closest = distance;
            }
        }
        return best;
    }

    private static Component action(String label, String verb) {
        return Component.literal(label).withStyle(s -> s.withUnderlined(true).withClickEvent(
            new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/coppermine qa tryout " + verb)));
    }

    private static void clear(ServerLevel level, int slot) {
        if (!claimed(ProvingGroundSite.State.of(level), slot)) return;
        var box = frame(slot);
        var ledger = SurveyVault.Ledger.of(level);
        for (long key : java.util.List.copyOf(ledger.sites.keySet())) {
            var seal = BlockPos.of(key);
            if (!box.isInside(seal)) continue;
            discardRoster(level, seal);
            ledger.sites.remove(key);
            ledger.setDirty();
        }
        ProvingGroundSite.wipe(level, box, ProvingGroundSite.floor(level));
    }

    static void discardRoster(ServerLevel level, BlockPos seal) {
        for (int index = -1; index < 12; index++) {
            var actor = level.getEntity(SurveyVault.guardId(level, seal, index));
            if (actor != null) actor.discard();
        }
    }

    private static void returnToPlot(ServerPlayer player) {
        var data = ProvingGround.saved(player);
        if (!data.contains(RETURN)) return;
        if (ProvingGround.inside(player)) {
            var p = BlockPos.of(data.getLong(RETURN));
            player.teleportTo(player.serverLevel(), p.getX()+.5, p.getY(), p.getZ()+.5, data.getFloat(RETURN + "Yaw"), 0);
        }
        data.remove(RETURN);
        data.remove(RETURN + "Yaw");
    }

    static String control(ServerPlayer player, boolean restart) {
        var level = player.server.getLevel(ProvingGround.DIMENSION);
        if (level != null) {
            var requests = pending.get(level);
            if (requests != null && requests.remove(player.getUUID()) != null) return "Rehearsal cancelled.";
            var slots = active.get(level);
            if (slots != null) for (int i = 0; i < BAYS; i++) {
                var run = slots.get(i);
                if (run == null || !run.owner.equals(player.getUUID())) continue;
                if (restart && player.serverLevel() == level && player.isCreative())
                    return install(level, player, slots, i, new Run(run.owner, UUID.randomUUID(),run.back,run.facing,run.draft,run.seal));
                slots.remove(i);
                discardRoster(level, run.seal);
                returnToPlot(player);
                clear(level, i);
                return "Rehearsal closed.";
            }
        }
        returnToPlot(player);
        return "You have no active room rehearsal.";
    }

    static LiteralArgumentBuilder<CommandSourceStack> commands() {
        var trial = Commands.literal("tryout");
        for (String verb : new String[]{"restart", "leave"})
            trial.then(Commands.literal(verb).executes(ctx -> {
                var player = ctx.getSource().getPlayerOrException();
                player.sendSystemMessage(Component.literal(control(player, verb.equals("restart"))));
                return 1;
            }));
        return trial;
    }

    @SubscribeEvent static void leave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) controlIfNeeded(player);
    }

    @SubscribeEvent static void moved(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) controlIfNeeded(player);
    }

    private static void controlIfNeeded(ServerPlayer player) {
        var level = player.server.getLevel(ProvingGround.DIMENSION);
        if (ProvingGround.saved(player).contains(RETURN) || pending.getOrDefault(level, Map.of()).containsKey(player.getUUID()))
            control(player,false);
    }

    @SubscribeEvent static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !ProvingGround.inside(player) || player.tickCount % 10 != 0) return;
        boolean visiting = inBay(player.serverLevel(), player.blockPosition());
        boolean recorded = ProvingGround.saved(player).contains(RETURN);
        if (!visiting && !recorded) return;
        var run = at(player.serverLevel(), player.blockPosition());
        if (run != null && run.owner.equals(player.getUUID()) && player.isCreative()) return;
        if (recorded) control(player, false);
        else ProvingGround.move(player, ProvingGroundSite.hallStand(ProvingGroundSite.hallCenter(ProvingGroundSite.floor(player.serverLevel()))));
    }

    /** Guards and stewards from an interrupted run cannot appear in a fresh copy with the same seal coordinates. */
    @SubscribeEvent static void actor(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != ProvingGround.DIMENSION) return;
        Entity entity = event.getEntity();
        var tag = entity.getPersistentData();
        BlockPos seal;
        if (tag.contains(SurveyVault.MARK)) seal = BlockPos.of(tag.getCompound(SurveyVault.MARK).getLong("Seal"));
        else if (tag.contains(DungeonArena.HOME)) seal = BlockPos.of(tag.getLong(DungeonArena.HOME));
        else return;
        if (!inBay(level, seal)) return;
        var run = at(level, seal);
        if (run == null || !run.seal.equals(seal) || (event.loadedFromDisk()
            && (!tag.hasUUID(GENERATION) || !run.generation.equals(tag.getUUID(GENERATION))))) {
            event.setCanceled(true);
        } else {
            tag.putUUID(GENERATION, run.generation);
            if (entity instanceof Mob guard && tag.contains(SurveyVault.MARK)) {
                var author = level.getPlayerByUUID(run.owner);
                if (author != null) guard.setTarget(author);
            }
        }
    }
}
