package dev.zythis.coppermine;

import static dev.zythis.coppermine.StationChannelGameTests.conduit;
import static dev.zythis.coppermine.StationChannelGameTests.network;
import static dev.zythis.coppermine.StationChannelGameTests.switchOn;
import static dev.zythis.coppermine.StationChannelGameTests.table;

import dev.zythis.coppermine.MachineItemSides.Face;
import dev.zythis.coppermine.StationControls.Kind;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/**
 * Controls installed in a station (#212): levers, buttons and Create's brass logic parts. Lossless install and eject,
 * endpoint drive, each part's timing, saving and the view.
 */
@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class StationControlGameTests {
    private StationControlGameTests() {}

    private static final int ORANGE = DyeColor.ORANGE.getId(), LIME = DyeColor.LIME.getId(), BLUE = DyeColor.BLUE.getId();

    private static ItemStack panel(Kind kind, int installed, int on, List<Integer> channels) {
        var stack = kind.item();
        stack.set(LightingContent.SWITCH_PANEL.get(), new ChannelSwitchEntity.Panel(installed, on, channels));
        return stack;
    }

    private static int sockets(List<ItemStack> items) {
        int n = 0;
        for (var s : items) n += StationControls.sockets(s) * s.getCount();
        return n;
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void installingAndEjectingControlsLosesNothing(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        var controls = t.controls();
        // A three-switch panel: orange, lime (on) and blue.
        var three = panel(Kind.LEVER, 0b111, 0b010, List.of(ORANGE, LIME, BLUE));
        h.assertTrue(RefineryComponents.install(t, p, three, false) == 1, "the panel was not installed");
        h.assertTrue(controls.count(Kind.LEVER) == 3 && controls.lit(Kind.LEVER) == 1, "a panel did not become three levers with its positions");
        var plain = new ItemStack(LightingContent.SWITCH_ITEM.get(), 20);
        h.assertTrue(RefineryComponents.install(t, p, plain, true) == 13 && controls.count(Kind.LEVER) == StationControls.LIMIT,
                "bulk install did not stop at the socket limit");
        h.assertFalse(RefineryComponents.checkInstall(t, plain).allowed(), "a full station accepted another lever");
        var out = new java.util.ArrayList<ItemStack>();
        out.add(RefineryComponents.eject(t, p, RefineryComponents.ComponentId.CHANNEL_SWITCH));
        h.assertFalse(RefineryComponents.checkInstall(t, three).allowed(), "a panel larger than the free sockets was accepted");
        h.assertTrue(RefineryComponents.checkInstall(t, out.getFirst()).allowed(), "a single lever did not fit the free socket");
        var button = new ItemStack(LightingContent.BUTTON_ITEM.get());
        h.assertTrue(RefineryComponents.install(t, p, button, false) == 1 && controls.count(Kind.BUTTON) == 1, "the button was not installed");
        while (controls.count(Kind.LEVER) > 0) out.add(RefineryComponents.eject(t, p, RefineryComponents.ComponentId.CHANNEL_SWITCH));
        h.assertTrue(sockets(out) == StationControls.LIMIT && out.stream().allMatch(s -> s.is(LightingContent.SWITCH_ITEM.get())),
                "ejected levers do not add back up to the installed switches");
        long lime = out.stream().filter(s -> s.has(LightingContent.SWITCH_PANEL.get())
                && s.get(LightingContent.SWITCH_PANEL.get()).channel(0) == LIME && s.get(LightingContent.SWITCH_PANEL.get()).on() == 1).count();
        h.assertTrue(lime == 1, "the lit lime lever did not come back lit and lime");
        h.assertTrue(out.stream().filter(s -> !s.has(LightingContent.SWITCH_PANEL.get())).count() == 13,
                "plain levers did not come back plain, so they would not stack");
        h.assertTrue(RefineryComponents.inspect(t, RefineryComponents.ComponentId.CHANNEL_BUTTON).installed() == 1,
                "the Components view does not count the button");
        t.resetMachine(p);
        h.assertTrue(controls.isEmpty() && p.getInventory().countItem(LightingContent.BUTTON_ITEM.get()) == 1,
                "a reset did not return the button");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void boundLeversAndButtonsDriveTheirEndpoints(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        var controls = t.controls();
        controls.install(new ItemStack(LightingContent.SWITCH_ITEM.get()), 1);
        controls.install(new ItemStack(LightingContent.BUTTON_ITEM.get()), 1);
        var lever = controls.all().get(0);
        var button = controls.all().get(1);
        h.assertTrue(controls.operate(lever, h.getLevel().getGameTime()), "an unbound lever did not flip");
        h.runAfterDelay(3, () -> {
            h.assertTrue(t.channels().driven(Face.RIGHT, ORANGE) == 0, "an unbound lever drives a channel");
            h.assertTrue(controls.bind(StationChannels.index(Face.RIGHT, ORANGE), lever) && lever.channel() == ORANGE,
                    "the lever did not bind and take the endpoint's colour");
            controls.bind(StationChannels.index(Face.RIGHT, LIME), button);
        });
        h.runAfterDelay(6, () -> {
            h.assertTrue(network(h, east, ORANGE) == 15, "a lever that is on does not drive its endpoint");
            h.assertTrue(network(h, east, LIME) == 0, "a button that was not pressed drives its endpoint");
            h.assertTrue(controls.operate(button, h.getLevel().getGameTime()), "the button did not press");
        });
        h.runAfterDelay(9, () -> {
            h.assertTrue(network(h, east, LIME) == 15, "a pressed button does not drive its endpoint");
            h.assertFalse(controls.operate(button, h.getLevel().getGameTime()), "a button that is down took a second press");
            controls.operate(lever, h.getLevel().getGameTime());
        });
        h.runAfterDelay(12, () -> h.assertTrue(network(h, east, ORANGE) == 0, "a lever switched off still drives"));
        h.runAfterDelay(8 + ChannelSwitchEntity.PULSE + 3, () -> {
            h.assertTrue(network(h, east, LIME) == 0 && !button.on(), "the button's pulse did not end");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void oneSourcePerEndpointAndNoSelfPause(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        // One network over the table's right face and its top.
        for (var at : new BlockPos[]{new BlockPos(4, 2, 3), new BlockPos(4, 3, 3), new BlockPos(3, 3, 3)}) conduit(h, at);
        var controls = t.controls();
        var signals = t.signals();
        controls.install(new ItemStack(LightingContent.SWITCH_ITEM.get()), 1);
        var lever = controls.all().getFirst();
        int right = StationChannels.index(Face.RIGHT, ORANGE), top = StationChannels.index(Face.TOP, ORANGE);
        signals.bind(right, StationSignals.Role.PAUSE);
        h.assertTrue(controls.bind(right, lever) && signals.endpoint(StationSignals.Role.PAUSE) == StationSignals.UNBOUND,
                "the lever did not replace the pause on its endpoint");
        h.assertTrue(signals.bind(top, StationSignals.Role.PAUSE) && signals.bind(right, StationSignals.Role.PAUSED)
                && lever.endpoint() == StationSignals.UNBOUND, "a signal did not replace the lever on its endpoint");
        controls.bind(right, lever);
        controls.operate(lever, h.getLevel().getGameTime());
        for (int tick = 4; tick <= 10; tick++) h.runAfterDelay(tick, () -> {
            h.assertTrue(network(h, new BlockPos(3, 3, 3), ORANGE) == 15, "the lever does not reach the network the pause reads");
            h.assertFalse(signals.paused(), "the station paused on its own lever");
        });
        h.runAfterDelay(11, h::succeed);
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void savingKeepsLeversAndReleasesButtons(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var controls = t.controls();
        controls.install(panel(Kind.LEVER, 0b1, 0b1, List.of(BLUE)), 1);
        controls.install(new ItemStack(LightingContent.BUTTON_ITEM.get()), 1);
        var lever = controls.all().get(0);
        var button = controls.all().get(1);
        controls.bind(StationChannels.index(Face.LEFT, BLUE), lever);
        controls.bind(StationChannels.index(Face.BACK, LIME), button);
        controls.operate(button, h.getLevel().getGameTime());
        h.assertFalse(t.isFactoryDefault(), "a table with controls counts as factory default");
        var registries = h.getLevel().registryAccess();
        var copy = new ProjectTableEntity(t.getBlockPos(), t.getBlockState());
        copy.loadWithComponents(t.saveWithoutMetadata(registries), registries);
        var c = copy.controls();
        h.assertTrue(c.count(Kind.LEVER) == 1 && c.count(Kind.BUTTON) == 1, "controls did not survive saving");
        h.assertTrue(c.at(StationChannels.index(Face.LEFT, BLUE)) != null && c.at(StationChannels.index(Face.LEFT, BLUE)).on(),
                "the lever lost its binding or position");
        var saved = c.at(StationChannels.index(Face.BACK, LIME));
        h.assertTrue(saved != null && !saved.on(), "a pressed button came back down or unbound");
        controls.rest();
        h.assertTrue(lever.on() && !button.on(), "going onto a belt did not release the button alone");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theViewBindsControlsAndAnyUserOperatesThem(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        t.controls().install(new ItemStack(LightingContent.SWITCH_ITEM.get()), 1);
        var lever = t.controls().all().getFirst();
        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        p.setShiftKeyDown(false);
        var menu = new StationChannelsMenu(1, p.getInventory(), t);
        p.containerMenu = menu;
        int at = StationChannels.index(Face.RIGHT, ORANGE);
        menu.broadcastChanges();
        h.assertTrue(menu.controls().size() == 1 && menu.control(at) == null, "the view does not list the unbound lever");
        h.assertFalse(menu.bind(p, at, StationChannelsMenu.CONTROL + lever.id + 1), "an unknown control was bound");
        h.assertTrue(menu.bind(p, at, StationChannelsMenu.CONTROL + lever.id) && menu.control(at) != null,
                "the view could not bind the lever");
        boolean could = p.getAbilities().mayBuild;
        p.getAbilities().mayBuild = false;
        try {
            h.assertFalse(menu.bind(p, at, -1), "a read-only viewer unbound the lever");
            h.assertTrue(menu.operate(p, lever.id) && menu.control(at).on(), "a viewer could not use the lever");
        } finally { p.getAbilities().mayBuild = could; }
        h.assertFalse(menu.operate(p, lever.id + 1), "an unknown control was operated");
        h.runAfterDelay(4, () -> {
            h.assertTrue(network(h, east, ORANGE) == 15, "the lever operated from the view does not drive");
            h.assertTrue(menu.bind(p, at, -1) && menu.control(at) == null, "the view could not clear the endpoint");
        });
        h.runAfterDelay(8, () -> {
            h.assertTrue(network(h, east, ORANGE) == 0 && lever.on(), "an unbound lever still drives, or lost its position");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void anInstalledPulseTimerPulsesEveryPeriodUntilHeld(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        var controls = t.controls();
        h.assertTrue(RefineryComponents.install(t, p, com.simibubi.create.AllBlocks.PULSE_TIMER.asStack(), false) == 1,
                "the Pulse Timer was not installed");
        var timer = controls.all().getFirst();
        h.assertTrue(timer.kind == Kind.TIMER && timer.period() == StationControls.DEFAULT_PERIOD, "the timer did not start at Create's default");
        h.assertTrue(controls.setPeriod(timer, 1) && timer.period() == StationControls.MIN_PERIOD, "a period below Create's range was not clamped");
        h.assertTrue(controls.setPeriod(timer, 10) && !controls.setPeriod(timer, 10), "the period did not change once");
        h.assertFalse(controls.operate(timer, h.getLevel().getGameTime()), "a timer was operated like a lever");
        controls.bind(StationChannels.index(Face.RIGHT, ORANGE), timer);
        int[] on = {0}, run = {0}, longest = {0};
        for (int tick = 5; tick < 45; tick++) h.runAfterDelay(tick, () -> {
            boolean lit = t.channels().driven(Face.RIGHT, ORANGE) == 15;
            if (lit) { on[0]++; run[0]++; longest[0] = Math.max(longest[0], run[0]); } else run[0] = 0;
        });
        h.runAfterDelay(45, () -> {
            h.assertTrue(on[0] == 8 && longest[0] == 2, "a 10-tick timer did not pulse two ticks a period: " + on[0] + " on, longest " + longest[0]);
            h.assertTrue(controls.bindHold(StationChannels.index(Face.RIGHT, LIME), timer), "the hold did not bind");
            switchOn(h, east, Direction.EAST, LIME);
        });
        for (int tick = 50; tick < 75; tick++) h.runAfterDelay(tick, () -> {
            h.assertTrue(timer.held() && t.channels().driven(Face.RIGHT, ORANGE) == 0, "a held timer still pulses");
        });
        h.runAfterDelay(75, () -> ((ChannelSwitchEntity) h.getBlockEntity(east.east())).toggle(0));
        h.runAfterDelay(80, () -> {
            h.assertFalse(timer.held(), "the timer stayed held after its hold went off");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void timersSaveTheirPeriodAndHoldAndRestOffTheirStation(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var controls = t.controls();
        controls.install(com.simibubi.create.AllBlocks.PULSE_TIMER.asStack(), 1);
        var timer = controls.all().getFirst();
        controls.setPeriod(timer, 300);
        controls.bind(StationChannels.index(Face.FRONT, BLUE), timer);
        controls.bindHold(StationChannels.index(Face.FRONT, LIME), timer);
        h.assertTrue(controls.bindHold(StationChannels.index(Face.FRONT, BLUE), timer) && timer.endpoint() == StationSignals.UNBOUND,
                "a hold did not replace the output on its endpoint");
        controls.bind(StationChannels.index(Face.FRONT, BLUE), timer);
        h.assertTrue(timer.hold() == StationSignals.UNBOUND, "the output did not replace the hold on its endpoint");
        controls.bindHold(StationChannels.index(Face.FRONT, LIME), timer);
        h.runAfterDelay(5, () -> {
            var registries = h.getLevel().registryAccess();
            var copy = new ProjectTableEntity(t.getBlockPos(), t.getBlockState());
            copy.loadWithComponents(t.saveWithoutMetadata(registries), registries);
            var saved = copy.controls().all().getFirst();
            h.assertTrue(saved.kind == Kind.TIMER && saved.period() == 300 && saved.endpoint() == StationChannels.index(Face.FRONT, BLUE)
                    && saved.hold() == StationChannels.index(Face.FRONT, LIME), "the timer lost its period or bindings");
            controls.rest();
            h.assertFalse(timer.on(), "a timer kept driving off its station");
            var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
            var out = RefineryComponents.eject(t, p, RefineryComponents.ComponentId.PULSE_TIMER);
            h.assertTrue(com.simibubi.create.AllBlocks.PULSE_TIMER.isIn(out) && out.getCount() == 1 && controls.isEmpty(),
                    "the timer did not come back as a Pulse Timer");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void theViewSetsTimerPeriodsOnlyForEditors(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        t.controls().install(com.simibubi.create.AllBlocks.PULSE_TIMER.asStack(), 1);
        var timer = t.controls().all().getFirst();
        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        p.setShiftKeyDown(false);
        var menu = new StationChannelsMenu(1, p.getInventory(), t);
        p.containerMenu = menu;
        int out = StationChannels.index(Face.RIGHT, ORANGE), hold = StationChannels.index(Face.RIGHT, LIME);
        h.assertTrue(menu.bind(p, out, StationChannelsMenu.CONTROL + timer.id), "the view could not bind the timer");
        h.assertTrue(menu.bind(p, hold, StationChannelsMenu.HOLD + timer.id) && menu.holdControl(hold) != null,
                "the view could not bind the timer's hold");
        h.assertTrue(menu.configure(p, hold, 40) && timer.period() == 40, "the period could not be set from the hold's endpoint");
        h.assertTrue(menu.configure(p, out, 100000) && timer.period() == StationControls.MAX_PERIOD, "a period past Create's range was not clamped");
        h.assertFalse(menu.configure(p, StationChannels.index(Face.LEFT, ORANGE), 40), "an endpoint without a timer took a period");
        h.assertFalse(menu.operate(p, timer.id), "the view operated a timer");
        boolean could = p.getAbilities().mayBuild;
        p.getAbilities().mayBuild = false;
        try {
            h.assertFalse(menu.configure(p, out, 20), "a read-only viewer changed the period");
        } finally { p.getAbilities().mayBuild = could; }
        h.assertTrue(timer.period() == StationControls.MAX_PERIOD, "a refused change altered the period");
        h.succeed();
    }

    /** A station with a conduit on each side, each with a switch that starts off: lime on the right, blue on the left. */
    private record Rig(ProjectTableEntity table, ChannelSwitchEntity right, ChannelSwitchEntity left) {}
    private static Rig rig(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var east = new BlockPos(4, 2, 3);
        var west = new BlockPos(2, 2, 3);
        conduit(h, east);
        conduit(h, west);
        var right = switchOn(h, east, Direction.EAST, LIME);
        var left = switchOn(h, west, Direction.WEST, BLUE);
        right.toggle(0);
        left.toggle(0);
        return new Rig(t, right, left);
    }
    /** Installs one Create part and binds its output to the right face's orange and its inputs to lime, then blue. */
    private static StationControls.Control part(GameTestHelper h, ProjectTableEntity t, ItemStack item) {
        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        h.assertTrue(RefineryComponents.install(t, p, item, false) == 1, "the part was not installed");
        var controls = t.controls();
        var c = controls.all().getLast();
        controls.bind(StationChannels.index(Face.RIGHT, ORANGE), c);
        if (c.kind.inputs > 0) controls.bindInput(StationChannels.index(Face.RIGHT, LIME), c, 0);
        if (c.kind.inputs > 1) controls.bindInput(StationChannels.index(Face.LEFT, BLUE), c, 1);
        return c;
    }
    private static void check(GameTestHelper h, ProjectTableEntity t, StationControls.Control c, boolean on, String why) {
        h.assertTrue(c.on() == on && t.channels().driven(Face.RIGHT, ORANGE) == (on ? 15 : 0), why);
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void poweredLatchesSetResetAndHandOverOnRelease(GameTestHelper h) {
        var rig = rig(h);
        var t = rig.table();
        var latch = part(h, t, com.simibubi.create.AllBlocks.POWERED_LATCH.asStack());
        h.assertTrue(latch.kind == Kind.LATCH && latch.input(1) == StationChannels.index(Face.LEFT, BLUE), "the latch's reset did not bind");
        h.runAfterDelay(5, () -> { check(h, t, latch, false, "a new latch started on"); rig.right().toggle(0); });
        h.runAfterDelay(10, () -> { check(h, t, latch, true, "set did not turn the latch on"); rig.right().toggle(0); });
        h.runAfterDelay(15, () -> { check(h, t, latch, true, "the latch did not hold after set fell"); rig.left().toggle(0); });
        h.runAfterDelay(20, () -> { check(h, t, latch, false, "reset did not turn the latch off"); rig.right().toggle(0); });
        // Set rising while reset is still on wins, as on the block; set falling then hands back to reset.
        h.runAfterDelay(25, () -> { check(h, t, latch, true, "a rising set did not win over a held reset"); rig.right().toggle(0); });
        h.runAfterDelay(30, () -> { check(h, t, latch, false, "set falling did not hand over to the held reset"); rig.left().toggle(0); });
        h.runAfterDelay(35, () -> {
            check(h, t, latch, false, "reset falling with set off changed the latch");
            h.assertTrue(t.controls().operate(latch, h.getLevel().getGameTime()) && latch.on(), "the latch could not be flipped by hand");
        });
        h.runAfterDelay(40, () -> {
            check(h, t, latch, true, "a hand-flipped latch did not drive");
            var registries = h.getLevel().registryAccess();
            var copy = new ProjectTableEntity(t.getBlockPos(), t.getBlockState());
            copy.loadWithComponents(t.saveWithoutMetadata(registries), registries);
            var saved = copy.controls().all().getFirst();
            h.assertTrue(saved.kind == Kind.LATCH && saved.on() && saved.input(0) == latch.input(0) && saved.input(1) == latch.input(1),
                    "the latch lost its state or inputs when saved");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 80)
    public static void toggleLatchesFlipOnRisingEdgesAndIgnoreOldOnes(GameTestHelper h) {
        var rig = rig(h);
        var t = rig.table();
        var toggle = part(h, t, com.simibubi.create.AllBlocks.POWERED_TOGGLE_LATCH.asStack());
        h.runAfterDelay(5, () -> { check(h, t, toggle, false, "a new toggle started on"); rig.right().toggle(0); });
        h.runAfterDelay(10, () -> { check(h, t, toggle, true, "a rising input did not flip the toggle on"); rig.right().toggle(0); });
        h.runAfterDelay(15, () -> { check(h, t, toggle, true, "a falling input flipped the toggle"); rig.right().toggle(0); });
        h.runAfterDelay(20, () -> {
            check(h, t, toggle, false, "a second rising input did not flip the toggle off");
            // Off its station and back with the input still on: the input is old, so nothing flips.
            t.controls().rest();
        });
        h.runAfterDelay(30, () -> { check(h, t, toggle, false, "an input that was already on flipped the toggle after a move"); h.succeed(); });
    }

    @GameTest(template = "test_room", timeoutTicks = 100)
    public static void pulseExtendersStayOnForTheirPeriodAfterTheInputFalls(GameTestHelper h) {
        var rig = rig(h);
        var t = rig.table();
        var extender = part(h, t, com.simibubi.create.AllBlocks.PULSE_EXTENDER.asStack());
        h.assertTrue(extender.period() == 2 && t.controls().setPeriod(extender, 30), "the extender did not start at Create's default");
        int[] extended = {0};
        h.runAfterDelay(5, () -> rig.right().toggle(0));
        h.runAfterDelay(15, () -> { check(h, t, extender, true, "the extender did not follow its input"); rig.right().toggle(0); });
        // Count the ticks it stays on once it has seen the input fall.
        for (int tick = 16; tick < 60; tick++) h.runAfterDelay(tick, () -> { if (!extender.high(0) && extender.on()) extended[0]++; });
        h.runAfterDelay(60, () -> {
            check(h, t, extender, false, "the extender never turned off");
            h.assertTrue(extended[0] >= 28 && extended[0] <= 30, "a 30-tick extender stayed on for " + extended[0] + " ticks");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 120)
    public static void pulseRepeatersDelayOnePulseAndRearmOnlyOnRelease(GameTestHelper h) {
        var rig = rig(h);
        var t = rig.table();
        var repeater = part(h, t, com.simibubi.create.AllBlocks.PULSE_REPEATER.asStack());
        t.controls().setPeriod(repeater, 10);
        int[] on = {0}, pulses = {0}, longest = {0}, run = {0}, firstHigh = {-1}, firstOn = {-1};
        h.runAfterDelay(5, () -> rig.right().toggle(0));
        for (int tick = 5; tick < 100; tick++) {
            int at = tick;
            h.runAfterDelay(tick, () -> {
                if (repeater.high(0) && firstHigh[0] < 0) firstHigh[0] = at;
                if (repeater.on()) {
                    on[0]++;
                    if (run[0]++ == 0) pulses[0]++;
                    longest[0] = Math.max(longest[0], run[0]);
                    if (firstOn[0] < 0) firstOn[0] = at;
                } else run[0] = 0;
            });
        }
        // The input stays on for 40 ticks: one pulse only. Then off and on again: one more.
        h.runAfterDelay(45, () -> {
            h.assertTrue(pulses[0] == 1 && on[0] == 2, "a held input gave " + pulses[0] + " pulses, " + on[0] + " ticks on");
            h.assertTrue(firstOn[0] - firstHigh[0] >= 7 && firstOn[0] - firstHigh[0] <= 10,
                    "the repeater fired " + (firstOn[0] - firstHigh[0]) + " ticks after its input, not after its delay");
            rig.right().toggle(0);
        });
        h.runAfterDelay(55, () -> rig.right().toggle(0));
        h.runAfterDelay(100, () -> {
            h.assertTrue(pulses[0] == 2 && on[0] == 4 && longest[0] == 2, "re-arming gave " + pulses[0] + " pulses, " + on[0] + " ticks on");
            // Off its station and back with the input still on: no pulse for an old start.
            t.controls().rest();
        });
        h.runAfterDelay(118, () -> { h.assertTrue(pulses[0] == 2 && !repeater.on(), "an input that was already on fired the repeater after a move"); h.succeed(); });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void logicPartsInstallBindAndEjectThroughTheView(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        p.setShiftKeyDown(false);
        var controls = t.controls();
        var items = List.of(com.simibubi.create.AllBlocks.POWERED_LATCH.asStack(), com.simibubi.create.AllBlocks.POWERED_TOGGLE_LATCH.asStack(),
                com.simibubi.create.AllBlocks.PULSE_EXTENDER.asStack(), com.simibubi.create.AllBlocks.PULSE_REPEATER.asStack());
        for (var item : items) h.assertTrue(RefineryComponents.install(t, p, item.copy(), false) == 1, "a Create part was not installed: " + item);
        var latch = controls.all().get(0);
        var toggle = controls.all().get(1);
        var extender = controls.all().get(2);
        h.assertTrue(latch.kind == Kind.LATCH && toggle.kind == Kind.TOGGLE && extender.kind == Kind.EXTENDER
                && controls.all().get(3).kind == Kind.REPEATER, "the parts did not install as their kinds");
        var menu = new StationChannelsMenu(1, p.getInventory(), t);
        p.containerMenu = menu;
        int set = StationChannels.index(Face.LEFT, ORANGE), reset = StationChannels.index(Face.LEFT, LIME), out = StationChannels.index(Face.LEFT, BLUE);
        h.assertTrue(menu.bind(p, set, StationChannelsMenu.HOLD + latch.id) && menu.bind(p, reset, StationChannelsMenu.INPUT_B + latch.id)
                && menu.bind(p, out, StationChannelsMenu.CONTROL + latch.id), "the view could not bind the latch");
        var in = menu.input(reset);
        h.assertTrue(in != null && in.slot() == 1 && in.control().id() == latch.id, "the view did not show the latch's reset");
        h.assertFalse(menu.bind(p, StationChannels.index(Face.RIGHT, ORANGE), StationChannelsMenu.INPUT_B + toggle.id),
                "a one-input toggle took a second input");
        h.assertFalse(menu.configure(p, set, 40), "a latch took a period");
        h.assertTrue(menu.operate(p, latch.id) && latch.on(), "the view could not flip the latch");
        int extIn = StationChannels.index(Face.RIGHT, LIME);
        h.assertTrue(menu.bind(p, extIn, StationChannelsMenu.HOLD + extender.id) && menu.configure(p, extIn, 40) && extender.period() == 40,
                "the extender's period could not be set from its input");
        h.assertFalse(menu.operate(p, extender.id), "the view operated an extender");
        var back = new java.util.ArrayList<ItemStack>();
        for (var id : List.of(RefineryComponents.ComponentId.POWERED_LATCH, RefineryComponents.ComponentId.TOGGLE_LATCH,
                RefineryComponents.ComponentId.PULSE_EXTENDER, RefineryComponents.ComponentId.PULSE_REPEATER))
            back.add(RefineryComponents.eject(t, p, id));
        for (int i = 0; i < items.size(); i++)
            h.assertTrue(ItemStack.isSameItemSameComponents(back.get(i), items.get(i)) && back.get(i).getCount() == 1,
                    "a part did not come back as its plain Create item: " + back.get(i));
        h.assertTrue(controls.isEmpty(), "ejecting left a part behind");
        h.succeed();
    }

    @GameTest(template = "test_room", timeoutTicks = 60)
    public static void aRefineryRunsTimersAtTheirOwnPeriodsAndPacksItsControls(GameTestHelper h) {
        var at = new BlockPos(3, 2, 3);
        h.getLevel().setBlockAndUpdate(h.absolutePos(at), AdvancedWorksContent.REFINERY.get().defaultBlockState());
        var plant = (AdvancedRefineryEntity) h.getBlockEntity(at);
        var t = plant.table();
        var east = new BlockPos(4, 2, 3);
        conduit(h, east);
        var p = IntegratedKilnGameTests.actor(h, plant.getBlockPos());
        var controls = t.controls();
        h.assertTrue(RefineryComponents.install(t, p, panel(Kind.LEVER, 0b1, 0b1, List.of(ORANGE)), false) == 1
                && RefineryComponents.install(t, p, new ItemStack(LightingContent.BUTTON_ITEM.get()), false) == 1
                && RefineryComponents.install(t, p, com.simibubi.create.AllBlocks.PULSE_TIMER.asStack(2), true) == 2,
                "the refinery did not take a lever, a button and two timers");
        var all = controls.all();
        var lever = all.get(0);
        var button = all.get(1);
        var fast = all.get(2);
        var slow = all.get(3);
        var face = t.channels().face(Direction.EAST);
        int red = DyeColor.RED.getId();
        controls.bind(StationChannels.index(face, ORANGE), lever);
        controls.bind(StationChannels.index(face, BLUE), button);
        controls.bind(StationChannels.index(face, LIME), fast);
        controls.bind(StationChannels.index(face, red), slow);
        controls.setPeriod(fast, 4);
        controls.setPeriod(slow, 10);
        int[] fastOn = {0}, slowOn = {0};
        for (int tick = 10; tick < 30; tick++) h.runAfterDelay(tick, () -> {
            if (t.channels().driven(face, LIME) > 0) fastOn[0]++;
            if (t.channels().driven(face, red) > 0) slowOn[0]++;
        });
        h.runAfterDelay(30, () -> {
            h.assertTrue(fastOn[0] == 10 && slowOn[0] == 4, "two timers did not keep their own periods: " + fastOn[0] + " and " + slowOn[0] + " ticks on");
            h.assertTrue(network(h, east, ORANGE) == 15 && network(h, east, BLUE) == 0, "the refinery's lever did not drive its face alone");
            controls.operate(button, h.getLevel().getGameTime());
        });
        h.runAfterDelay(34, () -> {
            h.assertTrue(network(h, east, BLUE) == 15, "the refinery's button did not drive its face");
            // Packed with the button down and both timers part-way through: placed again, nothing waits to fire.
            var kit = new ItemStack(AdvancedWorksContent.REFINERY.get());
            kit.applyComponents(plant.collectComponents());
            var pos = plant.getBlockPos();
            h.getLevel().setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            h.getLevel().setBlockAndUpdate(pos, AdvancedWorksContent.REFINERY.get().defaultBlockState());
            var next = (AdvancedRefineryEntity) h.getLevel().getBlockEntity(pos);
            next.applyComponentsFromItemStack(kit);
            var back = next.table().controls().all();
            h.assertTrue(back.size() == 4 && back.get(0).on() && back.get(0).endpoint() == StationChannels.index(face, ORANGE)
                    && back.get(2).period() == 4 && back.get(3).period() == 10 && back.get(3).endpoint() == StationChannels.index(face, red),
                    "the packed refinery lost its controls or their settings");
            h.assertTrue(!back.get(1).on() && back.get(2).state == 0 && back.get(3).state == 0 && !back.get(2).on(),
                    "a packed refinery kept a pressed button or a timer's count");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 40)
    public static void aStationOnABeltKeepsItsControlsAndFiresNothingWhenPlacedAgain(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        var controls = t.controls();
        controls.install(panel(Kind.LEVER, 0b1, 0b1, List.of(ORANGE)), 1);
        controls.install(com.simibubi.create.AllBlocks.PULSE_TIMER.asStack(), 1);
        controls.install(com.simibubi.create.AllBlocks.PULSE_REPEATER.asStack(), 1);
        var all = controls.all();
        var timer = all.get(1);
        var repeater = all.get(2);
        controls.bind(StationChannels.index(Face.RIGHT, ORANGE), all.get(0));
        controls.bind(StationChannels.index(Face.RIGHT, LIME), timer);
        controls.bind(StationChannels.index(Face.RIGHT, BLUE), repeater);
        controls.setPeriod(timer, 30);
        h.runAfterDelay(10, () -> {
            // The timer is part-way through its period, and the repeater has started a delay.
            repeater.state = 3;
            h.assertTrue(timer.state > 0, "the timer was not counting");
            var registries = h.getLevel().registryAccess();
            var kit = new ItemStack(ProjectTableContent.ITEM.get());
            t.saveToItem(kit, registries);
            var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
            var belt = new ItemStack(BeltContent.BELT.get());
            BeltContent.identify(belt);
            BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, belt);
            BeltWorkshopGameTests.socket(belt);
            h.assertTrue(BeltWorkshop.fit(belt, kit, p) == 1, "the station did not fit onto the belt");
            var carried = BeltWorkshop.live(p, belt).table();
            var c = carried.controls().all();
            h.assertTrue(carried.portable() && c.size() == 3 && c.get(0).on() && c.get(1).period() == 30
                    && c.get(2).endpoint() == StationChannels.index(Face.RIGHT, BLUE), "the belt lost the controls or their settings");
            h.assertTrue(c.stream().allMatch(x -> x.kind == Kind.LEVER || !x.on() && x.state == 0), "a part on the belt kept counting");
            // Off the belt and placed again: the lever keeps its position, and nothing counted before fires.
            var again = new ItemStack(ProjectTableContent.ITEM.get());
            carried.saveToItem(again, registries);
            var placed = table(h, new BlockPos(5, 2, 3));
            again.get(net.minecraft.core.component.DataComponents.BLOCK_ENTITY_DATA).loadInto(placed, registries);
            placed.applyComponentsFromItemStack(again);
            var back = placed.controls().all();
            h.assertTrue(back.size() == 3 && back.get(0).on() && back.get(1).state == 0 && back.get(2).state == 0 && !back.get(2).on(),
                    "a station placed from its item resumed a count from before it was packed");
            h.succeed();
        });
    }

    @GameTest(template = "test_room", timeoutTicks = 20)
    public static void theChannelsViewSetsUpACarriedStationButOperatesNothing(GameTestHelper h) {
        var t = table(h, new BlockPos(3, 2, 3));
        t.controls().install(new ItemStack(LightingContent.SWITCH_ITEM.get()), 1);
        t.controls().install(com.simibubi.create.AllBlocks.PULSE_TIMER.asStack(), 1);
        var registries = h.getLevel().registryAccess();
        var kit = new ItemStack(ProjectTableContent.ITEM.get());
        t.saveToItem(kit, registries);
        var p = IntegratedKilnGameTests.actor(h, t.getBlockPos());
        p.setShiftKeyDown(false);
        var belt = new ItemStack(BeltContent.BELT.get());
        BeltContent.identify(belt);
        BeltContent.install(belt, new ItemStack(ProjectTableContent.BARREL_DRAWER.get()));
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, belt);
        BeltWorkshopGameTests.socket(belt);
        h.assertTrue(BeltWorkshop.fit(belt, kit, p) == 1, "the station did not fit onto the belt");
        var carried = BeltWorkshop.live(p, belt).table();
        var lever = carried.controls().all().get(0);
        var timer = carried.controls().all().get(1);
        var menu = new StationChannelsMenu(1, p.getInventory(), carried);
        p.containerMenu = menu;
        menu.broadcastChanges();
        h.assertTrue(menu.stillValid(p) && menu.portable() && menu.controls().size() == 2, "the carried station's Channels view did not open");
        h.assertTrue(menu.navigation().available(StationNavigationState.Destination.CHANNELS), "the belt rail does not offer Channels");
        int out = StationChannels.index(Face.FRONT, ORANGE);
        h.assertTrue(menu.bind(p, out, StationChannelsMenu.CONTROL + lever.id) && menu.control(out) != null,
                "a carried station could not bind its lever");
        h.assertTrue(menu.bind(p, StationChannels.index(Face.FRONT, LIME), StationChannelsMenu.CONTROL + timer.id)
                && menu.configure(p, StationChannels.index(Face.FRONT, LIME), 60) && timer.period() == 60,
                "a carried station could not set a timer up");
        h.assertTrue(menu.rename(p, out, "Start press") && menu.label(Face.FRONT, ORANGE).equals("Start press"),
                "a carried station could not label a channel");
        h.assertFalse(menu.operate(p, lever.id) || lever.on(), "a carried station's lever was operated");
        h.succeed();
    }
}
