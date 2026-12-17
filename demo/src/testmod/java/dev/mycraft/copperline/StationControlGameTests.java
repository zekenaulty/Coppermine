package dev.mycraft.copperline;

import static dev.mycraft.copperline.StationChannelGameTests.conduit;
import static dev.mycraft.copperline.StationChannelGameTests.network;
import static dev.mycraft.copperline.StationChannelGameTests.switchOn;
import static dev.mycraft.copperline.StationChannelGameTests.table;

import dev.mycraft.copperline.MachineItemSides.Face;
import dev.mycraft.copperline.StationControls.Kind;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Levers and buttons installed in a station (#212): lossless install and eject, endpoint drive, pulses and the view. */
@GameTestHolder("mycraft") @PrefixGameTestTemplate(false)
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
            h.assertTrue(menu.operate(p, at) && menu.control(at).on(), "a viewer could not use the lever");
        } finally { p.getAbilities().mayBuild = could; }
        h.assertFalse(menu.operate(p, StationChannels.index(Face.LEFT, ORANGE)), "an endpoint without a control was operated");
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
        h.assertFalse(menu.operate(p, out), "the view operated a timer");
        boolean could = p.getAbilities().mayBuild;
        p.getAbilities().mayBuild = false;
        try {
            h.assertFalse(menu.configure(p, out, 20), "a read-only viewer changed the period");
        } finally { p.getAbilities().mayBuild = could; }
        h.assertTrue(timer.period() == StationControls.MAX_PERIOD, "a refused change altered the period");
        h.succeed();
    }
}
