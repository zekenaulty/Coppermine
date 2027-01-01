package dev.zythis.coppermine;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.DyeColor;

/**
 * One face's settings for one conduit domain, in the manner of an Ender IO conduit connection.
 * Items and fluids: insert and extract, each with a colour channel and its own filter; redstone control
 * (always, with signal, without signal, never) read directly or from a redstone channel; priority, round robin,
 * self-feed and speed. Energy uses insert, extract, redstone control and speed. Redstone faces output a channel
 * into the block beside them (insert) or input that block's signal into a channel (extract), and may invert
 * the output or make it strong.
 */
public final class ConduitPort {
    public enum Control {
        ALWAYS("Always"), WITH_SIGNAL("With signal"), WITHOUT_SIGNAL("Without signal"), NEVER("Never");
        private final String label;
        Control(String label) { this.label = label; }
        public String label() { return label; }
    }

    /** Items per second. Up to a stack moves once a second; faster rates move a stack every 10 or 5 ticks. */
    public static final int[] ITEM_RATES = {1, 4, 8, 16, 32, 64, 128, 256};
    /** Millibuckets per tick, moved every {@link #FLUID_INTERVAL} ticks. */
    public static final int[] FLUID_RATES = {25, 50, 100, 250, 500, 1000, 4000};
    /** FE per tick, moved every {@link FeNetwork#STEP} ticks. */
    public static final int[] ENERGY_RATES = {64, 256, 1024, 4096, 16384, 65536};
    public static final int FLUID_INTERVAL = 5;
    public static final int MIN_PRIORITY = -99, MAX_PRIORITY = 99;

    public final ConduitDomain domain;
    public boolean insert, extract;
    public int insertChannel, extractChannel;
    public Control control = Control.WITHOUT_SIGNAL;
    /** -1 reads the signal on the conduit itself; 0..15 reads that redstone channel of the conduit's network. */
    public int signalChannel = -1;
    public int priority;
    public boolean roundRobin = true, selfFeed;
    public int speed;
    public boolean invert, strong;
    public final ConduitFilter insertFilter = new ConduitFilter(), extractFilter = new ConduitFilter();
    private ConduitPrecision precision = ConduitPrecision.OFF;
    ConduitOrder order;

    public ConduitPrecision precision() { return precision; }
    public boolean precisionBusy() { return order != null && order.busy(); }

    public boolean precision(ConduitPrecision settings) {
        if (domain != ConduitDomain.ITEM || settings == null || precisionBusy()) return false;
        if (settings.mode() == ConduitPrecision.Mode.OFF) settings = ConduitPrecision.OFF;
        if (!precision.equals(settings)) {
            var next = settings == ConduitPrecision.OFF ? null : new ConduitOrder();
            if (next != null && order != null && settings.pulse() && precision.pulse()) {
                next.high = order.high;
                next.pending = order.pending;
            }
            precision = settings;
            order = next;
        }
        return true;
    }

    /** Round-robin position among the receivers. Saved, but not part of the settings. */
    public int cursor;
    // Traffic state stays on the destination when copying settings. Only the primary holds a schedule.
    ConduitSchedule schedule;
    int channelRank, ruleRank;
    int[] recentService;

    void writeTurns(CompoundTag tag) {
        if (cursor != 0) tag.putInt("Cursor", cursor);
        if (channelRank != 0) tag.putInt("ChannelRank", channelRank);
        if (ruleRank != 0) tag.putByte("RuleRank", (byte) ruleRank);
        if (recentService != null) tag.putIntArray("RecentService", recentService.clone());
    }

    void readTurns(CompoundTag tag) {
        cursor = tag.getInt("Cursor");
        schedule = null;
        channelRank = tag.getInt("ChannelRank") & 0xfff;
        ruleRank = Math.clamp(tag.getByte("RuleRank"), 0, 95);
        var saved = tag.getIntArray("RecentService");
        recentService = saved.length == 3 ? saved.clone() : null;
    }

    public final Direction target;
    public final int rule;
    private final boolean primary;

    public ConduitPort(ConduitDomain domain) {
        this(domain, null, 0, true);
    }

    ConduitPort(ConduitDomain domain, Direction target, int rule, boolean primary) {
        this.target = target;
        this.rule = rule;
        this.primary = primary;
        this.domain = domain;
        reset();
    }

    public void reset() {
        if (precisionBusy()) return;
        // Energy flows to every machine it touches, as before ports existed. Items, fluids and redstone start off.
        precision = ConduitPrecision.OFF;
        order = null;
        insert = primary && domain == ConduitDomain.ENERGY;
        extract = false;
        insertChannel = extractChannel = rule;
        control = Control.WITHOUT_SIGNAL;
        signalChannel = -1;
        priority = 0;
        roundRobin = true;
        selfFeed = false;
        speed = defaultSpeed(domain);
        invert = strong = false;
        insertFilter.clear();
        extractFilter.clear();
        cursor = 0;
    }

