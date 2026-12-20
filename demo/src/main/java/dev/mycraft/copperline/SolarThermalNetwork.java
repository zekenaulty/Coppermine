package dev.mycraft.copperline;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Graph-pooled, zero-bottleneck thermal solver for contiguous Solar Thermal Panel arrays,
 * Copperline Conduits, Thermal Cells, Heat Receivers, Solar Hearths and dispatchable Compact Reactors.
 */
public final class SolarThermalNetwork {
    public static final int WATTS_PER_PANEL = 1000;
    public static final int SMOULDERING_WATTS = 3000;   // 3+ panels under clear midday sky
    public static final int KINDLED_WATTS = 9000;       // 9+ panels (melts Brass, presses Diamonds)
    public static final int SEETHING_WATTS = 24000;     // 24+ panels (Superheated)

    public static final long CELL_CAPACITY_JOULES = 1_800_000L; // 1,800 kJ (200s solo Kindled run per cell)
    public static final int CELL_MAX_CHARGE_WATTS = 24_000;
    public static final int CELL_MAX_DISCHARGE_WATTS = 12_000;  // 1 cell sustains Kindled (9 kW); 2+ cells sustain Seething (24 kW)
    public static final long CELL_STANDBY_LOSS_JOULES = 25L;    // 50 W ambient thermal dissipation per 10-tick step
    public static final int STEP_TICKS = 10;                    // 0.5s integration window
    private static final int MAX_GRAPH_NODES = 2048;

    public record Summary(
            int totalPanels,
            int clearPanels,
            int conduits,
            int solarWatts,
            int activeReceivers,
            int totalReceivers,
            HeatLevel deliveredLevel,
            HeatLevel lowestDeliveredLevel,
            int receiverWatts,
            int cellCount,
            long storedJoules,
            long capacityJoules,
            int netCellWatts
    ) {
        public static final Summary EMPTY = new Summary(0, 0, 0, 0, 0, 0, HeatLevel.NONE, HeatLevel.NONE, 0, 0, 0, 0, 0);

        public Component formatLine(String prefix) {
            String kw = String.format(java.util.Locale.ROOT, "%.1f kW", solarWatts / 1000.0);
            StringBuilder sb = new StringBuilder(prefix)
                    .append(" • ").append(clearPanels).append('/').append(totalPanels).append(" sun panels • ").append(kw).append(" generated");
            if (totalReceivers > 0) {
                sb.append(" • ").append(activeReceivers).append('/').append(totalReceivers)
                        .append(" receiver").append(totalReceivers == 1 ? "" : "s")
                        .append(" (").append(heatName(lowestDeliveredLevel));
                if (lowestDeliveredLevel != deliveredLevel) sb.append('–').append(heatName(deliveredLevel));
                if (receiverWatts > 0) {
                    sb.append(" · ").append(String.format(java.util.Locale.ROOT, "%.1f kW", receiverWatts / 1000.0));
                    if (activeReceivers > 1) sb.append(" total");
                }
                sb.append(')');
            } else {
                sb.append(" • no receiver");
            }
            if (cellCount > 0 && capacityJoules > 0) {
                int pct = (int) Math.round(100.0 * storedJoules / capacityJoules);
                sb.append(" • ").append(cellCount).append(" cell").append(cellCount == 1 ? "" : "s")
                        .append(" (").append(pct).append('%');
                if (netCellWatts > 0) sb.append(" +").append(String.format(java.util.Locale.ROOT, "%.1f kW", netCellWatts / 1000.0));
                else if (netCellWatts < 0) sb.append(' ').append(String.format(java.util.Locale.ROOT, "%.1f kW", netCellWatts / 1000.0));
                sb.append(')');
            }
            return Component.literal(sb.toString());
        }
    }

    private static final class EvalWindow {
        long gameTime = Long.MIN_VALUE;
        final LongOpenHashSet visited = new LongOpenHashSet();
        boolean dirty;
    }

    private static final Map<ServerLevel, EvalWindow> WINDOWS = new WeakHashMap<>();

