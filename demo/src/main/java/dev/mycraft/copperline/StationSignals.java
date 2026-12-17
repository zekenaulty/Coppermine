package dev.mycraft.copperline;

import dev.mycraft.copperline.MachineItemSides.Face;
import java.util.Arrays;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;

/**
 * A station's built-in signals (#162): one pause input and a set of status outputs, each bound to one channel endpoint
 * (#171). These come with the station, unlike control modules, which are installed (#212).
 *
 * <p><b>Pause.</b> An unbound pause reads block redstone, as stations always have: any signal into the block pauses it.
 * Bound to an endpoint, it reads that endpoint instead and ignores block redstone. A table's pause holds its face item
 * transfers. A refinery's pause also holds the plant, its crafting grid, its kiln for golems and its installed hearth.
 *
 * <p><b>Outputs</b> drive their endpoint at 15 while their condition holds and 0 otherwise. The pause reads only
 * other sources on its endpoint's network ({@link StationChannels#observed}), so an output never pauses its own
 * station, even when both share a network. A loop that leaves through the station's outputs and returns as block
 * redstone, or through other machines, is the builder's own.
 *
 * <p>An endpoint carries at most one signal, and each signal has at most one endpoint. Bindings are saved with the
 * station and kept on a belt, where the station is inert.
 */
public final class StationSignals implements StationChannels.Writer {
    public enum Role {
        PAUSE("pause", true, false),
        RUNNING("running", false, true),
        PAUSED("paused", false, false),
        OUTPUT_HELD("output_held", false, true),
        NEEDS_FLUIDS("needs_fluids", false, true),
        NO_DRIVE("no_drive", false, true),
        KILN_COLD("kiln_cold", false, true),
        DRAWER_FULL("drawer_full", false, false);

        private static final Role[] ALL = values();
        private final String key;
        public final boolean input, refineryOnly;

        Role(String key, boolean input, boolean refineryOnly) {
            this.key = key;
            this.input = input;
            this.refineryOnly = refineryOnly;
        }

        public String key() { return key; }
        public int bit() { return 1 << ordinal(); }
        public static Role byId(int id) { return id >= 0 && id < ALL.length ? ALL[id] : null; }
        static Role byKey(String key) {
            for (var role : ALL) if (role.key.equals(key)) return role;
            return null;
        }
    }

    public static final int UNBOUND = -1;
    /** The refinery's own outputs, which only its plant tick sets. */
    static final int PLANT = Role.RUNNING.bit() | Role.OUTPUT_HELD.bit() | Role.NEEDS_FLUIDS.bit() | Role.NO_DRIVE.bit()
            | Role.KILN_COLD.bit();
    private static final Role[] ROLES = Role.values();

    private final ProjectTableEntity station;
    private final int[] binding = new int[ROLES.length];
    /** Lit outputs, one bit per role. */
    private int lit, plant;
    private boolean paused;

    StationSignals(ProjectTableEntity station) {
        this.station = station;
        Arrays.fill(binding, UNBOUND);
    }

    /** Whether this station has the signal: the refinery's plant outputs need a refinery. */
    public boolean offers(Role role) { return role != null && (!role.refineryOnly || station.owningRefinery() != null); }

    /** The endpoint a signal is bound to, or {@link #UNBOUND}. */
    public int endpoint(Role role) { return binding[role.ordinal()]; }
    /** The signal bound to an endpoint, or null. */
    public Role at(int endpoint) {
        for (var role : ROLES) if (binding[role.ordinal()] == endpoint) return role;
        return null;
    }
    public boolean hasBindings() {
        for (int b : binding) if (b != UNBOUND) return true;
        return false;
    }

    /**
     * Puts {@code role} on an endpoint, or with a null role clears the endpoint. A signal already elsewhere moves here;
     * one already here is unbound. Returns whether anything changed.
     */
    public boolean bind(int endpoint, Role role) {
        if (endpoint < 0 || endpoint >= StationChannels.ENDPOINTS || role != null && !offers(role)) return false;
        var current = at(endpoint);
        if (current == role) return false;
        if (current != null) binding[current.ordinal()] = UNBOUND;
        if (role != null) {
            station.controls.unbindAt(endpoint); // one source per endpoint
            binding[role.ordinal()] = endpoint;
        }
        station.setChanged();
        return true;
    }
    /** Clears whatever signal is on an endpoint. Returns whether one was there. */
    boolean unbindAt(int endpoint) {
        var current = at(endpoint);
        if (current == null) return false;
        binding[current.ordinal()] = UNBOUND;
        station.setChanged();
        return true;
    }
    boolean clear() {
        if (!hasBindings()) return false;
        Arrays.fill(binding, UNBOUND);
        return true;
    }

