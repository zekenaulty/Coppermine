package dev.zythis.coppermine;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import com.simibubi.create.content.kinetics.base.IRotate;
import com.simibubi.create.content.kinetics.transmission.SplitShaftBlockEntity;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A Coppermine Conduit segment. Heat pools across the bus. Every face has a port for items, fluids, energy and
 * redstone ({@link ConduitPort}), set with the Omni Tool, and a wrench mask that closes the face to everything.
 */
public final class CopperlineConduitEntity extends SplitShaftBlockEntity implements IHaveGoggleInformation, CableCover {
    // The band labels a trunk. Only the individual wire taps select a signal color.
    private DyeColor cover;

    @Override public DyeColor cover() { return cover; }

    /** The Cover Tool's full-block disguise, or null. See {@link ConduitFacade}. */
    private BlockState facade;

    public BlockState facade() { return facade; }

    public void setFacade(BlockState next) {
        if (facade == next || level == null || level.isClientSide) return;
        facade = next;
        setChanged();
        syncClient();
        // Collision and support follow the cover. A lever that leaned on it re-checks its support.
        getBlockState().updateNeighbourShapes(level, worldPosition, Block.UPDATE_ALL);
        level.updateNeighborsAt(worldPosition, getBlockState().getBlock());
    }

    @Override
    public net.neoforged.neoforge.client.model.data.ModelData getModelData() {
        return facade == null ? net.neoforged.neoforge.client.model.data.ModelData.EMPTY
                : net.neoforged.neoforge.client.model.data.ModelData.builder().with(ConduitFacade.MODEL, facade).build();
    }

    @Override public void setCover(DyeColor next) {
        if (cover == next) return;
        cover = next;
        setChanged();
        syncClient();
    }

    /** Domains with a port on every face, in the order the screen shows them. */
    public static final ConduitDomain[] PORTS = {ConduitDomain.ITEM, ConduitDomain.FLUID, ConduitDomain.ENERGY, ConduitDomain.REDSTONE};
    private final EnumSet<ConduitDomain> domains = EnumSet.of(ConduitDomain.HEAT, ConduitDomain.ITEM, ConduitDomain.ENERGY,
            ConduitDomain.FLUID, ConduitDomain.REDSTONE);
    private final EnumMap<ConduitDomain, List<List<ConduitPort>>> ports = new EnumMap<>(ConduitDomain.class);
    final EnumMap<Direction, ConduitWorld> fittings = new EnumMap<>(Direction.class);
    public boolean fitted(Direction face) { return fittings.containsKey(face); }
    public boolean nozzle(Direction face) { return fitted(face) && fittings.get(face).eject; }

    private int closedMask;
    // New player placements may follow adjacent shafts. Old saves and explicit choices stay manual.
    private boolean awaitingShaft;
    private int shaftMask;

    private static int axisBits(Direction dir) {
        return (1 << dir.ordinal()) | (1 << dir.getOpposite().ordinal());
    }

    public Direction.Axis shaftAxis() {
        return shaftMask == 0 ? null : Direction.values()[Integer.numberOfTrailingZeros(shaftMask)].getAxis();
    }

    public boolean shaftOpen(Direction dir) {
        return shaftCoupled(dir) && !isSideClosed(dir);
    }

    /** The fitting is kept while its face is closed. */
    boolean shaftCoupled(Direction dir) {
        return (shaftMask & (1 << dir.ordinal())) != 0;
    }

