package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #285/#300: a whole base moves to a destination, and a revert puts both sites back from the saved snapshot. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class HomeMoveGameTests {
    private static float shaftSpeed(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof KineticBlockEntity kinetic ? kinetic.getSpeed() : 0;
    }

    private static int diamonds(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof ChestBlockEntity chest ? chest.getItem(0).getCount() : -1;
    }

    @GameTest(template = "test_room", timeoutTicks = 300)
    public static void aMovedBaseTakesItsBlocksStorageMachinesEntitiesAndHomeAndRevertRestoresBothSites(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var min = origin.offset(-2, -1, -2);
        var max = origin.offset(2, 3, 2);
        var shift = new BlockPos(0, 10, 0);
        var target = origin.offset(shift);
        var owner = UUID.randomUUID();

        // The base: a stocked chest, a copper marker, a motor turning a shaft, a sheep and a framed emerald.
        level.setBlockAndUpdate(origin, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(origin)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        level.setBlockAndUpdate(origin.east(), Blocks.COPPER_BLOCK.defaultBlockState());
        var motor = origin.north();
        var shaft = motor.west();
        RollCrusherGameTests.motor(level, motor, Direction.WEST, 16);
        level.setBlockAndUpdate(shaft, AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        var sheep = EntityType.SHEEP.create(level);
        sheep.setNoAi(true);
        sheep.moveTo(Vec3.atBottomCenterOf(origin.south()));
        level.addFreshEntity(sheep);
        var wall = origin.offset(-1, 1, 1);
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        var frame = new ItemFrame(level, wall.east(), Direction.EAST);
        frame.setItem(new ItemStack(Items.EMERALD));
        level.addFreshEntity(frame);
        // The destination's own ground, which should fill the old site.
        var ground = max.offset(shift);
        level.setBlockAndUpdate(ground, Blocks.DIRT.defaultBlockState());
        HubContent.Registry.of(server).register(owner, HubContent.Home.WILDS, origin);
        var sheepId = sheep.getUUID();
        var frameId = frame.getUUID();
        var sheepAt = sheep.position();

        h.startSequence().thenWaitUntil(() -> h.assertTrue(shaftSpeed(level, shaft) == 16, "the base's shaft is not turning"))
        .thenExecute(() -> {
            var failure = HomeRelocation.move(level, owner, origin, min, max, target, null);
            h.assertTrue(failure.isEmpty(), "the move was refused: " + failure);
            h.assertTrue(diamonds(level, target) == 7 && level.getBlockState(target.east()).is(Blocks.COPPER_BLOCK),
                "the chest or marker did not move: " + diamonds(level, target));
            h.assertTrue(level.getBlockState(origin).isAir() && level.getBlockState(max).is(Blocks.DIRT),
                "the destination's ground did not fill the old site: " + level.getBlockState(max));
            var movedSheep = level.getEntity(sheepId);
            h.assertTrue(movedSheep instanceof Sheep && movedSheep.position().distanceTo(sheepAt.add(Vec3.atLowerCornerOf(shift))) < .01,
                "the sheep did not move with the base: " + (movedSheep == null ? "missing" : movedSheep.position()));
            h.assertTrue(level.getEntity(frameId) instanceof ItemFrame moved && moved.getItem().is(Items.EMERALD)
                && moved.getPos().equals(wall.east().offset(shift)), "the framed emerald did not move with its wall");
            h.assertTrue(HubContent.Registry.of(server).get(owner, HubContent.Home.WILDS).pos().equals(target),
                "the home address did not follow the base");
            h.assertTrue(Files.exists(HomeRelocation.file(server, owner)), "no revert snapshot was saved");
            h.assertTrue(HomeRelocation.shifted(new CompoundTag(), shift).isEmpty(), "shifting an empty tag invented data");
        })
        .thenWaitUntil(() -> h.assertTrue(shaftSpeed(level, shaft.offset(shift)) == 16,
            "the moved shaft is not turning: " + shaftSpeed(level, shaft.offset(shift))))
        .thenExecute(() -> {
            var failure = HomeRelocation.revert(level, owner);
            h.assertTrue(failure.isEmpty(), "the revert was refused: " + failure);
            h.assertTrue(diamonds(level, origin) == 7 && level.getBlockState(origin.east()).is(Blocks.COPPER_BLOCK),
                "the chest or marker did not come back");
            h.assertTrue(level.getBlockState(target).isAir() && level.getBlockState(ground).is(Blocks.DIRT)
                && level.getBlockState(max).isAir(), "the destination was not put back as it was");
            var back = level.getEntity(sheepId);
            h.assertTrue(back != null && back.position().distanceTo(sheepAt) < .01, "the sheep did not come back");
            h.assertTrue(level.getEntity(frameId) instanceof ItemFrame returned && returned.getPos().equals(wall.east())
                && returned.getItem().is(Items.EMERALD), "the framed emerald did not come back");
            h.assertTrue(HubContent.Registry.of(server).get(owner, HubContent.Home.WILDS).pos().equals(origin),
                "the home address did not come back");
            h.assertTrue(!Files.exists(HomeRelocation.file(server, owner)), "the used snapshot was kept");
            h.assertTrue(HomeRelocation.revert(level, owner).isPresent(), "a second revert found something to undo");
        })
        .thenWaitUntil(() -> h.assertTrue(shaftSpeed(level, shaft) == 16, "the returned shaft is not turning"))
        .thenSucceed();
    }

    @GameTest(template = "test_room")
    public static void aMoveMustLandOnWholeChunks(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var failure = HomeRelocation.move(level, UUID.randomUUID(), origin, origin, origin, origin.east(3), null);
        h.assertTrue(failure.isPresent() && failure.get().contains("chunk"), "a move off the chunk grid was allowed");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "home_move_requester")
    public static void requesterKeepsOffsetAndAngledRespawnAcrossBothTrips(GameTestHelper h) throws IOException {
        var level = h.getLevel();
        var player = CopperlineGameTests.actor(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "Mover"));
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var min = origin.offset(-2, -1, -2);
        var max = origin.offset(2, 1, 2);
        var site = HomeRelocation.box(min, max);
        var feet = Vec3.atBottomCenterOf(origin.east());
        var spawn = origin.north();
        var shift = new BlockPos(0, 3, 0);
        var target = origin.offset(shift);
        player.setPos(feet);
        player.setYRot(62);
        player.setXRot(13);
        player.setRespawnPosition(level.dimension(), spawn, 37, true, false);
        var visits = new java.util.concurrent.atomic.AtomicInteger();
        for (int direction : new int[]{1, -1}) {
            var from = direction == 1 ? site : site.move(shift);
            var delta = shift.multiply(direction);
            var expected = direction == 1 ? shift : BlockPos.ZERO;
            var arrival = HomeRelocation.arrivalAfterSwap(player, level, from, visits::incrementAndGet);
            HomeRelocation.carryPlayer(player, level, from, delta);
            arrival.run();
            h.assertTrue(visits.get() == 0, "requester took a second home trip");
            h.assertTrue(player.position().equals(feet.add(Vec3.atLowerCornerOf(expected)))
                    && player.getYRot() == 62 && player.getXRot() == 13, "requester lost position or facing");
            h.assertTrue(spawn.offset(expected).equals(player.getRespawnPosition())
                    && player.isRespawnForced() && player.getRespawnAngle() == 37, "forced respawn overwritten");
        }
        // Just outside the exclusive upper bound. Keep the separate home trip available.
        var outside = feet.add(1.5, 0, 0);
        player.setPos(outside);
        var arrival = HomeRelocation.arrivalAfterSwap(player, level, site, visits::incrementAndGet);
        HomeRelocation.carryPlayer(player, level, site, shift);
        arrival.run();
        h.assertTrue(visits.get() == 1, "outside requester lost the home trip");
        h.assertTrue(player.position().equals(outside) && spawn.offset(shift).equals(player.getRespawnPosition()),
            "player and respawn must be checked independently");

        // The feet travel, but the player's side overlaps terrain just beyond the copied edge.
        var edge = outside.add(-0.125, 0, 0);
        var top = max.offset(shift);
        var room = HomeRelocation.Region.capture(level, min, top.east());
        player.setPos(edge);
        var move = HomeRelocation.arrivalAfterSwap(player, level, site, visits::incrementAndGet);
        level.setBlockAndUpdate(target.east(3), Blocks.STONE.defaultBlockState());
        HomeRelocation.carryPlayer(player, level, site, shift);
        move.run();
        h.assertTrue(visits.get() == 2, "move ignored a blocked shoulder at the edge");

        // A hole dug after the move disappears when the original ground is restored.
        player.setPos(feet.add(Vec3.atLowerCornerOf(shift)));
        var undo = HomeRelocation.arrivalAfterSwap(player, level, site.move(shift), visits::incrementAndGet);
        level.setBlockAndUpdate(origin.east().above(), Blocks.STONE.defaultBlockState());
        HomeRelocation.carryPlayer(player, level, site.move(shift), shift.multiply(-1));
        undo.run();
        h.assertTrue(visits.get() == 3, "undo ignored restored stone at head height");

        // Only the copied entrance is blocked. Looking at the untouched destination would allow the move.
        var owner = HubContent.owner(player);
        var registry = HubContent.Registry.of(level.getServer());
        var wilds = HubContent.Home.WILDS;
        var file = HomeRelocation.file(level.getServer(), owner);
        registry.register(owner, wilds, origin);
        registry.setArrival(owner, wilds, origin.west());
        var original = registry.get(owner, wilds);
        for (var floor : BlockPos.betweenClosed(origin.west().below(), origin.east(2).below())) {
            level.setBlockAndUpdate(floor, Blocks.COPPER_BLOCK.defaultBlockState());
            level.setBlockAndUpdate(floor.offset(shift), Blocks.DIRT.defaultBlockState());
        }
        level.setBlockAndUpdate(origin.west().above(), Blocks.STONE.defaultBlockState());
        player.setPos(edge);
        var before = states(level, min, top);
        var failure = HomeRelocation.move(level, owner, origin, min, max, target, null, player);
        h.assertTrue(failure.orElse("").contains("both blocked"), "unsafe move was not refused: " + failure);
        h.assertTrue(original.equals(registry.get(owner, wilds)) && !Files.exists(file)
                && states(level, min, top).equals(before) && player.position().equals(edge)
                && spawn.equals(player.getRespawnPosition()), "refused move changed the sites, player or undo");

        // An exterior shulker's lid reaches into the paste even when the closed cube misses the player.
        var boxPos = target.east(3);
        var boxState = Blocks.SHULKER_BOX.defaultBlockState().setValue(ShulkerBoxBlock.FACING, Direction.WEST);
        level.setBlockAndUpdate(boxPos, boxState);
        var box = (ShulkerBoxBlockEntity) level.getBlockEntity(boxPos);
        var inset = outside.add(-0.4, 0, 0);
        player.setPos(inset);
        var body = player.getBoundingBox().move(shift);
        h.assertTrue(body.maxX < boxPos.getX() && level.noBlockCollision(player, body), "closed box blocked the offset");
        box.triggerEvent(1, 1);
        for (int tick = 0; tick < 10; tick++) ShulkerBoxBlockEntity.tick(level, boxPos, boxState, box);
        h.assertTrue(box.getProgress(1) == 1 && !level.noBlockCollision(player, body), "open lid missed the offset");
        failure = HomeRelocation.move(level, owner, origin, min, max, target, null, player);
        h.assertTrue(failure.orElse("").contains("both blocked") && !Files.exists(file)
                && original.equals(registry.get(owner, wilds)) && states(level, min, top).equals(before)
                && player.position().equals(inset), "move ignored the exterior lid or changed the base: " + failure);

        // Both entrance cells are air, but the open lid also intersects the centered fallback.
        registry.setArrival(owner, wilds, origin.east(2));
        var besideLid = registry.get(owner, wilds);
        var entrance = target.east(2);
        var centered = player.getBoundingBox().move(Vec3.atBottomCenterOf(entrance).subtract(player.position()));
        h.assertTrue(besideLid.pos().equals(origin.east(2)) && HubContent.safeHome(level, entrance)
                && HubContent.safeHome(level, besideLid.pos()) && !level.noBlockCollision(player, centered),
            "open lid should reach the centered body across clear entrance cells");
        failure = HomeRelocation.move(level, owner, origin, min, max, target, null, player);
        h.assertTrue(failure.orElse("").contains("both blocked") && !Files.exists(file)
                && besideLid.equals(registry.get(owner, wilds)) && states(level, min, top).equals(before)
                && player.position().equals(inset) && spawn.equals(player.getRespawnPosition()),
            "move missed the centered obstruction or changed the sites: " + failure + ", undo=" + Files.exists(file));
        box.triggerEvent(1, 0);
        for (int tick = 0; tick < 10; tick++) ShulkerBoxBlockEntity.tick(level, boxPos, boxState, box);
        h.assertTrue(level.noBlockCollision(player, centered) && level.noBlockCollision(player, body),
            "closing only the lid should clear both positions");
        failure = HomeRelocation.move(level, owner, origin, min, max, target, null, player);
        h.assertTrue(failure.isEmpty() && registry.get(owner, wilds).pos().equals(entrance),
            "could not retry after closing only the lid: " + failure);
        failure = HomeRelocation.revert(level, owner, player);
        h.assertTrue(failure.isEmpty() && !Files.exists(file) && states(level, min, top).equals(before),
            "could not restore the closed-lid control: " + failure);
        registry.setArrival(owner, wilds, original.pos());

        // A clear offset still permits a move even though the entrance remains blocked.
        level.removeBlock(boxPos, false);
        failure = HomeRelocation.move(level, owner, origin, min, max, target, null, player);
        h.assertTrue(failure.isEmpty(), "clear offset could not retry the move: " + failure);
        var moved = registry.get(owner, wilds);
        var saved = Files.readAllBytes(file);
        // The actor isn't in the server's player list. Carry it as the server would, then dig out both columns.
        HomeRelocation.carryPlayer(player, level, site, shift);
        level.removeBlock(target.east().above(), false);
        level.removeBlock(target.west().above(), false);
        var hole = Vec3.atBottomCenterOf(target.east());
        player.setPos(hole);
        h.assertTrue(moved.pos().equals(target.west()) && HubContent.safeHome(level, moved.pos())
                && HubContent.safeHome(level, original.pos()), "both live entrances should be clear");
        var edited = states(level, min, top);
        failure = HomeRelocation.revert(level, owner, player);
        h.assertTrue(failure.orElse("").contains("both blocked"), "undo ignored the saved obstruction: " + failure);
        h.assertTrue(moved.equals(registry.get(owner, wilds)) && java.util.Arrays.equals(saved, Files.readAllBytes(file))
                && states(level, min, top).equals(edited) && player.position().equals(hole)
                && spawn.offset(shift).equals(player.getRespawnPosition()), "refused undo changed edits, player or snapshot");

        player.setPos(Vec3.atBottomCenterOf(target));
        failure = HomeRelocation.revert(level, owner, player);
        h.assertTrue(failure.isEmpty() && original.equals(registry.get(owner, wilds)) && !Files.exists(file)
                && states(level, min, top).equals(before), "clear retry did not restore both sites: " + failure);

        // A safe saved entrance still permits both trips with a blocked offset, even after a live edit.
        level.removeBlock(origin.west().above(), false);
        level.setBlockAndUpdate(origin, boxState);
        level.setBlockAndUpdate(target, boxState);
        level.setBlockAndUpdate(target.east(3), Blocks.STONE.defaultBlockState());
        player.setPos(edge);
        failure = HomeRelocation.move(level, owner, origin, min, max, target, null, player);
        h.assertTrue(failure.isEmpty(), "move refused the clear entrance: " + failure);
        level.removeBlock(target.east().above(), false);
        level.setBlockAndUpdate(target.west().above(), Blocks.STONE.defaultBlockState());
        player.setPos(hole);
        // A matching shulker inside the paste keeps its live lid. Its saved data omits animation progress.
        var retained = (ShulkerBoxBlockEntity) level.getBlockEntity(origin);
        retained.triggerEvent(1, 1);
        for (int tick = 0; tick < 10; tick++) ShulkerBoxBlockEntity.tick(level, origin, boxState, retained);
        var fallback = player.getBoundingBox().move(Vec3.atBottomCenterOf(original.pos()).subtract(player.position()));
        h.assertTrue(HubContent.safeHome(level, original.pos()) && !level.noBlockCollision(player, fallback),
            "retained lid should reach the saved entrance");
        var pending = Files.readAllBytes(file);
        var prior = states(level, min, top);
        failure = HomeRelocation.revert(level, owner, player);
        h.assertTrue(failure.orElse("").contains("both blocked") && moved.equals(registry.get(owner, wilds))
                && states(level, min, top).equals(prior) && player.position().equals(hole)
                && java.util.Arrays.equals(pending, Files.readAllBytes(file)),
            "undo missed the retained lid: " + failure + ", undo=" + Files.exists(file)
                + ", live entrance obstructed=" + !level.noBlockCollision(player, fallback));
        retained.triggerEvent(1, 0);
        for (int tick = 0; tick < 10; tick++) ShulkerBoxBlockEntity.tick(level, origin, boxState, retained);
        failure = HomeRelocation.revert(level, owner, player);
        h.assertTrue(failure.isEmpty() && HubContent.safeHome(level, original.pos()) && !Files.exists(file),
            "undo refused the saved clear entrance: " + failure);
        room.place(level, min);
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void changingArrivalKeepsTheBuildCenteredAcrossMoveReloadAndRevert(GameTestHelper h) {
        var level = h.getLevel();
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var min = origin.offset(-2, -1, -2);
        var max = origin.offset(2, 2, 2);
        // The move is vertical. Both sites need the same chunks and their entity data.
        var chunks = HomeRelocation.chunks(min, max);
        h.startSequence().thenWaitUntil(() -> {
            for (var chunk : chunks) {
                h.assertTrue(level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null,
                    "home move waiting for chunk " + chunk);
                h.assertTrue(level.areEntitiesLoaded(chunk.toLong()),
                    "home move waiting for entity data in chunk " + chunk);
            }
        }).thenExecute(() -> checkChangedArrival(h, origin, min, max)).thenSucceed();
    }

    private static void checkChangedArrival(GameTestHelper h, BlockPos origin, BlockPos min, BlockPos max) {
        var level = h.getLevel();
        var owner = UUID.randomUUID();
        var registry = HubContent.Registry.of(level.getServer());
        var wilds = HubContent.Home.WILDS;
        var arrival = origin.east(2);
        var target = origin.above(10);
        registry.register(owner, wilds, origin);
        registry.setArrival(owner, wilds, arrival);
        var address = registry.get(owner, wilds);
        h.assertTrue(address.origin().equals(origin) && address.arrivalInside(min,max)
            && !address.arrivalInside(min,max.west()) && !address.arrivalInside(min.above(),max)
            && !address.arrivalInside(min,max.below(2)), "an unsafe arrival was accepted or the base shifted");
        h.assertTrue(!registry.homeClearance(wilds, origin, 1) && !registry.homeClearance(wilds, arrival, 1),
            "moving the arrival opened the original site to another team");
        level.setBlockAndUpdate(origin.west(2), Blocks.COPPER_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(arrival.below(), Blocks.STONE.defaultBlockState());
        h.assertTrue(HomeRelocation.move(level,owner,arrival,min,max,target,null).isPresent(),
            "the custom arrival became a valid relocation origin");
        var result = HomeRelocation.move(level,owner,origin,min,max,target,null);
        h.assertTrue(result.isEmpty(), "move failed " + result);
        var restored = HubContent.Registry.load(registry.save(new CompoundTag(), level.registryAccess()),level.registryAccess());
        var moved = restored.get(owner, wilds);
        h.assertTrue(moved.origin().equals(target) && moved.pos().equals(target.east(2))
            && HubContent.safeHome(level, moved.pos()) && level.getBlockState(target.west(2)).is(Blocks.COPPER_BLOCK),
            "arrival offset, support or opposite wall lost on move");
        registry.setArrival(owner, wilds, target.north());
        h.assertTrue(HomeRelocation.revert(level,owner).isEmpty() && registry.get(owner,wilds).equals(address)
            && level.getBlockState(origin.west(2)).is(Blocks.COPPER_BLOCK) && HubContent.safeHome(level,arrival),
            "revert lost the original center or arrival");
    }

    @GameTest(template = "test_room")
    public static void legacyMoveCanRevertAfterChangingArrivalWithinItsNewSite(GameTestHelper h) throws IOException {
        var level = h.getLevel();
        var server = level.getServer();
        var owner = UUID.randomUUID();
        var registry = HubContent.Registry.of(server);
        var wilds = HubContent.Home.WILDS;
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var target = origin.above(10);
        var original = registry.register(owner, wilds, origin);
        level.setBlockAndUpdate(origin, Blocks.COPPER_BLOCK.defaultBlockState());
        h.assertTrue(HomeRelocation.move(level,owner,origin,origin.west(),origin.east(),target,null).isEmpty(),
            "could not set up migration");
        var file = HomeRelocation.file(server, owner);
        var saved = NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
        registry.register(owner, wilds, target.east());
        h.assertTrue(HomeRelocation.revert(level,owner).isPresent(), "exact center check ignored on modern record");
        saved.remove("Origin");
        NbtIo.writeCompressed(saved, file);
        registry.register(owner, wilds, target.east(2));
        h.assertTrue(HomeRelocation.revert(level,owner).isPresent() && HomeRelocation.hasRecord(server,owner),
            "legacy snapshot allowed revert from a different site");
        registry.register(owner, wilds, target.east());
        h.assertTrue(HomeRelocation.revert(level,owner).isEmpty() && registry.get(owner,wilds).equals(original)
            && level.getBlockState(origin).is(Blocks.COPPER_BLOCK), "legacy offset made the old move impossible to undo");
        h.succeed();
    }

    /** A move and its undo copy every fence and pane as it stood: joined runs stay joined, and neither end invents a join (#573). */
    @GameTest(template = "test_room")
    public static void fencesAndPanesKeepTheirJoinsThroughAMoveAndItsRevert(GameTestHelper h) {
        var level = h.getLevel();
        var owner = UUID.randomUUID();
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        var min = origin.offset(-2, -1, -2);
        var max = origin.offset(2, 2, 2);
        var target = origin.above(10);
        HubContent.Registry.of(level.getServer()).register(owner, HubContent.Home.WILDS, origin);
        // Built as a player would: a corner of fence, a run of panes against stone, and one of each standing alone.
        for (var at : List.of(new BlockPos(-2, 0, -2), new BlockPos(-1, 0, -2), new BlockPos(0, 0, -2), new BlockPos(-2, 0, -1), new BlockPos(2, 0, -2)))
            level.setBlockAndUpdate(origin.offset(at), joined(level, origin.offset(at), Blocks.OAK_FENCE));
        level.setBlockAndUpdate(origin.offset(-2, 0, 2), Blocks.STONE.defaultBlockState());
        for (var at : List.of(new BlockPos(-1, 0, 2), new BlockPos(0, 0, 2), new BlockPos(2, 0, 0)))
            level.setBlockAndUpdate(origin.offset(at), joined(level, origin.offset(at), Blocks.GLASS_PANE));
        // A pair an older village left unjoined. Moving a base must not repaint it, or an undo could not restore it.
        for (int x = -1; x <= 0; x++) level.setBlock(origin.offset(x, 2, 0), Blocks.GLASS_PANE.defaultBlockState(), 2 | 16);
        var before = states(level, min, max);
        h.assertTrue(level.getBlockState(origin.offset(-1, 0, -2)).getValue(BlockStateProperties.EAST)
            && level.getBlockState(origin.offset(-2, 0, -2)).getValue(BlockStateProperties.SOUTH)
            && level.getBlockState(origin.offset(-1, 0, 2)).getValue(BlockStateProperties.WEST)
            && !level.getBlockState(origin.offset(2, 0, 0)).getValue(BlockStateProperties.NORTH), "the sample was not built joined");
        var box = BoundingBox.fromCorners(min, max);
        h.assertTrue(BlockConnectionGameTests.stale(level, box).size() == 2, "the sample should hold two stale panes");
        var failure = HomeRelocation.move(level, owner, origin, min, max, target, null);
        h.assertTrue(failure.isEmpty(), "move failed " + failure);
        h.assertTrue(states(level, min.above(10), max.above(10)).equals(before), "the move changed a fence or pane");
        h.assertTrue(BlockConnectionGameTests.stale(level, box.moved(0, 10, 0)).size() == 2, "the move left new stale joins");
        failure = HomeRelocation.revert(level, owner);
        h.assertTrue(failure.isEmpty(), "revert failed " + failure);
        h.assertTrue(states(level, min, max).equals(before), "the undo changed a fence or pane");
        h.succeed();
    }

    /** #285: undoing a move only asks. One confirmation starts it, for the move it was asked about. */
    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void undoingAMoveWaitsForAConfirmation(GameTestHelper h) {
        var server = h.getLevel().getServer();
        var wilds = server.getLevel(WildsContent.WILDS);
        var origin = new BlockPos(52_000, 150, 52_000);
        // Block access can succeed before saved falling entities are visible. Wait as the command does.
        var chunks = HomeRelocation.chunks(origin.west(), origin.east());
        for (var c : chunks) TestChunkHolds.hold(wilds, c.x, c.z);
        TestChunkHolds.prepareEntityTerrain(wilds, chunks);
        h.startSequence().thenWaitUntil(() -> {
            for (var c : chunks) TestChunkHolds.assertEntitiesReady(h, wilds, c);
        }).thenExecute(() -> {
            try {
                confirmUndo(h, wilds, origin);
            } catch (IOException | com.mojang.brigadier.exceptions.CommandSyntaxException failure) {
                h.fail("undo confirmation failed: " + failure);
            } finally {
                for (var c : chunks) TestChunkHolds.release(wilds, c.x, c.z);
            }
        }).thenSucceed();
    }

    private static void confirmUndo(GameTestHelper h, ServerLevel wilds, BlockPos origin)
            throws IOException, com.mojang.brigadier.exceptions.CommandSyntaxException {
        var server = wilds.getServer();
        var player = CopperlineGameTests.actor(wilds, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "undoer"));
        player.setPos(origin.getX() + .5, origin.getY(), origin.getZ() + .5);
        var owner = HubContent.owner(player);
        var dispatcher = server.getCommands().getDispatcher();
        var source = player.createCommandSourceStack().withPermission(2);
        String undo = "coppermine rtp home revert", confirm = undo + " confirm";
        h.assertTrue(dispatcher.execute(undo, source) == 0, "there was a move to undo before any move");
        HubContent.Registry.of(server).register(owner, HubContent.Home.WILDS, origin);
        wilds.setBlockAndUpdate(origin, Blocks.COPPER_BLOCK.defaultBlockState());
        var failure = HomeRelocation.move(wilds, owner, origin, origin.west(), origin.east(), origin.above(10), null);
        h.assertTrue(failure.isEmpty(), "could not set up the move " + failure);

        h.assertTrue(dispatcher.execute(confirm, source) == 0, "an undo was confirmed that nobody asked for");
        h.assertTrue(dispatcher.execute(undo, source) == 1 && !HomeRelocation.reverting(server, owner), "asking for an undo started it");
        // Another move is saved between the question and the answer.
        var file = HomeRelocation.file(server, owner);
        Files.setLastModifiedTime(file, java.nio.file.attribute.FileTime.fromMillis(Files.getLastModifiedTime(file).toMillis() + 5000));
        h.assertTrue(dispatcher.execute(confirm, source) == 0 && !HomeRelocation.reverting(server, owner),
            "a confirmation undid a move the player was not asked about");
        h.assertTrue(dispatcher.execute(undo, source) == 1 && dispatcher.execute(confirm, source) == 1
            && HomeRelocation.reverting(server, owner), "a confirmed undo did not start");
        // The undo itself stops here, since this player never joined the server. home_move_confirm.py covers a real one.
        Files.delete(file);
    }

    private static BlockState joined(ServerLevel level, BlockPos pos, Block block) {
        return Block.updateFromNeighbourShapes(block.defaultBlockState(), level, pos);
    }

    private static List<BlockState> states(ServerLevel level, BlockPos min, BlockPos max) {
        var out = new java.util.ArrayList<BlockState>();
        for (var pos : BlockPos.betweenClosed(min, max)) out.add(level.getBlockState(pos));
        return out;
    }
}
