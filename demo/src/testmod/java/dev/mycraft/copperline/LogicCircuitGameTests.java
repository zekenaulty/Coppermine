package dev.mycraft.copperline;

import dev.mycraft.copperline.LogicCircuit.Type;
import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.StationControls.Kind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
public final class LogicCircuitGameTests {
    private static void step(GameTestHelper h, LogicCircuit part, boolean a, boolean b, int mask) {
        part.step(a, b);
        h.assertTrue(part.mask() == mask, part.type + " expected output " + mask + " got " + part.mask());
    }

    @GameTest(template = "test_room")
    public static void edgeTimingResetAndReloadUseLoadedTicks(GameTestHelper h) {
        var edge = new LogicCircuit(Type.FORMER);
        edge.configure(3);
        step(h, edge, true, false, 0);
        step(h, edge, false, false, 1);
        step(h, edge, true, false, 1);
        step(h, edge, false, false, 0);
        step(h, edge, false, false, 0);

        var cell = new LogicCircuit(Type.CELL);
        cell.configure(3);
        step(h, cell, false, false, 0);
        step(h, cell, true, false, 1);
        step(h, cell, true, false, 1);
        var tag = new CompoundTag();
        cell.save(tag);
        cell = new LogicCircuit(Type.CELL);
        cell.load(tag);
        h.assertTrue(cell.mask() == 1, "running cell lost its output during reload");
        var detached = new LogicCircuit(Type.CELL);
        detached.load(tag);
        h.assertTrue(detached.rest(), "disconnect did not mark the run dirty");
        for (int i = 0; i < 6; i++) step(h, detached, true, false, 0);
        step(h, cell, true, false, 1);
        step(h, cell, true, false, 2);
        step(h, cell, true, false, 2);
        step(h, cell, true, false, 0);
        step(h, cell, false, false, 0);
        step(h, cell, true, false, 1);
        step(h, cell, true, true, 0);
        step(h, cell, true, false, 0);

        var sequence = new LogicCircuit(Type.SEQUENCER);
        sequence.configure(2);
        step(h, sequence, false, false, 1);
        step(h, sequence, true, false, 0);
        step(h, sequence, false, false, 1);
        for (int expected : new int[]{2,2,4,4,8,8,1}) step(h, sequence, false, false, expected);
        step(h, sequence, true, true, 0);
        step(h, sequence, false, false, 1);
        h.succeed();
    }

