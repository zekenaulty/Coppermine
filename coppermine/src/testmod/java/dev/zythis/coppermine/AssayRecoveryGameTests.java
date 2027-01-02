package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayDeque;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.VillagerTrades;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BucketPickup;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class AssayRecoveryGameTests {
    private static final VillageBlueprint WASH = VillageBlueprint.WASH_HOUSE;

    private static Item stock(String name) {
        return BuiltInRegistries.ITEM.getOptional(Copperline.id(name)).orElseThrow();
    }

    private static BarrelBlockEntity catchBin(GameTestHelper h, BlockPos pos) {
        h.assertTrue(h.getLevel().isEmptyBlock(pos), "catch obstructs the original building at " + pos);
        h.getLevel().setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
        return (BarrelBlockEntity) h.getLevel().getBlockEntity(pos);
    }

    // Deterministic post-roll fixture. The exact same head objects stay in the queue through every retry.
    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 220)
    public static void assayCatchesSplitPartialStockWithoutTouchingGrain(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var washer = shop.washer;
        var lot = shop.lot;
        var clay = new ItemStack(Items.CLAY_BALL, 5);
        var roll = new ArrayDeque<>(List.of(clay, new ItemStack(stock("gold_fines"), 4), new ItemStack(Items.FLINT, 3),
            new ItemStack(Items.IRON_NUGGET, 2), new ItemStack(stock("tin_fines")), new ItemStack(stock("washed_iron_grain"))));
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            h.assertFalse(AssayRecovery.holds(washer, lot, clay), "bare tower reserved ordinary output");
            var tails = catchBin(h, lot.local(1, 5, 7));
            var metal = lot.local(2, 5, 6);
            for (int i = 0; i < tails.getContainerSize(); i++) tails.setItem(i, new ItemStack(Items.STONE, 64));
            tails.setItem(8, new ItemStack(Items.CLAY_BALL, 62));
            var named = clay.copy();
            named.set(DataComponents.CUSTOM_NAME, Component.literal("sample"));
            h.assertFalse(AssayRecovery.holds(washer, lot, named) || AssayRecovery.holds(washer, null, clay),
                "custom stock or an unregistered washer was routed");
            shop.record.putInt("Stage", 4);
            h.assertFalse(AssayRecovery.collect(washer, lot, roll), "inactive building gained a transfer");
            shop.record.putInt("Stage", 5);
            h.assertTrue(AssayRecovery.collect(washer, lot, roll) && roll.getFirst() == clay && clay.getCount() == 3
                && tails.countItem(Items.CLAY_BALL) == 64, "partial acceptance lost the tail");
            h.assertFalse(AssayRecovery.collect(washer, lot, roll), "full barrel took another stack");
            tails.removeItemNoUpdate(0);
            h.assertTrue(AssayRecovery.collect(washer, lot, roll) && tails.countItem(Items.CLAY_BALL) == 67,
                "catch did not resume exactly once");
            h.assertTrue(AssayRecovery.holds(washer, lot, roll.peek()) && !AssayRecovery.collect(washer, lot, roll),
                "missing second barrel leaked a fine or skipped the head");
            tails.removeItemNoUpdate(1);
            var metals = catchBin(h, metal);
            metals.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
            h.assertTrue(!AssayRecovery.collect(washer, lot, roll) && metals.getLootTable() != null, "unpacked loot");
            metals.setLootTable(null);
            for (int i = 0; i < 4; i++) h.assertTrue(AssayRecovery.collect(washer, lot, roll), "stranded head " + i);
            h.assertTrue(roll.size() == 1 && roll.peek().is(stock("washed_iron_grain"))
                && !AssayRecovery.holds(washer, lot, roll.peek()) && !AssayRecovery.collect(washer, lot, roll)
                && tails.countItem(Items.FLINT) == 3 && metals.countItem(stock("gold_fines")) == 4
                && metals.countItem(stock("tin_fines")) == 1 && metals.countItem(Items.IRON_NUGGET) == 2,
                "misdirected output or intercepted kiln feed");
            shop.ready();
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 350)
    public static void renewableSourceAndMidWashBucketReturn(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var washer = shop.washer;
        var level = h.getLevel();
        var user = IntegratedKilnGameTests.actor(h, shop.lot.local(1, 5, 5));
        user.setGameMode(GameType.SURVIVAL);
        var center = h.absolutePos(new BlockPos(4, 3, 4));
        for (int x = -1; x <= 1; x++) {
            var p = center.offset(x, 0, 0);
            for (var side : List.of(Direction.DOWN, Direction.NORTH, Direction.SOUTH))
                level.setBlockAndUpdate(p.relative(side), Blocks.STONE.defaultBlockState());
        }
        for (int x : new int[]{-2, 2}) level.setBlockAndUpdate(center.offset(x, 0, 0), Blocks.STONE.defaultBlockState());
        var store = center.north(3);
        var spring = center.south(3);
        level.setBlockAndUpdate(store, Blocks.BARREL.defaultBlockState());
        h.assertTrue(StartBuilder.stock(level, store.subtract(StartBuilder.BARREL), false), "missing homestead stock");
        var chest = (BarrelBlockEntity) level.getBlockEntity(store);
        for (int i = 0; i < chest.getContainerSize(); i++) {
            if (chest.getItem(i).is(Items.BUCKET)) user.setItemInHand(InteractionHand.MAIN_HAND, chest.removeItem(i, 1));
            if (chest.getItem(i).is(StartContent.SPRING_ITEM.get())) {
                chest.removeItem(i, 1);
                level.setBlockAndUpdate(spring, StartContent.SPRING.get().defaultBlockState());
            }
        }
        for (int x : new int[]{-1, 1}) {
            FanWorksGameTests.click(user, spring, Direction.UP, false);
            h.assertTrue(user.getMainHandItem().is(Items.WATER_BUCKET)
                && ((BucketItem) Items.WATER_BUCKET).emptyContents(user, level, center.offset(x, 0, 0), null),
                "starter Spring failed to supply a trough end");
            user.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
        }
        washer.tank().drain(1000, FluidAction.EXECUTE); // remove the benchmark's fixture water
        var drive = (CompactWaterMillEntity) level.getBlockEntity(shop.lot.local(0, 5, 6));
        h.assertTrue(drive.setSelectedRpm(16), "16 RPM unavailable");
        var out = washer.itemPort(Direction.DOWN);
        var at = washer.getBlockPos();
        var face = washer.getBlockState().getValue(FanModuleBlock.FACING);
        var split = (CopperlineConduitEntity) level.getBlockEntity(shop.lot.local(1, 4, 6));
        split.port(ConduitDomain.ITEM, Direction.UP).control = ConduitPort.Control.NEVER;
        split.portsChanged();
        class Run {
            int remaining;
            long start, pause;
            void bucket() {
                FanWorksGameTests.click(user, at, face, false);
                h.assertTrue(washer.mediumReady() && user.getMainHandItem().is(Items.BUCKET), "front did not take one bucket");
            }
            void source() {
                h.assertTrue(level.getFluidState(center).isSourceOfType(Fluids.WATER), "trough has not renewed");
            }
        }
        var run = new Run();
        h.startSequence().thenWaitUntil(run::source).thenExecute(() -> {
            var state = level.getBlockState(center);
            var filled = ((BucketPickup) state.getBlock()).pickupBlock(user, level, center, state);
            h.assertTrue(filled.is(Items.WATER_BUCKET) && !level.getFluidState(center).isSource(), "failed source draw");
            user.setItemInHand(InteractionHand.MAIN_HAND, filled);
            run.bucket();
        }).thenWaitUntil(run::source).thenWaitUntil(() -> {
            h.assertTrue(Math.abs(washer.getSpeed()) == 16 && WorkshopSpecialists.active(washer), "tower not ready");
        }).thenExecute(() -> {
            run.start = h.getTick();
            shop.feed(2);
        }).thenWaitUntil(() -> h.assertTrue(washer.remainingExposures() > 0, "batch not started")).thenExecute(() -> {
            run.remaining = washer.remainingExposures();
            run.pause = h.getTick();
            FanWorksGameTests.click(user, at, face, false);
            h.assertTrue(washer.tank().isEmpty() && user.getMainHandItem().is(Items.WATER_BUCKET), "bucket did not recover water");
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(washer.remainingExposures() == run.remaining && washer.workingStack().getCount() == 2
                && out.getStackInSlot(0).isEmpty() && shop.emptyLeg(4), "dry progress or output");
            run.bucket();
        }).thenWaitUntil(() -> h.assertTrue(!out.getStackInSlot(0).isEmpty(), "no retained output")).thenExecute(() -> {
            shop.feed(1);
        }).thenIdle(20).thenExecute(() -> {
            var regs = level.registryAccess();
            var saved = washer.saveWithoutMetadata(regs);
            // Round-trip the module without reloading the coupled Create network in place.
            var cargo = saved.getCompound("CopperlineModule");
            washer.readModule(new net.minecraft.nbt.CompoundTag(), regs);
            h.assertTrue(out.getStackInSlot(0).isEmpty(), "fixture failed to clear the queue");
            washer.readModule(cargo, regs);
            h.assertTrue(washer.itemPort(Direction.UP).getStackInSlot(0).getCount() == 1
                && washer.workingStack().isEmpty() && shop.emptyLeg(4), "backlog processed another lot");
            int piles = 0;
            for (int i = 0; i < 3; i++) {
                var part = out.extractItem(0, 64, false);
                if (part.isEmpty()) break;
                h.assertTrue(part.is(stock("washed_iron_grain_pile")), "wrong discharge");
                piles += part.getCount();
            }
            h.assertTrue(piles == 6 && washer.mediumReady(), "first two piles lost water or stock on reload");
        }).thenWaitUntil(() -> h.assertTrue(!out.getStackInSlot(0).isEmpty(), "queued job never resumed")).thenExecute(() -> {
            int piles = 0;
            for (int i = 0; i < 2; i++) {
                var part = out.extractItem(0, 64, false);
                if (part.isEmpty()) break;
                h.assertTrue(part.is(stock("washed_iron_grain_pile")), "wrong queued product");
                piles += part.getCount();
            }
            h.assertTrue(piles == 3 && washer.mediumReady() && shop.emptyLeg(4) && shop.output.isEmpty()
                && out.getStackInSlot(0).isEmpty(), "queued pile duplicated or lost");
            run.source();
            LogUtils.getLogger().info("ASSAY_WATER rpm=16 sources=2 bucket_mB=1000 remaining={} pause_at={} "
                + "elapsed={} paid=2+1 retained=6+3", run.remaining, run.pause - run.start, h.getTick() - run.start);
        }).thenSucceed();
    }

    // Mirror the roll crusher boundary check. Never place a block outside this test's room.
    @GameTest(template = "test_room", batch = "wash_house", timeoutTicks = 120)
    public static void unloadedAssayBarrelCannotOpenTheKilnRoute(GameTestHelper h) {
        var level = h.getLevel();
        var start = new ChunkPos(h.absolutePos(new BlockPos(4, 4, 4)));
        h.succeedWhen(() -> {
            for (int dx = -12; dx <= 12; dx++) for (int dz = -12; dz <= 12; dz++) {
                int x = start.x + dx, z = start.z + dz;
                if (level.getChunkSource().getChunkNow(x, z) == null || level.hasChunk(x - 1, z)) continue;
                var pos = new BlockPos(x * 16, h.absolutePos(BlockPos.ZERO).getY() + 6, z * 16 + 8);
                var lot = WorkshopLot.of(WASH, pos.east().below(5).north(6), Direction.SOUTH);
                var washer = new HydraulicWashingChamberEntity(pos, FanModuleContent.WASHING_CHAMBER.get().defaultBlockState());
                washer.setLevel(level);
                var sample = new ItemStack(stock("tin_fines"), 3);
                h.assertTrue(AssayRecovery.holds(washer, lot, sample) && sample.getCount() == 3
                    && level.getChunkSource().getChunkNow(x - 1, z) == null, "cold destination exposed or loaded");
                return;
            }
            h.fail("no loaded chunk at the cold edge");
        });
    }

    private static int lots(GameTestHelper h, Item product, int count, int level) {
        var customer = EntityType.VILLAGER.create(h.getLevel());
        for (var listing : VillagerTrades.TRADES.get(VillageJobs.PRESSWRIGHT.profession().get()).get(level)) {
            var offer = listing.getOffer(customer, h.getLevel().random);
            if (offer == null || !offer.getBaseCostA().is(product) || !offer.getResult().is(Items.EMERALD)) continue;
            var stock = new ItemStack(product, count);
            int sold = 0;
            while (sold < offer.getMaxUses() && offer.take(stock, ItemStack.EMPTY)) sold++;
            return sold;
        }
        throw new AssertionError("no Presswright offer for " + product);
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 1450)
    public static void mixedAssayAndFullRefineryAtEqualTime(GameTestHelper h) {
        compare(h, Feed.DIRECT, false, false);
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 1450)
    public static void mixedAssayFromTheUpperBarrelWithoutCatches(GameTestHelper h) {
        compare(h, Feed.BARREL, false, false);
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 1450)
    public static void mixedAssayFromTheUpperBarrelWithBothCatches(GameTestHelper h) {
        compare(h, Feed.BARREL, true, false);
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 400)
    public static void assayFeedHonorsTheConduitStopAndQueuedStock(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var level = h.getLevel();
        catchBin(h, shop.lot.local(1, 5, 7));
        catchBin(h, shop.lot.local(2, 5, 6));
        var upper = (BarrelBlockEntity) level.getBlockEntity(shop.lot.local(1, 7, 6));
        var feeder = (CopperlineConduitEntity) level.getBlockEntity(shop.lot.local(1, 6, 6));
        var lock = feeder.getBlockPos().relative(shop.lot.forward());
        var fines = stock("iron_fines_pile");
        shop.loadFuel();
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            h.assertTrue(level.isEmptyBlock(lock), "occupied feed switch");
            level.setBlockAndUpdate(lock, Blocks.REDSTONE_BLOCK.defaultBlockState());
            upper.setItem(1, new ItemStack(fines, 1));
            upper.setItem(0, new ItemStack(fines, 2));
        }).thenIdle(16).thenExecute(() -> {
            h.assertTrue(upper.getItem(0).getCount() == 2 && upper.getItem(1).getCount() == 1 && !feeder.hasPrecisionWork() && shop.output.isEmpty()
                    && shop.washer.workingStack().isEmpty() && shop.washer.itemPort(Direction.UP).getStackInSlot(0).isEmpty(),
                "locked feed was bypassed");
            level.removeBlock(lock, false);
        }).thenWaitUntil(() -> h.assertTrue(shop.output.countItem(Items.IRON_INGOT) == 9, "missing restarted feed"))
          .thenIdle(12).thenExecute(() -> h.assertTrue(upper.isEmpty() && !feeder.hasPrecisionWork()
                && shop.output.countItem(Items.IRON_INGOT) == 9, "replayed stock after release")).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "wash_clock", timeoutTicks = 400)
    public static void mixedAssayFastestCommissionedFaces(GameTestHelper h) {
        compare(h, Feed.BARREL, true, true);
    }

    private enum Feed { DIRECT, BARREL, HOPPER }

    // Keep a real stopped hopper and the mixed hopper control. The former in-line socket
    // now belongs to the mandatory inlet, so feed that barrel from its free rear face.
    private static HopperBlockEntity hopper(GameTestHelper h, BlockPos pos) {
        var level = h.getLevel();
        h.assertTrue(level.isEmptyBlock(pos), "no room for independent hopper");
        level.setBlockAndUpdate(pos, Blocks.HOPPER.defaultBlockState()
            .setValue(net.minecraft.world.level.block.HopperBlock.FACING, Direction.NORTH));
        return (HopperBlockEntity) level.getBlockEntity(pos);
    }

    @GameTest(template = "works_lot", batch = "wash_clock", timeoutTicks = 1450)
    public static void mixedAssayWithTheOriginalFeedHopper(GameTestHelper h) {
        compare(h, Feed.HOPPER, false, false);
    }

    @GameTest(template = "works_lot", batch = "wash_clock", timeoutTicks = 500)
    public static void assayFeedHonorsTheHopperLockAndQueuedStock(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var level = h.getLevel();
        catchBin(h, shop.lot.local(1, 5, 7));
        catchBin(h, shop.lot.local(2, 5, 6));
        var upper = (BarrelBlockEntity) level.getBlockEntity(shop.lot.local(1, 7, 6));
        var hopper = hopper(h, upper.getBlockPos().south());
        var lock = hopper.getBlockPos().south();
        var inlet = (CopperlineConduitEntity) level.getBlockEntity(shop.lot.local(1, 6, 6));
        var face = inlet.port(ConduitDomain.ITEM, Direction.UP);
        var previous = face.control;
        h.assertTrue(level.isEmptyBlock(lock), "occupied hopper switch");
        level.setBlockAndUpdate(lock, Blocks.REDSTONE_BLOCK.defaultBlockState());
        face.control = ConduitPort.Control.NEVER;
        inlet.portsChanged();
        shop.loadFuel();
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            hopper.setItem(0, new ItemStack(stock("iron_fines_pile")));
            upper.setItem(0, new ItemStack(stock("iron_fines_pile"), 2));
        }).thenIdle(16).thenExecute(() -> {
            h.assertTrue(hopper.countItem(stock("iron_fines_pile")) == 1 && upper.countItem(stock("iron_fines_pile")) == 2
                && shop.output.isEmpty() && !shop.washer.washPending(), "powered hopper lost custody");
            level.removeBlock(lock, false);
        }).thenWaitUntil(() -> h.assertTrue(hopper.isEmpty() && upper.countItem(stock("iron_fines_pile")) == 3,
            "hopper did not release into the held intake")).thenExecute(() -> {
            face.control = previous;
            inlet.portsChanged();
        }).thenWaitUntil(() -> h.assertTrue(shop.output.countItem(Items.IRON_INGOT) == 9, "waiting for both stores"))
          .thenIdle(24).thenExecute(() -> h.assertTrue(hopper.isEmpty() && upper.isEmpty()
              && shop.output.countItem(Items.IRON_INGOT) == 9, "hopper retry duplicated or lost metal")).thenSucceed();
    }

    private static CopperlineConduitEntity link(GameTestHelper h, BlockPos pos, Direction from, Item iron, Item copper) {
        var level = h.getLevel();
        h.assertTrue(level.isEmptyBlock(pos), "external leg obstructed");
        level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        var pipe = (CopperlineConduitEntity) level.getBlockEntity(pos);
        var pull = pipe.port(ConduitDomain.ITEM, from);
        pull.extract = true;
        pull.extractFilter.items[0] = new ItemStack(iron);
        pull.extractFilter.items[1] = new ItemStack(copper);
        pipe.port(ConduitDomain.ITEM, from.getOpposite()).insert = true;
        pipe.portsChanged();
        return pipe;
    }

    @GameTest(template = "works_lot", batch = "wash_clock", timeoutTicks = 620)
    public static void repeatedAssayExportsKeepIronMovingWhileCopperWaits(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var level = h.getLevel();
        catchBin(h, shop.lot.local(1, 5, 7));
        catchBin(h, shop.lot.local(2, 5, 6));
        var top = shop.lot.local(1, 7, 6);
        var upper = (BarrelBlockEntity) level.getBlockEntity(top);
        var bottom = shop.output.getBlockPos();
        var raw = catchBin(h, top.south(2));
        var delivered = catchBin(h, bottom.east(2));
        var iron = stock("iron_fines_pile");
        var copper = stock("copper_fines_pile");
        var feed = link(h, top.south(), Direction.SOUTH, iron, copper);
        h.assertTrue(feed.port(ConduitDomain.ITEM, Direction.SOUTH).precision(
            new ConduitPrecision(ConduitPrecision.Mode.RECIPE_RATIO, 1, 64, true, false, List.of(3, 4, 1, 1, 1, 1, 1, 1, 1))),
            "3 + 4 filter");
        feed.portsChanged();
        link(h, bottom.east(), Direction.WEST, Items.IRON_INGOT, Items.COPPER_INGOT);
        for (int i = 0; i < 26; i++) delivered.setItem(i, new ItemStack(Items.STONE, 64));
        delivered.setItem(26, new ItemStack(Items.IRON_INGOT));
        shop.loadFuel();
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            raw.setItem(0, new ItemStack(iron, 6));
            raw.setItem(1, new ItemStack(copper, 8));
            raw.setItem(2, new ItemStack(Items.GOLD_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(delivered.countItem(Items.IRON_INGOT) == 19
            && shop.output.countItem(Items.COPPER_INGOT) == 24, "both orders must clear to the collection barrel"))
          .thenIdle(41).thenExecute(() -> {
            h.assertTrue(delivered.countItem(Items.COPPER_INGOT) == 0 && shop.output.countItem(Items.COPPER_INGOT) == 24
                && delivered.removeItem(0, 64).getCount() == 64, "lost blocked copper");
        }).thenIdle(41).thenExecute(() -> {
            shop.ready();
            int spent = (8 - shop.charcoal()) * new ItemStack(Items.CHARCOAL).getBurnTime(RecipeType.SMELTING)
                - shop.kiln.furnaceData(0);
            h.assertTrue(raw.countItem(iron) + raw.countItem(copper) == 0 && raw.countItem(Items.GOLD_INGOT) == 1
                && upper.isEmpty() && !feed.hasPrecisionWork() && !shop.washer.washPending()
                && !WashOrderGuide.occupied(shop.kiln) && shop.output.isEmpty()
                && delivered.countItem(Items.IRON_INGOT) == 19 && delivered.countItem(Items.COPPER_INGOT) == 24
                && delivered.countItem(Items.STONE) == 25 * 64 && shop.charcoal() == 7 && spent >= 1050,
                "unsettled repeat load or fuel " + spent);
            LogUtils.getLogger().info("WASH_EXTERNAL paid=6+8 held=24Cu added=18+24 heat={} coal=1", spent);
        }).thenSucceed();
    }

    // Independent of the transport scheduler. We stock AFTER the block tick. A phase zero
    // therefore costs a whole interval. Kiln charge and pickup share the split two blocks below feed.
    private static long nextPull(WorkshopBenchmarkGameTests.Shop shop, int y, Direction arm, long after, int interval) {
        var pos = shop.lot.local(1, y, 6);
        var node = (CopperlineConduitEntity) shop.h.getLevel().getBlockEntity(pos);
        var port = arm == Direction.DOWN ? WashTowerGameTests.collection(node) : node.port(ConduitDomain.ITEM, arm);
        shop.h.assertTrue(shop.running(1, y, arm) && port.itemBatch() == 64 && port.itemInterval() == interval,
            "wrong assay pull at " + pos);
        long phase = shop.h.getLevel().getGameTime() + pos.asLong() + after;
        return after + interval - Math.floorMod(phase, interval);
    }

    // Each charge fits one specialist wash and one firing at 256 RPM. Never infer a
    // deadline from the time the previous machine actually finished.
    private record Cut(Item raw, Item wet, Item bar, int piles, long pull, long charge, long collect) {
        static Cut due(WorkshopBenchmarkGameTests.Shop shop, String metal, Item bar, int piles, long after, int interval) {
            long pull = nextPull(shop, 6, Direction.UP, after, interval);
            long charge = nextPull(shop, 4, Direction.UP, pull + 1, interval);
            long collect = nextPull(shop, 4, Direction.DOWN, charge + 1, interval);
            return new Cut(stock(metal + "_fines_pile"), stock("washed_" + metal + "_grain_pile"), bar,
                piles, pull, charge, collect);
        }

        boolean matches(WorkshopBenchmarkGameTests.Shop shop, BarrelBlockEntity upper, long t) {
            int units = 3 * piles;
            var input = shop.washer.itemPort(Direction.UP).getStackInSlot(0);
            var output = shop.washer.itemPort(Direction.DOWN).getStackInSlot(0);
            return upper.countItem(raw) == (t < pull ? piles : 0)
                && (input.is(raw) ? input.getCount() : 0) == (t == pull ? piles : 0)
                && (output.is(wet) ? output.getCount() : 0) == (t > pull && t < charge ? units : 0)
                && shop.kiln.countItem(wet) == (t == charge ? units : 0)
                && shop.kiln.countItem(bar) == (t > charge && t < collect ? units : 0)
                && shop.output.countItem(bar) == (t >= collect ? units : 0);
        }
    }

    @GameTest(template = "works_lot", batch = "wash_clock", timeoutTicks = 400)
    public static void assayDeadlineDetectsOneSkippedOutletWithSpace(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        catchBin(h, shop.lot.local(1, 5, 7));
        catchBin(h, shop.lot.local(2, 5, 6));
        shop.loadFuel();
        var upper = (BarrelBlockEntity) h.getLevel().getBlockEntity(shop.lot.local(1, 7, 6));
        var outlet = (CopperlineConduitEntity) h.getLevel().getBlockEntity(shop.lot.local(1, 4, 6));
        var face = WashTowerGameTests.collection(outlet);
        class Control {
            Cut iron;
            long start;
            ConduitPort.Control prior;
        }
        var run = new Control();
        h.startSequence().thenWaitUntil(() -> {
            shop.ready();
            h.assertTrue(shop.kiln.countItem(Items.CHARCOAL) > 0, "no fuel");
        }).thenExecute(() -> {
            run.iron = Cut.due(shop, "iron", Items.IRON_INGOT, 3, 0, 20);
            run.start = h.getTick();
            upper.setItem(0, new ItemStack(run.iron.raw, 3));
        }).thenWaitUntil(() -> h.assertTrue(h.getTick() == run.start + run.iron.collect - 1, "before collection"))
          .thenExecute(() -> {
            h.assertTrue(run.iron.matches(shop, upper, run.iron.collect - 1) && shop.kiln.countItem(Items.IRON_INGOT) == 9
                && !run.iron.matches(shop, upper, run.iron.charge), "must reject an early firing");
            run.prior = face.control;
            face.control = ConduitPort.Control.NEVER;
            outlet.portsChanged();
        }).thenIdle(1).thenExecute(() -> {
            h.assertTrue(!run.iron.matches(shop, upper, h.getTick() - run.start) && shop.output.isEmpty()
                && shop.kiln.countItem(Items.IRON_INGOT) == 9, "missed outlet escaped the clock");
            face.control = run.prior;
            outlet.portsChanged();
        }).thenIdle(19).thenExecute(() -> h.assertTrue(shop.output.isEmpty(), "early retry"))
          .thenIdle(1).thenExecute(() -> h.assertTrue(run.iron.matches(shop, upper, h.getTick() - run.start),
              "failed to recover on next turn")).thenSucceed();
    }

    private static void compare(GameTestHelper h, Feed feed, boolean rack, boolean fast) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var upper = (BarrelBlockEntity) h.getLevel().getBlockEntity(shop.lot.local(1, 7, 6));
        var feeder = (CopperlineConduitEntity) h.getLevel().getBlockEntity(shop.lot.local(1, 6, 6));
        var hopper = feed == Feed.HOPPER ? hopper(h, upper.getBlockPos().south()) : null;
        if (rack) {
            catchBin(h, shop.lot.local(1, 5, 7));
            catchBin(h, shop.lot.local(2, 5, 6));
        }
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), 256);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.andesiteEnabled = false;
        plant.refiningEnabled = true;
        for (int credit : new int[]{1, 2, 4, 8, 8, 8}) h.assertTrue(plant.fitCogCore(credit), "missing core " + credit);
        var table = plant.table();
        var barrel = shop.output;
        int interval = fast ? 5 : 20;
        if (fast) for (int y : new int[]{6, 4}) {
            var pipe = (CopperlineConduitEntity) h.getLevel().getBlockEntity(shop.lot.local(1, y, 6));
            int fastest = ConduitPort.speeds(ConduitDomain.ITEM) - 1;
            pipe.port(ConduitDomain.ITEM, Direction.UP).speed = fastest;
            if (y == 4) WashTowerGameTests.collection(pipe).speed = fastest;
            pipe.portsChanged();
        }
        shop.loadFuel();
        class Run {
            long start, copperTick, plantDone, shopDone;
            Cut fe, cu;
            String failure;
            boolean sampledFive;
            int heat, ironAtPlant, copperAtPlant;
            void feed(String name, int count) {
                var paid = new ItemStack(stock(name + "_fines_pile"), count);
                h.assertTrue(table.depositDrawer(-1, paid.copy(), false).isEmpty(), "refinery rejected " + name);
                if (hopper != null) hopper.setItem(name.equals("iron") ? 0 : 1, paid);
                else if (feed == Feed.BARREL) upper.setItem(name.equals("iron") ? 0 : 1, paid);
                else h.assertTrue(shop.washer.itemPort(Direction.UP).insertItem(0, paid, false).isEmpty(),
                    "washer rejected " + name);
            }
            void observe() {
                int iron = barrel.countItem(Items.IRON_INGOT), copper = barrel.countItem(Items.COPPER_INGOT);
                long elapsed = h.getTick() - start;
                if (rack && (!fe.matches(shop, upper, elapsed) || !cu.matches(shop, upper, elapsed))) {
                    failure = "off schedule t=" + elapsed + " expected " + fe + " and " + cu;
                    return; // Fail outside thenWaitUntil. A later good sample must never hide a missed turn.
                }
                if (plantDone == 0 && table.countItem(Items.IRON_INGOT) == 6 && table.countItem(Items.COPPER_INGOT) == 8) {
                    plantDone = elapsed;
                    ironAtPlant = iron;
                    copperAtPlant = copper;
                }
                if (elapsed == 5) {
                    sampledFive = true;
                    LogUtils.getLogger().info("ASSAY_FIVE rack={} feed={} interval={} refinery={}+{} tower={}+{}",
                        rack, feed, interval, table.countItem(Items.IRON_INGOT), table.countItem(Items.COPPER_INGOT), iron, copper);
                    if (plantDone == 0 || table.countItem(Items.IRON_INGOT) != 6 || table.countItem(Items.COPPER_INGOT) != 8) {
                        failure = "32x control missed tick five";
                        return;
                    }
                }
                if (shopDone == 0 && iron == 9 && copper == 12) {
                    shopDone = elapsed;
                    int left = shop.charcoal();
                    heat = (8 - left) * new ItemStack(Items.CHARCOAL).getBurnTime(RecipeType.SMELTING) - shop.kiln.furnaceData(0);
                }
                h.assertTrue(sampledFive && shopDone > 0 && plantDone > 0, "assay " + iron + "/" + copper + " refinery "
                    + table.countItem(Items.IRON_INGOT) + "/" + table.countItem(Items.COPPER_INGOT));
            }
        }
        var run = new Run();
        h.startSequence().thenWaitUntil(() -> {
            shop.ready();
            h.assertTrue(plant.driveMultiplier() == 32 && Math.abs(plant.getSpeed()) == 256 && !plant.isOverStressed()
                && plant.workshopHeat().isAtLeast(HeatLevel.KINDLED) && shop.kiln.countItem(Items.CHARCOAL) > 0, "cold");
        }).thenExecute(() -> {
            run.start = h.getTick();
            if (rack) {
                run.fe = Cut.due(shop, "iron", Items.IRON_INGOT, 3, 0, interval);
                run.cu = Cut.due(shop, "copper", Items.COPPER_INGOT, 4, run.fe.pull, interval);
            }
            run.feed("iron", 3);
        }).thenIdle(1).thenExecute(() -> {
            run.copperTick = h.getTick() - run.start;
            run.feed("copper", 4);
        }).thenWaitUntil(run::observe).thenExecute(() -> {
            h.assertTrue(run.failure == null, "assay clock " + run.failure);
            h.assertTrue(run.copperTick == 1 && run.sampledFive && run.plantDone <= 5, "shifted reference");
        }).thenIdle(20).thenExecute(() -> {
            shop.ready();
            h.assertTrue((hopper == null || hopper.isEmpty()) && upper.isEmpty() && !feeder.hasPrecisionWork() && shop.emptyLegs()
                && shop.washer.workingStack().isEmpty()
                && shop.washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                && shop.washer.itemPort(Direction.UP).getStackInSlot(0).isEmpty() && plant.sourceCharges() == 0
                && !shop.washer.washPending() && !WashOrderGuide.occupied(shop.kiln)
                && plant.kilnItems() == 0 && run.heat > 0, "unsettled charges");
            for (var metal : List.of("iron", "copper")) {
                var ingot = metal.equals("iron") ? Items.IRON_INGOT : Items.COPPER_INGOT;
                int count = metal.equals("iron") ? 3 : 4;
                int rank = metal.equals("iron") ? 2 : 1;
                var washed = stock("washed_" + metal + "_grain_pile");
                h.assertTrue(table.countItem(stock(metal + "_fines_pile")) + table.countItem(washed)
                    + shop.kiln.countItem(washed) + shop.kiln.countItem(ingot) == 0, "leftover " + metal);
                h.assertTrue(barrel.countItem(ingot) == 3 * count && table.countItem(ingot) == 2 * count
                    && lots(h, ingot, barrel.countItem(ingot), rank) == 1 && lots(h, ingot, table.countItem(ingot), rank) == 0,
                    "wrong Presswright saleable stock " + metal);
            }
            if (rack) {
                // f37396946ae6c901315744702e04b8a7d7e2d61f used a hopper. Keep its win measurable
                // on today's real route, where the second metal needs another scheduled turn.
                boolean historicalEqualTimeWin = run.shopDone <= run.plantDone && run.ironAtPlant == 9 && run.copperAtPlant == 12;
                LogUtils.getLogger().info("ASSAY_CLOCK interval={} pull/charge/collect Fe={}/{}/{} Cu={}/{}/{} historicalEqualTimeWin={}",
                    interval, run.fe.pull, run.fe.charge, run.fe.collect, run.cu.pull, run.cu.charge, run.cu.collect, historicalEqualTimeWin);
                h.assertTrue(run.shopDone == run.cu.collect && run.heat == 525 + 2 * interval - 2, "late collection or excess heat " + run.heat);
            }
            LogUtils.getLogger().info("ASSAY_MIXED rack={} feed={} rpm=256 piles=3Fe+4Cu copper_tick={} solar32_drawer=6+8 t={} tower_at_drawer={}+{} "
                + "barrel=9+12 t={} charcoal_ticks={} water_mB={} sale_lots=0/2", rack, feed, run.copperTick, run.plantDone, run.ironAtPlant,
                run.copperAtPlant, run.shopDone, run.heat, shop.washer.tank().getFluidAmount());
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_storage", timeoutTicks = 500)
    public static void fittedAssayBinsUseRealSlotsAndRespectTheFeedStop(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var level = h.getLevel();
        var tails = catchBin(h, shop.lot.local(1, 5, 7));
        var metal = catchBin(h, shop.lot.local(2, 5, 6));
        var top = shop.lot.local(1, 7, 6);
        var switchPos = top.below().relative(shop.lot.forward());
        var fines = stock("iron_fines_pile");
        shop.loadFuel();
        var feed = WorkshopStorageGameTests.upgrade(h, top);
        var bin = WorkshopStorageGameTests.upgrade(h, tails.getBlockPos());
        var output = WorkshopStorageGameTests.upgrade(h, shop.output.getBlockPos());
        WorkshopStorageGameTests.upgrade(h, metal.getBlockPos());
        level.setBlockAndUpdate(switchPos, Blocks.REDSTONE_BLOCK.defaultBlockState());
        feed.setItem(43, new ItemStack(fines, 3));
        bin.setItem(0, new ItemStack(Items.CLAY_BALL, 64));
        for (var barrel : List.of(feed, bin, output)) {
            h.assertTrue(barrel.fit(new ItemStack(ProjectTableContent.MATRICES.get(0).get())) == 1
                && barrel.getContainerSize() == 0, "no counted port");
        }
        h.startSequence().thenWaitUntil(shop::ready).thenExecuteAfter(24, () -> {
            h.assertTrue(feed.quantity(43) == 3, "ignored conduit stop");
            var roll = new ArrayDeque<>(List.of(new ItemStack(Items.CLAY_BALL, 3)));
            var pos = bin.getBlockPos();
            level.setBlockAndUpdate(pos, bin.getBlockState().setValue(BarrelBlock.FACING, Direction.NORTH));
            h.assertFalse(AssayRecovery.collect(shop.washer, shop.lot, roll), "used sideways catch");
            level.setBlockAndUpdate(pos, bin.getBlockState().setValue(BarrelBlock.FACING, Direction.UP));
            h.assertTrue(AssayRecovery.collect(shop.washer, shop.lot, roll) && roll.isEmpty() && bin.quantity(0) == 67,
                "counted catch lost its overflow");
            level.removeBlock(switchPos, false);
        }).thenWaitUntil(() -> h.assertTrue(output.display(0).is(Items.IRON_INGOT) && output.quantity(0) == 9, "tower output"))
          .thenExecuteAfter(30, () -> {
              shop.ready();
              h.assertTrue(feed.quantity(43) == 0 && output.quantity(0) == 9 && bin.quantity(0) == 67
                  && shop.emptyLeg(2), "duplicate or stranded output");
          }).thenSucceed();
    }
}
