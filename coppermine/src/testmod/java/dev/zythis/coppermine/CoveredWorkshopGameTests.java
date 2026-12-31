package dev.zythis.coppermine;

import static dev.zythis.coppermine.SolarThermalContent.CONDUIT;
import static dev.zythis.coppermine.SolarThermalContent.HEARTHS;
import static dev.zythis.coppermine.SolarThermalContent.PANELS;
import static dev.zythis.coppermine.SolarThermalContent.SOLAR_RECEIVER;
import static dev.zythis.coppermine.VillageBlueprint.MIX_HOUSE;
import static dev.zythis.coppermine.VillageBlueprint.PRESS_HOUSE;

import com.simibubi.create.AllBlocks;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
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
        for (var family : List.of(PRESS_HOUSE, MIX_HOUSE)) {
            for (var facing : Direction.Plane.HORIZONTAL) {
                var lot = WorkshopLot.of(family, ground, facing);
                var starter = family.cells(ground.above(), facing);
                var corner = starter.getFirst();
                var floors = starter.stream().filter(c -> c.symbol() == 'F')
                    .map(c -> c.pos().subtract(ground)).toList();
                h.assertTrue(floors.size() == 15, "expected 15 ordinary floor positions");
                pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
                h.assertTrue(VillageBlueprint.matches(level, corner), "commission missed masonry");
                for (int tier = 1; tier <= 5; tier++) {
                    String path = switch (tier) {
                        case 1 -> "manual";
                        case 2 -> "water";
                        case 3 -> "automatic";
                        default -> WorkshopPlan.specialty(family);
                    };
                    var cells = tier == 1 ? ConstructionPlan.preset(family.name(), false, false).oriented(facing)
                        : WorkshopPlan.of(family, tier, path).oriented(lot);
                    var floor = cells.stream().filter(c -> c.offset().equals(BlockPos.ZERO)).findFirst().orElseThrow();
                    long kept = cells.stream().filter(c -> floors.contains(c.offset()) && c.symbol() == 'F'
                        && c.matches(level, ground)).count();
                    h.assertTrue(kept == floors.size(), family + " tier " + tier + " kept " + kept + " covered floors");
                    for (var c : cells) {
                        if (c.clearance() || c.drive() != null || "ZQVHIKXGUb".indexOf(c.symbol()) >= 0)
                            h.assertFalse(c.matches(level, ground), "masqueraded as " + c.label(false));
                    }
                    if (tier >= 3) {
                        var pier = cells.stream().filter(c -> ground.offset(c.offset()).equals(lot.local(-1, 1, 0)))
                            .findFirst().orElseThrow();
                        h.assertTrue(pier.matches(level, ground), "street pier");
                        pipe.setFacade(Blocks.COBBLESTONE.defaultBlockState());
                        h.assertFalse(pier.matches(level, ground), "pier admitted a floor alternative");
                    }
                    if (tier >= 4) {
                        var beam = cells.stream().filter(c -> ground.offset(c.offset()).equals(lot.local(-2, 5, 5)))
                            .findFirst().orElseThrow();
                        pipe.setFacade(beam.sample());
                        h.assertTrue(beam.matches(level, ground), "crew bay roof");
                        var light = cells.stream().filter(c -> c.sample().is(Blocks.SHROOMLIGHT)).findFirst().orElseThrow();
                        pipe.setFacade(light.sample());
                        h.assertFalse(light.matches(level, ground), "cover supplied light");
                    }
                    var roof = cells.stream().filter(c -> c.symbol() == 'R').findFirst().orElseThrow();
                    pipe.setFacade(Blocks.OAK_PLANKS.defaultBlockState());
                    h.assertTrue(roof.matches(level, ground) && floor.matches(level, ground), "plank cover");
                    pipe.setFacade(Blocks.GLASS.defaultBlockState());
                    h.assertFalse(floor.matches(level, ground), "transparent cover became floor");
                    pipe.setFacade(Blocks.OAK_SLAB.defaultBlockState());
                    h.assertFalse(roof.matches(level, ground), "partial cover became roof");
                    pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
                    h.assertFalse(roof.matches(level, ground), "floor masonry became roof");
                }
            }
        }
        h.assertFalse(VillageBlueprint.matches(level, VillageBlueprint.SAWMILL.cells(ground.above(), Direction.SOUTH)
            .getFirst()), "widened unrelated starter");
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
