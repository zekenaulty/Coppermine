package dev.zythis.coppermine;

import static dev.zythis.coppermine.ConduitDomain.ITEM;
import static dev.zythis.coppermine.WorkshopRoutes.*;
import static net.minecraft.core.Direction.*;

import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
            this.forward = forward;
            level = h.getLevel();
            lot = WorkshopLot.of(VillageBlueprint.PRESS_HOUSE, h.absolutePos(new BlockPos(10, 1, 8)), forward);
            at = lot.local(1, 2, 2);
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
        h.assertTrue(l.read(l.collect(), l.store(), second, other).configured(), "second rule lost");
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
        h.assertTrue(l.read(wrong, l.store()).fault.contains("up rule 1"), "Take from a non-null intake");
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
        var l = new Line(h, EAST);
        var job = l.job(l.feed(), l.charge(), l.collect(), l.store());
        var base = WorkshopPlan.of(VillageBlueprint.BLAST_HOUSE, 3, "automatic");
        var plan = new WorkshopPlan(base.family(), base.stage(), base.branch(), base.plan(), base.proofs(), false,
            new Source((level, lot, stage) -> List.of(job)));
        var line = l.read();
        h.assertTrue(line.fault.isEmpty(), line.fault);
        line.write(line.nodes.getFirst(), null, false, true, l.state);
        var registry = l.level.registryAccess();
        l.pipe.loadWithComponents(l.pipe.saveWithoutMetadata(registry), registry);
        l.pipe.portsChanged();
        h.assertTrue(l.read().configured(), "remote face lost across block entity reload");
        var id = java.util.UUID.randomUUID();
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
            l.output.removeItem(7, 64);
        }).thenWaitUntil(() -> h.assertTrue(l.output.countItem(Items.IRON_INGOT) == 1, "no delivery after relief"))
          .thenIdle(2).thenExecute(() -> {
            var waiting = WorkshopShipment.remaining(l.level, id, job.key());
            h.assertTrue(waiting.isEmpty() && l.output.getItem(7).is(Items.IRON_INGOT)
                && l.output.countItem(Items.STONE) == (l.output.getContainerSize() - 1) * 64
                && l.kiln.countItem(Items.IRON_INGOT) == 0 && l.stock.isEmpty(), "uncredited or misdirected " + waiting);
            WorkshopShipment.stop(l.level, id);
        }).thenSucceed();
    }
}
