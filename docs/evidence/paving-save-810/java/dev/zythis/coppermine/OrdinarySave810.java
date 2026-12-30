package dev.zythis.coppermine;

import com.google.gson.GsonBuilder;
import it.unimi.dsi.fastutil.longs.Long2LongMap;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("coppermine")
@PrefixGameTestTemplate(false)
public final class OrdinarySave810 {
    private static volatile OrdinarySave810 active;
    private final long start = System.nanoTime();
    private final long wall = System.currentTimeMillis();
    private record Event(long us, String event, Object detail) {}
    private record Gate(boolean accessible, boolean ready, boolean full, boolean dirty, long deadline, boolean due) {}
    private final Gate[] previous = new Gate[2];
    private final ConcurrentLinkedQueue<Event> events = new ConcurrentLinkedQueue<>();
    private final AtomicInteger completed = new AtomicInteger();
    private final GameTestHelper helper;
    private final ServerLevel level;
    private final ChunkMap map;
    private final BlockPos tablePos, x, gap;
    private final ChunkPos t, f;
    private final Path region;
    private final ServerPlayer owner;
    private final ItemStack bricks = new ItemStack(Items.STONE_BRICKS);
    private ProjectTableEntity table;
    private ArtisanGolemEntity worker;
    private ConstructionJob order;
    private long floorSeen = -1, stocked = -1, paid = -1;
    private int observed;
    private PavingDisk810.Pair disk;

    private long us() { return (System.nanoTime() - start) / 1000; }
    private void log(String name, Object detail) { events.add(new Event(us(), name, detail)); }
    private int index(ChunkPos pos) { return t.equals(pos) ? 0 : f.equals(pos) ? 1 : -1; }

    public static void inspect(ChunkMap map, ChunkHolder holder, Long2LongMap cooldown, boolean accepted) {
        var a = active;
        if (a == null || a.map != map) return;
        int index = a.index(holder.getPos());
        if (index < 0) return;
        long until = cooldown.getOrDefault(holder.getPos().toLong(), -1L);
        long now = System.currentTimeMillis();
        String key = index == 0 ? "T" : "X";
        if (accepted) {
            a.log("selected " + key, Map.of("ms", now - a.wall, "nextMs", until - a.wall));
            return;
        }
        var chunk = holder.getLatestChunk();
        var gate = new Gate(holder.wasAccessibleSinceLastSave(), holder.isReadyForSaving(),
                chunk instanceof LevelChunk || chunk instanceof ImposterProtoChunk,
                chunk != null && chunk.isUnsaved(), until < 0 ? -1 : until - a.wall, now >= until);
        if (!gate.equals(a.previous[index])) {
            a.log("consider " + key, Map.of("ms", now - a.wall, "gate", gate));
            a.previous[index] = gate;
        }
    }

    public static void pass(ChunkMap map, boolean flush) {
        var a = active;
        if (a != null && a.map == map) a.log("saveAllChunks", Map.of("flush", flush));
    }

    public static void written(Path folder, ChunkPos pos, boolean data) {
        var a = active;
        if (a == null || a.index(pos) < 0 || !folder.toAbsolutePath().normalize().equals(a.region.getParent())) return;
        a.log(a.t.equals(pos) ? "write T" : "write X", data);
        a.completed.incrementAndGet();
    }

    private OrdinarySave810(GameTestHelper h) {
        helper = h;
        level = h.getLevel();
        map = level.getChunkSource().chunkMap;
        var center = h.absolutePos(new BlockPos(7, 1, 2));
        f = new ChunkPos(center);
        var anchor = new BlockPos(f.getMinBlockX()+9, center.getY()+23, f.getMinBlockZ()+3);
        var family = VillageBlueprint.MIX_HOUSE;
        var lot = WorkshopLot.of(family, anchor, Direction.SOUTH);
        x = lot.local(1, 0, 1);
        gap = lot.local(2, 0, 1);
        tablePos = anchor.offset(f.getRegionLocalX() == 31 ? -16 : 16, 1, 10);
        t = new ChunkPos(tablePos);
        h.assertTrue(f.equals(new ChunkPos(x)) && f.equals(new ChunkPos(gap)) && t.equals(new ChunkPos(tablePos.south()))
                && level.getChunkSource().getChunkNow(t.x, t.z) != null
                && level.getChunkSource().getChunkNow(f.x, f.z) != null, "need resident adjacent columns");
        region = level.getServer().getWorldPath(LevelResource.ROOT).resolve("region")
                .resolve("r." + t.getRegionX() + "." + t.getRegionZ() + ".mca").toAbsolutePath().normalize();
        var scratch = Path.of(System.getProperty("coppermine.paving810"));
        h.assertTrue(region.startsWith(scratch.resolve("game")), "world outside scratch");
        for (var cell : family.cells(anchor.above(), Direction.SOUTH))
            h.assertTrue(level.isEmptyBlock(cell.pos()), "obstructed footprint");
        for (int i = 0; i <= 2; i++) h.assertTrue(level.isEmptyBlock(tablePos.south(i)), "obstructed station");
        owner = VillageBoardGameTests.viewer(level, "PavingWitness");
        CommissionRewardGameTests.login(owner);
        owner.setPos(Vec3.atBottomCenterOf(anchor.above().north()));
        active = this;
        NeoForge.EVENT_BUS.addListener(this::stopped);
        for (var cell : family.cells(anchor.above(), Direction.SOUTH)) {
            var p = cell.pos();
            if (p.getY() == anchor.getY() && !p.equals(x) && !p.equals(gap))
                level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
        }
        var ticket = new CompoundTag();
        ticket.putString("Design", family.name());
        var paper = Blueprints.print(owner, ticket, family.title, false);
        Copperline.child(VillageCommissions.ledger(owner), Blueprints.ISSUED)
                .put(ticket.getUUID("Copy").toString(), ticket);
        h.assertTrue(Blueprints.place(owner, paper, anchor, Direction.SOUTH), "anchor");
        log("site", Map.of("T", tablePos.toShortString(), "X", x.toShortString(),
                "gap", gap.toShortString(), "region", region.getFileName().toString()));
    }

