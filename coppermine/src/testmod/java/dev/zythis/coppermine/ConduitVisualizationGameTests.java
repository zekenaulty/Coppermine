package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTestInfo;
import net.minecraft.gametest.framework.GameTestListener;
import net.minecraft.gametest.framework.GameTestRunner;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.level.ChunkTrackingView;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.network.connection.ConnectionType;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

/** Real conduit blocks, inventory capabilities, wrench interactions, packet recipients and saved preferences. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitVisualizationGameTests {
    private static CopperlineConduitEntity conduit(GameTestHelper h, BlockPos local) {
        var at = h.absolutePos(local);
        h.getLevel().setBlock(at, SolarThermalContent.CONDUIT.get().defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        return (CopperlineConduitEntity) h.getLevel().getBlockEntity(at);
    }

    private static ChestBlockEntity chest(GameTestHelper h, BlockPos local) {
        h.setBlock(local, Blocks.CHEST);
        return (ChestBlockEntity) h.getBlockEntity(local);
    }

    private static void settle(GameTestHelper h) {
        for (int i = 0; i < 32 && !ConduitVisualization.settled(h.getLevel()); i++) ConduitVisualization.process(h.getLevel());
        h.assertTrue(ConduitVisualization.settled(h.getLevel()), "display work did not settle after bounded batches");
    }

    private static int count(ChestBlockEntity chest, Item item) {
        int count = 0;
        for (int i = 0; i < chest.getContainerSize(); i++) if (chest.getItem(i).is(item)) count += chest.getItem(i).getCount();
        return count;
    }

    private record Circuit(ChestBlockEntity source, ChestBlockEntity target, CopperlineConduitEntity first,
                           CopperlineConduitEntity last, List<BlockPos> path) {
        void move(GameTestHelper h) { ConduitTransfer.items(h.getLevel(), first, Direction.WEST, first.port(ConduitDomain.ITEM, Direction.WEST)); }
    }

    private static Circuit circuit(GameTestHelper h) {
        var source = chest(h, new BlockPos(1, 2, 2));
        var first = conduit(h, new BlockPos(2, 2, 2));
        var bend = conduit(h, new BlockPos(3, 2, 2));
        var turn = conduit(h, new BlockPos(3, 2, 3));
        var last = conduit(h, new BlockPos(4, 2, 3));
        var target = chest(h, new BlockPos(5, 2, 3));
        first.setItemMode(Direction.WEST, CopperlineConduitEntity.ItemMode.EXTRACT);
        last.setItemMode(Direction.EAST, CopperlineConduitEntity.ItemMode.INSERT);
        settle(h);
        return new Circuit(source, target, first, last,
                List.of(first.getBlockPos(), bend.getBlockPos(), turn.getBlockPos(), last.getBlockPos()));
    }

    private static final class Observer implements AutoCloseable {
        final ServerPlayer player;
        final List<ConduitTransitPayload> packets = new ArrayList<>();
        final EmbeddedChannel channel;
        boolean closed;

        Observer(GameTestHelper h, BlockPos at) {
            player = IntegratedKilnGameTests.actor(h, at);
            var wire = player.connection.getConnection();
            channel = new EmbeddedChannel(wire);
            NetworkRegistry.configureMockConnection(wire);
            player.connection = new ServerGamePacketListenerImpl(player.server, wire, player,
                    new CommonListenerCookie(player.getGameProfile(), 0, ClientInformation.createDefault(), false, ConnectionType.NEOFORGE)) {
                @Override public void send(Packet<?> packet) {
                    if (packet instanceof ClientboundCustomPayloadPacket custom && custom.payload() instanceof ConduitTransitPayload transit)
                        packets.add(transit);
                }
            };
            player.setNoGravity(true);
            h.getLevel().addNewPlayer(player);
            player.setChunkTrackingView(ChunkTrackingView.of(new ChunkPos(at), 4));
            h.testInfo.addListener(new GameTestListener() {
                @Override public void testStructureLoaded(GameTestInfo info) { }
                @Override public void testPassed(GameTestInfo info, GameTestRunner runner) { close(); }
                @Override public void testFailed(GameTestInfo info, GameTestRunner runner) { close(); }
                @Override public void testAddedForRerun(GameTestInfo previous, GameTestInfo next, GameTestRunner runner) { close(); }
            });
        }

        @Override public void close() {
            if (closed) return;
            closed = true;
            player.serverLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
            channel.finishAndReleaseAll();
        }
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void hubGestureSwitchesNetworkAndArmsKeepTheirFaceControl(GameTestHelper h) {
        var first = conduit(h, new BlockPos(3, 2, 3));
        var second = conduit(h, new BlockPos(4, 2, 3));
        first.port(ConduitDomain.ITEM, Direction.NORTH).priority = 9;
        first.portsChanged();
        var ports = first.saveWithoutMetadata(h.getLevel().registryAccess()).getCompound("Ports").copy();
        settle(h);
        var at = first.getBlockPos();
        var player = IntegratedKilnGameTests.actor(h, at);
        ConduitItemGameTests.localConnection(player);
        var omni = OmniToolGameTests.fresh();
        player.setItemInHand(InteractionHand.MAIN_HAND, omni);
        player.setShiftKeyDown(true);
        var hub = new BlockHitResult(Vec3.atCenterOf(at).add(0, 0, 3.0 / 16), Direction.SOUTH, at, false);
        player.gameMode.useItemOn(player, h.getLevel(), omni, InteractionHand.MAIN_HAND, hub);
        settle(h);
        h.assertTrue(first.transparent() && second.transparent(), "shift-using the hub did not switch the connected network");
        h.assertTrue(ports.equals(first.saveWithoutMetadata(h.getLevel().registryAccess()).getCompound("Ports")), "casing changed a transfer setting");
        // Hit the raised pipe on the upper near corner. Its transverse offset must
        // not steal the click from the east arm, even though it extends past the item tube.
        // The fixture installs known shapes without neighbor updates. Resolve the arms as the next block tick would.
        var connected = SolarThermalContent.CONDUIT.get().computeArms(h.getLevel(), at, first.getBlockState());
        var arm = connected.getShape(h.getLevel(), at).clip(
                Vec3.atCenterOf(at).add(.4, .6, -.22), Vec3.atCenterOf(at).add(.4, 0, -.22), at);
        h.assertTrue(arm != null && arm.getDirection() == Direction.UP
                && arm.getLocation().y - at.getY() > .75, "raised corner pipe was outside the hit shape");
        player.gameMode.useItemOn(player, h.getLevel(), omni, InteractionHand.MAIN_HAND, arm);
        settle(h);
        h.assertTrue(first.isSideClosed(Direction.EAST) && second.isSideClosed(Direction.WEST)
                && first.transparent() && second.transparent(), "shift-using an arm changed the wrong control");
        var wrench = AllItems.WRENCH.asStack();
        player.setItemInHand(InteractionHand.MAIN_HAND, wrench);
        player.gameMode.useItemOn(player, h.getLevel(), wrench, InteractionHand.MAIN_HAND, hub);
        settle(h);
        h.assertTrue(!first.transparent() && second.transparent() && h.getLevel().getBlockEntity(at) == first,
                "Create's shifted wrench removed the hub or crossed a closed link");
        // The arm has disappeared. Reopen via the east face of the core with a normal wrench click.
        player.setShiftKeyDown(false);
        var east = new BlockHitResult(Vec3.atCenterOf(at).add(3.0 / 16, 0, 0), Direction.EAST, at, false);
        player.gameMode.useItemOn(player, h.getLevel(), wrench, InteractionHand.MAIN_HAND, east);
        settle(h);
        h.assertTrue(!first.isSideClosed(Direction.EAST) && !second.isSideClosed(Direction.WEST)
                && !first.transparent() && second.transparent(), "opening the face changed a casing");
        // The seam belongs to the two halves that were rejoined, never to a conduit placed there later.
        h.getLevel().removeBlock(at, false);
        first = conduit(h, new BlockPos(3, 2, 3));
        settle(h);
        h.assertTrue(first.transparent() && second.transparent(), "a replacement kept the old half's seam");
        player.setItemInHand(InteractionHand.MAIN_HAND, omni);
        player.setShiftKeyDown(false);
        player.gameMode.useItemOn(player, h.getLevel(), omni, InteractionHand.MAIN_HAND, hub);
        h.assertTrue(player.containerMenu instanceof ConduitMenu, "normal Omni use no longer opens the controls");
        player.closeContainer();
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void newerPreferencesSurviveReloadAndWinJoinedNetworks(GameTestHelper h) {
        var first = conduit(h, new BlockPos(2, 2, 3));
        var second = conduit(h, new BlockPos(3, 2, 3));
        first.setSideClosed(Direction.EAST, true);
        second.setSideClosed(Direction.WEST, true);
        ConduitVisualization.set(h.getLevel(), first.getBlockPos(), true);
        ConduitVisualization.set(h.getLevel(), second.getBlockPos(), false);
        settle(h);
        h.assertTrue(first.transparent() && !second.transparent(), "split networks did not retain separate modes");
        first.setSideClosed(Direction.EAST, false);
        second.setSideClosed(Direction.WEST, false);
        settle(h);
        h.assertTrue(!first.transparent() && !second.transparent(), "a join ignored the newer opaque preference");
        ConduitVisualization.set(h.getLevel(), first.getBlockPos(), true);
        settle(h);
        var saved = second.saveWithoutMetadata(h.getLevel().registryAccess());
        long savedRevision = second.displayRevision();
        var pos = second.getBlockPos();
        h.getLevel().removeBlock(pos, false);
        second = conduit(h, new BlockPos(3, 2, 3));
        second.loadWithComponents(saved, h.getLevel().registryAccess());
        settle(h);
        h.assertTrue(second.transparent() && second.displayRevision() == savedRevision
                && second.getBlockState().getValue(CopperlineConduitBlock.TRANSPARENT), "saved mode did not rebuild after reloading the segment");
        // Imported world data can be ahead of this world's counter; the next explicit change must still win.
        var imported = saved.copy();
        imported.putBoolean("Transparent", false);
        imported.putLong("DisplayRevision", savedRevision + 10_000);
        second.loadWithComponents(imported, h.getLevel().registryAccess());
        settle(h);
        h.assertTrue(!first.transparent(), "an imported newer preference was ignored");
        ConduitVisualization.set(h.getLevel(), first.getBlockPos(), true);
        settle(h);
        h.assertTrue(first.displayRevision() > savedRevision + 10_000 && second.transparent(), "the saved counter failed to observe imported revisions");
        var legacy = conduit(h, new BlockPos(6, 2, 6));
        legacy.loadWithComponents(new CompoundTag(), h.getLevel().registryAccess());
        settle(h);
        h.assertTrue(!legacy.transparent() && !legacy.getBlockState().getValue(CopperlineConduitBlock.TRANSPARENT), "a legacy segment unexpectedly became clear");
        h.setBlock(new BlockPos(6, 2, 5), Blocks.REDSTONE_BLOCK);
        h.setBlock(new BlockPos(6, 2, 5), Blocks.AIR);
        h.assertTrue(ConduitVisualization.settled(h.getLevel()), "an unrelated clock/neighbor shape queued display propagation");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void displayQueueIsBoundedAndNeverLoadsMissingChunks(GameTestHelper h) {
        var segments = new ArrayList<CopperlineConduitEntity>();
        for (int x = 1; x <= 7; x++) for (int y = 1; y <= 6; y++) for (int z = 1; z <= 7; z++)
            segments.add(conduit(h, new BlockPos(x, y, z)));
        settle(h);
        ConduitVisualization.set(h.getLevel(), segments.getFirst().getBlockPos(), true);
        int work = ConduitVisualization.process(h.getLevel());
        h.assertTrue(work <= ConduitVisualization.WORK_PER_TICK && ConduitVisualization.pending(h.getLevel()) > 0,
                "a large network was processed without its per-tick bound or truncated silently");
        h.assertTrue(segments.stream().anyMatch(segment -> !segment.transparent()), "all 294 nodes changed in one 256-node batch");
        settle(h);
        h.assertTrue(segments.stream().allMatch(CopperlineConduitEntity::transparent), "bounded work did not finish the whole network");
        var missing = h.absolutePos(new BlockPos(1_000_000, 2, 1_000_000));
        h.assertTrue(!h.getLevel().hasChunkAt(missing), "fixture's distant chunk was already loaded");
        ConduitVisualization.changed(h.getLevel(), missing);
        h.assertTrue(!ConduitVisualization.set(h.getLevel(), missing, false), "a missing segment accepted a toggle");
        settle(h);
        h.assertTrue(!h.getLevel().hasChunkAt(missing), "display reconciliation loaded a missing chunk");
        h.succeed();
    }

    // The packet observer is a level player without an FTB login. FTB Chunks synchronizes
    // visibility to every player when a quest fixture logs in, including across delayed ticks.
    @GameTest(template = "test_room", timeoutTicks = 40, batch = "conduit_traffic_bent")
    public static void successfulMovesTraceTheirActualBentRouteInEitherCasing(GameTestHelper h) {
        // Both casings turn their miniature gears from the same bounded samples (#160). Clear casing also shows the items.
        var circuit = circuit(h);
        var observer = new Observer(h, circuit.first().getBlockPos());
        ConduitTraffic.clear(h.getLevel());
        circuit.source().setItem(0, new ItemStack(Items.COBBLESTONE, 4));
        var targets = ConduitItemRouting.targets(h.getLevel(), circuit.first().getBlockPos(), 0, circuit.source().getBlockPos());
        h.assertTrue(!targets.isEmpty() && targets.stream().allMatch(target -> target.route() != null), "copper casing allocated no gear sample paths");
        circuit.move(h);
        h.assertTrue(count(circuit.target(), Items.COBBLESTONE) == 4 && observer.packets.size() == 1
                && observer.packets.getFirst().route().equals(circuit.path()), "copper casing changed transport or skipped its gear sample");
        // One route start samples at most once per SOURCE_INTERVAL ticks.
        h.runAfterDelay(ConduitTraffic.SOURCE_INTERVAL + 1, () -> {
            observer.packets.clear();
            ConduitVisualization.set(h.getLevel(), circuit.first().getBlockPos(), true);
            settle(h);
            var cargo = new ItemStack(Items.DIAMOND, 17);
            cargo.set(DataComponents.CUSTOM_NAME, Component.literal("Named cargo"));
            circuit.source().setItem(0, cargo.copy());
            int drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(circuit.first().getBlockPos()).inflate(7)).size();
            circuit.move(h);
            h.assertTrue(observer.packets.size() == 1, "one committed batch did not yield one bounded sample");
            var packet = observer.packets.getFirst();
            h.assertTrue(packet.route().equals(circuit.path()) && packet.entry() == Direction.WEST && packet.exit() == Direction.EAST
                    && packet.item() == Items.DIAMOND && packet.dimension().equals(h.getLevel().dimension().location()), "the sample did not follow the actual bent route");
            h.assertTrue(count(circuit.source(), Items.DIAMOND) == 0 && count(circuit.target(), Items.DIAMOND) == 17
                    && ItemStack.isSameItemSameComponents(circuit.target().getItem(1), cargo), "the cosmetic sample changed actual item components or counts");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(circuit.first().getBlockPos()).inflate(7)).size() == drops,
                    "animation created a gameplay item entity");
            ConduitVisualization.set(h.getLevel(), circuit.first().getBlockPos(), false);
            circuit.source().setItem(0, new ItemStack(Items.STICK, 3));
            circuit.move(h); // The rest of the network has not finished applying the copper preference yet.
            h.assertTrue(count(circuit.target(), Items.STICK) == 3, "switching casing paused the real transport");
            settle(h);
            observer.close();
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40, batch = "conduit_traffic_partial")
    public static void blockedAndPartialMovesKeepTheirItemsAndOnlyCommittedMovesAnimate(GameTestHelper h) {
        var circuit = circuit(h);
        ConduitVisualization.set(h.getLevel(), circuit.first().getBlockPos(), true);
        settle(h);
        try (var observer = new Observer(h, circuit.first().getBlockPos())) {
            for (int i = 0; i < circuit.target().getContainerSize(); i++) circuit.target().setItem(i, new ItemStack(Items.COBBLESTONE, 64));
            circuit.source().setItem(0, new ItemStack(Items.DIAMOND, 13));
            ConduitTraffic.clear(h.getLevel());
            circuit.move(h);
            h.assertTrue(observer.packets.isEmpty() && count(circuit.source(), Items.DIAMOND) == 13,
                    "a full receiver removed items or pretended a delivery occurred");
            circuit.target().setItem(0, new ItemStack(Items.COBBLESTONE, 62));
            circuit.source().setItem(0, new ItemStack(Items.COBBLESTONE, 13));
            // Same tick, same conduit. The blocked attempt must leave the sample available for this delivery.
            circuit.move(h);
            h.assertTrue(observer.packets.size() == 1 && count(circuit.source(), Items.COBBLESTONE) == 11
                    && count(circuit.target(), Items.COBBLESTONE) == 27 * 64, "a partial move failed conservation or emitted more than one sample");
            circuit.target().clearContent();
            circuit.source().setItem(0, new ItemStack(Items.DIAMOND, 7));
            circuit.last().port(ConduitDomain.ITEM, Direction.EAST).insertFilter.items[0] = new ItemStack(Items.IRON_INGOT);
            ConduitTraffic.clear(h.getLevel());
            circuit.move(h);
            h.assertTrue(observer.packets.size() == 1 && count(circuit.source(), Items.DIAMOND) == 7
                    && count(circuit.target(), Items.DIAMOND) == 0, "a filter rejection animated or consumed an item");
        }
        h.succeed();
    }

    // The packet budget is shared by the entire level. Other active plots can spend it between waves.
    @GameTest(template = "test_room", batch = "conduit_traffic_budget", timeoutTicks = 100)
    public static void samplesRespectRecipientRangeTrackingAndBurstLimits(GameTestHelper h) {
        var sources = new ArrayList<ChestBlockEntity>();
        var nodes = new ArrayList<CopperlineConduitEntity>();
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) {
            sources.add(chest(h, new BlockPos(x, 1, z)));
            var node = conduit(h, new BlockPos(x, 2, z));
            node.setItemMode(Direction.DOWN, CopperlineConduitEntity.ItemMode.EXTRACT);
            nodes.add(node);
        }
        var target = chest(h, new BlockPos(5, 2, 4));
        nodes.getLast().setItemMode(Direction.EAST, CopperlineConduitEntity.ItemMode.INSERT);
        var start = nodes.getFirst().getBlockPos();
        ConduitVisualization.set(h.getLevel(), start, true);
        settle(h);
        var observer = new Observer(h, start);
        observer.player.setChunkTrackingView(ChunkTrackingView.EMPTY);
        ConduitTraffic.clear(h.getLevel());
        sources.getFirst().setItem(0, new ItemStack(Items.FLINT));
        ConduitTransfer.items(h.getLevel(), nodes.getFirst(), Direction.DOWN, nodes.getFirst().port(ConduitDomain.ITEM, Direction.DOWN));
        h.assertTrue(observer.packets.isEmpty() && count(target, Items.FLINT) == 1, "an untracked recipient received a sample or blocked transport");
        observer.player.setChunkTrackingView(ChunkTrackingView.of(new ChunkPos(start), 4));
        observer.player.setPos(start.getX() + 100.5, start.getY(), start.getZ());
        ConduitTraffic.clear(h.getLevel());
        sources.getFirst().setItem(0, new ItemStack(Items.FLINT));
        ConduitTransfer.items(h.getLevel(), nodes.getFirst(), Direction.DOWN, nodes.getFirst().port(ConduitDomain.ITEM, Direction.DOWN));
        h.assertTrue(observer.packets.isEmpty() && count(target, Items.FLINT) == 2, "a distant recipient received a sample");
        observer.player.setPos(start.getX() + .5, start.getY(), start.getZ() + 1.5);
        // The wire format contains a registry item and a bounded adjacent path, not copied stack components.
        var path = new ArrayList<BlockPos>();
        for (int i = 0; i < ConduitTransitPayload.MAX_ROUTE; i++) path.add(start.east(i));
        var packet = new ConduitTransitPayload(h.getLevel().dimension().location(), Items.FLINT, path, Direction.WEST, Direction.EAST);
        var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            ConduitTransitPayload.CODEC.encode(buffer, packet);
            h.assertTrue(buffer.readableBytes() < ConduitTransitPayload.MAX_ROUTE + 100, "a long trace was not direction-compressed");
            h.assertTrue(ConduitTransitPayload.CODEC.decode(buffer).equals(packet), "the bounded path did not round-trip");
        } finally { buffer.release(); }
        boolean refused = false;
        try { new ConduitTransitPayload(h.getLevel().dimension().location(), Items.FLINT, List.of(start, start.east(2)), Direction.WEST, Direction.EAST); }
        catch (IllegalArgumentException expected) { refused = true; }
        h.assertTrue(refused, "a disconnected visual path was accepted");
        // Keep all four waves inside one 20-tick budget window, away from its reset boundary.
        int align = 22 - Math.floorMod(h.getLevel().getGameTime(), 20);
        Runnable wave = () -> {
            for (int i = 0; i < nodes.size(); i++) {
                sources.get(i).setItem(0, new ItemStack(Items.FLINT));
                var node = nodes.get(i);
                ConduitTransfer.items(h.getLevel(), node, Direction.DOWN, node.port(ConduitDomain.ITEM, Direction.DOWN));
            }
        };
        h.runAfterDelay(align, () -> {
            // The observer also tracks nearby test plots while waiting for the budget window.
            // Retain any unexpected local samples so the first wave still catches duplicates.
            observer.packets.removeIf(sample -> nodes.stream().noneMatch(node ->
                    node.getBlockPos().equals(sample.route().getFirst())));
            ConduitTraffic.clear(h.getLevel());
            wave.run();
            h.assertTrue(observer.packets.size() == ConduitTraffic.EVENTS_PER_TICK && count(target, Items.FLINT) == 11,
                    "expected 8 samples and 11 items, got " + observer.packets.size()
                            + " samples and " + count(target, Items.FLINT) + " items");
        });
        // GameTestInfo keys its schedule by Runnable. Reusing wave would replace the first deadline.
        h.runAfterDelay(align + 4, () -> {
            wave.run();
            h.assertTrue(count(target, Items.FLINT) == 20 && observer.packets.size() == 16,
                    "second wave did not deliver nine items and eight samples");
        });
        h.runAfterDelay(align + 8, () -> {
            wave.run();
            h.assertTrue(count(target, Items.FLINT) == 29 && observer.packets.size() == 24,
                    "third wave did not fill the viewer budget");
        });
        h.runAfterDelay(align + 12, () -> {
            wave.run();
            h.assertTrue(observer.packets.size() == ConduitTraffic.PLAYER_PER_SECOND && count(target, Items.FLINT) == 38,
                    "expected 24 samples and 38 total items, got " + observer.packets.size()
                            + " samples and " + count(target, Items.FLINT) + " items");
            observer.close();
            h.succeed();
        });
    }
}
