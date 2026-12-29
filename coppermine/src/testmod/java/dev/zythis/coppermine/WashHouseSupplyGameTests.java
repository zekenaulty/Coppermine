package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import java.util.HashMap;
import java.util.List;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WashHouseSupplyGameTests {
    private static final VillageBlueprint WASH = VillageBlueprint.WASH_HOUSE;

    @GameTest(template = "test_room", batch = "wash_house")
    public static void incrementalWashHousePartsKeepTheOriginalMachines(GameTestHelper h) {
        var prior = new HashMap<BlockPos, Block>();
        int stage = 0;
        for (var branch : List.of("manual", "water", "automatic", "assay", "assay")) {
            stage++;
            var plan = stage == 1 ? ConstructionPlan.preset(WASH.name(), false, false)
                : WorkshopPlan.of(WASH, stage, branch).plan();
            var now = new HashMap<BlockPos, Block>();
            var bill = new TreeMap<String, Integer>();
            for (var cell : plan.cells()) {
                if (cell.clearance() || cell.symbol() == 'f') continue;
                Block part = cell.sample().getBlock();
                now.put(cell.offset(), part);
                if (part != prior.get(cell.offset())) bill.merge(BuiltInRegistries.BLOCK.getKey(part).getPath(), 1, Integer::sum);
            }
            for (var entry : prior.entrySet()) {
                if (stage == 2 && AllBlocks.HAND_CRANK.get() == entry.getValue()) continue;
                h.assertTrue(now.get(entry.getKey()) == entry.getValue(), "displaced " + entry + " at tier " + stage);
            }
            if (stage == 3) h.assertTrue(bill.getOrDefault("precision_funnel", 0) == 2, "expected two new ports");
            LogUtils.getLogger().info("ASSAY_BILL tier={} new={}", stage, bill);
            prior = now;
        }
        h.succeed();
    }

    private static ItemStack craft(GameTestHelper h, int width, ItemStack... items) {
        var input = CraftingInput.of(width, items.length / width, List.of(items));
        var level = h.getLevel();
        return level.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, level).orElseThrow().value()
            .assemble(input, level.registryAccess());
    }

    @GameTest(template = "works_lot", batch = "wash_house", timeoutTicks = 600)
    public static void secondFunnelPairWhileTheFirstStillDelivers(GameTestHelper h) {
        var shop = WorkshopBenchmarkGameTests.shop(h, WASH, "assay");
        var level = h.getLevel();
        var input = (PrecisionExtractorEntity) level.getBlockEntity(WorkshopBays.input(WASH).at(shop.lot));
        var exit = (PrecisionExtractorEntity) level.getBlockEntity(WorkshopBays.output(WASH).at(shop.lot));
        var supply = (BarrelBlockEntity) level.getBlockEntity(input.getBlockPos().relative(input.output().getOpposite()));
        var output = (BarrelBlockEntity) level.getBlockEntity(exit.getBlockPos().relative(exit.output()));
        var grain = OreAssayMachineGameTests.grain("iron");
        exit.policy.ghosts[0] = new ItemStack(grain);
        exit.changed();
        h.startSequence().thenWaitUntil(shop::ready).thenExecute(() -> {
            supply.setItem(0, new ItemStack(OreAssayMachineGameTests.fines("iron")));
        }).thenWaitUntil(() -> h.assertTrue(supply.isEmpty(), "original input not feeding")).thenExecute(() -> {
            var reward = VillageBlueprint.DEPOT.reward.get();
            h.assertTrue(reward.is(PrecisionContent.FUNNEL.get().asItem()) && reward.getCount() == 2, "changed depot credit");
            var tubes = AllItems.ELECTRON_TUBE.asStack(5);
            var brass = craft(h, 1, tubes.split(1), AllItems.BRASS_INGOT.asStack(), new ItemStack(Items.DRIED_KELP));
            h.assertTrue(brass.is(AllBlocks.BRASS_FUNNEL.get().asItem()) && brass.getCount() == 2, "brass pair recipe");
            for (int i = 0; i < 2; i++) {
                var fitted = craft(h, 3, ItemStack.EMPTY, brass.split(1), ItemStack.EMPTY,
                    tubes.split(1), AllItems.BRASS_SHEET.asStack(), tubes.split(1),
                    ItemStack.EMPTY, new ItemStack(Items.COMPARATOR), ItemStack.EMPTY);
                h.assertTrue(fitted.is(reward.getItem()) && fitted.getCount() == 1, "precision fitting recipe");
            }
            h.assertTrue(brass.isEmpty() && tubes.isEmpty(), "wrong cost on second pair");
        }).thenWaitUntil(() -> h.assertTrue(output.countItem(grain) == 2, "original funnel pair did not deliver"))
            .thenExecute(() -> {
                shop.ready();
                h.assertTrue(level.getBlockEntity(input.getBlockPos()) == input && level.getBlockEntity(exit.getBlockPos()) == exit,
                    "original funnels replaced");
            }).thenSucceed();
    }
}
