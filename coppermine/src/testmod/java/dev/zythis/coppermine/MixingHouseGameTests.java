package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import com.simibubi.create.content.kinetics.crank.HandCrankBlockEntity;
import com.simibubi.create.content.processing.basin.BasinBlockEntity;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock;
import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import java.util.Comparator;
import java.util.List;
import java.util.TreeMap;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.slf4j.Logger;

/** One paid line in front, a separate order at the rear. No synthetic production events. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class MixingHouseGameTests {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final VillageBlueprint HOUSE = VillageBlueprint.MIX_HOUSE;
    private static final int RPM = 256;

    static final class Line {
        final GameTestHelper h;
        final ServerLevel level;
        final WorkshopLot lot;
        final BlockPos heat;
        final BasinBlockEntity basin;
        final KineticBlockEntity mixer;
        final CompoundTag ticket = new CompoundTag();
        final UUID id = UUID.randomUUID();
        WorkshopPlan plan;
        long start;

        Line(GameTestHelper h, Direction facing) {
            this(h, facing, new BlockPos(12, 4, 12));
        }

        Line(GameTestHelper h, Direction facing, BlockPos ground) {
            this(h, WorkshopLot.of(HOUSE, h.absolutePos(ground), facing));
        }

        Line(GameTestHelper h, WorkshopLot lot) {
            this.h = h;
            level = h.getLevel();
            this.lot = lot;
            var facing = lot.forward();
            heat = lot.local(1, 0, 2);
            var bill = new TreeMap<String, Integer>();
            for (var part : HOUSE.cells(lot.ground().above(), facing)) {
                var state = part.sample(false);
                if (state.isAir()) continue;
                level.setBlockAndUpdate(part.pos(), state);
                bill.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), 1, Integer::sum);
            }
            if (facing == Direction.SOUTH) LOGGER.info("MIX784 placements tier=1 {}", bill);
            basin = (BasinBlockEntity) level.getBlockEntity(heat.above());
            mixer = (KineticBlockEntity) level.getBlockEntity(heat.above(3));
        }

        void grow(int stage) { grow(stage, RPM); }

        void grow(int stage, int rpm) {
            plan = WorkshopPlan.of(HOUSE, stage, stage == 2 ? "water" : stage == 3 ? "automatic" : "brass");
            var bill = new TreeMap<String, Integer>();
            var cells = plan.plan().oriented(lot.forward()).stream()
                .sorted(Comparator.comparingInt(c -> c.symbol() == 'U' ? 20 : c.offset().getY())).toList();
            for (var part : cells) {
                var pos = lot.ground().offset(part.offset());
                if (part.symbol() == 'f' || part.matches(level, pos)) continue;
                h.assertTrue(level.isEmptyBlock(pos) || pos.equals(lot.drive(HOUSE)), "would displace " + pos);
                var state = part.sample();
                level.setBlockAndUpdate(pos, state);
                bill.merge(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath(), 1, Integer::sum);
                if (level.getBlockEntity(pos) instanceof CompactWaterMillEntity motor)
                    h.assertTrue(motor.setSelectedRpm(rpm), "cannot drive annex");
            }
            if (lot.forward() == Direction.SOUTH) LOGGER.info("MIX784 placements tier={} {}", stage, bill);
        }

        void ready() {
            String issue = WorkshopTrial.check(level, lot, plan, true);
            h.assertTrue(issue.isEmpty(), "Tier " + plan.stage() + " " + issue);
            h.assertTrue(level.getBlockEntity(heat.above()) == basin && level.getBlockEntity(heat.above(3)) == mixer
                && Math.abs(mixer.getSpeed()) == 32 && !mixer.isOverStressed(), "lost original 32 RPM line");
        }

        void arm() {
            WorkshopTrial.arm(level, lot, plan, ticket);
            h.assertFalse(done(), "inherited an old delivery");
            start = h.getTick();
        }

        boolean done() { return WorkshopTrial.remaining(level, lot, plan, ticket).isEmpty(); }

        void finish() {
            h.assertTrue(done(), WorkshopTrial.remaining(level, lot, plan, ticket));
            LOGGER.info("MIX784 trial facing={} tier={} ticks={}", lot.forward(), plan.stage(), h.getTick() - start);
            WorkshopTrial.clear(level, lot, plan, ticket);
        }

        void charge(Item item) {
            var rest = ItemHandlerHelper.insertItemStacked(basin.getInputInventory(), new ItemStack(item), false);
            h.assertTrue(rest.isEmpty(), "refused " + item);
        }

        void collect(Item item) {
            var stack = basin.getOutputInventory().extractItem(0, 64, false);
            h.assertTrue(stack.is(item) && stack.getCount() == 2 && basin.getInputInventory().isEmpty()
                && basin.getOutputInventory().isEmpty(), "wrong yield " + stack);
        }

        CopperlineConduitEntity port(boolean input) {
            var proof = input ? WorkshopBays.input(HOUSE) : WorkshopBays.output(HOUSE);
            return (CopperlineConduitEntity) level.getBlockEntity(proof.at(lot));
        }

        BarrelBlockEntity barrel(boolean input) {
            return (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, input ? 4 : 0));
        }

        // Exercise separately crafted hardware outside the new conduit pair. Do not spend it
        // in place of the authored connections or change the registered feed and outlet.
        BarrelBlockEntity extra(boolean feed) {
            return (BarrelBlockEntity) level.getBlockEntity(lot.local(1, 1, feed ? 6 : -2));
        }

        void installPair(List<ItemStack> ports) {
            var builder = IntegratedKilnGameTests.actor(h, lot.local(0, 1, 1));
            builder.setGameMode(GameType.SURVIVAL);
            builder.setYRot(lot.forward().toYRot());
            for (var feed : List.of(true, false)) {
                var floor = lot.local(1, 0, feed ? 5 : -1);
                level.setBlockAndUpdate(floor, Blocks.STONE_BRICKS.defaultBlockState());
                level.setBlockAndUpdate(lot.local(1, 1, feed ? 6 : -2), Blocks.BARREL.defaultBlockState());
                var hit = new BlockHitResult(Vec3.atCenterOf(floor).add(0, .5, 0), Direction.UP, floor, false);
                var port = ports.get(feed ? 0 : 1);
                builder.setItemInHand(InteractionHand.MAIN_HAND, port);
                builder.gameMode.useItemOn(builder, level, port, InteractionHand.MAIN_HAND, hit);
                h.assertTrue(builder.getMainHandItem().isEmpty()
                    && level.getBlockEntity(floor.above()) instanceof PrecisionExtractorEntity funnel
                    && funnel.output() == lot.forward().getOpposite(), "failed to install crafted funnel");
            }
        }

        void filter() {
            MixingOrderGameTests.configure(h, lot, plan, "brass");
        }

        void stock(int pairs) {
            barrel(true).setItem(0, new ItemStack(Items.COPPER_INGOT, pairs));
            barrel(true).setItem(1, new ItemStack(AllItems.ZINC_INGOT.get(), pairs));
        }

        ProjectTableEntity table() { return (ProjectTableEntity) level.getBlockEntity(lot.local(0, 1, 6)); }
        ProcessGolemEntity worker(boolean mix) {
            return (ProcessGolemEntity) level.getBlockEntity(mix ? lot.local(0, 1, 7) : lot.local(-1, 1, 6));
        }

        // Stage registration only. The annex must still pass its live structure, power and lease checks.
        ServerPlayer register() {
            var builder = IntegratedKilnGameTests.actor(h, lot.local(1, 1, 0));
            builder.setGameMode(GameType.SURVIVAL);
            register(builder);
            return builder;
        }

        void register(ServerPlayer builder) {
            var project = new CompoundTag();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", id);
            lot.record(builder, HOUSE, project, "");
            var record = VillageCommissions.Villages.in(level).workshop(id);
            record.putString("Branch", plan.branch());
            record.putInt("Stage", plan.stage());
        }

        List<ItemStack> fit(List<ItemStack> parts, WorkshopLot jig) {
            var owner = register();
            owner.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            var view = MillUpgrade.open(owner, WorkshopPlan.anchor(lot, HOUSE));
            h.assertTrue(!view.isEmpty() && !view.hasUUID("Fitting"), "conduits offered a funnel jig");
            var builder = IntegratedKilnGameTests.actor(h, jig.local(2, 1, 0));
            builder.setGameMode(GameType.SURVIVAL);
            var project = new CompoundTag();
            var sawId = UUID.randomUUID();
            Copperline.child(project, Blueprints.PAPER).putUUID("BuildingId", sawId);
            jig.record(builder, VillageBlueprint.SAWMILL, project, "");
            var record = VillageCommissions.Villages.in(level).workshop(sawId);
            record.putString("Branch", "automatic");
            record.putInt("Stage", 3);
            builder.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOOK));
            var inv = builder.getInventory();
            for (int i = 0; i < parts.size(); i++) inv.setItem(9 + i, parts.get(i));
            view = MillUpgrade.open(builder, WorkshopPlan.anchor(jig, VillageBlueprint.SAWMILL));
            h.assertTrue(view.hasUUID("Fitting") && MillUpgrade.choose(builder,
                new MillUpgrade.Choice(view.getUUID("Fitting"), MillUpgrade.FIT_PAIR)), "working saw fitting refused");
            var funnel = PrecisionContent.FUNNEL_ITEM.get();
            h.assertTrue(inv.countItem(funnel) == 2 && inv.countItem(Items.COMPARATOR) == 0
                && inv.countItem(AllItems.BRASS_SHEET.get()) == 0 && inv.countItem(AllBlocks.BRASS_FUNNEL.asItem()) == 0,
                "wrong fitted bill or yield");
            var pair = inv.items.stream().filter(s -> s.is(funnel)).findFirst().orElseThrow();
            return List.of(pair.split(1), pair.split(1));
        }
    }

    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 1500)
    public static void firstBrassKeepsTheColdStarterAndBothPorts(GameTestHelper h) {
        var line = new Line(h, Direction.SOUTH);
        new MixingHouseSupplies(h).firstMixer();
        var crank = (HandCrankBlockEntity) line.level.getBlockEntity(line.lot.drive(HOUSE));
        line.charge(Items.SAND);
        line.charge(Items.GRAVEL);
        line.charge(Items.CLAY_BALL);
        h.startSequence().thenWaitUntil(() -> {
            crank.turn(false);
            h.assertFalse(line.basin.getOutputInventory().isEmpty(), "hand crank did not mix loam");
        }).thenExecute(() -> {
            line.collect(Items.DIRT);
            LOGGER.info("MIX784 hand_loam_ticks={}", h.getTick());
        }).thenIdle(30).thenExecute(() -> line.grow(2)).thenWaitUntil(line::ready).thenExecute(() -> {
            line.arm();
            line.charge(Items.COPPER_INGOT);
            line.charge(AllItems.ZINC_INGOT.get());
        }).thenIdle(100).thenExecute(() -> {
            h.assertTrue(!line.done() && line.basin.getOutputInventory().isEmpty(), "cold metal paid");
            // Replace the one floor tile from below. Neither the Basin nor the ingredients move.
            var hearth = new MixingHouseSupplies(h).hearth();
            line.level.setBlockAndUpdate(line.heat, Block.byItem(hearth.getItem()).defaultBlockState());
            line.start = h.getTick();
        }).thenWaitUntil(() -> h.assertFalse(line.basin.getOutputInventory().isEmpty(), "no solar brass"))
          .thenExecute(() -> {
              line.collect(AllItems.BRASS_INGOT.get());
              line.finish();
              line.grow(3);
              line.filter();
          }).thenWaitUntil(line::ready).thenExecute(() -> {
              line.arm();
              line.stock(2);
          }).thenWaitUntil(() -> h.assertTrue(line.barrel(false).countItem(AllItems.BRASS_INGOT.get()) == 4,
              "two brass pairs did not ship"))
          .thenExecute(() -> {
              line.finish();
              line.grow(4, 64);
          }).thenWaitUntil(line::ready).thenExecute(() -> {
              line.arm();
              line.stock(1);
              order(line.worker(true), Items.DIRT, 2);
              deposit(line.table(), Items.SAND, 1);
              deposit(line.table(), Items.GRAVEL, 1);
              deposit(line.table(), Items.CLAY_BALL, 1);
          }).thenWaitUntil(() -> h.assertTrue(line.table().countItem(Items.DIRT) == 2
              && line.barrel(false).countItem(AllItems.BRASS_INGOT.get()) == 6, "annex loam or front brass missing"))
          .thenExecute(() -> {
              line.finish();
              line.grow(5, 64);
          }).thenWaitUntil(line::ready).thenExecute(() -> {
              line.arm();
              order(line.worker(true), item("create:whisk"), 1);
              deposit(line.table(), Items.IRON_INGOT, 5);
              deposit(line.table(), AllItems.ANDESITE_ALLOY.get(), 2);
          }).thenWaitUntil(() -> h.assertTrue(line.table().countItem(item("create:whisk")) == 1, "whisk missing"))
          .thenExecute(() -> {
              line.finish();
              h.assertTrue(line.table().countItem(Items.DIRT) == 2 && line.worker(false).batches() == 5
                  && line.barrel(false).countItem(AllItems.BRASS_INGOT.get()) == 6, "lost prior work or free whisk");
          }).thenSucceed();
    }

    private static void deposit(ProjectTableEntity table, Item item, int count) {
        if (!table.depositDrawer(-1, new ItemStack(item, count), false).isEmpty())
            throw new IllegalStateException("No drawer room for " + item);
    }

    private static void order(ProcessGolemEntity worker, Item result, int quantity) {
        worker.select(new ItemStack(result), null);
        worker.configureProduction(new ProductionSettings(ProductionPolicy.KEEP_STOCK, quantity));
    }

    private static ProcessGolemEntity dock(Line line, ProjectTableEntity table, boolean mix) {
        var side = mix ? Direction.SOUTH : Direction.EAST;
        var pos = table.getBlockPos().relative(side);
        var block = mix ? ProcessGolemContent.MIXER.get() : ProcessGolemContent.PRESS.get();
        line.level.setBlockAndUpdate(pos, block.defaultBlockState()
            .setValue(AbstractMechanicalGolemBlock.FACING, side.getOpposite()));
        line.level.setBlockAndUpdate(pos.relative(side), WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_AXIS, side.getAxis()));
        var motor = (CompactWaterMillEntity) line.level.getBlockEntity(pos.relative(side));
        line.h.assertTrue(motor.setSelectedRpm(RPM), "cannot drive control");
        return (ProcessGolemEntity) line.level.getBlockEntity(pos);
    }

    // The same sustained front load at II and III. Both use the optional heater.
    // Compare the earned drive with the starter wheel and keep both running under load.
    @GameTest(template = "works_lot", batch = "mixing_orders", timeoutTicks = 1800)
    public static void paidDriveRunsTheSamePortionsAlongsideWhiskOrders(GameTestHelper h) {
        var level = h.getLevel();
        var standard = new Line(h, Direction.SOUTH, new BlockPos(9, 4, 6));
        var faster = new Line(h, Direction.SOUTH, new BlockPos(18, 4, 6));
        var shops = List.of(standard, faster);
        var brass = AllItems.BRASS_INGOT.get();
        var whisk = item("create:whisk");
        for (var line : shops) {
            level.setBlockAndUpdate(line.heat, SolarThermalContent.HEARTH.get().defaultBlockState());
            line.grow(line == standard ? 2 : 3);
            line.filter();
        }
        var hub = faster.lot.local(4, 2, 7);
        level.setBlockAndUpdate(hub, WaterMillContent.ADVANCED_HEAVY.get().defaultBlockState()
            .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.Z));
        var motor = (CompactWaterMillEntity) level.getBlockEntity(hub);
        h.assertTrue(motor.setSelectedRpm(8), "water drive");
        level.setBlockAndUpdate(faster.lot.local(4, 2, 6), CompoundGearboxContent.TIERS.getFirst().get()
            .defaultBlockState().setValue(BlockStateProperties.FACING, Direction.NORTH));
        class Demand {
            long start, rearTicks;
            final long[] shipped = new long[2];

            void start() {
                start = h.getTick();
                rearTicks = 0;
                for (var line : shops) {
                    line.arm();
                    line.stock(8);
                }
            }

            void sample() {
                for (int i = 0; i < 2; i++) {
                    var line = shops.get(i);
                    int want = faster.plan.stage() == 5 ? 32 : 16;
                    if (line.barrel(false).countItem(brass) == want && shipped[i] == 0) shipped[i] = h.getTick() - start;
                }
                if (faster.plan.stage() == 5 && rearTicks == 0 && faster.table().countItem(whisk) == 4)
                    rearTicks = h.getTick() - start;
                h.assertTrue(shipped[0] > 0 && shipped[1] > 0 && (faster.plan.stage() != 5 || rearTicks > 0),
                    "unfilled brass or Whisk order");
            }

            void verify() {
                for (int i = 0; i < 2; i++) {
                    var line = shops.get(i);
                    line.finish();
                    h.assertTrue(line.barrel(true).isEmpty() && line.basin.isEmpty() && MixingOrderGameTests.idle(h, line.lot)
                        && WorkshopLink.total(line.barrel(false)) == (faster.plan.stage() == 5 ? 32 : 16), "lost or duplicated brass");
                    LOGGER.info("MIX971 tier={} front_rpm={} mixer_SU={} brass=16 ticks={} concurrent_whisks_ticks={}",
                        line.plan.stage(), line.mixer.getSpeed(), Math.abs(line.mixer.getSpeed()) * line.mixer.calculateStressApplied(),
                        shipped[i], i == 1 ? rearTicks : 0);
                    shipped[i] = 0;
                }
            }
        }
        var demand = new Demand();
        h.startSequence().thenWaitUntil(() -> {
            standard.ready();
            var issue = WorkshopTrial.check(level, faster.lot, faster.plan, true);
            h.assertTrue(issue.isEmpty() && Math.abs(faster.mixer.getSpeed()) == 64, issue + " geared Mixer");
        }).thenExecute(demand::start).thenWaitUntil(demand::sample).thenExecute(() -> {
            demand.verify();
            faster.grow(5, 64);
            faster.register();
        }).thenWaitUntil(() -> {
            for (var worker : List.of(faster.worker(true), faster.worker(false)))
                h.assertTrue(WorkshopSpecialists.active(worker) && Math.abs(worker.getSpeed()) == 64, "no Whisk bonus");
            h.assertTrue(Math.abs(faster.mixer.getSpeed()) == 64, "lost earned drive");
        }).thenExecute(() -> {
            demand.start();
            deposit(faster.table(), Items.IRON_INGOT, 20);
            deposit(faster.table(), AllItems.ANDESITE_ALLOY.get(), 8);
            order(faster.worker(true), whisk, 4);
        }).thenWaitUntil(demand::sample).thenIdle(60).thenExecute(() -> {
            demand.verify();
            var table = faster.table();
            h.assertTrue(table.countItem(whisk) == 4 && faster.worker(false).batches() == 20 && faster.worker(true).batches() == 4
                && table.countItem(Items.IRON_INGOT) + table.countItem(AllItems.IRON_SHEET.get())
                    + table.countItem(AllItems.ANDESITE_ALLOY.get()) == 0, "unbalanced parallel Whisks");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 1200)
    public static void whiskWorksAndFullRefineryFillTheSameOrder(GameTestHelper h) {
        var line = new Line(h, Direction.EAST);
        line.grow(5);
        line.register();
        var plant = AdvancedWorksGameTests.plant(h, new BlockPos(3, 2, 3), RPM);
        plant.cobbleEnabled = plant.deepslateEnabled = plant.andesiteEnabled = false;
        plant.refiningEnabled = true;
        for (int credit : new int[]{1, 2, 4, 8, 8, 8})
            h.assertTrue(plant.fitCogCore(credit), "missing cog core");
        var whisk = item("create:whisk");
        class Crew {
            final ProjectTableEntity table;
            final ProcessGolemEntity mix, press;
            long finished;
            int deliveredAtShopFinish;

            Crew(ProjectTableEntity table, ProcessGolemEntity mix, ProcessGolemEntity press) {
                this.table = table;
                this.mix = mix;
                this.press = press;
            }

            void ready(boolean local) {
                for (var worker : List.of(mix, press))
                    h.assertTrue(Math.abs(worker.getSpeed()) == RPM && !worker.isOverStressed()
                        && worker.hasLinkedWorkstation() && WorkshopSpecialists.active(worker) == local,
                        "check drive and specialist eligibility " + worker.getBlockPos());
            }

            void placeOrder() {
                deposit(table, Items.IRON_INGOT, 20);
                deposit(table, AllItems.ANDESITE_ALLOY.get(), 8);
                order(mix, whisk, 4);
            }

            void sample(boolean snapshot) {
                int count = table.countItem(whisk);
                if (snapshot) deliveredAtShopFinish = count;
                if (finished == 0 && count == 4) finished = h.getTick() - line.start;
            }

            void verify() {
                h.assertTrue(table.countItem(whisk) == 4 && press.batches() == 20 && mix.batches() == 4
                    && table.countItem(Items.IRON_INGOT) == 0 && table.countItem(AllItems.ANDESITE_ALLOY.get()) == 0
                    && table.countItem(AllItems.IRON_SHEET.get()) == 0 && press.target().isEmpty(), "unbalanced order");
            }
        }
        var shop = new Crew(line.table(), line.worker(true), line.worker(false));
        var control = new Crew(plant.table(), dock(line, plant.table(), true), dock(line, plant.table(), false));
        h.startSequence().thenWaitUntil(() -> {
            line.ready();
            shop.ready(true);
            control.ready(false);
            h.assertTrue(plant.driveMultiplier() == 32 && Math.abs(plant.getSpeed()) == RPM && !plant.isOverStressed()
                && plant.workshopHeat().isAtLeast(HeatLevel.KINDLED), "refinery not at full power");
        }).thenExecute(() -> {
            line.start = h.getTick();
            shop.placeOrder();
            control.placeOrder();
        }).thenWaitUntil(() -> {
            boolean snapshot = shop.finished == 0;
            shop.sample(false);
            control.sample(snapshot);
            h.assertTrue(shop.finished > 0 && control.finished > 0, "undelivered " + shop.mix.status() + " / " + control.mix.status());
        }).thenIdle(40).thenExecute(() -> {
            shop.ready(true);
            control.ready(false);
            shop.verify();
            control.verify();
            LOGGER.info("MIX784 whisks=4 control_whisks={} ticks={} control_ticks={} plant_SU={} crew_SU={} front_SU={}",
                control.deliveredAtShopFinish, shop.finished, control.finished, plant.networkLoad(),
                RPM * (shop.press.calculateStressApplied() + shop.mix.calculateStressApplied()),
                Math.abs(line.mixer.getSpeed()) * line.mixer.calculateStressApplied());
            h.assertTrue(shop.finished < control.finished && control.deliveredAtShopFinish < 4, "no delivered advantage");
        }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 1500)
    public static void nextPairLeavesBothPortsRunning(GameTestHelper h) {
        var line = new Line(h, Direction.WEST);
        line.level.setBlockAndUpdate(line.heat, SolarThermalContent.HEARTH.get().defaultBlockState());
        line.grow(5);
        line.filter();
        line.register();
        var in = line.port(true);
        var out = line.port(false);
        var product = PrecisionContent.FUNNEL_ITEM.get();
        var table = line.table();
        var brass = AllItems.BRASS_INGOT.get();
        h.startSequence().thenWaitUntil(line::ready).thenExecute(() -> {
            MixingLedgerGameTests.deliverThreeBrass(h, line.lot);
            line.start = h.getTick();
            line.stock(2);
        }).thenWaitUntil(() -> h.assertTrue(line.barrel(false).countItem(brass) == 1 && table.countItem(brass) == 3,
              "three brass did not reach the drawer"))
          .thenExecute(() -> {
              LOGGER.info("MIX971 four_brass_including_delivery_ticks={}", h.getTick() - line.start);
              deposit(table, AllItems.POLISHED_ROSE_QUARTZ.get(), 5);
              deposit(table, Items.IRON_INGOT, 5);
              deposit(table, Items.COMPARATOR, 2);
              deposit(table, Items.DRIED_KELP, 1);
              line.start = h.getTick();
              order(line.worker(true), product, 2);
              line.stock(1);
          }).thenWaitUntil(() -> h.assertTrue(table.countItem(product) == 2,
              "pair not delivered " + line.worker(true).status() + " / " + line.worker(false).status()))
          .thenExecute(() -> LOGGER.info("MIX784 next_pair_ticks={}", h.getTick() - line.start))
          .thenIdle(150).thenExecute(() -> {
              line.ready();
              h.assertTrue(line.port(true) == in && line.port(false) == out && line.barrel(false).countItem(brass) == 3
                  && line.barrel(true).isEmpty() && MixingOrderGameTests.idle(h, line.lot) && line.basin.isEmpty(), "first shop stopped");
              h.assertTrue(table.countItem(product) == 2 && line.worker(false).batches() == 7
                  && table.countItem(brass) + table.countItem(AllItems.BRASS_SHEET.get())
                  + table.countItem(AllBlocks.BRASS_FUNNEL.asItem()) + table.countItem(AllItems.ELECTRON_TUBE.get())
                  + table.countItem(Items.COMPARATOR) + table.countItem(Items.DRIED_KELP)
                  + table.countItem(Items.IRON_INGOT) + table.countItem(AllItems.IRON_SHEET.get())
                  + table.countItem(AllItems.POLISHED_ROSE_QUARTZ.get()) == 0, "second pair did not balance");
          }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 950)
    public static void coldFeedAndBlockedExitRetainOneBatch(GameTestHelper h) {
        var line = new Line(h, Direction.NORTH);
        line.level.setBlockAndUpdate(line.heat, SolarThermalContent.HEARTH.get().defaultBlockState());
        var heater = line.level.getBlockEntity(line.heat);
        line.grow(3);
        line.filter();
        var goods = line.barrel(false);
        var brass = AllItems.BRASS_INGOT.get();
        var signal = line.heat.below();
        line.level.setBlockAndUpdate(signal, Blocks.REDSTONE_BLOCK.defaultBlockState());
        for (int i = 0; i < goods.getContainerSize(); i++) goods.setItem(i, new ItemStack(Items.STONE, 64));
        h.startSequence().thenWaitUntil(line::ready).thenExecute(() -> {
            line.arm();
            line.stock(1);
        }).thenIdle(150).thenExecute(() -> {
            var input = line.basin.getInputInventory();
            h.assertTrue(OreAssayMachineGameTests.count(input, Items.COPPER_INGOT) == 1
                && OreAssayMachineGameTests.count(input, AllItems.ZINC_INGOT.get()) == 1
                && !line.done() && line.basin.getOutputInventory().isEmpty(), "paused Hearth lost the charge");
            line.level.removeBlock(signal, false);
        }).thenWaitUntil(() -> h.assertTrue(OreAssayMachineGameTests.count(line.basin.getOutputInventory(), brass) == 2,
            "no reserved brass"))
          .thenIdle(60).thenExecute(() -> {
              h.assertTrue(OreAssayMachineGameTests.count(line.basin.getOutputInventory(), brass) == 2
                  && goods.countItem(brass) == 0 && !line.done(), "blocked delivery lost stock or earned credit");
              h.assertTrue(goods.removeItem(0, 64).getCount() == 64, "lost blocking stock");
          }).thenWaitUntil(() -> h.assertTrue(goods.countItem(brass) == 2, "pickup did not recover"))
          .thenIdle(100).thenExecute(() -> {
              line.finish();
              h.assertTrue(goods.countItem(brass) == 2 && goods.countItem(Items.STONE) == 64 * (goods.getContainerSize() - 1)
                  && line.barrel(true).isEmpty() && MixingOrderGameTests.idle(h, line.lot)
                  && line.basin.getInputInventory().isEmpty() && line.basin.getOutputInventory().isEmpty()
                  && line.level.getBlockEntity(line.heat) == heater, "wrong goods after one paid batch");
          }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 850)
    public static void rearOrdersNeedTheirOwnHeatAndResumePaidWork(GameTestHelper h) {
        var line = new Line(h, Direction.NORTH);
        line.level.setBlockAndUpdate(line.heat, SolarThermalContent.HEARTH.get().defaultBlockState());
        line.grow(5);
        line.register();
        var table = line.table();
        var rear = table.getBlockPos().below();
        var worker = line.worker(true);
        var brass = AllItems.BRASS_INGOT.get();
        h.startSequence().thenWaitUntil(() -> {
            line.ready();
            h.assertTrue(WorkshopHeat.at(line.level, line.heat).isAtLeast(HeatLevel.KINDLED), "front cold");
        }).thenExecute(() -> {
            deposit(table, Items.COPPER_INGOT, 1);
            deposit(table, AllItems.ZINC_INGOT.get(), 1);
            order(worker, brass, 2);
        }).thenIdle(70).thenExecute(() -> {
            h.assertTrue(table.countItem(Items.COPPER_INGOT) == 1 && table.countItem(AllItems.ZINC_INGOT.get()) == 1
                && table.countItem(brass) == 0 && line.level.isEmptyBlock(rear), "borrowed heat or blocked socket");
            line.level.setBlockAndUpdate(rear, SolarThermalContent.HEARTH.get().defaultBlockState());
        }).thenWaitUntil(() -> h.assertTrue(worker.progress() > 0, "waiting for paid batch"))
          .thenExecute(() -> line.level.setBlockAndUpdate(rear.below(), Blocks.REDSTONE_BLOCK.defaultBlockState()))
          .thenIdle(80).thenExecute(() -> {
              h.assertTrue(worker.progress() > 0 && worker.batches() == 0 && table.countItem(brass) == 0
                  && table.countItem(Items.COPPER_INGOT) + table.countItem(AllItems.ZINC_INGOT.get()) == 0,
                  "paid batch finished cold or was refunded");
              line.level.removeBlock(rear.below(), false);
          }).thenWaitUntil(() -> h.assertTrue(table.countItem(brass) == 2, "no resumed brass"))
          .thenIdle(60).thenExecute(() -> {
              line.ready();
              h.assertTrue(worker.batches() == 1 && table.countItem(brass) == 2 && WorkshopSpecialists.active(worker),
                  "rear batch repeated or invalidated the lot");
          }).thenSucceed();
    }

    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 450)
    public static void permanentHeatCanBeServicedFromBelow(GameTestHelper h) {
        var line = new Line(h, Direction.WEST);
        var burner = AllBlocks.BLAZE_BURNER.getDefaultState()
            .setValue(BlazeBurnerBlock.HEAT_LEVEL, HeatLevel.SMOULDERING);
        line.level.setBlockAndUpdate(line.heat, burner);
        var installed = line.level.getBlockEntity(line.heat);
        line.grow(5);
        line.register();
        // Two clear blocks below the heater and a solid walkway. No reaching through the Basin or floor.
        line.level.setBlockAndUpdate(line.heat.below(3), Blocks.STONE_BRICKS.defaultBlockState());
        var player = IntegratedKilnGameTests.actor(h, line.heat.below(2).north());
        player.setGameMode(GameType.SURVIVAL);
        player.setShiftKeyDown(false); // The shared test actor crouches by default, bypassing normal burner use.
        h.startSequence().thenWaitUntil(line::ready).thenExecute(() -> {
            var hit = line.level.clip(new ClipContext(player.getEyePosition(), Vec3.atCenterOf(line.heat),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            h.assertTrue(hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(line.heat)
                && hit.getDirection() == Direction.DOWN, "heater unreachable from below");
            var fuel = new ItemStack(Items.CHARCOAL);
            player.setItemInHand(InteractionHand.MAIN_HAND, fuel);
            var result = player.gameMode.useItemOn(player, line.level, fuel, InteractionHand.MAIN_HAND, hit);
            h.assertTrue(player.getMainHandItem().isEmpty() && line.level.getBlockEntity(line.heat) == installed
                && WorkshopHeat.at(line.level, line.heat).isAtLeast(HeatLevel.KINDLED)
                && WorkshopSpecialists.active(line.worker(true)), "burner use " + result + " remaining "
                    + player.getMainHandItem() + " heat " + WorkshopHeat.at(line.level, line.heat));
            line.filter();
            line.stock(1);
        }).thenWaitUntil(() -> h.assertTrue(line.barrel(false).countItem(AllItems.BRASS_INGOT.get()) == 2,
            "serviced heater did not ship brass")).thenSucceed();
    }

    /** Repeatable upstream stock. No wheel reward, Millstone experiment or free ports in the recipe replay. */
    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 4000)
    public static void payForSecondPairFromCrushedStoneAndFirstShopBrass(GameTestHelper h) {
        supplySecondShop(h, false);
    }

    @GameTest(template = "works_lot", batch = "mixing_house", timeoutTicks = 4000)
    public static void fitSecondPairFromCrushedStoneAndFirstShopBrass(GameTestHelper h) {
        supplySecondShop(h, true);
    }

    private static void supplySecondShop(GameTestHelper h, boolean fitting) {
        int cost = fitting ? 56 : 184;
        var line = new Line(h, Direction.EAST);
        line.level.setBlockAndUpdate(line.heat, SolarThermalContent.HEARTH.get().defaultBlockState());
        line.grow(3);
        line.filter();
        var inlet = line.port(true);
        var outlet = line.port(false);
        var neighbor = new Line(h, Direction.NORTH, new BlockPos(4, 4, 23));
        neighbor.grow(2);
        var jig = WorkshopLot.of(VillageBlueprint.SAWMILL, h.absolutePos(new BlockPos(18, 4, 1)), Direction.SOUTH);
        if (fitting) WorkshopStreetGameTests.install(h, jig, VillageBlueprint.SAWMILL,
            VillageBlueprint.DEPOT.reward.get(), Items.STRIPPED_OAK_LOG);
        var at = h.absolutePos(new BlockPos(3, 3, 4));
        var rolls = RollCrusherGameTests.kit(h, at, Direction.NORTH);
        var stop = at.above(2);
        line.level.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
        line.level.setBlockAndUpdate(at.above(), FirstLavaContent.COBBLE_CRUCIBLE.get().defaultBlockState()
            .setValue(CobbleCrucibleBlock.FACING, Direction.NORTH).setValue(CobbleCrucibleBlock.CORE, CrucibleCore.DEEPSLATE));
        var source = (CobbleCrucibleEntity) line.level.getBlockEntity(at.above());
        for (var shaft : List.of(at.west(), at.above().east())) {
            line.level.setBlockAndUpdate(shaft, WaterMillContent.ADVANCED_COMPACT.get().defaultBlockState()
                .setValue(BlockStateProperties.HORIZONTAL_AXIS, Direction.Axis.X));
            h.assertTrue(((CompactWaterMillEntity) line.level.getBlockEntity(shaft)).setSelectedRpm(RPM), "supply speed");
        }
        var grit = item("coppermine:redstone_grit");
        class Collection {
            int deliveredGrit, gravel, meal;
            long fittingThreshold;

            void receive() {
                // Meter the actual outlet, including both bonus rolls. At most one stack per tick.
                var stack = rolls.out().extractItem(0, 64, false);
                if (stack.is(grit)) {
                    deliveredGrit += stack.getCount();
                    if (deliveredGrit >= 56 && fittingThreshold == 0) fittingThreshold = h.getTick() - line.start;
                }
                else if (stack.is(Items.GRAVEL)) gravel += stack.getCount();
                else if (stack.is(Items.BONE_MEAL)) meal += stack.getCount();
                else h.assertTrue(stack.isEmpty(), "unexpected outlet " + stack);
            }
        }
        var goods = new Collection();
        var brass = AllItems.BRASS_INGOT.get();
        h.startSequence().thenWaitUntil(() -> {
            line.ready();
            h.assertTrue(source.isPaused() && Math.abs(source.getSpeed()) == RPM && Math.abs(rolls.a().getSpeed()) == RPM
                && rolls.a().drive().equals("inward"), "supply drive " + rolls.a().readout().getString());
        }).thenExecute(() -> {
            line.level.removeBlock(stop, false);
            line.arm();
            line.stock(2);
        }).thenWaitUntil(() -> {
            goods.receive();
            h.assertTrue(goods.deliveredGrit >= cost, "waiting for " + cost + " grit, have " + goods.deliveredGrit);
        }).thenExecute(() -> {
            line.level.setBlockAndUpdate(stop, Blocks.REDSTONE_BLOCK.defaultBlockState());
            LOGGER.info("MIX784 grit threshold fitting={} tick={} grit={} drill_SU={} rolls_SU={}",
                fitting, h.getTick() - line.start, goods.deliveredGrit, RPM * source.calculateStressApplied(),
                RPM * rolls.a().calculateStressApplied());
            line.finish();
            LOGGER.info("MIX784 first_56_grit_ticks={}", goods.fittingThreshold);
            var paid = new MixingHouseSupplies(h).nextPair(line.barrel(false).removeItem(0, 3), goods.deliveredGrit, fitting);
            h.assertTrue(goods.deliveredGrit - paid.surplusGrit() == cost, "wrong grit bill");
            goods.deliveredGrit = paid.surplusGrit();
            neighbor.installPair(fitting ? line.fit(paid.goods(), jig) : paid.goods());
            neighbor.grow(3);
            MixingOrderGameTests.configure(h, neighbor.lot, neighbor.plan, "dirt");
        }).thenWaitUntil(neighbor::ready).thenExecute(() -> {
            line.ready();
            line.arm();
            neighbor.arm();
            line.stock(1);
            neighbor.extra(true).setItem(0, new ItemStack(Items.SAND));
            neighbor.extra(true).setItem(1, new ItemStack(Items.GRAVEL));
            neighbor.extra(true).setItem(2, new ItemStack(Items.CLAY_BALL));
        }).thenExecuteFor(260, goods::receive).thenExecute(() -> {
            line.ready();
            neighbor.ready();
            line.finish();
            neighbor.finish();
            h.assertTrue(neighbor.extra(false).countItem(Items.DIRT) == 2 && neighbor.extra(true).isEmpty()
                && neighbor.barrel(false).isEmpty() && neighbor.barrel(true).isEmpty()
                && WorkshopShipment.selection(line.level, neighbor.lot, neighbor.plan).equals("dirt")
                && WorkshopShipment.selection(line.level, line.lot, line.plan).equals("brass"),
                "two copies did not keep their own filters and goods");
            // Each stone returns one gravel, one or two grit and at most one bone meal.
            int totalGrit = goods.deliveredGrit + cost;
            h.assertTrue(source.isPaused() && goods.gravel <= totalGrit && totalGrit <= 2 * goods.gravel
                && goods.meal <= goods.gravel && goods.gravel == VillageSchematics.completed(rolls.a(), "crushing"),
                "unfinished or repeated roll");
            LOGGER.info("MIX784 surplus grit={} gravel={} bone_meal={} in_crucible={}",
                goods.deliveredGrit, goods.gravel, goods.meal, source.totalCobble());
            h.assertTrue(line.port(true) == inlet && line.port(false) == outlet && line.barrel(false).countItem(brass) == 3,
                "making the next pair displaced a port or stopped the first line");
        }).thenSucceed();
    }
}
