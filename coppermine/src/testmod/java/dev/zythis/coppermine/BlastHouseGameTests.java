package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.content.kinetics.fan.EncasedFanBlockEntity;
import com.simibubi.create.content.logistics.depot.DepotBlockEntity;
import java.util.HashMap;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.BeforeBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BlastHouseGameTests {
    static WorkshopBenchmarkGameTests.Shop smeltery(GameTestHelper h) {
        return WorkshopBenchmarkGameTests.shop(h, VillageBlueprint.BLAST_HOUSE, "smeltery");
    }

    static ItemStack stock(String name, int count) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(Copperline.id(name)).orElseThrow(), count);
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 400)
    public static void blastChargesOnlyCompleteRecipesAndFreeSpace(GameTestHelper h) {
        var s = smeltery(h);
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            var pile = stock("washed_iron_grain_pile", 63);
            int last = IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE, s.kiln.capacity() - 1);
            for (int i = 0; i < s.kiln.capacity() - 1; i++)
                s.kiln.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.INTAKE, i), new ItemStack(Items.SAND, 64));
            s.kiln.setItem(last, pile.copy());
            s.charge.setItem(0, stock("washed_iron_grain", 20));
            s.charge.setItem(1, stock("washed_copper_grain", 18));
            h.assertTrue(BlastHouse.pack(h.getLevel(), s.charge, s.kiln) && s.kiln.getItem(last).getCount() == 64
                    && s.charge.getItem(0).getCount() == 11, "charged more than the one available pile");
            h.assertTrue(BlastHouse.pack(h.getLevel(), s.charge, s.kiln) && s.charge.getItem(0).getCount() == 11
                    && s.charge.getItem(1).getCount() == 18, "full bay spent or bypassed the head grain");
            s.kiln.removeItem(last, 1);
            h.assertTrue(BlastHouse.pack(h.getLevel(), s.charge, s.kiln) && s.charge.getItem(0).getCount() == 2
                    && s.kiln.countItem(pile.getItem()) == 64 && s.kiln.furnaceData(0) == 0, "retry lost stock or fired");
            h.assertFalse(BlastHouse.pack(h.getLevel(), s.charge, s.kiln), "loose remainder skipped for later metal");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 400)
    public static void blastChecksEachMetalAndLeavesOtherJobsIntact(GameTestHelper h) {
        var s = smeltery(h);
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            for (String metal : new String[]{"iron", "gold", "copper", "zinc", "tin"}) {
                String grain = "washed_" + metal + "_grain";
                s.charge.setItem(0, stock(grain, 63));
                h.assertTrue(BlastHouse.pack(h.getLevel(), s.charge, s.kiln) && s.charge.getItem(0).isEmpty()
                        && s.kiln.countItem(stock(grain + "_pile", 1).getItem()) == 7, "wrong recipe for " + metal);
            }
            var marked = stock("washed_iron_grain", 9);
            marked.set(DataComponents.CUSTOM_NAME, Component.literal("Keep"));
            for (var other : new ItemStack[]{marked, stock("washed_iron_grain_pile", 9), stock("iron_fines", 9),
                    stock("washed_iron_grain", 8), new ItemStack(Items.SAND, 9)}) {
                s.charge.setItem(0, other.copy());
                h.assertTrue(!BlastHouse.pack(h.getLevel(), s.charge, s.kiln)
                        && ItemStack.matches(other, s.charge.getItem(0)), "changed other job " + other);
            }
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "blast_firing", timeoutTicks = 500)
    public static void blastReadsGuardsBeforeCachedAirflowAndRestarts(GameTestHelper h) {
        var s = smeltery(h);
        var l = h.getLevel();
        var wheel = s.lot.local(5, 2, 5);
        var drive = l.getBlockState(wheel);
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            h.assertFalse(BlastHouse.hold(l, s.lot), "intact line stopped");
            for (var guard : new BlockPos[]{s.lot.local(1, 2, 2), s.lot.local(0, 1, 2),
                    s.lot.local(2, 1, 2)}) {
                var state = l.getBlockState(guard);
                l.removeBlock(guard, false);
                h.assertTrue(BlastHouse.hold(l, s.lot), "missing guard ignored at " + guard);
                l.setBlockAndUpdate(guard, state);
            }
        }).thenWaitUntil(s::ready).thenExecute(() -> {
            l.removeBlock(wheel, false);
            h.assertTrue(BlastHouse.hold(l, s.lot), "wheel loss not detected");
        }).thenIdle(12).thenExecute(() -> l.setBlockAndUpdate(wheel, drive))
            .thenWaitUntil(s::ready).thenExecute(() -> {
                h.assertFalse(BlastHouse.hold(l, s.lot), "wheel failed to restart");
                var stop = s.kiln.getBlockPos().relative(s.lot.forward());
                h.assertTrue(l.isEmptyBlock(stop), "no room for the cutoff");
                l.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
                h.assertTrue(BlastHouse.hold(l, s.lot), "powered kiln still enabled");
                l.removeBlock(stop, false);
                h.assertFalse(BlastHouse.hold(l, s.lot), "cutoff stayed latched");
            }).thenSucceed();
    }

    // GameTestServer disables spread. Scope this change to the one containment trial.
    private static boolean previousSpread;

    @BeforeBatch(batch = "blast_firing_safety")
    public static void enableSpread(ServerLevel level) {
        var rule = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        previousSpread = rule.get();
        rule.set(true, level.getServer());
    }

    @AfterBatch(batch = "blast_firing_safety")
    public static void restoreSpread(ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(previousSpread, level.getServer());
    }

    @GameTest(template = "works_lot", batch = "blast_firing_safety", timeoutTicks = 900)
    public static void blastKeepsTheManualLineGuardedThroughShutdownAndDismantling(GameTestHelper h) {
        var s = smeltery(h);
        var level = h.getLevel();
        var lot = s.lot;
        var fan = (EncasedFanBlockEntity) level.getBlockEntity(lot.local(3, 1, 2));
        var depot = (DepotBlockEntity) level.getBlockEntity(lot.local(1, 1, 2));
        var outlet = (PrecisionExtractorEntity) level.getBlockEntity(lot.local(1, 1, 1));
        outlet.policy.ghosts[0] = new ItemStack(Items.GLASS);
        outlet.changed();
        var supply = (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, 4));
        var glass = (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, 0));
        var outside = lot.local(-2, 1, 2);
        var above = lot.local(2, 8, 2);
        for (var at : new BlockPos[]{outside, above}) {
            h.assertTrue(level.isEmptyBlock(at), "timber would replace a fitting");
            level.setBlockAndUpdate(at, Blocks.OAK_PLANKS.defaultBlockState());
        }
        Runnable inspection = () -> {
            h.assertTrue(level.getBlockState(outside).is(Blocks.OAK_PLANKS)
                    && level.getBlockState(above).is(Blocks.OAK_PLANKS), "damaged timber");
            for (var pos : BlockPos.betweenClosed(lot.local(-2, 0, 0), lot.local(6, 8, 8)))
                if (level.getBlockState(pos).is(BlockTags.FIRE) || level.getFluidState(pos).is(FluidTags.LAVA))
                    h.fail("open heat at " + pos);
        };
        h.startSequence().thenWaitUntil(s::ready).thenExecute(() -> {
            h.assertTrue(level.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK), "fire spread disabled");
            inspection.run();
            var draft = fan.getAirCurrent().bounds;
            h.assertTrue(draft.intersects(new AABB(depot.getBlockPos())) && !draft.intersects(new AABB(outside))
                    && !draft.intersects(new AABB(lot.local(2, 1, 1))) && !draft.intersects(new AABB(above)),
                "draft missed the depot or entered the service approach");
            supply.setItem(0, new ItemStack(Items.SAND));
        }).thenWaitUntil(() -> h.assertTrue(glass.countItem(Items.GLASS) == 1 && supply.isEmpty()
                && VillageSchematics.completed(depot, "blasting") == 1, "original fan did not blast"))
            .thenExecute(() -> {
                inspection.run();
                level.removeBlock(lot.local(5, 2, 5), false);
            }).thenWaitUntil(() -> h.assertTrue(fan.getSpeed() == 0 && BlastHouse.hold(level, lot), "drive still hot"))
            .thenExecute(() -> {
                level.removeBlock(lot.local(2, 1, 2), false);
                level.removeBlock(lot.local(1, 2, 2), false);
                level.removeBlock(lot.local(0, 1, 2), false);
            }).thenIdle(30).thenExecute(inspection).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "blast_firing")
    public static void blastBillsRetainTheFrontLineAndEveryPaidBay(GameTestHelper h) {
        var family = VillageBlueprint.BLAST_HOUSE;
        var kept = new HashMap<BlockPos, ConstructionPlan.Cell>();
        for (int stage = 1; stage <= 5; stage++) {
            var plan = stage == 1 ? ConstructionPlan.preset(family.name(), false, false)
                : WorkshopPlan.of(family, stage, stage == 2 ? "water" : stage == 3 ? "automatic" : "smeltery").plan();
            var added = new TreeMap<String, Integer>();
            var next = new HashMap<BlockPos, ConstructionPlan.Cell>();
            for (var c : plan.cells()) {
                if (c.clearance() || c.symbol() == 'f') continue;
                var old = kept.remove(c.offset());
                if (old != null && old.sample().equals(c.sample())) {
                    next.put(c.offset(), c);
                    continue;
                }
                h.assertTrue(old == null || old.symbol() == 'X', "unexpected replacement at " + c.offset());
                added.merge(BuiltInRegistries.BLOCK.getKey(c.sample().getBlock()).getPath(), 1, Integer::sum);
                next.put(c.offset(), c);
            }
            h.assertTrue(kept.isEmpty(), "omitted an existing fitting " + kept.keySet());
            LogUtils.getLogger().info("BLAST TRIAL tier={} additional={}", stage, added);
            kept = next;
        }
        h.succeed();
    }
}