    /**
     * Whether the station's pause holds it. A station on a belt never pauses this way. The client cannot see channels,
     * so there only an unbound pause reads true, from block redstone.
     */
    public boolean paused() {
        var level = station.getLevel();
        if (level == null || !level.isClientSide) return paused && !station.portable();
        return binding[Role.PAUSE.ordinal()] == UNBOUND && !station.portable() && level.hasNeighborSignal(station.getBlockPos());
    }
    /** Reads the pause input now, from block redstone or from its endpoint's other sources. */
    private boolean readPause(ServerLevel level) {
        if (station.portable() || station.isRemoved()) return false;
        int at = binding[Role.PAUSE.ordinal()];
        if (at == UNBOUND) return level.hasNeighborSignal(station.getBlockPos());
        return station.channels.observed(StationChannels.face(at), at & 15) > 0;
    }

    /** The plant's lit outputs, set by the refinery each tick. */
    void plant(int bits) { plant = bits & PLANT; }

    /** Runs before the station's channels each tick: reads the pause and settles what the outputs show. */
    void tick(ServerLevel level) {
        if (station.portable() || station.isRemoved()) { paused = false; lit = plant = 0; return; }
        paused = readPause(level);
        int bits = plant;
        if (paused) bits |= Role.PAUSED.bit();
        if (binding[Role.DRAWER_FULL.ordinal()] != UNBOUND && station.drawerFull()) bits |= Role.DRAWER_FULL.bit();
        int bound = 0;
        for (var role : ROLES) if (!role.input && binding[role.ordinal()] != UNBOUND) bound |= role.bit();
        lit = bits & bound;
    }

    /** Whether a bound output is lit now. An unbound output never is. */
    public boolean lit(Role role) { return (lit & role.bit()) != 0; }

    @Override
    public int level(Face face, int channel) {
        if (lit == 0) return 0;
        int at = StationChannels.index(face, channel);
        for (var role : ROLES) if (!role.input && binding[role.ordinal()] == at && (lit & role.bit()) != 0) return 15;
        return 0;
    }

    void save(CompoundTag tag) {
        if (!hasBindings()) return;
        var t = new CompoundTag();
        for (var role : ROLES) {
            int at = binding[role.ordinal()];
            if (at != UNBOUND) t.putString(role.key, key(at));
        }
        tag.put("StationSignals", t);
    }
    void load(CompoundTag tag) {
        Arrays.fill(binding, UNBOUND);
        var t = tag.getCompound("StationSignals");
        for (var key : t.getAllKeys()) {
            var role = Role.byKey(key);
            int at = endpoint(t.getString(key));
            // A later binding to the same endpoint would leave two signals on it: keep the first.
            if (role != null && at != UNBOUND && at(at) == null) binding[role.ordinal()] = at;
        }
    }
    /** An endpoint as saved: face key, a dot, channel. */
    static String key(int endpoint) { return StationChannels.face(endpoint).key() + "." + (endpoint & 15); }
    static int endpoint(String key) {
        int dot = key.indexOf('.');
        if (dot < 0) return UNBOUND;
        Face face = null;
        for (var f : Face.values()) if (f.key().equals(key.substring(0, dot))) face = f;
        try {
            int channel = Integer.parseInt(key.substring(dot + 1));
            return face == null || channel < 0 || channel > 15 ? UNBOUND : StationChannels.index(face, channel);
        } catch (NumberFormatException e) {
            return UNBOUND;
        }
    }

    /** The menu's view: offered signals, bindings, lit outputs and the pause. */
    void view(CompoundTag tag) {
        int offered = 0;
        for (var role : ROLES) if (offers(role)) offered |= role.bit();
        tag.putInt("SignalsOffered", offered);
        tag.putIntArray("SignalBindings", binding.clone());
        tag.putInt("SignalsLit", lit);
        tag.putBoolean("SignalPaused", paused);
    }
}
