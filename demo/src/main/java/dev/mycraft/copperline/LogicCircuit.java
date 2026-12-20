package dev.mycraft.copperline;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/** Shared, tick-driven behavior for a placed circuit and its installed counterpart. Outputs are a bit mask. */
public final class LogicCircuit {
    public enum Type {
        FORMER("pulse_former", 1, 1, 1, 3),
        GATE("logic_gate", 2, 1, 1, 7),
        COUNTER("batch_counter", 2, 1, 16, 9999),
        CELL("state_cell", 2, 2, 100, 72000),
        SEQUENCER("signal_sequencer", 2, 4, 20, 1200);

        public final String key;
        public final int inputs, outputs, initial, maximum;
        Type(String key, int inputs, int outputs, int initial, int maximum) {
            this.key = key;
            this.inputs = inputs;
            this.outputs = outputs;
            this.initial = initial;
            this.maximum = maximum;
        }

        public int minimum() { return this == CELL || this == SEQUENCER ? 2 : 1; }

        public String setting(int value) {
            int n = Math.clamp(value, minimum(), maximum);
            return switch (this) {
                case FORMER -> switch (n) { case 1 -> "Rise"; case 2 -> "Fall"; default -> "Both"; };
                case GATE -> switch (n) {
                    case 1 -> "AND"; case 2 -> "OR"; case 3 -> "XOR"; case 4 -> "NAND";
                    case 5 -> "NOR"; case 6 -> "XNOR"; default -> "NOT";
                };
                case COUNTER -> "×" + n;
                case CELL, SEQUENCER -> n + "t";
            };
        }
    }

    final Type type;
    int setting;
    private int state, mask, phase;
    private boolean last, ready;

    LogicCircuit(Type type) {
        this.type = type;
        setting = type.initial;
    }

    int mask() { return mask; }
    int state() { return state; }

    boolean configure(int n) {
        n = Math.clamp(n, type.minimum(), type.maximum);
        if (n == setting) return false;
        setting = n;
        // A change must never synthesize a completion or a fresh edge.
        if (type == Type.COUNTER) state = Math.min(state, setting);
        if (type == Type.GATE || type == Type.FORMER) rest();
        return true;
    }

    /** Detaching, rewiring and packing drop transient work but retain progress and phase. */
    boolean rest() {
        boolean changed = mask != 0 || type != Type.COUNTER && state != 0;
        ready = false;
        mask = 0;
        if (type != Type.COUNTER) state = 0;
        return changed;
    }

    boolean usesSecondInput() {
        return type.inputs == 2 && !(type == Type.GATE && setting == 7);
    }

    /** Baseline high inputs after load without consuming any remaining loaded ticks. */
    void baseline(boolean a) {
        last = a;
        ready = true;
    }

    boolean step(boolean a, boolean b) {
        boolean rising = ready && a && !last, falling = ready && !a && last;
        baseline(a);
        int before = state, old = mask, oldPhase = phase;
        switch (type) {
            case FORMER -> {
                if (state > 0) state--;
                else if (rising && setting != 2 || falling && setting != 1) state = 2;
                mask = state > 0 ? 1 : 0;
            }
            case GATE -> {
                boolean high = switch (setting) {
                    case 1 -> a && b; case 2 -> a || b; case 3 -> a != b; case 4 -> !(a && b);
                    case 5 -> !(a || b); case 6 -> a == b; default -> !a;
                };
                mask = high ? 1 : 0;
            }
            case COUNTER -> {
                if (b) state = 0;
                else if (rising && state < setting) state++;
                mask = state >= setting ? 1 : 0;
            }
            case CELL -> {
                // Positive = loaded run ticks remaining. Negative = loaded done ticks remaining.
                if (b) state = 0;
                else if (state > 0) { if (--state == 0) state = -2; }
                else if (state < 0) state++;
                else if (rising) state = setting;
                mask = state > 0 ? 1 : state < 0 ? 2 : 0;
            }
            case SEQUENCER -> {
                if (b) { phase = state = 0; mask = 0; }
                else if (a) mask = 0;
                else {
                    if (state == 0) state = setting;
                    mask = 1 << phase;
                    if (--state == 0) phase = (phase + 1) & 3;
                }
            }
        }
        return before != state || old != mask || oldPhase != phase;
    }

    /** Items carry only a bounded setting plus durable progress, with the default omitted for stacking. */
    int packed() {
        int progress = type == Type.SEQUENCER ? phase : type == Type.COUNTER ? state : 0;
        return progress == 0 && setting == type.initial ? 0 : (setting << 14) | progress;
    }

    void unpack(int value) {
        setting = value == 0 ? type.initial : Math.clamp(value >>> 14, type.minimum(), type.maximum);
        state = value & 16383;
        rest();
        if (type == Type.SEQUENCER) phase = value & 3;
        if (type == Type.COUNTER) state = Math.min(state, setting);
    }

    void apply(ItemStack stack) {
        if (packed() == 0) stack.remove(LightingContent.LOGIC_SETTING.get());
        else stack.set(LightingContent.LOGIC_SETTING.get(), packed());
    }

    void save(CompoundTag tag) {
        tag.putInt("Logic", packed());
        if (mask != 0) tag.putInt("Drive", mask);
        if (type == Type.CELL || type == Type.FORMER || type == Type.SEQUENCER) tag.putInt("Remaining", state);
    }

    void load(CompoundTag tag) {
        unpack(tag.getInt("Logic"));
        if (type == Type.CELL) state = Math.clamp(tag.getInt("Remaining"), -2, type.maximum);
        if (type == Type.SEQUENCER) state = Math.clamp(tag.getInt("Remaining"), 0, type.maximum);
        if (type == Type.FORMER) state = Math.clamp(tag.getInt("Remaining"), 0, 2);
        // Keep a held level steady while the station resamples its networks. Never load overlapping pins.
        int drive = tag.getInt("Drive");
        if (drive > 0 && drive < (1 << type.outputs) && Integer.bitCount(drive) == 1) mask = drive;
    }
}
