package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.slf4j.Logger;

/** Treat unburned stock, remaining fuel credit and exportable FE as three distinct balances. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class FuelGeneratorGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String BATCH = "fuel_generator";
    private static final int COAL = 64_000;

    private static FuelGeneratorEntity place(GameTestHelper h, BlockPos local, int tier) {
        h.setBlock(local, PowerContent.FUEL_GENERATORS.get(tier).get());
        return (FuelGeneratorEntity) h.getBlockEntity(local);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void everyTierSpendsTheSameCoalAtItsOwnRate(GameTestHelper h) {
        var regs = h.getLevel().registryAccess();
        int[] rates = {40, 160, 640, 2560};
        for (int tier = 0; tier < rates.length; tier++) {
            int rate = rates[tier], cap = 20 * rate;
            for (var fuel : List.of(Items.COAL, Items.CHARCOAL, Items.COAL_BLOCK)) {
                int value = fuel == Items.COAL_BLOCK ? 10 * COAL : COAL;
                var store = new FuelGeneratorStore(tier);
                h.assertTrue(store.rate() == rate && store.capacity() == cap && store.generate() == 0
                        && store.insert(new ItemStack(fuel), false).isEmpty(), "bad empty generator at tier " + tier);
                for (int i = 0; i < 20; i++) h.assertTrue(store.generate() == rate, "wrong generation rate");
                h.assertTrue(store.generate() == 0 && store.take(1, false).isEmpty() && store.energy() == cap
                        && store.credit() == value - cap, "full buffer spent credit or refunded consumed fuel");
                // A non-divisible amount of free space leaves a partial final tick.
                h.assertTrue(store.extract(7, true) == 7 && store.energy() == cap && store.extract(7, false) == 7
                        && store.generate() == 7, "seven FE of space consumed a whole tick");
                var restored = new FuelGeneratorStore(tier);
                h.assertTrue(restored.load(store.save(regs), regs) && restored.credit() == value - cap - 7
                        && restored.extract(Integer.MAX_VALUE, false) == cap, "full buffer changed on reload");
                int delivered = cap + 7;
                while (delivered < value) {
                    int expected = Math.min(rate, value - delivered);
                    h.assertTrue(restored.generate() == expected && restored.dispatch(delivered / rate, rate, false) == expected,
                            "wrong final output for tier " + tier + " at " + delivered + " FE");
                    delivered += expected;
                }
                h.assertTrue(restored.empty() && restored.generate() == 0 && restored.extract(rate, false) == 0,
                        "exhausted fuel produced extra FE");
                var cold = new ItemStack(PowerContent.FUEL_GENERATORS.get(tier).get());
                h.assertTrue(ItemStack.matches(cold, restored.writeItem(cold, regs)),
                        "a cold empty unit retained dispatch metadata");
                h.assertTrue(restored.insert(new ItemStack(Items.CHARCOAL), false).isEmpty()
                        && restored.generate() == rate && restored.credit() == COAL - rate, "refill failed after exhaustion");
            }
        }
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void automationRecoversOnlyUnspentFuelFromBelow(GameTestHelper h) {
        var level = h.getLevel();
        var gen = place(h, new BlockPos(3, 2, 3), 0);
        var pos = gen.getBlockPos();
        var top = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        var bottom = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);
        h.assertTrue(top != null && bottom != null && level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) == null
                && level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, null) == null
                && level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.UP) == null
                && level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.DOWN) == null, "ports overlap");
        for (var side : Direction.Plane.HORIZONTAL) {
            var out = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, side);
            h.assertTrue(out != null && out.canExtract() && !out.canReceive() && out.receiveEnergy(100, false) == 0
                    && level.getCapability(Capabilities.ItemHandler.BLOCK, pos, side) == null, "wrong port on " + side);
        }
        for (var bad : List.of(new ItemStack(Items.STICK), new ItemStack(Items.LAVA_BUCKET),
                ProjectTableGameTests.marked(Items.COAL, "Sample", 2))) {
            var original = bad.copy();
            h.assertTrue(ItemStack.matches(top.insertItem(0, bad, false), original)
                    && gen.store().empty(), "unsupported fuel was consumed");
        }
        var stack = new ItemStack(Items.COAL, 63);
        h.assertTrue(top.insertItem(0, stack, true).isEmpty() && gen.store().empty()
                && top.insertItem(0, stack, false).isEmpty() && stack.getCount() == 63
                && top.extractItem(0, 1, false).isEmpty() && bottom.insertItem(0, stack, false).getCount() == 63,
                "simulation, intake or return changed the wrong stack");
        h.assertTrue(top.insertItem(0, new ItemStack(Items.CHARCOAL), false).getCount() == 1
                && top.insertItem(0, stack, true).getCount() == 62 && gen.store().stock().getCount() == 63
                && top.insertItem(0, stack, false).getCount() == 62, "partial insertion overwrote or mixed stock");
        h.assertTrue(gen.store().generate() == 40 && ItemStack.matches(bottom.extractItem(0, 64, true), stack)
                && ItemStack.matches(bottom.extractItem(0, 64, false), stack) && bottom.extractItem(0, 1, false).isEmpty()
                && gen.store().credit() == COAL - 40 && gen.store().energy() == 40, "returned a spent coal or lost credit");
        h.succeed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 100)
    public static void idleAndRedstoneHoldBothBalancesAndAllSidesShareOneDispatch(GameTestHelper h) {
        var level = h.getLevel();
        // Keep the automatic push at the start of the five-tick window, away from the next reset.
        var local = new BlockPos(3, 1, 3);
        var gen = place(h, local.above(Math.floorMod(-h.absolutePos(local).asLong(), FeNetwork.STEP)), 0);
        var store = gen.store();
        var pos = gen.getBlockPos();
        var east = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.EAST);
        var west = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.WEST);
        var top = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        var bottom = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.DOWN);
        top.insertItem(0, new ItemStack(Items.COAL, 2), false);
        level.setBlockAndUpdate(pos.north(), PowerContent.BATTERIES.getFirst().get().defaultBlockState());
        var cell = (PowerBatteryEntity) level.getBlockEntity(pos.north());
        cell.setEnergy(cell.capacity());
        h.startSequence().thenIdle(35).thenExecute(() -> {
            h.assertTrue(store.energy() == 800 && store.credit() == COAL - 800 && store.stock().getCount() == 1,
                    "full sink wasted fuel or charged beyond one second");
            h.assertTrue(west.extractEnergy(999, true) == 200 && east.extractEnergy(999, true) == 200
                    && east.extractEnergy(63, false) == 63 && west.extractEnergy(999, false) == 137
                    && east.extractEnergy(1, false) == 0 && store.energy() == 600, "sides multiplied the export budget");
            level.setBlockAndUpdate(pos.south(), Blocks.REDSTONE_BLOCK.defaultBlockState());
            cell.setEnergy(cell.capacity() - 93);
        }).thenIdle(12).thenExecute(() -> {
            h.assertTrue(cell.energy() == cell.capacity() - 93 && east.extractEnergy(999, false) == 0
                    && store.energy() == 600 && store.credit() == COAL - 800, "paused generator burned or exported");
            var reserve = bottom.extractItem(0, 64, false);
            h.assertTrue(reserve.is(Items.COAL) && reserve.getCount() == 1 && top.insertItem(0, reserve, false).isEmpty(),
                    "redstone locked unspent fuel");
            level.removeBlock(pos.south(), false);
        }).thenWaitUntil(() -> h.assertTrue(cell.energy() == cell.capacity(), "waiting for direct push after redstone"))
          .thenExecute(() -> {
              h.assertTrue(west.extractEnergy(999, true) == 107 && east.extractEnergy(999, false) == 107
                      && west.extractEnergy(1, false) == 0, "direct push and pull exceeded 200 FE");
              h.assertTrue(store.credit() + store.energy() + 400 == COAL && store.stock().getCount() == 1,
                      "exported FE did not match the debit");
          }).thenIdle(20).thenExecute(() -> h.assertTrue(store.energy() == 800 && store.credit() == COAL - 1200
                  && store.stock().getCount() == 1, "resumed generator failed to refill exactly the available space"))
          .thenSucceed();
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void partiallyBurnedGeneratorSurvivesSaveMiningAndPlacement(GameTestHelper h) {
        var level = h.getLevel();
        var regs = level.registryAccess();
        var gen = place(h, new BlockPos(2, 2, 3), 1);
        var pos = gen.getBlockPos();
        var block = PowerContent.FUEL_GENERATORS.get(1).get();
        var named = ProjectTableGameTests.marked(block.asItem(), "Standby", 1);
        gen.applyComponentsFromItemStack(named);
        var top = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, Direction.UP);
        var side = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, Direction.EAST);
        top.insertItem(0, new ItemStack(Items.COAL_BLOCK, 3), false);
        gen.store().generate();
        h.assertTrue(side.extractEnergy(37, false) == 37, "generator did not discharge");
        var expected = gen.store().writeItem(named, regs);
        var copy = (FuelGeneratorEntity) BlockEntity.loadStatic(pos, gen.getBlockState(), gen.saveWithFullMetadata(regs), regs);
        var saved = new ItemStack(block);
        saved.applyComponents(copy.collectComponents());
        h.assertTrue(ItemStack.matches(expected, saved) && copy.store().energy() == 123
                && copy.store().credit() == 10 * COAL - 160 && copy.store().stock().getCount() == 2,
                "partial burn or name changed on reload");

        var player = IntegratedKilnGameTests.actor(h, pos);
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        h.assertTrue(player.gameMode.destroyBlock(pos), "survival break failed");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1.5));
        h.assertTrue(drops.size() == 1 && ItemStack.matches(drops.getFirst().getItem(), expected),
                "mining lost the generator name or duplicated fuel " + drops);
        h.assertTrue(side.extractEnergy(1000, false) == 0 && !top.insertItem(0, new ItemStack(Items.COAL_BLOCK), false).isEmpty(),
                "a removed block still accepted fuel or exported power");
        var packed = drops.getFirst().getItem().copy();
        drops.getFirst().discard();
        var dest = pos.east(2);
        level.setBlockAndUpdate(dest.below(), Blocks.STONE.defaultBlockState());
        player.setPos(dest.getX() + .5, dest.getY(), dest.getZ() + 1.5);
        player.setItemInHand(InteractionHand.MAIN_HAND, packed);
        player.gameMode.useItemOn(player, level, packed, InteractionHand.MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(dest.below()).add(0, .5, 0), Direction.UP, dest.below(), false));
        var placed = (FuelGeneratorEntity) level.getBlockEntity(dest);
        var roundTrip = new ItemStack(block);
        roundTrip.applyComponents(placed.collectComponents());
        h.assertTrue(player.getMainHandItem().isEmpty() && ItemStack.matches(expected, roundTrip)
                && placed.store().generate() == 160 && placed.store().energy() == 283
                && placed.store().credit() == 10 * COAL - 320 && placed.store().stock().getCount() == 2,
                "relocation changed the item or spent a second block of coal");
        for (int i = 0; i < 4; i++) placed.store().generate();
        var movedSide = level.getCapability(Capabilities.EnergyStorage.BLOCK, dest, Direction.WEST);
        h.assertTrue(movedSide.extractEnergy(999, false) == 800 - 37 && movedSide.extractEnergy(1, false) == 0,
                "mining and placing a charged generator reset the current output allowance");
        h.succeed();
    }

    private static CraftingInput grid(IntegrationPlan plan, List<ItemStack> items) {
        return CraftingInput.of(plan.shape().getWidth(), plan.shape().getHeight(), items);
    }

    private static void refuse(GameTestHelper h, IntegrationPlan plan, List<ItemStack> items, int slot,
            ItemStack replacement, String reason) {
        var level = h.getLevel();
        var regs = level.registryAccess();
        var changed = new ArrayList<>(items);
        changed.set(slot, replacement);
        var before = changed.stream().map(ItemStack::copy).toList();
        var input = grid(plan, changed);
        h.assertTrue(plan.matches(input, level) && plan.blockers(Integer.MAX_VALUE, input, regs) != 0
                && plan.assemble(input, regs).isEmpty(), "unsafe compression accepted " + reason);
        for (int i = 0; i < before.size(); i++)
            h.assertTrue(ItemStack.matches(before.get(i), input.getItem(i)), reason + " changed part " + i);
    }

    @GameTest(template = "test_room", batch = BATCH, timeoutTicks = 40)
    public static void compressionPreservesFourBurnsOrRefusesTheWholePlan(GameTestHelper h) {
        var level = h.getLevel();
        var regs = level.registryAccess();
        var name = Component.literal("Reserve");
        var ids = List.of("concentrated_fuel_generator", "radiant_fuel_generator", "master_fuel_generator");
        for (int tier = 0; tier < ids.size(); tier++) {
            var key = Copperline.id("integration/" + ids.get(tier));
            var plan = (IntegrationPlan) level.getRecipeManager().byKey(key).orElseThrow().value();
            var items = new ArrayList<ItemStack>();
            var base = PowerContent.FUEL_GENERATORS.get(tier).get();
            long window = Math.floorDiv(level.getGameTime(), FeNetwork.STEP);
            int machines = 0, last = -1, energy = 0, credit = 0;
            for (var ingredient : plan.getIngredients()) {
                var item = ingredient.isEmpty() ? ItemStack.EMPTY : ingredient.getItems()[0].copy();
                if (item.is(base.asItem())) {
                    last = items.size();
                    if (++machines % 2 == 0) item.set(DataComponents.CUSTOM_NAME, name);
                    var store = new FuelGeneratorStore(tier);
                    store.insert(new ItemStack(Items.COAL_BLOCK, 17), false);
                    for (int i = 0; i < machines; i++) store.generate();
                    store.dispatch(machines == 1 ? window - 1 : window, machines, false);
                    energy += store.energy();
                    credit += store.credit();
                    item = store.writeItem(item, regs);
                }
                items.add(item);
            }
            var input = grid(plan, items);
            h.assertTrue(machines == 4 && plan.matches(input, level) && plan.blockers(Integer.MAX_VALUE, input, regs) == 0,
                    "valid four-generator plan blocked for " + key);
            var product = plan.assemble(input, regs);
            var result = FuelGeneratorStore.fromItem(product, regs);
            h.assertTrue(product.is(PowerContent.FUEL_GENERATORS.get(tier + 1).get().asItem()) && product.getCount() == 1
                    && name.equals(product.get(DataComponents.CUSTOM_NAME)) && result != null && result.energy() == energy
                    && result.credit() == credit && ItemStack.matches(result.stock(), new ItemStack(Items.COAL_BLOCK, 64))
                    && ItemStack.matches(product, plan.assemble(input, regs)), "compression lost a balance or name for " + key);
            for (int i = 0; i < 3; i++) result.generate();
            h.assertTrue(result.dispatch(window, Integer.MAX_VALUE, false) == result.rate() * FeNetwork.STEP - 9
                    && result.dispatch(window, 1, false) == 0, "compression refreshed or double-counted dispatch for " + key);

            var part = items.get(last);
            var renamed = part.copy();
            renamed.set(DataComponents.CUSTOM_NAME, Component.literal("Independent"));
            refuse(h, plan, items, last, renamed, "conflicting names");
            var mixed = new FuelGeneratorStore(tier);
            mixed.insert(new ItemStack(Items.CHARCOAL), false);
            refuse(h, plan, items, last, mixed.writeItem(part, regs), "mixed stock");
            var excess = FuelGeneratorStore.fromItem(part, regs);
            excess.insert(new ItemStack(Items.COAL_BLOCK), false);
            refuse(h, plan, items, last, excess.writeItem(part, regs), "65 unspent coal blocks");
            var corrupt = part.copy();
            var tag = part.get(FanModuleContent.CARGO.get()).copyTag();
            tag.putInt("StoredEnergy", excess.capacity() + 1);
            corrupt.set(FanModuleContent.CARGO.get(), CustomData.of(tag));
            refuse(h, plan, items, last, corrupt, "overcharged generator");
            var extra = part.copy();
            extra.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
            refuse(h, plan, items, last, extra, "unpreservable component");
        }
        h.succeed();
    }

    // Run alongside the longer heater trials. The only source is one physical coal through the top port.
    @GameTest(template = "test_room", batch = "electric_kiln_demand", timeoutTicks = 1670)
    public static void oneCoalThroughAConduitPaysSixStacksAndPartOfTheSeventh(GameTestHelper h) {
        var level = h.getLevel();
        var at = new BlockPos(5, 2, 3);
        h.setBlock(at, PowerContent.HEATER.get());
        var heater = (ElectricKilnHeaterEntity) h.getBlockEntity(at);
        var kiln = IntegratedKilnGameTests.kiln(h, at.above());
        kiln.setHeatMode(IntegratedKilnEntity.HeatMode.MECHANICAL_ONLY);
        KilnBatchGameTests.put(kiln, 0, new ItemStack(Items.SAND, 64));
        h.setBlock(at.west(), SolarThermalContent.CONDUIT.get());
        var gen = place(h, at.west(2), 0);
        var store = gen.store();
        var top = level.getCapability(Capabilities.ItemHandler.BLOCK, gen.getBlockPos(), Direction.UP);
        h.assertTrue(top.insertItem(0, new ItemStack(Items.COAL), false).isEmpty(), "burner refused a single coal");
        long start = level.getGameTime();
        long[] first = {0};
        h.onEachTick(() -> {
            long ticks = level.getGameTime() - start;
            if (ticks <= 0) return;
            int glass = kiln.countItem(Items.GLASS);
            int cycles = glass / 64;
            int paid = 64 * (cycles * KilnFanHeat.ticks() + kiln.fanProgress());
            h.assertTrue(glass % 64 == 0 && store.stock().isEmpty() && store.credit() == Math.max(0, COAL - 40 * ticks)
                    && store.credit() + store.energy() + heater.energy() + paid == COAL,
                    "coal balance failed at tick " + ticks + " with " + paid + " FE of kiln work");
            if (cycles == 1 && first[0] == 0) first[0] = ticks;
            if (kiln.countItem(Items.SAND) == 0) KilnBatchGameTests.put(kiln, 0, new ItemStack(Items.SAND, 64));
            if (ticks < 1640) return;
            h.assertTrue(store.empty() && heater.energy() == 0 && glass == 384 && kiln.countItem(Items.SAND) == 64
                    && kiln.fanProgress() == 82 && paid == COAL, "expected six stacks and 5,248 FE of held work");
            LOGGER.info("FUEL_GENERATOR_TRIAL supply=COAL_CONDUIT fuel=1 burnTicks=1600 observedTicks={} firstStackTicks={} "
                    + "cycleUnits={} stacks={} glass={} partialUnits={} partialFE={} paidFE={}",
                    ticks, first[0], KilnFanHeat.ticks(), cycles, glass, kiln.fanProgress(), 64 * kiln.fanProgress(), paid);
            h.succeed();
        });
    }
}
