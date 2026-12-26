package dev.zythis.coppermine;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayDeque;
import java.util.Arrays;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.fluids.FluidStack;

// Measurement overlay, private disposable test build only. No shipping hooks.
@EventBusSubscriber(modid = "coppermine")
public final class ConduitProfile {
    static final BlockPos ORIGIN = new BlockPos(3, 91, 3);
    static final int WARM = 100, WINDOW = 100, REPEATS = 3;
    static final com.sun.management.ThreadMXBean MX = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    static final Path OUTPUT = Path.of("profile.csv");
    record Run(ConduitDomain domain, int nodes, int rules, boolean distinct, String mode) {}
    static final ArrayDeque<Run> QUEUE = new ArrayDeque<>();
    static final StringBuilder CSV = new StringBuilder(1 << 20);
    static final int[] byRule = new int[16], byRuleWalks = new int[16], byRulePolls = new int[16];
    static Run run;
    static int tick, built, rule, walks, visits, polls, offer, trace, gear, samples, invalidations;
    static long start, bytes, cpu, routeNs, routeStart, pullStart, pullNs, pullBytes, alloc, editNs;
    static CopperlineConduitEntity pull, left, right;
    static ConduitTestEndpoint source, a, b;
    static int initial, stock, beforeA, beforeB;
    static boolean measuring;
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    @SubscribeEvent
    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("conduit_profile").requires(s -> s.hasPermission(4)).executes(c -> {
            var l = c.getSource().getServer().overworld();
            if (!l.getServer().isDedicatedServer() || l.getSeed() != 637639 || run != null || Files.exists(OUTPUT)
                    || !l.getServer().getPlayerList().getPlayers().isEmpty()
                    || !Files.isRegularFile(Path.of(".mcbotty-disposable"))
                    || !Files.isRegularFile(Path.of("conduit-disposable-ok"))) throw new IllegalStateException("Requires fresh fixture");
            for (var pos : BlockPos.betweenClosed(ORIGIN.west().north(), ORIGIN.offset(15, 1, 15)))
                if (!l.hasChunkAt(pos) || !l.isEmptyBlock(pos)) throw new IllegalStateException("Need loaded air at " + pos);
            CSV.append("domain,nodes,rules,distinct,mode,trial,tick,time,ns,cpu,alloc,pullNs,pullBytes,routeNs,editNs,polls,itemSim,tankReads,drainSim,offerReads,walks,visits,trace,sourceDelta,receiverA,receiverB,gear,samples,invalidations,byRule,walksByRule,pollsByRule\n");
            for (int n : new int[]{1, 12, 184, 256}) {
                for (var d : new ConduitDomain[]{ConduitDomain.ITEM, ConduitDomain.FLUID}) {
                    for (String m : new String[]{"empty", "full", "active"})
                        QUEUE.add(new Run(d, n, 1, false, m));
                    if (n == 1) for (String m : new String[]{"disconnected", "disconnectedStock", "disconnectedReserved"})
                        QUEUE.add(new Run(d, n, 1, false, m));
                    if (n == 184) {
                        for (String m : new String[]{"locked", "filtered", "reserved", "absent", "edit", "transparent", "recover"})
                            QUEUE.add(new Run(d, n, 1, false, m));
                        for (boolean distinct : new boolean[]{false, true})
                            for (String m : new String[]{"empty", "full", "active", "recover"})
                                QUEUE.add(new Run(d, n, 16, distinct, m));
                    }
                }
            }
            for (String m : new String[]{"empty","active","recover"})
                QUEUE.add(new Run(ConduitDomain.ENERGY, 184, 1, false, m));
            int ticks = QUEUE.size() * (WARM + REPEATS * WINDOW);
            next(l);
            c.getSource().sendSuccess(() -> Component.literal("PROFILE started " + ticks), false);
            return 1;
        }));
    }

    static boolean mode(String m) { return run.mode.equals(m); }
    static boolean item() { return run.domain == ConduitDomain.ITEM; }
    static boolean fluid() { return run.domain == ConduitDomain.FLUID; }
    static BlockPos node(int i) { return ORIGIN.offset(i % 16, 0, i / 16); }

    static void next(ServerLevel l) {
        run = QUEUE.poll();
        if (run == null) {
            try { Files.writeString(OUTPUT, CSV, StandardOpenOption.CREATE_NEW); }
            catch (IOException e) { throw new IllegalStateException(e); }
            System.out.println("PROFILE finished");
            return;
        }
        System.out.println("PROFILE starting " + run);
        tick = -WARM;
        if (built > 0) {
            l.removeBlock(left.getBlockPos().above(), false);
            l.removeBlock(right.getBlockPos().north(), false);
            for (int i = 0; i < built; i++) l.removeBlock(node(i), false);
        }
        for (int i = 0; i < run.nodes; i++)
            l.setBlock(node(i), SolarThermalContent.CONDUIT.get().defaultBlockState(), FLAGS);
        built = run.nodes;
        pull = (CopperlineConduitEntity) l.getBlockEntity(ORIGIN);
        left = (CopperlineConduitEntity) l.getBlockEntity(node(Math.min(14, built - 1)));
        right = (CopperlineConduitEntity) l.getBlockEntity(node(Math.min(15, built - 1)));
        boolean disconnected = run.mode.startsWith("disconnected");
        int size = mode("disconnectedReserved") ? 64 : disconnected ? 1024 : 16;
        source = ConduitTestEndpoint.place(l, ORIGIN.west(), size, disconnected ? size : 1);
        a = ConduitTestEndpoint.place(l, left.getBlockPos().above(), 16, 1);
        b = ConduitTestEndpoint.place(l, right.getBlockPos().north(), 16, 1);
        source.locked = mode("locked");
        if (mode("transparent")) ConduitVisualization.set(l, ORIGIN, true);
        for (int i = 0; i < run.rules; i++) {
            var p = pull.rule(run.domain, Direction.WEST, Direction.EAST, i);
            p.extract = true;
            p.extractChannel = run.distinct ? i : 0;
            p.speed = ConduitPort.speeds(run.domain) - 1;
            p.control = ConduitPort.Control.ALWAYS;
            if (mode("reserved") || mode("filtered") || mode("disconnectedReserved")) {
                p.extractFilter.limit = !mode("filtered");
                p.extractFilter.items[0] = new ItemStack(mode("filtered") ? Items.DIRT : Items.IRON_INGOT, 64);
                p.extractFilter.fluids[0] = new FluidStack(mode("filtered") ? Fluids.LAVA : Fluids.WATER, 64);
            }
            if (!disconnected && !mode("absent") && (i == 0 || run.distinct)) {
                left.rule(run.domain, Direction.UP, Direction.DOWN, i).insert = true;
                right.rule(run.domain, Direction.NORTH, Direction.SOUTH, i).insert = true;
            }
        }
        left.portsChanged();
        right.portsChanged();
        pull.portsChanged();
        stock = item() ? 64 * run.rules : fluid() ? 20_000 * run.rules : 327_680;
    }

    static int count(ConduitTestEndpoint e) {
        if (!item() && !fluid()) return e.energy.getEnergyStored();
        int total = 0;
        if (fluid()) for (var tank : e.tanks) total += tank.getFluidAmount();
        else for (int i = 0; i < e.items.getSlots(); i++) total += e.items.getStackInSlot(i).getCount();
        return total;
    }

    static void set(ConduitTestEndpoint e, int units) {
        if (item()) {
            for (int i = 0; i < e.items.getSlots(); i++) {
                int n = Math.min(units, e == source && mode("disconnectedReserved") ? 1 : 64);
                e.items.setStackInSlot(i, n == 0 ? ItemStack.EMPTY : new ItemStack(Items.IRON_INGOT, n));
                units -= n;
            }
        } else if (fluid()) {
            for (var tank : e.tanks) {
                int n = Math.min(units, e == source && mode("disconnectedReserved") ? 1 : tank.getCapacity());
                tank.setFluid(n == 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, n));
                units -= n;
            }
        } else {
            e.energy.extractEnergy(500_000, false);
            e.energy.receiveEnergy(units, false);
        }
    }

    @SubscribeEvent
    public static void pre(ServerTickEvent.Pre e) {
        if (run == null) return;
        int phase = Math.floorMod(tick, WINDOW);
        if (mode("recover")) {
            if (phase == 0) { set(source, 0); set(a, 0); set(b, 0); }
            if (phase == 50) set(source, stock);
            if (phase == 65) { set(source, stock); set(a, 500_000); set(b, 500_000); }
            if (phase == 85) { set(a, 0); set(b, 0); }
        } else {
            set(source, mode("empty") || mode("disconnected") ? 0 :
                    mode("reserved") || mode("disconnectedReserved") ? 64 : stock);
            set(a, mode("full") ? 500_000 : 0);
            set(b, mode("full") ? 500_000 : 0);
        }
        source.itemProbes = source.tankReads = source.drainProbes = 0;
        initial = count(source);
        beforeA = count(a);
        beforeB = count(b);
        Arrays.fill(byRule, 0);
        Arrays.fill(byRuleWalks, 0);
        Arrays.fill(byRulePolls, 0);
        walks = visits = polls = trace = gear = samples = offer = invalidations = 0;
        routeNs = pullNs = alloc = editNs = 0;
        measuring = true;
        bytes = MX.getCurrentThreadAllocatedBytes();
        cpu = MX.getCurrentThreadCpuTime();
        start = System.nanoTime();
        if (mode("edit") && phase % 5 == 0) {
            left.port(run.domain, Direction.UP).priority ^= 1;
            left.portsChanged();
            editNs = System.nanoTime() - start;
        }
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
    static void poll(int r) { rule = r; byRulePolls[r]++; polls++; }
    static void route(boolean traced) {
        routeStart = System.nanoTime();
        if (traced) trace++;
        walks++;
        byRuleWalks[rule]++;
    }
    static String vector(int[] counts) {
        StringBuilder out = new StringBuilder();
        for (int i=0; i<run.rules; i++) { if (i != 0) out.append('/'); out.append(counts[i]); }
        return out.toString();
    }

    @SubscribeEvent
    public static void post(ServerTickEvent.Post e) {
        if (!measuring) return;
        long ns = System.nanoTime() - start;
        long cpuNs = MX.getCurrentThreadCpuTime() - cpu;
        long allocated = MX.getCurrentThreadAllocatedBytes() - bytes;
        measuring = false;
        int out = initial - count(source);
        int da = count(a) - beforeA, db = count(b) - beforeB;
        if (out != da + db || out < 0 || da < 0 || db < 0) throw new IllegalStateException("Imbalance " + run);
        if (tick >= 0) {
            CSV.append(run.domain + "," + run.nodes + "," + run.rules + "," + run.distinct + "," + run.mode + ","
                    + tick / WINDOW + "," + tick % WINDOW + "," + e.getServer().overworld().getGameTime() + ","
                    + ns + "," + cpuNs + "," + allocated + "," + pullNs + "," + alloc + "," + routeNs + ","
                    + editNs + "," + polls + "," + source.itemProbes + "," + source.tankReads + "," + source.drainProbes
                    + "," + offer + "," + walks + "," + visits + "," + trace + "," + out + "," + da + "," + db + ","
                    + gear + "," + samples + "," + invalidations + "," + vector(byRule) + "," + vector(byRuleWalks)
                    + "," + vector(byRulePolls) + "\n");
        }
        if (++tick == REPEATS * WINDOW) next(e.getServer().overworld());
    }
}
