package dev.zythis.coppermine;

import static dev.zythis.coppermine.StorageTier.COPPER;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.belt.BeltBlockEntity;
import com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem;
import com.simibubi.create.content.logistics.chute.ChuteBlockEntity;
import com.simibubi.create.content.logistics.funnel.BeltFunnelBlock;
import com.simibubi.create.content.logistics.funnel.FunnelBlock;
import com.simibubi.create.content.logistics.funnel.FunnelBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.filtering.FilteringBehaviour;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.InvManipulationBehaviour;
import com.simibubi.create.foundation.item.ItemHelper.ExtractionCountMode;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.wrapper.InvWrapper;

/** Exercise the real transfer callers against placed, fitted chests and barrels. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class TieredStorageIOGameTests {
    private static ItemStack copper(int count) { return new ItemStack(Items.COPPER_INGOT, count); }

    private static TieredStorageEntity place(GameTestHelper h, boolean barrel) {
        var pos = h.absolutePos(new BlockPos(2, 3, barrel ? 2 : 4));
        var block = barrel ? TieredStorageContent.barrel(COPPER) : TieredStorageContent.chest(COPPER);
        h.getLevel().setBlockAndUpdate(pos, block.defaultBlockState());
        return (TieredStorageEntity) h.getLevel().getBlockEntity(pos);
    }

    private static void fit(GameTestHelper h, TieredStorageEntity store) {
        var matrix = new ItemStack(ProjectTableContent.MATRICES.get(0).get());
        h.assertTrue(store.fit(matrix) == 1 && store.stock().capacity(copper(1)) == 320, "first socket");
    }

    private static IItemHandler port(GameTestHelper h, TieredStorageEntity store, Direction side) {
        var handler = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, store.getBlockPos(), side);
        h.assertTrue(handler != null && handler.getSlots() == store.slots(), "missing storage face " + side);
        return handler;
    }

    /** Every occupied cell looks full to a scanner that sees only ordinary stacks. */
    private static TieredStorageEntity lastSpace(GameTestHelper h, boolean barrel, int match, int gap) {
        var store = place(h, barrel);
        for (int i = 0; i < store.slots(); i++) {
            if (i != gap) store.setItem(i, i == match ? copper(63) : new ItemStack(Items.STONE, 64));
        }
        fit(h, store);
        for (int i = 0; i < 4; i++) {
            h.assertTrue(store.stock().insertAt(match, copper(64), false).isEmpty(), "fill matching cell");
        }
        store.stockChanged();
        h.assertTrue(store.quantity(match) == 319 && ItemStack.matches(store.display(match), copper(64)),
                "expected one free unit behind a full display stack");
        return store;
    }

    private static HopperBlockEntity hopper(GameTestHelper h, BlockPos pos) {
        h.getLevel().setBlockAndUpdate(pos, Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
        return (HopperBlockEntity) h.getLevel().getBlockEntity(pos);
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_io")
    public static void matrixHopperPushLastUnitAndRefusal(GameTestHelper h) {
        var store = lastSpace(h, true, 44, -1);
        var feed = hopper(h, store.getBlockPos().above());
        feed.setItem(0, copper(2));
        HopperBlockEntity.pushItemsTick(h.getLevel(), feed.getBlockPos(), feed.getBlockState(), feed);
        h.assertTrue(store.quantity(44) == 320 && ItemStack.matches(feed.getItem(0), copper(1)),
                "hopper did not fill exactly the last unit beyond the visible limit");
        feed.setCooldown(0);
        HopperBlockEntity.pushItemsTick(h.getLevel(), feed.getBlockPos(), feed.getBlockState(), feed);
        h.assertTrue(store.getContainerSize() == 0 && store.stock().total(copper(1)) == 320
                && store.stock().total(new ItemStack(Items.STONE)) == 44 * 64 && feed.countItem(Items.COPPER_INGOT) == 1,
                "blocked hopper lost stock or inserted through the vanilla fallback");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_io")
    public static void matrixHopperPullOneThenBlocked(GameTestHelper h) {
        var store = lastSpace(h, false, 0, -1);
        var drain = hopper(h, store.getBlockPos().below());
        drain.setItem(0, copper(63));
        for (int i = 1; i < drain.getContainerSize(); i++) drain.setItem(i, new ItemStack(Items.STONE, 64));
        h.assertTrue(HopperBlockEntity.suckInItems(h.getLevel(), drain) && store.quantity(0) == 318
                && ItemStack.matches(drain.getItem(0), copper(64)), "pull into a partial hopper stack");
        h.assertTrue(!HopperBlockEntity.suckInItems(h.getLevel(), drain) && store.quantity(0) == 318
                && drain.countItem(Items.COPPER_INGOT) == 64 && store.stock().total(new ItemStack(Items.STONE)) == 44 * 64,
                "full hopper consumed an item during a failed pull");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_io")
    public static void matrixOnlyLivePortCanMoveStock(GameTestHelper h) {
        var store = place(h, true);
        ordinaryLifetime(h, store);
        store.setItem(0, copper(3));
        var old = port(h, store, Direction.UP);
        fit(h, store);
        h.assertTrue(old.getSlots() == 0 && old.extractItem(0, 1, false).isEmpty()
                && ItemStack.matches(old.insertItem(1, copper(2), false), copper(2)), "old raw handler survived fitting");
        h.assertTrue(store.getContainerSize() == 0
                && ItemStack.matches(HopperBlockEntity.addItem(null, store, copper(2), Direction.UP), copper(2))
                && store.stock().total(copper(1)) == 3, "raw Container accepted items despite the fitted port");

        var live = port(h, store, Direction.DOWN);
        live.getStackInSlot(0).shrink(1);
        h.assertTrue(ItemStack.matches(live.extractItem(0, 1, true), copper(1)) && store.quantity(0) == 3
                && live.insertItem(0, copper(1), true).isEmpty(), "port leaked a mutable stack or spent a preview");
        h.assertTrue(StorageUpgrade.upgrade(h.getLevel(), store.getBlockPos(), StorageTier.IRON)
                == StorageUpgrade.Result.UPGRADED, "upgrade between preview and commit");
        var next = (TieredStorageEntity) h.getLevel().getBlockEntity(store.getBlockPos());
        h.assertTrue(live.extractItem(0, 1, false).isEmpty()
                && ItemStack.matches(live.insertItem(0, copper(1), false), copper(1))
                && next.stock().total(copper(1)) == 3, "replaced port paid or swallowed an item");
        var fresh = port(h, next, Direction.DOWN);
        h.assertTrue(ItemStack.matches(fresh.extractItem(0, 1, false), copper(1)) && next.quantity(0) == 2,
                "new port could not reach the upgraded stock");
        golemPayout(h);
        h.succeed();
    }

    private static void ordinaryLifetime(GameTestHelper h, TieredStorageEntity store) {
        var level = h.getLevel();
        var pos = store.getBlockPos();
        var ordinary = port(h, store, Direction.WEST);
        var foreign = new InvWrapper(store) {};
        h.assertTrue(ordinary instanceof TieredStoragePort.Ordinary
                && ordinary.getSlotLimit(1) == new InvWrapper(store).getSlotLimit(1)
                && ordinary.isItemValid(1, copper(1)) && ordinary.insertItem(1, copper(63), true).isEmpty()
                && store.isEmpty() && ordinary.insertItem(1, copper(63), false).isEmpty()
                && ItemStack.matches(ordinary.insertItem(1, copper(2), true), copper(1))
                && ItemStack.matches(ordinary.extractItem(1, 64, true), copper(63))
                && ItemStack.matches(store.getItem(1), copper(63))
                && ItemStack.matches(ordinary.extractItem(1, 64, false), copper(63)) && store.isEmpty(),
                "ordinary port changed slot semantics");
        h.assertTrue(ConduitItemRouting.Space.inspect(level, pos, ordinary, List.of()) != null
                && ConduitItemRouting.Space.inspect(level, pos, foreign, List.of()) == null,
                "only known ordinary handlers can use the native shortcut");
        fit(h, store);
        var deep = port(h, store, Direction.UP);
        h.assertTrue(ConduitItemRouting.Space.inspect(level, pos, deep, List.of()) == null
                && ConduitItemRouting.Space.inspect(level, pos, new InvWrapper(store), List.of()) == null,
                "fitted blocks cannot use the ordinary shortcut");
        h.assertTrue(!store.refund().isEmpty(), "empty final refund");
        var next = port(h, store, Direction.UP);
        ((InvWrapper) ordinary).setStackInSlot(0, copper(1));
        h.assertTrue(store.isEmpty() && !ordinary.equals(next) && ordinary.getSlots() == 0 && deep.getSlots() == 0
                && ConduitItemRouting.Space.inspect(level, pos, next, List.of()) != null
                && ConduitItemRouting.Space.inspect(level, pos, ordinary, List.of()) == null
                && ItemStack.matches(ordinary.insertItem(0, copper(1), false), copper(1))
                && ItemStack.matches(deep.insertItem(0, copper(1), false), copper(1))
                && next.insertItem(0, copper(1), false).isEmpty() && ordinary.extractItem(0, 1, false).isEmpty(),
                "a stale handler revived after refund");
        fit(h, store);
        var refitted = port(h, store, Direction.NORTH);
        h.assertTrue(next.getSlots() == 0 && deep.getSlots() == 0 && deep.extractItem(0, 1, false).isEmpty()
                && ItemStack.matches(deep.insertItem(0, copper(1), false), copper(1))
                && ItemStack.matches(refitted.extractItem(0, 1, false), copper(1)) && !store.refund().isEmpty(),
                "refitting revived an old port or lost the payment");
    }

    /** Exercise the tagged-store planner directly. Do not change which blocks a golem can reach. */
    private static void golemPayout(GameTestHelper h) {
        var store = place(h, false);
        fit(h, store);
        var port = port(h, store, Direction.NORTH);
        var pair = List.of(copper(64), copper(64));
        var tool = new ItemStack(Items.IRON_AXE);
        h.assertTrue(GolemReach.putAll(pair, List.of(port)) && store.quantity(0) == 128
                && store.stock().total(copper(1)) == 128 && pair.stream().allMatch(s -> s.getCount() == 64)
                && GolemReach.putAll(List.of(tool, tool.copy()), List.of(port)) && store.stock().total(tool) == 2,
                "later golem outputs lost when a matching slot opened in the same batch");

        var nearlyFull = lastSpace(h, true, 44, -1);
        var top = port(h, nearlyFull, Direction.UP);
        var below = port(h, nearlyFull, Direction.DOWN);
        var two = List.of(copper(1), copper(1));
        h.assertTrue(!GolemReach.putAll(two, List.of(top, below)) && nearlyFull.quantity(44) == 319,
                "two faces sold the same remaining space twice");
        var changed = new ItemStackHandler(1) {
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
                if (simulate) {
                    var registries = h.getLevel().registryAccess();
                    nearlyFull.loadWithComponents(nearlyFull.saveWithoutMetadata(registries), registries);
                }
                return super.insertItem(slot, stack, simulate);
            }
        };
        h.assertTrue(!GolemReach.putAll(two, List.of(top, changed)) && nearlyFull.quantity(44) == 319
                && changed.getStackInSlot(0).isEmpty() && top.getSlots() == 0,
                "stale golem simulation paid another receiver");
        var last = new ItemStackHandler(1);
        last.setStackInSlot(0, copper(63));
        var receivers = List.of(port(h, nearlyFull, Direction.UP), last);
        h.assertTrue(!GolemReach.putAll(List.of(copper(1), copper(2)), receivers)
                && nearlyFull.quantity(44) == 319 && last.getStackInSlot(0).getCount() == 63,
                "refused second placement left a partial payout");
        h.assertTrue(GolemReach.putAll(two, receivers) && nearlyFull.quantity(44) == 320
                && ItemStack.matches(last.getStackInSlot(0), copper(64)), "mixed payout did not fill both stores");
    }

    private static InvManipulationBehaviour funnel(GameTestHelper h, TieredStorageEntity store) {
        var at = store.getBlockPos().east();
        h.getLevel().setBlockAndUpdate(at, AllBlocks.BRASS_FUNNEL.getDefaultState()
                .setValue(FunnelBlock.FACING, Direction.EAST).setValue(FunnelBlock.EXTRACTING, false));
        var funnel = (FunnelBlockEntity) h.getLevel().getBlockEntity(at);
        var input = funnel.getBehaviour(InvManipulationBehaviour.TYPE);
        input.findNewCapability();
        h.assertTrue(input.hasInventory(), "funnel did not bind its adjacent storage");
        return input;
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_io")
    public static void matrixCreateFunnelExactAcrossBothSlotOrders(GameTestHelper h) {
        for (int match : new int[] {0, 44}) {
            int gap = 44 - match;
            var store = lastSpace(h, match == 0, match, gap);
            var input = funnel(h, store);
            var batch = copper(2);
            // This is the whole-offer preflight used by an exact belt funnel.
            h.assertTrue(input.simulate().insert(batch).isEmpty() && ItemStack.matches(batch, copper(2))
                    && store.quantity(match) == 319 && store.quantity(gap) == 0, "exact preview at slot " + match);
            h.assertTrue(input.insert(batch).isEmpty() && ItemStack.matches(batch, copper(2))
                    && store.quantity(match) == 320 && ItemStack.matches(store.display(gap), copper(1))
                    && store.stock().total(copper(1)) == 321 && store.stock().total(new ItemStack(Items.STONE)) == 43 * 64,
                    "Create did not fill the match before the vacancy at slot " + gap);
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_io", timeoutTicks = 180)
    public static void matrixCreateFunnelPartialAndFullRemainders(GameTestHelper h) {
        var store = lastSpace(h, false, 44, -1);
        var input = funnel(h, store);
        var batch = copper(2);
        h.assertTrue(ItemStack.matches(input.simulate().insert(batch), copper(1)) && store.quantity(44) == 319
                && ItemStack.matches(batch, copper(2)), "exact preflight must decline this batch without spending it");
        var rest = input.insert(batch);
        h.assertTrue(ItemStack.matches(rest, copper(1)) && store.quantity(44) == 320,
                "ordinary funnel transfer did not return its unaccepted unit");
        h.assertTrue(ItemStack.matches(input.simulate().insert(rest), copper(1))
                && ItemStack.matches(input.insert(rest), copper(1)) && store.stock().total(copper(1)) == 320,
                "full storage did not return the whole stack");
        // Let the running belt make the exact decision. Start with no vacancy, then open a
        // lower-numbered cell while the two paid items are still waiting at the funnel.
        var target = lastSpace(h, true, 44, -1);
        var level = h.getLevel();
        var end = target.getBlockPos().east().below();
        var start = end.east(2);
        var shaft = AllBlocks.SHAFT.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        level.setBlockAndUpdate(end, shaft);
        level.setBlockAndUpdate(start, shaft);
        BeltConnectorItem.createBelts(level, end, start);
        RollCrusherGameTests.motor(level, start.north(), Direction.SOUTH, 64);
        var belt = (BeltBlockEntity) level.getBlockEntity(end);
        level.setBlockAndUpdate(end.above(), AllBlocks.BRASS_BELT_FUNNEL.getDefaultState()
                .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST)
                .setValue(BeltFunnelBlock.SHAPE, BeltFunnelBlock.Shape.PULLING));
        var funnel = (FunnelBlockEntity) level.getBlockEntity(end.above());
        var filter = funnel.getBehaviour(FilteringBehaviour.TYPE);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(belt.getSpeed() == 64
                && belt.getMovementFacing() == Direction.WEST
                && level.getCapability(Capabilities.ItemHandler.BLOCK, start, Direction.EAST) != null,
                "waiting for a westbound belt"))
            .thenExecute(() -> {
                TableExtractionTransportGameTests.filter(filter, Items.COPPER_INGOT, 2);
                var feed = level.getCapability(Capabilities.ItemHandler.BLOCK, start, Direction.EAST);
                h.assertTrue(funnel.getModeToExtract() == ExtractionCountMode.EXACTLY
                        && funnel.getAmountToExtract() == 2 && feed.insertItem(0, copper(2), false).isEmpty(),
                        "belt did not receive an exact pair");
            }).thenWaitUntil(() -> h.assertTrue(ItemStack.matches(
                    level.getCapability(Capabilities.ItemHandler.BLOCK, end, Direction.UP).getStackInSlot(0), copper(2)),
                    "waiting for the pair to reach the funnel"))
            .thenIdle(12).thenExecute(() -> {
                var held = level.getCapability(Capabilities.ItemHandler.BLOCK, end, Direction.UP);
                h.assertTrue(ItemStack.matches(held.getStackInSlot(0), copper(2)) && target.quantity(44) == 319,
                        "exact funnel paid a partial delivery");
                var removed = port(h, target, Direction.DOWN).extractItem(0, 64, false);
                h.assertTrue(ItemStack.matches(removed, new ItemStack(Items.STONE, 64)), "opening the vacancy");
            }).thenWaitUntil(() -> h.assertTrue(target.quantity(44) == 320
                    && ItemStack.matches(target.display(0), copper(1))
                    && level.getCapability(Capabilities.ItemHandler.BLOCK, end, Direction.UP).getStackInSlot(0).isEmpty(),
                    "exact belt did not deliver 319 + 2 across the boundary"))
            .thenIdle(12).thenExecute(() -> h.assertTrue(target.stock().total(copper(1)) == 321
                    && target.stock().total(new ItemStack(Items.STONE)) == 43 * 64, "replayed delivery"))
            .thenSucceed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_io", timeoutTicks = 80)
    public static void matrixRunningCreateChuteRetainsAndResumes(GameTestHelper h) {
        var store = lastSpace(h, true, 0, -1);
        var at = store.getBlockPos().above();
        h.getLevel().setBlockAndUpdate(at, AllBlocks.CHUTE.getDefaultState());
        var chute = (ChuteBlockEntity) h.getLevel().getBlockEntity(at);
        chute.setItem(copper(2));
        h.startSequence().thenIdle(20).thenExecute(() -> {
            h.assertTrue(store.quantity(0) == 320 && ItemStack.matches(chute.getItem(), copper(1)),
                    "chute lost its blocked remainder or never delivered the first unit");
            var out = port(h, store, Direction.DOWN).extractItem(0, 1, false);
            h.assertTrue(ItemStack.matches(out, copper(1)) && store.quantity(0) == 319, "reopen one space");
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(chute.getItem().isEmpty() && store.stock().total(copper(1)) == 320,
                    "running chute did not deliver the retained item exactly once");
        }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_io")
    public static void matrixConduitReserveCountsHiddenUnitsAndVariants(GameTestHelper h) {
        var store = place(h, false);
        var named = copper(8);
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Foundry"));
        store.setItem(0, copper(64));
        store.setItem(44, named);
        fit(h, store);
        var source = port(h, store, Direction.NORTH);
        h.assertTrue(source.insertItem(0, copper(1), false).isEmpty(), "seed deep reserve");
        var filter = new ConduitFilter();
        filter.limit = true;
        filter.items[0] = copper(64);
        h.assertTrue(filter.held(source, copper(1)) == 73 && filter.spare(source, copper(16)) == 9,
                "item-only reserve missed concealed stock or named variants");
        filter.matchComponents = true;
        int spare = filter.spare(source, copper(16));
        h.assertTrue(spare == 1 && filter.held(source, copper(1)) == 65 && filter.room(source, copper(16)) == 0,
                "exact reserve must leave 64 ordinary ingots");
        h.assertTrue(ItemStack.matches(source.extractItem(0, spare, false), copper(1))
                && filter.spare(source, copper(16)) == 0 && store.quantity(0) == 64
                && ItemStack.matches(store.display(44), named), "reserve spent protected stock");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = "tiered_matrix_io", timeoutTicks = 80)
    public static void matrixPrecisionLimitIncludesHiddenStock(GameTestHelper h) {
        var source = place(h, false);
        source.setItem(0, copper(64));
        source.setItem(44, copper(1));
        fit(h, source);
        source.stock().sort();
        var ratio = new ExtractionPolicy();
        ratio.mode = ExtractionPolicy.Mode.RECIPE_RATIO;
        ratio.ghosts[0] = copper(64);
        ratio.ghosts[1] = copper(1);
        var from = port(h, source, Direction.NORTH);
        h.assertTrue(source.quantity(0) == 65 && source.quantity(44) == 0, "sort must consolidate the two stacks");
        var paid = ratio.reserve(from);
        h.assertTrue(paid.size() == 2 && ItemStack.matches(paid.getFirst(), copper(64))
                && ItemStack.matches(paid.getLast(), copper(1)) && source.stock().total(copper(1)) == 0,
                "ratio did not take 64 + 1 from the same sorted cell");
        h.assertTrue(from.insertItem(0, copper(64), false).isEmpty() && ratio.reserve(from).isEmpty()
                && source.quantity(0) == 64, "under-supplied ratio took a partial payment");
        var tool = new ItemStack(Items.IRON_AXE);
        ratio.ghosts[0] = tool.copyWithCount(2);
        ratio.ghosts[1] = ItemStack.EMPTY;
        h.assertTrue(GolemReach.putAll(List.of(tool, tool), List.of(from)), "seed paired tools");
        var tools = ratio.reserve(from);
        h.assertTrue(tools.size() == 2 && tools.stream().allMatch(s -> ItemStack.matches(s, tool))
                && source.stock().total(tool) == 0, "ratio must pay two ordinary tools");

        var store = place(h, true);
        store.setItem(0, copper(63));
        fit(h, store);
        h.assertTrue(port(h, store, Direction.UP).insertItem(0, copper(64), false).isEmpty()
                && store.quantity(0) == 127, "seed one below the precision limit");
        var at = store.getBlockPos().above();
        h.getLevel().setBlockAndUpdate(at.above(), Blocks.BARREL.defaultBlockState());
        var feed = (Container) h.getLevel().getBlockEntity(at.above());
        feed.setItem(0, copper(4));
        h.getLevel().setBlockAndUpdate(at, PrecisionContent.CHUTE.get().defaultBlockState()
                .setValue(PrecisionExtractorBlock.FACING, Direction.DOWN));
        var extractor = (PrecisionExtractorEntity) h.getLevel().getBlockEntity(at);
        extractor.policy.amount = 4;
        extractor.policy.stockLimit = 128;
        extractor.changed();
        h.startSequence().thenIdle(24).thenExecute(() -> {
            h.assertTrue(feed.isEmpty() && extractor.buffered() == 3 && store.stock().total(copper(1)) == 128,
                    "precision limit counted a single visible stack instead of the entire target");
        }).thenSucceed();
    }
}
