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
        var family = VillageBlueprint.MIX_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 1, 7)), Direction.SOUTH);
        var mixer = install(h, lot, family, VillageBlueprint.DEPOT.reward.get(), AllItems.BRASS_INGOT.get());
        h.startSequence().thenWaitUntil(() -> expectFitting(h, mixer, "")).thenExecute(() -> {
            mixer.in.policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            mixer.out.policy.redstone = ExtractionPolicy.Redstone.WITHOUT_SIGNAL;
            expectFitting(h, mixer, "Feed funnel is waiting for a redstone signal.");
            level.setBlockAndUpdate(mixer.out.getBlockPos().east(), Blocks.REDSTONE_TORCH.defaultBlockState());
            expectFitting(h, mixer, "Feed funnel is waiting for a redstone signal. Output funnel is paused by a redstone signal.");
            level.setBlockAndUpdate(mixer.in.getBlockPos().west(), Blocks.REDSTONE_TORCH.defaultBlockState());
            expectFitting(h, mixer, "Output funnel is paused by a redstone signal.");
            mixer.out.policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            expectFitting(h, mixer, "");

            mixer.in.policy.redstone = ExtractionPolicy.Redstone.WITHOUT_SIGNAL;
            var machine = (KineticBlockEntity) level.getBlockEntity(WorkshopPlan.anchor(lot, family));
            machine.setSpeed(0);
            h.assertTrue(mixer.plan.ready(level, lot), "power fixture broke the structure");
            expectFitting(h, mixer, "Restore the original automatic line and water power.");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 300)
    public static void fittingChecksPulseStateWithoutConsumingTheBatch(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.MIX_HOUSE;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 1, 7)), Direction.SOUTH);
        var mixer = install(h, lot, family, VillageBlueprint.DEPOT.reward.get(), AllItems.BRASS_INGOT.get());
        var torch = mixer.in.getBlockPos().west();
        h.startSequence().thenWaitUntil(() -> expectFitting(h, mixer, "")).thenExecute(() -> {
            mixer.in.policy.redstone = ExtractionPolicy.Redstone.ONE_BATCH_PER_PULSE;
            expectFitting(h, mixer, "Feed funnel is waiting for a pulse.");
            level.setBlockAndUpdate(torch, Blocks.REDSTONE_TORCH.defaultBlockState());
        }).thenIdle(3).thenExecute(() -> level.removeBlock(torch, false)).thenIdle(2).thenExecute(() -> {
            // Empty supply leaves a pending pulse even after the signal falls.
            mixer.out.policy.redstone = ExtractionPolicy.Redstone.ONE_BATCH_PER_PULSE;
            expectFitting(h, mixer, "Output funnel is waiting for a pulse.");
            mixer.out.buffer.add(new ItemStack(AllItems.BRASS_INGOT.get()));
            expectFitting(h, mixer, "");
            h.assertTrue(!level.hasNeighborSignal(mixer.in.getBlockPos()) && mixer.in.buffered() == 0
                    && mixer.in.saveWithFullMetadata(level.registryAccess()).getBoolean("Pulse")
                    && mixer.out.buffered() == 1, "fitting consumed the pending pulse or reserved sheet");
            mixer.out.buffer.clear();
            level.removeBlock(mixer.in.getBlockPos(), false);
            expectFitting(h, mixer, "Restore the original automatic line and water power.");
        }).thenSucceed();
    }

    private static MillUpgrade.Choice offer(ServerPlayer player, BlockPos at, int action) {
        var view = MillUpgrade.open(player, at);
        return new MillUpgrade.Choice(view.getUUID(action == MillUpgrade.FIT_PAIR ? "Fitting" : "Token"), action);
    }

    @GameTest(template = "works_lot", batch = "workshop_tiers", timeoutTicks = 1200)
    public static void sawmillFitsTheNextPairAndBothNeighborsKeepShipping(GameTestHelper h) {
        var level = h.getLevel();
        var family = VillageBlueprint.SAWMILL;
        var lot = WorkshopLot.of(family, h.absolutePos(new BlockPos(9, 1, 7)), Direction.SOUTH);
        var saw = install(h, lot, family, VillageBlueprint.DEPOT.reward.get(), Items.STRIPPED_OAK_LOG);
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
        Line[] second = new Line[1];
        h.startSequence().thenWaitUntil(() ->
            h.assertTrue(WorkshopTrial.check(level, lot, saw.plan, true).isEmpty(), "waiting for the saw"))
        .thenExecute(() -> {
            var view = MillUpgrade.open(player, at);
            h.assertFalse(view.hasUUID("Fitting"), "unproven pair offered a fitting");
            h.assertFalse(MillUpgrade.choose(player, new MillUpgrade.Choice(view.getUUID("Token"), MillUpgrade.FIT_PAIR)),
                "unproven shop fitted a pair");
            h.assertTrue(MillUpgrade.choose(player, offer(player, at, -1)), "could not open guide");
            h.assertTrue(MillUpgrade.open(player, at).getBoolean("Ready"), "working saw not recognized");
            WorkshopTrial.arm(level, lot, saw.plan, VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY));
            saw.supply.setItem(0, new ItemStack(Items.OAK_LOG));
        }).thenWaitUntil(() -> h.assertTrue(saw.goods.countItem(Items.STRIPPED_OAK_LOG) == 1, "waiting for first log"))
        .thenExecute(() -> {
            h.assertTrue(WorkshopTrial.remaining(level, lot, saw.plan,
                VillageCommissions.ledger(player).getCompound(MillUpgrade.KEY)).isEmpty(), "missing saw delivery");
            h.assertTrue(MillUpgrade.choose(player, offer(player, at, 21)), "saw failed to commission");
            var paused = offer(player, at, MillUpgrade.FIT_PAIR);
            saw.in.policy.redstone = ExtractionPolicy.Redstone.WITH_SIGNAL;
            h.assertFalse(MillUpgrade.choose(player, paused), "paused port took payment");
            saw.in.policy.redstone = ExtractionPolicy.Redstone.ALWAYS;
            var filters = saw.out.policy.save(level.registryAccess());
            var fitting = offer(player, at, MillUpgrade.FIT_PAIR);
            h.assertTrue(MillUpgrade.choose(player, fitting), "working saw refused fitting");
            h.assertFalse(MillUpgrade.choose(player, fitting), "duplicate confirmation charged twice");
            h.assertTrue(inventory.getItem(9).getCount() == 2 && inventory.getItem(10).getCount() == 2
                    && inventory.getItem(11).getCount() == 2 && inventory.countItem(PrecisionContent.FUNNEL_ITEM.get()) == 2
                    && filters.equals(saw.out.policy.save(level.registryAccess()))
                    && saw.goods.countItem(Items.STRIPPED_OAK_LOG) == 1, "altered payment, filter or stock");
            var pair = inventory.items.stream().filter(s -> s.is(PrecisionContent.FUNNEL_ITEM.get())).findFirst().orElseThrow();
            second[0] = install(h, WorkshopLot.of(VillageBlueprint.MIX_HOUSE, lot.ground().east(9), Direction.SOUTH),
                VillageBlueprint.MIX_HOUSE, pair, Items.DIRT);
            saw.supply.setItem(0, new ItemStack(Items.OAK_LOG));
            second[0].supply.setItem(0, new ItemStack(Items.SAND));
            second[0].supply.setItem(1, new ItemStack(Items.GRAVEL));
            second[0].supply.setItem(2, new ItemStack(Items.CLAY_BALL));
        }).thenWaitUntil(() -> h.assertTrue(saw.goods.countItem(Items.STRIPPED_OAK_LOG) == 2
                && second[0].goods.countItem(Items.DIRT) == 2, "waiting for both workshops"))
        .thenExecute(() -> {
            h.assertTrue(saw.in == level.getBlockEntity(saw.in.getBlockPos()) && saw.out == level.getBlockEntity(saw.out.getBlockPos())
                    && WorkshopTrial.fittingIssue(level, lot, family).isEmpty()
                    && second[0].plan.ready(level, second[0].lot) && inventory.countItem(PrecisionContent.FUNNEL_ITEM.get()) == 0,
                "a neighbor borrowed or displaced the first pair");
        }).thenSucceed();
    }
}
