package dev.zythis.coppermine;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import dev.zythis.coppermine.ReactorJacket.Check;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static dev.zythis.coppermine.ReactorJacket.Side.LEFT;
import static dev.zythis.coppermine.ReactorJacket.Side.RIGHT;
import static net.minecraft.core.Direction.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ReactorJacketGameTests {
    private static final String BATCH = "reactor_jacket";
    private static final BlockPos CENTER = new BlockPos(3, 2, 3);

    private static CompactReactorEntity place(ServerLevel level, BlockPos at, Direction front) {
        level.setBlockAndUpdate(at, CompactReactorContent.BLOCK.get().defaultBlockState().setValue(HORIZONTAL_FACING, front));
        return (CompactReactorEntity) level.getBlockEntity(at);
    }

    private static ServerPlayer actor(GameTestHelper h, BlockPos at) {
        var player = IntegratedKilnGameTests.actor(h, at);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static void bank(ServerLevel level, BlockPos at, Direction inward) {
        level.setBlockAndUpdate(at, CompactReactorContent.HEADER.get().defaultBlockState().setValue(HORIZONTAL_FACING, inward));
        level.setBlockAndUpdate(at.above(), CompactReactorContent.FIN.get().defaultBlockState());
    }

    private static CompactReactorEntity built(GameTestHelper h, boolean both) {
        var level = h.getLevel();
        var at = h.absolutePos(CENTER);
        var reactor = place(level, at, SOUTH);
        var player = actor(h, at);
        bank(level, at.west(), EAST);
        h.assertTrue(reactor.jacket.configure(player, LEFT, true), "left bank rejected");
        if (both) {
            bank(level, at.east(), WEST);
            h.assertTrue(reactor.jacket.configure(player, RIGHT, true), "right bank rejected");
        }
        reactor.port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get(), 2), false);
        return reactor;
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void aHeaderHasExactlyOneInletInEveryOrientation(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(CENTER);
        var player = actor(h, at);
        for (var front : Direction.Plane.HORIZONTAL) {
            Direction left = switch (front) {
                case NORTH -> EAST;
                case SOUTH -> WEST;
                case WEST -> NORTH;
                case EAST -> SOUTH;
                default -> throw new IllegalStateException();
            };
            var first = place(level, at, front);
            var shared = at.relative(left);
            var rival = place(level, at.relative(left, 2), front);
            bank(level, shared, left.getOpposite());
            h.assertTrue(first.jacket.configure(player, LEFT, true) && first.ratedWatts() == 72_000,
                    "failed to fit toward " + front);
            h.assertTrue(!rival.jacket.configure(player, RIGHT, true) && rival.ratedWatts() == 48_000,
                    "reversed header served another reactor");
            bank(level, shared, left);
            h.assertTrue(rival.jacket.configure(player, RIGHT, true) && !first.jacket.available(level)
                    && first.jacket.inspect(level, LEFT, null) == Check.TURN, "reorientation paid both reactors");
            for (var pos : new BlockPos[] { at, shared, shared.above(), rival.getBlockPos() })
                level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void fitRequiresACompleteBankAndLiveDisabledMenu(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(CENTER);
        var core = place(level, at, SOUTH);
        var player = actor(h, at);
        var other = actor(h, at);
        var menu = new CompactReactorMenu(1, player.getInventory(), core);
        player.containerMenu = menu;
        int fit = menu.action(LEFT);
        h.assertTrue(!menu.clickMenuButton(player, fit) && menu.clickMenuButton(player, CompactReactorMenu.OPEN_JACKET)
                && menu.preview(LEFT) == Check.HEADER && menu.target(LEFT).equals(at.west()), "missing header guide");
        bank(level, at.west(), EAST);
        level.setBlockAndUpdate(at.west().above(), Blocks.AIR.defaultBlockState());
        h.assertTrue(!menu.clickMenuButton(player, fit) && menu.preview(LEFT) == Check.FIN
                && menu.target(LEFT).equals(at.west().above()), "fin guide or partial admission");
        bank(level, at.west(), EAST);
        menu.setCarried(new ItemStack(CompactReactorContent.FIN.get()));
        h.assertTrue(!menu.clickMenuButton(player, fit), "cursor-held action");
        menu.setCarried(ItemStack.EMPTY);
        h.assertTrue(!menu.clickMenuButton(other, fit) && menu.clickMenuButton(player, fit)
                && !menu.clickMenuButton(player, fit) && menu.fitted(LEFT), "foreign or duplicated packet");
        int release = menu.action(LEFT);
        h.assertTrue(menu.clickMenuButton(player, 1) && !menu.clickMenuButton(player, release), "live release");
        level.setBlockAndUpdate(at.west(), Blocks.AIR.defaultBlockState());
        h.assertTrue(menu.clickMenuButton(player, 0) && menu.clickMenuButton(player, release)
                && !menu.fitted(LEFT) && menu.capacityKw() == 48, "could not release broken bank");
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        h.assertTrue(!menu.clickMenuButton(player, fit), "stale menu");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void twoBranchesShareOneCartridgeThroughFailureAndRepair(GameTestHelper h) {
        var level = h.getLevel();
        var core = built(h, true);
        var at = core.getBlockPos();
        var fin = at.east().above();
        for (var trunk : new BlockPos[] { at.north(), at.south() }) {
            level.setBlockAndUpdate(trunk, SolarThermalContent.CONDUIT.get().defaultBlockState());
            for (var receiver : new BlockPos[] { trunk.west(), trunk.east() })
                level.setBlockAndUpdate(receiver, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        }
        int step = SolarThermalNetwork.STEP_TICKS;
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(level.getGameTime() % step == 1, "align to a paid interval"))
                .thenExecute(() -> core.setEnabled(true))
                .thenIdle(step).thenExecute(() -> {
                    var heat = SolarThermalNetwork.inspect(level, at.south());
                    h.assertTrue(heat.totalReceivers() == 4 && heat.lowestDeliveredLevel() == HeatLevel.SEETHING
                            && core.lastWatts() == 96_000 && core.remaining() == 11_952_000
                            && core.port.getStackInSlot(1).getCount() == 1 && core.signal() == 15, "double or missing payment " + heat);
                    level.setBlockAndUpdate(fin, Blocks.AIR.defaultBlockState());
                })
                .thenIdle(step).thenExecute(() -> {
                    h.assertTrue(core.status() == CompactReactorEntity.Status.JACKET && core.signal() == 0
                            && core.lastWatts() == 0 && core.remaining() == 11_952_000 && core.xp() == 0
                            && SolarThermalNetwork.inspect(level, at).deliveredLevel() == HeatLevel.NONE, "broken bank spent credit");
                    level.setBlockAndUpdate(at.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
                    level.setBlockAndUpdate(fin, CompactReactorContent.FIN.get().defaultBlockState());
                })
                .thenIdle(step).thenExecute(() -> {
                    h.assertTrue(core.status() == CompactReactorEntity.Status.PAUSED && core.remaining() == 11_952_000,
                            "repair bypassed redstone");
                    level.setBlockAndUpdate(at.above(), Blocks.AIR.defaultBlockState());
                })
                .thenIdle(step).thenExecute(() -> h.assertTrue(core.remaining() == 11_904_000 && core.lastWatts() == 96_000
                        && core.port.getStackInSlot(1).getCount() == 1 && core.port.getStackInSlot(0).getCount() == 1,
                        "repair lost paid credit or opened a second cartridge"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 80)
    public static void threeReceiversSeetheButFourShareTheLowerTier(GameTestHelper h) {
        var core = built(h, false);
        var level = h.getLevel();
        var at = core.getBlockPos();
        for (var pos : new BlockPos[] { at.east(), at.north(), at.south() })
            level.setBlockAndUpdate(pos, SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
        int step = SolarThermalNetwork.STEP_TICKS;
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(level.getGameTime() % step == 1, "align to a paid interval"))
                .thenExecute(() -> core.setEnabled(true))
                .thenIdle(step).thenExecute(() -> {
                    h.assertTrue(core.remaining() == 11_964_000 && core.lastWatts() == 72_000
                            && SolarThermalNetwork.inspect(level, at).lowestDeliveredLevel() == HeatLevel.SEETHING, "third load");
                    level.setBlockAndUpdate(at.north(2), SolarThermalContent.SOLAR_RECEIVER.get().defaultBlockState());
                })
                .thenIdle(step).thenExecute(() -> h.assertTrue(core.remaining() == 11_946_000 && core.lastWatts() == 36_000
                        && SolarThermalNetwork.inspect(level, at).lowestDeliveredLevel() == HeatLevel.KINDLED,
                        "four receivers exceeded a single bank"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void reloadInterlocksButPackingReleasesThePhysicalJacket(GameTestHelper h) {
        var core = built(h, true);
        var level = h.getLevel();
        var at = core.getBlockPos();
        var regs = level.registryAccess();
        core.rack.setStackInSlot(CompactReactorEntity.CORE, new ItemStack(AdvancedWorksContent.COG_CORES.get(3).get()));
        core.setEnabled(true);
        var saved = core.saveWithoutMetadata(regs);
        saved.putInt("Completed", 16);
        saved.putInt("Credit", 12_345_678);
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        var loaded = place(level, at, SOUTH);
        loaded.loadWithComponents(saved, regs);
        level.setBlockAndUpdate(at.west().above(), Blocks.AIR.defaultBlockState());
        h.assertTrue(loaded.enabled() && loaded.offerWatts() == 0 && loaded.remaining() == 12_345_678,
                "unverified first quote");
        bank(level, at.west(), EAST);
        int stop = StationChannels.index(MachineItemSides.Face.LEFT, 0);
        loaded.signals().bind(stop, StationSignals.Role.PAUSE);
        h.assertTrue(loaded.offerWatts() == 0 && loaded.status() == CompactReactorEntity.Status.UNLINKED,
                "a bank bypassed its missing Pause link");
        loaded.signals().unbindAt(stop);
        h.assertTrue(loaded.offerWatts() == 152_000 && loaded.fuelJoules() == 14_400_000, "rating or credit changed on reload");
        var packed = new ItemStack(CompactReactorContent.ITEM.get());
        packed.applyComponents(loaded.collectComponents());
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        var moved = place(level, at, WEST);
        moved.applyComponentsFromItemStack(packed);
        h.assertTrue(!moved.enabled() && moved.jacket.mask() == 0 && moved.ratedWatts() == 104_000
                && moved.remaining() == 12_345_678 && moved.port.getStackInSlot(0).getCount() == 2 && moved.xp() == 16,
                "portable copy kept site rights or lost paid contents");
        saved.putString("JacketLeft", "invalid");
        moved.loadWithComponents(saved, regs);
        h.assertTrue(moved.offerWatts() == 0 && moved.jacket.inspect(level, LEFT, null) == Check.OWNER,
                "bad binding fell back to compact");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 70)
    public static void largerJacketCannotOverchargeAPartialCell(GameTestHelper h) {
        var core = built(h, true);
        h.setBlock(CENTER.north(), SolarThermalContent.CONDUIT.get());
        h.setBlock(CENTER.north(2), SolarThermalContent.THERMAL_CELL.get());
        var cell = (InsulatedThermalCellEntity) h.getBlockEntity(CENTER.north(2));
        cell.setStoredJoules(cell.capacity());
        core.setEnabled(true);
        h.startSequence().thenIdle(13).thenExecute(() -> {
            h.assertTrue(core.remaining() == 0 && core.port.getStackInSlot(1).isEmpty(), "full storage opened a cartridge");
            cell.extractJoules(777);
            SolarThermalNetwork.inspect(h.getLevel(), core.getBlockPos());
            h.assertTrue(core.remaining() == 0, "inspection charged storage");
        }).thenIdle(23).thenExecute(() -> h.assertTrue(cell.storedJoules() == cell.capacity()
                && core.remaining() == 12_000_000 - 777 && core.lastWatts() == 0, "overcharged last 777 joules"))
                .thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 160)
    public static void jacketInspectionDoesNotLoadAColdSection(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(CENTER);
        var start = new ChunkPos(at);
        var chunks = level.getChunkSource();
        h.succeedWhen(() -> {
            for (int x = start.x - 12; x <= start.x + 12; x++) for (int z = start.z - 12; z <= start.z + 12; z++) {
                if (chunks.getChunkNow(x, z) == null || chunks.getChunkNow(x - 1, z) != null) continue;
                var edge = new BlockPos(x * 16, at.getY(), z * 16 + 8);
                var probe = new CompactReactorEntity(edge, CompactReactorContent.BLOCK.get().defaultBlockState()
                        .setValue(HORIZONTAL_FACING, SOUTH));
                var data = new net.minecraft.nbt.CompoundTag();
                data.putUUID("JacketLeft", UUID.randomUUID());
                probe.jacket.load(data);
                h.assertTrue(probe.jacket.inspect(level, LEFT, null) == Check.UNLOADED && !probe.jacket.available(level)
                        && probe.jacket.fitted(LEFT) && chunks.getChunkNow(x - 1, z) == null, "cold side loaded or forgotten");
                return;
            }
            h.fail("waiting for a loaded chunk edge");
        });
    }

    @GameTest(template = "test_room", batch = BATCH)
    public static void jacketChecksClaimsWhereTheWorkRunsEvenWhenTheBuilderLeaves(GameTestHelper h) {
        var level = h.getLevel();
        var at = h.absolutePos(CENTER);
        var core = place(level, at, SOUTH);
        bank(level, at.west(), EAST);
        var player = actor(h, at);
        var neighbor = actor(h, at);
        CommissionRewardGameTests.login(player);
        CommissionRewardGameTests.login(neighbor);
        var manager = FTBChunksAPI.api().getManager();
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        var chunk = new ChunkDimPos(level, at.west());
        h.assertTrue(manager.getChunk(chunk) == null, "fixture already claimed");
        try {
            level.addNewPlayer(player);
            h.assertTrue(manager.getOrCreateData(player).claim(source, chunk, false).isSuccess(), "builder claim");
            h.assertTrue(core.jacket.configure(player, LEFT, true), "could not fit owned header");
            core.port.insertItem(0, new ItemStack(CompactReactorContent.FUEL.get()), false);
            core.setEnabled(true);
            h.assertTrue(core.offerWatts() == 72_000 && !IndustrialAccess.work(level, UUID.randomUUID()).test(at.west()),
                    "online builder blocked or offline owner received claim rights");
            player.setServerLevel(level.getServer().getLevel(Level.NETHER));
            h.assertTrue(core.offerWatts() == 72_000, "authorized builder changed dimension");
            manager.getChunk(chunk).unclaim(source, true);
            h.assertTrue(manager.getOrCreateData(neighbor).claim(source, chunk, false).isSuccess(), "neighbor claim");
            h.assertTrue(core.offerWatts() == 0 && core.port.getStackInSlot(0).getCount() == 1,
                    "off-site installer bypassed a revoked claim");
            player.setServerLevel(level);
            h.assertTrue(core.offerWatts() == 0, "local installer bypassed a revoked claim");
            // Preview the next chunk's side without changing blocks outside the fixture. The actual
            // claimed column must be denied before the viewer learns whether a header is present.
            var edge = new ChunkPos(at.west());
            var outside = new BlockPos(edge.getMaxBlockX() + 1, at.getY(), at.getZ());
            var probe = new CompactReactorEntity(outside, CompactReactorContent.BLOCK.get().defaultBlockState()
                    .setValue(HORIZONTAL_FACING, SOUTH));
            h.assertTrue(manager.getChunk(new ChunkDimPos(level, outside)) == null
                    && probe.jacket.preview(player, LEFT) == Check.DENIED,
                    "unfitted side advertised a neighbor's protected column");
            h.assertTrue(core.jacket.preview(neighbor, LEFT) != Check.READY,
                    "a visitor's access hid the actual installer's lockout");
            manager.getChunk(chunk).unclaim(source, true);
            h.assertTrue(core.offerWatts() == 72_000 && IndustrialAccess.work(level, UUID.randomUUID()).test(at.west()),
                    "open wilderness stayed blocked");
        } finally {
            player.setServerLevel(level);
            var claim = manager.getChunk(chunk);
            if (claim != null) claim.unclaim(source, true);
            teams.playerLoggedOut(player);
            teams.playerLoggedOut(neighbor);
            level.removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        }
        h.succeed();
    }
}