    @GameTest(template = "test_room")
    public static void physicalGateUsesRearAndLeftAndDrivesOnlyFront(GameTestHelper h) {
        var at = new BlockPos(3, 2, 3);
        h.setBlock(at, LightingContent.logic(Type.GATE));
        h.setBlock(at.south(), Blocks.REDSTONE_BLOCK);
        var level = h.getLevel();
        var pos = h.absolutePos(at);
        h.runAfterDelay(3, () -> {
            h.assertTrue(level.getSignal(pos, Direction.SOUTH) == 0, "AND fired on A alone");
            h.setBlock(at.west(), Blocks.REDSTONE_BLOCK);
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(level.getSignal(pos, Direction.SOUTH) == 15, "front stayed dark");
            for (var side : Direction.values()) if (side != Direction.SOUTH)
                h.assertTrue(level.getSignal(pos, side) == 0, "output leaked through " + side);
            h.setBlock(at.west(), Blocks.AIR);
        });
        h.runAfterDelay(9, () -> {
            h.assertTrue(level.getSignal(pos, Direction.SOUTH) == 0, "gate failed to withdraw");
            h.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void countedInputsIgnoreSelfAndFollowExternalEdges(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 3);
        var table = StationChannelGameTests.table(h, pos);
        StationChannelGameTests.conduit(h, pos.east());
        var source = StationChannelGameTests.switchOn(h, pos.east(), Direction.EAST, 1);
        var controls = table.controls();
        controls.install(Kind.COUNTER.item(), 1);
        var counter = controls.all().getFirst();
        controls.setPeriod(counter, 1);
        controls.bindInput(StationChannels.index(Face.RIGHT, 1), counter, 0);
        controls.bind(StationChannels.index(Face.LEFT, 1), counter);
        h.runAfterDelay(6, () -> {
            h.assertFalse(counter.on(), "loaded high was treated as an edge");
            source.toggle(0);
        });
        h.runAfterDelay(10, () -> source.toggle(0));
        h.runAfterDelay(15, () -> {
            h.assertTrue(counter.on() && table.channels().driven(Face.LEFT, 1) == 15
                && table.channels().driven(Face.RIGHT, 1) == 0, "count or isolated drive failed");
            var result = controls.eject(Kind.COUNTER);
            h.assertTrue(controls.install(result, 1) == 1, "cannot reinstall counted part");
            h.assertTrue(controls.all().getFirst().period() == 1, "lost limit on eject");
            h.assertTrue(controls.level(Face.LEFT, 1) == 0, "reinstalled part retained old bindings");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 70)
    public static void aHeldGateDoesNotCountTwiceWhenBothStationsReload(GameTestHelper h) {
        var bus = new BlockPos(3, 2, 3);
        StationChannelGameTests.conduit(h, bus);
        // An extracting port makes the bus refresh even before the first station ticks.
        var switchPart = StationChannelGameTests.switchOn(h, bus, Direction.NORTH, 1);
        switchPart.toggle(0);
        var source = StationChannelGameTests.table(h, bus.west()).controls();
        var sink = StationChannelGameTests.table(h, bus.east()).controls();
        source.install(Kind.GATE.item(), 1);
        var gate = source.all().getFirst();
        source.setPeriod(gate, 2); // OR
        source.bindInput(StationChannels.index(Face.RIGHT, 1), gate, 0);
        source.bindInput(StationChannels.index(Face.RIGHT, 2), gate, 1);
        source.bind(StationChannels.index(Face.RIGHT, 3), gate);
        sink.install(Kind.COUNTER.item(), 1);
        var count = sink.all().getFirst();
        sink.setPeriod(count, 2);
        sink.bindInput(StationChannels.index(Face.LEFT, 3), count, 0);
        sink.bind(StationChannels.index(Face.LEFT, 4), count);
        h.runAfterDelay(6, () -> switchPart.toggle(0));
        for (int tick : new int[]{15, 26}) h.runAfterDelay(tick, () -> {
            var registries = h.getLevel().registryAccess();
            var a = (ProjectTableEntity) h.getBlockEntity(bus.west());
            var b = (ProjectTableEntity) h.getBlockEntity(bus.east());
            h.assertTrue(a.channels().driven(Face.RIGHT, 3) == 15 && b.channels().observed(Face.LEFT, 3) == 15,
                "held gate level did not propagate");
            var producer = a.saveWithoutMetadata(registries);
            var consumer = b.saveWithoutMetadata(registries);
            h.setBlock(bus.west(), Blocks.AIR);
            h.setBlock(bus.east(), Blocks.AIR);
            // Fresh entities with empty observation buffers, in opposite tick orders.
            for (boolean first : new boolean[]{tick == 15, tick != 15})
                StationChannelGameTests.table(h, first ? bus.west() : bus.east())
                    .loadWithComponents(first ? producer : consumer, registries);
            var restored = (ProjectTableEntity) h.getBlockEntity(bus.west());
            h.assertTrue(restored.controls().level(Face.RIGHT, 3) == 15, "reload dropped the held gate");
        });
        h.runAfterDelay(36, () -> {
            var b = (ProjectTableEntity) h.getBlockEntity(bus.east());
            h.assertTrue(b.channels().driven(Face.LEFT, 4) == 0, "a reload counted a held level again");
            switchPart.toggle(0);
        });
        h.runAfterDelay(42, () -> switchPart.toggle(0));
        h.runAfterDelay(51, () -> {
            var b = (ProjectTableEntity) h.getBlockEntity(bus.east());
            h.assertTrue(b.channels().driven(Face.LEFT, 4) == 15, "lost the first count or ignored a fresh rising edge");
            h.succeed();
        });
    }

    @GameTest(template = "test_room")
    public static void refineryPersistsFourOutputsAndReturnsIndependentNamedParts(GameTestHelper h) {
        var pos = new BlockPos(3, 2, 3);
        h.setBlock(pos, AdvancedWorksContent.REFINERY.get());
        var plant = (AdvancedRefineryEntity) h.getBlockEntity(pos);
        var t = plant.table();
        var p = IntegratedKilnGameTests.actor(h, plant.getBlockPos());
        var named = Kind.SEQUENCER.item();
        named.set(DataComponents.CUSTOM_NAME, Component.literal("Mixer bays"));
        for (var item : java.util.List.of(named, Kind.SEQUENCER.item(), Kind.CELL.item(), Kind.GATE.item(), Kind.FORMER.item()))
            h.assertTrue(RefineryComponents.install(t, p, item, false) == 1, "missing control " + item);
        var menu = new StationChannelsMenu(3, p.getInventory(), t);
        var c = t.controls().all().getFirst();
        h.assertFalse(menu.bind(p, 0, StationChannelsMenu.CONTROL + c.id), "closed menu changed wiring");
        p.containerMenu = menu;
        var staleMove = menu.pendingBinding(StationChannels.index(Face.BACK, 7), StationChannelsMenu.EXTRA + c.id);
        var staleClear = menu.pendingBinding(StationChannels.index(Face.FRONT, 1), -1);
        for (int pin = 0; pin < 4; pin++) {
            int addr = StationChannels.index(Face.FRONT, pin);
            int code = (pin == 0 ? StationChannelsMenu.CONTROL : StationChannelsMenu.EXTRA + 1000 * (pin - 1)) + c.id;
            h.assertTrue(menu.applyBinding(p, menu.pendingBinding(addr, code)) && menu.control(addr).outputPin(addr) == pin, "lost pin " + pin);
        }
        h.assertFalse(menu.applyBinding(p, staleMove), "stale edit stole a newly bound pin");
        h.assertFalse(menu.applyBinding(p, staleClear), "stale clear disconnected a new binding");
        h.assertTrue(menu.configure(p, StationChannels.index(Face.FRONT, 2), 5) && c.period() == 5
                && t.controls().all().get(1).period() == 20, "settings crossed between parts");
        h.assertFalse(menu.configure(p, StationChannels.index(Face.FRONT, 1), 1201), "oversized interval accepted");
        var copy = new ItemStack(AdvancedWorksContent.REFINERY.get());
        copy.applyComponents(plant.collectComponents());
        var second = pos.south(2);
        h.setBlock(second, AdvancedWorksContent.REFINERY.get());
        var moved = ((AdvancedRefineryEntity) h.getBlockEntity(second));
        moved.applyComponentsFromItemStack(copy);
        var bank = moved.table().controls();
        for (int pin = 0; pin < 4; pin++) {
            h.assertTrue(bank.all().getFirst().output(pin) == StationChannels.index(Face.FRONT, pin), "lost output on packing");
            h.assertTrue(bank.level(Face.FRONT, pin) == 0, "packed station started live");
        }
        h.assertTrue(ItemStack.matches(bank.eject(Kind.SEQUENCER), Kind.SEQUENCER.item()), "default part does not stack");
        var configured = bank.eject(Kind.SEQUENCER);
        h.assertTrue(configured.getHoverName().getString().equals("Mixer bays") && configured.has(LightingContent.LOGIC_SETTING.get())
                && bank.eject(Kind.SEQUENCER).isEmpty(), "lost name or duplicated part");
        h.succeed();
    }
}
