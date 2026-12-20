package dev.mycraft.copperline;

import com.simibubi.create.AllBlocks;
import dev.mycraft.copperline.MachineItemSides.Face;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Controls and logic parts installed in a station (#212). Each comes from a real item and goes back out as the same
 * item, so nothing is gained or lost: a Channel Switch or Channel Button (one control per panel socket), or one of
 * Create's brass redstone parts, which run the block's own logic here.
 *
 * <ul>
 * <li><b>Lever</b> stays on until switched off. <b>Button</b> stays on for {@link ChannelSwitchEntity#PULSE} ticks,
 *     and pressing it while it is down does nothing.</li>
 * <li><b>Timer</b> (Pulse Timer): a 2-tick pulse at the start of every period, 1 tick at the shortest. Its hold input
 *     stops it at the start of its period.</li>
 * <li><b>Latch</b> (Powered Latch): a rising set input turns it on and a rising reset turns it off. When one input
 *     falls while the other is still on, the other takes effect.</li>
 * <li><b>Toggle</b> (Powered Toggle Latch): each rising input flips it.</li>
 * <li><b>Extender</b> (Pulse Extender): on while its input is on, and for its period after the input falls.</li>
 * <li><b>Repeater</b> (Pulse Repeater): a rising input starts a delay, then a 2-tick pulse. It re-arms once the
 *     input is off again.</li>
 * </ul>
 *
 * <p>Each output drives one (face, channel) endpoint once bound (#171). Inputs bind to endpoints of their
 * own and read only <em>other</em> sources there, as the station's pause does. The station's own outputs never feed
 * its inputs, so it cannot loop on itself. Wiring between parts goes through a network and another station's outputs,
 * or outside logic. Inputs are read once a tick and outputs are published together. After loading or placement,
 * inputs are first read as a baseline, so an edge that happened before is never acted on: a repeater whose input is
 * already on waits for it to turn off.
 *
 * <p>A chunk that unloads and loads again keeps positions, periods and where each timed part is in its count, as the
 * blocks do. A station on a belt or a companion, or packed into its item, keeps its controls, bindings, periods and
 * latched states but drives nothing. Pressed buttons release, and timers, extenders and repeaters stop, so nothing
 * fires late once it is placed again. A button's pulse is never saved.
 */
public final class StationControls implements StationChannels.Writer {
    public static final int LIMIT = 16;
    /** Create's brass diode range, in ticks. */
    public static final int MIN_PERIOD = 2, MAX_PERIOD = 72000, DEFAULT_PERIOD = 20;
    /** A bus may refresh before its source ticks. Allow one more observation for the circuit baseline. */
    private static final int SETTLE = 3;

    public enum Kind {
        LEVER("lever", 0, 0), BUTTON("button", 0, 0), TIMER("timer", 1, 20),
        LATCH("latch", 2, 0), TOGGLE("toggle", 1, 0), EXTENDER("extender", 1, 2), REPEATER("repeater", 1, 2),
        FORMER(LogicCircuit.Type.FORMER), GATE(LogicCircuit.Type.GATE), COUNTER(LogicCircuit.Type.COUNTER),
        CELL(LogicCircuit.Type.CELL), SEQUENCER(LogicCircuit.Type.SEQUENCER);

        private final String key;
        /** How many inputs it has, and its default period; 0 when it has none. */
        public final int inputs, defaultPeriod;
        public final LogicCircuit.Type circuit;
        Kind(LogicCircuit.Type type) {
            this(type.key, type.inputs, 0, type);
        }
        Kind(String key, int inputs, int defaultPeriod) {
            this(key, inputs, defaultPeriod, null);
        }
        Kind(String key, int inputs, int defaultPeriod, LogicCircuit.Type circuit) {
            this.circuit = circuit;
            this.key = key;
            this.inputs = inputs;
            this.defaultPeriod = defaultPeriod;
        }
        public String key() { return key; }
        public int outputs() { return circuit == null ? 1 : circuit.outputs; }
        public int minimumSetting() { return circuit == null ? MIN_PERIOD : circuit.minimum(); }
        public int maximumSetting() { return circuit == null ? MAX_PERIOD : circuit.maximum; }
        public boolean timed() { return defaultPeriod > 0; }
        /** Levers and buttons are operated by hand, as are latches, which a player can flip as on the block. */
        public boolean operable() { return this == LEVER || this == BUTTON || this == LATCH || this == TOGGLE; }
        public static Kind byKey(String key) {
            for (var kind : values()) if (kind.key.equals(key)) return kind;
            return null;
        }
        /** The item a control of this kind is made from and ejected as. */
        public ItemStack item() {
            return switch (this) {
                case LEVER -> new ItemStack(LightingContent.SWITCH_ITEM.get());
                case BUTTON -> new ItemStack(LightingContent.BUTTON_ITEM.get());
                case TIMER -> AllBlocks.PULSE_TIMER.asStack();
                case LATCH -> AllBlocks.POWERED_LATCH.asStack();
                case TOGGLE -> AllBlocks.POWERED_TOGGLE_LATCH.asStack();
                case EXTENDER -> AllBlocks.PULSE_EXTENDER.asStack();
                case REPEATER -> AllBlocks.PULSE_REPEATER.asStack();
                case FORMER, GATE, CELL, COUNTER, SEQUENCER -> new ItemStack(LightingContent.logic(circuit));
            };
        }
    }

    /** One installed control. Its id stays the same while it is installed, so a stale request cannot reach another. */
    public static final class Control {
        public final int id;
        public final Kind kind;
        int channel, endpoint = StationSignals.UNBOUND;
        boolean on;
        long releaseAt;
        /** A timed part's period and its place in it. */
        int period, state;
        /** Input endpoints, and the levels they read on the last tick. */
        final int[] inputs = {StationSignals.UNBOUND, StationSignals.UNBOUND};
        final boolean[] high = new boolean[2];
        private final int[] extra = {-1, -1, -1};
        private final LogicCircuit logic;
        private ItemStack part = ItemStack.EMPTY;

        public int output(int pin) { return pin == 0 ? endpoint : extra[pin - 1]; }
        private int outputPin(int address) {
            if (address == StationSignals.UNBOUND) return -1;
            for (int i = 0; i < kind.outputs(); i++) if (output(i) == address) return i;
            return -1;
        }
        private void setOutput(int pin, int address) {
            if (pin == 0) endpoint = address;
            else extra[pin - 1] = address;
        }
        private boolean restLogic() {
            if (logic == null) return false;
            on = false;
            return logic.rest();
        }
        int mask() { return logic == null ? (on ? 1 : 0) : logic.mask(); }

        Control(int id, Kind kind, int channel, boolean on) {
            this.id = id;
            this.kind = kind;
            this.channel = channel & 15;
            this.on = on && kind == Kind.LEVER;
            this.period = kind.defaultPeriod;
            this.logic = kind.circuit == null ? null : new LogicCircuit(kind.circuit);
        }

        public int channel() { return channel; }
        public int endpoint() { return endpoint; }
        public boolean on() { return on; }
        public int period() { return logic == null ? period : logic.setting; }
        public int input(int slot) { return inputs[slot]; }
        public boolean high(int slot) { return high[slot]; }
        /** A timer whose hold is on. */
        public boolean held() { return kind == Kind.TIMER && high[0]; }
        /** Kept for the timer's single input. */
        public int hold() { return inputs[0]; }
    }

    /** An input of a control: which control, and which of its inputs. */
    public record Input(Control control, int slot) {}

    private final ProjectTableEntity station;
    private final List<Control> controls = new ArrayList<>();
    private int nextId = 1, settle = SETTLE;

    StationControls(ProjectTableEntity station) { this.station = station; }

    /** A free id below the menu's next code range, so a control's codes never reach another's. */
    private int newId() {
        int id = nextId;
        while (byId(id) != null) id = id % (StationChannelsMenu.CONTROL - 1) + 1;
        nextId = id % (StationChannelsMenu.CONTROL - 1) + 1;
        return id;
    }

    /** The kind of control an item installs as, or null. */
    public static Kind kind(ItemStack stack) {
        if (stack.getItem() instanceof net.minecraft.world.item.BlockItem item && item.getBlock() instanceof LogicBlock logic)
            for (var kind : Kind.values()) if (kind.circuit == logic.type) return kind;
        if (stack.is(LightingContent.SWITCH_ITEM.get())) return Kind.LEVER;
        if (stack.is(LightingContent.BUTTON_ITEM.get())) return Kind.BUTTON;
        if (AllBlocks.PULSE_TIMER.isIn(stack)) return Kind.TIMER;
        if (AllBlocks.POWERED_LATCH.isIn(stack)) return Kind.LATCH;
        if (AllBlocks.POWERED_TOGGLE_LATCH.isIn(stack)) return Kind.TOGGLE;
        if (AllBlocks.PULSE_EXTENDER.isIn(stack)) return Kind.EXTENDER;
        if (AllBlocks.PULSE_REPEATER.isIn(stack)) return Kind.REPEATER;
        return null;
    }
    /** How many controls one item holds: one per installed socket of a panel, one for a Create part. */
    public static int sockets(ItemStack stack) {
        var kind = kind(stack);
        if (kind != Kind.LEVER && kind != Kind.BUTTON) return 1;
        return stack.getOrDefault(LightingContent.SWITCH_PANEL.get(), ChannelSwitchEntity.Panel.SINGLE).count();
    }

    public List<Control> all() { return List.copyOf(controls); }
    public boolean isEmpty() { return controls.isEmpty(); }
    public int count(Kind kind) {
        int n = 0;
        for (var c : controls) if (c.kind == kind) n++;
        return n;
    }
    public int bound(Kind kind) {
        int n = 0;
        for (var c : controls) if (c.kind == kind) {
            for (int pin = 0; pin < kind.outputs(); pin++) if (c.output(pin) != StationSignals.UNBOUND) { n++; break; }
        }
        return n;
    }
    public int lit(Kind kind) {
        int n = 0;
        for (var c : controls) if (c.kind == kind && c.on) n++;
        return n;
    }
    public Control byId(int id) {
        for (var c : controls) if (c.id == id) return c;
        return null;
    }
    /** The control whose output is bound to an endpoint, or null. */
    public Control at(int endpoint) {
        if (endpoint == StationSignals.UNBOUND) return null;
        for (var c : controls) if (c.outputPin(endpoint) >= 0) return c;
        return null;
    }
    /** The control input bound to an endpoint, or null. */
    public Input inputAt(int endpoint) {
        if (endpoint == StationSignals.UNBOUND) return null;
        for (var c : controls) for (int slot = 0; slot < c.kind.inputs; slot++) if (c.inputs[slot] == endpoint) return new Input(c, slot);
        return null;
    }
    /** The timer whose hold is bound to an endpoint, or null. */
    public Control holdAt(int endpoint) {
        var input = inputAt(endpoint);
        return input != null && input.control.kind == Kind.TIMER ? input.control : null;
    }
    /** The control's number among its kind, from 1, in install order. */
    public int number(Control control) {
        int n = 0;
        for (var c : controls) {
            if (c.kind == control.kind) n++;
            if (c == control) return n;
        }
        return 0;
    }

    /**
     * Installs up to {@code items} items from the stack, each whole: an item whose sockets do not all fit is left.
     * Returns how many items were used.
     */
    int install(ItemStack stack, int items) {
        var kind = kind(stack);
        if (kind == null) return 0;
        var panel = kind != Kind.LEVER && kind != Kind.BUTTON ? ChannelSwitchEntity.Panel.SINGLE
            : stack.getOrDefault(LightingContent.SWITCH_PANEL.get(), ChannelSwitchEntity.Panel.SINGLE);
        int used = 0;
        while (used < Math.min(items, stack.getCount()) && count(kind) + panel.count() <= LIMIT) {
            for (int socket = 0; socket < ChannelSwitchEntity.SOCKETS; socket++) {
                if ((panel.installed() >> socket & 1) == 0) continue;
                var c = new Control(newId(), kind, panel.channel(socket), (panel.on() >> socket & 1) != 0);
                if (c.logic != null) {
                    c.part = stack.copyWithCount(1);
                    c.logic.unpack(stack.getOrDefault(LightingContent.LOGIC_SETTING.get(), 0));
                }
                controls.add(c);
            }
            used++;
        }
        if (used > 0) station.setChanged();
        return used;
    }

    ItemStack previewEject(Kind kind) {
        for (var c : controls.reversed()) if (c.kind == kind) return item(c);
        return ItemStack.EMPTY;
    }
    /** Takes out the last control of a kind as the item it came from, keeping a switch's colour and position. */
    ItemStack eject(Kind kind) {
        for (int i = controls.size() - 1; i >= 0; i--) {
            var c = controls.get(i);
            if (c.kind != kind) continue;
            controls.remove(i);
            station.setChanged();
            return item(c);
        }
        return ItemStack.EMPTY;
    }
    /** Takes every control out, for a machine reset. */
    List<ItemStack> ejectAll() {
        var out = new ArrayList<ItemStack>();
        for (var c : controls) out.add(item(c));
        controls.clear();
        return out;
    }
    private static ItemStack item(Control c) {
        if (c.logic != null) {
            var result = c.part.copyWithCount(1);
            c.logic.apply(result);
            return result;
        }
        var stack = c.kind.item();
        // A broken Create part drops plain too.
        if (c.kind != Kind.LEVER && c.kind != Kind.BUTTON) return stack;
        boolean lit = c.on && c.kind == Kind.LEVER;
        // A white switch that is off goes back as a plain one and still stacks, as from a broken panel.
        if (c.channel != 0 || lit)
            stack.set(LightingContent.SWITCH_PANEL.get(), new ChannelSwitchEntity.Panel(1, lit ? 1 : 0, List.of(c.channel)));
        return stack;
    }

    /** Binds a control's output to an endpoint and takes the endpoint's colour. Whatever else was on it is unbound. */
    boolean bind(int endpoint, Control control) { return bindOutput(endpoint, control, 0); }

    boolean bindOutput(int endpoint, Control control, int pin) {
        if (control == null || !controls.contains(control) || endpoint < 0 || endpoint >= StationChannels.ENDPOINTS) return false;
        if (pin < 0 || pin >= control.kind.outputs() || control.output(pin) == endpoint) return false;
        unbindAt(endpoint);
        station.signals.unbindAt(endpoint);
        control.setOutput(pin, endpoint);
        if (pin == 0) control.channel = endpoint & 15;
        station.setChanged();
        return true;
    }
    /** Binds one of a control's inputs to an endpoint. Whatever else was on the endpoint is unbound. */
    boolean bindInput(int endpoint, Control control, int slot) {
        if (control == null || !controls.contains(control) || slot < 0 || slot >= control.kind.inputs
                || endpoint < 0 || endpoint >= StationChannels.ENDPOINTS || control.inputs[slot] == endpoint) return false;
        unbindAt(endpoint);
        station.signals.unbindAt(endpoint);
        control.inputs[slot] = endpoint;
        control.restLogic();
        station.setChanged();
        return true;
    }
    /** Binds a timer's hold. */
    boolean bindHold(int endpoint, Control timer) {
        return timer != null && timer.kind == Kind.TIMER && bindInput(endpoint, timer, 0);
    }
    /** Clears a control's output or input off an endpoint. Returns whether one was there. */
    boolean unbindAt(int endpoint) {
        boolean changed = false;
        for (var c : controls) {
            int pin = c.outputPin(endpoint);
            if (pin >= 0) { c.setOutput(pin, StationSignals.UNBOUND); changed = true; }
            for (int slot = 0; slot < 2; slot++) if (c.inputs[slot] == endpoint) {
                c.inputs[slot] = StationSignals.UNBOUND;
                c.restLogic();
                changed = true;
            }
        }
        if (changed) station.setChanged();
        return changed;
    }
    /** Sets a timed part's period, clamped to Create's range. Returns whether it changed. */
    boolean setPeriod(Control control, int ticks) {
        if (control == null || !controls.contains(control)) return false;
        if (control.logic != null) {
            if (ticks < control.kind.minimumSetting() || ticks > control.kind.maximumSetting()
                    || !control.logic.configure(ticks)) return false;
            station.setChanged();
            return true;
        }
        if (!control.kind.timed()) return false;
        int next = Math.clamp(ticks, MIN_PERIOD, MAX_PERIOD);
        if (next == control.period) return false;
        control.period = next;
        if (control.kind == Kind.TIMER && control.state >= next) control.state = 0;
        station.setChanged();
        return true;
    }

    /** Flips a lever or latch, or presses a button that is up. Returns whether anything changed. */
    boolean operate(Control control, long now) {
        if (control == null || !control.kind.operable() || !controls.contains(control)) return false;
        if (control.kind == Kind.BUTTON) {
            if (control.on) return false;
            control.on = true;
            control.releaseAt = now + ChannelSwitchEntity.PULSE;
        } else control.on = !control.on;
        station.setChanged();
        return true;
    }

    /** Reads every input, then steps every part. Runs every tick while the station is placed. */
    void tick(long now) {
        boolean dirty = false;
        boolean baseline = settle > 1; // existing Create controls sample twice
        boolean circuitBaseline = settle > 0;
        if (circuitBaseline) settle--;
        for (var c : controls) {
            boolean a = read(c.inputs[0]), b = read(c.inputs[1]);
            if (c.logic != null) {
                boolean missing = false;
                for (int slot = 0; slot < c.kind.inputs; slot++) {
                    if (slot == 1 && !c.logic.usesSecondInput()) continue;
                    int addr = c.inputs[slot];
                    if (addr == StationSignals.UNBOUND) {
                        if (c.kind == Kind.GATE || slot == 0 && c.kind != Kind.SEQUENCER) missing = true;
                    } else {
                        var face = StationChannels.face(addr);
                        if (!(circuitBaseline ? station.channels.connectedNow(face) : station.channels.linked(face))) missing = true;
                    }
                }
                if (missing) dirty |= c.restLogic();
                else if (circuitBaseline) c.logic.baseline(a);
                else dirty |= c.logic.step(a, b);
                c.on = c.mask() != 0;
                c.high[0] = a;
                c.high[1] = b;
                continue;
            }
            if (baseline && c.kind != Kind.TIMER && c.kind != Kind.BUTTON) {
                // An input already on is not a new start: the repeater waits as if it had fired.
                if (c.kind == Kind.REPEATER && a && c.state <= 0) c.state = c.period + 2;
                c.high[0] = a;
                c.high[1] = b;
                continue;
            }
            switch (c.kind) {
                case LEVER -> { }
                case BUTTON -> { if (c.on && c.releaseAt <= now) c.on = false; }
                case TIMER -> timer(c, a);
                case LATCH -> latch(c, a, b);
                case TOGGLE -> { if (a && !c.high[0]) c.on = !c.on; }
                case EXTENDER -> extender(c, a);
                case REPEATER -> repeater(c, a);
            }
            c.high[0] = a;
            c.high[1] = b;
        }
        // Changing the countdown doesn't invalidate a station's crafting caches.
        if (dirty && station.getLevel() != null) station.getLevel().blockEntityChanged(station.getBlockPos());
    }
    private boolean read(int endpoint) {
        return endpoint != StationSignals.UNBOUND && station.channels.observed(StationChannels.face(endpoint), endpoint & 15) > 0;
    }
    /** Create's Pulse Timer: held, it rests at the start of its period; otherwise on for its first two ticks. */
    private static void timer(Control c, boolean held) {
        if (held) c.state = 0;
        else c.state = c.state >= c.period - 1 ? 0 : c.state + 1;
        c.on = !held && (c.period == 2 ? c.state == 0 : c.state <= 1);
    }
    /** Create's Powered Latch: each input acts on its edges, and a release hands over to the other input if it is on. */
    private static void latch(Control c, boolean set, boolean reset) {
        boolean wasSet = c.high[0], wasReset = c.high[1];
        if (set != wasSet) {
            if (set) c.on = true;
            else if (wasReset) c.on = false;
        }
        if (reset != wasReset) {
            if (reset) c.on = false;
            else if (wasSet) c.on = true;
        }
    }
    /** Create's Pulse Extender: on while the input is, then counting its period down once it falls. */
    private static void extender(Control c, boolean in) {
        if (c.state <= 0 && !in) return;
        if (in) {
            c.on = true;
            c.state = c.period;
        } else if (c.state == 1) {
            c.on = false;
            c.state = 0;
        } else c.state--;
    }
    /** Create's Pulse Repeater: a rising input starts the count; on for two ticks at its end; re-arms once the input falls. */
    private static void repeater(Control c, boolean in) {
        if (c.state <= 0 && !in) return;
        if (c.state > c.period + 1) {
            if (!in && !c.on) c.state = 0;
            return;
        }
        c.state++;
        if (c.state == c.period - 1 && !c.on) c.on = true;
        else if (c.state == c.period + 1 && c.on) c.on = false;
    }

    /**
     * A station going onto a belt or a companion, or placed from its item, releases its buttons and stops its timed
     * parts, so nothing waits to fire on its return. Levers and latches keep their positions. Inputs are read afresh
     * once it is placed again.
     */
    void rest() {
        settle = SETTLE;
        for (var c : controls) {
            c.restLogic();
            if (c.kind == Kind.BUTTON || c.kind.timed()) c.on = false;
            if (c.kind.timed()) c.state = 0;
            c.high[0] = c.high[1] = false;
        }
    }

    @Override
    public int level(Face face, int channel) {
        int at = StationChannels.index(face, channel);
        for (var c : controls) if (c.on) {
            int pin = c.outputPin(at);
            if (pin >= 0 && (c.mask() & (1 << pin)) != 0) return 15;
        }
        return 0;
    }

    void save(CompoundTag tag, HolderLookup.Provider registries) {
        if (controls.isEmpty()) return;
        var list = new ListTag();
        for (var c : controls) {
            var t = new CompoundTag();
            t.putString("Kind", c.kind.key);
            t.putInt("Channel", c.channel);
            if (c.logic != null) {
                t.put("Item", c.part.save(registries));
                c.logic.save(t);
                for (int pin = 1; pin < c.kind.outputs(); pin++)
                    if (c.output(pin) != StationSignals.UNBOUND) t.putString("Output" + pin, StationSignals.key(c.output(pin)));
            }
            if (c.endpoint != StationSignals.UNBOUND) t.putString("Endpoint", StationSignals.key(c.endpoint));
            // Positions and counts are kept, as the blocks keep theirs; a button's pulse never waits in a save.
            if (c.on && c.kind != Kind.BUTTON) t.putBoolean("On", true);
            if (c.kind.timed()) {
                t.putInt("Period", c.period);
                if (c.state > 0) t.putInt("State", c.state);
            }
            for (int slot = 0; slot < c.kind.inputs; slot++)
                if (c.inputs[slot] != StationSignals.UNBOUND) t.putString(slot == 0 ? "Hold" : "Input2", StationSignals.key(c.inputs[slot]));
            list.add(t);
        }
        tag.put("StationControls", list);
    }
    void load(CompoundTag tag, HolderLookup.Provider registries) {
        controls.clear();
        nextId = 1;
        settle = SETTLE;
        for (var e : tag.getList("StationControls", Tag.TAG_COMPOUND)) {
            var t = (CompoundTag) e;
            var kind = Kind.byKey(t.getString("Kind"));
            if (kind == null || count(kind) >= LIMIT) continue;
            var c = new Control(newId(), kind, t.getInt("Channel"), false);
            c.on = t.getBoolean("On") && kind != Kind.BUTTON;
            int at = StationSignals.endpoint(t.getString("Endpoint"));
            if (at != StationSignals.UNBOUND && at(at) == null && inputAt(at) == null) {
                c.endpoint = at;
                c.channel = at & 15;
            }
            if (c.logic != null) {
                c.part = ItemStack.parseOptional(registries, t.getCompound("Item"));
                if (kind(c.part) != kind || c.part.getCount() != 1) continue;
                c.logic.load(t);
                c.on = c.mask() != 0;
                for (int pin = 1; pin < kind.outputs(); pin++) {
                    int addr = StationSignals.endpoint(t.getString("Output" + pin));
                    if (addr != StationSignals.UNBOUND && c.outputPin(addr) < 0 && at(addr) == null && inputAt(addr) == null)
                        c.setOutput(pin, addr);
                }
            }
            if (kind.timed()) {
                c.period = Math.clamp(t.contains("Period") ? t.getInt("Period") : kind.defaultPeriod, MIN_PERIOD, MAX_PERIOD);
                c.state = Math.clamp(t.getInt("State"), 0, switch (kind) { case TIMER -> c.period - 1; case EXTENDER -> c.period; default -> c.period + 2; });
            }
            for (int slot = 0; slot < kind.inputs; slot++) {
                int in = StationSignals.endpoint(t.getString(slot == 0 ? "Hold" : "Input2"));
                if (in != StationSignals.UNBOUND && c.outputPin(in) < 0 && in != c.inputs[0] && at(in) == null && inputAt(in) == null)
                    c.inputs[slot] = in;
            }
            controls.add(c);
        }
    }

    /** The menu's view: each control's id, kind, number, endpoints, period and state. */
    void view(CompoundTag tag) {
        var list = new ListTag();
        for (var c : controls) {
            var t = new CompoundTag();
            t.putInt("Id", c.id);
            t.putString("Kind", c.kind.key);
            t.putInt("Number", number(c));
            t.putInt("Channel", c.channel);
            t.putInt("Endpoint", c.endpoint);
            t.putBoolean("On", c.on);
            t.putInt("Period", c.period());
            if (c.logic != null) {
                t.putIntArray("Extra", c.extra.clone());
                t.putInt("Mask", c.mask());
                if (c.kind == Kind.COUNTER) t.putInt("Count", c.logic.state());
            }
            t.putIntArray("Inputs", c.inputs.clone());
            t.putBoolean("High0", c.high[0]);
            t.putBoolean("High1", c.high[1]);
            list.add(t);
        }
        tag.put("Controls", list);
    }
}
