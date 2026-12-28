package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Actual dimension travel, native lethal damage and live wave entities in the registered arena dimension. */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class MonsterArenaGameTests {
    private MonsterArenaGameTests() { }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 160)
    public static void nativeArenaDefeatKeepsLiveLootXpPistolMasteryAndExactDeparture(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position();
        player.setYRot(73.5f); player.setXRot(-21.25f);
        var respawn = h.absolutePos(new BlockPos(2, 4, 2));
        player.setRespawnPosition(Level.OVERWORLD, respawn, 12, true, false);
        var pistol = new ItemStack(FlintlockContent.PISTOL.get()); PistolProgression.identify(pistol);
        player.setItemInHand(InteractionHand.MAIN_HAND, pistol);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.COMPASS));
        player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
        player.getInventory().setItem(1, new ItemStack(Items.DIAMOND, 7)); player.giveExperiencePoints(211);
        h.assertTrue(MonsterArena.enter(player), "native arena entry failed");
        var arena = player.serverLevel(); var home = MonsterArena.home(player);
        var victim = scope.entity(EntityType.HUSK.create(arena));
        victim.setNoAi(true); victim.setNoGravity(true); victim.setPersistenceRequired();
        victim.moveTo(player.getX(), player.getY(), player.getZ() - 3, 0, 0); victim.setHealth(1);
        h.assertTrue(arena.addFreshEntity(victim), "native practice victim did not join arena");
        var shot = scope.entity(new FlintlockShot(arena, player, pistol));
        shot.setPos(player.getEyePosition()); shot.setNoGravity(true); shot.setDeltaMovement(new Vec3(0, 0, -FlintlockShot.SPEED));
        h.assertTrue(arena.addFreshEntity(shot), "native pistol source did not enter the level");
        for (int step = 0; step < 6 && !shot.isRemoved(); step++) shot.tick();
        h.assertTrue(victim.isDeadOrDying(), "native pistol collision did not kill the practice victim");
        player.getInventory().add(new ItemStack(Items.EMERALD, 5)); player.giveExperiencePoints(37); pistol.setDamageValue(11);
        h.runAfterDelay(3, () -> {
            h.assertTrue(PistolMastery.kills(pistol, EntityType.HUSK) == 1 && PistolProgression.experience(pistol) == 4
                    && MarksmanshipSkill.marks(player) == 4 && CombatSkills.marks(player, false) == 12,
                "live arena kill progress before defeat: slaying=" + PistolMastery.kills(pistol, EntityType.HUSK)
                    + ", practice=" + PistolProgression.experience(pistol) + ", marks=" + MarksmanshipSkill.marks(player)
                    + ", combat=" + CombatSkills.marks(player, false));
            var inventory = player.getInventory().save(new ListTag()); var xp = new Xp(player);
            var identity = PistolProgression.id(pistol);
            player.setHealth(1); player.setRemainingFireTicks(80); player.setAirSupply(3);
            player.addEffect(new MobEffectInstance(MobEffects.WITHER, 200)); player.invulnerableTime = 0;
            h.assertTrue(player.hurt(arena.damageSources().genericKill(), 100000), "native lethal hit was rejected");
            h.assertTrue(player.isAlive() && MonsterArena.inside(player) && MonsterArena.saved(player).getBoolean("Ending")
                    && player.getHealth() == player.getMaxHealth(), "defeat did not keep the live player for deferred return");
            h.assertTrue(MonsterArena.finishReturn(player), "deferred native return failed");
            exact(h, player, h.getLevel(), origin, 73.5f, -21.25f);
            h.assertTrue(inventory.equals(player.getInventory().save(new ListTag())) && xp.same(player),
                "defeat replaced live inventory or changed a native XP field");
            h.assertTrue(identity.equals(PistolProgression.id(player.getMainHandItem()))
                    && PistolMastery.kills(player.getMainHandItem(), EntityType.HUSK) == 1
                    && MarksmanshipSkill.marks(player) == 4 && CombatSkills.marks(player, false) == 12,
                "defeat lost earned gun mastery or player skills");
            h.assertTrue(player.getRespawnDimension() == Level.OVERWORLD && respawn.equals(player.getRespawnPosition())
                    && !player.isOnFire() && !player.hasEffect(MobEffects.WITHER) && player.getAirSupply() == player.getMaxAirSupply()
                    && !MonsterArena.active(player) && MonsterArena.session(player) == null,
                "return changed the chosen respawn, retained a defeat hazard or left an active encounter");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 140)
    public static void personalArenaPlotsSerializeSeparatelyAndAllApproachesHaveSafeHeadroom(GameTestHelper h) {
        var homes = new MonsterArena.Homes(); var first = UUID.randomUUID(); var second = UUID.randomUUID();
        var a = homes.claim(first); var b = homes.claim(second); homes.markBuilt(first);
        var loaded = MonsterArena.Homes.load(homes.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(a.equals(homes.claim(first)) && a.equals(loaded.get(first)) && b.equals(loaded.get(second))
                && loaded.built(first) && !loaded.built(second) && !a.equals(b)
                && !MonsterArenaSite.bounds(a).intersects(MonsterArenaSite.bounds(b)),
            "personal UUID plots or their built receipts changed during save/load");
        h.assertTrue(!loaded.claim(UUID.randomUUID()).equals(a) && !loaded.claim(UUID.randomUUID()).equals(b),
            "restored allocation reused an occupied personal plot");
        var scope = new Scope(h); var player = scope.actor();
        h.assertTrue(MonsterArena.enter(player), "arena was not available for native geometry inspection");
        var center = MonsterArena.home(player); var level = player.serverLevel();
        h.assertTrue(MonsterArenaSite.ready(level, center), "built arena has no safe arrival");
        var probe = EntityType.WITHER_SKELETON.create(level);
        for (var stand : MonsterArenaSite.spawns(center)) {
            probe.moveTo(stand.getX() + .5, stand.getY(), stand.getZ() + .5, 0, 0);
            h.assertTrue(level.getBlockState(stand.below()).isFaceSturdy(level, stand.below(), Direction.UP)
                    && level.getFluidState(stand).isEmpty() && level.noCollision(probe)
                    && MonsterArenaSite.within(center, probe.position()), "a spawn approach lacks dry floor or tall-mob clearance: " + stand);
        }
        h.assertTrue(!MonsterArenaSite.within(center, Vec3.atBottomCenterOf(center.offset(80, 0, 0)))
                && !MonsterArenaSite.within(center, Vec3.atBottomCenterOf(center.below(20))), "encounter bounds include the void or a remote plot");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 100)
    public static void repeatEntryAndHomeAliasKeepTheOriginalReturnAddress(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var original = player.position();
        h.assertTrue(MonsterArena.enter(player), "initial entry failed");
        var address = MonsterArena.saved(player).getCompound("Return").copy(); var run = MonsterArena.saved(player).getUUID("Run");
        var center = MonsterArena.home(player); var session = MonsterArena.session(player);
        player.moveTo(player.getX() + 2, player.getY(), player.getZ(), 42, 12);
        h.assertTrue(MonsterArena.enter(player) && run.equals(MonsterArena.saved(player).getUUID("Run"))
                && address.equals(MonsterArena.saved(player).getCompound("Return")) && MonsterArena.session(player) == session,
            "repeated entry replaced the departure with an arena location or restarted the run");
        MonsterArena.leave(player); h.assertTrue(MonsterArena.finishReturn(player), "first voluntary return failed");
        exact(h, player, h.getLevel(), original, 0, 0);
        player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), "coppermine home arena");
        h.assertTrue(MonsterArena.inside(player) && center.equals(MonsterArena.home(player))
                && MonsterArena.session(player) != session, "home arena alias failed to revisit the same personal arena");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 100)
    public static void canceledNativeEntryLeavesNoRunAndDoesNotChangeEquipment(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position();
        player.getInventory().setItem(2, new ItemStack(Items.DIAMOND, 13)); player.giveExperiencePoints(77);
        var inventory = player.getInventory().save(new ListTag()); var xp = new Xp(player);
        Consumer<EntityTravelToDimensionEvent> cancel = event -> {
            if (event.getEntity() == player && event.getDimension() == MonsterArena.DIMENSION) event.setCanceled(true);
        };
        scope.listenTravel(cancel);
        h.assertTrue(!MonsterArena.enter(player) && !MonsterArena.active(player) && MonsterArena.session(player) == null
                && !MonsterArena.saved(player).contains("Return") && !MonsterArena.saved(player).getBoolean("Ending"),
            "canceled native entry retained a phantom run or return receipt");
        exact(h, player, h.getLevel(), origin, 0, 0);
        h.assertTrue(inventory.equals(player.getInventory().save(new ListTag())) && xp.same(player), "canceled entry changed inventory or XP");
        scope.remove(cancel); h.assertTrue(MonsterArena.enter(player), "a canceled entry could not be retried"); h.succeed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 100)
    public static void canceledNativeReturnKeepsItsReceiptUntilTheRetrySucceeds(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position();
        player.setYRot(-111.75f); player.setXRot(18.5f); player.giveExperiencePoints(231);
        h.assertTrue(MonsterArena.enter(player), "entry failed");
        var address = MonsterArena.saved(player).getCompound("Return").copy(); var xp = new Xp(player);
        Consumer<EntityTravelToDimensionEvent> cancel = event -> {
            if (event.getEntity() == player && event.getDimension() == h.getLevel().dimension()) event.setCanceled(true);
        };
        scope.listenTravel(cancel); MonsterArena.leave(player);
        h.assertTrue(!MonsterArena.finishReturn(player) && MonsterArena.inside(player) && MonsterArena.active(player)
                && MonsterArena.saved(player).getBoolean("Ending") && address.equals(MonsterArena.saved(player).getCompound("Return"))
                && MonsterArena.session(player) == null && xp.same(player), "blocked return lost its address, XP or safe pending state");
        scope.remove(cancel); h.assertTrue(MonsterArena.finishReturn(player), "unblocked return did not retry");
        exact(h, player, h.getLevel(), origin, -111.75f, 18.5f);
        h.assertTrue(!MonsterArena.active(player) && !MonsterArena.saved(player).getBoolean("Ending") && xp.same(player),
            "successful retry left a stale receipt or changed XP"); h.succeed();
    }

    @GameTest(template = "test_room", batch = "monster_arena_modes", timeoutTicks = 100)
    public static void arenaEntryRefusesNonSurvivalPeacefulAndUnsettledInventory(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor();
        player.setGameMode(GameType.CREATIVE); h.assertTrue(!MonsterArena.enter(player), "Creative entered a survival arena");
        player.setGameMode(GameType.SPECTATOR); h.assertTrue(!MonsterArena.enter(player), "Spectator entered an arena");
        player.setGameMode(GameType.SURVIVAL);
        player.inventoryMenu.setCarried(new ItemStack(Items.DIAMOND, 3));
        h.assertTrue(!MonsterArena.enter(player) && player.inventoryMenu.getCarried().getCount() == 3,
            "entry accepted or consumed an unsettled native cursor"); player.inventoryMenu.setCarried(ItemStack.EMPTY);
        var difficulty = player.level().getDifficulty();
        try {
            player.server.setDifficulty(Difficulty.PEACEFUL, true);
            h.assertTrue(!MonsterArena.enter(player) && !MonsterArena.active(player), "Peaceful began an encounter that would discard its monsters");
        } finally { player.server.setDifficulty(difficulty, true); }
        var fake = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "ArenaMachine"));
        h.assertTrue(!MonsterArena.enter(fake) && !MonsterArena.active(fake), "automation obtained a personal encounter");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 180)
    public static void laterWavesBroadenTheRosterScaleRealMobsAndRejectCreepers(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); h.assertTrue(MonsterArena.enter(player), "entry failed");
        scope.hold(player.serverLevel(), player.blockPosition());
        var attempt = MonsterArena.session(player); attempt.wave = 20; attempt.countdown = 0;
        h.assertTrue(MonsterArena.waveSize(1) < MonsterArena.waveSize(20) && MonsterArena.waveSize(Integer.MAX_VALUE) <= MonsterArena.MAX_MOBS
                && MonsterArena.waveTypes(1).size() < MonsterArena.waveTypes(20).size()
                && MonsterArena.waveTypes(20).contains(EntityType.WITCH) && MonsterArena.waveTypes(20).contains(EntityType.VINDICATOR)
                && MonsterArena.waveTypes(Integer.MAX_VALUE).stream().noneMatch(type -> type == EntityType.CREEPER),
            "late waves did not broaden safely or the roster/count ceiling includes creepers");
        h.startSequence().thenWaitUntil(() -> h.assertTrue(!attempt.monsters.isEmpty(), "waiting for native wave spawn"))
            .thenExecute(() -> {
                for (var id : attempt.monsters) {
                    var mob = rosterMob(h, player.serverLevel(), id); var base = (Mob) mob.getType().create(player.serverLevel());
                    var marker = mob.getPersistentData().getCompound(MonsterArena.MOB_DATA);
                    h.assertTrue(mob.getType() != EntityType.CREEPER && mob.getMaxHealth() > base.getMaxHealth()
                            && mob.getAttributeValue(Attributes.MOVEMENT_SPEED) >= base.getAttributeValue(Attributes.MOVEMENT_SPEED)
                            && mob.getTarget() == player && marker.getUUID("Owner").equals(player.getUUID())
                            && marker.getUUID("Run").equals(attempt.run) && marker.getDouble("DamageScale") > 1,
                        "native late-wave mob lacks increased stats, owner/run isolation or target");
                }
                var creeper = EntityType.CREEPER.create(player.serverLevel()); creeper.setPos(player.position().add(3, 0, 0));
                h.assertTrue(!player.serverLevel().addFreshEntity(creeper), "arena accepted an externally supplied creeper");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 180)
    public static void onlyConfirmedUncanceledDeathsClearAnArenaWave(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); h.assertTrue(MonsterArena.enter(player), "entry failed");
        // #275: a roster mob once failed to resolve here. Without held chunks, the headless server can unload a wave.
        scope.hold(player.serverLevel(), player.blockPosition());
        var attempt = MonsterArena.session(player); attempt.countdown = 1;
        h.startSequence().thenWaitUntil(() -> h.assertTrue(attempt.spawned == MonsterArena.waveSize(1), "waiting for full first wave"))
            .thenExecute(() -> {
                var arena = player.serverLevel();
                var roster = attempt.monsters.stream().map(id -> rosterMob(h, arena, id)).toList();
                var victim = roster.getFirst();
                Consumer<LivingDeathEvent> cancel = event -> {
                    if (event.getEntity() == victim) { event.setCanceled(true); victim.setHealth(1); }
                };
                scope.listenDeath(cancel); victim.invulnerableTime = 0;
                victim.hurt(player.serverLevel().damageSources().genericKill(), 100000);
                h.assertTrue(victim.isAlive() && !victim.isRemoved() && arena.getEntity(victim.getUUID()) == victim,
                    "canceled native death removed its mob: health=" + victim.getHealth() + ", removal=" + victim.getRemovalReason());
                MonsterArena.tick(player.server);
                h.assertTrue(MonsterArena.session(player) == attempt && MonsterArena.inside(player)
                        && !MonsterArena.saved(player).getBoolean("Ending"),
                    "canceled-death tick interrupted its run: reason=" + MonsterArena.saved(player).getString("Reason")
                        + ", dimension=" + player.level().dimension().location() + ", player=" + player.position()
                        + ", roster=" + roster.stream().map(mob -> mob.getUUID() + ":health=" + mob.getHealth()
                            + ":removal=" + mob.getRemovalReason()).toList());
                for (var id : attempt.monsters) rosterMob(h, arena, id);
                h.assertTrue(attempt.monsters.contains(victim.getUUID()) && attempt.cleared == 0
                        && MonsterArena.saved(player).getInt("Best") == 0, "late-canceled death was counted as an arena victory");
                scope.remove(cancel);
                for (var id : List.copyOf(attempt.monsters)) {
                    var mob = rosterMob(h, arena, id); mob.invulnerableTime = 0;
                    h.assertTrue(mob.hurt(player.serverLevel().damageSources().genericKill(), 100000), "native wave kill was rejected");
                }
                h.assertTrue(attempt.cleared == 0, "wave cleared before the death events finished");
                MonsterArena.tick(player.server);
                h.assertTrue(attempt.monsters.isEmpty() && attempt.cleared == 1 && attempt.countdown > 0
                        && MonsterArena.saved(player).getInt("Best") == 1, "confirmed native deaths did not enter rest after one cleared wave");
                MonsterArena.tick(player.server);
                h.assertTrue(attempt.cleared == 1 && MonsterArena.saved(player).getInt("Best") == 1,
                    "one wave was credited twice");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 180)
    public static void unexpectedDiscardAbortsInsteadOfGrantingAWave(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position();
        h.assertTrue(MonsterArena.enter(player), "entry failed"); var attempt = MonsterArena.session(player); attempt.countdown = 1;
        scope.hold(player.serverLevel(), player.blockPosition());
        h.startSequence().thenWaitUntil(() -> h.assertTrue(attempt.spawned == MonsterArena.waveSize(1), "waiting for first wave"))
            .thenExecute(() -> {
                rosterMob(h, player.serverLevel(), attempt.monsters.iterator().next()).discard();
                MonsterArena.tick(player.server);
                h.assertTrue(MonsterArena.session(player) == null && MonsterArena.saved(player).getBoolean("Ending")
                        && MonsterArena.saved(player).getInt("Best") == 0 && MonsterArena.saved(player).getInt("Cleared") == 0,
                    "an unexpected discarded monster granted a wave or stranded the run");
                h.assertTrue(MonsterArena.finishReturn(player), "interrupted wave could not return");
                exact(h, player, h.getLevel(), origin, 0, 0);
            }).thenSucceed();
    }

    // Its own batch: a real login makes FTB Chunks sync every player in the arena level, and the fixture
    // players of concurrent arena tests never joined an FTB team.
    @GameTest(template = "test_room", batch = "monster_arena_login", timeoutTicks = 180)
    public static void logoutPlayerSaveAndStaleEntityReloadRetainAnExactReturn(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position();
        player.setYRot(24.5f); player.setXRot(-8.25f); player.giveExperiencePoints(319);
        player.getInventory().setItem(1, new ItemStack(Items.EMERALD, 17)); var xp = new Xp(player);
        h.assertTrue(MonsterArena.enter(player), "entry failed"); var attempt = MonsterArena.session(player); attempt.countdown = 1;
        scope.hold(player.serverLevel(), player.blockPosition());
        h.startSequence().thenWaitUntil(() -> h.assertTrue(!attempt.monsters.isEmpty(), "waiting for native owned mob"))
            .thenExecute(() -> {
                var arena = player.serverLevel(); var mob = rosterMob(h, arena, attempt.monsters.iterator().next());
                var oldMonster = mob.saveWithoutId(new CompoundTag()); oldMonster.putString("id", EntityType.getKey(mob.getType()).toString());
                var arrow = scope.entity(EntityType.ARROW.create(arena)); arrow.setOwner(mob);
                arrow.setPos(mob.position().add(0, 2, 0)); arrow.setNoGravity(true);
                h.assertTrue(arena.addFreshEntity(arrow) && arrow.getPersistentData().getCompound(MonsterArena.MOB_DATA).hasUUID("Run"),
                    "native enemy projectile did not inherit encounter ownership");
                NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(player));
                h.assertTrue(MonsterArena.session(player) == null && mob.isRemoved() && arrow.isRemoved()
                        && MonsterArena.active(player) && MonsterArena.saved(player).getBoolean("Ending"),
                    "logout did not stop owned mobs/projectiles while retaining the return receipt");
                var serialized = player.saveWithoutId(new CompoundTag());
                MonsterArena.saved(player).remove("Return"); player.load(serialized);
                var replay = EntityType.loadEntityRecursive(oldMonster, arena, entity -> entity);
                h.assertTrue(replay != null && !arena.addFreshEntity(replay), "a saved orphan monster rejoined without its active run");
                NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedInEvent(player));
                h.assertTrue(MonsterArena.finishReturn(player), "serialized interrupted run did not return on login");
                exact(h, player, h.getLevel(), origin, 24.5f, -8.25f);
                h.assertTrue(xp.same(player) && player.getInventory().countItem(Items.EMERALD) == 17
                        && !MonsterArena.active(player), "reconnect lost earned state or restored a ghost encounter");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 180)
    public static void nativeTotemResurrectsBeforeARealArenaDefeat(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position();
        h.assertTrue(MonsterArena.enter(player), "entry failed"); player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TOTEM_OF_UNDYING));
        // Deliver native player ticks explicitly: this mock connection is not in the network tick list.
        h.runAfterDelay(3, () -> {
            for (int tick = 0; tick < 65; tick++) player.tick();
            player.setHealth(1); player.invulnerableTime = 0;
            h.assertTrue(player.hurt(player.serverLevel().damageSources().generic(), 100000), "ordinary lethal damage was rejected after spawn protection");
            h.assertTrue(player.isAlive() && player.getOffhandItem().isEmpty() && MonsterArena.inside(player)
                    && MonsterArena.active(player) && !MonsterArena.saved(player).getBoolean("Ending"),
                "native totem was bypassed or treated as an actual arena defeat");
            player.removeAllEffects(); player.setAbsorptionAmount(0); player.setHealth(1); player.invulnerableTime = 0;
            h.assertTrue(player.hurt(player.serverLevel().damageSources().genericKill(), 100000)
                    && MonsterArena.saved(player).getBoolean("Ending") && MonsterArena.finishReturn(player),
                "the following real lethal hit did not return the player");
            exact(h, player, h.getLevel(), origin, 0, 0); h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 100)
    public static void blockedDepartureUsesNearbySafeGroundWithoutErasingTheObstacle(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position(); var block = BlockPos.containing(origin);
        player.giveExperiencePoints(71); var xp = new Xp(player);
        h.assertTrue(MonsterArena.enter(player), "entry failed");
        h.getLevel().setBlockAndUpdate(block, Blocks.OBSIDIAN.defaultBlockState());
        h.getLevel().setBlockAndUpdate(block.above(), Blocks.OBSIDIAN.defaultBlockState());
        MonsterArena.leave(player); h.assertTrue(MonsterArena.finishReturn(player), "blocked departure had no safe nearby fallback");
        h.assertTrue(player.level() == h.getLevel() && player.position().distanceToSqr(origin) > .01
                && player.position().distanceToSqr(origin) < 200 && HubContent.safeHome(h.getLevel(), BlockPos.containing(player.position()))
                && h.getLevel().getBlockState(block).is(Blocks.OBSIDIAN) && xp.same(player),
            "blocked-return fallback was unsafe, destructive, far away or changed XP"); h.succeed();
    }

    private record Xp(int level, float progress, int total) {
        Xp(ServerPlayer player) { this(player.experienceLevel, player.experienceProgress, player.totalExperience); }
        boolean same(ServerPlayer player) {
            return level == player.experienceLevel && Float.floatToIntBits(progress) == Float.floatToIntBits(player.experienceProgress)
                && total == player.totalExperience;
        }
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 100)
    public static void arenaHuskFinishingBlowCannotCarryHungerHome(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position();
        player.setYRot(63); player.setXRot(13); player.giveExperiencePoints(83);
        player.getInventory().setItem(1, new ItemStack(Items.COPPER_INGOT, 23));
        var xp = new Xp(player); var inventory = player.getInventory().save(new ListTag());
        var husk = meleeVisitor(scope, player);
        // Like a wave member, this attacker is discarded inside the death event, before its attack returns.
        var marker = new CompoundTag(); marker.putUUID("Owner", player.getUUID());
        marker.putUUID("Run", MonsterArena.session(player).run);
        husk.getPersistentData().put(MonsterArena.MOB_DATA, marker);
        h.assertTrue(player.serverLevel().addFreshEntity(husk), "owned husk could not join the arena");
        player.setHealth(2);
        h.assertTrue(husk.doHurtTarget(player) && husk.isRemoved() && MonsterArena.saved(player).getBoolean("Ending")
                && player.getHealth() == player.getMaxHealth(), "owned husk did not trigger a real arena defeat");
        h.assertTrue(!player.hasEffect(MobEffects.HUNGER), "finishing husk applied Hunger after synchronous defeat cleanup");
        h.runAfterDelay(2, () -> {
            exact(h, player, h.getLevel(), origin, 63, 13);
            h.assertTrue(!MonsterArena.active(player) && !player.hasEffect(MobEffects.HUNGER)
                    && xp.same(player) && inventory.equals(player.getInventory().save(new ListTag()))
                    && MonsterArenaInventory.pending(player) == 0, "queued return changed custody, XP or effects");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 100)
    public static void arenaHuskNonlethalHungerClearsOnLethalZombie(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var husk = meleeVisitor(scope, player);
        h.assertTrue(husk.doHurtTarget(player) && player.hasEffect(MobEffects.HUNGER)
                && !MonsterArena.saved(player).getBoolean("Ending"), "nonlethal husk lost its normal attack effect");
        var zombie = scope.entity(EntityType.ZOMBIE.create(player.serverLevel()));
        zombie.moveTo(husk.position()); player.setHealth(1); player.invulnerableTime = 0;
        h.assertTrue(zombie.doHurtTarget(player) && MonsterArena.saved(player).getBoolean("Ending")
                && MonsterArena.finishReturn(player) && !player.hasEffect(MobEffects.HUNGER),
            "ordinary lethal melee failed to clear existing Hunger");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 100)
    public static void arenaHuskNonlethalHungerSurvivesLeaveAndInterruption(GameTestHelper h) {
        var scope = new Scope(h);
        for (boolean interrupted : new boolean[]{false, true}) {
            var player = scope.actor(); var husk = meleeVisitor(scope, player);
            h.assertTrue(husk.doHurtTarget(player) && player.hasEffect(MobEffects.HUNGER), "missing nonlethal control");
            if (interrupted) {
                MonsterArena.logout(new PlayerEvent.PlayerLoggedOutEvent(player));
                var saved = player.saveWithoutId(new CompoundTag());
                player.removeAllEffects(); player.load(saved);
                MonsterArena.login(new PlayerEvent.PlayerLoggedInEvent(player));
            } else h.assertTrue(MonsterArena.leave(player), "voluntary leave failed");
            h.assertTrue(MonsterArena.finishReturn(player) && player.hasEffect(MobEffects.HUNGER),
                interrupted ? "interrupted return purged Hunger" : "voluntary exit purged Hunger");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "monster_arena", timeoutTicks = 100)
    public static void arenaHuskBlockedReturnPreservesLaterEffectsAndReceipt(GameTestHelper h) {
        var scope = new Scope(h); var player = scope.actor(); var origin = player.position();
        var husk = meleeVisitor(scope, player); var address = MonsterArena.saved(player).getCompound("Return").copy();
        player.setHealth(2);
        h.assertTrue(husk.doHurtTarget(player) && MonsterArena.saved(player).getBoolean("Ending")
                && !player.hasEffect(MobEffects.HUNGER), "lethal husk left its effect before blocked travel");
        h.assertTrue(player.addEffect(new MobEffectInstance(MobEffects.HUNGER, 40), husk),
            "a second effect from the same source was incorrectly refused");
        Consumer<EntityTravelToDimensionEvent> cancel = event -> {
            if (event.getEntity() == player && event.getDimension() == h.getLevel().dimension()) event.setCanceled(true);
        };
        scope.listenTravel(cancel);
        h.assertTrue(!MonsterArena.finishReturn(player) && MonsterArena.inside(player)
                && address.equals(MonsterArena.saved(player).getCompound("Return")) && player.hasEffect(MobEffects.HUNGER),
            "blocked defeat return discarded later Hunger or lost the address");
        scope.remove(cancel);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100));
        h.assertTrue(MonsterArena.finishReturn(player) && !MonsterArena.active(player)
                && player.hasEffect(MobEffects.HUNGER) && player.hasEffect(MobEffects.MOVEMENT_SPEED),
            "retry purged legitimate later effects or left an active trip");
        exact(h, player, h.getLevel(), origin, 0, 0); h.succeed();
    }

    private static Mob meleeVisitor(Scope scope, ServerPlayer player) {
        scope.h.assertTrue(MonsterArena.enter(player), "melee fixture entry failed");
        // The mock connection needs explicit player ticks to expire spawn protection.
        for (int i = 0; i < 65; i++) player.tick();
        player.invulnerableTime = 0;
        var husk = scope.entity(EntityType.HUSK.create(player.serverLevel()));
        husk.moveTo(player.getX(), player.getY(), player.getZ() - 1, 0, 0);
        husk.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(3);
        return husk;
    }

    private static Mob rosterMob(GameTestHelper h, ServerLevel level, UUID id) {
        var entity = level.getEntity(id);
        h.assertTrue(entity instanceof Mob, "arena roster UUID does not resolve to a loaded mob: " + id
            + " in " + level.dimension().location() + " at tick " + level.getServer().getTickCount());
        return (Mob) entity;
    }

    private static void exact(GameTestHelper h, ServerPlayer player, ServerLevel level, Vec3 pos, float yaw, float pitch) {
        h.assertTrue(player.level() == level && player.position().distanceToSqr(pos) < .000001
                && Math.abs(player.getYRot() - yaw) < .001 && Math.abs(player.getXRot() - pitch) < .001,
            "return lost the exact departure dimension, fractional coordinates or facing: " + player.position());
    }

    /** Scoped actors, channels and listeners clean up even when a native assertion fails. */
    private static final class Scope {
        final GameTestHelper h;
        final List<ServerPlayer> players = new ArrayList<>();
        final List<EmbeddedChannel> channels = new ArrayList<>();
        final List<Entity> entities = new ArrayList<>();
        final List<Object> listeners = new ArrayList<>();
        final java.util.Set<net.minecraft.world.level.ChunkPos> forced = new java.util.HashSet<>();
        ServerLevel forcedIn;
        boolean closed;

        /** The headless server has no simulation distance: hold the chunks around the arena entry so its mobs stay loaded. */
        void hold(ServerLevel level, BlockPos center) {
            forcedIn = level;
            var middle = new net.minecraft.world.level.ChunkPos(center);
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                if (forced.add(new net.minecraft.world.level.ChunkPos(middle.x + dx, middle.z + dz))) TestChunkHolds.hold(level, middle.x + dx, middle.z + dz);
        }
        Scope(GameTestHelper h) {
            this.h = h;
            h.assertTrue(h.getLevel().getServer().getLevel(MonsterArena.DIMENSION) != null, "native arena dimension must be loaded for lifecycle tests");
            h.testInfo.addListener(new GameTestListener() {
                @Override public void testStructureLoaded(GameTestInfo info) { }
                @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { close(); }
                @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { close(); }
                @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { close(); }
            });
        }
        ServerPlayer actor() {
            var player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "ArenaVisitor"),
                    ClientInformation.createDefault()) {
                @Override public Entity changeDimension(DimensionTransition transition) {
                    var moved = super.changeDimension(transition);
                    // The socketless fixture acknowledges a completed native teleport just as the client does.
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
            for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) {
                h.getLevel().setBlockAndUpdate(feet.offset(x, -1, z), Blocks.STONE.defaultBlockState());
                for (int y = 0; y <= 2; y++) h.getLevel().setBlockAndUpdate(feet.offset(x, y, z), Blocks.AIR.defaultBlockState());
            }
            player.moveTo(feet.getX() + .25, feet.getY(), feet.getZ() + .75, 0, 0);
            player.setGameMode(GameType.SURVIVAL); player.setShiftKeyDown(false); player.setNoGravity(true);
            players.add(player); return player;
        }
        <T extends Entity> T entity(T entity) { entities.add(entity); return entity; }
        void listenTravel(Consumer<EntityTravelToDimensionEvent> listener) {
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, listener); listeners.add(listener);
        }
        void listenDeath(Consumer<LivingDeathEvent> listener) {
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, listener); listeners.add(listener);
        }
        void remove(Object listener) { NeoForge.EVENT_BUS.unregister(listener); listeners.remove(listener); }
        void close() {
            if (closed) return; closed = true;
            for (var listener : listeners) NeoForge.EVENT_BUS.unregister(listener);
            listeners.clear();
            try {
                for (var player : players) {
                    if (MonsterArena.active(player) || MonsterArena.inside(player) || MonsterArena.saved(player).getBoolean("Ending")) {
                        player.setHealth(player.getMaxHealth()); MonsterArena.requestReturn(player, "left"); MonsterArena.finishReturn(player);
                    }
                    player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                }
                entities.forEach(entity -> { if (!entity.isRemoved()) entity.discard(); });
                if (forcedIn != null) forced.forEach(chunk -> TestChunkHolds.release(forcedIn, chunk.x, chunk.z));
            } finally { for (var channel : channels) channel.finishAndReleaseAll(); }
        }
    }
}
