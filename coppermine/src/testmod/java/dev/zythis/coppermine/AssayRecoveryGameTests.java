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
        compare(h, false, false);
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 1450)
    public static void mixedAssayFromTheUpperBarrelWithoutCatches(GameTestHelper h) {
        compare(h, true, false);
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 1450)
    public static void mixedAssayFromTheUpperBarrelWithBothCatches(GameTestHelper h) {
        compare(h, true, true);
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

    private static void compare(GameTestHelper h, boolean upperFeed, boolean rack) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var upper = (BarrelBlockEntity) h.getLevel().getBlockEntity(shop.lot.local(1, 7, 6));
        var feeder = (CopperlineConduitEntity) h.getLevel().getBlockEntity(shop.lot.local(1, 6, 6));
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
        shop.loadFuel();
        class Run {
            long start, copperTick, plantDone, shopDone;
            long firstIron, firstCopper, lastIron, lastCopper;
            int heat, ironAtPlant, copperAtPlant;
            void feed(String name, int count) {
                var paid = new ItemStack(stock(name + "_fines_pile"), count);
                h.assertTrue(table.depositDrawer(-1, paid.copy(), false).isEmpty(), "refinery rejected " + name);
                if (upperFeed) upper.setItem(name.equals("iron") ? 0 : 1, paid);
                else h.assertTrue(shop.washer.itemPort(Direction.UP).insertItem(0, paid, false).isEmpty(),
                    "washer rejected " + name);
            }
            void observe() {
                int iron = barrel.countItem(Items.IRON_INGOT), copper = barrel.countItem(Items.COPPER_INGOT);
                long elapsed = h.getTick() - start;
                if (rack) {
                    if (firstIron == 0 && upper.getItem(0).isEmpty()) firstIron = elapsed;
                    if (firstCopper == 0 && upper.getItem(1).isEmpty()) firstCopper = elapsed;
                    if (lastIron == 0 && iron == 9) lastIron = elapsed;
                    if (lastCopper == 0 && copper == 12) lastCopper = elapsed;
                }
                if (plantDone == 0 && table.countItem(Items.IRON_INGOT) == 6 && table.countItem(Items.COPPER_INGOT) == 8) {
                    plantDone = elapsed;
                    ironAtPlant = iron;
                    copperAtPlant = copper;
                }
                if (shopDone == 0 && iron == 9 && copper == 12) {
                    shopDone = elapsed;
                    int left = shop.charcoal();
                    heat = (8 - left) * new ItemStack(Items.CHARCOAL).getBurnTime(RecipeType.SMELTING) - shop.kiln.furnaceData(0);
                }
                h.assertTrue(shopDone > 0 && plantDone > 0, "assay " + iron + "/" + copper + " refinery "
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
            run.feed("iron", 3);
        }).thenIdle(1).thenExecute(() -> {
            run.copperTick = h.getTick() - run.start;
            run.feed("copper", 4);
        }).thenWaitUntil(run::observe).thenIdle(20).thenExecute(() -> {
            shop.ready();
            h.assertTrue(upper.isEmpty() && !feeder.hasPrecisionWork() && shop.emptyLeg(4) && shop.emptyLeg(2)
                && shop.washer.workingStack().isEmpty()
                && shop.washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                && shop.washer.itemPort(Direction.UP).getStackInSlot(0).isEmpty() && plant.sourceCharges() == 0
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
            if (rack) LogUtils.getLogger().info("ASSAY_CLOCK upper_pulse={}t upper_empty_Fe_Cu={}/{} end_9Fe_12Cu={}/{}",
                feeder.port(ConduitDomain.ITEM, Direction.UP).itemInterval(), run.firstIron, run.firstCopper, run.lastIron, run.lastCopper);
            if (rack) h.assertTrue(run.shopDone <= run.plantDone && run.ironAtPlant == 9 && run.copperAtPlant == 12,
                "fully fitted upper feed missed the reference cutoff at " + run.plantDone + " ticks, delivered at " + run.shopDone);
            LogUtils.getLogger().info("ASSAY_MIXED rack={} upper={} rpm=256 piles=3Fe+4Cu copper_tick={} solar32_drawer=6+8 t={} tower_at_drawer={}+{} "
                + "barrel=9+12 t={} charcoal_ticks={} water_mB={} sale_lots=0/2", rack, upperFeed, run.copperTick, run.plantDone, run.ironAtPlant,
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
