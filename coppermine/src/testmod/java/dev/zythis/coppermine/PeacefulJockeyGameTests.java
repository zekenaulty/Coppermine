package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * #388: the GameTest Overworld is a peaceful home, so these reproduce the chicken jockeys found after dimension travel.
 * A blocked hostile spawn must not stay seated on a mount that joins the level, because that mount would save it and
 * the next chunk load would bring it back.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class PeacefulJockeyGameTests {
    /** About one baby zombie in ten tries to ride a chicken, so three hundred make a missed leak vanishingly unlikely. */
    private static final int TRIES = 300;

    private static <T extends Mob> T finalized(ServerLevel level, EntityType<T> type, Vec3 at, MobSpawnType reason, Object data) {
        var mob = type.create(level);
        mob.moveTo(at.x, at.y, at.z, 0, 0);
        DifficultyInstance difficulty = level.getCurrentDifficultyAt(BlockPos.containing(at));
        EventHooks.finalizeMobSpawn(mob, level, difficulty, reason, (net.minecraft.world.entity.SpawnGroupData) data);
        return mob;
    }

    private static Chicken farmChicken(GameTestHelper h, BlockPos local) {
        var chicken = h.spawn(EntityType.CHICKEN, local);
        chicken.setNoAi(true);
        return chicken;
    }

    private static CompoundTag saved(Entity root) {
        var tag = new CompoundTag();
        root.save(tag);
        return tag;
    }

    /** A natural baby zombie, blocked in a peaceful home, neither rides a farm chicken nor brings its own (#388). */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void blockedBabyZombiesLeaveNoChickenJockeys(GameTestHelper h) {
        var level = h.getLevel();
        // Two blocks from the spawn spot: inside a zombie's chicken search, outside the spot a new chicken would stand on.
        var farm = List.of(farmChicken(h, new BlockPos(1, 2, 1)), farmChicken(h, new BlockPos(6, 2, 6)));
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3)));
        var zombies = new ArrayList<Zombie>();
        // NaturalSpawner's order: finalize through NeoForge's hook, then add with passengers.
        for (int i = 0; i < TRIES; i++) {
            var zombie = finalized(level, EntityType.ZOMBIE, at, MobSpawnType.NATURAL, new Zombie.ZombieGroupData(true, true));
            level.tryAddFreshEntityWithPassengers(zombie);
            zombies.add(zombie);
        }
        long seated = zombies.stream().filter(Entity::isPassenger).count();
        h.assertTrue(seated == 0, seated + " of " + TRIES + " blocked baby zombies still ride a chicken");
        h.assertTrue(zombies.stream().noneMatch(Entity::isAddedToLevel), "a natural zombie joined the peaceful Overworld");
        var brought = level.getEntitiesOfClass(Chicken.class, new AABB(at, at).inflate(1)).stream().filter(c -> !farm.contains(c)).toList();
        h.assertTrue(brought.isEmpty(), "blocked zombies brought " + brought.size() + " chickens of their own");
        for (var chicken : farm) {
            h.assertTrue(!chicken.isChickenJockey() && !chicken.isVehicle() && !saved(chicken).contains("Passengers"),
                "a farm chicken was marked as a jockey or saves a rider: " + saved(chicken));
        }
        // A spawn the player asked for is untouched: it joins and its own setup still runs.
        var egg = finalized(level, EntityType.ZOMBIE, at, MobSpawnType.SPAWN_EGG, new Zombie.ZombieGroupData(true, false));
        level.tryAddFreshEntityWithPassengers(egg);
        h.assertTrue(egg.isAddedToLevel() && egg.isBaby(), "a spawn-egg zombie was blocked or skipped its own setup");
        egg.discard();
        farm.forEach(Entity::discard);
        h.succeed();
    }

    /** A blocked mob seated after its setup (the skeleton-horse trap's order) lets go; a blocked mount drops its riders. */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void aBlockedMobIsLetGoOfWhereverItSits(GameTestHelper h) {
        var level = h.getLevel();
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3)));
        // The trap's first rider: a horse already in the level, a blocked skeleton seated on it, then added.
        var horse = h.spawn(EntityType.SKELETON_HORSE, new BlockPos(3, 2, 3));
        var rider = finalized(level, EntityType.SKELETON, at, MobSpawnType.TRIGGERED, null);
        h.assertTrue(rider.isSpawnCancelled(), "the peaceful Overworld did not block a triggered skeleton");
        rider.startRiding(horse);
        level.addFreshEntityWithPassengers(rider);
        h.assertTrue(!rider.isAddedToLevel() && !rider.isPassenger() && !horse.isVehicle(),
            "a blocked skeleton still sits on a horse in the level");
        // The trap's other riders: a new horse carrying a blocked skeleton, added together.
        var second = finalized(level, EntityType.SKELETON_HORSE, at, MobSpawnType.TRIGGERED, null);
        var secondRider = finalized(level, EntityType.SKELETON, at, MobSpawnType.TRIGGERED, null);
        secondRider.startRiding(second);
        level.addFreshEntityWithPassengers(second);
        h.assertTrue(second.isAddedToLevel() && !secondRider.isAddedToLevel() && !second.isVehicle()
            && !saved(second).contains("Passengers"), "a horse in the level keeps its blocked rider: " + saved(second));
        // A blocked mount: its allowed rider joins on its own feet, not seated on nothing (and so never saved).
        var spider = finalized(level, EntityType.SPIDER, at, MobSpawnType.NATURAL, null);
        var passenger = EntityType.CHICKEN.create(level);
        passenger.moveTo(at.x, at.y, at.z, 0, 0);
        passenger.startRiding(spider, true);
        level.addFreshEntityWithPassengers(spider);
        h.assertTrue(!spider.isAddedToLevel() && passenger.isAddedToLevel() && !passenger.isPassenger(),
            "a rider of a blocked spider is still seated on it");
        for (var e : List.<Entity>of(horse, second, passenger)) e.discard();
        h.succeed();
    }

    /**
     * Riders the old leak already saved with home chickens are dropped when their chunk loads, and the chicken is ordinary
     * again. Named jockeys, carted mobs and ordinary chickens load as they were; other worlds are not touched (#388).
     */
    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void ridersTheOldLeakSavedAreDroppedOnLoad(GameTestHelper h) {
        var level = h.getLevel();
        // What the old leak saved: a home chicken marked as a jockey, carrying a baby zombie that never joined.
        var leaked = farmChicken(h, new BlockPos(2, 2, 2));
        leaked.setChickenJockey(true);
        var stray = EntityType.ZOMBIE.create(level);
        stray.setBaby(true);
        stray.moveTo(leaked.position());
        stray.startRiding(leaked, true);
        // A jockey the player named, a zombie villager carted home and an ordinary hen stay as they are.
        var named = farmChicken(h, new BlockPos(5, 2, 2));
        named.setChickenJockey(true);
        var pet = EntityType.ZOMBIE.create(level);
        pet.setBaby(true);
        pet.setCustomName(Component.literal("Gus"));
        pet.setPersistenceRequired();
        pet.moveTo(named.position());
        pet.startRiding(named, true);
        var cart = EntityType.MINECART.create(level);
        cart.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(2, 2, 5))));
        var patient = EntityType.ZOMBIE_VILLAGER.create(level);
        patient.moveTo(cart.position());
        patient.startRiding(cart, true);
        var hen = farmChicken(h, new BlockPos(5, 2, 5));
        // The dimension decides as well: only peaceful homes drop such riders.
        for (var dimension : List.of(Level.NETHER, Level.END, WildsContent.WILDS))
            h.assertTrue(!WorldStarts.strayJockey(stray, dimension), "a stray jockey would be dropped in " + dimension.location());
        h.assertTrue(WorldStarts.strayJockey(stray, Level.OVERWORLD) && !WorldStarts.strayJockey(pet, Level.OVERWORLD)
            && !WorldStarts.strayJockey(patient, Level.OVERWORLD) && !WorldStarts.strayJockey(hen, Level.OVERWORLD),
            "the stray-rider rule picked the wrong riders");

        List<Tag> chunk = new ArrayList<>();
        for (var root : List.<Entity>of(leaked, named, cart, hen)) chunk.add(saved(root));
        h.assertTrue(((CompoundTag) chunk.getFirst()).contains("Passengers"), "the old leak's chicken did not save its rider");
        for (var e : List.<Entity>of(leaked, named, hen)) e.discard();
        // A chunk load, as EntityStorage.loadEntities does it: read every entity (seating riders) first, then add each
        // with the loaded-from-disk join.
        var loaded = EntityType.loadEntitiesRecursive(chunk, level).toList();
        level.addLegacyChunkEntities(loaded.stream());

        h.assertTrue(level.getEntity(leaked.getUUID()) instanceof Chicken c && !c.isChickenJockey() && !c.isVehicle(),
            "the leaked chicken did not load as an ordinary chicken: " + level.getEntity(leaked.getUUID()));
        h.assertTrue(level.getEntity(stray.getUUID()) == null, "the leaked baby zombie loaded into the peaceful Overworld");
        h.assertTrue(level.getEntity(named.getUUID()) instanceof Chicken c && c.isChickenJockey()
            && level.getEntity(pet.getUUID()) instanceof Zombie z && z.getVehicle() == c, "a named jockey did not load intact");
        h.assertTrue(level.getEntity(patient.getUUID()) instanceof Mob m && m.getVehicle() != null
            && m.getVehicle().getUUID().equals(cart.getUUID()), "a carted zombie villager did not load in its cart");
        h.assertTrue(level.getEntity(hen.getUUID()) instanceof Chicken c && !c.isChickenJockey(), "an ordinary hen did not load");
        for (var id : List.of(leaked.getUUID(), named.getUUID(), pet.getUUID(), cart.getUUID(), patient.getUUID(), hen.getUUID())) {
            var e = level.getEntity(id);
            if (e != null) e.discard();
        }
        h.succeed();
    }
}
