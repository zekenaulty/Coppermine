package dev.zythis.coppermine;

import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.crusher.CrushingWheelControllerBlock;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import dev.ftb.mods.ftbteams.api.FTBTeamsAPI;
import dev.ftb.mods.ftbteams.data.TeamManagerImpl;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import static dev.zythis.coppermine.ProjectTableGameTests.marked;
import static dev.zythis.coppermine.RollCrusherGameTests.motor;

/** Real level players, barrels and item entities. Isolate FTB login and claims from other test batches. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitWorldGameTests {
    private static ItemStack cargo(int n) { return marked(Items.COPPER_INGOT, "Morning freight", n); }

    private static ServerPlayer actor(GameTestHelper h, BlockPos at) {
        var id = UUID.randomUUID();
        var player = CopperlineGameTests.actor(h.getLevel(), new GameProfile(id, "Fitter" + id.toString().substring(0, 8)));
        var wire = player.connection.getConnection();
        var channel = new EmbeddedChannel(wire);
        NetworkRegistry.configureMockConnection(wire);
        player.connection = new ServerGamePacketListenerImpl(player.server, wire, player,
                new CommonListenerCookie(player.getGameProfile(), 0, ClientInformation.createDefault(), false, ConnectionType.NEOFORGE)) {
            @Override public void send(Packet<?> packet) { }
        };
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false);
        player.setNoGravity(true);
        player.setPos(Vec3.atBottomCenterOf(at));
        var teams = (TeamManagerImpl) FTBTeamsAPI.api().getManager();
        teams.playerLoggedIn(player, id, player.getGameProfile().getName());
        h.getLevel().addNewPlayer(player);
        h.testInfo.addListener(new GameTestListener() {
            private boolean closed;
            private void close() {
                if (closed) return;
                closed = true;
                teams.playerLoggedOut(player);
                if (!player.isRemoved()) h.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
                channel.finishAndReleaseAll();
            }
            @Override public void testStructureLoaded(GameTestInfo info) { }
            @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { close(); }
            @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { close(); }
            @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { close(); }
        });
        return player;
    }

    private record Line(ServerLevel level, BlockPos mouth, Direction face, CopperlineConduitEntity node, Container barrel) {
        ConduitPort front() { return node.port(ConduitDomain.ITEM, face); }
        ConduitPort back() { return node.port(ConduitDomain.ITEM, face.getOpposite()); }
        void pulse() { ConduitWorld.pulse(level, node, face); }
        List<ItemEntity> loose() { return level.getEntitiesOfClass(ItemEntity.class, new AABB(mouth)); }
    }

    private static Line line(GameTestHelper h, ServerPlayer owner, BlockPos mouth, Direction face, boolean eject, ItemStack sample) {
        var level = h.getLevel();
        var at = mouth.relative(face.getOpposite());
        var stock = at.relative(face.getOpposite());
        level.setBlockAndUpdate(stock, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var line = new Line(level, mouth, face, (CopperlineConduitEntity) level.getBlockEntity(at), (Container) level.getBlockEntity(stock));
        h.assertTrue(ConduitWorld.install(owner, line.node, face, eject), "could not fit " + face + " at " + at);
        var front = line.front();
        front.control = line.back().control = ConduitPort.Control.ALWAYS;
        front.insert = eject;
        front.extract = !eject;
        line.back().insert = true;
        front.insertChannel = front.extractChannel = line.back().insertChannel = eject ? 7 : 3;
        var filter = eject ? front.insertFilter : front.extractFilter;
        filter.items[0] = sample.copyWithCount(1);
        filter.matchComponents = true;
        line.node.portsChanged();
        return line;
    }

    private static ItemEntity drop(GameTestHelper h, BlockPos pos, ItemStack stack) {
        var item = new ItemEntity(h.getLevel(), pos.getX() + .5, pos.getY() + .2, pos.getZ() + .5, stack, 0, 0, 0);
        item.setNoPickUpDelay();
        h.assertTrue(h.getLevel().addFreshEntity(item), "fixture drop rejected");
        return item;
    }

    @GameTest(template = "test_room", batch = "conduit_world")
    public static void fullStageNeverSpillsAndTheNozzleRequiresItsOwnFilterSignalAndSpace(GameTestHelper h) {
        var level = h.getLevel();
        var mouth = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(mouth.below(), Blocks.STONE.defaultBlockState());
        var owner = actor(h, mouth.south(2));
        var out = line(h, owner, mouth, Direction.EAST, true, cargo(1));
        var source = out.node.getBlockPos().north();
        level.setBlockAndUpdate(source, Blocks.BARREL.defaultBlockState());
        var feeder = (Container) level.getBlockEntity(source);
        feeder.setItem(0, cargo(7));
        for (int i = 0; i < out.barrel.getContainerSize(); i++) out.barrel.setItem(i, new ItemStack(Items.STONE, 64));
        var supply = out.node.port(ConduitDomain.ITEM, Direction.NORTH);
        supply.extract = true;
        supply.extractChannel = 7;
        out.node.portsChanged();
        ConduitTransfer.items(level, out.node, Direction.NORTH, supply);
        out.pulse();
        h.assertTrue(ItemStack.matches(feeder.getItem(0), cargo(7)) && out.loose().isEmpty(), "full stage caused automatic spill");
        out.barrel.clearContent();
        ConduitTransfer.items(level, out.node, Direction.NORTH, supply);
        h.assertTrue(feeder.isEmpty() && ItemStack.matches(out.barrel.getItem(0), cargo(7)), "normal insertion bypassed the barrel");

        var port = out.front();
        var filter = port.insertFilter;
        filter.clear();
        out.pulse();
        filter.items[0] = new ItemStack(Items.STONE);
        filter.deny = true;
        out.pulse();
        filter.deny = false;
        filter.matchComponents = true;
        filter.items[0] = marked(Items.COPPER_INGOT, "Evening freight", 1);
        out.pulse();
        filter.items[0] = cargo(1);
        out.back().insertChannel = 5;
        out.pulse();
        out.back().insertChannel = 7;
        out.node.setSideClosed(Direction.EAST, true);
        out.pulse();
        out.node.setSideClosed(Direction.EAST, false);
        port.control = ConduitPort.Control.WITH_SIGNAL;
        out.pulse();
        level.setBlockAndUpdate(out.node.getBlockPos().above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(mouth, Blocks.STONE.defaultBlockState());
        out.pulse();
        level.removeBlock(mouth, false);
        h.assertTrue(ItemStack.matches(out.barrel.getItem(0), cargo(7)) && out.loose().isEmpty(), "an interlock allowed ejection");
        var debris = List.of(Items.STICK, Items.CLAY_BALL, Items.BONE, Items.FLINT).stream()
                .map(item -> drop(h, mouth, new ItemStack(item))).toList();
        out.pulse();
        h.assertTrue(out.loose().size() == 4 && ItemStack.matches(out.barrel.getItem(0), cargo(7)), "four stacks did not stop release");
        debris.getFirst().discard();
        out.pulse();
        h.assertTrue(out.loose().size() == 4 && out.loose().stream().anyMatch(i -> ItemStack.matches(i.getItem(), cargo(4)))
                && ItemStack.matches(out.barrel.getItem(0), cargo(3)), "no exact four-item packet after clearing one place");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_world")
    public static void canceledNozzleSpawnLeavesOneCompletePaymentInTheStage(GameTestHelper h) {
        var mouth = h.absolutePos(new BlockPos(3, 2, 3));
        h.getLevel().setBlockAndUpdate(mouth.below(), Blocks.STONE.defaultBlockState());
        var out = line(h, actor(h, mouth.south(2)), mouth, Direction.EAST, true, cargo(1));
        out.barrel.setItem(0, cargo(7));
        int[] attempts = {0};
        Consumer<EntityJoinLevelEvent> cancel = event -> {
            if (event.getEntity() instanceof ItemEntity item && item.blockPosition().equals(mouth)) {
                // A callback may re-enter the transfer, veto the join, or change the live control.
                if (++attempts[0] == 1) {
                    out.pulse();
                    event.setCanceled(true);
                } else out.front().control = ConduitPort.Control.NEVER;
            }
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, cancel);
        try {
            out.pulse();
            h.assertTrue(attempts[0] == 1 && ItemStack.matches(out.barrel.getItem(0), cargo(7))
                    && out.loose().isEmpty(), "canceled spawn paid stock or re-entered the nozzle");
            out.pulse();
        } finally {
            NeoForge.EVENT_BUS.unregister(cancel);
        }
        h.assertTrue(attempts[0] == 2 && ItemStack.matches(out.barrel.getItem(0), cargo(7))
                && out.barrel.countItem(Items.COPPER_INGOT) == 7 && out.loose().isEmpty(), "interrupted release lost or duplicated stock");
        out.front().control = ConduitPort.Control.ALWAYS;
        out.pulse();
        h.assertTrue(ItemStack.matches(out.barrel.getItem(0), cargo(3)) && out.loose().size() == 1
                && ItemStack.matches(out.loose().getFirst().getItem(), cargo(4)), "retry did not settle exactly once");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_world", timeoutTicks = 40)
    public static void reloadDoesNotResetTheTenTickBudgetOrEnableImmediateRecapture(GameTestHelper h) {
        var level = h.getLevel();
        var mouth = h.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(mouth.below(), Blocks.STONE.defaultBlockState());
        var owner = actor(h, mouth.south(2));
        var out = line(h, owner, mouth, Direction.EAST, true, cargo(1));
        var in = line(h, owner, mouth, Direction.WEST, false, cargo(1));
        out.barrel.setItem(0, cargo(9));
        var start = level.getGameTime();
        out.pulse();
        h.assertTrue(out.loose().size() == 1 && ItemStack.matches(out.loose().getFirst().getItem(), cargo(4)), "first packet missing");
        var at = out.node.getBlockPos();
        var saved = out.node.saveWithFullMetadata(level.registryAccess());
        var fresh = (CopperlineConduitEntity) BlockEntity.loadStatic(at, out.node.getBlockState(), saved, level.registryAccess());
        level.removeBlockEntity(at);
        level.setBlockEntity(fresh);
        h.onEachTick(() -> {
            long elapsed = level.getGameTime() - start;
            ConduitWorld.pulse(level, fresh, Direction.EAST);
            in.pulse();
            int paid = elapsed < 10 ? 4 : 8;
            int loose = out.loose().stream().mapToInt(i -> ItemStack.isSameItemSameComponents(i.getItem(), cargo(1))
                    ? i.getItem().getCount() : 0).sum();
            h.assertTrue(ItemStack.matches(out.barrel.getItem(0), cargo(9 - paid)) && loose == paid && in.barrel.isEmpty(),
                    "reload changed the rate or recaptured a stationary packet at tick " + elapsed);
            if (elapsed >= 15) h.succeed();
        });
    }

    @GameTest(template = "test_room", batch = "conduit_world")
    public static void twoCollectorsAndAPlayerShareOnlyEligibleNamedUnits(GameTestHelper h) {
        var mouth = h.absolutePos(new BlockPos(3, 2, 3));
        var first = actor(h, mouth.north(2));
        var second = actor(h, mouth.south(2));
        var west = line(h, first, mouth, Direction.EAST, false, cargo(1));
        var east = line(h, second, mouth, Direction.WEST, false, cargo(1));
        var delayed = drop(h, mouth, cargo(1));
        delayed.setPickUpDelay(40);
        var privateDrop = drop(h, mouth, cargo(1));
        privateDrop.setTarget(second.getUUID());
        var thrown = drop(h, mouth, cargo(1));
        thrown.setThrower(first);
        var outside = drop(h, mouth.south(), cargo(1));
        // The item's box clips the mouth but its centre belongs to the next cell.
        outside.setPos(mouth.getX() + .5, mouth.getY() + .2, mouth.getZ() + 1.01);
        var other = marked(Items.COPPER_INGOT, "Evening freight", 2);
        var control = drop(h, mouth, other.copy());
        var packet = drop(h, mouth, cargo(7));
        for (int i = 0; i < west.barrel.getContainerSize(); i++) west.barrel.setItem(i, new ItemStack(Items.STONE, 64));
        west.pulse();
        h.assertTrue(ItemStack.matches(packet.getItem(), cargo(7)), "full receiver consumed stock");
        west.barrel.setItem(0, cargo(62));
        var limit = west.back().insertFilter;
        limit.items[0] = cargo(63);
        limit.limit = true;
        west.pulse();
        h.assertTrue(ItemStack.matches(west.barrel.getItem(0), cargo(63)) && ItemStack.matches(packet.getItem(), cargo(6)),
                "stock limit charged more than the single accepted unit");
        east.pulse();
        h.assertTrue(ItemStack.matches(east.barrel.getItem(0), cargo(4)) && ItemStack.matches(packet.getItem(), cargo(2)),
                "second intake failed to reread the remaining packet");
        second.setPos(packet.position());
        packet.playerTouch(second);
        west.pulse();
        east.pulse();
        h.assertTrue(!packet.isAlive() && first.getInventory().countItem(Items.COPPER_INGOT) == 0
                && second.getInventory().countItem(Items.COPPER_INGOT) == 2
                && second.getInventory().items.stream().anyMatch(stack -> ItemStack.matches(stack, cargo(2)))
                && first.containerMenu.getCarried().isEmpty() && second.containerMenu.getCarried().isEmpty()
                && west.barrel.countItem(Items.COPPER_INGOT) == 63 && east.barrel.countItem(Items.COPPER_INGOT) == 4,
                "collector and player payments failed to balance");
        h.assertTrue(List.of(delayed, privateDrop, thrown, outside).stream().allMatch(item ->
                item.isAlive() && ItemStack.matches(item.getItem(), cargo(1))) && control.isAlive()
                && ItemStack.matches(control.getItem(), other), "collector ignored pickup rights, range or exact components");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_world")
    public static void fittingBudgetRotatesAndIntakeAdvancesPastRejectedStacks(GameTestHelper h) {
        var budget = new ConduitWorld.Budget();
        var seen = new boolean[145];
        for (int t = 0; t <= 20; t += 10) {
            int queried = 0;
            for (int i = 0; i < seen.length; i++) if (budget.take(t)) {
                seen[i] = true;
                queried++;
            }
            h.assertTrue(queried == 64, "level exceeded or wasted its query budget");
            budget.take(t + 1);
        }
        for (boolean admitted : seen) h.assertTrue(admitted, "a fitting never received a turn");
        var mouth = h.absolutePos(new BlockPos(3, 2, 3));
        var in = line(h, actor(h, mouth.south(2)), mouth, Direction.EAST, false, cargo(1));
        for (int i = 0; i < 8; i++) drop(h, mouth, new ItemStack(Items.STONE));
        drop(h, mouth, cargo(4));
        in.pulse();
        in.pulse();
        h.assertTrue(ItemStack.matches(in.barrel.getItem(0), cargo(4)) && in.loose().size() == 8,
                "a page of rejected items hid eligible freight or was consumed");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_world")
    public static void anIntakeChecksTheFarHalfOfADoubleChestBeforeInsertion(GameTestHelper h) {
        var level = h.getLevel();
        var mouth = h.absolutePos(new BlockPos(4, 2, 3));
        var in = line(h, actor(h, mouth.south(2)), mouth, Direction.EAST, false, cargo(1));
        var near = mouth.west(2);
        var left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.EAST)
                .setValue(ChestBlock.TYPE, ChestType.LEFT);
        var far = near.relative(ChestBlock.getConnectedDirection(left));
        level.setBlock(near, left, 18);
        level.setBlock(far, left.setValue(ChestBlock.TYPE, ChestType.RIGHT), 18);
        var remote = level.getBlockEntity(far);
        var before = remote.saveCustomOnly(level.registryAccess());
        var locked = before.copy();
        new net.minecraft.world.LockCode("Freight key").addToTag(locked);
        remote.loadCustomOnly(locked, level.registryAccess());
        var item = drop(h, mouth, cargo(3));
        in.pulse();
        var front = (Container)level.getBlockEntity(near);
        h.assertTrue(item.isAlive() && front.isEmpty() && ((Container)remote).isEmpty(), "bypassed a locked chest half");
        remote.loadCustomOnly(before, level.registryAccess());
        in.pulse();
        h.assertTrue(!item.isAlive() && front.countItem(Items.COPPER_INGOT)
                + ((Container)remote).countItem(Items.COPPER_INGOT) == 3, "unlocked chest did not receive the packet once");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "conduit_claims")
    public static void aNewClaimOnEitherSideOfTheSeamAndADisconnectedOwnerStopRelease(GameTestHelper h) {
        var level = h.getLevel();
        var seed = h.absolutePos(new BlockPos(3, 2, 4));
        var mouth = seed.east((-seed.getX()) & 15);
        level.setBlockAndUpdate(mouth.below(), Blocks.STONE.defaultBlockState());
        var owner = actor(h, mouth.south(2));
        var stranger = actor(h, mouth.north(2));
        var out = line(h, owner, mouth, Direction.EAST, true, cargo(1));
        out.barrel.setItem(0, cargo(7));
        var manager = FTBChunksAPI.api().getManager();
        var team = manager.getOrCreateData(stranger);
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        for (var at : List.of(mouth, out.node.getBlockPos())) {
            var cell = new ChunkDimPos(level, at);
            h.assertTrue(manager.getChunk(cell) == null && team.claim(source, cell, false).isSuccess(), "claim fixture refused");
            try {
                out.pulse();
                h.assertTrue(ItemStack.matches(out.barrel.getItem(0), cargo(7)) && out.loose().isEmpty(),
                        "a changed claim at " + at + " did not suspend the fitting");
            } finally {
                manager.getChunk(cell).unclaim(source, true);
            }
        }
        out.pulse();
        h.assertTrue(ItemStack.matches(out.barrel.getItem(0), cargo(3)) && out.loose().size() == 1, "unclaimed seam remained blocked");
        var in = line(h, owner, mouth, Direction.WEST, false, cargo(1));
        var fresh = drop(h, mouth, cargo(2));
        level.removePlayerImmediately(owner, Entity.RemovalReason.DISCARDED);
        in.pulse();
        h.assertTrue(fresh.isAlive() && ItemStack.matches(fresh.getItem(), cargo(2)) && in.barrel.isEmpty(),
                "second player kept a missing installer's intake active");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_world")
    public static void fittingGrantCannotBringAnUnloadedMouthIntoMemory(GameTestHelper h) {
        var level = h.getLevel();
        var owner = actor(h, h.absolutePos(new BlockPos(3, 2, 3)));
        // Give only the fixture chunk a brief UNKNOWN ticket, like the paired-depot reload test.
        var chunk = new ChunkPos(845_371, -748_103);
        var hub = chunk.getBlockAt(15, 216, 8);
        var mouth = hub.east();
        level.getChunk(chunk.x, chunk.z);
        h.assertTrue(ConduitWorldAccess.permitted(owner, hub) && !level.hasChunkAt(mouth), "expected a loaded edge and absent mouth");
        h.assertTrue(ConduitWorldAccess.grant(owner, hub, Direction.EAST, true) == null
                && ConduitWorldAccess.grant(owner, hub, Direction.EAST, false) == null
                && !level.hasChunkAt(mouth) && level.getChunkSource().getChunkNow(chunk.x + 1, chunk.z) == null
                && !level.getForcedChunks().contains(ChunkPos.asLong(mouth)), "permission probe loaded the next chunk");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_world", timeoutTicks = 440)
    public static void washingFanMovesFinesToABlockedScreenThenReleasesEveryGrain(GameTestHelper h) {
        var lane = new BulkAssayFanGameTests.Lane(h, 3, false);
        var owner = actor(h, lane.fan.east(4).south(2));
        var fines = BuiltInRegistries.ITEM.get(Copperline.id("iron_fines"));
        var grain = BuiltInRegistries.ITEM.get(Copperline.id("washed_iron_grain"));
        var out = line(h, owner, lane.fan.east(3), Direction.SOUTH, true, new ItemStack(fines));
        var in = line(h, owner, lane.fan.east(5), Direction.NORTH, false, new ItemStack(grain));
        for (int i = 0; i < in.barrel.getContainerSize(); i++) in.barrel.setItem(i, new ItemStack(Items.STONE, 64));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(lane.ready(), "waiting for water fan"))
          .thenExecute(() -> out.barrel.setItem(0, new ItemStack(fines, 4)))
          .thenWaitUntil(() -> h.assertTrue(in.loose().size() == 1 && in.loose().getFirst().getItem().is(fines),
                  "fan did not carry loose fines from the nozzle to the end stop"))
          .thenWaitUntil(() -> h.assertTrue(in.loose().size() == 1 && ItemStack.matches(in.loose().getFirst().getItem(),
                  new ItemStack(grain, 8)), "waiting for four fines to wash into eight grains"))
          .thenIdle(15).thenExecute(() -> {
              h.assertTrue(out.barrel.isEmpty() && in.loose().size() == 1
                      && ItemStack.matches(in.loose().getFirst().getItem(), new ItemStack(grain, 8)),
                      "blocked return consumed washed stock");
              in.barrel.setItem(0, ItemStack.EMPTY);
          })
          .thenWaitUntil(() -> h.assertTrue(ItemStack.matches(in.barrel.getItem(0), new ItemStack(grain, 8))
                  && in.loose().isEmpty() && out.loose().isEmpty(), "screen failed to collect both paid batches"))
          .thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "conduit_world", timeoutTicks = 250)
    public static void waterCarriesTheNamedPacketOutOfItsOriginAndIntoTheNextScreen(GameTestHelper h) {
        var level = h.getLevel();
        var start = h.absolutePos(new BlockPos(5, 3, 5));
        var owner = actor(h, start.south(2));
        for (int x = -1; x <= 5; x++) {
            var at = start.east(x);
            for (var wall : List.of(at.north(), at.south(), at.below()))
                level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        }
        level.setBlockAndUpdate(start.west(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(start.east(5), Blocks.STONE.defaultBlockState());
        var out = line(h, owner, start.east(), Direction.DOWN, true, cargo(1));
        var in = line(h, owner, start.east(4), Direction.DOWN, false, cargo(1));
        level.setBlockAndUpdate(start, Blocks.WATER.defaultBlockState());
        h.startSequence().thenWaitUntil(() -> h.assertTrue(level.isWaterAt(in.mouth), "water has not reached the end stop"))
          .thenExecute(() -> {
              out.barrel.setItem(0, cargo(4));
              out.pulse();
              h.assertTrue(out.loose().size() == 1 && ItemStack.matches(out.loose().getFirst().getItem(), cargo(4)),
                      "named packet failed to enter the stream");
          })
          .thenWaitUntil(() -> h.assertTrue(out.barrel.isEmpty() && ItemStack.matches(in.barrel.getItem(0), cargo(4))
                  && level.getEntitiesOfClass(ItemEntity.class, new AABB(start).expandTowards(5, 1, 0)).isEmpty(),
                  "stream did not deliver one named packet to the downstream screen"))
          .thenSucceed();
    }

    @GameTest(template = "test_room", batch = "conduit_world", timeoutTicks = 120)
    public static void aWheelGapReplacingOpenAirCannotReceiveLooseStock(GameTestHelper h) {
        var level = h.getLevel();
        var gap = h.absolutePos(new BlockPos(3, 3, 3));
        var owner = actor(h, gap.north(3));
        var line = line(h, owner, gap, Direction.DOWN, true, new ItemStack(Items.SAND));
        level.setBlockAndUpdate(gap.below(), Blocks.STONE.defaultBlockState());
        var wheel = AllBlocks.CRUSHING_WHEEL.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        level.setBlockAndUpdate(gap.east(), wheel);
        level.setBlockAndUpdate(gap.west(), wheel);
        motor(level, gap.east().south(), Direction.NORTH, 128);
        motor(level, gap.west().south(), Direction.NORTH, -128);
        h.startSequence().thenWaitUntil(() -> {
            var state = level.getBlockState(gap);
            h.assertTrue(AllBlocks.CRUSHING_WHEEL_CONTROLLER.has(state) && state.getValue(CrushingWheelControllerBlock.VALID)
                    && state.getValue(CrushingWheelControllerBlock.FACING) == Direction.DOWN, "waiting for working inward wheels");
        }).thenExecute(() -> {
            line.barrel.setItem(0, new ItemStack(Items.SAND, 7));
            line.pulse();
            var nativeIn = level.getCapability(Capabilities.ItemHandler.BLOCK, gap, Direction.UP);
            h.assertTrue(line.barrel.countItem(Items.SAND) == 7, "nozzle released into a working wheel gap");
            h.assertTrue(line.loose().stream().noneMatch(i -> i.getItem().is(Items.SAND)), "sand escaped into the gap");
            h.assertTrue(nativeIn != null && nativeIn.getStackInSlot(0).isEmpty(), "expected an empty native gap handler");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "conduit_world")
    public static void physicalMenuRequiresOnePlainPartAndOnlyItsInstallerCanRecoverIt(GameTestHelper h) {
        var at = h.absolutePos(new BlockPos(3, 2, 3));
        h.getLevel().setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var node = (CopperlineConduitEntity) h.getLevel().getBlockEntity(at);
        var owner = actor(h, at.south(2));
        var visitor = actor(h, at.north(2));
        ConduitMenu.open(owner, node, Direction.EAST);
        var menu = (ConduitMenu) owner.containerMenu;
        owner.setItemInHand(InteractionHand.OFF_HAND, marked(Items.DROPPER, "Keepsake", 1));
        h.assertTrue(!menu.clickMenuButton(owner, ConduitMenu.FIT)
                && ItemStack.matches(owner.getOffhandItem(), marked(Items.DROPPER, "Keepsake", 1)), "ate a named part");
        owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.DROPPER));
        h.assertTrue(menu.clickMenuButton(owner, ConduitMenu.FIT) && owner.getOffhandItem().isEmpty()
                && node.nozzle(Direction.EAST) && !node.fitted(Direction.WEST)
                && !menu.port().active() && menu.port().control == ConduitPort.Control.NEVER,
                "installation failed to pay once or started live");
        h.assertTrue(!ConduitWorld.install(visitor, node, Direction.WEST, false)
                && !node.toggleShaft(Direction.WEST, true), "nozzle feed taken by a fitting or shaft");
        ConduitMenu.open(visitor, node, Direction.EAST);
        var competing = (ConduitMenu) visitor.containerMenu;
        h.assertTrue(!competing.clickMenuButton(visitor, ConduitMenu.CONTROL)
                && !competing.clickMenuButton(visitor, ConduitMenu.REMOVE)
                && menu.port().control == ConduitPort.Control.NEVER && visitor.getInventory().countItem(Items.DROPPER) == 0,
                "a second viewer activated or removed another player's nozzle");
        h.assertTrue(menu.clickMenuButton(owner, ConduitMenu.CONTROL) && !menu.port().active()
                && menu.clickMenuButton(owner, ConduitMenu.INSERT) && menu.port().insert,
                "cycling past Always armed the nozzle or explicit Eject failed");
        h.assertTrue(menu.clickMenuButton(owner, ConduitMenu.REMOVE) && !menu.clickMenuButton(owner, ConduitMenu.REMOVE)
                && owner.getInventory().countItem(Items.DROPPER) == 1 && !node.fitted(Direction.EAST) && !menu.port().active(),
                "removal failed to return exactly one part and disable its port");
        owner.closeContainer();
        visitor.closeContainer();
        h.succeed();
    }
}
