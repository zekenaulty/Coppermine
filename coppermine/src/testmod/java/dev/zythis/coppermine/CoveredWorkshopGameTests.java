package dev.zythis.coppermine;

import static dev.zythis.coppermine.SolarThermalContent.CONDUIT;
import static dev.zythis.coppermine.SolarThermalContent.HEARTHS;
import static dev.zythis.coppermine.SolarThermalContent.PANELS;
import static dev.zythis.coppermine.SolarThermalContent.SOLAR_RECEIVER;
import static dev.zythis.coppermine.VillageBlueprint.MIX_HOUSE;
import static dev.zythis.coppermine.VillageBlueprint.PRESS_HOUSE;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.waterwheel.WaterWheelBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class CoveredWorkshopGameTests {
    @GameTest(template = "works_lot", batch = "construction_workshops")
    public static void coveredWorkshopOnlyCreditsMatchingArchitecture(GameTestHelper h) {
        var level = h.getLevel();
        var ground = h.absolutePos(new BlockPos(11, 2, 12));
        level.setBlockAndUpdate(ground, CONDUIT.get().defaultBlockState());
        var pipe = (CopperlineConduitEntity) level.getBlockEntity(ground);
        // Compare each cell's rule at the same real conduit, independently of a complete installation.
        for (var family : VillageBlueprint.values()) {
            if (!family.reservesLot()) continue;
            for (var facing : Direction.Plane.HORIZONTAL) {
                var starter = family.cells(ground.above(), facing);
                pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
                for (var c : starter) if ("FZT".indexOf(c.symbol()) >= 0)
                    h.assertTrue(VillageBlueprint.matches(level, new VillageBlueprint.Cell(ground, c.symbol(),
                        c.rotation(), c.architectural())), "commission missed masonry " + family);
                var floors = starter.stream().filter(c -> c.symbol() == 'F')
                    .map(c -> c.pos().subtract(ground)).toList();
                var drawings = new ArrayList<List<ConstructionPlan.Cell>>();
                for (boolean floorMill : family == VillageBlueprint.MILL_HOUSE ? List.of(false, true) : List.of(false)) {
                    var lot = WorkshopLot.of(family, ground, facing, floorMill);
                    drawings.add(ConstructionPlan.preset(family.name(), false, false, floorMill).oriented(facing));
                    if (!family.workshop()) continue; // The separate Crushing House has only a starter.
                    for (int tier = 2; tier <= 5; tier++) {
                        String path = tier == 2 ? "water" : tier == 3 ? "automatic" : WorkshopPlan.specialty(family);
                        drawings.add(WorkshopPlan.of(family, tier, path, floorMill).oriented(lot));
                        if (family == VillageBlueprint.MILL_HOUSE && tier >= 4)
                            drawings.add(WorkshopPlan.of(family, tier, "crusher", floorMill).oriented(lot));
                    }
                }
                for (var cells : drawings) {
                    long kept = cells.stream().filter(c -> floors.contains(c.offset()) && c.symbol() == 'F'
                        && c.matches(level, ground)).count();
                    h.assertTrue(kept == floors.size(), family + " kept " + kept + "/" + floors.size() + " floors");
                    for (var c : cells) {
                        if ("ZTb".indexOf(c.symbol()) >= 0) h.assertTrue(c.matches(level, ground), "support " + c);
                        else if (c.clearance() || c.drive() != null || "PQVMHIKXGUfSENJ~%@:".indexOf(c.symbol()) >= 0)
                            h.assertFalse(c.matches(level, ground), "masqueraded as " + c.label(false));
                    }
                    var roof = cells.stream().filter(c -> c.symbol() == 'R').findFirst().orElseThrow();
                    pipe.setFacade(Blocks.OAK_PLANKS.defaultBlockState());
                    h.assertTrue(roof.matches(level, ground), "plank cover");
                    pipe.setFacade(Blocks.OAK_SLAB.defaultBlockState());
                    h.assertFalse(roof.matches(level, ground), "partial cover became roof");
                    pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
                    h.assertFalse(roof.matches(level, ground), "floor masonry became roof");
                }
                if (!family.workshop()) continue;
                var lot = WorkshopLot.of(family, ground, facing);
                var front = WorkshopPlan.of(family, 3, "automatic").oriented(lot);
                var pier = front.stream().filter(c -> ground.offset(c.offset()).equals(lot.local(family == PRESS_HOUSE ? -2 : -1, 1, 0)))
                    .findFirst().orElseThrow();
                h.assertTrue(pier.matches(level, ground), "street pier");
                pipe.setFacade(Blocks.COBBLESTONE.defaultBlockState());
                h.assertFalse(pier.matches(level, ground), "pier admitted a floor alternative");
                var light = front.stream().filter(c -> c.sample().is(Blocks.SHROOMLIGHT)).findFirst().orElseThrow();
                pipe.setFacade(light.sample());
                h.assertFalse(light.matches(level, ground), "cover supplied light");
            }
        }
        pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
        h.assertFalse(VillageBlueprint.matches(level, VillageBlueprint.WALK.cells(ground.above(), Direction.SOUTH)
            .getFirst()), "widened unrelated starter");
        for (var c : WorkshopClockmaker.plan().cells())
            h.assertTrue(c.matches(level, ground) == (c.symbol() == 'b' || c.sample().is(Blocks.STONE_BRICKS)
                || c.sample().is(CONDUIT.get())),
                "wrong bench role " + c);
        var floor = ConstructionPlan.preset("SAWMILL", false, false).cells().getFirst();
        pipe.setFacade(Blocks.GLASS.defaultBlockState());
        h.assertFalse(floor.matches(level, ground), "transparent cover became floor");
        var base = WaterMillPlan.target().cells().stream().filter(c -> c.symbol() == 'b').findFirst().orElseThrow();
        for (var material : List.of(Blocks.STONE, Blocks.DIRT, Blocks.COBBLESTONE)) {
            level.setBlockAndUpdate(ground, material.defaultBlockState());
            h.assertTrue(base.matches(level, ground), "lost ordinary bank " + material);
        }
        level.setBlockAndUpdate(ground, Blocks.BARREL.defaultBlockState());
        h.assertFalse(base.matches(level, ground), "unrelated block entity became bank");
        level.setBlockAndUpdate(ground, SolarThermalContent.REMOTE.get().defaultBlockState());
        var other = (CopperlineConduitEntity) level.getBlockEntity(ground);
        other.setFacade(Blocks.OAK_PLANKS.defaultBlockState());
        h.assertTrue(floor.matches(level, ground), "covered remote variant");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "solar_tier_day", timeoutTicks = 260)
    public static void coveredWorkshopAllPanelAndHearthTiersAndBottomFeed(GameTestHelper h) {
        var level = h.getLevel();
        level.setDayTime(6000L);
        level.setWeatherParameters(6000, 0, false, false);
        var sockets = List.of(MIX_HOUSE, PRESS_HOUSE).stream()
            .map(f -> ConstructionPlan.preset(f.name(), false, false).cells().stream()
                .filter(c -> c.symbol() == 'Z').findFirst().orElseThrow()).toList();
        var sources = new ArrayList<BlockPos>();
        for (int tier = 0; tier < PANELS.size(); tier++) {
            int z = 4 + 6 * tier;
            var receiver = h.absolutePos(new BlockPos(7, 3, z));
            var hearth = h.absolutePos(new BlockPos(16, 3, z));
            sources.add(receiver);
            sources.add(hearth);
            level.setBlockAndUpdate(hearth, HEARTHS.get(tier).get().defaultBlockState());
            level.setBlockAndUpdate(receiver, SOLAR_RECEIVER.get().defaultBlockState());
            cover(h, receiver.west());
            // 9 base, 3 concentrated, 1 radiant or 1 master in direct sunlight.
            int panels = tier == 0 ? 9 : tier == 1 ? 3 : 1;
            for (int i = 0; i < panels; i++)
                panel(h, receiver.west(2 + i / 3).south(i % 3), tier);
        }
        var bottom = h.absolutePos(new BlockPos(19, 4, 14));
        sources.add(bottom);
        level.setBlockAndUpdate(bottom, SOLAR_RECEIVER.get().defaultBlockState());
        cover(h, bottom.below());
        panel(h, bottom.below().east(), 2);
        for (var pos : sources) level.setBlockAndUpdate(pos.above(), AllBlocks.BASIN.getDefaultState());
        h.succeedWhen(() -> {
            for (var pos : sources) {
                for (var socket : sockets) h.assertTrue(socket.matches(level, pos), "rejected heater at " + pos);
                h.assertTrue(level.getBlockEntity(pos) instanceof KilnHeatProvider r && r.suppliesHeat(),
                    "waiting for heat at " + pos + " " + level.getBlockState(pos));
            }
        });
    }

    @GameTest(template = "works_lot", batch = "construction_workshops", timeoutTicks = 280)
    public static void coveredWorkshopRaceKeepsItsWaterAndCarriesItems(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.MILL_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(12, 3, 10)), Direction.SOUTH);
        var plan = WorkshopPlan.of(family, 2, "water");
        var channel = plan.oriented(lot).stream().filter(c -> c.symbol() == 'b').toList();
        h.assertTrue(channel.size() == 8, "two bases and six banks");
        for (var c : plan.oriented(lot)) {
            var at = lot.ground().offset(c.offset());
            if (c.symbol() == 'b') cover(h, at);
            else if (!c.clearance() && c.symbol() != 'U' && c.symbol() != 'f') level.setBlockAndUpdate(at, c.sample());
        }
        var src = lot.local(0, 0, 5);
        var dst = lot.local(3, 0, 5);
        level.setBlockAndUpdate(src, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(dst, Blocks.BARREL.defaultBlockState());
        var start = (Container) level.getBlockEntity(src);
        var end = (Container) level.getBlockEntity(dst);
        var left = (CopperlineConduitEntity) level.getBlockEntity(src.west());
        var right = (CopperlineConduitEntity) level.getBlockEntity(dst.east());
        var out = left.port(ConduitDomain.ITEM, Direction.EAST);
        ConduitTestEndpoint.stopAfterTest(h, left, Direction.EAST);
        out.extract = true;
        out.extractChannel = 6;
        var in = right.port(ConduitDomain.ITEM, Direction.WEST);
        in.insert = true;
        in.insertChannel = 6;
        left.portsChanged();
        right.portsChanged();
        start.setItem(0, new ItemStack(Items.FLINT, 3));
        // Place a single source. Leave the underside and perimeter open so a leak is observable.
        level.setBlockAndUpdate(lot.local(1, 1, 5), Blocks.WATER.defaultBlockState());
        h.startSequence().thenIdle(55).thenWaitUntil(() -> {
            h.assertTrue(start.isEmpty() && end.countItem(Items.FLINT) == 3, "missing transfer under the trough");
            h.assertTrue(level.getBlockEntity(lot.local(1, 2, 5)) instanceof WaterWheelBlockEntity wheel
                && wheel.getSpeed() != 0 && HydraulicCommission.waterDriven(wheel), "water drive stopped");
        }).thenExecute(() -> {
            int wet = 0;
            for (var pos : BlockPos.betweenClosed(lot.local(-1, -1, 3), lot.local(4, 1, 7)))
                if (!level.getFluidState(pos).isEmpty()) wet++;
            h.assertTrue(wet == 2 && level.getFluidState(lot.local(1, 1, 5)).isSource()
                && level.getFluidState(lot.local(2, 1, 5)).getAmount() == 7, "leaking race, wet cells " + wet);
            for (var c : channel) {
                var at = lot.ground().offset(c.offset());
                var real = level.getBlockState(at);
                h.assertTrue(real.isCollisionShapeFullBlock(level, at) && real.isFaceSturdy(level, at, Direction.UP)
                    && real.getFluidState().isEmpty(), "missing support " + at);
            }
            h.assertTrue(plan.ready(level, lot), "water contained but " + plan.issue(level, lot));
            var bank = lot.local(0, 1, 5);
            var pipe = (CopperlineConduitEntity) level.getBlockEntity(bank);
            pipe.setFacade(null);
            h.assertTrue(plan.issue(level, lot).contains(bank.toShortString()), "lost bare bank position");
            pipe.setFacade(Blocks.SAND.defaultBlockState());
            h.assertFalse(plan.ready(level, lot), "accepted falling bank material");
            pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
            h.assertTrue(plan.ready(level, lot) && level.getBlockEntity(bank) == pipe
                && out.extractChannel == 6 && in.insertChannel == 6, "lost run");
        }).thenSucceed();
    }


    @GameTest(template = "works_lot", batch = "construction_workshops", timeoutTicks = 260)
    public static void coveredWorkshopStopsContainTheFansAndCrusherWater(GameTestHelper h) {
        var level = h.getLevel();
        var families = List.of(VillageBlueprint.WASH_HOUSE, VillageBlueprint.BLAST_HOUSE, VillageBlueprint.WHEEL_HOUSE);
        var lots = new ArrayList<WorkshopLot>();
        for (var family : families) {
            int n = lots.size();
            var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(8 + 11 * (n % 2), 2, 3 + 12 * (n / 2))),
                Direction.SOUTH);
            lots.add(lot);
            var cells = family.workshop() ? WorkshopPlan.of(family, 2, "water").oriented(lot)
                : ConstructionPlan.preset(family.name(), false, false).cells();
            for (var c : cells) {
                var at = lot.ground().offset(c.offset());
                if (c.symbol() == 'T') cover(h, at);
                else if (!c.clearance() && !CrushingHouse.automatic(c.symbol()) && "Uf".indexOf(c.symbol()) < 0)
                    level.setBlockAndUpdate(at, c.sample());
            }
            for (var c : cells) if (c.symbol() == 'U')
                level.setBlockAndUpdate(lot.ground().offset(c.offset()), Blocks.WATER.defaultBlockState());
        }
        h.startSequence().thenIdle(40).thenWaitUntil(() -> {
            for (int i = 0; i < 2; i++) {
                var lot = lots.get(i);
                var family = families.get(i);
                h.assertTrue(WorkshopPlan.of(family, 2, "water").ready(level, lot)
                    && WorkshopFanDrive.safe(level, lot, family), "fan guard " + family);
            }
            var crusher = lots.getLast();
            for (var c : families.getLast().cells(crusher.ground().above(), crusher.forward()))
                h.assertTrue(VillageBlueprint.matches(level, c), "crusher " + c);
            h.assertTrue(level.getBlockEntity(crusher.drive(families.getLast())) instanceof WaterWheelBlockEntity wheel
                && HydraulicCommission.waterDriven(wheel), "crusher wheel stopped");
        }).thenExecute(() -> {
            var stop = lots.getFirst().local(0, 1, 2);
            ((CopperlineConduitEntity) level.getBlockEntity(stop)).setFacade(Blocks.COBBLESTONE.defaultBlockState());
            h.assertFalse(WorkshopFanDrive.safe(level, lots.getFirst(), families.getFirst()), "wrong stone at stop");
        }).thenSucceed();
    }


    @GameTest(template = "test_room", batch = "construction_workshops")
    public static void coveredWorkshopFloorKeepsMixedLivePorts(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var floor = ConstructionPlan.preset("SAWMILL", false, false).cells().getFirst();
        var supply = ConduitTestEndpoint.place(level, pos.west(), 1, 1);
        var sink = ConduitTestEndpoint.place(level, pos.east(), 1, 1);
        supply.tanks[0].setFluid(new FluidStack(Fluids.WATER, 1000));
        level.setBlockAndUpdate(pos.north(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos.south(), Blocks.REDSTONE_LAMP.defaultBlockState());
        cover(h, pos);
        var pipe = (CopperlineConduitEntity) level.getBlockEntity(pos);
        h.assertTrue(floor.matches(level, pos), "idle floor");
        var drain = pipe.port(ConduitDomain.FLUID, Direction.WEST);
        drain.extract = true;
        pipe.port(ConduitDomain.FLUID, Direction.EAST).insert = true;
        pipe.port(ConduitDomain.ENERGY, Direction.WEST).insert = false;
        pipe.port(ConduitDomain.ENERGY, Direction.EAST).insert = true;
        pipe.port(ConduitDomain.REDSTONE, Direction.NORTH).extract = true;
        pipe.port(ConduitDomain.REDSTONE, Direction.SOUTH).insert = true;
        pipe.portsChanged();
        ConduitRedstone.refresh(level, pos);
        ConduitTransfer.fluids(level, pipe, Direction.WEST, drain);
        int moved = sink.tanks[0].getFluidAmount();
        h.assertTrue(moved > 0 && moved + supply.tanks[0].getFluidAmount() == 1000, "fluid accounting");
        h.assertTrue(FeNetwork.push(level, pos, 20, false) == 20 && sink.energy.getEnergyStored() == 20, "energy accounting");
        h.assertTrue(pipe.emit(Direction.SOUTH) == 15 && floor.matches(level, pos), "powered floor");
        pipe.setFacade(null);
        h.assertFalse(floor.matches(level, pos), "bare bus");
        pipe.setFacade(Blocks.OAK_PLANKS.defaultBlockState());
        h.assertTrue(floor.matches(level, pos) && pipe.emit(Direction.SOUTH) == 15 && drain.extract
            && level.getBlockEntity(pos) == pipe, "cover swap changed bus");
        drain.extract = false;
        pipe.portsChanged();
        h.succeed();
    }


    private static void panel(GameTestHelper h, BlockPos pos, int tier) {
        h.getLevel().setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(pos, PANELS.get(tier).get().defaultBlockState());
        SolarTierGameTests.clearSky(h, pos);
    }

    private static void cover(GameTestHelper h, BlockPos pos) {
        h.getLevel().setBlockAndUpdate(pos, CONDUIT.get().defaultBlockState());
        ((CopperlineConduitEntity) h.getLevel().getBlockEntity(pos)).setFacade(Blocks.STONE_BRICKS.defaultBlockState());
    }
}
