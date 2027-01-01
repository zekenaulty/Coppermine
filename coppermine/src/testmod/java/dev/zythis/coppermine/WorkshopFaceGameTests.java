package dev.zythis.coppermine;

import static dev.zythis.coppermine.BuildingSession.Action.*;
import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.WorkshopRoutes.*;
import static net.minecraft.core.Direction.*;

import com.simibubi.create.AllItems;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class WorkshopFaceGameTests {
    private static final String BATCH = "workshop_faces";

    private static Face route(Direction arm, Direction target, int rule, boolean take, int channel, Item item) {
        var port = new ConduitPort(ITEM, target, rule, target == arm.getOpposite() && rule == 0);
        port.insert = !take;
        port.extract = take;
        if (take) port.extractChannel = channel;
        else port.insertChannel = channel;
        var filter = take ? port.extractFilter : port.insertFilter;
        filter.matchComponents = true;
        filter.items[0] = new ItemStack(item);
        return new Face(arm, port);
    }

    private static final class Line {
        final ServerLevel level;
        final WorkshopLot lot;
        final BlockPos at;
        final Direction forward;
        final CopperlineConduitEntity pipe;
        final IntegratedKilnEntity kiln;
        final BarrelBlockEntity stock, output;
        CompoundTag state = new CompoundTag();

        Line(GameTestHelper h, Direction forward) {
            this(h, WorkshopLot.of(VillageBlueprint.PRESS_HOUSE, h.absolutePos(new BlockPos(10, 1, 8)), forward),
                1, 2, 2);
        }

        Line(GameTestHelper h, WorkshopLot lot, int x, int y, int z) {
            this.lot = lot;
            forward = lot.forward();
            level = h.getLevel();
            at = lot.local(x, y, z);
            var inlet = at.relative(forward.getOpposite());
            var store = at.relative(forward);
            level.setBlockAndUpdate(at.below(), IntegrationContent.KILN.get().defaultBlockState());
            level.setBlockAndUpdate(inlet, Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(store, Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(at, SolarThermalContent.CONDUIT.get().defaultBlockState());
            pipe = (CopperlineConduitEntity) level.getBlockEntity(at);
            kiln = (IntegratedKilnEntity) level.getBlockEntity(at.below());
            stock = (BarrelBlockEntity) level.getBlockEntity(inlet);
            output = (BarrelBlockEntity) level.getBlockEntity(store);
        }

        Face feed() { return route(forward.getOpposite(), forward, 0, true, 5, Items.RAW_IRON); }
        Face charge() { return route(DOWN, UP, 0, false, 5, Items.RAW_IRON); }
        Face collect() { return route(DOWN, DOWN, 0, true, 6, Items.IRON_INGOT); }
        Face store() { return route(forward, forward.getOpposite(), 0, false, 6, Items.IRON_INGOT); }

        Job job(Face... faces) {
            var target = new Target("kiln", at, "Fire iron", "Finished metal barrel", List.of(faces));
            return new Job("iron", "Iron ingots", List.of(target), List.of(at.below()));
        }

        WorkshopConnections read(Face... faces) {
            return new WorkshopConnections(level, lot, job(faces).targets(), Map.of(), state);
        }

        WorkshopConnections read() { return read(feed(), charge(), collect(), store()); }
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void bothKilnFacesOnOneArm(GameTestHelper h) {
        var l = new Line(h, SOUTH);
        var line = l.read();
        h.assertTrue(line.fault.isEmpty(), line.fault);
        h.assertTrue(line.sources.contains(new ConduitObservation.Endpoint(l.at, DOWN, DOWN, 0, 6)), "lost kiln outlet");
        var guide = WorkshopActions.describeRoute(line.nodes.getFirst(), null);
        h.assertTrue(guide.contains("down arm") && guide.contains(l.at.below().toShortString())
            && guide.contains("up face, rule 1 · send lime #6") && guide.contains("down face, rule 1 · take pink #7")
            && guide.contains("Finished metal barrel"), "ambiguous kiln directions " + guide);
        h.assertTrue(guide.contains("down arm → Integrated Kiln " + l.at.below().toShortString()
            + "\ndown face, rule 1 · take pink #7"), "outlet lost its neighbor on the next page");
        var shape = line.shape.getCompound("kiln");
        h.assertTrue(shape.getBoolean("down") && shape.getBoolean("down.down.0"), "legacy or remote key lost");
        line.write(line.nodes.getFirst(), null, false, true, l.state);
        h.assertTrue(l.read().configured(), "incomplete configuration");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void outletAloneCannotReadIntake(GameTestHelper h) {
        var l = new Line(h, EAST);
        var line = l.read(l.collect(), l.store());
        h.assertTrue(line.fault.isEmpty(), line.fault);
        line.write(line.nodes.getFirst(), null, false, true, l.state);
        h.assertFalse(l.pipe.port(ITEM, DOWN).active(), "wrote Take to the touching intake");
        h.assertTrue(l.read(l.collect(), l.store()).configured(), "single non-touching outlet lost");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void twoRulesOnOneMachineFace(GameTestHelper h) {
        var l = new Line(h, SOUTH);
        var second = route(DOWN, DOWN, 1, true, 7, Items.COPPER_INGOT);
        var other = route(SOUTH, NORTH, 1, false, 7, Items.COPPER_INGOT);
        var line = l.read(l.collect(), l.store(), second, other);
        h.assertTrue(line.fault.isEmpty(), line.fault);
        h.assertTrue(line.sources.contains(new ConduitObservation.Endpoint(l.at, DOWN, DOWN, 1, 7)), "lost rule 2");
        line.write(line.nodes.getFirst(), null, false, true, l.state);
        var registry = l.level.registryAccess();
        l.pipe.loadWithComponents(l.pipe.saveWithoutMetadata(registry), registry);
        l.pipe.portsChanged();
        var live = l.read(l.collect(), l.store(), second, other);
        h.assertTrue(live.configured(), "second rule lost");
        var swapped = l.read(second, l.store(), l.collect(), other);
        h.assertTrue(swapped.shape.equals(live.shape) && !swapped.snapshot.equals(live.snapshot),
            "a different repair index reused the old confirmation");
        var first = l.collect().read(l.pipe);
        first.speed = 6;
        var sibling = first.save(registry);
        var changed = second.read(l.pipe);
        changed.extractChannel = 6;
        live = l.read(l.collect(), l.store(), second, other);
        h.assertFalse(live.configured(), "first rule hid second channel");
        live.write(live.nodes.getFirst(), second, false, false, l.state);
        h.assertTrue(changed.extractChannel == 7 && first.save(registry).equals(sibling)
            && l.read(l.collect(), l.store(), second, other).configured(), "repair crossed rule boundary");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void wrongKilnRoleAndUnownedRulesRefuseWithoutWriting(GameTestHelper h) {
        var l = new Line(h, SOUTH);
        var read = l.read();
        h.assertTrue(read.fault.isEmpty() && l.pipe.routes(ITEM, DOWN).size() == 1, "inspection created a route");
        h.assertFalse(l.read(l.feed(), l.charge(), l.collect(), l.collect(), l.store()).fault.isEmpty(),
            "duplicate port accepted");
        var handler = l.level.getCapability(Capabilities.ItemHandler.BLOCK, l.at.below(), UP);
        h.assertTrue(handler != null, "missing positive control");
        var wrong = route(DOWN, UP, 0, true, 6, Items.IRON_INGOT);
        h.assertTrue(l.read(wrong, l.store()).fault.contains("up face, rule 1"), "Take from a non-null intake");
        l.kiln.configure(MachineItemSides.Face.TOP, MachineItemSides.Mode.FUEL);
        h.assertTrue(l.level.getCapability(Capabilities.ItemHandler.BLOCK, l.at.below(), UP) != null
            && !l.read().fault.isEmpty(), "raw iron offered to fuel bay");
        l.kiln.resetSides();
        var unrelated = l.pipe.rule(ITEM, DOWN, EAST, 2);
        unrelated.insert = true;
        unrelated.insertChannel = 12;
        l.pipe.portsChanged();
        var saved = unrelated.save(l.level.registryAccess());
        h.assertTrue(!l.read().fault.isEmpty() && saved.equals(unrelated.save(l.level.registryAccess())),
            "extra rule taken over");
        unrelated.insert = false;
        unrelated.priority = 16;
        l.pipe.portsChanged();
        read = l.read();
        h.assertTrue(read.fault.isEmpty(), read.fault);
        read.write(read.nodes.getFirst(), null, false, true, l.state);
        h.assertTrue(unrelated.priority == 16 && !unrelated.active() && l.read().configured(), "idle rule overwritten");
        var extra = l.forward.getClockWise();
        l.level.setBlockAndUpdate(l.at.relative(extra), Blocks.BARREL.defaultBlockState());
        var bypass = l.pipe.rule(ITEM, extra, UP, 4);
        bypass.insert = true;
        bypass.insertChannel = 6;
        l.pipe.portsChanged();
        h.assertFalse(l.read().configured(), "unowned receiver can divert the product");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH)
    public static void pausedLessonReloadAndSingleRepairKeepTheSibling(GameTestHelper h) {
        var l = new Line(h, EAST);
        var level = l.level;
        var registry = level.registryAccess();
        var line = l.read();
        line.write(line.nodes.getFirst(), null, true, true, l.state);
        var pipe = l.pipe;
        var saved = pipe.saveWithoutMetadata(registry);
        pipe.loadWithComponents(saved, registry);
        pipe.portsChanged();
        l.state = l.state.copy();
        h.assertTrue(l.read().configured() && pipe.routes(ITEM, DOWN).stream().noneMatch(ConduitPort::active),
            "paused settings lost or opened on reload");
        var outlet = l.collect().read(pipe);
        h.assertTrue(outlet.extractChannel == 6 && !outlet.extract, "missing parked output");
        var parked = l.read().nodes.getFirst();
        var detail = WorkshopActions.describeRoute(parked, parked.target().faces().get(2));
        h.assertTrue(detail.startsWith("Take Iron Ingot from Integrated Kiln")
            && detail.contains("stored take (off) pink #7 Iron Ingot") && detail.contains("Plan · take pink #7"),
            "inactive filter presented as a live route " + detail);
        outlet.extractChannel = 8;
        h.assertFalse(l.read().configured(), "edit to secondary rule retained staged credit");
        outlet.extractChannel = 6;
        line = l.read();
        line.write(line.nodes.getFirst(), null, false, true, l.state);
        h.assertTrue(l.read().configured(), "could not resume");
        l.state.put("Learned", line.shape.copy());
        h.assertFalse(l.read(l.collect(), l.store()).shape.equals(line.shape), "a new face inherited the wrong lesson");
        var sibling = pipe.port(ITEM, DOWN);
        sibling.priority = 23;
        sibling.cursor = 3;
        outlet.speed = 7;
        h.assertTrue(l.read().configured(), "working alternatives rejected");
        outlet.extractChannel = 2;
        outlet.cursor = 9;
        var hardware = new ConduitHardware.Key(DOWN, ITEM, 6);
        pipe.hardwareChanged(pipe.hardware().with(hardware, 1));
        line = l.read();
        h.assertFalse(line.configured(), "damage hidden by correct sibling");
        var node = line.nodes.getFirst();
        line.write(node, node.target().faces().get(2), false, false, l.state);
        h.assertTrue(l.read().configured() && sibling.priority == 23 && sibling.cursor == 3 && outlet.cursor == 9
                && pipe.hardware().count(hardware) == 1, "repair changed another route, cursor or installed part");
        h.succeed();
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 520)
    public static void paidKilnShipmentWaitsForRotatedReceiver(GameTestHelper h) {
        var b = new DirectMillGameTests.Build(h, VillageBlueprint.BLAST_HOUSE, 3);
        var lot = WorkshopLot.of(b.family, b.first.local(4, 0, 1), EAST);
        var base = b.tier(3);
        b.install(lot, base);
        var l = new Line(h, lot, -1, 8, 6);
        l.pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
        var job = l.job(l.feed(), l.charge(), l.collect(), l.store());
        var copper = new Job("copper", "Copper ingots", List.of(
            new Target("kiln", l.at, "Fire copper", "Finished metal barrel", List.of(
                route(WEST, EAST, 0, true, 5, Items.RAW_COPPER),
                route(DOWN, UP, 0, false, 5, Items.RAW_COPPER),
                route(DOWN, DOWN, 0, true, 6, Items.COPPER_INGOT),
                route(EAST, WEST, 0, false, 6, Items.COPPER_INGOT)))), job.work());
        var plan = new WorkshopPlan(base.family(), base.stage(), base.branch(), base.plan(), base.proofs(), false,
            new Source((level, site, stage) -> List.of(job, copper)));
        var lesson = new Lesson(b, new WorkshopSetup.Site(UUID.randomUUID(), lot, plan, new CompoundTag(), UUID.randomUUID()));
        h.runAfterDelay(40, () -> fire(h, b, l, job, plan, lesson));
    }

    private static void fire(GameTestHelper h, DirectMillGameTests.Build b, Line l, Job job, WorkshopPlan plan, Lesson lesson) {
        var setup = lesson.read();
        h.assertTrue(setup.structure.isEmpty(), "structure " + setup.structure);
        h.assertTrue(setup.line.fault.isEmpty(), "routes " + setup.line.fault);
        WorkshopCommission.supply(b.player, setup, false);
        h.assertTrue(setup.unsafe().isEmpty(), "preflight " + setup.unsafe());
        h.assertFalse(lesson.sheet().isEmpty(), "missing plan");
        var service = WorkshopService.view(setup);
        var rows = service.getList("Targets", net.minecraft.nbt.Tag.TAG_COMPOUND);
        var entry = rows.getCompound(0);
        h.assertTrue(rows.size() == 1 && entry.getBoolean("CanPaste")
            && entry.getString("Faces").contains("Finished metal barrel (covered)")
            && entry.getString("Faces").contains("down arm → Integrated Kiln")
            && entry.getString("Faces").contains("up face, rule 1 · send lime #6")
            && entry.getString("Faces").contains("down face, rule 1 · take pink #7"), "split paste or hidden face");
        var reply = lesson.click(PASTE, 0, false);
        h.assertTrue(lesson.read().trained() && lesson.read().ready() && lesson.sheet().isEmpty(),
            "one paste should configure both ports and file the plan " + reply.note());
        var registry = l.level.registryAccess();
        l.pipe.loadWithComponents(l.pipe.saveWithoutMetadata(registry), registry);
        l.pipe.portsChanged();
        h.assertTrue(l.read().configured(), "remote face lost across block entity reload");
        var id = UUID.randomUUID();
        var ticket = new CompoundTag();
        ticket.putUUID(WorkshopTrial.KEY, id);
        ticket.putString(WorkshopShipment.JOB, job.key());
        for (int i = 0; i < l.output.getContainerSize(); i++) l.output.setItem(i, new ItemStack(Items.STONE, 64));
        WorkshopShipment.start(l.level, l.lot, plan, ticket);
        h.startSequence().thenIdle(2).thenExecute(() -> {
            l.kiln.setItem(IntegratedKilnEntity.baySlot(IntegratedKilnEntity.FUEL, 0), new ItemStack(Items.CHARCOAL));
            l.stock.setItem(0, new ItemStack(Items.RAW_IRON));
        }).thenWaitUntil(() -> h.assertTrue(l.kiln.countItem(Items.IRON_INGOT) == 1, "no fired iron"))
          .thenIdle(25).thenExecute(() -> {
            h.assertTrue(l.stock.isEmpty() && l.kiln.countItem(Items.RAW_IRON) == 0
                && l.kiln.countItem(Items.CHARCOAL) == 0 && l.kiln.countItem(Items.IRON_INGOT) == 1
                && l.output.countItem(Items.IRON_INGOT) == 0, "blocked stock lost or duplicated");
            var waiting = WorkshopShipment.remaining(l.level, id, job.key());
            h.assertTrue(waiting.equals("Waiting for the selected delivery."), "premature credit or no debit: " + waiting);
            var blocked = lesson.click(JOB, 1, false);
            h.assertTrue(blocked.preview() == null && blocked.note().contains("kiln") && lesson.read().job == job,
                "job switched under a blocked smelt " + blocked.note());
            l.output.removeItem(7, 64);
        }).thenWaitUntil(() -> h.assertTrue(l.output.countItem(Items.IRON_INGOT) == 1, "no delivery after relief"))
          .thenIdle(2).thenExecute(() -> {
            var waiting = WorkshopShipment.remaining(l.level, id, job.key());
            h.assertTrue(waiting.isEmpty() && l.output.getItem(7).is(Items.IRON_INGOT)
                && l.output.countItem(Items.STONE) == (l.output.getContainerSize() - 1) * 64
                && l.kiln.countItem(Items.IRON_INGOT) == 0 && l.stock.isEmpty(), "uncredited or misdirected " + waiting);
            WorkshopShipment.stop(l.level, id);
            var change = lesson.click(JOB, 1, false);
            h.assertTrue(change.preview() != null && lesson.read().job == job
                && change.note().contains("down face, rule 1"), "no face preview " + change.note());
            lesson.click(JOB, 1, true);
            h.assertTrue(lesson.read().ready() && lesson.read().job.key().equals("copper")
                && l.collect().read(l.pipe).extractFilter.items[0].is(Items.COPPER_INGOT)
                && l.charge().read(l.pipe).insertFilter.items[0].is(Items.RAW_COPPER)
                && l.output.countItem(Items.IRON_INGOT) == 1, "lost custody or stale selection");
        }).thenSucceed();
    }

    // Keep the real press, selector checks and installed jobs. Split the ordinary
    // stock rule in the test drawing only so one arm services two barrel faces.
    private static Job splitStock(Job job) {
        var targets = new java.util.ArrayList<>(job.targets());
        var stock = targets.getFirst();
        var face = stock.faces().getFirst();
        var both = face.settings();
        var take = PressingHouseJobs.face(face.arm(), both.extractChannel,
            List.of(both.extractFilter.items[0]), 0, List.of());
        var send = PressingHouseJobs.face(face.arm(), 0, List.of(), both.insertChannel,
            List.of(both.insertFilter.items[0]));
        targets.set(0, new Target(stock.key(), stock.pos(), stock.purpose(), stock.destination(),
            List.of(take, new Face(face.arm(), DOWN, 1, send.settings()))));
        return new Job(job.key(), job.product(), targets, job.work());
    }

    private record Lesson(DirectMillGameTests.Build build, WorkshopSetup.Site site) {
        WorkshopSetup read() { return WorkshopSetup.read(build.level, site, null); }

        WorkshopActions.Result click(BuildingSession.Action action, int index, boolean confirmed) {
            return WorkshopActions.run(build.player, read(), new WorkshopActions.Change(action, index), confirmed);
        }

        ItemStack sheet() {
            return build.player.getInventory().items.stream().filter(i -> WorkshopCommission.current(build.player, i, site))
                .findFirst().orElse(ItemStack.EMPTY);
        }
    }

    // Four actual press cycles, including two full stops before changing the job or repairing it.
    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 1200)
    public static void splitStockLessonReissueJobRepairAndRestore(GameTestHelper h) {
        var b = new DirectMillGameTests.Build(h, VillageBlueprint.PRESS_HOUSE, 2);
        var base = b.tier(2);
        b.install(b.first, base);
        h.runAfterDelay(30, () -> checkLesson(h, b, base));
    }

    private static void checkLesson(GameTestHelper h, DirectMillGameTests.Build b, WorkshopPlan base) {
        var source = new Source((level, lot, stage) -> PressingHouseJobs.jobs(level, lot, stage).stream()
            .limit(2).map(WorkshopFaceGameTests::splitStock).toList());
        var plan = new WorkshopPlan(base.family(), base.stage(), base.branch(), base.plan(), base.proofs(), false, source);
        var lesson = new Lesson(b, new WorkshopSetup.Site(UUID.randomUUID(), b.first, plan, new CompoundTag(), UUID.randomUUID()));
        var setup = lesson.read();
        h.assertTrue(setup.unsafe().isEmpty(), setup.unsafe());
        var pipe = setup.line.nodes.getFirst().pipe();
        pipe.setFacade(Blocks.STONE_BRICKS.defaultBlockState());
        var registry = b.level.registryAccess();
        WorkshopCommission.supply(b.player, setup, false);
        h.assertFalse(lesson.sheet().isEmpty(), "no plan");
        h.assertTrue(lesson.click(RESTORE, 0, false).preview() == null && lesson.click(JOB, 1, false).preview() == null,
            "bulk setup before lesson");
        var paste = lesson.click(PASTE, 0, false);
        var stock = lesson.read().line.nodes.getFirst();
        h.assertTrue(stock.ready() && pipe.routes(ITEM, NORTH).size() == 2
            && pipe.routes(ITEM, NORTH).stream().noneMatch(ConduitPort::active), "first paste " + paste.note());
        h.assertTrue(lesson.click(PASTE, 0, false).note().contains("already"), "repeated staged paste");
        var lost = lesson.sheet().copy();
        lesson.sheet().setCount(0);
        pipe.loadWithComponents(pipe.saveWithoutMetadata(registry), registry);
        pipe.portsChanged();
        lesson.click(REISSUE, 0, false);
        h.assertTrue(!lesson.sheet().isEmpty() && !WorkshopCommission.current(b.player, lost, lesson.site)
            && lesson.read().line.nodes.getFirst().ready(), "lost progress or retained old authority");
        for (int i = 1; i < setup.line.nodes.size(); i++) lesson.click(PASTE, i, false);
        h.assertTrue(lesson.read().trained() && lesson.read().ready() && lesson.sheet().isEmpty(), "could not file");
        var take = pipe.port(ITEM, NORTH);
        var send = pipe.rule(ITEM, NORTH, DOWN, 1);
        h.assertTrue(take.extract && send.insert && take.extractFilter.items[0].is(Items.COPPER_INGOT), "not armed together");
        // Exercise remembered routes before and after changing the filters. The
        // previous ingredient remains available throughout repair and restore.
        var store = b.barrel(b.first, 2, 1);
        store.setItem(0, new ItemStack(Items.COPPER_INGOT, 2));
        h.startSequence().thenWaitUntil(() -> h.assertTrue(store.countItem(AllItems.COPPER_SHEET.get()) == 2
            && store.countItem(Items.COPPER_INGOT) == 0 && lesson.read().order.busy.isEmpty(), "missing copper delivery"))
        .thenExecute(() -> {
            var preview = lesson.click(JOB, 1, false);
            h.assertTrue(preview.preview() != null && preview.note().contains("down face, rule 2")
                && take.extractFilter.items[0].is(Items.COPPER_INGOT), "unbound switch " + preview.note());
            lesson.click(JOB, 1, true);
            h.assertTrue(lesson.read().ready() && take.extractFilter.items[0].is(Items.GOLD_INGOT)
                && send.insertFilter.items[0].is(AllItems.GOLDEN_SHEET.get()), "wrong stock after switch");
            store.setItem(8, new ItemStack(Items.GOLD_INGOT));
            store.setItem(9, new ItemStack(Items.COPPER_INGOT, 3));
        }).thenWaitUntil(() -> h.assertTrue(store.countItem(AllItems.GOLDEN_SHEET.get()) == 1
            && lesson.read().order.busy.isEmpty(), "new job failed to deliver"))
        .thenExecute(() -> {
            checkRepair(h, lesson, pipe);
            h.assertTrue(store.countItem(Items.COPPER_INGOT) == 3 && store.countItem(Items.GOLD_INGOT) == 0,
                "used the previous job's stock");
            store.setItem(8, new ItemStack(Items.GOLD_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(store.countItem(AllItems.GOLDEN_SHEET.get()) == 2,
            "refitted second rule did not deliver"))
        .thenExecuteAfter(40, () -> h.assertTrue(store.countItem(Items.GOLD_INGOT) == 0
            && store.countItem(Items.COPPER_INGOT) == 3 && store.countItem(AllItems.COPPER_SHEET.get()) == 2
            && store.countItem(AllItems.GOLDEN_SHEET.get()) == 2, "stock changed after delivery")).thenSucceed();
    }

    private static void checkRepair(GameTestHelper h, Lesson lesson, CopperlineConduitEntity pipe) {
        var b = lesson.build();
        var registry = b.level.registryAccess();
        var take = pipe.port(ITEM, NORTH);
        var send = pipe.rule(ITEM, NORTH, DOWN, 1);
        take.speed = 6;
        send.insertChannel = 8;
        pipe.portsChanged();
        var rows = WorkshopService.view(lesson.read()).getList("Repairs", net.minecraft.nbt.Tag.TAG_COMPOUND);
        var first = rows.getCompound(0);
        var second = rows.getCompound(1);
        h.assertTrue(!first.getString("Key").equals(second.getString("Key"))
            && first.getString("State").equals("ready") && second.getString("State").equals("changed")
            && first.getString("Faces").contains("south face, rule 1")
            && second.getString("Faces").contains("down face, rule 2")
            && !second.getString("Faces").contains("south face, rule 1"), "repair rows alias the same rule");
        String detail = second.getString("Faces");
        h.assertTrue(first.getString("Purpose").startsWith("Take Gold Ingot from Barrel")
            && second.getString("Purpose").equals("Send Golden Sheet to Barrel")
            && detail.startsWith("Send Golden Sheet to Barrel (covered)")
            && detail.contains("custom send light gray #9") && detail.contains("Plan · send orange #2")
            && detail.contains("Connection · Take ingots"), "wrong direction at repair " + detail);
        var repair = lesson.click(REPAIR, 1, false);
        h.assertTrue(repair.preview() != null && repair.note().equals(detail) && repair.note().contains("down face, rule 2")
            && !repair.note().contains("south face, rule 1") && send.insertChannel == 8, "wrong repair preview " + repair.note());
        b.player.setGameMode(GameType.SPECTATOR);
        h.assertTrue(lesson.click(REPAIR, 1, true).note().contains("permission") && send.insertChannel == 8,
            "a changed permission allowed the repair");
        b.player.setGameMode(GameType.SURVIVAL);
        var extra = pipe.rule(ITEM, NORTH, DOWN, 2);
        extra.extract = true;
        extra.extractChannel = 15;
        pipe.portsChanged();
        var other = extra.save(registry);
        var conflict = WorkshopService.view(lesson.read()).getList("Repairs", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(1);
        h.assertTrue(!conflict.getBoolean("CanPaste") && conflict.getString("Fault").contains("down face, rule 3")
            && conflict.getString("Faces").contains("north arm → Barrel"), "ambiguous rule conflict");
        h.assertTrue(lesson.click(REPAIR, 1, false).note().contains("other rules") && send.insertChannel == 8
            && other.equals(extra.save(registry)), "adopted an unowned route");
        extra.extract = false;
        extra.priority = 18;
        pipe.portsChanged();
        h.assertTrue(lesson.click(REPAIR, 1, false).preview() != null, "missing fresh preview");
        lesson.click(REPAIR, 1, true);
        h.assertTrue(lesson.read().ready() && take.speed == 6 && send.insertChannel == 1, "sibling repair");
        send.insertChannel = 8;
        pipe.portsChanged();
        h.assertTrue(lesson.click(PASTE, 0, false).preview() != null, "custom overwrite without warning");
        lesson.click(PASTE, 0, true);
        h.assertTrue(lesson.read().ready() && take.speed == 6, "whole paste changed a working sibling");
        var restore = lesson.click(RESTORE, 0, false);
        h.assertTrue(restore.preview() != null && take.speed == 6 && restore.note().contains("down face, rule 2"),
            "restore applied before preview");
        lesson.click(RESTORE, 0, true);
        h.assertTrue(lesson.read().ready() && take.speed != 6 && send.insert && extra.priority == 18
            && pipe.facade() != null, "restore did not respect the covered connection");
    }

    @GameTest(template = "works_lot", batch = BATCH, timeoutTicks = 340)
    public static void paidSecondRuleHoldsChangesUntilDelivery(GameTestHelper h) {
        var b = new DirectMillGameTests.Build(h, VillageBlueprint.PRESS_HOUSE, 2);
        var base = b.tier(2);
        b.install(b.first, base);
        var at = b.first.local(-1, 8, 6);
        var other = b.other.local(-1, 8, 6);
        for (var pos : List.of(at, other))
            b.level.setBlockAndUpdate(pos, SolarThermalContent.CONDUIT.get().defaultBlockState());
        for (var pos : List.of(at.north(), at.south()))
            b.level.setBlockAndUpdate(pos, Blocks.BARREL.defaultBlockState());
        var stock = (BarrelBlockEntity) b.level.getBlockEntity(at.north());
        var goods = (BarrelBlockEntity) b.level.getBlockEntity(at.south());
        var neighbor = (CopperlineConduitEntity) b.level.getBlockEntity(other);
        neighbor.rule(ITEM, NORTH, DOWN, 1).priority = 11;
        var parts = List.of(new ItemStack(Items.COPPER_INGOT), new ItemStack(Items.IRON_INGOT));
        var input = PressingHouseJobs.face(NORTH, 10, parts, 0, List.of()).settings();
        input.precision(new ConduitPrecision(ConduitPrecision.Mode.RECIPE_RATIO, 1, 0, true, false,
            List.of(2, 1, 1, 1, 1, 1, 1, 1, 1)));
        var take = new Face(NORTH, DOWN, 1, input);
        var send = new Face(SOUTH, UP, 1, PressingHouseJobs.face(SOUTH, 0, List.of(), 10, parts).settings());
        var bin = new Target("pair", at, "Send a pair and a single", "Receiver", List.of(take, send));
        var source = new Source((level, lot, stage) -> List.of(
            new Job("pair", "Pair and single", List.of(bin), List.of()),
            new Job("reverse", "Reverse order", List.of(new Target(bin.key(), at, "Reverse", "Stock",
                List.of(route(NORTH, DOWN, 1, false, 9, Items.IRON_INGOT),
                    route(SOUTH, UP, 1, true, 9, Items.IRON_INGOT)))), List.of())));
        var plan = new WorkshopPlan(base.family(), base.stage(), base.branch(), base.plan(), base.proofs(), false, source);
        var lesson = new Lesson(b, new WorkshopSetup.Site(UUID.randomUUID(), b.first, plan, new CompoundTag(), UUID.randomUUID()));
        h.startSequence().thenExecuteAfter(30, () -> {
            var result = lesson.click(PASTE, 0, false);
            h.assertTrue(lesson.read().ready(), "paired setup " + result.note());
            for (int i = 1; i < goods.getContainerSize(); i++) goods.setItem(i, new ItemStack(Items.STONE, 64));
            stock.setItem(0, new ItemStack(Items.COPPER_INGOT, 2));
            stock.setItem(1, new ItemStack(Items.IRON_INGOT));
        }).thenWaitUntil(() -> h.assertTrue(stock.isEmpty() && goods.countItem(Items.COPPER_INGOT) == 2,
            "no partial shipment")).thenExecute(() -> {
            ConduitPrecisionGameTests.reload(b.level, at);
            var pipe = (CopperlineConduitEntity) b.level.getBlockEntity(at);
            var held = take.read(pipe).order;
            h.assertTrue(held.remaining() == 1 && held.parts.getFirst().paid == 1
                && send.endpoint(at, 10).equals(held.receiver), "paid balance or receiver lost");
            var registry = b.level.registryAccess();
            var before = pipe.saveWithoutMetadata(registry);
            for (var action : List.of(REPAIR, RESTORE, JOB)) {
                var reply = lesson.click(action, 1, false);
                h.assertTrue(reply.preview() == null && reply.note().contains("partial conduit")
                    && lesson.click(action, 1, true).note().contains("partial conduit")
                    && before.equals(pipe.saveWithoutMetadata(registry)), "partial shipment changed by " + action);
            }
            goods.removeItem(7, 64);
        }).thenWaitUntil(() -> h.assertTrue(goods.countItem(Items.IRON_INGOT) == 1, "paid tail did not arrive"))
          .thenExecute(() -> {
            h.assertTrue(!lesson.read().line.busy && lesson.click(JOB, 1, false).preview() != null,
                "job still blocked after delivery");
            lesson.click(JOB, 1, true);
            h.assertTrue(lesson.read().job.key().equals("reverse") && lesson.read().ready()
                && goods.getItem(7).is(Items.IRON_INGOT) && goods.countItem(Items.COPPER_INGOT) == 2 && goods.countItem(Items.STONE) == 25 * 64
                && stock.isEmpty() && take.read(neighbor).priority == 11, "custody or adjacent lot changed");
        }).thenSucceed();
    }
}
