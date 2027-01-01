package dev.zythis.coppermine;

import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.millstone.MillstoneBlockEntity;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Only the supply barrel receives items. Create, both Precision Funnels and the collection barrel do the rest. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopPortsGameTests {
    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 900)
    public static void automaticMillCollectsFlourAndKeepsAnySeeds(GameTestHelper h) {
        ship(h, VillageBlueprint.MILL_HOUSE, Direction.EAST, AllItems.WHEAT_FLOUR.get(), 1, 3, Items.WHEAT);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 900)
    public static void automaticPressWaitsForSheetBeforeExtraction(GameTestHelper h) {
        var shop = new PressClockworksGameTests.Shop(h, new BlockPos(12, 2, 12), Direction.NORTH);
        shop.grow(3);
        var level = h.getLevel();
        var shared = (BarrelBlockEntity) shop.at(2, 1, 2);
        var ticket = new net.minecraft.nbt.CompoundTag();
        var job = PressingHouseGameTests.job(level, shop.lot, 3, "copper_sheet");
        job.targets().forEach(t -> PressingHouseGameTests.configure(level, t));
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            h.assertTrue(WorkshopTrial.check(level, shop.lot, shop.plan, true).isEmpty(), "unverified sheet line");
            WorkshopTrial.arm(level, shop.lot, shop.plan, ticket);
            h.assertFalse(WorkshopTrial.remaining(level, shop.lot, shop.plan, ticket).isEmpty(), "credited idle line");
            shared.setItem(0, new ItemStack(Items.COPPER_INGOT));
        }).thenWaitUntil(() -> {
            h.assertTrue(shared.countItem(CopperlineGameTests.sheet()) == 1, "waiting for shared return");
            var issue = WorkshopTrial.remaining(level, shop.lot, shop.plan, ticket);
            h.assertTrue(issue.isEmpty(), issue);
        }).thenIdle(40).thenExecute(() -> {
            h.assertTrue(shared.countItem(CopperlineGameTests.sheet()) == 1 && shared.countItem(Items.COPPER_INGOT) == 0
                && VillageSchematics.completed(shop.press, "pressing") == 1
                && VillageSchematics.completed(shop.at(-1, 3, 2), "compacting") == 0, "wrong work or recycled output");
            WorkshopTrial.clear(level, shop.lot, shop.plan, ticket);
            var light = shop.lot.local(-1, 5, 0);
            level.removeBlock(light, false);
            h.assertFalse(shop.plan.ready(level, shop.lot), "missing bay light accepted");
            level.setBlockAndUpdate(light, Blocks.SHROOMLIGHT.defaultBlockState());
            level.setBlockAndUpdate(shop.lot.local(-2, 5, 0), Blocks.POLISHED_ANDESITE.defaultBlockState());
            h.assertTrue(shop.plan.ready(level, shop.lot), "local cornice refused");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 900)
    public static void automaticMixerDeliversThreeIngredientsAndCollectsBothDirt(GameTestHelper h) {
        ship(h, VillageBlueprint.MIX_HOUSE, Direction.WEST, Items.DIRT, 2, 2, Items.SAND, Items.GRAVEL, Items.CLAY_BALL);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 900)
    public static void automaticSawCollectsStrippedOakFromTheRearDepot(GameTestHelper h) {
        ship(h, VillageBlueprint.SAWMILL, Direction.SOUTH, Items.STRIPPED_OAK_LOG, 1, 1, Items.OAK_LOG);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 900)
    public static void automaticWashHouseCollectsTwoGrains(GameTestHelper h) {
        ship(h, VillageBlueprint.WASH_HOUSE, Direction.WEST, OreAssayMachineGameTests.grain("iron"), 2, 2,
            OreAssayMachineGameTests.fines("iron"));
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 900)
    public static void automaticBlastHouseFiresGlassBehindTheHood(GameTestHelper h) {
        ship(h, VillageBlueprint.BLAST_HOUSE, Direction.EAST, Items.GLASS, 1, 1, Items.SAND);
    }

    @GameTest(template = "works_lot", batch = "mill_upgrade", timeoutTicks = 900)
    public static void floorMillShipsThroughLoweredPorts(GameTestHelper h) {
        shipLayout(h, VillageBlueprint.MILL_HOUSE, Direction.WEST, true, AllItems.WHEAT_FLOUR.get(), 1, 3, Items.WHEAT);
    }

    private static void ship(GameTestHelper h, VillageBlueprint family, Direction facing, Item product,
                             int minimum, int maximum, Item... ingredients) {
        shipLayout(h, family, facing, false, product, minimum, maximum, ingredients);
    }

    static List<ConstructionPlan.Cell> fit(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan) {
        var level = h.getLevel();
        var cells = plan.plan().oriented(lot.forward()).stream()
            .sorted(Comparator.comparingInt(cell -> cell.offset().getY())).toList();
        for (var cell : cells) {
            var at = lot.ground().offset(cell.offset());
            h.assertTrue(lot.bounds().isInside(at), plan.family() + " escaped its original lot at " + at);
            if (!cell.sample().is(Blocks.WATER) && !cell.sample().isAir()) level.setBlockAndUpdate(at, cell.sample());
        }
        // Fill the sources after building all dams. Let the world supply each spill.
        for (var cell : cells) if (cell.symbol() == 'U')
            level.setBlockAndUpdate(lot.ground().offset(cell.offset()), cell.sample());
        return cells;
    }

    private static void shipLayout(GameTestHelper h, VillageBlueprint family, Direction facing, boolean floorMill,
                                   Item product, int minimum, int maximum, Item... ingredients) {
        var level = h.getLevel();
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(12, 1, 12)), facing, floorMill);
        var plan = WorkshopPlan.of(family, 3, "automatic", floorMill);
        var cells = fit(h, lot, plan);

        boolean saw = family == VillageBlueprint.SAWMILL;
        boolean wash = family == VillageBlueprint.WASH_HOUSE;
        boolean mix = family == VillageBlueprint.MIX_HOUSE;
        var input = WorkshopBays.input(family, floorMill);
        var output = WorkshopBays.output(family, floorMill);
        var inlet = mix || saw || wash ? null : port(h, input.at(lot));
        var outlet = mix || saw || wash ? null : port(h, output.at(lot));
        var supply = barrel(h, saw ? lot.local(1, 1, 0) : mix || wash ? lot.local(1, 1, 4) : inlet.getBlockPos().relative(inlet.output().getOpposite()));
        var collection = barrel(h, saw ? lot.local(1, 1, 5) : mix || wash ? lot.local(1, 1, 0) : outlet.getBlockPos().relative(outlet.output()));
        h.assertTrue(supply != collection && supply.isEmpty() && collection.isEmpty(), "barrel pair is not distinct and empty");
        if (saw) {
            SawmillOrdersGameTests.configureStrip(h, lot, plan);
            h.assertTrue(plan.proofs().size() == 1 && plan.proofs().getFirst().at(lot).equals(lot.local(1, 1, 2))
                && WorkshopShipment.selection(level, lot, plan).equals("log_strip"), "missing saw or shipment route");
        } else if (wash) {
            WashOrderGameTests.front(h, lot);
            h.assertTrue(plan.proofs().size() == 1 && plan.proofs().getFirst().at(lot).equals(lot.local(1, 1, 2))
                && WorkshopShipment.selection(level, lot, plan).equals("wash_fines"), "missing fan or wash shipment");
        } else if (mix) {
            MixingOrderGameTests.configure(h, lot, plan, "dirt");
            h.assertTrue(plan.proofs().size() == 1 && plan.proofs().getFirst().at(lot).equals(lot.local(1, 1, 2))
                && WorkshopShipment.selection(level, lot, plan).equals("dirt"), "missing Basin or shipment route");
        } else {
            h.assertTrue(plan.proofs().size() == 3 && plan.proofs().contains(input)
                && plan.proofs().contains(output), "missing production or funnel requirement");
            outlet.policy.ghosts[0] = new ItemStack(product);
            outlet.changed();
        }
        var machine = WorkshopPlan.anchor(lot, family);
        var ticket = new net.minecraft.nbt.CompoundTag();
        h.startSequence()
            .thenWaitUntil(() -> {
                h.assertTrue(plan.ready(level, lot), "incomplete automatic " + family + " facing " + facing);
                h.assertTrue(level.getBlockEntity(machine) instanceof KineticBlockEntity drive
                    && HydraulicCommission.running(drive), "waiting for the drive at " + machine);
                if (family == VillageBlueprint.WASH_HOUSE || family == VillageBlueprint.BLAST_HOUSE)
                    h.assertTrue(WorkshopFanDrive.safe(level, lot, family), "waiting for guarded airflow");
            })
            .thenExecute(() -> {
                String wait = WorkshopTrial.check(level, lot, plan, true);
                h.assertTrue(wait.isEmpty(), family + " cannot arm " + wait);
                WorkshopTrial.arm(level, lot, plan, ticket);
                h.assertFalse(WorkshopTrial.remaining(level, lot, plan, ticket).isEmpty(), "stale production counted");
                for (var proof : plan.proofs())
                    h.assertTrue(VillageSchematics.completed(level.getBlockEntity(proof.at(lot)), proof.activity()) == 0,
                        "idle machine earned " + proof.activity() + " credit");
                for (int i = 0; i < ingredients.length; i++) supply.setItem(i, new ItemStack(ingredients[i]));
            })
            .thenWaitUntil(() -> h.assertTrue(collection.countItem(product) >= minimum,
                family + " waiting for " + product + ", got " + collection.countItem(product)))
            // One item per pulse. Give bonus flour and any late unwanted transfers time to arrive.
            .thenIdle(40)
            .thenExecute(() -> {
                var remaining = WorkshopTrial.remaining(level, lot, plan, ticket);
                h.assertTrue(remaining.isEmpty(), family + " unverified " + remaining);
                WorkshopTrial.clear(level, lot, plan, ticket);
                h.assertTrue(supply.isEmpty() && (saw ? SawmillOrdersGameTests.idle(h, lot) : wash ? WashOrderGameTests.idle(h, lot)
                        : mix ? MixingOrderGameTests.idle(h, lot) : inlet.buffered() == 0 && outlet.buffered() == 0),
                    "uncollected stock at " + family);
                h.assertTrue(collection.countItem(product) >= minimum && collection.countItem(product) <= maximum,
                    "wrong yield at " + family);
                for (int slot = 0; slot < collection.getContainerSize(); slot++) {
                    var stack = collection.getItem(slot);
                    h.assertTrue(stack.isEmpty() || stack.is(product), "unfiltered delivery of " + stack);
                }
                if (level.getBlockEntity(machine) instanceof MillstoneBlockEntity mill) {
                    for (int slot = 0; slot < mill.outputInv.getSlots(); slot++) {
                        var stack = mill.outputInv.getStackInSlot(slot);
                        h.assertTrue(stack.isEmpty() || stack.is(Items.WHEAT_SEEDS), "mill retained " + stack);
                    }
                }
                for (var proof : plan.proofs())
                    h.assertTrue(VillageSchematics.completed(level.getBlockEntity(proof.at(lot)), proof.activity()) > 0,
                        family + " missing " + proof.activity() + " receipt at " + proof.at(lot));
                h.assertTrue(plan.ready(level, lot), "operation altered the automatic layout");
                var eave = lot.local(-1, 5, 0);
                var stair = level.getBlockState(eave);
                var pitch = net.minecraft.world.level.block.StairBlock.FACING;
                h.assertTrue(stair.getValue(pitch) == facing.getClockWise(), "roof rises away from the ridge");
                level.setBlockAndUpdate(eave, stair.setValue(pitch, facing.getCounterClockWise()));
                h.assertFalse(plan.ready(level, lot), "reversed stair accepted");
                var edge = cells.stream().filter(cell -> lot.ground().offset(cell.offset()).equals(eave)).findFirst().orElseThrow();
                level.setBlockAndUpdate(eave, edge.alternatives().getFirst().defaultBlockState());
                level.setBlockAndUpdate(lot.local(0, 5, 1), Blocks.GLOWSTONE.defaultBlockState());
                var infill = switch (family) {
                    case MIX_HOUSE, WASH_HOUSE -> Blocks.STONE_BRICKS;
                    case MILL_HOUSE, SAWMILL -> Blocks.OAK_PLANKS;
                    default -> Blocks.DEEPSLATE_TILES;
                };
                level.setBlockAndUpdate(lot.local(0, 5, 0), infill.defaultBlockState());
                h.assertTrue(plan.ready(level, lot), "solid roof, local infill or light refused");
                if (family == VillageBlueprint.BLAST_HOUSE) {
                    h.assertTrue(WorkshopFanDrive.safe(level, lot, family), "unprotected exhaust after delivery");
                    for (var pos : BlockPos.betweenClosed(lot.local(-2, 0, 0), lot.local(6, 8, 8))) {
                        if (level.getFluidState(pos).is(FluidTags.LAVA) || level.getBlockState(pos).is(BlockTags.FIRE))
                            h.fail("uncontained heat at " + pos);
                    }
                }
            }).thenSucceed();
    }

    private static PrecisionExtractorEntity port(GameTestHelper h, BlockPos pos) {
        var be = h.getLevel().getBlockEntity(pos);
        h.assertTrue(be instanceof PrecisionExtractorEntity, "missing funnel at " + pos);
        var funnel = (PrecisionExtractorEntity) be;
        h.assertTrue(funnel.getBlockState().is(PrecisionContent.FUNNEL.get()) && funnel.output().getAxis().isHorizontal()
            && funnel.policy.amount == 1 && funnel.isFactoryDefault(), "expected a new horizontal Precision Funnel at " + pos);
        return funnel;
    }

    private static BarrelBlockEntity barrel(GameTestHelper h, BlockPos pos) {
        var be = h.getLevel().getBlockEntity(pos);
        h.assertTrue(be instanceof BarrelBlockEntity, "funnel does not face the barrel at " + pos);
        return (BarrelBlockEntity) be;
    }
}