    private SolarThermalNetwork() {}

    private static String heatName(HeatLevel level) {
        return switch (level) {
            case SEETHING -> "Seething";
            case KINDLED, FADING -> "Kindled";
            case SMOULDERING -> "Smouldering";
            default -> "Cold";
        };
    }

    public static String heatLabel(HeatLevel level) {
        return switch (level) {
            case SEETHING -> "Seething · 24 kW";
            case KINDLED, FADING -> "Kindled · 9 kW";
            case SMOULDERING -> "Smouldering · 3 kW";
            default -> "Cold";
        };
    }

    public static int wattsForLevel(HeatLevel level) {
        return switch (level) {
            case SEETHING -> SEETHING_WATTS;
            case KINDLED, FADING -> KINDLED_WATTS;
            case SMOULDERING -> SMOULDERING_WATTS;
            default -> 0;
        };
    }

    /**
     * Flat-topped daytime insolation curve:
     * - 1.00 across working daytime (ticks 1000..11000, including /time set day) so a 9-panel array holds 9.0 kW steadily
     * - Smooth cosine ramp at dawn (0..1000) and dusk (11000..12000)
     * - 0.00 at night (12000..24000) or in dimensions without skylight/with a ceiling
     * - Attenuated to 35% in rain and 15% in thunderstorms
     */
    public static float solarFactor(Level level) {
        if (level == null || !level.dimensionType().hasSkyLight() || level.dimensionType().hasCeiling()) {
            return 0.0f;
        }
        float elevation = Mth.cos(level.getSunAngle(1.0f));
        float sun = Mth.clamp(elevation * 2.2f, 0.0f, 1.0f);
        if (sun <= 0.0f) return 0.0f;
        if (level.isThundering()) sun *= 0.15f;
        else if (level.isRaining()) sun *= 0.35f;
        return sun;
    }

    public static boolean panelSeesSky(Level level, BlockPos panelPos) {
        if (level == null) return false;
        BlockPos above = panelPos.above();
        return !level.isOutsideBuildHeight(above) && level.canSeeSky(above);
    }

    public static boolean thermallyLinked(BlockGetter level, BlockPos aPos, BlockState aState, Direction dir, BlockPos bPos, BlockState bState) {
        return aState.getBlock() instanceof ConduitConnectable a
                && bState.getBlock() instanceof ConduitConnectable b
                && a.canConnectConduit(level, aPos, aState, dir, ConduitDomain.HEAT)
                && b.canConnectConduit(level, bPos, bState, dir.getOpposite(), ConduitDomain.HEAT);
    }

