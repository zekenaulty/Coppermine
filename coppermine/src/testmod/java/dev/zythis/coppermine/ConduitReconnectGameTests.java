package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftblibrary.math.ChunkDimPos;
import io.netty.buffer.Unpooled;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Shift + right-click undoes its own disconnect (#834). Every click comes from the player's eye ray against the live
 * outline and passes through the packet encoding, so a retracted end is hit exactly where a player would hit it.
 */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class ConduitReconnectGameTests {
    private static final List<Supplier<ItemStack>> TOOLS = List.of(OmniToolGameTests::fresh, () -> AllItems.WRENCH.asStack());
    private static final InteractionHand HAND = InteractionHand.MAIN_HAND;
    private static final BlockPos A = new BlockPos(3, 3, 3), B = A.east();
    // A sideways look into the gap between A and B, and a look at A's connected east arm.
    private static final Vec3 A_CAP = new Vec3(.65, .5, .6), A_CAP_EYE = new Vec3(1.2, .8, 2);
    private static final Vec3 B_CAP = new Vec3(.35, .5, .6), B_CAP_EYE = new Vec3(-.2, .8, 2);
    private static final Vec3 EAST_ARM = new Vec3(.9, .5, .766), SOUTH_EYE = new Vec3(.9, .7, 2.2);
    private static final Vec3 HUB = new Vec3(.45, .5, .766), HUB_EYE = new Vec3(.45, .7, 2.2);

    private static CopperlineConduitEntity place(GameTestHelper h, BlockPos local) {
        h.setBlock(local, SolarThermalContent.CONDUIT.get());
        return at(h, local);
    }

    private static CopperlineConduitEntity at(GameTestHelper h, BlockPos local) {
        return (CopperlineConduitEntity) h.getLevel().getBlockEntity(h.absolutePos(local));
    }

    private static void settle(GameTestHelper h) {
        for (int i = 0; i < 32 && !ConduitVisualization.settled(h.getLevel()); i++) ConduitVisualization.process(h.getLevel());
        h.assertTrue(ConduitVisualization.settled(h.getLevel()), "display work did not settle");
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos at) {
        var player = IntegratedKilnGameTests.actor(h, at);
        ConduitItemGameTests.localConnection(player);
        return player;
    }

    /** Looks from one block-relative point at another. The hit is whatever the ray really meets. */
    private static BlockHitResult aim(GameTestHelper h, ServerPlayer player, BlockPos at, Vec3 eye, Vec3 target, Direction face) {
        var origin = Vec3.atLowerCornerOf(at);
        var from = origin.add(eye);
        player.setPos(from.x, from.y - player.getEyeHeight(), from.z);
        player.setOldPosAndRot();
        player.lookAt(EntityAnchorArgument.Anchor.EYES, origin.add(target));
        player.setOldPosAndRot();
        var hit = (BlockHitResult) player.pick(player.blockInteractionRange(), 1, false);
        h.assertTrue(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(at) && hit.getDirection() == face,
                "ray meant for the " + face + " side of " + at + " met " + hit.getDirection() + " of " + hit.getBlockPos());
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        wire.writeBlockHitResult(hit);
        return wire.readBlockHitResult();
    }

    private static void click(GameTestHelper h, ServerPlayer player, ItemStack tool, boolean shift, BlockHitResult hit) {
        player.setShiftKeyDown(shift);
        player.setItemInHand(HAND, tool);
        player.gameMode.useItemOn(player, h.getLevel(), tool, HAND, hit);
        settle(h);
    }

    private static void shiftClick(GameTestHelper h, ServerPlayer player, ItemStack tool, BlockPos at, Vec3 eye, Vec3 target, Direction face) {
        click(h, player, tool, true, aim(h, player, at, eye, target, face));
    }

    private static void expectLink(GameTestHelper h, BlockPos a, Direction side, boolean open, String when) {
        var level = h.getLevel();
        var b = a.relative(side);
        h.assertTrue(level.getBlockEntity(a) instanceof CopperlineConduitEntity && level.getBlockEntity(b) instanceof CopperlineConduitEntity,
                when + ": a conduit block is gone");
        var one = (CopperlineConduitEntity) level.getBlockEntity(a);
        var two = (CopperlineConduitEntity) level.getBlockEntity(b);
        h.assertTrue(one.isSideClosed(side) != open && two.isSideClosed(side.getOpposite()) != open,
                when + ": saved faces are " + one.isSideClosed(side) + "/" + two.isSideClosed(side.getOpposite()) + ", expected closed=" + !open);
        h.assertTrue(CopperlineConduitBlock.connected(level.getBlockState(a), side) == open
                && CopperlineConduitBlock.connected(level.getBlockState(b), side.getOpposite()) == open, when + ": visible arms disagree");
    }

    /** Swaps in block entities rebuilt from their saved data, as a chunk reload does. */
    private static void reload(GameTestHelper h, BlockPos... all) {
        var level = h.getLevel();
        for (var pos : all) {
            var state = level.getBlockState(pos);
            var saved = level.getBlockEntity(pos).saveWithFullMetadata(level.registryAccess());
            level.removeBlockEntity(pos);
            level.setBlockEntity(BlockEntity.loadStatic(pos, state, saved, level.registryAccess()));
        }
        settle(h);
    }

    @GameTest(template = "test_room", batch = "conduit_reconnect")
    public static void sameGestureReconnectsFromEitherEndAndSurvivesReload(GameTestHelper h) {
        place(h, A.west());
        var a = place(h, A);
        var b = place(h, B);
        place(h, B.east());
        settle(h);
        var player = player(h, a.getBlockPos());
        var left = a.getBlockPos();
        var right = b.getBlockPos();
        for (var kind : TOOLS) for (boolean fromLeft : new boolean[]{true, false}) {
            var tool = kind.get();
            String when = tool.getHoverName().getString() + (fromLeft ? " left" : " right");
            boolean clear = at(h, A).transparent();
            shiftClick(h, player, tool, left, SOUTH_EYE, EAST_ARM, Direction.SOUTH);
            expectLink(h, left, Direction.EAST, false, when + " disconnect");
            reload(h, left, right);
            expectLink(h, left, Direction.EAST, false, when + " disconnect after reload");
            if (fromLeft) shiftClick(h, player, tool, left, A_CAP_EYE, A_CAP, Direction.EAST);
            else shiftClick(h, player, tool, right, B_CAP_EYE, B_CAP, Direction.WEST);
            expectLink(h, left, Direction.EAST, true, when + " reconnect");
            h.assertTrue(at(h, A).transparent() == clear && at(h, B).transparent() == clear, when + " reconnect changed the casing");
            reload(h, left, right);
            expectLink(h, left, Direction.EAST, true, when + " reconnect after reload");
            shiftClick(h, player, tool, left, HUB_EYE, HUB, Direction.SOUTH);
            expectLink(h, left, Direction.EAST, true, when + " hub click");
            h.assertTrue(at(h, A).transparent() != clear && at(h, B.east()).transparent() != clear, when + " hub click left the casing alone");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_reconnect")
    public static void junctionReopensOnlyTheTargetedPair(GameTestHelper h) {
        var hub = place(h, A);
        for (var side : Direction.Plane.HORIZONTAL) place(h, A.relative(side));
        var port = hub.port(ConduitDomain.ITEM, Direction.UP);
        port.priority = 7;
        hub.portsChanged();
        settle(h);
        var pos = hub.getBlockPos();
        var player = player(h, pos);
        var registries = h.getLevel().registryAccess();
        var ports = hub.saveWithoutMetadata(registries).getCompound("Ports").copy();
        for (var kind : TOOLS) {
            var tool = kind.get();
            CopperlineConduitBlock.toggleFace(h.getLevel(), pos, Direction.NORTH);
            settle(h);
            boolean clear = hub.transparent();
            // From above, onto the east arm and then onto the junction's rounded east shoulder.
            shiftClick(h, player, tool, pos, new Vec3(.9, 2.2, .5), new Vec3(.9, .766, .5), Direction.UP);
            expectLink(h, pos, Direction.EAST, false, "arm");
            shiftClick(h, player, tool, pos, new Vec3(1.3, 1.6, .5), new Vec3(.847, .55, .5), Direction.EAST);
            expectLink(h, pos, Direction.EAST, true, "cap");
            expectLink(h, pos, Direction.NORTH, false, "other closed face");
            expectLink(h, pos, Direction.SOUTH, true, "south");
            expectLink(h, pos, Direction.WEST, true, "west");
            h.assertTrue(hub.transparent() == clear && ports.equals(hub.saveWithoutMetadata(registries).getCompound("Ports")),
                    "reconnect changed the casing or a port");
            shiftClick(h, player, tool, pos, new Vec3(.5, 2.2, .5), new Vec3(.5, .8, .5), Direction.UP);
            expectLink(h, pos, Direction.NORTH, false, "closed face after a hub click");
            h.assertTrue(hub.transparent() != clear, "junction hub no longer switches the casing");
            // The closed north face borders the east arm. Clicking that arm's north surface still means the arm.
            shiftClick(h, player, tool, pos, new Vec3(.95, 1.7, -.4), new Vec3(.95, .6, .234), Direction.NORTH);
            expectLink(h, pos, Direction.EAST, false, "arm beside a closed face");
            expectLink(h, pos, Direction.NORTH, false, "closed face beside an arm");
            CopperlineConduitBlock.toggleFace(h.getLevel(), pos, Direction.EAST);
            CopperlineConduitBlock.toggleFace(h.getLevel(), pos, Direction.NORTH);
            settle(h);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_reconnect", timeoutTicks = 200)
    public static void reconnectRestoresItemsAndRotation(GameTestHelper h) {
        var level = h.getLevel();
        var a = place(h, A);
        var b = place(h, B);
        var left = a.getBlockPos();
        h.setBlock(A.above(), Blocks.CHEST);
        h.setBlock(B.above(), Blocks.CHEST);
        var from = (ChestBlockEntity) h.getBlockEntity(A.above());
        var to = (ChestBlockEntity) h.getBlockEntity(B.above());
        level.setBlockAndUpdate(left.east(2), AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        var end = (KineticBlockEntity) level.getBlockEntity(left.east(2));
        RollCrusherGameTests.motor(level, left.west(), Direction.EAST, 32);
        a.toggleShaft(Direction.WEST, true);
        b.toggleShaft(Direction.EAST, true);
        a.port(ConduitDomain.ITEM, Direction.UP).extract = true;
        b.port(ConduitDomain.ITEM, Direction.UP).insert = true;
        a.portsChanged();
        b.portsChanged();
        var player = player(h, left);
        var omni = OmniToolGameTests.fresh();
        from.setItem(0, new ItemStack(Items.APPLE, 4));
        h.startSequence()
            .thenWaitUntil(() -> h.assertTrue(end.getSpeed() == 32 && to.countItem(Items.APPLE) == 4, "run never started"))
            .thenExecute(() -> {
                shiftClick(h, player, omni, left, SOUTH_EYE, EAST_ARM, Direction.SOUTH);
                expectLink(h, left, Direction.EAST, false, "disconnect");
                from.setItem(0, new ItemStack(Items.APPLE, 4));
            }).thenIdle(30).thenExecute(() -> {
                h.assertTrue(end.getSpeed() == 0 && a.getSpeed() == 32, "disconnect left the far shaft turning");
                h.assertTrue(from.countItem(Items.APPLE) == 4 && to.countItem(Items.APPLE) == 4, "items crossed the gap");
                // The chest arm makes this a junction, whose closed end is the rounded shoulder.
                shiftClick(h, player, omni, left, A_CAP_EYE, new Vec3(.847, .5, .6), Direction.EAST);
                expectLink(h, left, Direction.EAST, true, "reconnect");
            }).thenWaitUntil(() -> h.assertTrue(end.getSpeed() == 32 && from.isEmpty() && to.countItem(Items.APPLE) == 8,
                "reconnect restored speed " + end.getSpeed() + " and " + to.countItem(Items.APPLE) + "/8 apples"))
            .thenSucceed();
    }

    @GameTest(template = "test_room", batch = "conduit_reconnect")
    public static void aFaceClosedOnOneSideReopensFromBothEnds(GameTestHelper h) {
        var a = place(h, A);
        var b = place(h, B);
        settle(h);
        var player = player(h, a.getBlockPos());
        for (var kind : TOOLS) for (var closed : List.of(a, b)) for (boolean fromLeft : new boolean[]{true, false}) {
            var side = closed == a ? Direction.EAST : Direction.WEST;
            closed.setSideClosed(side, true);
            for (var end : List.of(a, b)) h.getLevel().setBlockAndUpdate(end.getBlockPos(),
                    SolarThermalContent.CONDUIT.get().computeArms(h.getLevel(), end.getBlockPos(), end.getBlockState()));
            settle(h);
            boolean clear = a.transparent();
            if (fromLeft) shiftClick(h, player, kind.get(), a.getBlockPos(), A_CAP_EYE, A_CAP, Direction.EAST);
            else shiftClick(h, player, kind.get(), b.getBlockPos(), B_CAP_EYE, B_CAP, Direction.WEST);
            expectLink(h, a.getBlockPos(), Direction.EAST, true, "one-sided closure");
            h.assertTrue(a.transparent() == clear && b.transparent() == clear, "one-sided reconnect changed the casing");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_reconnect")
    public static void closedFaceWithoutAConduitKeepsTheCasingGesture(GameTestHelper h) {
        place(h, A.west());
        var a = place(h, A);
        var pos = a.getBlockPos();
        var player = player(h, pos);
        a.setSideClosed(Direction.EAST, true);
        settle(h);
        for (var kind : TOOLS) for (var neighbour : List.of(Blocks.AIR, Blocks.CHEST)) {
            h.setBlock(B, neighbour);
            boolean clear = a.transparent();
            // Chests are inset, so a thin gap still shows the cap.
            shiftClick(h, player, kind.get(), pos, new Vec3(1.02, .85, 1.6), new Vec3(.65, .5, .7), Direction.EAST);
            h.assertTrue(a.isSideClosed(Direction.EAST) && a.transparent() != clear, "closed face beside " + neighbour + " changed behaviour");
        }
        // An absent chunk beyond the seam is neither probed nor loaded.
        var level = h.getLevel();
        var chunk = new ChunkPos(845_834, -748_834);
        level.getChunk(chunk.x, chunk.z);
        var edge = chunk.getBlockAt(15, 216, 8);
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE; // A neighbour update would load the next chunk.
        level.setBlock(edge, SolarThermalContent.CONDUIT.get().defaultBlockState(), quiet);
        var last = (CopperlineConduitEntity) level.getBlockEntity(edge);
        last.setSideClosed(Direction.EAST, true);
        settle(h);
        h.assertTrue(!level.hasChunkAt(edge.east()), "expected an absent neighbour");
        for (var kind : TOOLS) {
            boolean clear = last.transparent();
            shiftClick(h, player, kind.get(), edge, new Vec3(.98, .8, 1.8), new Vec3(.65, .5, .6), Direction.EAST);
            h.assertTrue(last.isSideClosed(Direction.EAST) && last.transparent() != clear && !level.hasChunkAt(edge.east())
                    && level.getChunkSource().getChunkNow(chunk.x + 1, chunk.z) == null, "unloaded boundary was opened or loaded");
        }
        level.setBlock(edge, Blocks.AIR.defaultBlockState(), quiet);
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_reconnect")
    public static void coveredConduitReopensTheFaceUnderTheCrosshair(GameTestHelper h) {
        var a = place(h, A);
        place(h, B);
        a.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
        settle(h);
        var pos = a.getBlockPos();
        var player = player(h, pos);
        for (var kind : TOOLS) {
            CopperlineConduitBlock.toggleFace(h.getLevel(), pos, Direction.EAST);
            settle(h);
            boolean clear = a.transparent();
            // Low on the cover's east face, clear of B's body.
            shiftClick(h, player, kind.get(), pos, new Vec3(1.9, -.4, 1.4), new Vec3(1, .1, .6), Direction.EAST);
            expectLink(h, pos, Direction.EAST, true, "covered end");
            h.assertTrue(a.transparent() == clear && !a.isSideClosed(Direction.DOWN), "covered reconnect touched something else");
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "conduit_reconnect", timeoutTicks = 120)
    public static void reopeningBetweenOpposedDrivesKeepsCreatesBreakageAndItsDrop(GameTestHelper h) {
        var level = h.getLevel();
        var a = place(h, A);
        var b = place(h, B);
        var left = a.getBlockPos();
        a.toggleShaft(Direction.WEST, true);
        b.toggleShaft(Direction.EAST, true);
        CopperlineConduitBlock.toggleFace(level, left, Direction.EAST);
        RollCrusherGameTests.motor(level, left.west(), Direction.EAST, 32);
        RollCrusherGameTests.motor(level, left.east(2), Direction.WEST, -32);
        var player = player(h, left);
        var omni = OmniToolGameTests.fresh();
        var path = List.of(left.west(), left, left.east(), left.east(2));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(a.getSpeed() == 32 && b.getSpeed() == -32, "opposed drives should start apart"))
            .thenExecute(() -> shiftClick(h, player, omni, left, SOUTH_EYE.add(-.45, 0, 0), HUB, Direction.SOUTH))
            .thenIdle(5).thenExecute(() -> {
                h.assertTrue(path.stream().noneMatch(level::isEmptyBlock) && a.isSideClosed(Direction.EAST), "a casing click broke the run");
                shiftClick(h, player, omni, left, A_CAP_EYE, A_CAP, Direction.EAST);
            }).thenWaitUntil(() -> h.assertTrue(path.stream().filter(level::isEmptyBlock).count() == 1, "expected Create to break one block of the conflict"))
            .thenExecute(() -> {
                var broken = path.stream().filter(level::isEmptyBlock).findFirst().orElseThrow();
                var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(broken).inflate(2));
                com.mojang.logging.LogUtils.getLogger().info("#834 live drive conflict broke path index " + path.indexOf(broken) + ", dropped "
                        + drops.stream().map(e -> e.getItem().toString()).toList());
                h.assertTrue(drops.stream().mapToInt(e -> e.getItem().getCount()).sum() == 1, "the broken segment was not recoverable");
                drops.forEach(ItemEntity::discard);
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "conduit_reconnect_claim")
    public static void reconnectNeedsAccessToBothEnds(GameTestHelper h) {
        var level = h.getLevel();
        var seed = h.absolutePos(new BlockPos(3, 3, 6));
        var left = seed.east(15 - (seed.getX() & 15));
        var right = left.east();
        for (var pos : List.of(left, right)) level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        CopperlineConduitBlock.toggleFace(level, left, Direction.EAST);
        settle(h);
        var visitor = ConduitWorldGameTests.actor(h, left);
        var owner = ConduitWorldGameTests.actor(h, right);
        var manager = FTBChunksAPI.api().getManager();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withSuppressedOutput();
        for (var claimed : List.of(left, right)) {
            var cell = new ChunkDimPos(level, claimed);
            h.assertTrue(manager.getChunk(cell) == null
                    && manager.getOrCreateData(owner).claim(source, cell, false).isSuccess(), "claim fixture refused");
            try {
                for (var kind : TOOLS) {
                    var entity = (CopperlineConduitEntity) level.getBlockEntity(left);
                    boolean clear = entity.transparent();
                    shiftClick(h, visitor, kind.get(), left, A_CAP_EYE, A_CAP, Direction.EAST);
                    expectLink(h, left, Direction.EAST, false, "visitor");
                    h.assertTrue(entity.transparent() == clear, "refused reconnect switched the casing");
                    shiftClick(h, owner, kind.get(), left, A_CAP_EYE, A_CAP, Direction.EAST);
                    expectLink(h, left, Direction.EAST, true, "owner");
                    CopperlineConduitBlock.toggleFace(level, left, Direction.EAST);
                    settle(h);
                }
            } finally {
                manager.getChunk(cell).unclaim(source, true);
            }
        }
        h.succeed();
    }
}
