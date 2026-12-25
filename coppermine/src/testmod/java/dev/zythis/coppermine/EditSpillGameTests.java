package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.kinetics.belt.transport.TransportedItemStack;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import dev.zythis.coppermine.worldedit.server.undo.EditSession;
import dev.zythis.coppermine.worldedit.server.undo.WorldEditUndoOps;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** #285: replacing a machine must not drop it or its contents; the move, clipboard or undo record already holds them. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class EditSpillGameTests {
    private static final BlockPos ORIGIN = new BlockPos(3, 5, 4);

    private static List<Entity> drops(ServerLevel level, BlockPos min, BlockPos max) {
        return level.getEntities((Entity) null, AABB.encapsulatingFullBlocks(min, max).inflate(3),
            entity -> entity instanceof ItemEntity || entity instanceof ExperienceOrb);
    }

    private static int held(ServerLevel level, BlockPos depot) {
        return level.getBlockEntity(depot) instanceof DepotBlockEntity found && found.getHeldItem().is(Items.DIAMOND)
            ? found.getHeldItem().getCount() : 0;
    }

    private static int riding(ServerLevel level, BlockPos start) {
        return level.getBlockEntity(start) instanceof BeltBlockEntity belt && belt.isController()
            ? belt.getInventory().getTransportedItems().stream().filter(item -> item.stack.is(Items.EMERALD))
                .mapToInt(item -> item.stack.getCount()).sum() : 0;
    }

    private static boolean wheel(ServerLevel level, BlockPos hub) {
        return level.getBlockState(hub).is(AllBlocks.LARGE_WATER_WHEEL.get())
            && level.getBlockState(hub.above()).is(AllBlocks.WATER_WHEEL_STRUCTURAL.get())
            && level.getBlockState(hub.below().north()).is(AllBlocks.WATER_WHEEL_STRUCTURAL.get());
    }

    /** Builds with {@code setup}, moves the base up and back, and expects no loose items or experience at either site. */
    private static void movesWithoutSpilling(GameTestHelper h, Consumer<BlockPos> setup, Predicate<BlockPos> intact) {
        movesWithoutSpilling(h, setup, at -> { }, intact);
    }

    private static void movesWithoutSpilling(GameTestHelper h, Consumer<BlockPos> setup, Consumer<BlockPos> stock,
            Predicate<BlockPos> intact) {
        var level = h.getLevel();
        var origin = h.absolutePos(ORIGIN);
        var min = origin.offset(-2, -2, -2);
        var max = origin.offset(2, 2, 2);
        var shift = new BlockPos(0, 10, 0);
        var owner = UUID.randomUUID();
        HubContent.Registry.of(level.getServer()).register(owner, HubContent.Home.WILDS, origin);
        setup.accept(origin);
        h.startSequence().thenIdle(10).thenExecute(() -> stock.accept(origin)).thenIdle(2).thenExecute(() -> {
            h.assertTrue(intact.test(origin) && drops(level, min, max.offset(shift)).isEmpty(), "the base was not ready");
            var failure = HomeRelocation.move(level, owner, origin, min, max, origin.offset(shift), null);
            h.assertTrue(failure.isEmpty(), "the move was refused: " + failure);
        }).thenIdle(10).thenExecute(() -> {
            h.assertTrue(intact.test(origin.offset(shift)), "the base did not arrive whole");
            var spilled = drops(level, min, max.offset(shift));
            h.assertTrue(spilled.isEmpty(), "the move duplicated " + spilled);
            var failure = HomeRelocation.revert(level, owner);
            h.assertTrue(failure.isEmpty(), "the revert was refused: " + failure);
        }).thenIdle(10).thenExecute(() -> {
            h.assertTrue(intact.test(origin), "the base did not come back whole");
            var spilled = drops(level, min, max.offset(shift));
            h.assertTrue(spilled.isEmpty(), "the revert duplicated " + spilled);
        }).thenSucceed();
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void movingALargeWaterWheelLeavesNoSpareWheelBehind(GameTestHelper h) {
        var level = h.getLevel();
        movesWithoutSpilling(h, at -> HydraulicRigGameTests.putWheel(level, at, true, false), at -> wheel(level, at));
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void movingAStockedDepotLeavesNoItemsBehind(GameTestHelper h) {
        var level = h.getLevel();
        movesWithoutSpilling(h, at -> {
            level.setBlockAndUpdate(at, AllBlocks.DEPOT.getDefaultState());
            ((DepotBlockEntity) level.getBlockEntity(at)).setHeldItem(new ItemStack(Items.DIAMOND, 7));
        }, at -> held(level, at) == 7);
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void movingALoadedBeltLeavesNoItemsBehind(GameTestHelper h) {
        var level = h.getLevel();
        movesWithoutSpilling(h, at -> belt(level, at.west(), at.east()), at -> load(level, at.west()),
            at -> riding(level, at.west()) + riding(level, at.east()) == 5);
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void movingAUsedFurnaceLeavesNoExperienceBehind(GameTestHelper h) {
        var level = h.getLevel();
        movesWithoutSpilling(h, at -> {
            level.setBlockAndUpdate(at, Blocks.FURNACE.defaultBlockState());
            var furnace = level.getBlockEntity(at);
            var data = furnace.saveWithFullMetadata(level.registryAccess());
            var used = new CompoundTag();
            used.putInt("minecraft:gold_ingot_from_smelting_raw_gold", 32);
            data.put("RecipesUsed", used);
            furnace.loadWithComponents(data, level.registryAccess());
        }, at -> level.getBlockEntity(at) != null && level.getBlockEntity(at).saveWithFullMetadata(level.registryAccess())
            .getCompound("RecipesUsed").getInt("minecraft:gold_ingot_from_smelting_raw_gold") == 32);
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void fillingOverALargeWaterWheelSpillsNothingAndUndoRestoresIt(GameTestHelper h) {
        var level = h.getLevel();
        var hub = h.absolutePos(ORIGIN);
        var min = hub.offset(0, -1, -1);
        var max = hub.offset(0, 1, 1);
        HydraulicRigGameTests.putWheel(level, hub, true, false);
        h.startSequence().thenIdle(10).thenExecute(() -> {
            h.assertTrue(wheel(level, hub), "the wheel was not built");
            var session = EditSession.fill(level);
            BlockPos.betweenClosed(min, max).forEach(pos -> session.set(pos, Blocks.STONE.defaultBlockState()));
            var edit = session.commit();
            h.assertTrue(BlockPos.betweenClosedStream(min, max).allMatch(pos -> level.getBlockState(pos).is(Blocks.STONE)),
                "the fill left part of the wheel");
            h.assertTrue(drops(level, min, max).isEmpty(), "the fill dropped " + drops(level, min, max));
            WorldEditUndoOps.applyUndo(level, edit);
        }).thenIdle(10).thenExecute(() -> {
            h.assertTrue(wheel(level, hub), "undo did not restore the wheel: " + level.getBlockState(hub));
            h.assertTrue(drops(level, min, max).isEmpty(), "undo dropped " + drops(level, min, max));
        }).thenSucceed();
    }

    /** A wheel whose hub is outside the edit is not in any record, so breaking it still has to pay it out, once. */
    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void cuttingIntoAWheelWhoseHubIsOutsideStillDropsItOnce(GameTestHelper h) {
        var level = h.getLevel();
        var hub = h.absolutePos(ORIGIN);
        HydraulicRigGameTests.putWheel(level, hub, true, false);
        h.startSequence().thenIdle(10).thenExecute(() -> {
            h.assertTrue(wheel(level, hub), "the wheel was not built");
            var session = EditSession.copy(level);
            BlockPos.betweenClosed(hub.offset(0, -1, 1), hub.offset(0, 1, 1))
                .forEach(pos -> session.set(pos, Blocks.STONE.defaultBlockState()));
            session.commit();
        }).thenIdle(10).thenExecute(() -> {
            var found = drops(level, hub, hub);
            h.assertTrue(!level.getBlockState(hub).is(AllBlocks.LARGE_WATER_WHEEL.get()) && found.size() == 1
                && found.getFirst() instanceof ItemEntity item && item.getItem().is(AllBlocks.LARGE_WATER_WHEEL.asItem())
                && item.getItem().getCount() == 1, "expected the broken wheel once, found " + found);
        }).thenSucceed();
    }

    /** The same wheel, with its hub inside the edit but left as it is: it still breaks, and still pays out once. */
    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void cuttingIntoAWheelWhoseHubTheEditKeepsStillDropsItOnce(GameTestHelper h) {
        var level = h.getLevel();
        var hub = h.absolutePos(ORIGIN);
        HydraulicRigGameTests.putWheel(level, hub, true, false);
        h.startSequence().thenIdle(10).thenExecute(() -> {
            h.assertTrue(wheel(level, hub), "the wheel was not built");
            var session = EditSession.copy(level);
            session.set(hub.offset(0, 1, 1), Blocks.STONE.defaultBlockState());
            session.set(hub, level.getBlockState(hub));
            session.commit();
        }).thenIdle(10).thenExecute(() -> {
            var found = drops(level, hub, hub);
            h.assertTrue(!level.getBlockState(hub).is(AllBlocks.LARGE_WATER_WHEEL.get()) && found.size() == 1,
                "expected the broken wheel once, found " + level.getBlockState(hub) + " and " + found);
        }).thenSucceed();
    }

    /** One end of a belt replaced: its items go to the ground when the recorded blocks do not hold them, and only then. */
    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void cuttingEitherEndOfALoadedBeltAccountsForItsItemsOnce(GameTestHelper h) {
        var level = h.getLevel();
        var start = h.absolutePos(ORIGIN).west();
        var end = start.east(2);
        belt(level, start, end);
        h.startSequence().thenIdle(5).thenExecute(() -> load(level, start)).thenIdle(2).thenExecute(() -> {
            var first = ((BeltBlockEntity) level.getBlockEntity(start)).getControllerBE().getBlockPos();
            var last = first.equals(start) ? end : start;
            var tail = EditSession.copy(level);
            tail.set(last, Blocks.STONE.defaultBlockState());
            tail.commit();
            var found = drops(level, start, end);
            h.assertTrue(found.stream().mapToInt(entity -> ((ItemEntity) entity).getItem().is(Items.EMERALD)
                ? ((ItemEntity) entity).getItem().getCount() : 0).sum() == 5, "cutting the far end left " + found);
            found.forEach(Entity::discard);
            BlockPos.betweenClosed(start, end).forEach(pos -> level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState()));
            drops(level, start, end).forEach(Entity::discard);
            belt(level, start, end);
        }).thenIdle(5).thenExecute(() -> load(level, start)).thenIdle(2).thenExecute(() -> {
            var first = ((BeltBlockEntity) level.getBlockEntity(start)).getControllerBE().getBlockPos();
            var session = EditSession.copy(level);
            session.set(first, Blocks.STONE.defaultBlockState());
            var edit = session.commit();
            h.assertTrue(drops(level, start, end).stream().noneMatch(entity -> ((ItemEntity) entity).getItem().is(Items.EMERALD)),
                "cutting the first segment dropped items that undo also holds");
            h.assertTrue(edit.changes().getFirst().beforeData().getCompound("Inventory").getList("Items", 10).size() == 1,
                "the undo record lost the belt's items: " + edit.changes().getFirst().beforeData());
        }).thenSucceed();
    }

    private static void belt(ServerLevel level, BlockPos start, BlockPos end) {
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        level.setBlockAndUpdate(start, shaft);
        level.setBlockAndUpdate(end, shaft);
        BeltConnectorItem.createBelts(level, start, end);
    }

    /** Create picks a belt's first segment on its first tick, so load it after that. */
    private static void load(ServerLevel level, BlockPos start) {
        var item = new TransportedItemStack(new ItemStack(Items.EMERALD, 5));
        item.beltPosition = item.prevBeltPosition = 2.5f;
        ((BeltBlockEntity) level.getBlockEntity(start)).getControllerBE().getInventory().addItem(item);
    }
}