    public static int defaultSpeed(ConduitDomain d) {
        return switch (d) {
            case ITEM -> 5;
            case FLUID, ENERGY -> 2;
            default -> 0;
        };
    }

    public static int speeds(ConduitDomain d) {
        return switch (d) {
            case ITEM -> ITEM_RATES.length;
            case FLUID -> FLUID_RATES.length;
            case ENERGY -> ENERGY_RATES.length;
            default -> 1;
        };
    }

    public int rate() {
        return switch (domain) {
            case ITEM -> ITEM_RATES[speed];
            case FLUID -> FLUID_RATES[speed];
            case ENERGY -> ENERGY_RATES[speed];
            default -> 0;
        };
    }

    public String rateLabel() {
        return switch (domain) {
            case ITEM -> rate() + " items/s";
            case FLUID -> rate() + " mB/t";
            case ENERGY -> FeNetwork.fe(rate()) + " FE/t";
            default -> "";
        };
    }

    /** Ticks between an item face's pulls. */
    public int itemInterval() {
        int r = rate();
        return r <= 64 ? 20 : r <= 128 ? 10 : 5;
    }

    /** Items an item face moves per pull. */
    public int itemBatch() {
        return Math.min(64, rate());
    }

    public boolean active() {
        return insert || extract;
    }

    public static String channelName(int channel) {
        return channel < 0 ? "Direct" : DyeColor.byId(channel).getName().replace('_', ' ');
    }

    /** True when the face's redstone control lets it extract now. */
    boolean allows(int signal) {
        return switch (control) {
            case ALWAYS -> true;
            case WITH_SIGNAL -> signal > 0;
            case WITHOUT_SIGNAL -> signal == 0;
            case NEVER -> false;
        };
    }

    public CompoundTag save(HolderLookup.Provider r) {
        var tag = new CompoundTag();
        if (order != null) tag.put("Precision", precision.save());
        tag.putBoolean("Insert", insert);
        tag.putBoolean("Extract", extract);
        if (insertChannel != 0) tag.putByte("InsertChannel", (byte) insertChannel);
        if (extractChannel != 0) tag.putByte("ExtractChannel", (byte) extractChannel);
        if (control != Control.WITHOUT_SIGNAL) tag.putString("Control", control.name());
        if (signalChannel >= 0) tag.putByte("SignalChannel", (byte) signalChannel);
        if (priority != 0) tag.putInt("Priority", priority);
        if (!roundRobin) tag.putBoolean("RoundRobin", false);
        if (selfFeed) tag.putBoolean("SelfFeed", true);
        if (speed != defaultSpeed(domain)) tag.putByte("Speed", (byte) speed);
        if (invert) tag.putBoolean("Invert", true);
        if (strong) tag.putBoolean("Strong", true);
        if (!insertFilter.isDefault()) tag.put("InsertFilter", insertFilter.save(r));
        if (!extractFilter.isDefault()) tag.put("ExtractFilter", extractFilter.save(r));
        return tag;
    }

    public void load(CompoundTag tag, HolderLookup.Provider r) {
        if (precisionBusy()) return;
        reset();
        if (tag.contains("Insert")) insert = tag.getBoolean("Insert");
        extract = tag.getBoolean("Extract");
        if (domain == ConduitDomain.ITEM && tag.contains("Precision")) {
            try { precision(ConduitPrecision.load(tag.getCompound("Precision"))); }
            catch (IllegalArgumentException badOrder) { extract = false; }
        }
        insertChannel = tag.getByte("InsertChannel") & 15;
        extractChannel = tag.getByte("ExtractChannel") & 15;
        if (tag.contains("Control")) {
            try { control = Control.valueOf(tag.getString("Control")); } catch (IllegalArgumentException ignored) { }
        }
        signalChannel = tag.contains("SignalChannel") ? tag.getByte("SignalChannel") & 15 : -1;
        priority = Math.clamp(tag.getInt("Priority"), MIN_PRIORITY, MAX_PRIORITY);
        roundRobin = !tag.contains("RoundRobin") || tag.getBoolean("RoundRobin");
        selfFeed = tag.getBoolean("SelfFeed");
        if (tag.contains("Speed")) speed = Math.clamp(tag.getByte("Speed"), 0, speeds(domain) - 1);
        invert = tag.getBoolean("Invert");
        strong = tag.getBoolean("Strong");
        insertFilter.load(tag.getCompound("InsertFilter"), r);
        extractFilter.load(tag.getCompound("ExtractFilter"), r);
    }

    /** Only the owning block entity may replace traffic, and only from its own save. */
    void restore(CompoundTag tag, HolderLookup.Provider r, boolean packet) {
        order = null;
        load(tag, r);
        readTurns(tag);
        if (!packet && order != null) order.read(tag, r);
    }

    public boolean isDefault(HolderLookup.Provider r) {
        return save(r).equals(new ConduitPort(domain, target, rule, primary).save(r));
    }
}
