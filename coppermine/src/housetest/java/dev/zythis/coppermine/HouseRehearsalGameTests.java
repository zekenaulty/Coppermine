package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.PoiTypeTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** A single unrotated batch-six cottage in a disposable server. Coordinates are template-local. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HouseRehearsalGameTests {
    // Pin both external builds of the same #617 design independently of the gzip writer.
    private static final String CONTROL = "8d606d88d8f0e3734be14edc7025236b3b104f8060b41253f889d3ba44b071b4";
    private static final String REPAIRED = "7f49f4c5036104a5b214f5edd1feb0f5930d48701efcf1c3aa58777806cc4e82";
    private static final boolean AFTER = Boolean.getBoolean("coppermine.houseAfter");
    private static final int LEFT = AFTER ? 20 : 27;

    @GameTest(template="works_lot", batch="archive617", timeoutTicks=18000)
    public static void cottageOvernight(GameTestHelper h) throws Exception {
        var bytes = Files.readAllBytes(Path.of(System.getProperty("coppermine.houseTemplate")));
        String variant = AFTER ? "after" : "before";
        try (var raw = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            var digest = MessageDigest.getInstance("SHA-256").digest(raw.readNBytes(16 * 1024 * 1024));
            String actual = HexFormat.of().formatHex(digest);
            log("INPUT variant=%s nbt_sha256=%s", variant, actual);
            h.assertTrue(actual.equals(AFTER ? REPAIRED : CONTROL), "Wrong #617 cottage for " + variant + " trial");
        }
        var tag = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtAccounter.create(16 * 1024 * 1024));
        var level = h.getLevel();
        var template = new StructureTemplate();
        template.load(level.holderLookup(Registries.BLOCK), tag);
        if (AFTER) BlockConnections.connect(template);
        // Center the occupied hall in the GameTest's ticking chunks, above the superflat surface.
        var origin = h.absolutePos(new BlockPos(-10, 3, -10));
        log("SETUP variant=%s source_gzip_sha256=%s origin=%s size=%s rotation=none seed=%d", variant,
            HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)),
            origin.toShortString(), template.getSize().toShortString(), level.getSeed());
        var settings = new StructurePlaceSettings().setIgnoreEntities(true);
        h.assertTrue(template.placeInWorld(level, origin, origin, settings, level.random, 3), "Cannot place cottage");
        var entities = tag.getList("entities", Tag.TAG_COMPOUND);
        h.assertTrue(entities.size() == 1, "Expected the template's one resident");
        var resident = entities.getCompound(0).getCompound("nbt");
        // Wait for placement callbacks to register the POIs before creating the resident.
        h.runAfterDelay(5, () -> new Trial(h, origin).start(resident));
    }

    private static void log(String format, Object... args) {
        LogUtils.getLogger().info("HOUSE617 {}", String.format(Locale.ROOT, format, args));
    }

    private static String xyz(Vec3 v) {
        return String.format(Locale.ROOT, "(%.2f,%.2f,%.2f)", v.x, v.y, v.z);
    }

    // Count only ground contact with a tread. The supporting block can differ from the center of the body.
    private static final class Flight {
        final String name;
        final int first, direction;
        int count, contacts;
        double apex, peakDrop, peakFall;
        boolean shortcut, landed;

        Flight(String name, boolean up) {
            this.name = name;
            first = up ? 0 : 5;
            direction = up ? 1 : -1;
        }

        void sample(LivingEntity actor, BlockPos origin) {
            // After the actual exit, a villager can wander back near the
            // stair before working. Continue tracking health and fall distance
            // separately through the second work tick.
            if (landed) return;
            var feet = actor.position().subtract(Vec3.atLowerCornerOf(origin));
            if (feet.x < LEFT-1 || feet.x >= LEFT+3 || feet.z < 21 || feet.z >= 29) {
                apex = feet.y;
                return;
            }
            // fallDistance resets on landing. Also measure the entire descent to contact.
            peakFall = Math.max(peakFall, actor.fallDistance);
            peakDrop = Math.max(peakDrop, apex - feet.y);
            apex = actor.onGround() ? feet.y : Math.max(apex, feet.y);
            if (actor.onClimbable() || (feet.y > 2 && feet.y < 6.5 && (feet.x < LEFT || feet.x >= LEFT+2))) shortcut = true;
            if (!actor.onGround()) return;
            var support = actor.getOnPos().subtract(origin);
            int exitZ = (direction == 1) == AFTER ? 21 : 28;
            if (count == 6 && support.getY() == (direction == 1 ? 6 : 0)
                && support.getZ() == exitZ && support.getX() >= LEFT && support.getX() <= LEFT+1) {
                landed = true;
                log("LANDED %s support=%s xyz=%s", name, support.toShortString(), xyz(feet));
                return;
            }
            int row = AFTER ? 27 - support.getZ() : support.getZ() - 22;
            if (row < 0 || row >= 6 || support.getY() != row + 1 || support.getX() < LEFT || support.getX() > LEFT+1) return;
            if ((contacts & (1 << row)) == 0) {
                contacts |= 1 << row;
                if (row == first + count * direction) count++;
                else shortcut = true;
                log("TREAD %s row=%d support=%s xyz=%s", name, row + 1, support.toShortString(), xyz(feet));
            }
        }

        boolean traversed() {
            return count == 6 && landed && !shortcut;
        }

        boolean safeFall() {
            // The longest ordinary drop between consecutive stair blocks is one block.
            return peakDrop <= 1.001 && peakFall <= 1.001;
        }

        void report() {
            log("FLIGHT %s in_order=%d/6 contacts=%02x shortcut=%s traversed=%s", name, count, contacts, shortcut, traversed());
            log("FALL %s peak_fall=%.3f peak_drop=%.3f safe=%s", name, peakFall, peakDrop, safeFall());
        }

        void verify(GameTestHelper h) {
            h.assertTrue(traversed(), name + " missed a tread or landing or cut the stairwell");
            h.assertTrue(safeFall(), name + " dropped more than one block");
        }
    }

    private static final class Trial {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos origin, smoker, bed, spare;
        final Vec3 offset;
        final Flight ascent = new Flight("resident_up", true), descent = new Flight("resident_down", false);
        Villager villager;
        long phaseStart, slept = -1, woke = -1, worked = -1;
        int phase, lastY = 1;
        float initialHealth, minimumHealth, descentFall;
        String prior = "";

        Trial(GameTestHelper h, BlockPos origin) {
            this.h = h;
            this.level = h.getLevel();
            this.origin = origin;
            offset = Vec3.atLowerCornerOf(origin);
            smoker = origin.offset(15, 1, 27);
            bed = origin.offset(17, 7, 17);
            spare = origin.offset(15, 7, 17);
        }

        void start(CompoundTag resident) {
            var entrance = origin.offset(22, 1, 16);
            h.assertTrue(level.isEmptyBlock(entrance) && level.isEmptyBlock(entrance.above()),
                "Expected open arch in this candidate");
            for (int row = 0; row < 6; row++) {
                for (int x : new int[]{LEFT, LEFT+1}) {
                    var state = level.getBlockState(origin.offset(x, row + 1, AFTER ? 27 - row : row + 22));
                    h.assertTrue(state.is(Blocks.OAK_STAIRS) && state.getValue(StairBlock.HALF) == Half.BOTTOM
                        && state.getValue(StairBlock.FACING) == (AFTER ? Direction.NORTH : Direction.SOUTH)
                        && state.getValue(StairBlock.SHAPE) == StairsShape.STRAIGHT, "Wrong tread at row " + (row + 1));
                }
            }
            // Walk before spawning the villager, so the unregistered test player cannot affect AI.
            h.assertTrue(walk(), "Missing player round trip on foot");
            reserve();
            level.setDayTime(2000);
            villager = (Villager) EntityType.create(resident, level).orElseThrow();
            var spawn = Vec3.atBottomCenterOf(origin.offset(22, 1, 21));
            villager.moveTo(spawn); // Initial spawn only. The Brain owns all later movement and activity.
            h.assertTrue(!villager.isBaby() && !villager.isNoAi() && !villager.isSleeping()
                && villager.getVillagerData().getProfession() == VillagerProfession.NONE
                && villager.getBrain().getMemory(MemoryModuleType.HOME).isEmpty()
                && villager.getBrain().getMemory(MemoryModuleType.JOB_SITE).isEmpty()
                && villager.getBrain().getMemory(MemoryModuleType.LAST_WORKED_AT_POI).isEmpty()
                && level.noCollision(villager) && level.addFreshEntity(villager), "Invalid starting villager");
            minimumHealth = initialHealth = villager.getHealth();
            log("SPAWN adult=%s id=%s initial=%s unemployed no_assigned_memories work_time=2000",
                villager.getName().getString(), villager.getUUID(), xyz(spawn.subtract(offset)));
            phaseStart = h.getTick();
            h.runAfterDelay(1, this::observe);
        }

        // Measure the sideways body clearance and headroom with the actual collision shapes.
        void clearance(ServerPlayer player, String label) {
            var box = player.getBoundingBox().deflate(1e-6);
            var blocks = level.getBlockCollisions(player, box.inflate(20, 16, 0));
            double left = Shapes.collide(Direction.Axis.X, box, blocks, -20);
            double right = Shapes.collide(Direction.Axis.X, box, blocks, 20);
            double up = Shapes.collide(Direction.Axis.Y, box, blocks, 16);
            log("CLEARANCE %s xyz=%s horizontal=%.3f height=%.3f", label, xyz(player.position().subtract(offset)),
                box.getXsize() + right - left, box.getYsize() + up);
        }

        boolean walk() {
            var up = new Flight("player_up", true);
            var down = new Flight("player_down", false);
            var player = CopperlineGameTests.actor(level, new GameProfile(UUID.randomUUID(), "Archivist"));
            player.setShiftKeyDown(false);
            player.setPos(Vec3.atBottomCenterOf(origin.offset(22, 1, 13)));
            h.assertTrue(!player.noPhysics && !player.getAbilities().flying && !player.isSpectator()
                && player.maxUpStep() <= 0.601 && level.noCollision(player), "Invalid walking fixture");
            log("PLAYER open_arch=(22,1,16) start=(22.50,1,13.50) width=%.2f height=%.2f step=%.2f",
                player.getBbWidth(), player.getBbHeight(), player.maxUpStep());
            // Each waypoint constrains X/Z only. Entity.move resolves support, collisions and auto-step.
            int base = AFTER ? 28 : 21, landing = AFTER ? 21 : 28;
            int[][] path = {{22,16}, {22,base}, {LEFT,base}, {LEFT,landing}, {22,landing}, {22,19}, {17,19},
                            {22,19}, {22,landing}, {LEFT,landing}, {LEFT,base}, {22,base}, {22,16}, {22,13}};
            int steps = 0;
            double fall = 0;
            for (int i = 0; i < path.length; i++) {
                var target = Vec3.atBottomCenterOf(origin.offset(path[i][0], 0, path[i][1]));
                boolean reached = false;
                for (int j = 0; j < 120; j++) {
                    var delta = target.subtract(player.position()).multiply(1, 0, 1);
                    if (delta.length() < .001 && player.onGround()) {
                        reached = true;
                        break;
                    }
                    var stride = delta.length() > .15 ? delta.normalize().scale(.15) : delta;
                    fall = (player.onGround() ? 0 : fall) * .98 - .08;
                    double before = player.getY();
                    player.move(MoverType.SELF, stride.add(0, fall, 0));
                    if (i == 3) up.sample(player, origin);
                    if (i == 10) down.sample(player, origin);
                    steps++;
                    if (player.getY() > before + player.maxUpStep() + .001 || player.onClimbable()
                        || !level.noCollision(player, player.getBoundingBox().deflate(1e-6))) {
                        log("PLAYER FAIL invalid movement at %s", xyz(player.position().subtract(offset)));
                        return false;
                    }
                }
                var feet = player.position().subtract(offset);
                if (!reached || Math.abs(feet.y - (i >= 3 && i <= 9 ? 7 : 1)) > .1) {
                    log("PLAYER FAIL waypoint=%d feet=%s", i, xyz(feet));
                    return false;
                }
                if (i == 0) clearance(player, "arch");
                if (i == 1) clearance(player, "hall");
                if (i == 3) clearance(player, "landing");
                if (i == 10) log("PLAYER returned_to_stair_base=%s", xyz(feet));
                if (i == 6) clearance(player, "bedside");
            }
            up.report();
            down.report();
            log("PLAYER moves=%d back_outside=%s", steps, xyz(player.position().subtract(offset)));
            up.verify(h);
            down.verify(h);
            return true;
        }

        void reserve() {
            var poi = level.getPoiManager();
            h.assertTrue(poi.existsAtPosition(PoiTypes.HOME, bed) && poi.existsAtPosition(PoiTypes.HOME, spare)
                && poi.existsAtPosition(PoiTypes.BUTCHER, smoker), "Missing bed or smoker POI");
            var center = origin.offset(22, 1, 21);
            var slots = poi.getInRange(type -> type.is(PoiTypes.HOME) || type.is(PoiTypeTags.ACQUIRABLE_JOB_SITE),
                center, 48, PoiManager.Occupancy.ANY).toList();
            int jobs = 0;
            for (var slot : slots) {
                var pos = slot.getPos();
                if (pos.equals(smoker) || pos.equals(bed)) continue;
                if (slot.getPoiType().is(PoiTypes.HOME)) h.assertTrue(pos.equals(spare), "Unexpected third bed");
                else jobs++;
                h.assertTrue(poi.take(type -> type.equals(slot.getPoiType()), (type, p) -> pos.equals(p), pos, 1)
                    .filter(pos::equals).isPresent() && poi.getFreeTickets(pos) == 0, "Cannot reserve " + pos);
            }
            h.assertTrue(poi.getFreeTickets(bed) == 1 && poi.getFreeTickets(spare) == 0
                && poi.getFreeTickets(smoker) == 1, "Wrong free POIs");
            log("POI spare_claimed=(15,7,17) other_jobs_claimed=%d free_home=(17,7,17) free_smoker=(15,1,27)", jobs);
        }

        String memory(MemoryModuleType<GlobalPos> key) {
            return villager.getBrain().getMemory(key).map(p -> p.pos().subtract(origin).toShortString()).orElse("-");
        }

        void diagnosePath() {
            var target = phase == 1 ? bed : smoker;
            // createPath caches its target on the navigator. Use a detached one for this diagnostic
            // so it cannot redirect the villager, even if the Brain replans on the following tick.
            var probe = new GroundPathNavigation(villager, level);
            probe.setCanOpenDoors(true);
            var path = probe.createPath(target, 1);
            var nodes = new StringBuilder();
            if (path != null) {
                for (int i = 0; i < path.getNodeCount(); i++) {
                    nodes.append('(').append(path.getNodePos(i).subtract(origin).toShortString()).append(')');
                }
            }
            log("PROBE phase=%d t=%d xyz=%s navigation_idle=%s range=%.1f target=%s reachable=%s path=%s",
                phase, h.getTick(), xyz(villager.position().subtract(offset)), villager.getNavigation().isDone(),
                villager.getAttributeValue(Attributes.FOLLOW_RANGE), target.subtract(origin).toShortString(),
                path != null && path.canReach(), path == null ? "none" : nodes);
        }

        void observe() {
            var v = villager;
            h.assertTrue(v.isAlive() && level.getEntity(v.getUUID()) == v && !v.isBaby(), "Lost the original adult");
            minimumHealth = Math.min(minimumHealth, v.getHealth());
            h.assertTrue(phase != 1 || slept < 0 || v.isSleeping(), "Resident woke before completing 100 ticks of sleep");
            long tick = h.getTick();
            if (tick - phaseStart == 451 && !v.isSleeping()) diagnosePath();
            var brain = v.getBrain();
            var at = v.position().subtract(offset);
            int y = (int)Math.floor(at.y);
            if (phase == 1 && !v.isSleeping()) ascent.sample(v, origin);
            if (phase == 2 && !v.isSleeping()) {
                descent.sample(v, origin);
                descentFall = Math.max(descentFall, v.fallDistance);
            }
            long work = brain.getMemory(MemoryModuleType.LAST_WORKED_AT_POI).orElse(-1L);
            String state = brain.getActiveNonCoreActivity().map(Object::toString).orElse("-")
                + " job=" + memory(MemoryModuleType.JOB_SITE) + " home=" + memory(MemoryModuleType.HOME)
                + " sleeping=" + v.isSleeping() + " LAST_WORKED_AT_POI=" + work;
            if (!state.equals(prior) || y != lastY || tick % 500 == 0) {
                log("AI t=%d game=%d day=%d xyz=%s grounded=%s fall=%.2f hp=%.1f %s", tick, level.getGameTime(),
                    level.getDayTime(), xyz(at), v.onGround(), v.fallDistance, v.getHealth(), state);
                prior = state;
            }
            lastY = y;
            // WorkAtPoi records the current game tick, including when standing on the smoker.
            boolean working = work == level.getGameTime() && v.getVillagerData().getProfession() == VillagerProfession.BUTCHER
                && brain.getMemory(MemoryModuleType.JOB_SITE).filter(GlobalPos.of(level.dimension(), smoker)::equals).isPresent()
                && level.getBlockState(smoker).is(Blocks.SMOKER) && at.y <= 2
                && v.position().closerThan(Vec3.atCenterOf(smoker), 2);
            if (phase == 0 && working) {
                worked = work;
                phase = 1;
                phaseStart = tick;
                level.setDayTime(13000);
                log("DUSK t=%d initial_work=%d day=13000", tick, worked);
            } else if (phase == 1 && v.isSleeping()) {
                h.assertTrue(v.getSleepingPos().filter(bed::equals).isPresent()
                    && brain.getMemory(MemoryModuleType.HOME).filter(GlobalPos.of(level.dimension(), bed)::equals).isPresent(),
                    "Unexpected bed");
                if (slept < 0) slept = tick;
                if (tick - slept >= 100) {
                    phase = 2;
                    phaseStart = tick;
                    level.setDayTime(26000);
                    log("MORNING t=%d slept_since=%d day=26000", tick, slept);
                }
            } else if (phase == 2 && !v.isSleeping()) {
                if (woke < 0) woke = tick;
                if (working && work > worked) {
                    ascent.report();
                    descent.report();
                    log("DESCENT wake_to_work_peak_fall=%.3f", descentFall);
                    log("HEALTH initial=%.1f minimum=%.1f final=%.1f unchanged=%s",
                        initialHealth, minimumHealth, v.getHealth(), minimumHealth == initialHealth);
                    log("RESULT id=%s player=true initial_work=%d up=%s sleep=%d wake=%d down=%s second_work=%d",
                        v.getUUID(), worked, ascent.traversed(), slept, woke, descent.traversed(), work);
                    if (AFTER) {
                        ascent.verify(h);
                        descent.verify(h);
                        h.assertTrue(descentFall <= 1.001, "Resident fell more than a block on the way to work");
                        h.assertTrue(minimumHealth == initialHealth, "Resident lost health during the trial");
                    }
                    h.succeed();
                    return;
                }
            }
            if (tick - phaseStart > 5500) {
                ascent.report();
                descent.report();
                log("FAIL phase=%d t=%d xyz=%s %s", phase, tick, xyz(at), state);
                h.fail("Overnight phase " + phase + " timed out at " + xyz(at));
            }
            h.runAfterDelay(1, this::observe);
        }
    }
}
