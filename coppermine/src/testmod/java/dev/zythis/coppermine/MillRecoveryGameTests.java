package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Stop at the same paid charge on both sides. Count only metal available in the pickup containers. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MillRecoveryGameTests {
    private enum Feed { ROCK, HAND_PACK, FINES }
    // 18 is two complete packing recipes and an exact tick boundary on the cold 32x line.
    private static final int ROCKS = 18;
    private static final int SAMPLE = 256;
    private static final List<String> MIXED = List.of("iron", "copper", "zinc");

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 2000)
    public static void oreMillFromCobbleToNuggets(GameTestHelper h) { compare(h, false, Feed.ROCK); }

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 2000)
    public static void rollMillFromCobbleToNuggets(GameTestHelper h) { compare(h, true, Feed.ROCK); }

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 2000)
    public static void oreMillPacksItsOwnFines(GameTestHelper h) { compare(h, false, Feed.HAND_PACK); }

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 2000)
    public static void rollMillPacksItsOwnFines(GameTestHelper h) { compare(h, true, Feed.HAND_PACK); }

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 500)
    public static void oreMillAgainstDrawerPacking(GameTestHelper h) { compare(h, false, Feed.FINES); }

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 500)
    public static void rollMillAgainstDrawerPacking(GameTestHelper h) { compare(h, true, Feed.FINES); }

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 500)
    public static void oreMillHoldsCopperAndRecoversIron(GameTestHelper h) { interrupt(h, false); }

    @GameTest(template = "works_lot", batch = "mill_routes", timeoutTicks = 500)
    public static void rollMillHoldsClayAndRecoversCopper(GameTestHelper h) { interrupt(h, true); }

    private static void interrupt(GameTestHelper h, boolean rolls) {
        var level = h.getLevel();
        var shop = WorkshopBenchmarkGameTests.shop(h, VillageBlueprint.MILL_HOUSE, rolls ? "crusher" : "ore");
        var stock = (BarrelBlockEntity) level.getBlockEntity(shop.lot.local(5, 7, 5));
        var chute = (PrecisionExtractorEntity) level.getBlockEntity(shop.lot.local(5, 6, 5));
        level.setBlockAndUpdate(shop.lot.local(6, 12, 5), Blocks.REDSTONE_BLOCK.defaultBlockState());
        var metal = rolls ? "copper" : "iron";
        var keep = rolls ? item("coppermine:clay_dust") : fines("copper");
        var grain = item("coppermine:washed_" + metal + "_grain");
        var nugget = product(metal, false);
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            stock.setItem(0, new ItemStack(keep, 7));
            stock.setItem(1, new ItemStack(fines(metal), 4));
            for (int i = 0; i < 5; i++) shop.charge.setItem(i, new ItemStack(Items.DIRT, 64));
            shop.output.setItem(0, new ItemStack(nugget, 62));
            for (int i = 1; i < 27; i++) shop.output.setItem(i, new ItemStack(Items.DIRT, 64));
        }).thenIdle(24).thenExecute(() -> {
            h.assertTrue(stock.countItem(fines(metal)) == 4 && chute.buffered() == 0, "paused chute took stock");
            chute.policy.amount = 4;
            chute.policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
            chute.changed();
        }).thenWaitUntil(() -> h.assertTrue(VillageSchematics.completed(shop.washer, "washing") == 12,
            "waiting for four paid fines")).thenIdle(24).thenExecute(() -> {
            var head = shop.washer.itemPort(Direction.DOWN).getStackInSlot(0);
            h.assertTrue(head.is(grain) && head.getCount() == 12 && shop.kiln.countItem(grain) == 0,
                "full hopper lost grains");
            for (int i = 0; i < 5; i++)
                h.assertTrue(shop.charge.removeItem(i, 64).getCount() == 64, "hopper displaced stock");
        }).thenWaitUntil(() -> h.assertTrue(shop.kiln.countItem(grain) == 12, "charge failed to restart"))
        .thenIdle(24).thenExecute(() -> {
            h.assertTrue(shop.kiln.countItem(grain) == 12 && shop.output.countItem(nugget) == 62
                && VillageSchematics.completed(shop.kiln, "smelting") == 0, "fired without fuel");
            shop.fuel.setItem(0, new ItemStack(Items.CHARCOAL));
        }).thenWaitUntil(() -> h.assertTrue(shop.collection.countItem(nugget) == 10, "waiting for partial pickup"))
        .thenIdle(24).thenExecute(() -> {
            h.assertTrue(shop.collection.countItem(nugget) == 10 && shop.output.countItem(nugget) == 64,
                "full pickup lost stock");
            h.assertTrue(shop.output.removeItem(0, 10).getCount() == 10, "failed to make room");
        }).thenWaitUntil(() -> h.assertTrue(shop.output.countItem(nugget) == 64, "pickup failed to resume"))
        .thenIdle(24).thenExecute(() -> {
            shop.ready();
            h.assertTrue(stock.countItem(keep) == 7 && stock.countItem(fines(metal)) == 0 && chute.buffered() == 0
                && shop.charge.isEmpty() && shop.collection.isEmpty() && shop.kiln.countItem(nugget) == 0
                && shop.kiln.countItem(grain) == 0 && shop.output.countItem(nugget) == 64
                && shop.output.countItem(Items.DIRT) == 26 * 64 && shop.charcoal() == 0
                && VillageSchematics.completed(shop.washer, "washing") == 12
                && VillageSchematics.completed(shop.kiln, "smelting") == 12, "unbalanced recovery");
            LogUtils.getLogger().info("MILL_HOLD {} fines=4 retained=7 delivered=12 held=10 charcoal=1 left={}",
                shop.plan.branch(), shop.kiln.furnaceData(0));
        }).thenSucceed();
    }

    private static Item fines(String metal) { return item("coppermine:" + metal + "_fines"); }

    private static Item product(String metal, boolean packed) {
        String namespace = metal.equals("zinc") || !packed && metal.equals("copper") ? "create:" : "minecraft:";
        return item(namespace + metal + (packed ? "_ingot" : "_nugget"));
    }

    // Model the player's optional nine-cell craft. Pay from the actual Y7 catch, including the last fine.
    private static ItemStack pack(GameTestHelper h, BarrelBlockEntity stock, String metal) {
        var grid = new ArrayList<ItemStack>();
        for (int slot = 0; slot < stock.getContainerSize() && grid.size() < 9; slot++)
            while (grid.size() < 9 && stock.getItem(slot).is(fines(metal))) grid.add(stock.removeItem(slot, 1));
        var input = CraftingInput.of(3, 3, grid);
        var level = h.getLevel();
        var recipe = level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow();
        var pile = recipe.value().assemble(input, level.registryAccess());
        h.assertTrue(recipe.id().equals(Copperline.id("packing/" + metal + "_fines_pile"))
            && pile.is(item("coppermine:" + metal + "_fines_pile")) && pile.getCount() == 1
            && recipe.value().getRemainingItems(input).stream().allMatch(ItemStack::isEmpty), "changed packing bill");
        return pile;
    }

    private static String drawer(ProjectTableEntity table) {
        var counts = new TreeMap<String, Integer>();
        for (int i = ProjectTableEntity.GRID; i < ProjectTableEntity.GRID + table.drawerSlots(); i++) {
            var stack = table.drawerPreview(i);
            if (!stack.isEmpty()) counts.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                table.drawerCount(i), Integer::sum);
        }
        return counts.toString();
    }

    private static void compare(GameTestHelper h, boolean rolls, Feed feed) {
        var level = h.getLevel();
        var shop = WorkshopBenchmarkGameTests.shop(h, VillageBlueprint.MILL_HOUSE, rolls ? "crusher" : "ore");
        var lot = shop.lot;
        var drill = (CobbleCrucibleEntity) level.getBlockEntity(lot.local(5, 13, 5));
        var hopper = (HopperBlockEntity) level.getBlockEntity(lot.local(5, 12, 5));
        var stock = (BarrelBlockEntity) level.getBlockEntity(lot.local(5, 7, 5));
        var chute = (PrecisionExtractorEntity) level.getBlockEntity(lot.local(5, 6, 5));
        var brake = lot.local(6, 13, 5);
        var gate = lot.local(6, 12, 5);
        h.assertTrue(level.isEmptyBlock(brake) && level.isEmptyBlock(gate), "metering would displace the mill");
        level.setBlockAndUpdate(brake, Blocks.REDSTONE_BLOCK.defaultBlockState());
        boolean supplied = feed == Feed.FINES, packed = feed == Feed.HAND_PACK;
        if (supplied) level.setBlockAndUpdate(gate, Blocks.REDSTONE_BLOCK.defaultBlockState());
        chute.policy.amount = 64;
        if (!packed) chute.policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
        chute.changed();
        shop.loadFuel();

        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), 256);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.andesiteEnabled = false;
        plant.refiningEnabled = true;
        for (int core : new int[]{1, 2, 4, 8, 8, 8}) h.assertTrue(plant.fitCogCore(core), "missing core");
        var mesh = RefineryMesh.NETHERITE;
        h.assertTrue(plant.meshes.insertItem(mesh.ordinal() - 1, mesh.sample(), false).isEmpty(), "mesh refused");
        var table = plant.table();
        var metals = rolls ? MIXED : List.of("iron");
        var baseline = supplied ? metals : MIXED;
        int pieces = 3 * ROCKS / (packed ? 9 : 1);
        int target = pieces * metals.size();
        int control = 2 * ROCKS / 9;
        var waiting = new ArrayDeque<ItemStack>();

        class Run {
            long start, cut, dry, first, delivered, controlTick, firstWash, firstFire;
            int used, credit, atControl;
            long surplus, cleared;
            String atDelivery, atSample, sample;

            void start() {
                h.assertTrue(plant.driveMultiplier() == 32 && plant.activeMesh() == mesh && !plant.isOverStressed()
                    && drill.isPaused() && generated() == 0 && shop.charcoal() == 8 && shop.kiln.furnaceData(0) == 0,
                    "not a cold, full-drive start");
                level.setBlockAndUpdate(brake, Blocks.AIR.defaultBlockState());
                shop.ready();
                if (supplied) {
                    int slot = 0;
                    for (var metal : metals) {
                        var charge = new ItemStack(fines(metal), ROCKS);
                        stock.setItem(slot++, charge.copy());
                        h.assertTrue(table.depositDrawer(-1, charge, false).isEmpty(), "drawer refused fines");
                    }
                } else plant.control(1);
                start = h.getTick();
            }

            long generated() { return VillageSchematics.completed(drill, "quarry"); }
            long admitted() { return generated() - drill.totalCobble() - hopper.countItem(Items.COBBLESTONE); }
            int received() { return metals.stream().mapToInt(m -> shop.output.countItem(product(m, packed))).sum(); }

            // Iron can arrive before flint, or the last zinc ahead of a full stack of loose dust.
            boolean clearDryLine() {
                var column = (MillingColumnEntity) level.getBlockEntity(lot.local(5, 11, 5));
                var out = column.itemPort(Direction.DOWN);
                for (int i = 0; i < out.getSlots(); i++) if (!out.getStackInSlot(i).isEmpty()) return false;
                if (!((HopperBlockEntity) level.getBlockEntity(lot.local(5, 10, 5))).isEmpty()
                    || !((HopperBlockEntity) level.getBlockEntity(lot.local(5, 8, 5))).isEmpty()) return false;
                var middle = level.getBlockEntity(lot.local(5, 9, 5));
                return rolls ? ((RollCrusherEntity) middle).itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                    : ((BarrelBlockEntity) middle).isEmpty();
            }

            void observe() {
                long tick = h.getTick() - start;
                if (plant.cobbleEnabled && plant.sourceCharges() >= ROCKS) plant.control(1);
                if (!supplied && cut == 0 && admitted() >= ROCKS) {
                    level.setBlockAndUpdate(gate, Blocks.REDSTONE_BLOCK.defaultBlockState());
                    cut = tick;
                }
                if (packed && dry == 0 && metals.stream().allMatch(m -> stock.countItem(fines(m)) == ROCKS)) {
                    dry = tick;
                    for (var metal : metals)
                        for (int i = 0; i < ROCKS / 9; i++) waiting.add(pack(h, stock, metal));
                }
                // One manual offer per tick. Retry the same paid pile if the washer is busy.
                if (!waiting.isEmpty() && shop.washer.itemPort(Direction.UP)
                        .insertItem(0, waiting.getFirst(), false).isEmpty()) waiting.removeFirst();
                if (controlTick == 0 && baseline.stream().allMatch(m -> table.countItem(product(m, true)) == control)) {
                    controlTick = tick;
                    atControl = received();
                }
                if (tick == SAMPLE) {
                    var stockAtTick = new TreeMap<String, Integer>();
                    for (var metal : metals) stockAtTick.put(metal, shop.output.countItem(product(metal, packed)));
                    sample = stockAtTick.toString();
                    atSample = drawer(table);
                }
                if (firstWash == 0 && VillageSchematics.completed(shop.washer, "washing") > 0) firstWash = tick;
                if (firstFire == 0 && VillageSchematics.completed(shop.kiln, "smelting") > 0) firstFire = tick;
                if (first == 0 && received() > 0) first = tick;
                if (delivered == 0 && received() == target) {
                    delivered = tick;
                    used = 8 - shop.charcoal();
                    credit = shop.kiln.furnaceData(0);
                    atDelivery = drawer(table);
                    surplus = generated() - admitted();
                }
                if (delivered > 0 && cleared == 0 && clearDryLine()) cleared = tick;
                h.assertTrue(sample != null && controlTick > 0 && cleared > 0, feed + " " + shop.plan.branch() + " admitted "
                    + admitted() + ", refinery " + plant.sourceCharges() + ", received " + received() + "/" + target
                    + ", dry " + dry + ", first wash " + firstWash + ", first fire " + firstFire + ", clear " + cleared);
            }

            void take(Item goods, int count, boolean mill) {
                int left = count;
                if (mill) {
                    for (int slot = 0; slot < shop.output.getContainerSize(); slot++)
                        if (shop.output.getItem(slot).is(goods)) left -= shop.output.removeItem(slot, left).getCount();
                } else {
                    for (int i = ProjectTableEntity.GRID; i < ProjectTableEntity.GRID + table.drawerSlots(); i++)
                        if (table.drawerPreview(i).is(goods)) left -= table.withdrawDrawer(i, left, false).getCount();
                }
                h.assertTrue(left == 0, "not collectable " + goods);
            }

            void verify() {
                shop.ready();
                h.assertTrue(!hopper.getBlockState().getValue(HopperBlock.ENABLED)
                    && admitted() == (supplied ? 0 : ROCKS) && plant.sourceCharges() == admitted(), "unequal charges");
                if (!supplied) {
                    h.assertTrue(VillageSchematics.completed(level.getBlockEntity(lot.local(5, 11, 5)), "milling")
                        == ROCKS * (rolls ? 2 : 3), "wrong pass count");
                    if (rolls) h.assertTrue(VillageSchematics.completed(level.getBlockEntity(lot.local(5, 9, 5)), "crushing")
                        == ROCKS, "wrong roll count");
                    h.assertTrue(clearDryLine(), "uncollected dry products");
                    h.assertTrue(stock.countItem(rolls ? item("coppermine:clay_dust") : Items.FLINT) == ROCKS,
                        "missing guaranteed dry byproduct");
                }
                h.assertTrue(controlTick <= SAMPLE && shop.washer.tank().getFluidAmount() == 1000
                    && plant.water.getFluidAmount() == 1000 && plant.lava.getFluidAmount() == 1000, "check cutoff or fluid cost");
                int powder = shop.charge.countItem(Items.GUNPOWDER);
                h.assertTrue(firstWash > 0 && firstFire >= firstWash && first >= firstFire && delivered >= first
                    && VillageSchematics.completed(shop.washer, "washing") == target + powder
                    && VillageSchematics.completed(shop.kiln, "smelting") == target, "unaccounted products");
                h.assertTrue(waiting.isEmpty() && chute.buffered() == 0 && shop.collection.isEmpty()
                    && shop.washer.workingStack().isEmpty() && shop.washer.itemPort(Direction.DOWN).getStackInSlot(0).isEmpty()
                    && shop.washer.itemPort(Direction.UP).getStackInSlot(0).isEmpty(), "cargo still in flight");
                int burn = used * new ItemStack(Items.CHARCOAL).getBurnTime(RecipeType.SMELTING) - credit;
                h.assertTrue(burn >= target * 25 - 1 && burn <= target * 25 + delivered, "unpaid heat " + burn);
                for (var metal : baseline) {
                    h.assertTrue(table.countItem(fines(metal)) == 0 && table.countItem(product(metal, true)) == control,
                        "refinery remainder " + metal);
                    if (metals.contains(metal)) {
                        var goods = product(metal, packed);
                        h.assertTrue(stock.countItem(fines(metal)) == 0 && shop.output.countItem(goods) == pieces
                            && shop.kiln.countItem(goods) == 0, "wrong pickup " + metal);
                    }
                }
                for (var metal : baseline) take(product(metal, true), control, false);
                for (var metal : metals) take(product(metal, packed), pieces, true);
                h.assertTrue(shop.output.isEmpty() && baseline.stream().allMatch(m -> table.countItem(product(m, true)) == 0),
                    "duplicate stock after collection");
                LogUtils.getLogger().info("MILL_784 {} {} admitted={} cut={} extra_rock={} hand_pack={} wash={} fire={} "
                    + "first={} last={} clear={} pieces_each={} at_control={} control_tick={} su={} refinery_su={} "
                    + "charcoal={} burn={} left={} flint={} dust={} clay_ball={} clay_dust={} powder={} "
                    + "mill_at_{}={} drawer_at_{}={} drawer_at_last={}",
                    shop.plan.branch(), feed, admitted(), cut, surplus, dry, firstWash, firstFire, first,
                    delivered, cleared, pieces, atControl, controlTick, shop.stress(), Math.round(plant.networkLoad()), used, burn,
                    credit, stock.countItem(Items.FLINT), stock.countItem(item("coppermine:coal_dust")),
                    stock.countItem(Items.CLAY_BALL), stock.countItem(item("coppermine:clay_dust")), powder,
                    SAMPLE, sample, SAMPLE, atSample, atDelivery);
            }
        }
        var run = new Run();
        h.startSequence().thenWaitUntil(() -> h.assertTrue(Math.abs(plant.getSpeed()) == 256
                && plant.workshopHeat().isAtLeast(HeatLevel.KINDLED) && shop.kiln.countItem(Items.CHARCOAL) > 0
                && shop.plan.ready(level, lot) && MillTrial.powered((MillstoneBlockEntity) level.getBlockEntity(lot.local(1, 2, 2)), lot)
                && Math.abs(shop.washer.getSpeed()) == 256, "waiting for both drives and initial charcoal"))
            .thenExecute(run::start).thenWaitUntil(run::observe).thenIdle(80).thenExecute(run::verify).thenSucceed();
    }
}
