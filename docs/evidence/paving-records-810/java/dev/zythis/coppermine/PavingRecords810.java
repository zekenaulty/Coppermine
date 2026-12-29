package dev.zythis.coppermine;

import com.google.gson.Gson;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.chunk.storage.RegionFile;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class PavingRecords810 {
    private record Site(BlockPos table, BlockPos worker, BlockPos x, BlockPos gap) {
        ChunkPos payer() { return new ChunkPos(table); }
        ChunkPos floor() { return new ChunkPos(x); }
        boolean shared() { return payer().equals(floor()); }

        void validate() {
            check(new ChunkPos(worker).equals(payer()) && new ChunkPos(gap).equals(floor()), "split site");
            check(floor().getRegionX() == payer().getRegionX() && floor().getRegionZ() == payer().getRegionZ(),
                    "cross-region fixture");
            check(shared() || Math.abs(floor().x - payer().x) + Math.abs(floor().z - payer().z) == 1,
                    "expected adjacent columns");
        }

        long[] positions() { return new long[] {table.asLong(), worker.asLong(), x.asLong(), gap.asLong()}; }
    }

    private static void check(boolean ok, String reason) {
        if (!ok) throw new IllegalStateException(reason);
    }

    private static LevelChunk resident(ServerLevel level, ChunkPos pos) {
        var chunk = level.getChunkSource().getChunkNow(pos.x, pos.z);
        check(chunk != null, "fixture column unavailable " + pos);
        return chunk;
    }

    private static void snapshot(ServerLevel level, Site site, Path dir) throws IOException {
        Files.createDirectory(dir);
        save(level, site.payer(), dir.resolve("table.nbt"));
        if (!site.shared()) save(level, site.floor(), dir.resolve("floor.nbt"));
    }

    private static void save(ServerLevel level, ChunkPos pos, Path file) throws IOException {
        var tag = ChunkSerializer.write(level, resident(level, pos));
        try (var out = new DataOutputStream(Files.newOutputStream(file, StandardOpenOption.CREATE_NEW))) {
            NbtIo.write(tag, out);
        }
    }

    private static void capture(GameTestHelper h, Path root, boolean shared, Map<String,Object> report)
            throws IOException {
        var level = h.getLevel();
        var center = h.absolutePos(new BlockPos(7, 1, 2));
        var column = new ChunkPos(center);
        var anchor = new BlockPos(column.getMinBlockX() + 9, center.getY() + 23, column.getMinBlockZ() + 3);
        var family = VillageBlueprint.MIX_HOUSE;
        var lot = WorkshopLot.of(family, anchor, Direction.SOUTH);
        var x = lot.local(1, 0, 1);
        var gap = lot.local(2, 0, 1);
        var bench = anchor.offset(shared ? 0 : column.getRegionLocalX() == 31 ? -16 : 16, 1, 10);
        var site = new Site(bench, bench.south(), x, gap);
        site.validate();
        check(shared == site.shared(), "wrong layout");
        resident(level, site.payer());
        resident(level, site.floor());
        for (var cell : family.cells(anchor.above(), Direction.SOUTH))
            check(level.isEmptyBlock(cell.pos()), "obstructed fixture volume " + cell.pos());
        for (int i = 0; i <= 2; i++) check(level.isEmptyBlock(bench.south(i)), "obstructed station");
        var player = VillageBoardGameTests.viewer(level, "RecordBuilder");
        CommissionRewardGameTests.login(player);
        player.setPos(Vec3.atBottomCenterOf(anchor.above().north()));
        level.setBlockAndUpdate(bench, ProjectTableContent.BLOCK.get().defaultBlockState());
        var table = (ProjectTableEntity) level.getBlockEntity(bench);
        var worker = ArtisanGolemGameTests.artisan(h, table, Direction.NORTH);
        check(worker.getBlockPos().equals(site.worker), "worker position " + worker.getBlockPos() + " vs " + site.worker);
        for (var cell : family.cells(anchor.above(), Direction.SOUTH)) {
            if (cell.pos().getY() == anchor.getY()) {
                level.setBlockAndUpdate(cell.pos(), Blocks.OAK_PLANKS.defaultBlockState());
            }
        }
        var ticket = new CompoundTag();
        ticket.putString("Design", family.name());
        var paper = Blueprints.print(player, ticket, family.title, false);
        var ledger = VillageCommissions.ledger(player);
        Copperline.child(ledger, Blueprints.ISSUED).put(ticket.getUUID("Copy").toString(), ticket);
        check(Blueprints.place(player, paper, anchor, Direction.SOUTH), "anchor");
        var sample = new ItemStack(Items.STONE_BRICKS);
        AdvancedWorksGameTests.put(table, "minecraft:stone_bricks", 64);
        AdvancedWorksGameTests.put(table, "minecraft:stone_bricks", 4);
        table.setReserveStacks(sample, 1);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BRICK));
        worker.assignConstruction(player);
        var job = worker.buildOrder();
        check(job != null && job.masonry() && !job.mobile() && job.assignedTo(player, table, Blueprints.active(ledger)),
                "stationary paving assignment");
        level.setBlockAndUpdate(x, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(gap, Blocks.AIR.defaultBlockState());
        var plot = Blueprints.active(ledger).copy();
        long start = table.physicalSupply(sample);
        check(start == 68 && table.availableSupply(sample) == 4 && level.isEmptyBlock(x)
                && level.isEmptyBlock(gap), "fixture start");
        snapshot(level, site, root.resolve("before"));
        String result = job.advance(player, worker, table);
        long end = table.physicalSupply(sample);
        check(end == 67 && table.availableSupply(sample) == 3 && level.getBlockState(x).is(Blocks.STONE_BRICKS)
                && level.isEmptyBlock(gap), "placement " + result + " at " + x + " count " + end);
        check(job.equals(worker.buildOrder()) && job.assignedTo(player, table, Blueprints.active(ledger))
                && plot.equals(Blueprints.active(ledger)), "changed assignment or plot");
        snapshot(level, site, root.resolve("after"));
        // Only the observer gets the original event and ledger binding. The loader gets positions.
        report.put("positions", site.positions());
        report.put("coordinates", List.of(bench.toShortString(), site.worker.toShortString(), x.toShortString(), gap.toShortString()));
        report.put("paid", start - end);
        report.put("from", start);
        report.put("to", end);
        report.put("binding", job);
        report.put("result", result);
    }

    private static LevelChunk decode(ServerLevel level, RegionStorageInfo info, RegionFile file,
                                     ChunkPos pos, byte[] original) throws IOException {
        byte[] bytes;
        try (var input = file.getChunkDataInputStream(pos)) {
            check(input != null, "missing record " + pos);
            bytes = input.readAllBytes();
        }
        check(Arrays.equals(bytes, original), "record changed at " + pos);
        var tag = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes)));
        check(tag.getInt("xPos") == pos.x && tag.getInt("zPos") == pos.z, "wrong slot");
        var proto = ChunkSerializer.read(level, level.getPoiManager(), info, pos, tag);
        check(proto instanceof ImposterProtoChunk, "expected full chunk");
        var chunk = ((ImposterProtoChunk) proto).getWrapped();
        check(chunk.getPos().equals(pos) && chunk != level.getChunkSource().getChunkNow(pos.x, pos.z),
                "not a detached read");
        chunk.runPostLoad();
        return chunk;
    }

    private static void load(ServerLevel level, Path root, Map<String,Object> report) throws IOException {
        var points = new Gson().fromJson(Files.readString(root.resolve("positions.json")), long[].class);
        var site = new Site(BlockPos.of(points[0]), BlockPos.of(points[1]), BlockPos.of(points[2]), BlockPos.of(points[3]));
        site.validate();
        var info = new RegionStorageInfo("paving810", level.dimension(), "chunk");
        Path dir = Files.createDirectory(root.resolve("region"));
        Path path = dir.resolve("r." + site.payer().getRegionX() + "." + site.payer().getRegionZ() + ".mca");
        byte[] t = Files.readAllBytes(root.resolve("table.nbt"));
        byte[] x = site.shared() ? t : Files.readAllBytes(root.resolve("floor.nbt"));
        try (var region = new RegionFile(info, path, dir, true)) {
            try (var out = region.getChunkDataOutputStream(site.payer())) { out.write(t); }
            if (!site.shared()) {
                try (var out = region.getChunkDataOutputStream(site.floor())) { out.write(x); }
            }
            region.flush();
        }
        try (var region = new RegionFile(info, path, dir, true)) {
            var payer = decode(level, info, region, site.payer(), t);
            var floor = site.shared() ? payer : decode(level, info, region, site.floor(), x);
            // Read restored block entities only. No lookup through the live level or creation on miss.
            var table = (ProjectTableEntity) payer.getBlockEntities().get(site.table);
            var worker = (ArtisanGolemEntity) payer.getBlockEntities().get(site.worker);
            check(table != null && worker != null, "missing block entity");
            var job = worker.buildOrder();
            check(job != null && job.station().equals(site.table)
                    && job.installation().equals(table.getPersistentData().getUUID("ConstructionStation")), "station");
            var sample = new ItemStack(Items.STONE_BRICKS);
            report.put("binding", job);
            report.put("quantity", table.physicalSupply(sample));
            report.put("free", table.availableSupply(sample));
            report.put("cell", floor.getBlockState(site.x).getBlock().getDescriptionId());
            report.put("gap", floor.getBlockState(site.gap).getBlock().getDescriptionId());
            report.put("columns", site.shared() ? 1 : 2);
        }
    }

    @GameTest(template = "works_lot", batch = "paving_records_810")
    public static void wholeRecords(GameTestHelper h) throws IOException {
        var level = h.getLevel();
        Path root = Path.of(System.getProperty("coppermine.paving810"));
        var mode = Files.readString(root.resolve("mode")).trim();
        check(level.getServer().isSameThread(), "server thread required");
        int tick = level.getServer().getTickCount();
        long time = level.getGameTime();
        var report = new TreeMap<String,Object>();
        if (mode.equals("read")) load(level, root, report);
        else {
            check(mode.equals("shared") || mode.equals("adjacent"), "unknown case");
            capture(h, root, mode.equals("shared"), report);
        }
        check(level.getServer().getTickCount() == tick && level.getGameTime() == time, "tick advanced");
        report.put("serverTick", tick);
        report.put("gameTime", time);
        Files.writeString(root.resolve("observation.json"), new Gson().toJson(report), StandardOpenOption.CREATE_NEW);
        h.succeed();
    }
}
