package dev.zythis.coppermine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

/** Paid stages belong to a physical arm, independently of the editable ports on it. */
final class ConduitHardware {
    static final int MAX = 4;
    private static final String TAG = "ExtractionStages";
    // Stable on disk, independent of enum ordinals. Item colors, fluid colors, then uncolored FE.
    private static final int WIDTH = 33;
    private static final Direction[] ARMS = Direction.values();
    static final ConduitHardware EMPTY = new ConduitHardware(null, 0);

    record Key(Direction arm, ConduitDomain domain, int color) {
        Key {
            Objects.requireNonNull(arm);
            boolean valid = switch (domain) {
                case ITEM, FLUID -> color >= 0 && color < 16;
                case ENERGY -> color == -1;
                default -> false;
            };
            if (!valid) throw new IllegalArgumentException("Unsupported extraction channel");
        }

        private int index() {
            return arm.ordinal() * WIDTH + switch (domain) {
                case ITEM -> color;
                case FLUID -> 16 + color;
                case ENERGY -> 32;
                default -> throw new IllegalStateException();
            };
        }
    }

    record Installation(Key key, int count) {}

    private final byte[] stages;
    private final int total;

    private ConduitHardware(byte[] stages, int total) {
        this.stages = stages;
        this.total = total;
    }

    int count(Key key) {
        return stages == null ? 0 : stages[key.index()];
    }

    List<Installation> installed() {
        if (stages == null) return List.of();
        var entries = new ArrayList<Installation>();
        for (var arm : ARMS) {
            for (int slot = 0; slot < WIDTH; slot++) {
                int n = stages[arm.ordinal() * WIDTH + slot];
                if (n == 0) continue;
                var domain = slot < 16 ? ConduitDomain.ITEM : slot < 32 ? ConduitDomain.FLUID : ConduitDomain.ENERGY;
                entries.add(new Installation(new Key(arm, domain, slot == 32 ? -1 : slot % 16), n));
            }
        }
        return List.copyOf(entries);
    }

    ConduitHardware with(Key key, int value) {
        if (value < 0 || value > MAX) throw new IllegalArgumentException("Bad stage count");
        int next = total - count(key) + value;
        if (next == 0) return EMPTY;
        byte[] edited = stages == null ? new byte[WIDTH * ARMS.length] : stages.clone();
        edited[key.index()] = (byte) value;
        return new ConduitHardware(edited, next);
    }

    static ItemStack stage() { return new ItemStack(WaterMillContent.gearStage()); }

    void drop(ServerLevel level, BlockPos pos) {
        if (total == 0) return;
        var part = stage();
        for (int remaining = total; remaining > 0; remaining -= part.getMaxStackSize())
            Block.popResource(level, pos, part.copyWithCount(Math.min(remaining, part.getMaxStackSize())));
    }

    void write(CompoundTag tag) {
        tag.remove(TAG);
        if (stages == null) return;
        var faces = new CompoundTag();
        for (var arm : ARMS) {
            int offset = WIDTH * arm.ordinal();
            for (int i = offset; i < offset + WIDTH; i++) {
                if (stages[i] == 0) continue;
                faces.putByteArray(arm.getName(), Arrays.copyOfRange(stages, offset, offset + WIDTH));
                break;
            }
        }
        tag.put(TAG, faces);
    }

    static ConduitHardware read(CompoundTag tag) {
        if (!tag.contains(TAG)) return EMPTY;
        var faces = tag.getCompound(TAG);
        byte[] stages = new byte[WIDTH * ARMS.length];
        int total = 0;
        for (var arm : ARMS) {
            var saved = faces.getByteArray(arm.getName());
            if (saved.length != WIDTH) continue;
            for (int i = 0; i < WIDTH; i++) {
                if (saved[i] <= 0 || saved[i] > MAX) continue;
                stages[WIDTH * arm.ordinal() + i] = saved[i];
                total += saved[i];
            }
        }
        return total == 0 ? EMPTY : new ConduitHardware(stages, total);
    }

    static void turn(CompoundTag tag, Mirror mirror, Rotation rotation) {
        if (!tag.contains(TAG)) return;
        var faces = tag.getCompound(TAG);
        var moved = new CompoundTag();
        for (var arm : ARMS) {
            var data = faces.get(arm.getName());
            if (data != null) moved.put(ConduitTurnProcessor.turn(arm, mirror, rotation).getName(), data);
        }
        tag.put(TAG, moved);
    }
}
