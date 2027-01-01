package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import java.util.Comparator;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The first automation choice can supply another family, nine blocks away, without a teardown. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopStreetGameTests {
    record Line(WorkshopLot lot, WorkshopPlan plan, PrecisionExtractorEntity in, PrecisionExtractorEntity out,
                        BarrelBlockEntity supply, BarrelBlockEntity goods) {}

    // The independent Artisan supplier is a player-built pair of Precision Funnels.
    // Preserve its two real buffers and filters separately from the authored Sawmill routes.
    static Line manualSaw(GameTestHelper h, WorkshopLot lot, Item product) {
        var family = VillageBlueprint.SAWMILL;
        var level = h.getLevel();
        var plan = WorkshopPlan.of(family, 2, "water");
        var pair = VillageBlueprint.DEPOT.reward.get();
        for (var c : plan.plan().oriented(lot.forward()).stream()
                .sorted(Comparator.comparingInt(c -> c.symbol() == 'U' ? 100 : c.offset().getY())).toList()) {
            if (c.clearance() || c.sample().isAir() || c.sample().is(SolarThermalContent.CONDUIT.get())) continue;
            var at = lot.ground().offset(c.offset());
            if (!at.equals(lot.local(1, 3, 3))) level.setBlockAndUpdate(at, c.sample());
        }
        for (var pos : java.util.List.of(WorkshopBays.input(family), WorkshopBays.output(family))) {
            h.assertTrue(pair.is(PrecisionContent.FUNNEL_ITEM.get()), "missing paid saw port");
            pair.shrink(1);
            level.setBlockAndUpdate(pos.at(lot), PrecisionContent.FUNNEL.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.FACING, lot.forward()));
        }
        h.assertTrue(pair.isEmpty(), "unused saw port");
        return line(h, lot, family, plan, product);
    }

    static Line install(GameTestHelper h, WorkshopLot lot, VillageBlueprint family, ItemStack pair, Item product) {
        var level = h.getLevel();
        var plan = WorkshopPlan.of(family, 3, "automatic");
        var cells = plan.plan().oriented(lot.forward()).stream()
            .sorted(Comparator.comparingInt(c -> c.offset().getY())).toList();
        for (var c : cells) {
            if (c.clearance() || c.sample().isAir() || c.symbol() == 'U') continue;
            if (c.sample().is(PrecisionContent.FUNNEL.get())) {
                h.assertTrue(pair.is(PrecisionContent.FUNNEL_ITEM.get()), "missing paid port");
                pair.shrink(1);
            }
            level.setBlockAndUpdate(lot.ground().offset(c.offset()), c.sample());
        }
        h.assertTrue(pair.isEmpty(), "installation did not consume both ports");
        for (var c : cells) if (c.symbol() == 'U') level.setBlockAndUpdate(lot.ground().offset(c.offset()), c.sample());
        return line(h, lot, family, plan, product);
    }

    private static Line line(GameTestHelper h, WorkshopLot lot, VillageBlueprint family, WorkshopPlan plan, Item product) {
        var level = h.getLevel();
        var in = (PrecisionExtractorEntity) level.getBlockEntity(WorkshopBays.input(family).at(lot));
        var out = (PrecisionExtractorEntity) level.getBlockEntity(WorkshopBays.output(family).at(lot));
        out.policy.ghosts[0] = new ItemStack(product);
        out.changed();
        return new Line(lot, plan, in, out,
            (BarrelBlockEntity) level.getBlockEntity(in.getBlockPos().relative(in.output().getOpposite())),
            (BarrelBlockEntity) level.getBlockEntity(out.getBlockPos().relative(out.output())));
    }

    private static void expectFitting(GameTestHelper h, Line line, String expected) {
        String issue = WorkshopTrial.fittingIssue(h.getLevel(), line.lot, line.plan.family());
        h.assertTrue(issue.equals(expected), "wrong port feedback, expected [" + expected + "], got [" + issue + "]");
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 300)
    public static void fittingNamesTheStoppedPortsAndTheirSignalPolarity(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.BLAST_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 1, 7)), Direction.SOUTH);
        var blast = install(h, lot, family, VillageBlueprint.DEPOT.reward.get(), Items.GLASS);
        h.startSequence().thenWaitUntil(() -> expectFitting(h, blast, "")).thenExecute(() -> {
            blast.in.policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            blast.out.policy.redstone = ExtractionPolicy.Redstone.WITHOUT_SIGNAL;
            expectFitting(h, blast, "Feed funnel is waiting for a redstone signal.");
            level.setBlockAndUpdate(blast.out.getBlockPos().east(), Blocks.REDSTONE_TORCH.defaultBlockState());
            expectFitting(h, blast, "Feed funnel is waiting for a redstone signal. Output funnel is paused by a redstone signal.");
            level.setBlockAndUpdate(blast.in.getBlockPos().west(), Blocks.REDSTONE_TORCH.defaultBlockState());
            expectFitting(h, blast, "Output funnel is paused by a redstone signal.");
            blast.out.policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            expectFitting(h, blast, "");

            blast.in.policy.redstone = ExtractionPolicy.Redstone.WITHOUT_SIGNAL;
            var machine = (KineticBlockEntity) level.getBlockEntity(WorkshopPlan.anchor(lot, family));
            machine.setSpeed(0);
            h.assertTrue(blast.plan.ready(level, lot), "power fixture broke the structure");
            expectFitting(h, blast, "Restore the original automatic line and water power.");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 300)
    public static void fittingChecksPulseStateWithoutConsumingTheBatch(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.BLAST_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 1, 7)), Direction.SOUTH);
        var blast = install(h, lot, family, VillageBlueprint.DEPOT.reward.get(), Items.GLASS);
        var torch = blast.in.getBlockPos().west();
        h.startSequence().thenWaitUntil(() -> expectFitting(h, blast, "")).thenExecute(() -> {
            blast.in.policy.redstone = ExtractionPolicy.Redstone.ONE_BATCH_PER_PULSE;
            expectFitting(h, blast, "Feed funnel is waiting for a pulse.");
            level.setBlockAndUpdate(torch, Blocks.REDSTONE_TORCH.defaultBlockState());
        }).thenIdle(3).thenExecute(() -> level.removeBlock(torch, false)).thenIdle(2).thenExecute(() -> {
            // Empty supply leaves a pending pulse even after the signal falls.
            blast.out.policy.redstone = ExtractionPolicy.Redstone.ONE_BATCH_PER_PULSE;
            expectFitting(h, blast, "Output funnel is waiting for a pulse.");
            blast.out.buffer.add(new ItemStack(Items.GLASS));
            expectFitting(h, blast, "");
            h.assertTrue(!level.hasNeighborSignal(blast.in.getBlockPos()) && blast.in.buffered() == 0
                    && blast.in.saveWithFullMetadata(level.registryAccess()).getBoolean("Pulse")
                    && blast.out.buffered() == 1, "fitting consumed the pending pulse or reserved glass");
            blast.out.buffer.clear();
            level.removeBlock(blast.in.getBlockPos(), false);
            expectFitting(h, blast, "Restore the original automatic line and water power.");
        }).thenSucceed();
    }

    private static MillUpgrade.Choice offer(ServerPlayer player, BlockPos at, int action) {
        var view = MillUpgrade.open(player, at);
        return new MillUpgrade.Choice(view.getUUID(action == MillUpgrade.FIT_PAIR ? "Fitting" : "Token"), action);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1200)
    public static void blastHouseFitsTheNextPairAndBothNeighborsKeepShipping(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.BLAST_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 1, 7)), Direction.SOUTH);
        var blast = install(h, lot, family, VillageBlueprint.DEPOT.reward.get(), Items.GLASS);
        var at = WorkshopPlan.anchor(lot, family);
        var player = IntegratedKilnGameTests.actor(h, lot.local(2, 1, 0));
        player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
        var project = new CompoundTag();
        UUID id = UUID.randomUUID();
        Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
        lot.record(player, family, project, "");
        var record = VillageCommissions.Villages.in(level).workshop(id);
        record.putInt("Stage", 2);
        record.putString("Branch", "water");
        var inventory = player.getInventory();
        inventory.setItem(9, new ItemStack(AllBlocks.BRASS_FUNNEL.get(), 4));
        inventory.setItem(10, new ItemStack(AllItems.BRASS_SHEET.get(), 4));
        inventory.setItem(11, new ItemStack(Items.COMPARATOR, 4));
        var second = new MixingHouseGameTests.Line(h, Direction.SOUTH, new BlockPos(18, 1, 7));
        h.startSequence().thenWaitUntil(() ->
            h.assertTrue(WorkshopTrial.check(level, lot, blast.plan, true).isEmpty(), "waiting for the blast"))
        .thenExecute(() -> {
            var view = MillUpgrade.open(player, at);
            h.assertFalse(view.hasUUID("Fitting"), "unproven pair offered a fitting");
            h.assertFalse(MillUpgrade.choose(player, new MillUpgrade.Choice(view.getUUID("Token"), MillUpgrade.FIT_PAIR)),
                "unproven shop fitted a pair");
            h.assertTrue(MillUpgrade.choose(player, offer(player, at, -1)), "could not open guide");
            h.assertTrue(MillUpgrade.open(player, at).getBoolean("Ready"), "working blast not recognized");
            WorkshopTrial.arm(level, lot, blast.plan, VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY));
            blast.supply.setItem(0, new ItemStack(Items.SAND));
        }).thenWaitUntil(() -> h.assertTrue(blast.goods.countItem(Items.GLASS) == 1, "waiting for first glass"))
        .thenExecute(() -> {
            h.assertTrue(WorkshopTrial.remaining(level, lot, blast.plan,
                VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY)).isEmpty(), "missing blast delivery");
            h.assertTrue(MillUpgrade.choose(player, offer(player, at, 21)), "blast failed to commission");
            var paused = offer(player, at, MillUpgrade.FIT_PAIR);
            blast.in.policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            h.assertFalse(MillUpgrade.choose(player, paused), "paused port took payment");
            blast.in.policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
            var filters = blast.out.policy.save(level.registryAccess());
            var fitting = offer(player, at, MillUpgrade.FIT_PAIR);
            h.assertTrue(MillUpgrade.choose(player, fitting), "working blast refused fitting");
            h.assertFalse(MillUpgrade.choose(player, fitting), "duplicate confirmation charged twice");
            h.assertTrue(inventory.getItem(9).getCount() == 2 && inventory.getItem(10).getCount() == 2
                    && inventory.getItem(11).getCount() == 2 && inventory.countItem(PrecisionContent.FUNNEL_ITEM.get()) == 2
                    && filters.equals(blast.out.policy.save(level.registryAccess()))
                    && blast.goods.countItem(Items.GLASS) == 1, "altered payment, filter or stock");
            var pair = inventory.items.stream().filter(s -> s.is(PrecisionContent.FUNNEL_ITEM.get())).findFirst().orElseThrow();
            second.grow(3);
            second.installPair(java.util.List.of(pair.split(1), pair.split(1)));
            MixingOrderGameTests.configure(h, second.lot, second.plan, "dirt");
            blast.supply.setItem(0, new ItemStack(Items.SAND));
            second.extra(true).setItem(0, new ItemStack(Items.SAND));
            second.extra(true).setItem(1, new ItemStack(Items.GRAVEL));
            second.extra(true).setItem(2, new ItemStack(Items.CLAY_BALL));
        }).thenWaitUntil(() -> h.assertTrue(blast.goods.countItem(Items.GLASS) == 2
                && second.extra(false).countItem(Items.DIRT) == 2, "waiting for both workshops"))
        .thenExecute(() -> {
            h.assertTrue(blast.in == level.getBlockEntity(blast.in.getBlockPos()) && blast.out == level.getBlockEntity(blast.out.getBlockPos())
                    && WorkshopTrial.fittingIssue(level, lot, family).isEmpty()
                    && second.plan.ready(level, second.lot) && inventory.countItem(PrecisionContent.FUNNEL_ITEM.get()) == 0,
                "a neighbor borrowed or displaced the first pair");
        }).thenSucceed();
    }
}
