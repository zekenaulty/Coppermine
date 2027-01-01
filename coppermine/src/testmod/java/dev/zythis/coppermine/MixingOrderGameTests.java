package dev.zythis.coppermine;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import dev.zythis.coppermine.BuildingSession.Action;
import dev.zythis.coppermine.MixingHouseGameTests.Line;
import dev.zythis.coppermine.WorkshopActions.Change;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Fixtures stage construction and stock. The service actions, water, transport and recipes run live. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MixingOrderGameTests {
    // Stage both independent endpoints for tests of machine work. The commissioning cases below
    // start from bare conduits and perform the two actual service actions instead.
    static void configure(GameTestHelper h, WorkshopLot lot, WorkshopPlan plan, String key) {
        var level = h.getLevel();
        var job = plan.routes().jobs().installed(level, lot, plan.stage()).stream()
            .filter(j -> j.key().equals(key)).findFirst().orElseThrow();
        for (var target : job.targets()) PressingHouseGameTests.configure(level, target);
        var selector = new WorkshopOrder(level, lot, plan.routes(), job);
        h.assertTrue(selector.fault.isEmpty() && selector.apply(), "Basin selector " + key);
    }

    static boolean idle(GameTestHelper h, WorkshopLot lot) {
        var at = h.getLevel().getBlockEntity(lot.local(1, 1, 3));
        return at instanceof CopperlineConduitEntity pipe && !pipe.port(ConduitDomain.ITEM, lot.forward()).precisionBusy();
    }

    static void commission(GameTestHelper h, ServerPlayer owner, java.util.UUID id) {
        var setup = WorkshopService.inspect(owner, id);
        h.assertTrue(setup != null && setup.unsafe().isEmpty(), "Mixing connections unavailable");
        for (int i = 0; i < setup.line.nodes.size(); i++) {
            if (setup.line.nodes.get(i).ready()) continue;
            var change = new Change(Action.PASTE, i);
            var reply = WorkshopActions.run(owner, setup, change, false);
            if (reply.preview() != null) {
                h.assertTrue(change.equals(reply.preview()) && !setup.order.change.isEmpty(), "unexpected overwrite");
                WorkshopActions.run(owner, WorkshopService.inspect(owner, id), change, true);
            }
            setup = WorkshopService.inspect(owner, id);
            h.assertTrue(setup != null && setup.line.nodes.get(i).ready(), reply.note());
        }
        h.assertTrue(setup.ready() && setup.trained(), "incomplete Mixing lesson");
    }

    private record Shop(Line line, ServerPlayer owner) {
        WorkshopSetup view() {
            var setup = WorkshopService.inspect(owner, line.id);
            line.h.assertTrue(setup != null, "Missing Mixing House service");
            return setup;
        }

        void change(Action action, int index) {
            var key = new Change(action, index);
            var review = WorkshopActions.run(owner, view(), key, false);
            line.h.assertTrue(key.equals(review.preview()), "Expected a preview for " + action + " · " + review.note());
            var receipt = WorkshopActions.run(owner, view(), key, true);
            line.h.assertTrue(receipt.preview() == null, receipt.note());
        }

        void teach() {
            var setup = view();
            line.h.assertTrue(setup.unsafe().isEmpty() && !setup.trained() && setup.line.nodes.size() == 2,
                "Mixing plan " + setup.unsafe());
            WorkshopCommission.supply(owner, setup, false);
            line.h.assertTrue(owner.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 1, "plan absent");
            change(Action.PASTE, 0);
            line.h.assertTrue(!view().ready() && view().line.nodes.getFirst().ready(), "one paste taught both ports");
            change(Action.PASTE, 1);
            line.h.assertTrue(view().ready() && view().trained() && owner.getInventory().countItem(
                VillageBoardContent.BLUEPRINT.get()) == 0, "incomplete line or unfiled plan");
        }
    }

    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 1500)
    public static void portionWaitsForClayThenRestartsAfterAnIdleBarrel(GameTestHelper h) {
        new MixingHouseSupplies(h).firstMixer();
        var line = new Line(h, Direction.WEST);
        line.grow(2);
        var shop = new Shop(line, line.register());
        var stock = line.barrel(true);
        var goods = line.barrel(false);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(shop.view().power.isEmpty(), shop.view().power))
            .thenExecute(() -> {
                shop.teach();
                stock.setItem(0, new ItemStack(Items.SAND, 4));
                stock.setItem(1, new ItemStack(Items.GRAVEL, 3));
                stock.setItem(2, new ItemStack(Items.CLAY, 6));
            }).thenIdle(100).thenExecute(() -> {
                h.assertTrue(line.basin.isEmpty() && goods.isEmpty() && WorkshopLink.total(stock) == 13,
                    "an incomplete portion left the barrel");
                var setup = shop.view();
                var bill = MixingOrderGuide.bill(line.lot, setup.job);
                h.assertTrue(bill.contains("1 × Sand") && bill.contains("1 × Gravel") && bill.contains("1 × Clay Ball")
                    && bill.contains("2 × Dirt") && bill.contains(line.barrel(true).getBlockPos().toShortString())
                    && setup.line.shortage(setup.job).contains("1 × Clay Ball"), "wrong cold bill " + bill);
                stock.setItem(3, new ItemStack(Items.CLAY_BALL, 2));
            }).thenWaitUntil(() -> h.assertTrue(goods.countItem(Items.DIRT) == 4, "waiting for two cold portions"))
            .thenIdle(100).thenExecute(() -> {
                h.assertTrue(line.basin.isEmpty() && stock.countItem(Items.SAND) == 2 && stock.countItem(Items.GRAVEL) == 1
                    && stock.countItem(Items.CLAY) == 6 && WorkshopLink.total(stock) == 9, "excess stock leaked");
                stock.setItem(3, new ItemStack(Items.CLAY_BALL));
            }).thenWaitUntil(() -> h.assertTrue(goods.countItem(Items.DIRT) == 6, "refill failed"))
            .thenIdle(60).thenExecute(() -> {
                h.assertTrue(line.basin.isEmpty() && stock.countItem(Items.SAND) == 1 && stock.countItem(Items.CLAY) == 6
                    && WorkshopLink.total(stock) == 7 && WorkshopLink.total(goods) == 6, "wrong final cold balance");
                LogUtils.getLogger().info("MIX971 cold 3 portions tick={} mixer={} RPM stress={}", h.getTick(),
                    line.mixer.getSpeed(), line.mixer.calculateStressApplied() * Math.abs(line.mixer.getSpeed()));
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 1500)
    public static void oneHotPortionSurvivesAStoppedDriveAndAFullBarrel(GameTestHelper h) {
        var line = new Line(h, Direction.EAST);
        var level = h.getLevel();
        var stop = line.heat.below();
        level.setBlockAndUpdate(line.heat, SolarThermalContent.HEARTH.get().defaultBlockState());
        level.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
        line.grow(3);
        var shop = new Shop(line, line.register());
        var goods = line.barrel(false);
        var brass = AllItems.BRASS_INGOT.get();
        for (int i = 0; i < goods.getContainerSize(); i++) goods.setItem(i, new ItemStack(Items.STONE, 64));
        var shaft = line.lot.local(4, 2, 6);
        var installed = level.getBlockState(shaft);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(shop.view().power.isEmpty(), shop.view().power))
            .thenExecute(() -> {
                shop.teach();
                shop.change(Action.JOB, 1);
                h.assertTrue(shop.view().ready() && shop.view().job.key().equals("brass"), "brass job unavailable");
                line.stock(1);
            }).thenIdle(100).thenExecute(() -> {
                var input = line.basin.getInputInventory();
                h.assertTrue(OreAssayMachineGameTests.count(input, Items.COPPER_INGOT) == 1
                    && OreAssayMachineGameTests.count(input, AllItems.ZINC_INGOT.get()) == 1
                    && line.barrel(true).isEmpty() && line.basin.getOutputInventory().isEmpty(), "cold metals leaked");
                var setup = shop.view();
                var bill = MixingOrderGuide.bill(line.lot, setup.job);
                h.assertTrue(bill.contains("1 × Copper Ingot") && bill.contains("1 × Zinc Ingot")
                    && bill.contains("2 × Brass Ingot") && setup.order.heat.contains("Kindled")
                    && MixingOrderGuide.read(setup).supply().contains("Ingredients in Basin"), "wrong hot bill " + bill);
                var change = new Change(Action.JOB, 0);
                var reply = WorkshopActions.run(shop.owner(), shop.view(), change, false);
                h.assertTrue(reply.preview() == null && reply.note().contains("Basin")
                    && shop.view().job.key().equals("brass"), "live charge allowed a recipe switch");
                level.removeBlock(shaft, false);
            }).thenWaitUntil(() -> h.assertTrue(line.mixer.getSpeed() == 0, "Mixer still powered"))
            .thenExecute(() -> level.removeBlock(stop, false)).thenIdle(80).thenExecute(() -> {
                h.assertTrue(!line.basin.getInputInventory().isEmpty() && line.basin.getOutputInventory().isEmpty()
                    && shop.view().trained() && !shop.view().power.isEmpty(), "lost history or mixed without drive");
                level.setBlockAndUpdate(shaft, installed);
            }).thenWaitUntil(() -> h.assertTrue(OreAssayMachineGameTests.count(line.basin.getOutputInventory(), brass) == 2,
                "brass did not wait at the blocked exit"))
            .thenIdle(60).thenExecute(() -> {
                var guide = MixingOrderGuide.read(shop.view());
                h.assertTrue(guide.exit().contains("street barrel") && guide.supply().contains("Basin output 2")
                    && shop.view().order.heat.isEmpty(), "exit or heat feedback " + guide);
                for (int depth : new int[]{1, 3}) {
                    var pipe = level.getBlockEntity(line.lot.local(1, 1, depth));
                    pipe.loadWithComponents(pipe.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
                }
                h.assertTrue(shop.view().ready() && goods.countItem(brass) == 0 && line.basin.getInputInventory().isEmpty()
                    && goods.removeItem(0, 64).getCount() == 64, "invalid exit or lost blocker");
            }).thenWaitUntil(() -> h.assertTrue(goods.countItem(brass) == 2, "stalled on clearing the exit"))
            .thenIdle(100).thenExecute(() -> {
                h.assertTrue(line.basin.isEmpty() && line.barrel(true).isEmpty() && goods.countItem(brass) == 2
                    && goods.countItem(Items.STONE) == 64 * (goods.getContainerSize() - 1), "wrong final hot balance");
                var guide = MixingOrderGuide.read(shop.view());
                h.assertTrue(guide.exit().isEmpty() && guide.supply().contains("Street barrel 2"), "stale exit fault");
                shop.change(Action.JOB, 0);
                h.assertTrue(shop.view().ready() && shop.view().job.key().equals("dirt"), "clean switch failed");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 1200)
    public static void upgradedMixerExitReportsBackPressureBeforeRestocking(GameTestHelper h) {
        var line = new Line(h, Direction.WEST);
        var level = h.getLevel();
        level.setBlockAndUpdate(line.heat, SolarThermalContent.HEARTH.get().defaultBlockState());
        line.grow(3);
        var shop = new Shop(line, line.register());
        var access = level.registryAccess();
        var brass = AllItems.BRASS_INGOT.get();
        var goods = WorkshopStorageGameTests.upgrade(h, line.lot.local(1, 1, 0));
        h.assertTrue(goods.getContainerSize() == 45, "expected copper barrel");
        for (int slot = 0; slot < goods.getContainerSize(); slot++) goods.setItem(slot, new ItemStack(Items.STONE, 64));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(shop.view().power.isEmpty(), "waiting for water"))
            .thenExecute(() -> {
                shop.teach();
                shop.change(Action.JOB, 1);
                var rear = line.barrel(true);
                rear.setLootTable(BuiltInLootTables.SIMPLE_DUNGEON);
                h.assertTrue(MixingOrderGuide.shortage(shop.view()).contains("access") && rear.getLootTable() != null,
                    "inspection unpacked rear loot");
                rear.setLootTable(null);
                line.stock(1);
            }).thenWaitUntil(() -> h.assertTrue(OreAssayMachineGameTests.count(line.basin.getOutputInventory(), brass) == 2,
                "brass missing from blocked Basin"))
            .thenIdle(30).thenExecute(() -> {
                var before = goods.saveWithFullMetadata(access);
                var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE,
                    BlockPos.of(shop.view().site.record().getLong(BuildingPlaque.KEY)),
                    level.dimension().location().toString(), "");
                var status = WorkshopService.open(shop.owner(), shop.view(), door, 0, null).getCompound("Service");
                WorkshopService.dismiss(shop.owner());
                h.assertTrue(status.getString("Next").contains("Free space in the street barrel")
                    && status.getString("Supply").contains("Basin output 2 · Street barrel 0"),
                    "wrong copper exit " + status.getString("Next") + " / " + status.getString("Supply"));
                h.assertTrue(goods.saveWithFullMetadata(access).equals(before) && line.barrel(true).isEmpty()
                    && OreAssayMachineGameTests.count(line.basin.getOutputInventory(), brass) == 2,
                    "inspection changed stock");
                h.assertTrue(goods.removeItem(0, 64).getCount() == 64, "no blocker");
            }).thenWaitUntil(() -> h.assertTrue(goods.countItem(brass) == 2, "blocked after making room"))
            .thenIdle(50).thenExecute(() -> {
                var guide = MixingOrderGuide.read(shop.view());
                h.assertTrue(guide.exit().isEmpty() && guide.supply().contains("Basin output 0 · Street barrel 2")
                    && goods.countItem(Items.STONE) == 44 * 64 && line.basin.isEmpty(), "wrong copper recovery");
                // A fitted slot can contain more than one visible stack. Never unpack it for a reading.
                h.assertTrue(goods.fit(new ItemStack(ProjectTableContent.MATRICES.get(0).get())) == 1
                    && goods.getContainerSize() == 0 && goods.stock().insert(new ItemStack(brass, 64), false).isEmpty(),
                    "protected fixture");
                var before = goods.saveWithFullMetadata(access);
                long revision = goods.stock().revision();
                h.assertTrue(MixingOrderGuide.read(shop.view()).supply().contains("Street barrel 66")
                    && goods.stock().revision() == revision && before.equals(goods.saveWithFullMetadata(access)),
                    "protected count or stock mutation");
                goods.applyComponents(DataComponentMap.EMPTY, DataComponentPatch.builder()
                    .set(DataComponents.LOCK, new LockCode("Service key")).build());
                var hidden = MixingOrderGuide.read(shop.view());
                h.assertTrue(hidden.supply().isEmpty() && hidden.exit().contains("access")
                    && goods.stock().revision() == revision, "locked stock exposed");
            }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 2200)
    public static void adjacentMixerCannotLendAChargeOrAnOldDelivery(GameTestHelper h) {
        var first = new Line(h, Direction.SOUTH, new BlockPos(9, 4, 6));
        var other = new Line(h, Direction.SOUTH, new BlockPos(18, 4, 6));
        for (var line : java.util.List.of(first, other)) {
            line.grow(3);
            configure(h, line.lot, line.plan, "dirt");
        }
        var stock = other.barrel(true);
        var goods = first.barrel(false);
        h.startSequence().thenWaitUntil(() -> {
            first.ready();
            other.ready();
        }).thenExecute(() -> {
            first.arm();
            other.arm();
            // The exact same successful recipe, placed by hand, has no routed input receipt.
            first.charge(Items.SAND);
            first.charge(Items.GRAVEL);
            first.charge(Items.CLAY_BALL);
            stock.setItem(0, new ItemStack(Items.SAND));
            stock.setItem(1, new ItemStack(Items.GRAVEL));
            stock.setItem(2, new ItemStack(Items.CLAY_BALL));
        }).thenWaitUntil(() -> {
            var reason = WorkshopTrial.remaining(other.level, other.lot, other.plan, other.ticket);
            h.assertTrue(goods.countItem(Items.DIRT) == 2 && reason.isEmpty(), "two independent mixes · hand "
                + goods.countItem(Items.DIRT) + " routed " + other.barrel(false).countItem(Items.DIRT) + " · " + reason);
        })
          .thenExecute(() -> {
              other.finish();
              h.assertFalse(first.done(), "borrowed the other lot's receipt");
              WorkshopTrial.clear(first.level, first.lot, first.plan, first.ticket);
              first.arm();
          }).thenIdle(1205).thenExecute(() -> {
              h.assertTrue(WorkshopTrial.remaining(first.level, first.lot, first.plan, first.ticket).contains("expired"),
                  "old goods credited an expired probe");
              WorkshopTrial.clear(first.level, first.lot, first.plan, first.ticket);
              first.arm();
              first.barrel(true).setItem(0, new ItemStack(Items.SAND));
              first.barrel(true).setItem(1, new ItemStack(Items.GRAVEL));
              first.barrel(true).setItem(2, new ItemStack(Items.CLAY_BALL));
          }).thenWaitUntil(() -> h.assertTrue(first.done() && goods.countItem(Items.DIRT) == 4,
              "fresh delivery on the original lot")).thenExecute(first::finish).thenSucceed();
    }

    private static void portion(Line line) {
        line.barrel(true).setItem(0, new ItemStack(Items.SAND));
        line.barrel(true).setItem(1, new ItemStack(Items.GRAVEL));
        line.barrel(true).setItem(2, new ItemStack(Items.CLAY_BALL));
    }

    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 1400)
    public static void replacedPlanRepairsOnlyTheChosenMixer(GameTestHelper h) {
        var level = h.getLevel();
        var line = new Line(h, Direction.SOUTH, new BlockPos(9, 4, 6));
        var other = new Line(h, Direction.SOUTH, new BlockPos(18, 4, 6));
        var p = VillageBoardGameTests.viewer(level, "MixRecovery");
        p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        for (var lot : java.util.List.of(line, other)) {
            lot.grow(2);
            lot.register(p);
        }
        var shop = new Shop(line, p);
        var neighbor = new Shop(other, p);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        var feed = (CopperlineConduitEntity) level.getBlockEntity(line.lot.local(1, 1, 3));
        var outlet = (CopperlineConduitEntity) level.getBlockEntity(line.lot.local(1, 1, 1));
        var arm = feed.port(ConduitDomain.ITEM, Direction.SOUTH);
        var delivery = outlet.port(ConduitDomain.ITEM, Direction.NORTH);
        h.startSequence().thenWaitUntil(() -> {
            line.ready();
            other.ready();
        }).thenExecute(() -> {
            p.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(line.lot.local(0, 1, 2)));
            WorkshopCommission.supply(p, shop.view(), false);
            for (int i = 0; i < 9; i++)
                if (WorkshopCommission.current(p, p.getInventory().getItem(i), shop.view().site)) p.getInventory().selected = i;
            var plan = p.getMainHandItem();
            var targets = WorkshopCommission.guide(plan).getList("Targets", 10);
            h.assertTrue(targets.size() == 2 && targets.getCompound(0).getLong("Pos") == feed.getBlockPos().asLong()
                && targets.getCompound(1).getLong("Pos") == outlet.getBlockPos().asLong(), "wrong hologram coordinates");
            p.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(other.lot.local(0, 1, 3)));
            WorkshopCommission.use(p, hand, other.lot.local(1, 1, 3));
            h.assertFalse(WorkshopCommission.current(p, plan, neighbor.view().site)
                || neighbor.view().line.nodes.getFirst().ready(), "pasted across lots");
            p.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(line.lot.local(0, 1, 2)));
            // A returned crank can fall into the Basin while removing the hand drive.
            var input = line.basin.getInputInventory();
            h.assertTrue(input.insertItem(0, AllBlocks.HAND_CRANK.asStack(), false).isEmpty(), "stage returned crank");
            var refused = WorkshopActions.run(p, shop.view(), new Change(Action.PASTE, 0), false);
            h.assertTrue(refused.preview() == null && refused.note().contains("Basin")
                && !shop.view().line.nodes.getFirst().ready(), "occupied Basin allowed commissioning");
            var crank = input.extractItem(0, 1, false);
            h.assertTrue(crank.is(AllBlocks.HAND_CRANK.asItem()) && p.getInventory().add(crank)
                && p.getInventory().countItem(AllBlocks.HAND_CRANK.asItem()) == 1, "lost the returned crank");
            shop.change(Action.PASTE, 0);
            var halfway = shop.view();
            h.assertTrue(!halfway.trained() && halfway.line.nodes.getFirst().ready() && !arm.extract
                && WorkshopActions.run(p, halfway, new Change(Action.RESTORE, 0), false).preview() == null,
                "bulk or premature flow");
            p.setItemInHand(hand, ItemStack.EMPTY);
            feed.loadWithComponents(feed.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
            WorkshopActions.run(p, shop.view(), new Change(Action.REISSUE, 0), false);
            h.assertTrue(!WorkshopCommission.current(p, plan, shop.view().site) && shop.view().line.nodes.getFirst().ready()
                && !shop.view().line.nodes.getLast().ready(), "lost lesson progress");
            p.setItemInHand(hand, plan);
            WorkshopCommission.returned(p, plan);
            h.assertTrue(p.getMainHandItem().isEmpty(), "obsolete paper retained");
            shop.change(Action.PASTE, 1);
            h.assertTrue(shop.view().trained() && shop.view().ready()
                && p.getInventory().countItem(VillageBoardContent.BLUEPRINT.get()) == 0, "paper not filed");
            // Create's spout overflow is outside both normal item handlers. Stage an older
            // matching output in the other Basin and leave it to Create to clear.
            configure(h, other.lot, other.plan, "dirt");
            var tag = other.basin.saveWithFullMetadata(level.registryAccess());
            tag.put("Overflow", net.createmod.catnip.nbt.NBTHelper.writeItemList(
                java.util.List.of(new ItemStack(Items.DIRT, 2)), level.registryAccess()));
            other.basin.loadWithComponents(tag, level.registryAccess());
            h.assertTrue(other.basin.isEmpty() && WorkshopTrial.check(level, other.lot, other.plan, true).contains("overflow"),
                "old items could be credited to the next test");
            var restored = feed.port(ConduitDomain.ITEM, Direction.SOUTH);
            var repair = new Change(Action.REPAIR, 0);
            restored.precision(new ConduitPrecision(ConduitPrecision.Mode.RECIPE_RATIO, 1, 0, false, false, List.of()));
            var wait = WorkshopActions.run(p, shop.view(), repair, false);
            h.assertTrue(repair.equals(wait.preview()) && wait.note().contains("Stream parts")
                && wait.note().contains("Wait for all") && !wait.note().contains("cap 0")
                && !restored.precision().waitForBatch(), "wait-only preview " + wait);
            restored.precision(new ConduitPrecision(ConduitPrecision.Mode.RECIPE_RATIO, 1, 16, false, false,
                List.of(1, 3, 1, 1, 1, 1, 1, 1, 1)));
            restored.extractChannel = 8;
            feed.port(ConduitDomain.ITEM, Direction.WEST).priority = 13;
            delivery.insertChannel = 9;
            h.assertTrue(shop.view().trained() && !shop.view().ready()
                && WorkshopShipment.selection(level, line.lot, line.plan).isEmpty(), "damaged line became hand-fed");
            var custom = WorkshopActions.run(p, shop.view(), repair, false).note();
            h.assertTrue(custom.contains("3 × Gravel") && custom.contains("1 × Gravel") && custom.contains("cap 16")
                && custom.contains("64/s") && custom.contains("Stream parts") && restored.precision().count(1) == 3,
                "missing prior settings " + custom);
            shop.change(Action.REPAIR, 0);
            h.assertTrue(restored.precision().cap() == 0 && restored.precision().waitForBatch()
                && restored.precision().count(1) == 1, "precision not restored");
            h.assertTrue(restored.extractChannel == 2 && delivery.insertChannel == 9, "repair touched second connection");
            shop.change(Action.REPAIR, 3);
            line.ready();
            line.arm();
            portion(line);
        }).thenWaitUntil(() -> h.assertTrue(line.done() && line.barrel(false).countItem(Items.DIRT) == 2,
            "individual repair failed")).thenExecute(() -> {
                line.finish();
                delivery.insertChannel = 8;
                var restore = new Change(Action.RESTORE, 0);
                h.assertTrue(restore.equals(WorkshopActions.run(p, shop.view(), restore, false).preview())
                    && delivery.insertChannel == 8, "restore ran before confirmation");
                WorkshopActions.run(p, shop.view(), restore, true);
                h.assertTrue(shop.view().ready() && delivery.insertChannel == 3
                    && feed.port(ConduitDomain.ITEM, Direction.WEST).priority == 13, "restore touched unrelated arm");
                line.arm();
                portion(line);
            }).thenWaitUntil(() -> h.assertTrue(line.done() && line.barrel(false).countItem(Items.DIRT) == 4,
                "restore failed")).thenExecute(() -> {
                    line.finish();
                    h.assertTrue(line.basin.isEmpty() && line.barrel(true).isEmpty() && !neighbor.view().trained(),
                        "unbalanced recovery or borrowed history");
            }).thenSucceed();
    }

    @GameTest(template = "test_room", batch = "mixing_orders")
    public static void mixerReceiptRequiresOrderedEvidence(GameTestHelper h) {
        var brass = AllItems.BRASS_INGOT.get();
        var zinc = AllItems.ZINC_INGOT.get();
        var bad = new MixingShipment(brass);
        bad.feed(Items.COPPER_INGOT, 2);
        bad.feed(Items.DIRT, 1);
        bad.feed(zinc, 0);
        h.assertFalse(bad.produced(brass), "repeated, refused or foreign input credited");
        bad.feed(zinc, 1);
        bad.collect(brass, 2);
        h.assertFalse(bad.produced(brass) || bad.remaining(false).isEmpty(), "late feed adopted an older batch");
        var probe = new MixingShipment(brass);
        probe.feed(zinc, 1);
        probe.feed(Items.COPPER_INGOT, 1);
        probe.collect(brass, 2);
        h.assertTrue(probe.produced(brass), "missing charge");
        probe.collect(Items.DIRT, 2);
        probe.collect(brass, 0);
        probe.collect(brass, 1);
        h.assertFalse(probe.remaining(false).isEmpty(), "credited a prior, incorrect, refused or partial delivery");
        probe.collect(brass, 1);
        h.assertTrue(probe.remaining(false).isEmpty(), "two new ingots did not count");
        h.succeed();
    }
}