    private void supply() {
        level.setBlockAndUpdate(tablePos, ProjectTableContent.BLOCK.get().defaultBlockState());
        table = (ProjectTableEntity)level.getBlockEntity(tablePos);
        worker = ArtisanGolemGameTests.artisan(helper, table, Direction.NORTH);
        AdvancedWorksGameTests.put(table, "minecraft:stone_bricks", 64);
        AdvancedWorksGameTests.put(table, "minecraft:stone_bricks", 4);
        table.setReserveStacks(bricks, 1);
        owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.BRICK));
        worker.assignConstruction(owner);
        order = worker.buildOrder();
        helper.assertTrue(order != null && !order.mobile() && order.masonry(), "station order");
        stocked = us();
        log("stocked", Map.of("count", table.physicalSupply(bricks), "available", table.availableSupply(bricks),
                "artisan", worker.getBlockPos().toShortString()));
    }

    private void advance() {
        var plot = Blueprints.active(VillageCommissions.ledger(owner));
        helper.assertTrue(order.equals(worker.buildOrder()) && order.assignedTo(owner, table, plot)
                && table.physicalSupply(bricks) == 68 && table.availableSupply(bricks) == 4
                && level.isEmptyBlock(x) && level.isEmptyBlock(gap), "changed before action");
        log("advance", Map.of("tick", helper.getTick(), "ms", System.currentTimeMillis() - wall));
        String result = order.advance(owner, worker, table);
        paid = us();
        helper.assertTrue(table.physicalSupply(bricks) == 67 && table.availableSupply(bricks) == 3
                && level.getBlockState(x).is(Blocks.STONE_BRICKS) && level.isEmptyBlock(gap)
                && order.equals(worker.buildOrder()) && order.assignedTo(owner, table, plot), "paving " + result);
        log("paid", Map.of("result", result, "count", table.physicalSupply(bricks), "tick", helper.getTick()));
    }

    private void sample(String label) {
        long begin = us();
        int generation = completed.get();
        try {
            var pair = PavingDisk810.read(region, tablePos, x, gap);
            if (generation != completed.get()) {
                log("overlapping write", label);
                return;
            }
            observed = generation;
            disk = pair;
            log(label, Map.of("pair", pair, "readUs", us()-begin, "writes", generation));
        } catch (IOException e) {
            observed = generation;
            log("unreadable", e.getClass().getSimpleName());
        }
    }

    private void tick() {
        if (observed != completed.get()) sample("disk");
        boolean blank = disk != null && disk.floor().equals("minecraft:air") && disk.gap().equals("minecraft:air");
        if (floorSeen < 0 && blank) floorSeen = us();
        if (stocked < 0 && ((floorSeen >= 0 && us() - floorSeen >= 2_000_000) || us() >= 14_000_000)) {
            supply();
        } else if (stocked >= 0 && paid < 0 && ((blank && disk.count() == 68) || us() >= 30_000_000)) {
            sample("before");
            advance();
        } else if ((paid >= 0 && us() - paid >= 14_000_000) || us() >= 46_000_000) {
            if (paid >= 0)
                helper.assertTrue(table.physicalSupply(bricks) == 67 && table.availableSupply(bricks) == 3
                        && level.getBlockState(x).is(Blocks.STONE_BRICKS) && level.isEmptyBlock(gap)
                        && order.equals(worker.buildOrder()), "changed after action");
            sample("end of observation");
            log("finish", Map.of("tick", helper.getTick(), "paid", paid >= 0));
            report("pre-stop.json");
            helper.succeed();
            return;
        }
        helper.runAfterDelay(1, this::tick);
    }

    private void stopped(ServerStoppedEvent event) {
        if (event.getServer() != level.getServer()) return;
        active = null;
        sample("server stopped");
        report("trace.json");
    }

    private void report(String file) {
        var report = events.stream().sorted(Comparator.comparingLong(Event::us)).toList();
        try {
            Files.writeString(Path.of(System.getProperty("coppermine.paving810"), file),
                    new GsonBuilder().setPrettyPrinting().create().toJson(report), StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    @GameTest(template = "works_lot", batch = "ordinary_save_810", timeoutTicks = 2000000)
    public static void ordinaryPaving(GameTestHelper h) { new OrdinarySave810(h).tick(); }
}
