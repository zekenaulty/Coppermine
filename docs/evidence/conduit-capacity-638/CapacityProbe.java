package dev.zythis.coppermine;

import com.simibubi.create.AllBlocks;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.stream.Collectors;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;

import static dev.zythis.coppermine.ConduitDomain.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE;

/** Scratch testmod only. Synthetic entitlements, no install, payment, recipe or external access. */
@EventBusSubscriber(modid = "coppermine")
public final class CapacityProbe {
    static final BlockPos START = new BlockPos(3, 91, 3);
    static final BlockPos A = START.east(6).above(), B = START.east(11).north();
    static final int WARM = 40, SAMPLE = 160, FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    static final com.sun.management.ThreadMXBean MX = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    static final Path OUTPUT = Path.of("contacts.csv");
    record Run(ConduitDomain domain, int colors, int factor, String mode, int cap) {}
    static final ArrayDeque<Run> QUEUE = new ArrayDeque<>();
    static final StringBuilder CSV = new StringBuilder();
    static final int[] delivered = new int[16], toA = new int[16];
    static Run run;
    static int tick, walks, visits, probes, attempts, commits, initial, beforeA, beforeB, pending;
    static long start, pullStart, pullNs, pullBytes, alloc;
    static CopperlineConduitEntity pull;
    static Vessel source, a, b;
    static boolean measuring;

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("contacts").requires(s -> s.hasPermission(4)).executes(c -> {
            var l = c.getSource().getServer().overworld();
            if (!l.getServer().isDedicatedServer() || l.getSeed() != 637639 || run != null || Files.exists(OUTPUT)
                    || !l.getServer().getPlayerList().getPlayers().isEmpty()
                    || !Files.isRegularFile(Path.of(".mcbotty-disposable"))
                    || !Files.isRegularFile(Path.of("contact-disposable-ok"))) throw new IllegalStateException("Requires fresh fixture");
            for (var pos : BlockPos.betweenClosed(START.west().north(), START.offset(15, 1, 15)))
                if (!l.hasChunkAt(pos) || !l.isEmptyBlock(pos)) throw new IllegalStateException("Need loaded air at " + pos);
            CSV.append("domain,colors,factor,mode,cap,tick,time,ns,pullNs,pullBytes,walks,visits,probes,attempts,commits,out,a,b,byColor,nearByColor\n");
            for (var domain : new ConduitDomain[]{ITEM, FLUID}) {
                for (int n : new int[]{1, 2, 4, 8, 16}) {
                    for (int factor : new int[]{1, 2, 4, 8}) {
                        QUEUE.add(new Run(domain, n, factor, "whole", 0));
                        QUEUE.add(new Run(domain, n, factor, "placed", 0));
                    }
                    QUEUE.add(new Run(domain, n, 8, "whole", 16));
                    if (n >= 2) QUEUE.add(new Run(domain, n, 8, "mixed", 0));
                    if (n == 1 || n == 16) {
                        for (String mode : new String[]{"empty", "blocked", "ordinary", "copies"})
                            QUEUE.add(new Run(domain, n, 8, mode, 0));
                        if (domain == ITEM) QUEUE.add(new Run(domain, n, 8, "fragmented", 0));
                    }
                }
            }
            for (int factor : new int[]{1, 2, 4, 8})
                for (String mode : new String[]{"whole", "blocked", "empty"})
                    QUEUE.add(new Run(ENERGY, 1, factor, mode, 0));
            int ticks = QUEUE.size() * (WARM + SAMPLE);
            next(l);
            c.getSource().sendSuccess(() -> Component.literal("CONTACTS started " + ticks), false);
            return 1;
        }));
    }

    static boolean mode(String m) { return run.mode.equals(m); }
    static int factor(int channel) {
        // Ordinary means installed with the low setting retained, mixed boosts only color zero.
        if (!measuring || mode("ordinary") || mode("mixed") && channel != 0) return 1;
        return run.factor;
    }

    static int ceiling(int base) { return !measuring || run.cap == 0 ? Integer.MAX_VALUE : run.cap * base; }

    static void written(BlockPos pos, int amount) {
        if (!measuring) return;
        if (pos.equals(A)) pending += amount;
        else if (!pos.equals(B)) throw new IllegalStateException("Unexpected receiver");
        commits++;
    }

    static void receipt(int channel, int amount) {
        if (!measuring) return;
        if (delivered[channel] != 0 || pending > amount) throw new IllegalStateException("Double charge");
        delivered[channel] = amount;
        toA[channel] = pending;
        pending = 0;
    }

    record Vessel(BlockPos pos, ConduitTestEndpoint endpoint, TieredStorageEntity barrel, RefineryFluidPool pool) {
        static Vessel place(ServerLevel level, BlockPos pos) {
            if (!mode("placed")) return new Vessel(pos, ConduitTestEndpoint.place(level, pos, 256, 1), null, null);
            if (run.domain == ITEM) {
                level.setBlock(pos, TieredStorageContent.BARRELS.get(StorageTier.NETHERITE).get().defaultBlockState(), FLAGS);
                var chest = (TieredStorageEntity) level.getBlockEntity(pos);
                if (chest.getContainerSize() != 126) throw new IllegalStateException("Need 126 slots");
                return new Vessel(pos, null, chest, null);
            }
            level.setBlock(pos, ProjectTableContent.BLOCK.get().defaultBlockState(), FLAGS);
            var table = (ProjectTableEntity) level.getBlockEntity(pos);
            var pool = table.fluidPool();
            if (pool.installTanks(new ItemStack(AllBlocks.FLUID_TANK.get().asItem(), 32), 32) != 32)
                throw new IllegalStateException("Need 32 tanks");
            return new Vessel(pos, null, null, pool);
        }

        int slots() { return barrel != null ? barrel.getContainerSize() : endpoint.items.getSlots(); }
        ItemStack stack(int i) { return barrel != null ? barrel.getItem(i) : endpoint.items.getStackInSlot(i); }
        int total() {
            if (run.domain == ENERGY) return endpoint.energy.getEnergyStored();
            if (run.domain == FLUID) return pool != null ? pool.usedVolume() : endpoint.tanks[0].getFluidAmount();
            int sum = 0;
            for (int i = 0; i < slots(); i++) {
                var s = stack(i);
                if (!s.isEmpty() && !s.is(Items.IRON_INGOT)) throw new IllegalStateException("Wrong stack");
                sum += s.getCount();
            }
            return sum;
        }

        int capacity() {
            if (run.domain == ITEM) return slots() * 64;
            if (pool != null) return 256_000;
            return 4_000_000;
        }

        void inject(int amount, boolean split) {
            if (run.domain == ENERGY) {
                int delta = amount - total();
                if (delta < 0) endpoint.energy.extractEnergy(-delta, false);
                if (delta > 0) endpoint.energy.receiveEnergy(delta, false);
            } else if (run.domain == FLUID) {
                var stack = amount == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, amount);
                if (pool == null) endpoint.tanks[0].setFluid(stack);
                else {
                    if (!pool.isEmpty()) pool.drain(Integer.MAX_VALUE, EXECUTE);
                    if (amount > 0) pool.fill(stack, EXECUTE);
                }
            } else {
                int left = amount;
                for (int i = 0; i < slots(); i++) {
                    int n = Math.min(split ? 32 : 64, left);
                    left -= n;
                    if (stack(i).getCount() == n) continue;
                    var replacement = n == 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, n);
                    if (barrel == null) endpoint.items.setStackInSlot(i, replacement);
                    else barrel.setItem(i, replacement);
                }
            }
            if (total() != amount) throw new IllegalStateException("Insufficient buffer " + run);
        }

        void clear(ServerLevel level) {
            inject(0, false);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(), FLAGS | Block.UPDATE_SUPPRESS_DROPS);
        }
    }

    static void next(ServerLevel level) {
        if (run != null) {
            source.clear(level);
            a.clear(level);
            b.clear(level);
            for (int i = 0; i < 12; i++) level.setBlock(START.east(i), Blocks.AIR.defaultBlockState(), FLAGS);
        }
        run = QUEUE.poll();
        if (run == null) {
            try { Files.writeString(OUTPUT, CSV, StandardOpenOption.CREATE_NEW); }
            catch (java.io.IOException e) { throw new IllegalStateException(e); }
            System.out.println("CONTACTS finished");
            return;
        }
        tick = -WARM;
        System.out.println("CONTACTS " + run);
        for (int i = 0; i < 12; i++)
            level.setBlock(START.east(i), SolarThermalContent.CONDUIT.get().defaultBlockState(), FLAGS);
        pull = (CopperlineConduitEntity) level.getBlockEntity(START);
        var left = (CopperlineConduitEntity) level.getBlockEntity(START.east(6));
        var right = (CopperlineConduitEntity) level.getBlockEntity(START.east(11));
        source = Vessel.place(level, START.west());
        a = Vessel.place(level, A);
        b = Vessel.place(level, B);
        for (int i = 0; i < run.colors; i++) {
            var p = pull.rule(run.domain, Direction.WEST, Direction.EAST, i);
            p.extract = true;
            p.extractChannel = mode("copies") ? 0 : i;
            p.control = ConduitPort.Control.ALWAYS;
            p.speed = ConduitPort.speeds(run.domain) - 1;
            if (i == 0 || !mode("copies")) {
                left.rule(run.domain, Direction.UP, Direction.DOWN, i).insert = true;
                right.rule(run.domain, Direction.NORTH, Direction.SOUTH, i).insert = true;
            }
        }
        left.portsChanged();
        right.portsChanged();
        pull.portsChanged();
    }

    @SubscribeEvent
    public static void pre(ServerTickEvent.Pre e) {
        if (run == null) return;
        if (Math.floorMod(e.getServer().overworld().getGameTime() + START.asLong(), 5) == 0) {
            // At most 113 base batches per pull. Leave real tanks bounded by their installed space.
            int amount = run.domain == ITEM ? 113 * 64 : run.domain == FLUID ? 113 * 20_000 : 8 * 327_680;
            source.inject(mode("empty") ? 0 : Math.min(source.capacity(), amount), mode("fragmented"));
            a.inject(mode("blocked") ? a.capacity() : 0, false);
            b.inject(mode("blocked") ? b.capacity() : 0, false);
        }
        initial = source.total();
        beforeA = a.total();
        beforeB = b.total();
        Arrays.fill(delivered, 0);
        Arrays.fill(toA, 0);
        pending = probes = walks = visits = attempts = commits = 0;
        pullNs = alloc = 0;
        measuring = true;
        start = System.nanoTime();
    }

    static void begin(CopperlineConduitEntity be) {
        if (!measuring || be != pull) return;
        pullStart = System.nanoTime();
        pullBytes = MX.getCurrentThreadAllocatedBytes();
    }

    static void end(CopperlineConduitEntity be) {
        if (!measuring || be != pull) return;
        pullNs = System.nanoTime() - pullStart;
        alloc = MX.getCurrentThreadAllocatedBytes() - pullBytes;
    }

    static String vector(int[] values) {
        return Arrays.stream(values, 0, run.colors).mapToObj(Integer::toString).collect(Collectors.joining("/"));
    }

    @SubscribeEvent
    public static void post(ServerTickEvent.Post e) {
        if (!measuring) return;
        long ns = System.nanoTime() - start;
        measuring = false;
        int out = initial - source.total(), da = a.total() - beforeA, db = b.total() - beforeB;
        if (run.domain == ENERGY) toA[0] = da;
        if (out != da + db || da != Arrays.stream(toA).sum() || out != Arrays.stream(delivered).sum()
                || da < 0 || db < 0 || pending != 0) throw new IllegalStateException("Imbalance " + run);
        if (tick >= 0) CSV.append(run.domain + "," + run.colors + "," + run.factor + "," + run.mode + "," +
                run.cap + "," + tick + "," + e.getServer().overworld().getGameTime() + "," + ns + "," +
                pullNs + "," + alloc + "," + walks + "," + visits + "," + probes + "," + attempts + "," +
                commits + "," + out + "," + da + "," + db + "," + vector(delivered) + "," + vector(toA) + "\n");
        if (++tick == SAMPLE) next(e.getServer().overworld());
    }
}