    void awaitShaft() {
        if (shaftMask == 0 && level instanceof ServerLevel sl) {
            awaitingShaft = true;
            setChanged();
            sl.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    boolean awaitingShaft() { return awaitingShaft; }

    public boolean bevelJoint() {
        // Direction ordinals group each negative/positive pair into two bits.
        return Integer.bitCount((shaftMask | (shaftMask >> 1)) & 0b010101) > 1;
    }

    public boolean doubleCrown() {
        return ((shaftMask | (shaftMask >> 1)) & 0b010101) == 0b010101;
    }

    /** In outward coordinates every bevel mesh reverses. X carries both crowns at a
     * three-axis junction, so Y to Z crosses two meshes. The source face always returns +1.
     * Closing an arm masks the output without rebuilding the remaining gears. */
    @Override public float getRotationSpeedModifier(Direction side) {
        if (!hasSource() || !bevelJoint()) return 1;
        Direction input = getSourceFacing();
        boolean mesh = input.getAxis() != side.getAxis()
                && (!doubleCrown() || input.getAxis() == Direction.Axis.X || side.getAxis() == Direction.Axis.X);
        return (input.getAxisDirection() == side.getAxisDirection()) == mesh ? -1 : 1;
    }

    public float shaftSpeed(Direction side) {
        return shaftOpen(side) && getSpeed() != 0 ? getSpeed() * getRotationSpeedModifier(side) : 0;
    }

    /** A physical shaft seeds the run. Pending neighbors can extend it one loaded hop
     * at a time but two empty conduits cannot start each other. Never probe remote peers. */
    void fitAdjacentShaft(ServerLevel sl) {
        if (!awaitingShaft) return;
        int ends = 0;
        boolean seeded = shaftMask != 0;
        for (var side : Direction.values()) {
            var pos = worldPosition.relative(side);
            int bit = 1 << side.ordinal();
            if (isSideClosed(side) || fitted(side) || !sl.hasChunkAt(pos)) {
                ends |= shaftMask & bit;
                continue;
            }
            var neighbor = sl.getBlockState(pos);
            if (!(neighbor.getBlock() instanceof IRotate drive)) continue;
            if (drive.hasShaftTowards(sl, pos, neighbor, side.getOpposite())) {
                seeded = true;
                ends |= bit;
            } else if (sl.getBlockEntity(pos) instanceof CopperlineConduitEntity other) {
                if (other.isSideClosed(side.getOpposite())) ends |= shaftMask & bit;
                else if (other.awaitingShaft) ends |= bit;
            }
        }
        if (!seeded || ends == 0) return;
        // Expose the spare end of a straight shaft for the next placement.
        if (Integer.bitCount(ends) == 1) {
            Direction end = Direction.values()[Integer.numberOfTrailingZeros(ends)];
            if (!isSideClosed(end.getOpposite()) && !fitted(end.getOpposite())) ends = axisBits(end);
        }
        if (ends != shaftMask) setShaftEnds(sl, ends);
    }

    private void notifyShaftNeighbors(ServerLevel sl, int changed) {
        for (var side : Direction.values()) {
            if ((changed & (1 << side.ordinal())) == 0) continue;
            var next = worldPosition.relative(side);
            if (sl.hasChunkAt(next) && sl.getBlockEntity(next) instanceof CopperlineConduitEntity conduit
                    && conduit.awaitingShaft)
                sl.scheduleTick(next, conduit.getBlockState().getBlock(), 1);
        }
    }

    /** A manual selection pins the whole fitting, including explicit off. */
    boolean toggleShaft(Direction dir, boolean pair) {
        if (!(level instanceof ServerLevel sl) || isRemoved() || isSideClosed(dir)
                || fitted(dir) || pair && (isSideClosed(dir.getOpposite()) || fitted(dir.getOpposite()))) return false;
        int bits = pair ? axisBits(dir) : 1 << dir.ordinal();
        awaitingShaft = false;
        setShaftEnds(sl, (shaftMask & bits) == bits ? shaftMask & ~bits : shaftMask | bits);
        return true;
    }

    private void setShaftEnds(ServerLevel sl, int next) {
        int changed = shaftMask ^ next;
        disconnectShaft();
        shaftMask = next;
        setChanged();
        sl.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        reconnectShaft();
        notifyShaftNeighbors(sl, changed);
    }

    private void disconnectShaft() {
        if (shaftMask == 0) return;
        // Propagate removal along the OLD edges before changing the enabled faces.
        detachKinetics();
        removeSource();
    }

    private void reconnectShaft() {
        if (shaftMask != 0) attachKinetics();
        if (!isRemoved()) syncClient();
    }

    @Override public void tick() {
        if (shaftMask != 0) super.tick();
        if (!isRemoved() && level != null && !level.isClientSide) serverTick(level, worldPosition, getBlockState(), this);
    }
    /** Bits: 1 an item face extracts, 2 a fluid face extracts, 4 an energy face extracts, 8 a redstone face is on. */
    private int work;
    private final byte[] emit = new byte[6];
    private final byte[] emittedChannel = new byte[6];

    int emittedChannel(Direction side) {
        return emittedChannel[side.ordinal()];
    }
    private int strongMask;
    private final ConduitSignals signals = new ConduitSignals();
    private String syncedTelemetry = "";
    private boolean transparent;
    private long displayRevision;
    // Display samples are transient and never become stored resources.
    private int heatLight, energyLight, fluidLight, signalLight;
    private long energyUntil, fluidUntil, heatUntil, signalUntil;
    private net.minecraft.world.level.material.Fluid fluid = net.minecraft.world.level.material.Fluids.EMPTY;

    public int heatLight() { return heatLight; }
    public int energyLight() { return energyLight; }
    public int fluidLight() { return fluidLight; }
    public int signalLight() { return signalLight; }
    public net.minecraft.world.level.material.Fluid displayedFluid() { return fluid; }

    void energyMoved(int amount) {
        energyUntil = level.getGameTime() + 16;
        int light = Math.min(15, 32 - Integer.numberOfLeadingZeros(amount));
        if (energyLight != light) { energyLight = light; syncClient(); }
    }

    // Two bits per arm in the existing transient light update. Show the latest accepted route.
    private int currentArms;

    public int fluidDirection(Direction face) {
        return switch ((currentArms >> (2 * face.ordinal())) & 3) {
            case 1 -> -1; // toward the center
            case 2 -> 1;
            default -> 0;
        };
    }

    void fluidMoved(net.minecraft.world.level.material.Fluid type, int amount, Direction in, Direction out) {
        int arms = (in == null ? 0 : 1 << (2 * in.ordinal())) | (out == null ? 0 : 2 << (2 * out.ordinal()));
        fluidUntil = level.getGameTime() + 12;
        int light = Math.min(15, 32 - Integer.numberOfLeadingZeros(amount));
        if (fluid != type || fluidLight != light || currentArms != arms) {
            currentArms = arms;
            fluid = type;
            fluidLight = light;
            syncClient();
        }
    }

    private void expireSamples(long now) {
        if (heatLight != 0 && now >= heatUntil) { heatLight = 0; syncClient(); }
        if (signalLight != 0 && now >= signalUntil) { signalLight = 0; syncClient(); }
        if (energyLight != 0 && now >= energyUntil) { energyLight = 0; syncClient(); }
        if (fluidLight != 0 && now >= fluidUntil) {
            fluidLight = 0;
            currentArms = 0;
            fluid = net.minecraft.world.level.material.Fluids.EMPTY;
            syncClient();
        }
    }

    // Vanilla block events carry one face and the batch interval. No saved or ticking animation state.
    private static final int COG_EVENT = 1;
    private long[] cogUntil;
    private int[] cogPhase;

    void extracted(ServerLevel server, Direction side, int interval) {
        // The base pull that armed this turn already set the cog moving until the next one.
        if (extraTurn) return;
        server.blockEvent(worldPosition, getBlockState().getBlock(), COG_EVENT, interval * 8 + side.ordinal());
    }

    @Override
    public boolean triggerEvent(int id, int data) {
        if (id != COG_EVENT) return super.triggerEvent(id, data);
        int face = data & 7, ticks = data >> 3;
        if (face >= 6 || ticks <= 0 || ticks > 20 || level == null) return false;
        if (level.isClientSide) {
            if (cogUntil == null) {
                cogUntil = new long[6];
                cogPhase = new int[6];
            }
            // Keep the resting angle between batches. Overlapping pulls only extend the motion.
            long now = level.getGameTime();
            long extended = now + ticks - Math.max(now, cogUntil[face]);
            if (extended > 0) {
                cogPhase[face] = (int) ((cogPhase[face] + extended) % 40);
                cogUntil[face] = now + ticks;
            }
        }
        return true;
    }

    // Client-only visual state. Overlapping samples extend a turn without accelerating it.
    private long gearUntil;
    private int gearPhase;

    public void turnItemGears(long now) {
        long end = now + 4;
        if (end <= gearUntil) return;
        gearPhase = (int) ((gearPhase + end - Math.max(now, gearUntil)) % 40);
        gearUntil = end;
    }

    public float itemGearAngle(float partial) {
        if (level == null) return 0;
        return (gearPhase - Math.max(0f, gearUntil - level.getGameTime() - partial)) * 9f;
    }

    public float cogAngle(Direction side, float partialTick) {
        if (cogUntil == null || level == null) return 0;
        int face = side.ordinal();
        float remaining = Math.max(0f, cogUntil[face] - level.getGameTime() - partialTick);
        return (cogPhase[face] - remaining) * 9f;
    }

    /** The item port of a face, in the terms of the original four-step cycle. */
    public enum ItemMode {
        OFF("off"), INSERT("insert"), EXTRACT("extract"), BOTH("insert and extract");
        private final String label;
        ItemMode(String label) { this.label = label; }
        public String label() { return label; }
        public boolean inserts() { return this == INSERT || this == BOTH; }
        public boolean extracts() { return this == EXTRACT || this == BOTH; }
    }

    public CopperlineConduitEntity(BlockPos pos, BlockState state) {
        super(SolarThermalContent.CONDUIT_ENTITY.get(), pos, state);
        for (var d : PORTS) {
            var faces = new ArrayList<List<ConduitPort>>(6);
            for (Direction arm : Direction.values()) {
                var routes = new ArrayList<ConduitPort>(1);
                routes.add(new ConduitPort(d, arm.getOpposite(), 0, true));
                faces.add(routes);
            }
            ports.put(d, faces);
        }
    }

    /** The port of a face for ITEM, FLUID, ENERGY or REDSTONE. */
    public ConduitPort port(ConduitDomain domain, Direction side) {
        return routes(domain, side).getFirst();
    }

    List<ConduitPort> routes(ConduitDomain domain, Direction arm) {
        return ports.get(domain).get(arm.ordinal());
    }

    /** Gold marks insertion, teal marks extraction, across all four configurable resources. */
    public int faceFlow(Direction arm, Direction target) {
        int mask = 0;
        for (var domain : PORTS) for (var p : routes(domain, arm)) {
            if (p.target != target) continue;
            if (p.insert) mask |= 1;
            if (p.extract && !(domain == ConduitDomain.REDSTONE && p.insert)) mask |= 2;
        }
        return mask;
    }

    public boolean hasAdditionalRoutes(ConduitDomain domain, Direction arm) {
        var entries = routes(domain, arm);
        for (int i = 1; i < entries.size(); i++) if (entries.get(i).active()) return true;
        return false;
    }

    public String activeRules(ConduitDomain domain, Direction arm, Direction target) {
        var lines = new ArrayList<String>();
        for (var p : routes(domain, arm)) {
            if (p.target != target || !p.active()) continue;
            String to = p.insert ? "to block (" + ConduitPort.channelName(p.insertChannel) + ")" : "";
            String from = p.extract ? "from block (" + ConduitPort.channelName(p.extractChannel) + ")" : "";
            lines.add("Rule " + (p.rule + 1) + " · " + to + (p.insert && p.extract ? ", " : "") + from);
        }
        return lines.isEmpty() ? "No active rules" : String.join("\n", lines);
    }

    public boolean configured(ConduitDomain domain, Direction arm, Direction target) {
        for (var p : routes(domain, arm)) if (p.target == target && p.active()) return true;
        return false;
    }

    /** The arm picks a block. Only the capability query uses the target face. */
    ConduitPort rule(ConduitDomain domain, Direction arm, Direction target, int number) {
        var routes = routes(domain, arm);
        for (var p : routes) if (p.target == target && p.rule == number) return p;
        var p = new ConduitPort(domain, target, number, false);
        routes.add(p);
        return p;
    }

    public ItemMode itemMode(Direction side) {
        var p = port(ConduitDomain.ITEM, side);
        return p.insert ? (p.extract ? ItemMode.BOTH : ItemMode.INSERT) : (p.extract ? ItemMode.EXTRACT : ItemMode.OFF);
    }

    public void setItemMode(Direction side, ItemMode mode) {
        var p = port(ConduitDomain.ITEM, side);
        if (p.insert == mode.inserts() && p.extract == mode.extracts()) return;
        p.insert = mode.inserts();
        p.extract = mode.extracts();
        portsChanged();
    }

    // Server-side Explorer leases must notice even a change away and back. Traffic and cursors are unrelated.
    private long portRevision;
    long portRevision() { return portRevision; }

    private ConduitHardware hardware = ConduitHardware.EMPTY;
    ConduitHardware hardware() { return hardware; }

    void hardwareChanged(ConduitHardware next) {
        hardware = next;
        fitStages();
        portRevision++;
        // Do not wake neighbors in the middle of a payment or rebuild the live scheduling order.
        if (level instanceof ServerLevel server) server.blockEntityChanged(worldPosition);
    }

    public boolean hasPrecisionWork() {
        for (var face : Direction.values())
            for (var port : routes(ConduitDomain.ITEM, face))
                if (port.precisionBusy()) return true;
        return false;
    }

    void releaseHardware(ServerLevel server) {
        for (var face : Direction.values())
            for (var port : routes(ConduitDomain.ITEM, face))
                if (port.order != null) port.order.release(server, worldPosition);
        var paid = hardware;
        hardware = ConduitHardware.EMPTY;
        portRevision++;
        paid.drop(server, worldPosition);
    }

    @Override public void setBlockState(BlockState state) {
        // Removing and replacing a plain endpoint (e.g. a Spring) disconnects and reconnects the arm.
        if (getBlockState() != state) portRevision++;
        super.setBlockState(state);
    }

    /** Call after changing a port: saves, updates the client, and redraws arms, energy routes and redstone. */
    public void portsChanged() {
        portRevision++;
        updateWork();
        setChanged();
        syncClient();
        if (level instanceof ServerLevel sl) {
            FeNetwork.invalidate(sl);
            ConduitRedstone.invalidate(sl);
            signals.prune(sl, this);
            // A face that stopped outputting lets go of its signal now; nothing else would refresh it.
            for (var d : Direction.values()) if (!port(ConduitDomain.REDSTONE, d).insert) setEmit(d, 0, false);
            sl.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
        }
    }

    private void updateWork() {
        if (level != null && level.isClientSide) return;
        int w = 0;
        for (var d : Direction.values()) {
            if (ConduitSchedule.configure(routes(ConduitDomain.ITEM, d))) {
                w |= 1;
                for (var p : routes(ConduitDomain.ITEM, d))
                    if (p.extract && p.precision().pulse()) w |= 16;
            }
            if (ConduitSchedule.configure(routes(ConduitDomain.FLUID, d))) w |= 2;
            if (ConduitSchedule.configure(routes(ConduitDomain.ENERGY, d))) w |= 4;
            for (var p : routes(ConduitDomain.REDSTONE, d)) if (p.active()) w |= 8;
        }
        work = w;
        fitStages();
    }

    private void fitStages() {
        work &= ~32;
        for (var d : Direction.values()) {
            var schedule = port(ConduitDomain.ITEM, d).schedule;
            if (schedule != null && schedule.fit(d, hardware)) work |= 32;
        }
    }

    private boolean extraTurn;

    /** Extracting faces pull on their own schedule; redstone faces keep their network's channels current. */
    public static void serverTick(Level level, BlockPos pos, BlockState state, CopperlineConduitEntity be) {
        if ((be.energyLight | be.fluidLight | be.heatLight | be.signalLight) != 0) be.expireSamples(level.getGameTime());
        if (!(level instanceof ServerLevel sl)) return;
        if (!be.fittings.isEmpty()) {
            for (var face : Direction.values()) {
                if (be.fitted(face) && Math.floorMod(level.getGameTime() + pos.asLong() + face.ordinal(), ConduitWorld.INTERVAL) == 0)
                    ConduitWorld.pulse(sl, be, face);
            }
        }
        if (be.work == 0) return;
        if ((be.work & 8) != 0) ConduitRedstone.refresh(sl, pos);
        if ((be.work & 16) != 0) be.samplePulses(sl);
        if ((be.work & 7) == 0) return;
        long t = level.getGameTime() + pos.asLong();
        // The item intervals are 5, 10 and 20 ticks. Fluid and FE have their own steps.
        boolean items = (be.work & 1) != 0 && Math.floorMod(t, 5) == 0;
        boolean fluids = (be.work & 2) != 0 && Math.floorMod(t, ConduitPort.FLUID_INTERVAL) == 0;
        boolean energy = (be.work & 4) != 0 && Math.floorMod(t, FeNetwork.STEP) == 0;
        boolean extra = (be.work & 32) != 0;
        if (!items && !fluids && !energy && !extra) return;
        for (var side : Direction.values()) {
            if (be.isSideClosed(side) || !sl.hasChunkAt(pos.relative(side))) continue;
            if (items && !be.fitted(side)) be.pull(sl, side, ConduitDomain.ITEM, t);
            if (extra && !be.fitted(side)) be.extra(sl, side, t);
            if (fluids) be.pull(sl, side, ConduitDomain.FLUID, t);
            if (energy) be.pull(sl, side, ConduitDomain.ENERGY, t);
        }
    }

    // Sample rising edges between rate-limited service turns, even when an earlier order is blocked.
    private void samplePulses(ServerLevel level) {
        for (var arm : Direction.values()) {
            if (isSideClosed(arm) || fitted(arm)) continue;
            for (var p : routes(ConduitDomain.ITEM, arm)) {
                if (!p.extract || !p.precision().pulse()) continue;
                boolean direct = p.signalChannel < 0;
                if (!(direct ? ConduitRedstone.signalAreaLoaded(level, worldPosition)
                        : ConduitRedstone.channelLoaded(level, worldPosition))) continue;
                boolean signal = direct ? level.hasNeighborSignal(worldPosition)
                        : ConduitRedstone.level(level, worldPosition, p.signalChannel) > 0;
                if (p.order.signal(signal)) setChanged();
            }
        }
    }

    private void pull(ServerLevel level, Direction side, ConduitDomain domain, long time) {
        var schedule = port(domain, side).schedule;
        if (schedule != null) schedule.pull(level, this, side, time);
    }

    private void extra(ServerLevel level, Direction side, long time) {
        var schedule = port(ConduitDomain.ITEM, side).schedule;
        if (schedule == null) return;
        extraTurn = true;
        try { schedule.extra(level, this, side, time); } finally { extraTurn = false; }
    }

    /** Whether a face's redstone control lets it extract now. */
    boolean allows(ServerLevel l, ConduitPort p) {
        return switch (p.control) {
            case ALWAYS -> true;
            case NEVER -> false;
            default -> p.allows(p.signalChannel < 0 ? (l.hasNeighborSignal(worldPosition) ? 15 : 0)
                    : ConduitRedstone.level(l, worldPosition, p.signalChannel));
        };
    }

    /** Sets each output face from its network's channel levels. */
    void emitChannels(int[] levels) {
        if (level == null) return;
        signalUntil = level.getGameTime() + 4;
        int strongest = 0;
        for (int value : levels) strongest = Math.max(strongest, value);
        if (signalLight != strongest) { signalLight = strongest; syncClient(); }
        for (var d : Direction.values()) {
            var at = worldPosition.relative(d);
            boolean open = !isSideClosed(d) && level.hasChunkAt(at) && !(level.getBlockEntity(at) instanceof CopperlineConduitEntity);
            for (var p : routes(ConduitDomain.REDSTONE, d)) {
                int v = 0;
                if (p.insert && open && (!(level.getBlockEntity(at) instanceof RedAlloyWireEntity wire)
                        || wire.acceptsChannel(p.insertChannel))) {
                    v = levels[p.insertChannel];
                    if (p.invert) v = v > 0 ? 0 : 15;
                }
                if (p.target == d.getOpposite()) {
                    emittedChannel[d.ordinal()] = (byte) p.insertChannel;
                    setEmit(d, v, v > 0 && p.strong);
                } else if (level instanceof ServerLevel sl)
                    signals.drive(sl, this, at, p.target, open && !level.isEmptyBlock(at) ? v : 0, p.strong);
            }
        }
    }

    private void setEmit(Direction d, int v, boolean strong) {
        int i = d.ordinal();
        boolean was = (strongMask & (1 << i)) != 0;
        if (emit[i] == v && was == strong) return;
        emit[i] = (byte) v;
        strongMask = strong ? strongMask | (1 << i) : strongMask & ~(1 << i);
        if (level != null && !level.isClientSide) {
            var block = getBlockState().getBlock();
            level.updateNeighborsAt(worldPosition, block);
            level.updateNeighborsAt(worldPosition.relative(d), block);
        }
    }

    /** The weak signal this conduit gives the block on {@code side}. */
    public int emit(Direction side) {
        return emit[side.ordinal()];
    }

    public int strongEmit(Direction side) {
        return (strongMask & (1 << side.ordinal())) != 0 ? emit[side.ordinal()] : 0;
    }

    public boolean supportsDomain(ConduitDomain domain) {
        return domains.contains(domain);
    }

    public void enableDomain(ConduitDomain domain) {
        if (!domains.add(domain)) return;
        setChanged();
        if (level instanceof ServerLevel sl) ConduitRedstone.invalidate(sl);
    }

    public EnumSet<ConduitDomain> activeDomains() {
        return EnumSet.copyOf(domains);
    }

    public String domainSummary() {
        return domains.stream().filter(d -> d != ConduitDomain.ROTATION).map(ConduitDomain::label).collect(Collectors.joining(", "));
    }

    public boolean isSideClosed(Direction side) {
        return side != null && (closedMask & (1 << side.ordinal())) != 0;
    }

    public void setSideClosed(Direction side, boolean closed) {
        if (side == null) return;
        int bit = 1 << side.ordinal();
        int next = closed ? (closedMask | bit) : (closedMask & ~bit);
        if (next != closedMask) {
            portRevision++;
            boolean mechanical = level instanceof ServerLevel && (shaftMask & bit) != 0;
            if (mechanical) disconnectShaft();
            closedMask = next;
            setChanged();
            if (mechanical) reconnectShaft();
            else syncClient();
            if (level instanceof ServerLevel sl) {
                FeNetwork.invalidate(sl);
                ConduitRedstone.invalidate(sl);
                if (closed) { setEmit(side, 0, false); signals.prune(sl, this); }
                if (awaitingShaft) sl.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
                if (!closed && mechanical) notifyShaftNeighbors(sl, bit);
                ConduitVisualization.changed(sl, worldPosition);
            }
        }
    }

    void applyNetworkSummary(SolarThermalNetwork.Summary summary) {
        heatUntil = level.getGameTime() + SolarThermalNetwork.STEP_TICKS * 2;
        int watts = Math.max(summary.solarWatts(), summary.receiverWatts());
        int brightness = Math.min(15, (watts + 1599) / 1600);
        if (heatLight != brightness) { heatLight = brightness; syncClient(); }
        String line = summary.formatLine("Coppermine Conduit [" + domainSummary() + "]").getString();
        if (!line.equals(syncedTelemetry)) {
            syncedTelemetry = line;
            syncClient();
        }
    }

    public String telemetry() {
        return syncedTelemetry;
    }

    public boolean transparent() { return transparent; }
    long displayRevision() { return displayRevision; }
    // Newest casing choice already settled across each reopened link, or null while there is none.
    private long[] displaySeams;
    long displaySeam(Direction side) { return displaySeams == null ? -1 : displaySeams[side.ordinal()]; }
    void displaySeam(Direction side, long revision) {
        if (displaySeams == null) {
            displaySeams = new long[6];
            java.util.Arrays.fill(displaySeams, -1);
        }
        displaySeams[side.ordinal()] = revision;
        setChanged();
    }

    /** Display-only changes never invalidate physical routes or notify neighbouring shapes. */
    void applyDisplay(long revision, boolean clear) {
        if (displayRevision != revision || transparent != clear) {
            displayRevision = revision;
            transparent = clear;
            // Persist revision-only updates without setChanged() waking neighboring redstone and comparators.
            if (level instanceof ServerLevel sl) sl.blockEntityChanged(worldPosition);
        }
        if (level instanceof ServerLevel && getBlockState().getValue(CopperlineConduitBlock.TRANSPARENT) != clear)
            level.setBlock(worldPosition, getBlockState().setValue(CopperlineConduitBlock.TRANSPARENT, clear),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    BlockPos peer;

    @Override public void invalidate() {
        if (level instanceof ServerLevel sl) {
            FeNetwork.invalidate(sl);
            ConduitRedstone.invalidate(sl);
        }
        if (level instanceof ServerLevel sl) signals.clear(sl, this);
        super.invalidate();
    }

    void syncClient() {
        if (level != null && !level.isClientSide) {
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void onLoad() {
        super.onLoad();
        // Conduits saved before item ports load without arms. One tick redraws them from their neighbours.
        if (level instanceof ServerLevel sl) {
            FeNetwork.invalidate(sl);
            ConduitRedstone.invalidate(sl);
            level.scheduleTick(worldPosition, getBlockState().getBlock(), 1);
            ConduitVisualization.loaded(sl, this);
        }
    }

    /** What a face's port does, in a few words, or null when it is idle. Energy is listed only when it differs. */
    public static String describe(ConduitPort p) {
        return switch (p.domain) {
            case REDSTONE -> {
                var bits = new ArrayList<String>();
                if (p.insert) bits.add("out " + ConduitPort.channelName(p.insertChannel));
                if (p.extract) bits.add("in " + ConduitPort.channelName(p.extractChannel));
                yield bits.isEmpty() ? null : String.join(", ", bits);
            }
            case ENERGY -> p.extract ? (p.insert ? "insert+extract" : "extract") : p.insert ? null : "off";
            default -> !p.active() ? null : p.insert && p.extract ? "insert+extract" : p.insert ? "insert" : "extract";
        };
    }

    /** One line per face that does anything, for goggles and the screen. */
    public List<String> portSummary() {
        var out = new ArrayList<String>();
        for (var d : Direction.values()) {
            String face = Character.toUpperCase(d.getName().charAt(0)) + d.getName().substring(1);
            if (isSideClosed(d)) {
                out.add(face + ": closed");
                continue;
            }
            var parts = new ArrayList<String>();
            if (fitted(d)) parts.add(nozzle(d) ? "World nozzle" : "World intake");
            for (var domain : PORTS) {
                var primary = port(domain, d);
                var what = describe(primary);
                String resource = domain.label().toLowerCase(Locale.ROOT);
                if (what != null) parts.add(resource + " " + what);
                int extra = 0;
                for (var p : routes(domain, d)) if (p != primary && p.active()) extra++;
                if (extra > 0) parts.add(resource + " +" + extra + (extra == 1 ? " rule" : " rules"));
            }
            if (!parts.isEmpty()) out.add(face + ": " + String.join(" · ", parts));
        }
        return out;
    }

    @Override
    public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
        tooltip.add(Component.literal("    Coppermine Conduit").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("    Carries: " + domainSummary()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.literal("    " + (transparent ? "Clear casing · item movement visible" : "Copper casing · item movement hidden"))
                .withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("    Shift-use hub with wrench or Omni Tool to switch casing")
                .withStyle(ChatFormatting.GRAY));
        if (shaftAxis() != null)
            tooltip.add(Component.literal((bevelJoint() ? "    Bevel junction · input " : "    Shaft " + shaftAxis().getName().toUpperCase(Locale.ROOT) + " · ")
                    + (isOverStressed() ? "Overstressed" : getSpeed() + " RPM")).withStyle(ChatFormatting.AQUA));
        for (var line : portSummary()) tooltip.add(Component.literal("    " + line).withStyle(ChatFormatting.GRAY));
        if (!syncedTelemetry.isEmpty()) {
            tooltip.add(Component.literal("    " + syncedTelemetry).withStyle(ChatFormatting.GRAY));
        }
        return true;
    }

    @Override
    protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
        super.write(tag, registries, packet);
        if (awaitingShaft) tag.putBoolean("AwaitingShaft", true);
        if (shaftMask != 0) tag.putInt("ShaftEnds", shaftMask);
        if (packet) {
            tag.putInt("Lights", heatLight | energyLight << 4 | fluidLight << 8 | signalLight << 12 | currentArms << 16);
            if (fluidLight > 0) tag.putString("MovingFluid", net.minecraft.core.registries.BuiltInRegistries.FLUID.getKey(fluid).toString());
        }
        if (cover != null) tag.putString("Cover", cover.getName());
        if (facade != null) tag.put("Facade", net.minecraft.nbt.NbtUtils.writeBlockState(facade));
        if (peer != null) tag.putLong("RemotePeer", peer.asLong());
        var all = new CompoundTag();
        for (var domain : PORTS) {
            var faces = new CompoundTag();
            for (var d : Direction.values()) {
                var p = port(domain, d);
                if (p.cursor == 0 && p.isDefault(registries)) continue;
                var t = p.save(registries);
                p.writeTurns(t);
                if (!packet && p.order != null) p.order.write(t, registries);
                faces.put(d.getName(), t);
            }
            if (!faces.isEmpty()) all.put(domain.getSerializedName(), faces);
        }
        tag.put("Ports", all);
        if (!packet) hardware.write(tag);
        if (!fittings.isEmpty()) {
            var arms = new CompoundTag();
            fittings.forEach((face, fitting) -> arms.put(face.getName(), fitting.save(packet)));
            tag.put("WorldFittings", arms);
        }
        var rules = new ListTag();
        for (var domain : PORTS) for (var arm : Direction.values()) {
            var entries = routes(domain, arm);
            for (int i = 1; i < entries.size(); i++) {
                var p = entries.get(i);
                if (p.cursor == 0 && p.isDefault(registries)) continue;
                var t = p.save(registries);
                t.putString("Domain", domain.getSerializedName());
                t.putString("Arm", arm.getName());
                t.putString("Target", p.target.getName());
                t.putInt("Rule", p.rule);
                p.writeTurns(t);
                if (!packet && p.order != null) p.order.write(t, registries);
                rules.add(t);
            }
        }
        if (!rules.isEmpty()) tag.put("BlockFaces", rules);
        if (transparent) tag.putBoolean("Transparent", true);
        if (displayRevision != 0) tag.putLong("DisplayRevision", displayRevision);
        if (displaySeams != null && !packet) tag.putLongArray("DisplaySeams", displaySeams);
        if (closedMask != 0) tag.putInt("ClosedSides", closedMask);
        ListTag list = new ListTag();
        for (ConduitDomain d : domains) list.add(StringTag.valueOf(d.getSerializedName()));
        tag.put("Domains", list);
        if (!syncedTelemetry.isEmpty()) tag.putString("Telemetry", syncedTelemetry);
    }

    @Override
    protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean packet) {
        portRevision++;
        if (!packet) hardware = ConduitHardware.read(tag);
        int previousMask = shaftMask;
        shaftMask = tag.getInt("ShaftEnds") & 63;
        awaitingShaft = tag.getBoolean("AwaitingShaft");
        super.read(tag, registries, packet);
        cover = DyeColor.byName(tag.getString("Cover"), null);
        var previousFacade = facade;
        facade = tag.contains("Facade") ? net.minecraft.nbt.NbtUtils.readBlockState(
                registries.lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), tag.getCompound("Facade")) : null;
        // A cover from a removed mod reads as air. Keep the conduit and forget the cover.
        if (facade != null && facade.isAir()) facade = null;
        if ((facade != previousFacade || previousMask != shaftMask) && level != null && level.isClientSide) {
            requestModelDataUpdate();
            level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE);
        }
        peer = tag.contains("RemotePeer") ? BlockPos.of(tag.getLong("RemotePeer")) : null;
        if (tag.contains("Lights")) {
            int lights = tag.getInt("Lights");
            heatLight = lights & 15;
            energyLight = lights >> 4 & 15;
            fluidLight = lights >> 8 & 15;
            signalLight = lights >> 12 & 15;
            currentArms = lights >>> 16 & 0xfff;
            fluid = fluidLight == 0 ? net.minecraft.world.level.material.Fluids.EMPTY :
                    net.minecraft.core.registries.BuiltInRegistries.FLUID.get(net.minecraft.resources.ResourceLocation.parse(tag.getString("MovingFluid")));
        }
        closedMask = tag.getInt("ClosedSides") & 63;
        transparent = tag.getBoolean("Transparent");
        displayRevision = Math.max(0, tag.getLong("DisplayRevision"));
        if (!packet) {
            displaySeams = tag.getLongArray("DisplaySeams");
            if (displaySeams.length != 6) displaySeams = null;
        }
        fittings.clear();
        var arms = tag.getCompound("WorldFittings");
        for (var face : Direction.values()) {
            var arm = arms.getCompound(face.getName());
            if (arm.contains("Nozzle", Tag.TAG_BYTE)) fittings.put(face, ConduitWorld.load(arm));
        }
        var all = tag.getCompound("Ports");
        for (var domain : PORTS) {
            var faces = all.getCompound(domain.getSerializedName());
            for (var d : Direction.values()) {
                var p = port(domain, d);
                var t = faces.getCompound(d.getName());
                p.restore(t, registries, packet);
            }
        }
        for (var faces : ports.values()) for (var entries : faces) entries.subList(1, entries.size()).clear();
        for (var entry : tag.getList("BlockFaces", Tag.TAG_COMPOUND)) {
            var t = (CompoundTag)entry;
            var arm = Direction.byName(t.getString("Arm"));
            var target = Direction.byName(t.getString("Target"));
            int n = t.getInt("Rule");
            if (arm == null || target == null || n < 0 || n > 15 || n == 0 && target == arm.getOpposite()) continue;
            for (var domain : PORTS) if (domain.getSerializedName().equals(t.getString("Domain"))) {
                if (n != 0 && domain != ConduitDomain.ITEM && domain != ConduitDomain.FLUID) continue;
                var p = rule(domain, arm, target, n);
                p.restore(t, registries, packet);
            }
        }
        if (!tag.contains("Ports")) {
            // Before ports: two bits per face for items, or earlier still one outlet bit per face, which is INSERT.
            int modes = tag.getInt("ItemModes") & 0xFFF;
            int outlets = tag.getInt("ItemOutlets") & 63;
            for (var d : Direction.values()) {
                var mode = tag.contains("ItemModes") ? ItemMode.values()[(modes >> (2 * d.ordinal())) & 3]
                        : (outlets & (1 << d.ordinal())) != 0 ? ItemMode.INSERT : ItemMode.OFF;
                var p = port(ConduitDomain.ITEM, d);
                p.insert = mode.inserts();
                p.extract = mode.extracts();
            }
        }
        domains.clear();
        for (Tag entry : tag.getList("Domains", Tag.TAG_STRING)) {
            ConduitDomain d = ConduitDomain.byId(entry.getAsString());
            if (d != null) domains.add(d);
        }
        domains.add(ConduitDomain.HEAT);
        domains.add(ConduitDomain.ITEM);
        domains.add(ConduitDomain.ENERGY);
        domains.add(ConduitDomain.FLUID);
        domains.add(ConduitDomain.REDSTONE);
        syncedTelemetry = tag.getString("Telemetry");
        updateWork();
        if (level instanceof ServerLevel sl) {
            // An in-place restore can replace input ports or links without another onLoad.
            if (!packet) ConduitRedstone.invalidate(sl);
            ConduitVisualization.loaded(sl, this);
        }
    }
}
