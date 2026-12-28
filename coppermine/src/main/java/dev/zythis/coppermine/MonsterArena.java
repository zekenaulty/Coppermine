package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerSetSpawnEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Personal survival encounters. Defeat keeps the live player, not an inventory snapshot. */
@EventBusSubscriber(modid = "coppermine")
public final class MonsterArena {
    public static final ResourceKey<Level> DIMENSION = ResourceKey.create(Registries.DIMENSION, Copperline.id("monster_arena"));
    static final String DATA = "coppermine_monster_arena", MOB_DATA = "CoppermineArenaMonster";
    static final int ARRIVAL_TICKS = 200, REST_TICKS = 100, MAX_MOBS = 24;
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, ServerPlayer> RETURNS = new HashMap<>();
    private static final Map<UUID, Integer> RETRY = new HashMap<>();
    private static final Map<UUID, LivingDeathEvent> DEATHS = new HashMap<>();
    private static final Map<ServerPlayer, Husk> LETHAL_HUSKS = new IdentityHashMap<>();

    private MonsterArena() { }

    /** Independent of teams and active home selection: an arena always belongs to this player. */
    static final class Homes extends SavedData {
        private final Map<UUID, BlockPos> sites = new LinkedHashMap<>();
        private final Set<UUID> built = new HashSet<>();
        private int next;
        static Homes of(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(Homes::new, Homes::load, null), "coppermine_monster_arenas");
        }
        BlockPos get(UUID owner) { return sites.get(owner); }
        BlockPos claim(UUID owner) {
            if (sites.containsKey(owner)) return sites.get(owner);
            if (next >= MonsterArenaSite.MAX_PLOTS) return null;
            var pos = MonsterArenaSite.plot(next++); sites.put(owner, pos); setDirty(); return pos;
        }
        boolean built(UUID owner) { return built.contains(owner); }
        void markBuilt(UUID owner) { built.add(owner); setDirty(); }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var list = new ListTag();
            sites.forEach((owner, pos) -> {
                var entry = new CompoundTag(); entry.putUUID("Owner", owner); entry.putLong("Pos", pos.asLong());
                entry.putBoolean("Built", built.contains(owner)); list.add(entry);
            });
            tag.put("Homes", list); tag.putInt("Next", next); return tag;
        }
        static Homes load(CompoundTag tag, HolderLookup.Provider registries) {
            var homes = new Homes();
            for (var raw : tag.getList("Homes", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) raw;
                if (!entry.hasUUID("Owner") || !entry.contains("Pos", Tag.TAG_LONG)) continue;
                var id = entry.getUUID("Owner"); homes.sites.put(id, BlockPos.of(entry.getLong("Pos")));
                if (entry.getBoolean("Built")) homes.built.add(id);
            }
            homes.next = Math.min(MonsterArenaSite.MAX_PLOTS, Math.max(homes.sites.size(), Math.max(0, tag.getInt("Next"))));
            return homes;
        }
    }

    static final class Session {
        final ServerPlayer player;
        final UUID run;
        final BlockPos home;
        final Set<UUID> monsters = new HashSet<>();
        final ServerBossEvent bar = new ServerBossEvent(Component.empty(), BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.PROGRESS);
        int wave, cleared, countdown = ARRIVAL_TICKS, spawned, stalled;
        Session(ServerPlayer player, UUID run, BlockPos home) {
            this.player = player; this.run = run; this.home = home; bar.addPlayer(player);
        }
    }

    static CompoundTag saved(Player player) {
        var root = player.getPersistentData();
        if (!root.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) root.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        var persisted = root.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(DATA, Tag.TAG_COMPOUND)) persisted.put(DATA, new CompoundTag());
        return persisted.getCompound(DATA);
    }
    public static boolean inside(Player player) { return player.level().dimension() == DIMENSION; }
    static boolean active(Player player) { var data = saved(player); return data.hasUUID("Run") && data.contains("Return", Tag.TAG_COMPOUND); }
    static Session session(Player player) { return SESSIONS.get(player.getUUID()); }
    static BlockPos home(ServerPlayer player) { return Homes.of(player.server).get(player.getUUID()); }

    public static boolean enter(ServerPlayer player) {
        if (player instanceof FakePlayer || !player.isAlive()) return false;
        if (inside(player)) { status(player); return active(player); }
        if (active(player) || saved(player).getBoolean("Ending")) { requestReturn(player, "interrupted"); return false; }
        if (ProvingGround.inside(player)) return fail(player, "proving_ground");
        if (player.isCreative() || player.isSpectator()) return fail(player, "survival");
        if (player.level().getDifficulty() == Difficulty.PEACEFUL) return fail(player, "peaceful");
        if (player.isPassenger() || player.isSleeping()) return fail(player, "dismount");
        if (player.containerMenu != player.inventoryMenu || !player.containerMenu.getCarried().isEmpty()
                || !player.inventoryMenu.getCarried().isEmpty()) return fail(player, "close_menu");
        MonsterArenaInventory.recover(player);
        if (MonsterArenaInventory.pending(player) > 0) return fail(player, "recovery_first");
        var level = player.server.getLevel(DIMENSION);
        if (level == null) return fail(player, "unavailable");
        var homes = Homes.of(player.server); var center = homes.claim(player.getUUID());
        if (center == null) return fail(player, "full");
        if (!level.getWorldBorder().isWithinBounds(center.offset(-32, 0, -32))
                || !level.getWorldBorder().isWithinBounds(center.offset(32, 0, 32))) return fail(player, "blocked");
        if (!ServerClaims.protect(level, MonsterArenaSite.bounds(center))) return fail(player, "protection_unavailable");
        if (!homes.built(player.getUUID())) { MonsterArenaSite.build(level, center); homes.markBuilt(player.getUUID()); }
        var landing = arrival(level, center);
        if (landing == null) return fail(player, "blocked");
        // A saved address is written before travel. A second entry can never overwrite it with an arena location.
        var data = saved(player); var address = new CompoundTag();
        address.putString("Dimension", player.level().dimension().location().toString());
        address.putDouble("X", player.getX()); address.putDouble("Y", player.getY()); address.putDouble("Z", player.getZ());
        address.putFloat("Yaw", player.getYRot()); address.putFloat("Pitch", player.getXRot());
        data.put("Return", address); var run = UUID.randomUUID(); data.putUUID("Run", run);
        data.remove("Ending"); data.remove("Reason"); data.putInt("Wave", 0); data.putInt("Cleared", 0);
        var attempt = new Session(player, run, center); SESSIONS.put(player.getUUID(), attempt);
        player.changeDimension(new DimensionTransition(level, Vec3.atBottomCenterOf(landing), Vec3.ZERO, 180, 0, DimensionTransition.PLAY_PORTAL_SOUND));
        if (!inside(player)) { stop(player); clearTrip(data); return fail(player, "travel_blocked"); }
        player.fallDistance = 0; player.setDeltaMovement(Vec3.ZERO);
        player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena.entered", ARRIVAL_TICKS / 20).withStyle(ChatFormatting.GOLD));
        updateBar(attempt); return true;
    }

    public static boolean leave(ServerPlayer player) {
        if (!inside(player) && !active(player)) return fail(player, "not_inside");
        requestReturn(player, "left"); return true;
    }
    private static boolean fail(ServerPlayer player, String reason) {
        player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena." + reason).withStyle(ChatFormatting.RED)); return false;
    }
    static BlockPos arrival(ServerLevel level, BlockPos center) {
        var preferred = MonsterArenaSite.arrival(center);
        if (MonsterArenaSite.ready(level, center)) return preferred;
        // A player can decorate this permanent home. An obstructed entrance must not erase that work.
        var nearby = EndJourney.nearby(level, preferred);
        return nearby != null && MonsterArenaSite.within(center, Vec3.atBottomCenterOf(nearby)) ? nearby : null;
    }
    static void requestReturn(ServerPlayer player, String reason) {
        var data = saved(player);
        if (!data.getBoolean("Ending")) { data.putBoolean("Ending", true); data.putString("Reason", reason); }
        RETURNS.put(player.getUUID(), player);
        stop(player);
    }
    private static void clearTrip(CompoundTag data) {
        for (var key : List.of("Return", "Run", "Ending", "Reason", "Wave", "Cleared", "ReturnWarned")) data.remove(key);
    }
    private static void stop(ServerPlayer player) {
        var attempt = SESSIONS.remove(player.getUUID());
        if (attempt != null) attempt.bar.removeAllPlayers();
        var data = saved(player); var level = player.server.getLevel(DIMENSION);
        if (level == null || !data.hasUUID("Run")) return;
        UUID run = data.getUUID("Run"); var discard = new ArrayList<Entity>();
        for (var entity : level.getAllEntities()) {
            var marker = entity.getPersistentData().getCompound(MOB_DATA);
            if (marker.hasUUID("Run") && run.equals(marker.getUUID("Run"))) discard.add(entity);
        }
        discard.forEach(Entity::discard);
    }

    private record Destination(ServerLevel level, Vec3 pos, float yaw, float pitch, boolean fallback) { }
    private static Destination destination(ServerPlayer player) {
        var address = saved(player).getCompound("Return"); var id = ResourceLocation.tryParse(address.getString("Dimension"));
        var target = id == null ? null : player.server.getLevel(ResourceKey.create(Registries.DIMENSION, id));
        var pos = new Vec3(address.getDouble("X"), address.getDouble("Y"), address.getDouble("Z"));
        float yaw = address.getFloat("Yaw"), pitch = address.getFloat("Pitch");
        if (!Float.isFinite(yaw)) yaw = 0; if (!Float.isFinite(pitch)) pitch = 0;
        boolean addressValid = target != null && target.dimension() != DIMENSION && target.dimension() != ProvingGround.DIMENSION
                && address.contains("X", Tag.TAG_DOUBLE) && Double.isFinite(pos.x) && Double.isFinite(pos.y) && Double.isFinite(pos.z)
                && Math.abs(pos.x) < 30_000_000 && Math.abs(pos.z) < 30_000_000 && pos.y > target.getMinBuildHeight();
        if (addressValid) {
            target.getChunk(BlockPos.containing(pos));
            if (target.getWorldBorder().isWithinBounds(BlockPos.containing(pos))
                    && target.noCollision(player, player.getBoundingBox().move(pos.subtract(player.position()))))
                return new Destination(target, pos, yaw, pitch, false);
            var safe = EndJourney.nearby(target, BlockPos.containing(pos));
            if (safe != null) return new Destination(target, Vec3.atBottomCenterOf(safe), yaw, pitch, true);
        }
        var overworld = player.server.overworld(); var safe = EndJourney.nearby(overworld, overworld.getSharedSpawnPos());
        return safe == null ? null : new Destination(overworld, Vec3.atBottomCenterOf(safe), yaw, pitch, true);
    }

    /** Leaves the actual player instance and all XP fields alone; only menu overflow needs separate custody. */
    static boolean finishReturn(ServerPlayer player) {
        var to = destination(player);
        if (to == null || !MonsterArenaInventory.settleMenu(player)) return false;
        player.stopRiding(); player.stopUsingItem(); player.fallDistance = 0; player.clearFire(); player.setDeltaMovement(Vec3.ZERO);
        player.changeDimension(new DimensionTransition(to.level(), to.pos(), Vec3.ZERO, to.yaw(), to.pitch(), DimensionTransition.PLAY_PORTAL_SOUND));
        if (player.level() != to.level() || player.position().distanceToSqr(to.pos()) > .0001) return false;
        var data = saved(player); String reason = data.getString("Reason"); int cleared = data.getInt("Cleared");
        clearTrip(data); RETURNS.remove(player.getUUID()); RETRY.remove(player.getUUID());
        MonsterArenaInventory.recover(player);
        player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena.returned", cleared, data.getInt("Best")).withStyle(ChatFormatting.GOLD));
        if (reason.equals("interrupted")) player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena.interrupted"));
        if (to.fallback()) player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena.fallback"));
        if (MonsterArenaInventory.pending(player) > 0) player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena.recovery_pending"));
        return true;
    }

    static int waveSize(int wave) { return (int) Math.min(MAX_MOBS, 4L + Math.max(0L, (long) wave - 1) / 2); }
    static double healthScale(int wave) { return 1 + Math.max(0L, (long) wave - 1) * .15; }
    static double damageScale(int wave) { return 1 + Math.max(0L, (long) wave - 1) * .06; }
    static List<EntityType<? extends Mob>> waveTypes(int wave) {
        var pool = new ArrayList<EntityType<? extends Mob>>(); pool.add(EntityType.ZOMBIE);
        if (wave >= 2) pool.add(EntityType.SPIDER);
        if (wave >= 3) pool.add(EntityType.SKELETON);
        if (wave >= 5) pool.add(EntityType.HUSK);
        if (wave >= 7) pool.add(EntityType.STRAY);
        if (wave >= 9) pool.add(EntityType.CAVE_SPIDER);
        if (wave >= 12) pool.add(EntityType.VINDICATOR);
        if (wave >= 16) pool.add(EntityType.WITHER_SKELETON);
        if (wave >= 20) pool.add(EntityType.WITCH);
        return List.copyOf(pool);
    }

    private static boolean spawn(Session attempt, int index) {
        var level = attempt.player.serverLevel(); var pool = waveTypes(attempt.wave);
        var type = pool.get(Math.floorMod(index + attempt.wave - 1, pool.size())); var mob = type.create(level);
        if (mob == null) return false;
        var points = MonsterArenaSite.spawns(attempt.home);
        for (int offset = 0; offset < points.size(); offset++) {
            var at = points.get((index + offset) % points.size());
            // A generated block chunk can precede its entity load. Do not issue an invisible roster member.
            if (level.getChunkSource().getChunkNow(at.getX() >> 4, at.getZ() >> 4) == null
                    || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(at.getX() >> 4, at.getZ() >> 4))) continue;
            mob.moveTo(at.getX() + .5, at.getY(), at.getZ() + .5, 0, 0);
            if (mob.distanceToSqr(attempt.player) < 16 || !level.noCollision(mob)
                    || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) continue;
            var marker = new CompoundTag(); marker.putUUID("Owner", attempt.player.getUUID()); marker.putUUID("Run", attempt.run);
            marker.putInt("Wave", attempt.wave); marker.putDouble("DamageScale", damageScale(attempt.wave));
            mob.getPersistentData().put(MOB_DATA, marker); mob.setPersistenceRequired(); mob.setCanPickUpLoot(false);
            if (mob instanceof Zombie zombie) {
                zombie.setBaby(false); zombie.setCanBreakDoors(false);
                var reinforcement = zombie.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
                if (reinforcement != null) reinforcement.setBaseValue(0);
            }
            if (mob instanceof Raider raider) raider.setCanJoinRaid(false);
            var weapon = type == EntityType.SKELETON || type == EntityType.STRAY ? Items.BOW
                    : type == EntityType.VINDICATOR ? Items.IRON_AXE : type == EntityType.WITHER_SKELETON ? Items.STONE_SWORD : Items.AIR;
            mob.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon)); mob.setDropChance(EquipmentSlot.MAINHAND, 0);
            var health = mob.getAttribute(Attributes.MAX_HEALTH);
            if (health != null) { health.setBaseValue(Math.min(1024, health.getBaseValue() * healthScale(attempt.wave))); mob.setHealth(mob.getMaxHealth()); }
            var speed = mob.getAttribute(Attributes.MOVEMENT_SPEED);
            if (speed != null) speed.setBaseValue(speed.getBaseValue() * (1 + Math.min(.35, Math.max(0L, (long) attempt.wave - 1) * .01)));
            mob.setTarget(attempt.player); mob.restrictTo(attempt.home, 24);
            if (!level.addFreshEntity(mob)) return false;
            attempt.monsters.add(mob.getUUID()); return true;
        }
        return false;
    }

    static void tick(MinecraftServer server) {
        // An unused hit guard must never follow a player through a delayed return or retry.
        if (!LETHAL_HUSKS.isEmpty()) LETHAL_HUSKS.clear();
        for (var event : List.copyOf(DEATHS.values())) {
            if (event.getEntity().level().getServer() != server) continue;
            DEATHS.remove(event.getEntity().getUUID());
            var marker = event.getEntity().getPersistentData().getCompound(MOB_DATA);
            var attempt = marker.hasUUID("Owner") ? SESSIONS.get(marker.getUUID("Owner")) : null;
            if (attempt != null && marker.hasUUID("Run") && attempt.run.equals(marker.getUUID("Run"))
                    && !event.isCanceled() && event.getEntity().getHealth() <= 0 && event.getEntity().isDeadOrDying())
                attempt.monsters.remove(event.getEntity().getUUID());
        }
        for (var player : List.copyOf(RETURNS.values())) {
            if (player.server != server || player.hasDisconnected()) continue;
            if (RETRY.getOrDefault(player.getUUID(), 0) > server.getTickCount()) continue;
            if (!finishReturn(player)) {
                RETRY.put(player.getUUID(), server.getTickCount() + 20);
                if (!saved(player).getBoolean("ReturnWarned")) {
                    fail(player, "return_blocked"); saved(player).putBoolean("ReturnWarned", true);
                }
            }
        }
        for (var attempt : List.copyOf(SESSIONS.values())) {
            var player = attempt.player;
            if (player.server != server) continue;
            if (!inside(player) || !active(player)) { stop(player); continue; }
            if (player.hasDisconnected()) { requestReturn(player, "interrupted"); continue; }
            if (player.isCreative() || player.isSpectator() || player.level().getDifficulty() == Difficulty.PEACEFUL
                    || !MonsterArenaSite.within(attempt.home, player.position())) { requestReturn(player, "left"); continue; }
            if (attempt.countdown > 0) {
                if (--attempt.countdown == 0) { attempt.wave++; attempt.spawned = 0; attempt.stalled = 0; saved(player).putInt("Wave", attempt.wave); }
                updateBar(attempt); continue;
            }
            var level = player.serverLevel();
            // An unloaded/discarded entity is not a win. A confirmed death above is the only roster debit.
            if (attempt.monsters.stream().anyMatch(id -> !(level.getEntity(id) instanceof Mob))) {
                requestReturn(player, "interrupted"); continue;
            }
            if (attempt.spawned < waveSize(attempt.wave) && server.getTickCount() % 10 == 0) {
                int made = 0;
                while (made < 4 && attempt.spawned < waveSize(attempt.wave) && spawn(attempt, attempt.spawned)) { attempt.spawned++; made++; }
                attempt.stalled = made > 0 ? 0 : attempt.stalled + 10;
                if (attempt.stalled >= 600) { fail(player, "spawn_blocked"); requestReturn(player, "left"); continue; }
            }
            if (attempt.spawned == waveSize(attempt.wave) && attempt.monsters.isEmpty()) {
                attempt.cleared = attempt.wave; attempt.countdown = REST_TICKS;
                var data = saved(player); data.putInt("Cleared", attempt.cleared); data.putInt("Best", Math.max(data.getInt("Best"), attempt.cleared));
                player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena.cleared", attempt.cleared, REST_TICKS / 20).withStyle(ChatFormatting.GREEN));
            }
            if (server.getTickCount() % 20 == 0) {
                for (var id : attempt.monsters) if (level.getEntity(id) instanceof Mob mob) {
                    mob.setTarget(player);
                    if (!MonsterArenaSite.within(attempt.home, mob.position())) {
                        var at = MonsterArenaSite.spawns(attempt.home).getFirst(); mob.teleportTo(at.getX() + .5, at.getY(), at.getZ() + .5);
                    }
                }
                updateBar(attempt);
            }
        }
        if (server.getTickCount() % 20 == 0) for (var player : server.getPlayerList().getPlayers()) {
            if (inside(player) && session(player) == null && !RETURNS.containsKey(player.getUUID())) requestReturn(player, "interrupted");
            if (MonsterArenaInventory.pending(player) > 0 && !inside(player)) MonsterArenaInventory.recover(player);
        }
    }

    private static void updateBar(Session attempt) {
        if (attempt.countdown > 0) {
            attempt.bar.setColor(BossEvent.BossBarColor.YELLOW);
            attempt.bar.setName(Component.translatable("message.coppermine.monster_arena.countdown", attempt.wave + 1, (attempt.countdown + 19) / 20));
            attempt.bar.setProgress(attempt.countdown / (float) (attempt.wave == 0 ? ARRIVAL_TICKS : REST_TICKS));
        } else {
            int remaining = waveSize(attempt.wave) - attempt.spawned + attempt.monsters.size();
            attempt.bar.setColor(BossEvent.BossBarColor.RED);
            attempt.bar.setName(Component.translatable("message.coppermine.monster_arena.wave", attempt.wave, remaining));
            attempt.bar.setProgress(remaining / (float) waveSize(attempt.wave));
        }
    }
    static void status(ServerPlayer player) {
        var data = saved(player); var attempt = session(player);
        player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena.status", attempt == null ? 0 : attempt.wave,
                attempt == null ? 0 : attempt.monsters.size(), data.getInt("Best"), MonsterArenaInventory.pending(player)));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void defeated(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || !inside(player)) return;
        // This runs before ServerPlayer's drop/Curios/clone/stat paths. The health change must be synchronous.
        event.setCanceled(true); player.setHealth(player.getMaxHealth()); player.removeAllEffects(); player.setAbsorptionAmount(0);
        player.getFoodData().setFoodLevel(20); player.getFoodData().setSaturation(5); player.setAirSupply(player.getMaxAirSupply());
        player.clearFire(); player.fallDistance = 0; player.invulnerableTime = 100;
        requestReturn(player, "defeated");
        // Husk.doHurtTarget adds Hunger only after damage returns, even when stop() discarded the husk.
        if (event.getSource().is(DamageTypes.MOB_ATTACK) && event.getSource().getDirectEntity() instanceof Husk husk
                && husk.getMainHandItem().isEmpty()) LETHAL_HUSKS.put(player, husk);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void finishingHunger(MobEffectEvent.Applicable event) {
        if (event.getEntity() instanceof ServerPlayer player && inside(player)
                && event.getEffectInstance().is(MobEffects.HUNGER) && event.getEffectSource() instanceof Husk husk
                && LETHAL_HUSKS.remove(player, husk)) event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void monsterDied(LivingDeathEvent event) {
        if (event.getEntity().getPersistentData().getCompound(MOB_DATA).hasUUID("Run")) DEATHS.put(event.getEntity().getUUID(), event);
    }
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void damage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && inside(player) && saved(player).getBoolean("Ending")) { event.setCanceled(true); return; }
        var source = event.getSource().getDirectEntity();
        var marker = source == null ? new CompoundTag() : source.getPersistentData().getCompound(MOB_DATA);
        if (!marker.hasUUID("Owner")) {
            source = event.getSource().getEntity(); marker = source == null ? new CompoundTag() : source.getPersistentData().getCompound(MOB_DATA);
        }
        if (marker.hasUUID("Owner")) {
            if (event.getEntity() instanceof Player player && !player.getUUID().equals(marker.getUUID("Owner"))) { event.setCanceled(true); return; }
            double scale = marker.getDouble("DamageScale");
            if (Double.isFinite(scale) && scale > 1) event.setAmount((float) Math.min(1_000_000, event.getAmount() * scale));
        }
        var target = event.getEntity().getPersistentData().getCompound(MOB_DATA);
        if (target.hasUUID("Owner") && event.getSource().getEntity() instanceof Player player && !player.getUUID().equals(target.getUUID("Owner"))) event.setCanceled(true);
    }
    @SubscribeEvent static void joined(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.getLevel().dimension() != DIMENSION) return;
        var entity = event.getEntity();
        if (entity instanceof Creeper) { event.setCanceled(true); return; }
        if (entity instanceof Projectile projectile && projectile.getOwner() != null) {
            var owner = projectile.getOwner().getPersistentData().getCompound(MOB_DATA);
            if (owner.hasUUID("Run")) entity.getPersistentData().put(MOB_DATA, owner.copy());
        }
        var marker = entity.getPersistentData().getCompound(MOB_DATA);
        if (marker.hasUUID("Run")) {
            var attempt = marker.hasUUID("Owner") ? SESSIONS.get(marker.getUUID("Owner")) : null;
            if (attempt == null || !attempt.run.equals(marker.getUUID("Run"))) event.setCanceled(true);
        }
    }
    @SubscribeEvent static void natural(FinalizeSpawnEvent event) {
        if (event.getLevel().getLevel().dimension() == DIMENSION && event.getSpawnType() != MobSpawnType.COMMAND) BlockedSpawns.block(event);
    }
    @SubscribeEvent static void conversion(LivingConversionEvent.Pre event) {
        if (event.getEntity().getPersistentData().getCompound(MOB_DATA).hasUUID("Run")) { event.setCanceled(true); event.setConversionTimer(600); }
    }
    @SubscribeEvent static void spawnPoint(PlayerSetSpawnEvent event) { if (event.getSpawnLevel() == DIMENSION) event.setCanceled(true); }
    @SubscribeEvent static void changed(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        if (event.getFrom() == DIMENSION && event.getTo() != DIMENSION && !saved(player).getBoolean("Ending")) {
            stop(player); clearTrip(saved(player));
        }
    }
    @SubscribeEvent static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && (inside(player) || active(player) || saved(player).getBoolean("Ending"))) requestReturn(player, "interrupted");
    }
    @SubscribeEvent static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && (inside(player) || active(player))) {
            LETHAL_HUSKS.remove(player);
            requestReturn(player, "interrupted"); RETURNS.remove(player.getUUID()); RETRY.remove(player.getUUID());
            MonsterArenaInventory.settleMenu(player);
        }
    }
    @SubscribeEvent static void serverTick(ServerTickEvent.Post event) { tick(event.getServer()); }
    @SubscribeEvent static void stopping(ServerStoppingEvent event) {
        // Settle live menus before the server's first shutdown save, even before logout is dispatched.
        for (var player : event.getServer().getPlayerList().getPlayers()) if (inside(player) || active(player)) {
            requestReturn(player, "interrupted"); MonsterArenaInventory.settleMenu(player);
        }
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) {
        LETHAL_HUSKS.clear();
        SESSIONS.values().forEach(s -> s.bar.removeAllPlayers()); SESSIONS.clear(); RETURNS.clear(); DEATHS.clear(); RETRY.clear();
    }
    @SubscribeEvent static void commands(RegisterCommandsEvent event) {
        var arena = Commands.literal("arena").executes(c -> enter(c.getSource().getPlayerOrException()) ? 1 : 0)
                .then(Commands.literal("leave").executes(c -> leave(c.getSource().getPlayerOrException()) ? 1 : 0))
                .then(Commands.literal("status").executes(c -> { status(c.getSource().getPlayerOrException()); return 1; }))
                .then(Commands.literal("recover").executes(c -> {
                    var player = c.getSource().getPlayerOrException(); int amount = MonsterArenaInventory.recover(player);
                    player.sendSystemMessage(Component.translatable("message.coppermine.monster_arena.recovered", amount, MonsterArenaInventory.pending(player))); return 1;
                }));
        event.getDispatcher().register(Commands.literal(Copperline.COMMAND).then(Commands.literal("monster").then(arena))
                .then(Commands.literal("home").then(Commands.literal("arena").executes(c -> enter(c.getSource().getPlayerOrException()) ? 1 : 0))));
    }
}
