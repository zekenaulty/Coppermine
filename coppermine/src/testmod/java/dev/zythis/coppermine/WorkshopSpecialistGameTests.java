package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

import com.simibubi.create.AllBlocks;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopSpecialistGameTests {
    @GameTest(template = "works_lot", batch = "workshop_tiers")
    public static void islandBillCountsActualAlternativesAndTheFirstFunnelPair(GameTestHelper h) {
        var family = VillageBlueprint.PRESS_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(12, 1, 11)), Direction.WEST);
        var player = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var anchor = WorkshopPlan.anchor(lot, family);
        h.getLevel().setBlockAndUpdate(anchor, VillageBlueprint.sample('H', false)
            .rotate(VillageSchematics.rotation(lot.forward())));
        UUID id = UUID.randomUUID();
        var project = new CompoundTag();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(player, family, project, "");
        var record = VillageCommissions.Villages.in(h.getLevel()).workshop(id);
        record.putInt("Stage", 2);
        record.putString("Branch", "water");
        var first = MillUpgrade.open(player, anchor);
        var cells = first.getList("Cells", Tag.TAG_COMPOUND);
        var counts = new HashMap<String,Integer>();
        for (int i = 0; i < cells.size(); i++) {
            var c = cells.getCompound(i);
            if (c.contains("LocalKey"))
                h.assertTrue(c.getList("Alternatives", Tag.TAG_STRING).contains(c.get("LocalKey")), "unbuildable alternative");
            counts.merge(c.getString(c.contains("LocalKey") ? "LocalKey" : "ItemKey"), 1, Integer::sum);
        }
        h.assertTrue(counts.getOrDefault(Blocks.DEEPSLATE_BRICKS.getDescriptionId(), 0) == 6
            && counts.getOrDefault(Blocks.GLOWSTONE.getDescriptionId(), 0) == 2
            && counts.getOrDefault(Blocks.GLASS.getDescriptionId(), 0) == 6
            && counts.getOrDefault(Blocks.BARREL.getDescriptionId(), 0) == 4
            && counts.getOrDefault(SolarThermalContent.CONDUIT.get().getDescriptionId(), 0) == 7,
            "twin gable bill " + counts);
        var pair = VillageBlueprint.DEPOT.reward.get();
        h.assertTrue(VillageCommissions.parcelLabel(pair).startsWith("2 × "), "offer hides second funnel");
        h.assertTrue(pair.is(PrecisionContent.FUNNEL_ITEM.get()) && pair.getCount() == 2, "depot must supply a complete pair");
        var bench = first.getCompound("Bench");
        h.assertTrue(bench.getBoolean("ReadOnly") && !bench.hasUUID("Token")
            && bench.getList("Cells", Tag.TAG_COMPOUND).size() == WorkshopClockmaker.plan().cells().size(),
            "missing independent bench preview");
        record.putInt("Stage", 5);
        record.putString("Branch", "forge");
        h.assertFalse(MillUpgrade.choose(player, new MillUpgrade.Choice(first.getUUID("Token"), -1)), "stale plan reopened");
        var inspection = MillUpgrade.open(player, anchor);
        h.assertTrue(inspection.getBoolean("ReadOnly") && !inspection.hasUUID("Token")
            && !inspection.getBoolean("Working") && inspection.contains("Bench"), "missing maintenance view");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers")
    public static void recoveryRespectsTheRecipeAndLeavesByproductsAlone(GameTestHelper h) {
        var grain = new ItemStack(item("coppermine:washed_iron_grain"), 2);
        var chance = new com.simibubi.create.content.processing.recipe.ProcessingOutput(grain, 0.5f);
        h.assertFalse(WorkshopSpecialists.standardRoll(List.of(chance), Copperline.id("washed_iron_grain")),
            "a lucky roll earned guaranteed recovery");
        h.assertTrue(WorkshopSpecialists.matchesSmelt(grain, new ItemStack(Items.IRON_NUGGET))
                && !WorkshopSpecialists.matchesSmelt(grain, new ItemStack(Items.IRON_INGOT))
                && !WorkshopSpecialists.matchesSmelt(grain, new ItemStack(Items.GOLD_NUGGET)),
            "replacement smelt borrowed a bulk charge");
        for (String metal : List.of("iron", "copper", "zinc", "tin", "gold"))
            for (String suffix : List.of("", "_pile")) {
                var charge = new ItemStack(item("coppermine:" + metal + "_fines" + suffix), 64);
                var output = new ItemStack(item("coppermine:washed_" + metal + "_grain" + suffix), 64);
                var powder = new ItemStack(Items.GUNPOWDER, 3);
                var extra = WorkshopSpecialists.recovery(h.getLevel(), charge, List.of(output, powder, output.copy()));
                h.assertTrue(extra.is(output.getItem()) && extra.getCount() == 64 && powder.getCount() == 3
                    && charge.getCount() == 64 && output.getCount() == 64, "wrong recovery " + metal);
                h.assertTrue(WorkshopSpecialists.recovery(h.getLevel(), charge, List.of(output)).isEmpty()
                    && WorkshopSpecialists.recovery(h.getLevel(), output, List.of(output, output)).isEmpty(), "unexpected recipe bonus");
            }
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 400)
    public static void aRemoteShaftMustActuallyTurnAndKeepTheSafetyHood(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, VillageBlueprint.BLAST_HOUSE, "smeltery");
        var level = h.getLevel();
        var socket = shop.lot.local(0, 5, 6);
        var supply = shop.lot.local(0, 5, 5);
        var hood = shop.lot.local(1, 2, 2);
        var guard = level.getBlockState(hood);
        var drive = level.getBlockState(socket);
        var shaft = AllBlocks.SHAFT.getDefaultState();
        java.util.function.Supplier<CompoundTag> socketRow = () -> WaterMillPlan.survey(level, shop.lot, shop.plan)
            .stream().map(CompoundTag.class::cast)
            .filter(c -> c.getInt("X") == 0 && c.getInt("Y") == 5 && c.getInt("Z") == 6).findFirst().orElseThrow();
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            level.setBlockAndUpdate(socket, Blocks.AIR.defaultBlockState());
            var missing = socketRow.get();
            h.assertTrue("add".equals(missing.getString("State"))
                    && drive.getBlock().getDescriptionId().equals(missing.getString("ItemKey")),
                "a missing drive was omitted from the bill");
            level.setBlockAndUpdate(socket, shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
            h.assertFalse(shop.plan.ready(level, shop.lot), "sideways shaft accepted");
            var sideways = socketRow.get();
            h.assertTrue("blocked".equals(sideways.getString("State")) && !sideways.contains("Item")
                    && !sideways.contains("ItemKey") && !sideways.contains("LocalKey"),
                "the guide billed a new mill for a misaligned shaft");
            level.setBlockAndUpdate(socket, shaft.setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            h.assertTrue("keep".equals(socketRow.get().getString("State")), "aligned shaft still marked for repair");
            h.assertTrue(WorkshopSpecialists.blastLot(shop.kiln) != null, "lost the safety socket with power off");
        }).thenIdle(8).thenExecute(() -> {
            h.assertTrue(shop.plan.ready(level, shop.lot) && !WorkshopSpecialists.active(shop.kiln),
                "an idle shaft counted as a mill or the plan rejected the coupling");
            // Turn toward the street to keep the ladder behind the socket clear.
            level.setBlockAndUpdate(socket, AllBlocks.GEARBOX.getDefaultState().setValue(BlockStateProperties.AXIS, Direction.Axis.Y));
            level.setBlockAndUpdate(supply, drive.setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z));
        }).thenWaitUntil(shop::ready).thenExecute(() -> {
            h.assertTrue(WorkshopSpecialists.active(shop.washer), "external power not recognized");
            level.setBlockAndUpdate(hood, Blocks.AIR.defaultBlockState());
            h.assertFalse(WorkshopSpecialists.active(shop.washer) || WorkshopSpecialists.active(shop.kiln),
                "unsafe tower received specialist credit");
            level.setBlockAndUpdate(hood, guard);
            shop.record.putInt("Stage", 4);
            h.assertFalse(WorkshopSpecialists.active(shop.washer), "unearned specialty");
            shop.record.putInt("Stage", 5);
        }).thenWaitUntil(shop::ready).thenSucceed();
    }
}
