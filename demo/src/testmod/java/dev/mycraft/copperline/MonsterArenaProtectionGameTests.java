package dev.mycraft.copperline;

import com.mojang.authlib.GameProfile;
import dev.architectury.event.CompoundEventResult;
import dev.ftb.mods.ftbchunks.api.ChunkTeamData;
import dev.ftb.mods.ftbchunks.api.ClaimResult;
import dev.ftb.mods.ftbchunks.api.ClaimedChunk;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.FTBChunksProperties;
import dev.ftb.mods.ftbchunks.api.Protection;
import dev.ftb.mods.ftbchunks.api.event.ClaimedChunkEvent;
import dev.ftb.mods.ftbchunks.data.ChunkTeamDataImpl;
import dev.ftb.mods.ftbchunks.data.ClaimedChunkImpl;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftblibrary.snbt.SNBT;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.api.Team;
import dev.ftb.mods.ftbteams.api.TeamRank;
import dev.ftb.mods.ftbteams.api.property.PrivacyMode;
import dev.ftb.mods.ftbteams.data.AbstractTeam;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Real FTB claims and native block, item, combat, pickup and explosion routes in the arena dimension. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class MonsterArenaProtectionGameTests {
    private static final InteractionHand MAIN = InteractionHand.MAIN_HAND;

    @GameTest(template = "test_room", batch = "arena_protection", timeoutTicks = 100)
    public static void arenaEntryClaimsTheWholeFootprintForServerWithoutChangingVisitorTeamsOrQuotas(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var visitor = new VisitorState(player);
        var manager = FTBChunksAPI.api().getManager(); var forced = forcedClaims(); var vanillaForced = new HashSet<>(scope.arena.getForcedChunks());
        var before = claims(); int teamsBeforeLookup = FTBTeamsAPI.api().getManager().getTeams().size();
        ServerClaims.team(player.server);
        h.assertTrue(FTBTeamsAPI.api().getManager().getTeams().size() == teamsBeforeLookup, "A server-team lookup created a team");
        var home = scope.reserve(player);
        h.assertTrue(MonsterArena.enter(player), "Protected arena entry failed");
        var expected = footprint(scope.arena, home); var owner = ServerClaims.team(player.server).orElseThrow();
        h.assertTrue(owner.isServerTeam() && owner.getId().equals(ServerClaims.TEAM_ID)
                && !owner.getMembers().contains(player.getUUID()) && expected.size() == 16,
                "Arena ownership is not the dedicated server team or changed visitor membership");
        for (var at : expected) {
            var chunk = manager.getChunk(at);
            h.assertTrue(chunk != null && chunk.getTeamData().getTeam().getId().equals(owner.getId())
                    && !chunk.isForceLoaded() && !chunk.isActuallyForceLoaded(),
                    "Arena footprint has an unprotected, player-owned or force-loaded chunk: " + at);
        }
        var added = new HashSet<>(claims().keySet()); added.removeAll(before.keySet());
        h.assertTrue(added.equals(new HashSet<>(expected)), "Entry claimed outside the arena footprint or left a coverage hole");
        var after = claims(); var run = MonsterArena.saved(player).getUUID("Run");
        h.assertTrue(MonsterArena.enter(player) && run.equals(MonsterArena.saved(player).getUUID("Run")),
                "Repeated entry restarted the active encounter");
        MonsterArena.leave(player); h.assertTrue(MonsterArena.finishReturn(player), "First protected return failed");
        h.assertTrue(MonsterArena.enter(player) && home.equals(MonsterArena.home(player)) && after.equals(claims()),
                "Re-entry replaced persistent claims or allocated a different arena");
        h.assertTrue(visitor.same(player) && forced.equals(forcedClaims()) && vanillaForced.equals(scope.arena.getForcedChunks()),
                "Server protection changed visitor team/ranks, claim quotas, existing claims or force-loading");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "arena_protection", timeoutTicks = 160)
    public static void nativeBlockAndFakePlayerEditsFailWhileMasonryAimedPistolAndFoodUseStillWork(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); scope.enter(player);
        scope.whenReady(player, () -> {
            var level = player.serverLevel(); var floor = player.blockPosition().north(2).below();
            var before = level.getBlockState(floor); var build = floor.above();
            h.assertTrue(!before.isAir() && level.isEmptyBlock(build), "Native edit fixture is not a clear floor placement");
            var manager = FTBChunksAPI.api().getManager();
            h.assertTrue(manager.shouldPreventInteraction(player, MAIN, floor, Protection.EDIT_BLOCK, null)
                    && manager.shouldPreventInteraction(player, MAIN, floor, Protection.INTERACT_BLOCK, null),
                    "FTB did not deny ordinary arena block edit and interaction");
            player.setItemInHand(MAIN, new ItemStack(Items.NETHERITE_PICKAXE));
            h.assertTrue(!player.gameMode.destroyBlock(floor) && level.getBlockState(floor).equals(before),
                    "Native player breaking changed protected arena masonry");
            var blocks = new ItemStack(Items.OAK_PLANKS, 3); player.setItemInHand(MAIN, blocks);
            var hit = top(floor);
            player.gameMode.useItemOn(player, level, blocks, MAIN, hit);
            h.assertTrue(level.isEmptyBlock(build) && blocks.getCount() == 3, "Native placement changed a protected block or spent its item");
            var fake = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ArenaAutomation"));
            fake.setGameMode(GameType.SURVIVAL); fake.moveTo(player.position());
            fake.setItemInHand(MAIN, new ItemStack(Items.NETHERITE_PICKAXE));
            h.assertTrue(manager.shouldPreventInteraction(fake, MAIN, floor, Protection.EDIT_BLOCK, null)
                    && !fake.gameMode.destroyBlock(floor), "An untrusted fake player edited server-owned masonry");
            var fakeBlocks = new ItemStack(Items.OAK_PLANKS, 2); fake.setItemInHand(MAIN, fakeBlocks);
            fake.gameMode.useItemOn(fake, level, fakeBlocks, MAIN, hit);
            h.assertTrue(level.getBlockState(floor).equals(before) && level.isEmptyBlock(build) && fakeBlocks.getCount() == 2,
                    "Fake-player native placement changed the protected arena");

            var pistol = new ItemStack(FlintlockContent.PISTOL.get()); PistolProgression.identify(pistol);
            player.setItemInHand(MAIN, pistol); player.getInventory().setItem(1, new ItemStack(FlintlockContent.CARTRIDGE.get(), 2));
            h.assertTrue(!manager.shouldPreventInteraction(player, MAIN, floor, Protection.RIGHT_CLICK_ITEM, null),
                    "FTB treated the pistol's ordinary item use as a forbidden block edit");
            h.assertTrue(player.gameMode.useItemOn(player, level, pistol, MAIN, hit) == InteractionResult.FAIL,
                    "The protected masonry interaction unexpectedly bypassed FTB");
            // The client sees PASS for masonry with these items: FTB's block hook is ServerPlayer-only.
            // It therefore sends UseItemOn then UseItem; the server's first FAIL does not suppress the second packet.
            h.assertTrue(player.gameMode.useItem(player, level, pistol, MAIN).consumesAction() && player.isUsingItem(),
                    "A denied block interaction prevented the following native pistol reload");
            for (int i = 0; i < FlintlockPistol.reloadTicks(pistol); i++) player.doTick();
            player.releaseUsingItem();
            h.assertTrue(FlintlockPistol.loaded(pistol) && player.getInventory().getItem(1).getCount() == 1,
                    "Protected-area reload did not consume exactly one cartridge");
            var victim = scope.mob(EntityType.HUSK, player.position().add(0, 0, -3), 1);
            player.setYRot(180); player.setXRot(0);
            player.gameMode.useItemOn(player, level, pistol, MAIN, hit);
            h.assertTrue(player.gameMode.useItem(player, level, pistol, MAIN).consumesAction(),
                    "Aimed native pistol trigger was blocked by the server claim");
            var shots = level.getEntitiesOfClass(FlintlockShot.class, player.getBoundingBox().inflate(8), shot -> shot.getOwner() == player);
            h.assertTrue(shots.size() == 1, "Native protected-area trigger did not create exactly one projectile");
            var shot = scope.entity(shots.getFirst());
            for (int i = 0; i < 6 && !shot.isRemoved(); i++) shot.tick();
            h.assertTrue(victim.isDeadOrDying() && !FlintlockPistol.loaded(pistol) && pistol.getDamageValue() == 1,
                    "Server claims blocked native pistol collision damage or changed paid-shot consumption");

            var food = new ItemStack(Items.BREAD, 2); player.setItemInHand(MAIN, food);
            player.getFoodData().setFoodLevel(10); player.getFoodData().setSaturation(0);
            player.gameMode.useItemOn(player, level, food, MAIN, hit);
            h.assertTrue(player.gameMode.useItem(player, level, food, MAIN).consumesAction(),
                    "Aimed food use was blocked after the denied masonry interaction");
            for (int i = 0; i < 33; i++) player.doTick();
            h.assertTrue(food.getCount() == 1 && player.getFoodData().getFoodLevel() > 10
                    && level.getBlockState(floor).equals(before) && level.isEmptyBlock(build),
                    "Food failed to finish or ordinary item use mutated protected terrain");
        });
    }

    @GameTest(template = "test_room", batch = "arena_protection", timeoutTicks = 160)
    public static void privateServerClaimsPermitHostileMeleeArrowsAndNativeLootAndExperiencePickup(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); scope.enter(player);
        scope.whenReady(player, () -> {
            player.setItemInHand(MAIN, new ItemStack(Items.IRON_SWORD));
            // ServerPlayer.tick ages spawn immunity; doTick applies equipment and advances attack strength.
            for (int i = 0; i < 65; i++) { player.tick(); player.doTick(); }
            var level = player.serverLevel(); var attacker = scope.mob(EntityType.ZOMBIE, player.position().add(3, 0, 0), 40);
            player.setHealth(player.getMaxHealth()); player.invulnerableTime = 0;
            float beforeMelee = player.getHealth();
            h.assertTrue(attacker.doHurtTarget(player) && player.getHealth() < beforeMelee,
                    "Server ownership made the visitor immune to native hostile melee");
            player.invulnerableTime = 0; float beforeArrow = player.getHealth();
            var arrow = scope.entity(new Arrow(level, attacker, new ItemStack(Items.ARROW), null));
            arrow.setPos(player.getX(), player.getY() + 1, player.getZ() - 3);
            arrow.setNoGravity(true); arrow.setBaseDamage(2); arrow.setDeltaMovement(new Vec3(0, 0, 1.5));
            h.assertTrue(level.addFreshEntity(arrow), "Hostile arrow could not join the claimed arena");
            for (int i = 0; i < 6 && !arrow.isRemoved(); i++) arrow.tick();
            h.assertTrue(player.getHealth() < beforeArrow && !MonsterArena.saved(player).getBoolean("Ending"),
                    "Server protection blocked a real hostile projectile or converted harmless damage into defeat");

            var victim = scope.mob(EntityType.HUSK, player.position().add(0, 0, -2), 1);
            victim.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.DIAMOND)); victim.setDropChance(EquipmentSlot.HEAD, 2);
            h.assertTrue(player.getAttributeValue(Attributes.ATTACK_DAMAGE) >= 6 && player.getAttackStrengthScale(.5f) >= .99,
                    "Native melee fixture has not applied its sword attributes and charged its attack");
            player.attack(victim);
            h.assertTrue(victim.isDeadOrDying(), "Player melee could not kill an ordinary hostile in the server claim");
            var drops = level.getEntitiesOfClass(ItemEntity.class, victim.getBoundingBox().inflate(2), item -> item.getItem().is(Items.DIAMOND));
            h.assertTrue(drops.size() == 1, "Native guaranteed hostile loot was suppressed or duplicated");
            var drop = scope.entity(drops.getFirst()); drop.setNoPickUpDelay(); drop.playerTouch(player);
            h.assertTrue(drop.isRemoved() && player.getInventory().countItem(Items.DIAMOND) == 1,
                    "FTB server ownership prevented native loot pickup");
            var orbs = level.getEntitiesOfClass(ExperienceOrb.class, victim.getBoundingBox().inflate(2));
            h.assertTrue(!orbs.isEmpty(), "Native player kill did not produce experience inside the claim");
            int beforeXp = player.totalExperience;
            for (var orb : orbs) { scope.entity(orb); player.takeXpDelay = 0; orb.playerTouch(player); }
            h.assertTrue(player.totalExperience > beforeXp, "Server claims prevented native experience pickup");
        });
    }

    @GameTest(template = "test_room", batch = "arena_protection", timeoutTicks = 100)
    public static void foreignClaimRefusesEntryBeforeConstructionAndPreservesEveryPriorClaim(GameTestHelper h) {
        var scope = new Scope(h); var visitor = scope.actor(); var foreign = scope.actor();
        var home = scope.reserve(visitor); var points = footprint(scope.arena, home);
        var foreignData = FTBChunksAPI.api().getManager().getOrCreateData(foreign);
        var claimed = foreignData.claim(scope.source(), points.getLast(), false);
        h.assertTrue(claimed.isSuccess(), "Foreign claim fixture was rejected: " + claimed.getResultId());
        scope.block(home, Blocks.DIAMOND_BLOCK.defaultBlockState());
        var untouched = home.offset(1, -1, 0); var untouchedBefore = scope.arena.getBlockState(untouched);
        var before = claims(); var foreignBefore = new VisitorState(foreign); var origin = visitor.position();
        h.assertTrue(!MonsterArena.enter(visitor) && visitor.level() == h.getLevel() && visitor.position().equals(origin)
                && !MonsterArena.active(visitor) && MonsterArena.session(visitor) == null,
                "A foreign claim allowed arena entry or stranded a partial run");
        h.assertTrue(before.equals(claims()) && foreignBefore.same(foreign)
                && scope.arena.getBlockState(home).is(Blocks.DIAMOND_BLOCK)
                && scope.arena.getBlockState(untouched).equals(untouchedBefore)
                && !MonsterArena.Homes.of(visitor.server).built(visitor.getUUID()),
                "Claim conflict stole/partially claimed land, charged the foreign team or built terrain before refusal");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "arena_protection", timeoutTicks = 100)
    public static void aLateNativeClaimVetoRollsBackOnlyThisAttemptAndPreservesItsPriorServerClaim(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var home = scope.reserve(player);
        var positions = footprint(scope.arena, home); var first = positions.getFirst(); var last = positions.getLast();
        h.assertTrue(ServerClaims.protect(scope.arena, new AABB(first.x() * 16, 0, first.z() * 16,
                first.x() * 16 + 16, 1, first.z() * 16 + 16)), "Pre-existing server claim fixture failed");
        var before = claims(); var forced = forcedClaims(); var visits = new HashMap<ChunkDimPos, Integer>(); int[] committed = {0};
        ClaimedChunkEvent.Before veto = (source, claim) -> {
            if (claim.getTeamData().getTeam().getId().equals(ServerClaims.TEAM_ID) && positions.contains(claim.getPos())) {
                int seen = visits.merge(claim.getPos(), 1, Integer::sum);
                if (claim.getPos().equals(last) && seen >= 2)
                    return CompoundEventResult.interruptFalse(ClaimResult.customProblem("arena_native_commit_veto"));
            }
            return CompoundEventResult.pass();
        };
        ClaimedChunkEvent.After after = (source, claim) -> { if (positions.contains(claim.getPos())) committed[0]++; };
        ClaimedChunkEvent.BEFORE_CLAIM.register(veto); ClaimedChunkEvent.AFTER_CLAIM.register(after);
        try {
            h.assertTrue(!ServerClaims.protect(scope.arena, MonsterArenaSite.bounds(home))
                    && visits.getOrDefault(last, 0) == 2 && committed[0] > 0,
                    "The fixture did not exercise a real commit-time veto after successful simulation and partial claims");
            h.assertTrue(before.equals(claims()) && forced.equals(forcedClaims()),
                    "Rollback removed pre-existing ownership/force-loading or left partially claimed arena land");
        } finally {
            ClaimedChunkEvent.BEFORE_CLAIM.unregister(veto); ClaimedChunkEvent.AFTER_CLAIM.unregister(after);
        }
        h.assertTrue(ServerClaims.protect(scope.arena, MonsterArenaSite.bounds(home)), "A rolled-back native claim operation could not be retried");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "arena_protection", timeoutTicks = 100)
    public static void throwingNativeClaimAndUnclaimCallbacksCannotLeavePartialOrCachedOwnership(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var foreign = scope.actor(); var home = scope.reserve(player);
        var positions = footprint(scope.arena, home); var prior = positions.getFirst();
        h.assertTrue(ServerClaims.protect(scope.arena, new AABB(prior.x() * 16, 0, prior.z() * 16,
                prior.x() * 16 + 16, 1, prior.z() * 16 + 16)), "Prior server claim fixture failed");
        var foreignAt = new ChunkDimPos(scope.arena.dimension(), positions.getLast().x() + 2, positions.getLast().z() + 2);
        var manager = FTBChunksAPI.api().getManager();
        h.assertTrue(manager.getChunk(foreignAt) == null, "Foreign fixture overlaps an existing claim");
        scope.newClaims.add(foreignAt);
        h.assertTrue(manager.getOrCreateData(foreign).claim(scope.source(), foreignAt, false).isSuccess(), "Foreign fixture could not claim");
        var data = (ChunkTeamDataImpl) manager.getOrCreateData(ServerClaims.team(player.server).orElseThrow());
        var before = claims(); var cachedBefore = data.getClaimedChunks().stream().map(ClaimedChunk::getPos).collect(java.util.stream.Collectors.toSet());
        var savedBefore = savedClaimKeys(data); var foreignBefore = new VisitorState(foreign); int[] committed = {0}, unwound = {0};
        ClaimedChunkEvent.After claimFailure = (source, claim) -> {
            if (claim.getTeamData().getTeam().getId().equals(ServerClaims.TEAM_ID) && positions.contains(claim.getPos())) {
                // First new position commits; the next is registered before this native callback throws.
                if (++committed[0] == 2) {
                    claim.getTeamData().getClaimedChunks(); // Prime the cache with both partial claims.
                    throw new IllegalStateException("Fixture AFTER_CLAIM failure");
                }
            }
        };
        ClaimedChunkEvent.After unclaimFailure = (source, claim) -> {
            if (claim.getTeamData().getTeam().getId().equals(ServerClaims.TEAM_ID)
                    && positions.contains(claim.getPos()) && !claim.getPos().equals(prior)) {
                unwound[0]++;
                // Native unregister has happened, but cache invalidation, dirty state and sync have not.
                throw new IllegalStateException("Fixture AFTER_UNCLAIM failure");
            }
        };
        ClaimedChunkEvent.AFTER_CLAIM.register(claimFailure); ClaimedChunkEvent.AFTER_UNCLAIM.register(unclaimFailure);
        try {
            boolean protectedSite = false;
            try { protectedSite = ServerClaims.protect(scope.arena, MonsterArenaSite.bounds(home)); }
            catch (RuntimeException failure) { h.fail("A native callback exception escaped claim rollback: " + failure.getMessage()); }
            h.assertTrue(!protectedSite && committed[0] == 2 && unwound[0] == 2,
                    "Throwing callbacks did not exercise both partial-claim rollback steps");
            h.assertTrue(before.equals(claims()) && foreignBefore.same(foreign)
                    && cachedBefore.equals(data.getClaimedChunks().stream().map(ClaimedChunk::getPos).collect(java.util.stream.Collectors.toSet()))
                    && savedBefore.equals(savedClaimKeys(data)),
                    "Callback failure removed prior ownership or left new claims in the manager, team cache or serialized data");
        } finally {
            ClaimedChunkEvent.AFTER_CLAIM.unregister(claimFailure); ClaimedChunkEvent.AFTER_UNCLAIM.unregister(unclaimFailure);
        }
        h.assertTrue(ServerClaims.protect(scope.arena, MonsterArenaSite.bounds(home)) && foreignBefore.same(foreign),
                "Exception recovery prevented a clean retry or changed the unrelated foreign team");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "arena_protection", timeoutTicks = 100)
    public static void legacyArenaBackfillKeepsItsGeometryAndNativeTeamAndClaimSerialization(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var home = scope.reserve(player);
        MonsterArenaSite.build(scope.arena, home); MonsterArena.Homes.of(player.server).markBuilt(player.getUUID());
        scope.block(home, Blocks.CHISELED_QUARTZ_BLOCK.defaultBlockState());
        h.assertTrue(footprint(scope.arena, home).stream().noneMatch(at -> FTBChunksAPI.api().getManager().getChunk(at) != null),
                "Legacy fixture was already claimed");
        h.assertTrue(MonsterArena.enter(player) && scope.arena.getBlockState(home).is(Blocks.CHISELED_QUARTZ_BLOCK),
                "Existing arena was not backfilled or was rebuilt over existing geometry");
        var owner = ServerClaims.team(player.server).orElseThrow(); var teamTag = ((AbstractTeam) owner).serializeNBT(player.registryAccess());
        var parsed = SNBT.readLines(SNBT.writeLines(teamTag));
        h.assertTrue(parsed != null && parsed.equals(teamTag) && parsed.getString("id").equals(ServerClaims.TEAM_ID.toString())
                && parsed.getString("type").equals("server") && parsed.getCompound("extra").getBoolean(ServerClaims.MARKER)
                && owner.getProperty(FTBChunksProperties.BLOCK_EDIT_MODE) == PrivacyMode.PRIVATE
                && owner.getProperty(FTBChunksProperties.CLAIM_VISIBILITY) == PrivacyMode.PUBLIC,
                "Native persisted team identity, marker or protection settings did not survive SNBT roundtrip");
        var manager = FTBChunksAPI.api().getManager();
        for (var at : footprint(scope.arena, home)) {
            var claim = (ClaimedChunkImpl) manager.getChunk(at); var encoded = claim.serializeNBT();
            var restored = ClaimedChunkImpl.deserializeNBT(claim.getTeamData(), scope.arena.dimension(), encoded);
            h.assertTrue(restored.getPos().equals(at) && restored.getTeamData().getTeam().getId().equals(ServerClaims.TEAM_ID)
                    && restored.getTimeClaimed() == claim.getTimeClaimed() && !restored.isForceLoaded()
                    && restored.serializeNBT().equals(encoded), "Native claim serialization lost server ownership or added force-loading");
        }
        var hole = footprint(scope.arena, home).getLast(); manager.getChunk(hole).unclaim(scope.source(), true);
        MonsterArena.leave(player); h.assertTrue(MonsterArena.finishReturn(player), "Backfill fixture could not leave");
        int teamsBefore = FTBTeamsAPI.api().getManager().getTeams().size();
        h.assertTrue(ServerClaims.team(player.server).orElseThrow() == owner && MonsterArena.enter(player)
                && manager.getChunk(hole).getTeamData().getTeam() == owner
                && FTBTeamsAPI.api().getManager().getTeams().size() == teamsBefore
                && scope.arena.getBlockState(home).is(Blocks.CHISELED_QUARTZ_BLOCK),
                "Re-entry failed to repair a missing claim, duplicated the server team or rebuilt the existing arena");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "arena_protection", timeoutTicks = 160)
    public static void nativeExplosionPreservesClaimedBlocksWhileDamagingPlayerAndHostile(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); scope.enter(player);
        scope.whenReady(player, () -> {
            for (int i = 0; i < 65; i++) player.tick();
            player.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200); player.setHealth(200); player.invulnerableTime = 0;
            var mob = scope.mob(EntityType.HUSK, player.position().add(2, 0, -2), 200);
            var center = player.position().add(0, 1, -3); var wood = BlockPos.containing(center).west();
            scope.block(wood, Blocks.OAK_PLANKS.defaultBlockState());
            var floor = player.blockPosition().below(); var floorBefore = scope.arena.getBlockState(floor);
            var explosion = scope.arena.explode(null, center.x, center.y, center.z, 2, false, Level.ExplosionInteraction.TNT);
            h.assertTrue(scope.arena.getBlockState(wood).is(Blocks.OAK_PLANKS)
                    && scope.arena.getBlockState(floor).equals(floorBefore) && explosion.getToBlow().isEmpty(),
                    "Native TNT-strength explosion damaged protected arena blocks");
            h.assertTrue(player.getHealth() < 200 && player.isAlive() && mob.getHealth() < 200 && mob.isAlive()
                    && !MonsterArena.saved(player).getBoolean("Ending"),
                    "Terrain explosion protection also suppressed native player/hostile damage");
        });
    }

    private static BlockHitResult top(BlockPos floor) {
        return new BlockHitResult(Vec3.atCenterOf(floor).add(0, .5, 0), Direction.UP, floor, false);
    }

    /** Calculate independently from geometry, including negative chunk boundaries and exclusive maxima. */
    private static List<ChunkDimPos> footprint(ServerLevel level, BlockPos home) {
        var bounds = MonsterArenaSite.bounds(home); var positions = new ArrayList<ChunkDimPos>();
        for (int x = Mth.floor(bounds.minX) >> 4; x <= Mth.floor(Math.nextDown(bounds.maxX)) >> 4; x++)
            for (int z = Mth.floor(bounds.minZ) >> 4; z <= Mth.floor(Math.nextDown(bounds.maxZ)) >> 4; z++)
                positions.add(new ChunkDimPos(level.dimension(), x, z));
        return List.copyOf(positions);
    }

    private record ClaimState(UUID owner, long claimed, long forced, long expires) {
        ClaimState(ClaimedChunk claim) {
            this(claim.getTeamData().getTeam().getId(), claim.getTimeClaimed(), claim.getForceLoadedTime(), claim.getForceLoadExpiryTime());
        }
    }

    private static Map<ChunkDimPos, ClaimState> claims() {
        var result = new HashMap<ChunkDimPos, ClaimState>();
        for (var claim : FTBChunksAPI.api().getManager().getAllClaimedChunks()) result.put(claim.getPos(), new ClaimState(claim));
        return Map.copyOf(result);
    }

    private static Set<String> savedClaimKeys(ChunkTeamDataImpl data) {
        var chunks = data.serializeNBT().getCompound("chunks"); var result = new HashSet<String>();
        for (var dimension : chunks.getAllKeys()) {
            var entries = chunks.getList(dimension, Tag.TAG_COMPOUND);
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.getCompound(i);
                result.add(dimension + ":" + entry.getInt("x") + ":" + entry.getInt("z"));
            }
        }
        return Set.copyOf(result);
    }

    private static Map<ResourceKey<Level>, Map<Long, UUID>> forcedClaims() {
        var result = new HashMap<ResourceKey<Level>, Map<Long, UUID>>();
        FTBChunksAPI.api().getManager().getForceLoadedChunks().forEach((dimension, chunks) -> {
            if (!chunks.isEmpty()) result.put(dimension, Map.copyOf(chunks));
        });
        return Map.copyOf(result);
    }

    private record VisitorState(UUID team, UUID owner, Set<UUID> members, Map<UUID, TeamRank> ranks,
                                int maxClaims, int extraClaims, int maxForced, int extraForced,
                                Set<ChunkDimPos> claims, Set<ChunkDimPos> forced, boolean bypass) {
        VisitorState(ServerPlayer player) { this(FTBTeamsAPI.api().getManager().getTeamForPlayer(player).orElseThrow(),
                FTBChunksAPI.api().getManager().getOrCreateData(player), FTBChunksAPI.api().getManager().getBypassProtection(player.getUUID())); }
        VisitorState(Team team, ChunkTeamData data, boolean bypass) {
            this(team.getId(), team.getOwner(), Set.copyOf(team.getMembers()), Map.copyOf(team.getPlayersByRank(TeamRank.ENEMY)),
                    data.getMaxClaimChunks(), data.getExtraClaimChunks(), data.getMaxForceLoadChunks(), data.getExtraForceLoadChunks(),
                    data.getClaimedChunks().stream().map(ClaimedChunk::getPos).collect(java.util.stream.Collectors.toSet()),
                    data.getForceLoadedChunks().stream().map(ClaimedChunk::getPos).collect(java.util.stream.Collectors.toSet()), bypass);
        }
        boolean same(ServerPlayer player) { return equals(new VisitorState(player)); }
    }

    private static final class Scope {
        final GameTestHelper h;
        final ServerLevel arena;
        final List<ServerPlayer> players = new ArrayList<>();
        final List<EmbeddedChannel> channels = new ArrayList<>();
        final List<Entity> entities = new ArrayList<>();
        final Set<ChunkDimPos> newClaims = new HashSet<>();
        final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
        final Set<net.minecraft.world.level.ChunkPos> forced = new HashSet<>();
        boolean closed;

        Scope(GameTestHelper h) {
            this.h = h; arena = h.getLevel().getServer().getLevel(MonsterArena.DIMENSION);
            h.assertTrue(arena != null && FTBChunksAPI.api().isManagerLoaded() && FTBTeamsAPI.api().isManagerLoaded(),
                    "Native arena and pinned FTB managers are required for protection tests");
            h.testInfo.addListener(new GameTestListener() {
                @Override public void testStructureLoaded(GameTestInfo info) { }
                @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { close(); }
                @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { close(); }
                @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { close(); }
            });
        }

        ServerPlayer actor() {
            var player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "ArenaClaimTest"),
                    ClientInformation.createDefault()) {
                @Override public Entity changeDimension(DimensionTransition transition) {
                    var moved = super.changeDimension(transition);
                    if (moved instanceof ServerPlayer arrived) arrived.hasChangedDimension();
                    return moved;
                }
            };
            var wire = new Connection(PacketFlow.SERVERBOUND); channels.add(new EmbeddedChannel(wire)); NetworkRegistry.configureMockConnection(wire);
            player.connection = new ServerGamePacketListenerImpl(player.server, wire, player,
                    new CommonListenerCookie(player.getGameProfile(), 0, ClientInformation.createDefault(), false, ConnectionType.NEOFORGE)) {
                @Override public void send(net.minecraft.network.protocol.Packet<?> packet) { }
            };
            var feet = h.absolutePos(new BlockPos(3, 4, 3));
            h.getLevel().setBlockAndUpdate(feet.below(), Blocks.STONE.defaultBlockState());
            h.getLevel().setBlockAndUpdate(feet, Blocks.AIR.defaultBlockState());
            h.getLevel().setBlockAndUpdate(feet.above(), Blocks.AIR.defaultBlockState());
            player.moveTo(feet.getX() + .5, feet.getY(), feet.getZ() + .5, 0, 0);
            player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false); player.setNoGravity(true);
            ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedIn(player, player.getUUID(), player.getGameProfile().getName());
            players.add(player); return player;
        }

        BlockPos reserve(ServerPlayer player) {
            var home = MonsterArena.Homes.of(player.server).claim(player.getUUID());
            h.assertTrue(home != null, "Fixture could not reserve a personal arena");
            for (var at : footprint(arena, home)) if (FTBChunksAPI.api().getManager().getChunk(at) == null) newClaims.add(at);
            return home;
        }

        void enter(ServerPlayer player) { reserve(player); h.assertTrue(MonsterArena.enter(player), "Protected native arena entry failed"); }
        net.minecraft.commands.CommandSourceStack source() { return arena.getServer().createCommandSourceStack().withLevel(arena).withSuppressedOutput(); }
        <T extends Entity> T entity(T entity) { entities.add(entity); return entity; }

        <T extends Mob> T mob(EntityType<T> type, Vec3 pos, float health) {
            var mob = entity(type.create(arena)); mob.moveTo(pos); mob.setNoAi(true); mob.setNoGravity(true); mob.setPersistenceRequired();
            mob.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(health, mob.getMaxHealth()));
            if (mob.getAttribute(Attributes.ARMOR) != null) mob.getAttribute(Attributes.ARMOR).setBaseValue(0);
            mob.setHealth(health); h.assertTrue(arena.addFreshEntity(mob), "Hostile fixture was rejected inside the server claim"); return mob;
        }

        void block(BlockPos pos, BlockState state) {
            blocks.putIfAbsent(pos.immutable(), arena.getBlockState(pos)); arena.setBlockAndUpdate(pos, state);
        }

        void whenReady(ServerPlayer player, Runnable action) {
            // A client's simulation distance keeps the player's chunks ticking. The headless test server has none,
            // so hold the two chunks this check needs until the test closes.
            for (var at : List.of(player.blockPosition(), player.blockPosition().north(4))) {
                var chunk = new net.minecraft.world.level.ChunkPos(at);
                if (forced.add(chunk)) TestChunkHolds.hold(arena, chunk.x, chunk.z);
            }
            // ChunkMap.prepareEntityTickingChunk needs the full radius-two square at FULL.
            // In an uncapped GameTestServer 160 ticks can elapse while worldgen workers still
            // prepare the outer ring. Finish only those terrain dependencies during setup.
            // Neighbours get no additional forced flags. Entity IO still runs on normal ticks.
            var terrain = new HashSet<net.minecraft.world.level.ChunkPos>();
            for (var chunk : forced) {
                net.minecraft.world.level.ChunkPos.rangeClosed(chunk, 2).forEach(terrain::add);
            }
            for (var chunk : terrain) arena.getChunk(chunk.x, chunk.z);
            h.startSequence().thenWaitUntil(() -> {
                var feet = player.blockPosition();
                TestChunkHolds.assertEntitiesReady(h, arena, new net.minecraft.world.level.ChunkPos(feet));
                TestChunkHolds.assertEntitiesReady(h, arena, new net.minecraft.world.level.ChunkPos(feet.north(4)));
            }).thenExecute(action).thenSucceed();
        }

        void close() {
            if (closed) return; closed = true;
            try {
                for (var player : players) {
                    if (MonsterArena.active(player) || MonsterArena.inside(player) || MonsterArena.saved(player).getBoolean("Ending")) {
                        player.setHealth(player.getMaxHealth()); MonsterArena.requestReturn(player, "left"); MonsterArena.finishReturn(player);
                    }
                    ((TeamManagerImpl) FTBTeamsAPI.api().getManager()).playerLoggedOut(player);
                    player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                }
                entities.forEach(entity -> { if (!entity.isRemoved()) entity.discard(); });
                blocks.forEach(arena::setBlockAndUpdate);
                forced.forEach(chunk -> TestChunkHolds.release(arena, chunk.x, chunk.z));
                for (var at : newClaims) {
                    var claim = FTBChunksAPI.api().getManager().getChunk(at);
                    if (claim != null) claim.unclaim(source(), true);
                }
            } finally { channels.forEach(EmbeddedChannel::finishAndReleaseAll); }
        }
    }
}
