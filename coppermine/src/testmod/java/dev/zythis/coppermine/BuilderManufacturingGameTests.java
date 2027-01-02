package dev.zythis.coppermine;

import static dev.zythis.coppermine.AdvancedWorksGameTests.item;
import static net.minecraft.world.item.Items.*;

import com.mojang.logging.LogUtils;
import java.util.LinkedHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** One assignment. No fixture calls into production, placement, or the workshop's transfer loop. */
@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class BuilderManufacturingGameTests {
    private static final String BATCH = "builder_manufacturing";

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void stationTableBuildsFromResources(GameTestHelper h) {
        build(h, false, false, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void stationRefineryBuildsFromResources(GameTestHelper h) {
        build(h, false, false, true);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileTableBuildsFromResources(GameTestHelper h) {
        build(h, false, true, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileRefineryBuildsFromResources(GameTestHelper h) {
        build(h, false, true, true);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void stationTableUpgradesFromResources(GameTestHelper h) {
        build(h, true, false, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void stationRefineryUpgradesFromResources(GameTestHelper h) {
        build(h, true, false, true);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileTableUpgradesFromResources(GameTestHelper h) {
        build(h, true, true, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 30000)
    public static void mobileRefineryUpgradesFromResources(GameTestHelper h) {
        build(h, true, true, true);
    }


    private static net.minecraft.nbt.CompoundTag plaque(WorkshopBuilderGameTests.Site s) {
        var pos = BlockPos.of(s.record().getLong(BuildingPlaque.KEY));
        s.player.setPos(Vec3.atBottomCenterOf(pos.relative(s.lot.forward().getOpposite())));
        s.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var door = new BuildingSession.Door(BuildingSession.Kind.PLAQUE, pos, s.level.dimension().location().toString(), "");
        s.h.assertTrue(WorkshopService.accessible(s.player, door, CompletedBuilding.find(s.level, s.id)), "plaque access");
        return WorkshopService.open(s.player, WorkshopService.inspect(s.player, s.id), door, 0, null);
    }

    private static void choosePlanks(WorkshopBuilderGameTests.Site s) {
        var menu = plaque(s);
        var setup = WorkshopService.inspect(s.player, s.id);
        int index = setup.jobs.stream().map(WorkshopRoutes.Job::key).toList().indexOf("log_boards");
        var preview = WorkshopService.act(s.player, new BuildingSession.Request(BuildingSession.Action.JOB, menu.getUUID("Session"), index, ""));
        s.h.assertTrue(preview.getCompound("Service").getBoolean("Confirm")
            && !WorkshopService.inspect(s.player, s.id).job.key().equals("log_boards"), "proposal");
        var response = WorkshopService.act(s.player, new BuildingSession.Request(BuildingSession.Action.CONFIRM, preview.getUUID("Session"), 0, ""));
        s.h.assertTrue(response.hasUUID("Session") && WorkshopService.inspect(s.player, s.id).job.key().equals("log_boards"),
            "confirm " + response.getString("Note"));
        WorkshopService.dismiss(s.player);
    }

    private static void delivered(WorkshopBuilderGameTests.Site s, int n) {
        int rear = s.barrel(5).countItem(OAK_PLANKS);
        s.h.assertTrue(s.barrel(0).isEmpty() && rear == n && s.boards() == n,
            "rear barrel " + rear + " · total including drawers " + s.boards() + " · expected " + n);
    }

    private static void build(GameTestHelper h, boolean upgrade, boolean mobile, boolean refinery) {
        String label = (upgrade ? "Up" : "New") + (mobile ? "Mobile" : "Fixed") + (refinery ? "Ref" : "Tab");
        var s = new WorkshopBuilderGameTests.Site(h, label, VillageBlueprint.SAWMILL, "timber", 5,
            mobile ? Direction.NORTH : Direction.SOUTH, mobile, false,
            new BlockPos(11, 1, mobile ? 16 : 8), new BlockPos(18, 2, 10), refinery);
        var drawer = s.drawer;
        if (upgrade) s.standing();
        var shaft = item("create:shaft");
        var cog = item("create:cogwheel");
        var sequence = h.startSequence().thenIdle(40);
        if (upgrade) sequence.thenExecute(() -> {
            // The lower shell is staged. Earn its configuration, operate it and leave the six boards where they arrived.
            var menu = plaque(s);
            h.assertTrue(menu.hasUUID("Session"), "IV plaque");
            WorkshopService.dismiss(s.player);
            SawmillServiceGameTests.commission(h, s.player, s.id);
            choosePlanks(s);
            s.barrel(0).setItem(0, new ItemStack(OAK_LOG));
        }).thenWaitUntil(() -> delivered(s, 6));
        sequence.thenExecute(() -> {
            if (upgrade) s.upgrade();
            else s.anchor();
            h.assertTrue(s.owed == (upgrade ? 11 : 177) && s.already == (upgrade ? 166 : 0), "survey " + s.owed);
            var design = new WorkshopPrint(VillageBlueprint.SAWMILL, 5, "timber");
            var lines = design.row(s.player, WorkshopPrint.earned(s.player)).getList("Materials", 8);
            int total = 0;
            for (var line : lines) total += Integer.parseInt(line.getAsString().split(" × ")[0]);
            h.assertTrue(total == 177 && lines.toString().contains("2 × Shaft") && lines.toString().contains("2 × Cogwheel"),
                "printed quantities " + lines);
            if (upgrade) {
                var survey = WaterMillPlan.survey(s.level, s.lot, s.plan);
                var added = survey.stream().map(net.minecraft.nbt.CompoundTag.class::cast)
                    .filter(c -> c.getString("State").equals("add") && !c.getString("Item").isEmpty()).count();
                h.assertTrue(added == 11, "shown additions " + added);
            }
            var raw = new LinkedHashMap<>(s.bill);
            if (upgrade) {
                h.assertTrue(raw.remove(DARK_OAK_PLANKS) == 5, "upgrade planks");
                raw.put(DARK_OAK_LOG, 2);
                if (refinery) {
                    h.assertTrue(raw.remove(GLASS) == 1, "upgrade glass");
                    raw.put(SAND, 12);
                }
            } else {
                h.assertTrue(raw.remove(shaft) == 2 && raw.remove(cog) == 2, "shaft and cog deficits");
                raw.put(item("create:andesite_alloy"), 2);
                raw.merge(OAK_PLANKS, 2, Integer::sum);
            }
            if (raw.size() > 20) h.assertTrue(drawer.installDrawer(new ItemStack(ProjectTableContent.BARREL_DRAWER.get())), "drawer");
            raw.forEach((part,n) -> {
                int max = part.getDefaultMaxStackSize();
                for (int left = n; left > 0; left -= max)
                    AdvancedWorksGameTests.put(drawer, BuiltInRegistries.ITEM.getKey(part).toString(), Math.min(left, max));
            });
            h.assertTrue(drawer.coordinator().size() == 0 && s.worker.batches() == 0, "prior work");
            assignWithPaper(s);
        }).thenWaitUntil(s::built).thenExecute(() -> {
            var expected = new LinkedHashMap<Item, Integer>();
            expected.put(upgrade ? DARK_OAK_PLANKS : shaft, upgrade ? 3 : 4);
            if (refinery && upgrade) expected.put(SAND, 11);
            if (s.bill.containsKey(WATER_BUCKET)) expected.put(BUCKET, s.bill.get(WATER_BUCKET));
            var actual = new LinkedHashMap<Item, Integer>();
            for (var e : drawer.spendableGroups()) actual.merge(e.getKey().getItem(), e.getValue().intValue(), Integer::sum);
            h.assertTrue(actual.equals(expected), "remaining " + actual + " expected " + expected);
            h.assertTrue(drawer.coordinator().size() == 0 && s.worker.batches() == (upgrade ? 2 : 3), "batches " + s.worker.batches());
            s.standing.forEach((at, entity) -> h.assertTrue(s.level.getBlockEntity(at) == entity, "replaced " + at));
            s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(2, 1, 0)));
            int dials = s.commission();
            LogUtils.getLogger().info("BUILDER_MADE {} already {} placed {} ticks {} batches {} left {} dials {}",
                label, s.already, s.owed, s.level.getGameTime() - s.began, s.worker.batches(), actual, dials);
        }).thenWaitUntil(s::running).thenExecute(() -> {
            if (!upgrade) Blueprints.refresh(s.player, s.plot);
            var setup = WorkshopService.inspect(s.player, s.id);
            h.assertTrue(setup != null, "missing service");
            long pastes = setup.line.nodes.stream().filter(n -> !n.ready()).count();
            if (upgrade) {
                h.assertTrue(setup.job.key().equals("log_boards") && pastes == 0, "lost IV settings · "
                    + setup.job.key() + " · remaining " + pastes);
            } else h.assertTrue(pastes == 10, "new routes " + pastes);
            s.register();
            if (!upgrade) choosePlanks(s);
            else h.assertTrue(WorkshopService.inspect(s.player, s.id).job.key().equals("log_boards"), "job lost");
            delivered(s, upgrade ? 6 : 0);
            s.player.setPos(Vec3.atBottomCenterOf(s.lot.local(2, 1, -2)));
            s.barrel(0).setItem(0, new ItemStack(OAK_LOG));
            LogUtils.getLogger().info("BUILDER_PASTES {} {}", label, pastes);
        }).thenWaitUntil(() -> delivered(s, upgrade ? 12 : 6))
            .thenExecute(() -> {
                LogUtils.getLogger().info("BUILDER_OUTPUT {} barrel {} total {} ticks {}", label,
                    s.barrel(5).countItem(OAK_PLANKS), s.boards(), s.level.getGameTime() - s.began);
                s.finish();
            });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4500)
    public static void soleAssignedArtisanRetainsThePaidRequest(GameTestHelper h) {
        finite(h, false);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4500)
    public static void changingThePaidRowNeverCreditsItsReplacement(GameTestHelper h) {
        finite(h, true);
    }

    private static void finite(GameTestHelper h, boolean edit) {
        var s = new WorkshopBuilderGameTests.Site(h, edit ? "Revised" : "Finisher", VillageBlueprint.SAWMILL,
            "timber", 5, Direction.SOUTH, false, false, new BlockPos(11, 1, 8), new BlockPos(18, 2, 10), true);
        var level = s.level;
        var table = s.drawer;
        var worker = s.worker;
        var book = table.coordinator();
        var issuer = java.util.UUID.randomUUID();
        var shaft = item("create:shaft");
        var alloy = item("create:andesite_alloy");
        var recipe = WorkshopPlanner.producersFor(level, shaft).stream().filter(p -> p.kind() == WorkshopPlanner.Kind.CRAFT
            && p.inputs().size() == 2 && p.inputs().stream().allMatch(i -> i.test(new ItemStack(alloy)))).findFirst().orElseThrow();
        var credit = ProductionMastery.paid(level, issuer, recipe);
        h.assertTrue(credit != null && table.installModule(new ItemStack(CoordinatorContent.MODULE.get())), "credit and Coordinator");
        var ledger = ProductionMastery.of(level.getServer());
        s.anchor();
        s.bill.remove(shaft);
        s.stock();
        s.put(alloy, 2);
        s.assign();
        var target = new ItemStack(shaft);
        long row = book.add(level, target, recipe.id(), false, 8, 0, true, issuer);
        var log = WorkshopPlanner.producersFor(level, DARK_OAK_PLANKS).stream()
            .filter(p -> p.kind() == WorkshopPlanner.Kind.CRAFT).findFirst().orElseThrow();
        long other = book.add(level, new ItemStack(DARK_OAK_PLANKS), log.id(), false, 3, 0, true, issuer);
        h.assertTrue(row > 0 && other > 0 && book.pause(other, true) && book.pause(row, true), "fixture orders");
        var station = (AdvancedRefineryEntity) level.getBlockEntity(table.getBlockPos());
        var marker = net.minecraft.core.component.DataComponents.CUSTOM_NAME;
        h.startSequence().thenWaitUntil(() -> h.assertTrue(worker.status().contains("paused"), s.info()))
            .thenExecute(() -> {
                h.assertTrue(!worker.dispatchPaid() && s.count(alloy) == 2, "charged paused row");
                book.pause(row, false);
            }).thenWaitUntil(() -> h.assertTrue(worker.dispatchPaid(), s.info()))
            .thenExecute(() -> {
                var job = worker.stationJob();
                h.assertTrue(job != null && job.orderId() == row && job.version() == 1 && issuer.equals(job.issuer())
                    && job.recipe().equals(recipe.id()) && s.count(alloy) == 0, "lost paid request");
                var motor = worker.getBlockPos().south();
                level.removeBlock(motor, false);
                worker.loadCustomOnly(worker.saveCustomOnly(level.registryAccess()), level.registryAccess());
                h.assertTrue(worker.stationJob().orderId() == row && issuer.equals(worker.productionIssuer())
                    && worker.stationJob().version() == 1 && worker.buildOrder() != null, "lost owner or order on load");
                if (edit) h.assertTrue(book.edit(level, row, target, recipe.id(), false, 7, 0, true, s.player.getUUID()), "edit");
                for (int i = 0; i < table.drawerSlots(); i++) {
                    int slot = ProjectTableEntity.GRID + i;
                    if (!table.drawerPreview(slot).isEmpty()) continue;
                    var filler = new ItemStack(BOOK, 64);
                    filler.set(marker, net.minecraft.network.chat.Component.literal("Blocked " + i));
                    table.setItem(slot, filler);
                }
                h.runAfterDelay(3, () -> RollCrusherGameTests.motor(level, motor, Direction.NORTH, 256));
            }).thenWaitUntil(() -> h.assertTrue(worker.status().contains("Output full"), s.info()))
            .thenExecute(() -> {
                var pending = book.standing(row);
                h.assertTrue(pending != null && pending.quantity() == (edit ? 7 : 8) && ledger.units(credit) == 0
                    && s.count(shaft) == 0 && station.holdsWorkerLease(worker.workerId()), "early credit");
                h.assertTrue(table.tryWithdrawMatching(stack -> stack.is(BOOK), 64).getCount() == 64, "clear one slot");
            }).thenWaitUntil(() -> h.assertTrue(worker.batches() == 1, s.info()))
            .thenExecute(() -> {
                for (int i = 0; i < table.drawerSlots(); i++) {
                    int slot = ProjectTableEntity.GRID + i;
                    if (table.drawerPreview(slot).is(BOOK)) table.setItem(slot, ItemStack.EMPTY);
                }
            }).thenWaitUntil(s::built).thenExecute(() -> {
                var remaining = book.standing(row);
                h.assertTrue(edit ? remaining != null && remaining.version() == 2 && remaining.quantity() == 7
                    : remaining == null, "paid down wrong row");
                h.assertTrue(book.size() == (edit ? 2 : 1) && book.orders(station).stream()
                    .anyMatch(o -> o.id() == other && o.quantity() == 3 && o.paused()), "other order changed");
                h.assertTrue(s.count(shaft) == 6 && ledger.units(credit) == 8 && worker.batches() == 1
                    && s.count(alloy) == 0, "paid or credited twice");
                s.finish();
            });
    }

    private enum Interrupt { REVOKE, REPLACE, CANCEL, REFILL }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 900)
    public static void kilnRechecksBuilderPermission(GameTestHelper h) { delayed(h, Interrupt.REVOKE); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 900)
    public static void kilnRechecksInstallation(GameTestHelper h) { delayed(h, Interrupt.REPLACE); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 900)
    public static void kilnRechecksCancelledAssignment(GameTestHelper h) { delayed(h, Interrupt.CANCEL); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 900)
    public static void kilnRechecksPlayerHelp(GameTestHelper h) { delayed(h, Interrupt.REFILL); }

    /** Deliberately interrupt between request and charge. A fresh assignment is needed only after cancel or replacement. */
    private static void delayed(GameTestHelper h, Interrupt interrupt) {
        var s = new WorkshopBuilderGameTests.Site(h, "Kiln" + interrupt, VillageBlueprint.SAWMILL, "timber",
            5, Direction.SOUTH, false, false, new BlockPos(11, 1, 8), new BlockPos(18, 2, 10), true);
        var plant = (AdvancedRefineryEntity) s.level.getBlockEntity(s.drawer.getBlockPos());
        s.standing();
        h.startSequence().thenIdle(40).thenExecute(() -> {
            s.upgrade();
            s.bill.remove(GLASS);
            s.stock();
            s.assign();
        }).thenWaitUntil(() -> h.assertTrue(s.owed() == 1 && s.worker.status().contains("Glass"), s.info()))
            .thenExecute(() -> {
                s.put(SAND, 12);
                var status = s.worker.buildOrder().advance(s.player, s.worker, plant);
                h.assertTrue(status.contains("Waiting for the refinery kiln") && s.count(SAND) == 12, status);
                switch (interrupt) {
                    case REVOKE -> s.player.setGameMode(net.minecraft.world.level.GameType.ADVENTURE);
                    case REPLACE -> plant.getPersistentData().putUUID("ConstructionStation", java.util.UUID.randomUUID());
                    case CANCEL -> s.worker.assignConstruction(s.player);
                    case REFILL -> s.put(GLASS, 1);
                }
            }).thenIdle(30).thenExecute(() -> {
                h.assertTrue(s.count(SAND) == 12 && s.count(GLASS) == 0, interrupt + " spent against a stale drawing");
                if (interrupt == Interrupt.REFILL) h.assertTrue(s.owed() == 0, s.info());
                else {
                    h.assertTrue(s.owed() == 1, "unexpected placement");
                    if (interrupt == Interrupt.REVOKE) s.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    else s.assign();
                }
            }).thenWaitUntil(s::built).thenIdle(30).thenExecute(() -> {
                h.assertTrue(s.count(SAND) == (interrupt == Interrupt.REFILL ? 12 : 11) && s.count(GLASS) == 0,
                    "wrong retry count " + s.count(SAND) + " · " + s.count(GLASS));
                s.finish();
            });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 6000)
    public static void rotatedPrivatePrintCountsStackCoverDoorAndWater(GameTestHelper h) {
        var s = new WorkshopBuilderGameTests.Site(h, "JoinedBill", VillageBlueprint.MILL_HOUSE, "automatic", 3, Direction.SOUTH, false);
        s.ornate = true;
        s.original();
        h.startSequence().thenWaitUntil(s::originalRuns).thenExecute(() -> {
            s.copy();
            s.priceOrnaments();
            var row = SchematicShelf.catalog(s.player).getList("Rows", 10).stream().map(net.minecraft.nbt.CompoundTag.class::cast)
                .filter(r -> r.getBoolean(WorkshopDesign.KEY)).findFirst().orElseThrow();
            var printed = row.getList("Materials", 8).stream().map(net.minecraft.nbt.Tag::getAsString).toList();
            int total = 0;
            for (var entry : s.bill.entrySet()) {
                var name = entry.getKey() == WATER_BUCKET ? "Water bucket" : entry.getKey().getDescription().getString();
                String line = entry.getValue() + " × " + name;
                h.assertTrue(printed.contains(line), "expected " + line + " on " + printed);
                total += entry.getValue();
            }
            s.bill.put(SMOOTH_STONE_SLAB, 1);
            s.bill.put(CANDLE, 2);
            s.stock();
            s.assign();
            var job = s.worker.buildOrder();
            var site = job.currentWorkshop(s.player, s.worker, s.drawer);
            var required = WorkshopBuilder.parts(s.level, site, job, site.cells(), java.util.Set.of());
            var need = WorkshopBuilder.shortages(s.player, site, job, s.drawer);
            h.assertTrue(total == required.size() && need.size() == 2
                && need.contains("1 × Smooth Stone Slab") && need.contains("1 × Candle"), "units " + required.size() + "/" + total + " short " + need);
        }).thenWaitUntil(() -> h.assertTrue(s.worker.status().contains("1 more Smooth Stone Slab"), s.info()))
            .thenExecute(() -> {
                h.assertTrue(s.count(SMOOTH_STONE_SLAB) == 1 && s.count(CANDLE) == 2, "partial position spent");
                s.put(SMOOTH_STONE, 3);
            }).thenWaitUntil(() -> h.assertTrue(s.worker.status().contains("1 more Candle") && s.worker.batches() == 1, s.info()))
            .thenExecute(() -> {
                h.assertTrue(s.count(SMOOTH_STONE_SLAB) == 5 && s.count(SMOOTH_STONE) == 0, "batch overrun");
                s.put(CANDLE, 1);
            }).thenWaitUntil(s::built).thenExecute(() -> {
                h.assertTrue(s.count(SMOOTH_STONE_SLAB) == 5 && s.worker.batches() == 1, "repeated slab request");
                s.bill.remove(SMOOTH_STONE_SLAB);
                s.paid("private material reconciliation");
                s.finish();
            });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void privateMillGearboxAcrossX(GameTestHelper h) {
        gearbox(h, VillageBlueprint.MILL_HOUSE, Direction.SOUTH, Direction.Axis.X);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void privateMillGearboxAcrossZ(GameTestHelper h) {
        gearbox(h, VillageBlueprint.MILL_HOUSE, Direction.EAST, Direction.Axis.Z);
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 5000)
    public static void privateWashGearboxAcrossY(GameTestHelper h) {
        gearbox(h, VillageBlueprint.WASH_HOUSE, Direction.SOUTH, Direction.Axis.Y);
    }

    private static void gearbox(GameTestHelper h, VillageBlueprint family, Direction facing, Direction.Axis axis) {
        var s = new WorkshopBuilderGameTests.Site(h, "Private" + axis, family, "automatic", 3, facing, false,
            family == VillageBlueprint.MILL_HOUSE, facing == Direction.EAST ? new BlockPos(8, 1, 11) : new BlockPos(11, 1, 8),
            new BlockPos(18, 2, 10));
        s.original();
        var gear = axis.isHorizontal() ? com.simibubi.create.AllItems.VERTICAL_GEARBOX.get() : item("create:gearbox");
        String label = gear.getDescription().getString();
        h.startSequence().thenWaitUntil(s::originalRuns).thenExecute(() -> {
            s.copy();
            var row = SchematicShelf.catalog(s.player).getList("Rows", 10).stream().map(net.minecraft.nbt.CompoundTag.class::cast)
                .filter(r -> r.getBoolean(WorkshopDesign.KEY)).findFirst().orElseThrow();
            var gears = s.drawn.stream().filter(c -> com.simibubi.create.AllBlocks.GEARBOX.has(c.sample())
                && c.sample().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS) == axis).toList();
            String line = gears.size() + " × " + label;
            h.assertTrue(!gears.isEmpty() && gears.stream().allMatch(c -> c.label(false).equals(label))
                && row.getList("Materials", 8).stream().anyMatch(l -> l.getAsString().equals(line)), line + " on " + row);
            h.assertTrue(s.bill.remove(gear) == gears.size(), "wrong placement cost");
            s.stock();
            s.assign();
            var job = s.worker.buildOrder();
            var need = WorkshopBuilder.shortages(s.player, job.currentWorkshop(s.player, s.worker, s.drawer), job, s.drawer);
            h.assertTrue(need.equals(java.util.List.of(line)), "did not ask for the quoted part " + need);
            s.put(gear, gears.size());
            s.bill.put(gear, gears.size());
        }).thenWaitUntil(s::built).thenExecute(() -> {
            s.paid("private " + axis);
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4500)
    public static void spareSawPaysForInstalledShafts(GameTestHelper h) { saw(h, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 4500)
    public static void fittedSawPaysForInstalledShafts(GameTestHelper h) { saw(h, true); }

    private static void assignWithPaper(WorkshopBuilderGameTests.Site s) {
        var player = s.player;
        var at = s.worker.getBlockPos();
        player.setPos(Vec3.atBottomCenterOf(at.east(2)));
        player.setShiftKeyDown(false);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        player.setItemInHand(hand, new ItemStack(PAPER));
        var hit = new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(at).add(.5, 0, 0), Direction.EAST, at, false);
        var result = player.gameMode.useItemOn(player, s.level, player.getMainHandItem(), hand, hit);
        s.h.assertTrue(result.consumesAction() && s.worker.buildOrder() != null, "paper assignment " + result);
        s.began = s.level.getGameTime();
    }

    private static void saw(GameTestHelper h, boolean fitted) {
        var s = new WorkshopBuilderGameTests.Site(h, fitted ? "FitSaw" : "SpareSaw", 5, Direction.SOUTH, false);
        var shaft = item("create:shaft");
        var alloy = item("create:andesite_alloy");
        var saw = item("create:mechanical_saw");
        s.anchor();
        h.assertTrue(s.bill.remove(shaft) == 2 && s.bill.get(saw) == 1, "two shafts and one installed saw");
        s.stock();
        s.put(alloy, 1);
        if (fitted) s.worker.tool.setStackInSlot(0, new ItemStack(saw));
        else s.put(saw, 1);
        assignWithPaper(s);
        var yield = new int[1];
        h.startSequence().thenWaitUntil(() -> h.assertTrue(s.worker.dispatchPaid(), s.worker.status()))
            .thenExecute(() -> {
                var cut = WorkshopPlanner.producer(s.level, s.worker.paidRecipe());
                h.assertTrue(cut.kind() == WorkshopPlanner.Kind.PROCESS && cut.outputs().getFirst().is(shaft)
                    && s.count(alloy) == 0 && s.worker.fittedTool().is(saw), "paid cut " + cut.id());
                yield[0] = cut.outputs().getFirst().getCount();
            }).thenWaitUntil(s::built).thenExecute(() -> {
                h.assertTrue(s.worker.batches() == 1 && s.worker.fittedTool().is(saw) && s.count(shaft) == yield[0] - 2
                    && s.drawer.coordinator().size() == 0, "installed shafts and retained saw");
                s.paid("cut with " + (fitted ? "fitted" : "spare") + " saw");
                s.finish();
            });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 6000)
    public static void washUpgradeMakesPrismarine(GameTestHelper h) { upgradeTrim(h, true, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 24000)
    public static void mobileWashUpgradeMakesPrismarine(GameTestHelper h) { upgradeTrim(h, true, true); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 6000)
    public static void mixingUpgradeWaxesCutCopper(GameTestHelper h) { upgradeTrim(h, false, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 24000)
    public static void mobileMixingCompletesShortCourse(GameTestHelper h) { upgradeTrim(h, false, true); }

    private static void upgradeTrim(GameTestHelper h, boolean wash, boolean mobile) {
        var family = wash ? VillageBlueprint.WASH_HOUSE : VillageBlueprint.MIX_HOUSE;
        var s = new WorkshopBuilderGameTests.Site(h, "Trim" + (wash ? "W" : "M") + (mobile ? "Fly" : "Dock"),
            family, wash ? "assay" : "brass", wash ? 5 : 4, mobile ? Direction.NORTH : Direction.SOUTH, mobile);
        var part = wash ? PRISMARINE : WAXED_CUT_COPPER;
        var raw = wash ? PRISMARINE_SHARD : CUT_COPPER;
        s.standing();
        h.startSequence().thenIdle(40).thenExecute(() -> {
            s.upgrade();
            int bill = s.bill.get(part);
            h.assertTrue(bill > 1, "partially stocked trim course");
            s.bill.put(part, bill - 1);
            s.stock();
            s.bill.put(part, bill);
            s.put(raw, wash ? 4 : 1);
            if (!wash) {
                s.put(HONEYCOMB, 1);
                s.put(WAXED_COPPER_BLOCK, 3);
            }
            assignWithPaper(s);
        }).thenWaitUntil(s::built).thenExecute(() -> {
            h.assertTrue(s.worker.batches() == 1 && s.drawer.coordinator().size() == 0
                && s.count(raw) == 0 && s.count(STONE_BRICKS) == 0, "one trim batch, no paving or manual order");
            if (!wash) h.assertTrue(s.count(HONEYCOMB) == 0 && s.count(WAXED_COPPER_BLOCK) == 3,
                "paid for wax and left the three blocks alone");
            s.paid("manufactured trim");
            s.finish();
        });
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 6000)
    public static void soleArtisanFabricatesAndInstallsUpgradeDrive(GameTestHelper h) {
        var s = new WorkshopBuilderGameTests.Site(h, "MillMaker", 5, Direction.SOUTH, false);
        var advanced = item("coppermine:advanced_compact_water_mill");
        var mill = item("coppermine:compact_water_mill");
        var gearbox = item("create:gearbox");
        s.standing();
        h.startSequence().thenIdle(40).thenExecute(() -> {
            s.upgrade();
            h.assertTrue(s.bill.remove(advanced) == 1, "one more mill in V");
            s.stock();
            s.put(mill, 4);
            s.put(gearbox, 4);
            s.put(WATER_BUCKET, 1);
            Copperline.data(s.player).putInt("FabricationKnowledge", IntegrationPlan.Mastery.GEARED.bit);
            assignWithPaper(s);
        }).thenWaitUntil(() -> h.assertTrue(s.worker.pendingUnits(new ItemStack(advanced)) == 1, s.worker.status()))
            .thenExecute(() -> h.assertTrue(s.count(mill) == 0 && s.count(gearbox) == 0
                && s.count(WATER_BUCKET) == 0 && s.count(BUCKET) == 1, "exact geared charge and bucket return"))
            .thenWaitUntil(s::built).thenExecute(() -> {
                h.assertTrue(s.worker.batches() == 1 && s.drawer.coordinator().size() == 0
                    && s.count(advanced) == 0 && s.count(BUCKET) == 1, "drive installed, bucket returned once");
                s.standing.forEach((at, entity) -> h.assertTrue(s.level.getBlockEntity(at) == entity, "replaced " + at));
                s.finish();
            });
    }
    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 6000)
    public static void cutWaxedBlocksForMixing(GameTestHelper h) { waxed(h, false, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 24000)
    public static void mobileCutWaxedBlocksForMixing(GameTestHelper h) { waxed(h, true, false); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 6000)
    public static void waitForFourthWaxedBlock(GameTestHelper h) { waxed(h, false, true); }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 24000)
    public static void mobileWaitForFourthWaxedBlock(GameTestHelper h) { waxed(h, true, true); }

    private static void waxed(GameTestHelper h, boolean mobile, boolean shortOne) {
        var s = new WorkshopBuilderGameTests.Site(h, "Wax" + (mobile ? "Fly" : "Dock") + (shortOne ? "3" : "4"),
            VillageBlueprint.MIX_HOUSE, "brass", 4, mobile ? Direction.NORTH : Direction.SOUTH, mobile);
        s.standing();
        var test = h.startSequence().thenIdle(40).thenExecute(() -> {
            s.upgrade();
            s.bill.compute(WAXED_CUT_COPPER, (it, n) -> n - 1);
            s.stock();
            s.put(WAXED_COPPER_BLOCK, shortOne ? 3 : 4);
            assignWithPaper(s);
        });
        if (shortOne) test.thenWaitUntil(() -> h.assertTrue(s.worker.status().contains(WAXED_COPPER_BLOCK.getDescription().getString()),
                s.worker.status() + " × " + s.count(WAXED_COPPER_BLOCK)))
            .thenIdle(30).thenExecute(() -> {
                h.assertTrue(s.worker.batches() == 0 && s.count(WAXED_COPPER_BLOCK) == 3, "unpaid until resupply");
                s.put(WAXED_COPPER_BLOCK, 1);
            });
        test.thenWaitUntil(() -> h.assertTrue(s.worker.pendingUnits(new ItemStack(WAXED_CUT_COPPER)) == 4,
                s.worker.status() + " × " + s.count(WAXED_COPPER_BLOCK)))
            .thenWaitUntil(s::built).thenExecute(() -> {
                h.assertTrue(s.worker.batches() == 1 && s.drawer.coordinator().size() == 0
                    && s.count(WAXED_COPPER_BLOCK) == 0 && s.count(COPPER_INGOT) == 0 && s.count(WAXED_CUT_COPPER) == 3,
                    "one direct cut, one installed, three spare");
                s.commission();
                s.prepare(s.lot, s.cells(s.stage));
            }).thenWaitUntil(s::running).thenExecute(() -> {
                s.register();
                s.finish();
            });
    }
    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 24000)
    public static void finishPartialPavingBeforeFlying(GameTestHelper h) {
        var s = new WorkshopBuilderGameTests.Site(h, "BrickFlight", VillageBlueprint.PRESS_HOUSE, "forge",
            2, Direction.NORTH, true);
        s.standing();
        h.startSequence().thenIdle(40).thenExecute(() -> {
            s.upgrade();
            h.assertTrue(s.bill.get(STONE_BRICKS) > 1, "partial paving");
            s.bill.compute(STONE_BRICKS, (it, n) -> n - 1);
            s.stock();
            s.put(STONE, 4);
            assignWithPaper(s);
        }).thenWaitUntil(s::built).thenExecute(() -> {
            h.assertTrue(s.worker.batches() == 1 && s.count(STONE) == 0 && s.count(STONE_BRICKS) == 3,
                "paid for one paving batch and kept the three extra bricks");
            s.finish();
        });
    }
}
