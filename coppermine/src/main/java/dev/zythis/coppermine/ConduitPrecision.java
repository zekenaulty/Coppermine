package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import net.minecraft.nbt.CompoundTag;

/** Settings only. Ingredient identity lives in the extraction filter. Its stock levels remain reserves. */
public record ConduitPrecision(Mode mode, int amount, int cap, boolean waitForBatch, boolean pulse, List<Integer> counts) {
    public enum Mode { OFF, FIRST_MATCH, SLOT_ROUND_ROBIN, ITEM_ROUND_ROBIN, RECIPE_RATIO }

    public static final ConduitPrecision OFF = new ConduitPrecision(Mode.OFF, 1, 0, true, false, List.of());

    public ConduitPrecision {
        if (counts.isEmpty()) counts = Collections.nCopies(ConduitFilter.SIZE, 1);
        counts = List.copyOf(counts);
        if (mode == null || amount < 1 || amount > 64 || cap != 0 && cap != 16 && cap != 32 && cap != 64
                || counts.size() != ConduitFilter.SIZE || counts.stream().anyMatch(n -> n < 1 || n > 64))
            throw new IllegalArgumentException("Invalid conduit order");
    }

    public int count(int slot) { return counts.get(slot); }

    ConduitPrecision edit(int action, int slot) {
        if (action == ConduitMenu.PRECISION_MODE) {
            var next = Mode.values()[(mode.ordinal() + 1) % Mode.values().length];
            return next == Mode.OFF ? OFF : new ConduitPrecision(next, amount, cap, waitForBatch, pulse, counts);
        }
        if (mode == Mode.OFF) return this;
        if (action == ConduitMenu.BATCH_CAP)
            return new ConduitPrecision(mode, amount, cap == 64 ? 0 : Math.max(16, cap * 2), waitForBatch, pulse, counts);
        if (action == ConduitMenu.BATCH_PULSE)
            return new ConduitPrecision(mode, amount, cap, waitForBatch, !pulse, counts);
        if (mode == Mode.RECIPE_RATIO) {
            if (action == ConduitMenu.BATCH_WAIT)
                return new ConduitPrecision(mode, amount, cap, !waitForBatch, pulse, counts);
            if (action == ConduitMenu.RATIO_DOWN || action == ConduitMenu.RATIO_UP) {
                var adjusted = new ArrayList<>(counts);
                adjusted.set(slot, Math.clamp(count(slot) + (action == ConduitMenu.RATIO_UP ? 1 : -1), 1, 64));
                return new ConduitPrecision(mode, amount, cap, waitForBatch, pulse, adjusted);
            }
        } else if (action == ConduitMenu.AMOUNT_DOWN || action == ConduitMenu.AMOUNT_UP) {
            int size = Math.clamp(amount + (action == ConduitMenu.AMOUNT_UP ? 1 : -1), 1, 64);
            return new ConduitPrecision(mode, size, cap, waitForBatch, pulse, counts);
        }
        return this;
    }

    CompoundTag save() {
        var tag = new CompoundTag();
        tag.putString("Mode", mode.name());
        tag.putByte("Amount", (byte) amount);
        tag.putByte("Cap", (byte) cap);
        tag.putBoolean("Wait", waitForBatch);
        tag.putBoolean("Pulse", pulse);
        tag.putIntArray("Counts", counts);
        return tag;
    }

    static ConduitPrecision load(CompoundTag tag) {
        var counts = new ArrayList<Integer>();
        for (int n : tag.getIntArray("Counts")) counts.add(n);
        return new ConduitPrecision(Mode.valueOf(tag.getString("Mode")), tag.getByte("Amount"), tag.getByte("Cap"),
                tag.getBoolean("Wait"), tag.getBoolean("Pulse"), counts);
    }
}
