package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.api.stress.BlockStressValues;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The island starts reserve real building space without supplying the player's machines. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public class IslandStartGameTests {
    private static final int R = IslandHomestead.MAX_RADIUS;
    private static final int SEA_RADIUS = R + 4;
    private static final BlockPos FIRST_OAK = new BlockPos(7, 0, 7);

    private record Fixture(WorldStarts.Kind kind, BlockPos origin, Set<ChunkPos> chunks) {}
    private record Rig(BlockPos firstWheel, BlockPos gauge) {}

    @GameTest(template="test_room", batch="island_starts", timeoutTicks=900)
    public static void bothIslandsKeepDistinctSpaciousWorkplotsAndAnEarnedStart(GameTestHelper h) {
        var fixtures = pair(h, 4096);
        var level = h.getLevel();
        var ocean = fixtures[1];
        Set<BlockPos> beach = new HashSet<>();
        var waterWitness = ocean.origin.offset(R + 2, -2, 0);
        h.startSequence().thenWaitUntil(() -> ready(h, fixtures)).thenExecute(() -> {
            for (var fixture : fixtures) {
                build(h, fixture);
                assertPlots(h, fixture);
                assertStarterKit(h, fixture);
                assertRoutes(h, fixture);
                var board = fixture.origin.offset(IslandHomestead.BOARD);
                h.assertTrue(level.getBlockState(board).is(VillageBoardContent.BOARD.get())
                    && level.isEmptyBlock(board.south()) && level.isEmptyBlock(board.south().above())
                    && level.getBlockState(board.below()).isFaceSturdy(level, board.below(), Direction.UP),
                    "first arrival has no accessible noticeboard in " + fixture.kind);
            }
            var skyShape = dryFootprint(h, fixtures[0]);
            var oceanShape = dryFootprint(h, ocean);
            var difference = new HashSet<>(skyShape);
            difference.removeAll(oceanShape);
            var otherDifference = new HashSet<>(oceanShape);
            otherDifference.removeAll(skyShape);
            h.assertTrue(difference.size() + otherDifference.size() >= 100,
                "Sky and Ocean still share essentially the same outline");
            for (var at : BlockPos.betweenClosed(ocean.origin.offset(-R, -1, -R), ocean.origin.offset(R, -1, R))) {
                if (!level.getBlockState(at).is(Blocks.SAND)) continue;
                beach.add(at.immutable());
                h.assertTrue(level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP),
                    "beach sand has no solid support at " + at.subtract(ocean.origin));
            }
            h.assertTrue(beach.size() >= 32, "Ocean lost its substantial sand shore: " + beach.size());
            // Refill a deliberately opened cell in the surrounding sea. Static, unticked water cannot pass.
            h.assertTrue(level.getFluidState(waterWitness).is(FluidTags.WATER), "ocean fixture has no surrounding sea");
            level.setBlockAndUpdate(waterWitness, Blocks.AIR.defaultBlockState());
            for (var direction : Direction.values())
                level.scheduleTick(waterWitness.relative(direction), Fluids.WATER, 5);
        }).thenWaitUntil(() -> h.assertTrue(level.getFluidState(waterWitness).is(FluidTags.WATER),
            "waiting for real fluid ticks in the surrounding sea"))
        .thenIdle(100).thenExecute(() -> {
            for (var at : beach) h.assertTrue(level.getBlockState(at).is(Blocks.SAND),
                "sand shore fell away after ticking at " + at.subtract(ocean.origin));
            h.assertTrue(level.getEntitiesOfClass(FallingBlockEntity.class,
                new AABB(Vec3.atLowerCornerOf(ocean.origin.offset(-R, -32, -R)),
                    Vec3.atLowerCornerOf(ocean.origin.offset(R + 1, 12, R + 1)))).isEmpty(),
                "the Ocean shoreline is still shedding falling blocks");
            for (var fixture : fixtures) {
                assertPlots(h, fixture);
                assertRoutes(h, fixture);
            }
        }).thenWaitUntil(() -> {
            // Remote chunks can finish fluid ticks before their asynchronous light updates arrive.
            for (var fixture : fixtures) {
                var face = fixture.origin.offset(StartBuilder.GEN_SPOT);
                h.assertTrue(level.getBrightness(LightLayer.BLOCK, face.above()) >= 9,
                        fixture.kind + " Cobbleforge needs permanent work light");
                for (int x = 3; x <= 7; x++) for (int z = -2; z <= 2; z++) {
                    var crop = fixture.origin.offset(x, 0, z);
                    if (level.getBlockState(crop).is(Blocks.WHEAT)) h.assertTrue(level.getBrightness(LightLayer.BLOCK, crop) >= 9,
                        fixture.kind + " wheat depends on daylight at " + x + "," + z);
                }
            }
        }).thenSucceed();
    }

    @GameTest(template="test_room", batch="island_starts", timeoutTicks=800)
    public static void bothOriginalAndFutureGrovesCanGrowVanillaOakRepeatedly(GameTestHelper h) {
        var fixtures = pair(h, 4608);
        var level = h.getLevel();
        h.startSequence().thenWaitUntil(() -> ready(h, fixtures)).thenExecute(() -> {
            for (var fixture : fixtures) {
                build(h, fixture);
                var first = fixture.origin.offset(FIRST_OAK);
                h.assertTrue(level.getBlockState(first).is(Blocks.OAK_LOG) && !MiningSkill.isPlaced(level, first),
                    fixture.kind + " has no natural first oak for Harvest progress");
            }
        }).thenIdle(40).thenExecute(() -> {
            for (var fixture : fixtures) {
                var first = fixture.origin.offset(FIRST_OAK);
                for (int cycle = 0; cycle < 3; cycle++) {
                    clearOak(level, first);
                    growOak(h, fixture, first, 7341L + cycle);
                }
                // Keep the original tree standing while the player establishes the second grove.
                Set<BlockPos> retainedOak = new HashSet<>();
                for (var at : BlockPos.betweenClosed(fixture.origin.offset(-R, 0, -R), fixture.origin.offset(R, 20, R))) {
                    var state = level.getBlockState(at);
                    if (state.is(Blocks.OAK_LOG) || state.is(Blocks.OAK_LEAVES)) retainedOak.add(at.immutable());
                }
                var plot = IslandHomestead.futureGrove(fixture.kind);
                var future = fixture.origin.offset(plot.minX() + plot.width() / 2, 0, plot.minZ() + plot.depth() / 2);
                for (int cycle = 0; cycle < 3; cycle++) {
                    if (cycle > 0) clearOak(level, future, retainedOak);
                    growOak(h, fixture, future, 9216L + cycle);
                    h.assertTrue(level.getBlockState(first).is(Blocks.OAK_LOG),
                        fixture.kind + " future grove displaced the first tree");
                }
            }
        }).thenSucceed();
    }

    @GameTest(template="test_room", batch="island_starts", timeoutTicks=800)
    public static void bothPowerPlotsFitAWorkingLargeWheelQuestLine(GameTestHelper h) {
        var fixtures = pair(h, 5120);
        Rig[] rigs = new Rig[fixtures.length];
        h.startSequence().thenWaitUntil(() -> ready(h, fixtures)).thenExecute(() -> {
            for (int i = 0; i < fixtures.length; i++) {
                build(h, fixtures[i]);
                assertPlots(h, fixtures[i]);
                rigs[i] = largeWheelRig(h, fixtures[i]);
            }
        }).thenWaitUntil(() -> {
            var level = h.getLevel();
            float capacity = 4 * 4 * (float) BlockStressValues.getCapacity(AllBlocks.LARGE_WATER_WHEEL.get());
            for (int i = 0; i < fixtures.length; i++) {
                var rig = rigs[i];
                for (int wheel = 0; wheel < 4; wheel++) {
                    var drive = HydraulicRigGameTests.wheel(level, rig.firstWheel.east(wheel));
                    h.assertTrue(drive != null && Math.abs(drive.getGeneratedSpeed()) == 4,
                        fixtures[i].kind + " power plot cannot drive large wheel " + wheel);
                }
                var meter = HydraulicRigGameTests.meter(level, rig.gauge);
                h.assertTrue(meter != null && Math.abs(meter.getSpeed()) == 256 && meter.getNetworkCapacity() == capacity,
                    fixtures[i].kind + " full six-doubling line has not reached its measured 256 RPM/capacity");
            }
        }).thenExecute(() -> {
            for (var fixture : fixtures) assertRoutes(h, fixture);
        }).thenSucceed();
    }

    private static Fixture[] pair(GameTestHelper h, int offset) {
        return new Fixture[] { fixture(h, offset, WorldStarts.Kind.SKY), fixture(h, offset + 160, WorldStarts.Kind.OCEAN) };
    }

    private static Fixture fixture(GameTestHelper h, int offset, WorldStarts.Kind kind) {
        // Also separate vertically from persistent Hub-home fixtures at the ordinary start height.
        var origin = WorldStartGameTests.high(h, offset).above(64);
        var level = h.getLevel();
        Set<ChunkPos> owned = new HashSet<>(), covered = new HashSet<>();
        h.testInfo.addListener(new GameTestListener() {
            private void release() { for (var chunk : owned) TestChunkHolds.release(level, chunk.x, chunk.z); owned.clear(); }
            @Override public void testStructureLoaded(GameTestInfo info) {}
            @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { release(); }
            @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { release(); }
            @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { release(); }
        });
        var min = new ChunkPos(origin.offset(-SEA_RADIUS, 0, -SEA_RADIUS));
        var max = new ChunkPos(origin.offset(SEA_RADIUS, 0, SEA_RADIUS));
        for (int x = min.x; x <= max.x; x++) for (int z = min.z; z <= max.z; z++) {
            var chunk = new ChunkPos(x, z);
            covered.add(chunk);
            if (owned.add(chunk)) TestChunkHolds.hold(level, x, z);
            level.getChunk(x, z);
        }
        return new Fixture(kind, origin, covered);
    }

    private static void ready(GameTestHelper h, Fixture... fixtures) {
        var level = h.getLevel();
        for (var fixture : fixtures) for (var chunk : fixture.chunks) {
            boolean entities = level.areEntitiesLoaded(chunk.toLong());
            boolean ticking = level.getChunkSource().isPositionTicking(chunk.toLong());
            h.assertTrue(entities && ticking, "waiting for " + fixture.kind + " chunk " + chunk
                + ": entitiesLoaded=" + entities + ", ticking=" + ticking);
        }
    }

    private static void build(GameTestHelper h, Fixture fixture) {
        var level = h.getLevel();
        var origin = fixture.origin;
        // Remote fixtures are not erased with the small template; clear only our own volume on a rerun.
        for (var at : BlockPos.betweenClosed(origin.offset(-SEA_RADIUS, -32, -SEA_RADIUS), origin.offset(SEA_RADIUS, 20, SEA_RADIUS)))
            if (!level.getBlockState(at).isAir()) level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        if (fixture.kind == WorldStarts.Kind.OCEAN) {
            // A bounded sea exercises the real beach without waterfalls escaping into the other GameTests.
            for (int x = -SEA_RADIUS; x <= SEA_RADIUS; x++) for (int z = -SEA_RADIUS; z <= SEA_RADIUS; z++) {
                level.setBlock(origin.offset(x, -6, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                boolean rim = Math.abs(x) == SEA_RADIUS || Math.abs(z) == SEA_RADIUS;
                for (int y = -5; y <= -1; y++) level.setBlock(origin.offset(x, y, z),
                    (rim ? Blocks.GLASS : Blocks.WATER).defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        h.assertTrue(WorldStarts.build(level, origin, fixture.kind).equals(origin), fixture.kind + " changed the shared arrival point");
        if (fixture.kind == WorldStarts.Kind.OCEAN) {
            for (var at : BlockPos.betweenClosed(origin.offset(-R - 2, -1, -R - 2), origin.offset(R + 2, -1, R + 2)))
                if (level.getBlockState(at).is(Blocks.WATER)) level.scheduleTick(at.immutable(), Fluids.WATER, 5);
        }
    }

    private static Set<BlockPos> dryFootprint(GameTestHelper h, Fixture fixture) {
        var level = h.getLevel();
        Set<BlockPos> footprint = new HashSet<>();
        int minX = R, maxX = -R, minZ = R, maxZ = -R;
        for (int x = -R; x <= R; x++) for (int z = -R; z <= R; z++) {
            var floor = fixture.origin.offset(x, -1, z);
            var state = level.getBlockState(floor);
            if (!state.getFluidState().isEmpty() || !state.isFaceSturdy(level, floor, Direction.UP)) continue;
            footprint.add(new BlockPos(x, 0, z));
            minX = Math.min(minX, x); maxX = Math.max(maxX, x); minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
        }
        h.assertTrue(footprint.size() > 380, fixture.kind + " shrank or retained the old cramped dry footprint: " + footprint.size());
        h.assertTrue(footprint.size() < (maxX - minX + 1) * (maxZ - minZ + 1) - 40,
            fixture.kind + " lost its shaped shoreline and became a rectangular platform");
        return footprint;
    }

    private static void assertPlots(GameTestHelper h, Fixture fixture) {
        var kind = fixture.kind;
        var plots = new IslandHomestead.Plot[] {IslandHomestead.power(kind), IslandHomestead.production(kind),
            IslandHomestead.utility(kind), IslandHomestead.farm(kind), IslandHomestead.futureGrove(kind)};
        for (int i = 0; i < plots.length; i++) for (int j = i + 1; j < plots.length; j++) {
            var a = plots[i]; var b = plots[j];
            h.assertTrue(a.maxX() < b.minX() || b.maxX() < a.minX() || a.maxZ() < b.minZ() || b.maxZ() < a.minZ(),
                kind + " reserves the same ground for two separate uses: " + a + " / " + b);
        }
        assertPlot(h, fixture, "power", IslandHomestead.power(kind), 16, 12, false, true);
        assertPlot(h, fixture, "production", IslandHomestead.production(kind), 12, 10, false, true);
        assertPlot(h, fixture, "utility", IslandHomestead.utility(kind), 5, 5, false, true);
        assertPlot(h, fixture, "farm", IslandHomestead.farm(kind), 9, 9, true, false);
        assertPlot(h, fixture, "future grove", IslandHomestead.futureGrove(kind), 7, 7, true, false);
    }

    private static void assertPlot(GameTestHelper h, Fixture fixture, String name, IslandHomestead.Plot plot,
                                   int minWidth, int minDepth, boolean soil, boolean deep) {
        var level = h.getLevel();
        String label = fixture.kind + " " + name;
        h.assertTrue(plot.width() >= minWidth && plot.depth() >= minDepth, label + " cannot fit the planned early work");
        for (int x = plot.minX(); x <= plot.maxX(); x++) for (int z = plot.minZ(); z <= plot.maxZ(); z++) {
            var floor = fixture.origin.offset(x, -1, z);
            var state = level.getBlockState(floor);
            h.assertTrue(state.getFluidState().isEmpty() && state.isFaceSturdy(level, floor, Direction.UP),
                label + " has an unsupported/wet floor at " + x + "," + z);
            if (soil) h.assertTrue(state.is(BlockTags.DIRT), label + " is not plantable soil at " + x + "," + z);
            if (deep) for (int depth = 2; depth <= 6; depth++) {
                var below = fixture.origin.offset(x, -depth, z);
                var support = level.getBlockState(below);
                h.assertTrue(support.getFluidState().isEmpty() && support.isFaceSturdy(level, below, Direction.UP),
                    label + " lacks room to excavate trenches/bottom ports at " + x + "," + (-depth) + "," + z);
            }
            for (int y = 0; y < 10; y++) h.assertTrue(level.getBlockState(fixture.origin.offset(x, y, z)).isAir(),
                label + " is obstructed or flooded at " + x + "," + y + "," + z);
        }
    }

    private static void assertStarterKit(GameTestHelper h, Fixture fixture) {
        var level = h.getLevel();
        var barrelPos = fixture.origin.offset(StartBuilder.BARREL);
        h.assertTrue(level.getBlockEntity(barrelPos) instanceof BarrelBlockEntity, fixture.kind + " lost the starter barrel");
        var barrel = (BarrelBlockEntity) level.getBlockEntity(barrelPos);
        h.assertTrue(barrel.countItem(Items.STONE_AXE) == 1 && barrel.countItem(Items.STONE_PICKAXE) == 1
            && barrel.countItem(Items.OAK_SAPLING) == 6 && barrel.countItem(Items.BONE_MEAL) == 8,
            fixture.kind + " must retain hand gathering, renewable trees and eight bone meal");
        for (int slot = 0; slot < barrel.getContainerSize(); slot++)
            h.assertTrue(!barrel.getItem(slot).is(ItemTags.LOGS), fixture.kind + " gives away loose starter logs");
        h.assertTrue(barrel.countItem(GardenContent.CROP_POT_ITEM.get()) == 0 && barrel.countItem(GardenContent.TREE_POT_ITEM.get()) == 0,
            fixture.kind + " gives away pots before the clay step");
        for (var at : BlockPos.betweenClosed(fixture.origin.offset(-R, 0, -R), fixture.origin.offset(R, 10, R)))
            h.assertTrue(!(level.getBlockState(at).getBlock() instanceof GardenPotBlock), fixture.kind + " has a free placed pot");
        for (int x : new int[] {-2, 2}) for (int z : new int[] {5, 7}) for (int y = 0; y < 3; y++)
            h.assertTrue(!level.getBlockState(fixture.origin.offset(x, y, z)).is(BlockTags.LOGS),
                fixture.kind + " workshop posts bypass the first living-tree harvest");
    }

    private static void assertRoutes(GameTestHelper h, Fixture fixture) {
        var level = h.getLevel();
        var origin = fixture.origin;
        h.assertTrue(standingOn(level, origin.below()) != null, fixture.kind + " arrival is not safe to stand on");
        var reachable = walkableFrom(level, origin);
        if (fixture.kind == WorldStarts.Kind.OCEAN) h.assertTrue(canReach(level, reachable, origin.offset(-16, 0, 9)),
            "Ocean landing is disconnected from the homestead");
        for (var target : new BlockPos[] {StartBuilder.BARREL, StartBuilder.GEN_SPOT, StartBuilder.WHEAT_SPRING,
                StartBuilder.CANE_SPRING, StartBuilder.HUB_GATE, new BlockPos(-1, 0, 6), new BlockPos(0, 0, 6),
                new BlockPos(4, 0, 1), FIRST_OAK})
            h.assertTrue(canReach(level, reachable, origin.offset(target)), fixture.kind + " has no safe station route to " + target);
        for (var plot : new IslandHomestead.Plot[] {IslandHomestead.power(fixture.kind), IslandHomestead.production(fixture.kind),
                IslandHomestead.utility(fixture.kind), IslandHomestead.farm(fixture.kind), IslandHomestead.futureGrove(fixture.kind)})
            h.assertTrue(reachable.stream().anyMatch(at -> plot.contains((int) Math.floor(at.x) - origin.getX(),
                    (int) Math.floor(at.z) - origin.getZ())), fixture.kind + " has an inaccessible work/garden reservation " + plot);
    }

    private static Vec3 standingOn(ServerLevel level, BlockPos floor) {
        var state = level.getBlockState(floor);
        // A waterlogged top slab is still a dry walking surface. Check the player's body above its collision top.
        double top = Double.NEGATIVE_INFINITY;
        for (var box : state.getCollisionShape(level, floor).toAabbs())
            if (box.maxX > .2 && box.minX < .8 && box.maxZ > .2 && box.minZ < .8) top = Math.max(top, box.maxY);
        if (!Double.isFinite(top)) return null;
        var feet = new Vec3(floor.getX() + .5, floor.getY() + top, floor.getZ() + .5);
        return clearBody(level, body(feet)) ? feet : null;
    }

    private static AABB body(Vec3 feet) { return new AABB(feet.x - .3, feet.y, feet.z - .3, feet.x + .3, feet.y + 1.8, feet.z + .3); }

    private static boolean clearBody(ServerLevel level, AABB body) {
        return level.noCollision(body) && level.getBlockStates(body).noneMatch(state -> !state.getFluidState().isEmpty()
            || state.is(Blocks.FIRE) || state.is(Blocks.SOUL_FIRE));
    }

    private static boolean clearStep(ServerLevel level, Vec3 from, Vec3 to) {
        double raised = Math.max(from.y, to.y);
        var a = body(from); var b = body(to);
        var highA = a.move(0, raised - from.y, 0); var highB = b.move(0, raised - to.y, 0);
        return clearBody(level, a.minmax(highA)) && clearBody(level, highA.minmax(highB)) && clearBody(level, highB.minmax(b));
    }

    private static Set<Vec3> walkableFrom(ServerLevel level, BlockPos origin) {
        Set<Vec3> seen = new HashSet<>();
        var queue = new ArrayDeque<Vec3>();
        var start = standingOn(level, origin.below());
        if (start == null) return seen;
        seen.add(start); queue.add(start);
        while (!queue.isEmpty()) {
            var at = queue.removeFirst();
            for (var direction : Direction.Plane.HORIZONTAL) {
                int x = (int) Math.floor(at.x) + direction.getStepX(), z = (int) Math.floor(at.z) + direction.getStepZ();
                if (Math.abs(x - origin.getX()) > R || Math.abs(z - origin.getZ()) > R) continue;
                for (int floorY = (int) Math.floor(at.y) - 2; floorY <= (int) Math.floor(at.y) + 1; floorY++) {
                    var next = standingOn(level, new BlockPos(x, floorY, z));
                    if (next == null || seen.contains(next) || Math.abs(next.y - at.y) > 1.000001
                        || next.y < origin.getY() - 1 || next.y > origin.getY() + 2) continue;
                    if (clearStep(level, at, next)) { seen.add(next); queue.add(next); }
                }
            }
        }
        return seen;
    }

    private static boolean canReach(ServerLevel level, Set<Vec3> route, BlockPos target) {
        for (var at : route) {
            if (Math.abs(at.x - target.getX() - .5) + Math.abs(at.y - target.getY()) + Math.abs(at.z - target.getZ() - .5) > 3) continue;
            var hit = level.clip(new ClipContext(at.add(0, 1.62, 0), Vec3.atCenterOf(target), ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(target)) return true;
        }
        return false;
    }

    private static void clearOak(ServerLevel level, BlockPos stump) {
        clearOak(level, stump, Set.of());
    }

    private static void clearOak(ServerLevel level, BlockPos stump, Set<BlockPos> retainedOak) {
        for (var at : BlockPos.betweenClosed(stump.offset(-4, 0, -4), stump.offset(4, 17, 4))) {
            var state = level.getBlockState(at);
            if (!retainedOak.contains(at) && (state.is(Blocks.OAK_LOG) || state.is(Blocks.OAK_LEAVES)))
                level.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static void growOak(GameTestHelper h, Fixture fixture, BlockPos stump, long seed) {
        var level = h.getLevel();
        h.assertTrue(level.getBlockState(stump.below()).is(BlockTags.DIRT), fixture.kind + " grove lost its planting soil");
        level.setBlockAndUpdate(stump, Blocks.OAK_SAPLING.defaultBlockState());
        var sapling = (SaplingBlock) Blocks.OAK_SAPLING;
        var random = RandomSource.create(seed);
        for (int attempt = 0; attempt < 16 && level.getBlockState(stump).is(Blocks.OAK_SAPLING); attempt++)
            sapling.performBonemeal(level, random, stump, level.getBlockState(stump));
        h.assertTrue(level.getBlockState(stump).is(Blocks.OAK_LOG) && level.getBlockState(stump.above(2)).is(Blocks.OAK_LOG)
            && !MiningSkill.isPlaced(level, stump), fixture.kind + " oak could not grow naturally at " + stump.subtract(fixture.origin) + ", seed " + seed);
    }

    private static Rig largeWheelRig(GameTestHelper h, Fixture fixture) {
        var level = h.getLevel();
        var plot = IslandHomestead.power(fixture.kind);
        var first = fixture.origin.offset(plot.minX() + 2, 2, plot.minZ() + 4);
        // Reuse the authored hydraulic fixture's components, placed on the player's actual reserved ground.
        HydraulicRigGameTests.flume(level, first.below(2).north(3), Direction.SOUTH, 4, 7);
        for (int wheel = 0; wheel < 4; wheel++) HydraulicRigGameTests.putWheel(level, first.east(wheel), true, false);
        var gear = first.east(4);
        for (int stage = 0; stage < 6; stage++) {
            level.setBlockAndUpdate(gear, AllBlocks.LARGE_COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            var small = gear.above().relative(stage % 2 == 0 ? Direction.SOUTH : Direction.NORTH);
            level.setBlockAndUpdate(small, AllBlocks.COGWHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            gear = small.east();
        }
        HydraulicRigGameTests.gauge(level, gear);
        h.assertTrue(plot.contains(gear.getX() - fixture.origin.getX(), gear.getZ() - fixture.origin.getZ()),
            fixture.kind + " hydraulic output leaves the dedicated power plot");
        return new Rig(first, gear);
    }
}
