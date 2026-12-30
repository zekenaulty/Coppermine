package dev.zythis.coppermine;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.zip.InflaterInputStream;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.ChunkPos;

// Observe the existing region without touching the game's reader, worker queue or caches.
final class PavingDisk810 {
    record Pair(int count, String floor, String gap) {}

    static Pair read(Path region, BlockPos table, BlockPos x, BlockPos other) throws IOException {
        var t = new ChunkPos(table);
        var f = new ChunkPos(x);
        byte[] drawer, paving;
        try (var channel = FileChannel.open(region, StandardOpenOption.READ)) {
            drawer = recordBytes(channel, t);
            paving = recordBytes(channel, f);
            if (!Arrays.equals(paving, recordBytes(channel, f)) || !Arrays.equals(drawer, recordBytes(channel, t)))
                throw new IOException("slot changed during sample");
        }
        var tag = decode(paving, f);
        return new Pair(count(decode(drawer, t), table), block(tag, x), block(tag, other));
    }

    private static ByteBuffer read(FileChannel channel, long offset, int size) throws IOException {
        var data = ByteBuffer.allocate(size);
        while (data.hasRemaining()) {
            if (channel.read(data, offset + data.position()) <= 0) throw new IOException("short region read");
        }
        return data.flip();
    }

    private static byte[] recordBytes(FileChannel channel, ChunkPos pos) throws IOException {
        int slot = pos.getRegionLocalX() + 32 * pos.getRegionLocalZ();
        int location = read(channel, slot * 4L, 4).getInt();
        if (location == 0) return new byte[0];
        long offset = (location >>> 8) * 4096L;
        var prefix = read(channel, offset, 5);
        int n = prefix.getInt() - 1;
        if (offset < 8192 || n <= 0 || n + 5L > (location & 255) * 4096L || prefix.get() != 2)
            throw new IOException("unexpected slot or codec");
        return read(channel, offset + 5, n).array();
    }

    private static CompoundTag decode(byte[] bytes, ChunkPos pos) throws IOException {
        if (bytes.length == 0) return null;
        try (var in = new DataInputStream(new InflaterInputStream(new ByteArrayInputStream(bytes)))) {
            var tag = NbtIo.read(in);
            if (tag == null || !tag.contains("xPos") || !tag.contains("zPos")
                    || tag.getInt("xPos") != pos.x || tag.getInt("zPos") != pos.z)
                throw new IOException("unexpected chunk position");
            return tag;
        }
    }

    private static int count(CompoundTag tag, BlockPos table) throws IOException {
        if (tag == null) return -1;
        for (var item : tag.getList("block_entities", Tag.TAG_COMPOUND)) {
            var e = (CompoundTag)item;
            if (e.getInt("x") != table.getX() || e.getInt("y") != table.getY() || e.getInt("z") != table.getZ())
                continue;
            var groups = e.getList("TableDrawerGroups", Tag.TAG_COMPOUND);
            if (groups.isEmpty()) return 0;
            var group = groups.getCompound(0);
            if (groups.size() != 1 || !"minecraft:stone_bricks".equals(group.getCompound("Type").getString("id")))
                throw new IOException("different drawer contents");
            return group.getInt("Quantity");
        }
        return -1;
    }

    private static String block(CompoundTag tag, BlockPos pos) throws IOException {
        if (tag == null) return "absent";
        for (var section : tag.getList("sections", Tag.TAG_COMPOUND)) {
            var s = (CompoundTag)section;
            if (s.getByte("Y") != (pos.getY() >> 4)) continue;
            var data = s.getCompound("block_states");
            var palette = data.getList("palette", Tag.TAG_COMPOUND);
            if (palette.isEmpty()) throw new IOException("no palette");
            int id = 0;
            if (palette.size() > 1) {
                int bits = Math.max(4, 32 - Integer.numberOfLeadingZeros(palette.size() - 1));
                int per = 64 / bits;
                int cell = ((pos.getY() & 15) << 8) | ((pos.getZ() & 15) << 4) | (pos.getX() & 15);
                long[] storage = data.getLongArray("data");
                if (cell / per >= storage.length) throw new IOException("short palette data");
                id = (int)(storage[cell / per] >>> (cell % per * bits)) & ((1 << bits) - 1);
                if (id >= palette.size()) throw new IOException("out of palette");
            }
            return palette.getCompound(id).getString("Name");
        }
        return "no_section";
    }
}