    public static void markDirty(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            WINDOWS.computeIfAbsent(server, k -> new EvalWindow()).dirty = true;
            FeNetwork.invalidate(server);
        }
    }

    public static void tickEndpoint(ServerLevel level, BlockPos endpointPos) {
        long now = level.getGameTime();
        EvalWindow win = WINDOWS.computeIfAbsent(level, k -> new EvalWindow());
        if (!win.dirty && (now % STEP_TICKS) != 0) return;
        if (win.gameTime != now) {
            win.gameTime = now;
            win.visited.clear();
            win.dirty = false;
        }
        long key = endpointPos.asLong();
        if (win.visited.contains(key)) return;
        evaluateComponent(level, endpointPos, win.visited, (now % STEP_TICKS) == 0);
    }

    /** On-demand read-only scan for empty-hand inspection on panels or conduits that may have no receiver yet. */
    public static Summary inspect(ServerLevel level, BlockPos startPos) {
        return evaluateComponent(level, startPos, new LongOpenHashSet(), false);
    }

    private static Summary evaluateComponent(ServerLevel level, BlockPos startPos, LongOpenHashSet globalVisited, boolean integrateEnergy) {
        if (!level.hasChunkAt(startPos)) return Summary.EMPTY;
        BlockState startState = level.getBlockState(startPos);
        if (!(startState.getBlock() instanceof ConduitConnectable)) return Summary.EMPTY;

        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        int visitedNodes = 1;
        List<BlockPos> panels = new ArrayList<>();
        List<CopperlineConduitEntity> conduits = new ArrayList<>();
        List<ThermalReceiver> receivers = new ArrayList<>();
        List<ThermalStore> cells = new ArrayList<>();
        List<BlockPos> hearths = new ArrayList<>();
        List<CompactReactorEntity> reactors = new ArrayList<>();
        int conduitBlocks = 0, installedWatts = 0;

        long startKey = startPos.asLong();
        globalVisited.add(startKey);
        queue.enqueue(startKey);

        // Drain every node we claim. Adjacent scans in this window must never claim a paid source twice.
        while (!queue.isEmpty()) {
            BlockPos curPos = BlockPos.of(queue.dequeueLong());
            if (!level.hasChunkAt(curPos)) continue;
            BlockState curState = level.getBlockState(curPos);
            Block curBlock = curState.getBlock();
            if (!(curBlock instanceof ConduitConnectable)) continue;

            if (curBlock instanceof SolarThermalPanelBlock) {
                panels.add(curPos);
            } else if (curBlock instanceof CopperlineConduitBlock) {
                conduitBlocks++;
                if (level.getBlockEntity(curPos) instanceof CopperlineConduitEntity ce) {
                    conduits.add(ce);
                    var remote = RemotePair.peer(ce);
                    if (remote != null && visitedNodes < MAX_GRAPH_NODES && globalVisited.add(remote.asLong())) {
                        visitedNodes++;
                        queue.enqueue(remote.asLong());
                    }
                }
            } else if (curBlock instanceof CompactReactorBlock) {
                if (level.getBlockEntity(curPos) instanceof CompactReactorEntity reactor) reactors.add(reactor);
            } else if (curBlock instanceof SolarHeatReceiverBlock) {
                if (level.getBlockEntity(curPos) instanceof SolarHeatReceiverEntity re) receivers.add(re);
            } else if (curBlock instanceof InsulatedThermalCellBlock) {
                if (level.getBlockEntity(curPos) instanceof InsulatedThermalCellEntity te) cells.add(te);
            } else if (level.getBlockEntity(curPos) instanceof AdvancedRefineryEntity refinery && !refinery.hearth.empty()) {
                receivers.add(refinery.hearth);cells.add(refinery.hearth);installedWatts+=refinery.hearth.watts();
                cells.addAll(refinery.thermalCells.stores());
            } else if (curBlock instanceof SolarHearthBlock) {
                if (level.getBlockEntity(curPos) instanceof SolarHearthEntity he) {
                    hearths.add(curPos);
                    receivers.add(he);
                    cells.add(he);
                }
            }

            for (Direction dir : Direction.values()) {
                if (visitedNodes >= MAX_GRAPH_NODES) break;
                BlockPos nextPos = curPos.relative(dir);
                long nextKey = nextPos.asLong();
                if (globalVisited.contains(nextKey) || level.isOutsideBuildHeight(nextPos) || !level.hasChunkAt(nextPos)) {
                    continue;
                }
                BlockState nextState = level.getBlockState(nextPos);
                if (!thermallyLinked(level, curPos, curState, dir, nextPos, nextState)) continue;
                visitedNodes++;
                globalVisited.add(nextKey);
                queue.enqueue(nextKey);
            }
        }

        float factor = solarFactor(level);
        // Panels are counted in base-panel equivalents: a compressed panel is worth 4, 16 or 64.
        int clearPanels = 0, totalPanels = 0;
        boolean sunLit = factor > 0.05f;
        for (BlockPos pPos : panels) {
            boolean clear = panelSeesSky(level, pPos);
            BlockState ps = level.getBlockState(pPos);
            int weight = ps.getBlock() instanceof SolarThermalPanelBlock p ? p.multiplier : 1;
            totalPanels += weight;
            if (clear) clearPanels += weight;
            boolean shouldLight = clear && sunLit;
            if (ps.hasProperty(SolarThermalPanelBlock.LIT) && ps.getValue(SolarThermalPanelBlock.LIT) != shouldLight) {
                level.setBlock(pPos, ps.setValue(SolarThermalPanelBlock.LIT, shouldLight), Block.UPDATE_CLIENTS);
            }
        }

        int solarWatts = installedWatts + Math.round(clearPanels * WATTS_PER_PANEL * factor);
        // A hearth's glowstone core lights its own panels: steady output, with no sky, day or weather to it.
        for (BlockPos hPos : hearths) {
            if (level.getBlockState(hPos).getBlock() instanceof SolarHearthBlock h) solarWatts += h.kilowatts * 1000;
        }

        // Quote each controller once. Inspections can only see its most recent paid delivery.
        int renewableWatts = solarWatts;
        int[] offers = new int[reactors.size()];
        for (int i = 0; i < offers.length; i++) {
            var reactor = reactors.get(i);
            offers[i] = integrateEnergy ? reactor.offerWatts() : reactor.lastWatts();
            solarWatts += offers[i];
        }

        List<ThermalReceiver> activeReceivers = new ArrayList<>(receivers.size());
        for (ThermalReceiver r : receivers) {
            if (!r.isPaused()) activeReceivers.add(r);
        }

        List<ThermalStore> unlockedCells = new ArrayList<>(cells.size());
        long availableDischargeJoules = 0L;
        int maxCellDischargeWatts = 0;
        for (ThermalStore c : cells) {
            if (!c.isHoldingReserve() && c.storedJoules() > 0) {
                unlockedCells.add(c);
                long stepCapJoules = (c.maxDischargeWatts() * STEP_TICKS) / 20L;
                long usable = Math.min(c.storedJoules(), stepCapJoules);
                availableDischargeJoules += usable;
                maxCellDischargeWatts += (int) ((usable * 20L) / STEP_TICKS);
            }
        }

        int totalAvailableWatts = solarWatts + maxCellDischargeWatts;
        // Every active receiver runs at the same level, except that none is given more than its own cap.
        HeatLevel chosenLevel = HeatLevel.NONE;
        int demandWatts = 0;
        if (!activeReceivers.isEmpty()) {
            for (HeatLevel candidate : new HeatLevel[]{HeatLevel.SEETHING, HeatLevel.KINDLED, HeatLevel.SMOULDERING}) {
                int need = 0;
                for (ThermalReceiver r : activeReceivers) need += wattsForLevel(capped(candidate, r.heatCap()));
                if (totalAvailableWatts >= need) {
                    chosenLevel = candidate;
                    demandWatts = need;
                    break;
                }
            }
        }
        int netCellWatts = 0;

        if (integrateEnergy && !cells.isEmpty()) {
            if (solarWatts > demandWatts) {
                // Surplus generation charges all connected non-full cells (even ones holding reserve).
                int surplusWatts = solarWatts - demandWatts;
                List<ThermalStore> chargeable = new ArrayList<>();
                for (ThermalStore c : cells) {
                    if (c.storedJoules() < c.capacity()) chargeable.add(c);
                }
                if (!chargeable.isEmpty()) {
                    long maxAcceptWatts = 0;
                    for (ThermalStore c : chargeable) maxAcceptWatts += c.maxChargeWatts();
                    int actualChargeWatts = (int) Math.min(surplusWatts, maxAcceptWatts);
                    long joulesToStore = (actualChargeWatts * (long) STEP_TICKS) / 20L;
                    long storedTotal = distributeCharge(chargeable, joulesToStore);
                    netCellWatts = (int) ((storedTotal * 20L) / STEP_TICKS);
                }
            } else if (demandWatts > solarWatts && !unlockedCells.isEmpty()) {
                int deficitWatts = demandWatts - solarWatts;
                long joulesNeeded = Math.min(availableDischargeJoules, (deficitWatts * (long) STEP_TICKS) / 20L);
                long drainedTotal = distributeDrain(unlockedCells, joulesNeeded);
                netCellWatts = -(int) ((drainedTotal * 20L) / STEP_TICKS);
            } else {
                // Standby ambient dissipation on unlocked hot cells when completely idle.
                for (ThermalStore c : unlockedCells) {
                    c.extractJoules(c.standbyLossJoules());
                }
            }
        }

        // Dispatch renewable generation first. Charge fuel only for heat delivered to receivers
        // and for joules actually accepted by storage, including partial or rate-limited cells.
        if (integrateEnergy && !reactors.isEmpty()) {
            int needed = Math.max(0, demandWatts + netCellWatts - renewableWatts);
            solarWatts = renewableWatts;
            for (int i = 0; i < offers.length; i++) {
                int watts = Math.min(needed, offers[i]);
                reactors.get(i).deliver(watts);
                solarWatts += watts;
                needed -= watts;
            }
        }

        long totalStored = 0L;
        for (ThermalStore c : cells) totalStored += c.storedJoules();
        long totalCap = 0L;
        for (ThermalStore c : cells) totalCap += c.capacity();

        // Inspection must report the heat actually delivered after individual receiver limits.
        HeatLevel highestDelivered = HeatLevel.NONE;
        HeatLevel lowestDelivered = activeReceivers.isEmpty() ? HeatLevel.NONE : HeatLevel.SEETHING;
        for (ThermalReceiver receiver : activeReceivers) {
            HeatLevel actual = capped(chosenLevel, receiver.heatCap());
            if (actual.isAtLeast(highestDelivered)) highestDelivered = actual;
            if (lowestDelivered.isAtLeast(actual)) lowestDelivered = actual;
        }

        Summary summary = new Summary(
                totalPanels,
                clearPanels,
                conduitBlocks,
                solarWatts,
                activeReceivers.size(),
                receivers.size(),
                highestDelivered,
                lowestDelivered,
                demandWatts,
                cells.size(),
                totalStored,
                totalCap,
                netCellWatts
        );

        for (ThermalReceiver r : receivers) {
            r.applyNetworkResult(r.isPaused() ? HeatLevel.NONE : capped(chosenLevel, r.heatCap()), summary);
        }
        for (ThermalStore c : cells) {
            c.applyNetworkSummary(summary);
        }
        for (CopperlineConduitEntity ce : conduits) {
            ce.applyNetworkSummary(summary);
        }
        return summary;
    }

    /** {@code level}, lowered to {@code cap} when it is above it. */
    static HeatLevel capped(HeatLevel level, HeatLevel cap) {
        return level.isAtLeast(cap) ? cap : level;
    }

    private static long distributeCharge(List<ThermalStore> cells, long joules) {
        long remaining = joules;
        int n = cells.size();
        for (int i = 0; i < n && remaining > 0; i++) {
            long maxPerCell = (cells.get(i).maxChargeWatts() * STEP_TICKS) / 20L;
            long share = Math.min(maxPerCell, remaining / (n - i));
            if (share <= 0) share = Math.min(maxPerCell, remaining);
            long accepted = cells.get(i).insertJoules(share);
            remaining -= accepted;
        }
        return joules - remaining;
    }

    private static long distributeDrain(List<ThermalStore> cells, long joules) {
        long remaining = joules;
        int n = cells.size();
        for (int i = 0; i < n && remaining > 0; i++) {
            long maxPerCell = (cells.get(i).maxDischargeWatts() * STEP_TICKS) / 20L;
            long share = Math.min(maxPerCell, remaining / (n - i));
            if (share <= 0) share = Math.min(maxPerCell, remaining);
            long taken = cells.get(i).extractJoules(share);
            remaining -= taken;
        }
        if (remaining > 0) {
            for (ThermalStore cell : cells) {
                if (remaining <= 0) break;
                remaining -= cell.extractJoules(Math.min(remaining, (cell.maxDischargeWatts() * STEP_TICKS) / 20L));
            }
        }
        return joules - remaining;
    }
}
