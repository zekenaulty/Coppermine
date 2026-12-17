package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/**
 * Levers and buttons installed in a station (#212). Each comes from a real Channel Switch or Channel Button item,
 * one control per socket, and goes back out as a one-switch item, so nothing is gained or lost.
 *
 * <p>A control drives one (face, channel) endpoint once it is bound (#171). A lever stays on until switched off. A
 * button stays on for {@link ChannelSwitchEntity#PULSE} ticks, and pressing it again while it is down does nothing,
 * as with the standalone blocks. The strongest source on a network wins, as with any other source.
 *
 * <p>A station on a belt or a companion keeps its controls and their bindings but drives nothing: a lever keeps its
 * position, and a pressed button releases at once. A button's pulse is not saved: a station that unloads or is packed
 * mid-pulse comes back with the button released, so nothing fires late. A station's own controls are one source
 * with its other outputs, so they never pause the station itself (see {@link StationSignals}).
 */
public final class StationControls implements StationChannels.Writer {
    public static final int LIMIT = 16;

    public enum Kind {
        LEVER("lever"), BUTTON("button");

        private final String key;
        Kind(String key) { this.key = key; }
        public String key() { return key; }
        static Kind byKey(String key) {
            for (var kind : values()) if (kind.key.equals(key)) return kind;
            return null;
        }
        /** The item a control of this kind is made from and ejected as. */
        public ItemStack item() { return new ItemStack(this == LEVER ? LightingContent.SWITCH_ITEM.get() : LightingContent.BUTTON_ITEM.get()); }
    }

    /** One installed lever or button. Its id stays the same while it is installed, so a stale request cannot reach another. */
    public static final class Control {
        public final int id;
        public final Kind kind;
        int channel, endpoint = StationSignals.UNBOUND;
        boolean on;
        long releaseAt;

        Control(int id, Kind kind, int channel, boolean on) {
            this.id = id;
            this.kind = kind;
            this.channel = channel & 15;
            this.on = on && kind == Kind.LEVER;
        }

        public int channel() { return channel; }
        public int endpoint() { return endpoint; }
        public boolean on() { return on; }
    }

    private final ProjectTableEntity station;
    private final List<Control> controls = new ArrayList<>();
    private int nextId = 1;

    StationControls(ProjectTableEntity station) { this.station = station; }

    /** The kind of control an item installs as, or null. */
    public static Kind kind(ItemStack stack) {
        if (stack.is(LightingContent.SWITCH_ITEM.get())) return Kind.LEVER;
        if (stack.is(LightingContent.BUTTON_ITEM.get())) return Kind.BUTTON;
        return null;
    }
    /** How many controls one item holds: one per installed socket of its panel. */
    public static int sockets(ItemStack stack) {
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
        for (var c : controls) if (c.kind == kind && c.endpoint != StationSignals.UNBOUND) n++;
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
    /** The control bound to an endpoint, or null. */
    public Control at(int endpoint) {
        for (var c : controls) if (c.endpoint == endpoint) return c;
        return null;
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
        var panel = stack.getOrDefault(LightingContent.SWITCH_PANEL.get(), ChannelSwitchEntity.Panel.SINGLE);
        int used = 0;
        while (used < Math.min(items, stack.getCount()) && count(kind) + panel.count() <= LIMIT) {
            for (int socket = 0; socket < ChannelSwitchEntity.SOCKETS; socket++) {
                if ((panel.installed() >> socket & 1) == 0) continue;
                controls.add(new Control(nextId++, kind, panel.channel(socket), (panel.on() >> socket & 1) != 0));
            }
            used++;
        }
        if (used > 0) station.setChanged();
        return used;
    }

    /** Takes out the last control of a kind as a one-switch item that keeps its colour and position. */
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
        var stack = c.kind.item();
        boolean lit = c.on && c.kind == Kind.LEVER;
        // A white switch that is off goes back as a plain one and still stacks, as from a broken panel.
        if (c.channel != 0 || lit)
            stack.set(LightingContent.SWITCH_PANEL.get(), new ChannelSwitchEntity.Panel(1, lit ? 1 : 0, List.of(c.channel)));
        return stack;
    }

    /** Binds a control to an endpoint and takes the endpoint's colour. Whatever else was on the endpoint is unbound. */
    boolean bind(int endpoint, Control control) {
        if (control == null || !controls.contains(control) || endpoint < 0 || endpoint >= StationChannels.ENDPOINTS) return false;
        if (control.endpoint == endpoint) return false;
        unbindAt(endpoint);
        station.signals.unbindAt(endpoint);
        control.endpoint = endpoint;
        control.channel = endpoint & 15;
        station.setChanged();
        return true;
    }
    /** Clears a control off an endpoint. Returns whether one was there. */
    boolean unbindAt(int endpoint) {
        var c = at(endpoint);
        if (c == null) return false;
        c.endpoint = StationSignals.UNBOUND;
        station.setChanged();
        return true;
    }

    /** Flips a lever, or presses a button that is up. Returns whether anything changed. */
    boolean operate(Control control, long now) {
        if (control == null || !controls.contains(control)) return false;
        if (control.kind == Kind.LEVER) control.on = !control.on;
        else if (control.on) return false;
        else {
            control.on = true;
            control.releaseAt = now + ChannelSwitchEntity.PULSE;
        }
        station.setChanged();
        return true;
    }

    /** Releases buttons whose pulse has ended. Runs every tick while the station is placed. */
    void tick(long now) {
        for (var c : controls) if (c.kind == Kind.BUTTON && c.on && c.releaseAt <= now) c.on = false;
    }
    /** A station going onto a belt or a companion releases its buttons, so no pulse waits for its return. */
    void rest() {
        for (var c : controls) if (c.kind == Kind.BUTTON) c.on = false;
    }

    @Override
    public int level(Face face, int channel) {
        int at = StationChannels.index(face, channel);
        for (var c : controls) if (c.on && c.endpoint == at) return 15;
        return 0;
    }

    void save(CompoundTag tag) {
        if (controls.isEmpty()) return;
        var list = new ListTag();
        for (var c : controls) {
            var t = new CompoundTag();
            t.putString("Kind", c.kind.key);
            t.putInt("Channel", c.channel);
            if (c.endpoint != StationSignals.UNBOUND) t.putString("Endpoint", StationSignals.key(c.endpoint));
            if (c.on && c.kind == Kind.LEVER) t.putBoolean("On", true);
            list.add(t);
        }
        tag.put("StationControls", list);
    }
    void load(CompoundTag tag) {
        controls.clear();
        nextId = 1;
        for (var e : tag.getList("StationControls", Tag.TAG_COMPOUND)) {
            var t = (CompoundTag) e;
            var kind = Kind.byKey(t.getString("Kind"));
            if (kind == null || count(kind) >= LIMIT) continue;
            var c = new Control(nextId++, kind, t.getInt("Channel"), t.getBoolean("On"));
            int at = StationSignals.endpoint(t.getString("Endpoint"));
            if (at != StationSignals.UNBOUND && at(at) == null) {
                c.endpoint = at;
                c.channel = at & 15;
            }
            controls.add(c);
        }
    }

    /** The menu's view: each control's id, kind, number, endpoint and position. */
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
            list.add(t);
        }
        tag.put("Controls", list);
    }
}
