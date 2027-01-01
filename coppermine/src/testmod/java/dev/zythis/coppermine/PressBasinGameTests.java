package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static dev.zythis.coppermine.VillageBlueprint.PRESS_HOUSE;
import static net.minecraft.world.item.Items.COBBLESTONE;
import static net.minecraft.world.item.Items.NETHERRACK;
import static net.minecraft.world.item.Items.REDSTONE;

import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PressBasinGameTests {
    @GameTest(template = "works_lot", batch = "workshop_basin", timeoutTicks = 1150)
    public static void frontDeliveryAndPaidRearCompactingNeedSeparateHeat(GameTestHelper h) {
        var level = h.getLevel();
        var shop = new PressClockworksGameTests.Shop(h, new BlockPos(12, 4, 12), Direction.SOUTH);
        shop.grow(3);
        var lot = shop.lot;
        var front = lot.local(-1, 0, 2);
        var hot = PressingHouseGameTests.job(level, lot, 3, "netherrack");
        hot.targets().forEach(target -> PressingHouseGameTests.configure(level, target));
        var supply = (BarrelBlockEntity) shop.at(-1, 1, 4);
        var goods = (BarrelBlockEntity) shop.at(-1, 1, 0);
        level.setBlockAndUpdate(front.below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(level.getBlockState(front).is(SolarThermalContent.HEARTH.get()), "III heater missing");
        var basin = (BasinBlockEntity) level.getBlockEntity(front.above());
        basin.getFilter().setFilter(new ItemStack(NETHERRACK));
        var heater = level.getBlockEntity(front);
        var coal = item("coppermine:coal_dust");
        var charge = List.of(new ItemStack(COBBLESTONE, 2), new ItemStack(REDSTONE), new ItemStack(coal));
        // Stage the two annexes on the installed shop. No jobs or demonstration credit are staged.
        var top = WorkshopPlan.of(PRESS_HOUSE, 5, "forge");
        for (var plan : List.of(WorkshopPlan.of(PRESS_HOUSE, 4, "forge"), top)) {
            for (var part : plan.oriented(lot).stream().sorted(Comparator.comparingInt(c -> c.offset().getY())).toList()) {
                var pos = lot.ground().offset(part.offset());
                if (part.symbol() == 'f' || part.matches(level, pos)) continue;
                h.assertTrue(level.isEmptyBlock(pos), "would displace " + pos);
                level.setBlockAndUpdate(pos, part.sample());
                if (level.getBlockEntity(pos) instanceof CompactWaterMillEntity motor)
                    h.assertTrue(motor.setSelectedRpm(64), "cannot drive annex");
            }
        }
        var project = new CompoundTag();
        UUID id = UUID.randomUUID();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0)), PRESS_HOUSE, project, "");
        var record = VillageCommissions.Villages.in(level).workshop(id);
        record.putString("Branch", top.branch());
        record.putInt("Stage", top.stage());
        var table = (ProjectTableEntity) level.getBlockEntity(lot.local(0, 1, 6));
        var rear = table.getBlockPos().below();
        var worker = (ProcessGolemEntity) level.getBlockEntity(lot.local(0, 1, 7));
        h.startSequence().thenWaitUntil(() -> {
            var issue = WorkshopTrial.check(level, lot, top, false);
            h.assertTrue(issue.isEmpty(), "Tier V · " + issue);
        }).thenExecute(() -> {
            h.assertTrue(heater == level.getBlockEntity(front) && basin == level.getBlockEntity(front.above())
                && WorkshopInstructions.basinHeat(level, lot, PRESS_HOUSE).contains("needs Kindled"), "cold front");
            for (int i = 0; i < charge.size(); i++) supply.setItem(i, charge.get(i).copy());
        }).thenWaitUntil(() -> {
            for (var stack : charge)
                h.assertTrue(OreAssayMachineGameTests.count(basin.getInputInventory(), stack.getItem()) == stack.getCount(),
                    "waiting for " + stack);
        }).thenIdle(150).thenExecute(() -> {
            h.assertTrue(goods.isEmpty() && basin.getOutputInventory().isEmpty(), "free result");
            level.removeBlock(front.below(), false);
        }).thenWaitUntil(() -> h.assertTrue(goods.countItem(NETHERRACK) == 2, "front delivery"))
          .thenExecute(() -> {
              for (var stack : charge)
                  h.assertTrue(table.depositDrawer(-1, stack.copy(), false).isEmpty(), "rear input");
              worker.select(new ItemStack(NETHERRACK), Copperline.id("compacting/netherrack"));
              worker.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK, 2));
          }).thenIdle(60).thenExecute(() -> {
              h.assertTrue(WorkshopHeat.at(level, front).isAtLeast(HeatLevel.KINDLED)
                  && level.isEmptyBlock(rear) && worker.status().contains("Needs Kindled heat")
                  && table.countItem(NETHERRACK) == 0, "front borrowed or wrong cue · " + worker.status());
              for (var stack : charge)
                  h.assertTrue(table.countItem(stack.getItem()) == stack.getCount(), "unpaid input changed");
              level.setBlockAndUpdate(rear, SolarThermalContent.HEARTH.get().defaultBlockState());
          }).thenWaitUntil(() -> h.assertTrue(worker.progress() > 0, "waiting for rear payment · " + worker.status()))
          .thenExecute(() -> level.setBlockAndUpdate(rear.below(), Blocks.REDSTONE_BLOCK.defaultBlockState()))
          .thenIdle(90).thenExecute(() -> {
              h.assertTrue(worker.status().contains("Restore Kindled heat") && worker.progress() > 0 && worker.batches() == 0
                  && table.countItem(NETHERRACK) == 0 && WorkshopHeat.at(level, front).isAtLeast(HeatLevel.KINDLED),
                  "paid heat loss · " + worker.status());
              for (var stack : charge) h.assertTrue(table.countItem(stack.getItem()) == 0, "refunded");
              level.removeBlock(rear.below(), false);
          }).thenWaitUntil(() -> h.assertTrue(table.countItem(NETHERRACK) == 2, "resume · " + worker.status()))
          .thenIdle(75).thenExecute(() -> {
              h.assertTrue(worker.batches() == 1 && table.countItem(NETHERRACK) == 2 && goods.countItem(NETHERRACK) == 2
                  && supply.isEmpty() && hot.targets().stream().noneMatch(target ->
                      ((CopperlineConduitEntity) level.getBlockEntity(target.pos())).hasPrecisionWork())
                  && basin.getInputInventory().isEmpty() && basin.getOutputInventory().isEmpty()
                  && WorkshopTrial.check(level, lot, top, false).isEmpty() && WorkshopSpecialists.active(worker),
                  "charge, delivery or building changed");
              com.mojang.logging.LogUtils.getLogger().info("SHOP907 V front 2, rear 2, paid hold 90 ticks, one rear batch");
              h.succeed();
          });
    }
}
