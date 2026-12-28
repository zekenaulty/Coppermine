package dev.zythis.coppermine;

import dev.zythis.coppermine.MachineItemSides.Face;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * A placed station's redstone channel endpoints (#171): six faces × sixteen dye channels, 96 endpoints keyed by
 * (face, channel). There is no station-wide colour bus.
 *
 * <p>A face links to the conduit network beside it when that block is a conduit whose side toward the station is open.
 * Faces on separate networks never share state. Faces on one network see the same channels because they are on the
 * same network. The station never bridges two faces by itself; only installed logic may route between them.
 *
 * <p>Arbitration is the conduit rule: a channel's level is its strongest source. The station is one source on each
 * network it reaches, driving on each face what its installed {@link Writer}s ask for; inside the station the strongest
 * writer wins. On every face the station observes the strongest <em>other</em> source, so its own output never reads
 * back as input, whichever of its faces reach the network. See {@link ConduitRedstone}.
 *
 * <p>Labels are saved with the station. Driven and observed levels are not: writers drive again after loading and the
 * networks are read again. A station on a Work Belt, a companion or another carrier is inert: it neither drives nor
 * observes, and it keeps its labels.
 */
public final class StationChannels {
    public static final int FACES = 6, CHANNELS = 16, ENDPOINTS = FACES * CHANNELS, LABEL_LENGTH = 24;
    private static final Face[] ALL = Face.values();

    /** An installed part of a station that drives channels, such as a control module or a status output. */
    public interface Writer {
        /** The level this writer drives on one endpoint, 0 to 15. Read once a tick while the station is placed. */
        int level(Face face, int channel);
    }

    private final StationSignalHost station;
    private final List<Writer> writers = new ArrayList<>();
    private final byte[] driven = new byte[ENDPOINTS], observed = new byte[ENDPOINTS];
    private final String[] labels = new String[ENDPOINTS];
    private int linked, drivingFaces;

    StationChannels(StationSignalHost station) { this.station = station; }

    public static int index(Face face, int channel) { return face.ordinal() * CHANNELS + (channel & 15); }
    public static Face face(int index) { return ALL[Math.floorDiv(index, CHANNELS) % FACES]; }

    /** The channels of the placed station at this block entity, or null. A refinery's live in its workbench. */
    public static StationChannels of(BlockEntity be) {
        StationSignalHost host = be instanceof AdvancedRefineryEntity refinery ? refinery.table()
                : be instanceof StationSignalHost station ? station : null;
        return host == null || host.isRemoved() || host.portable() ? null : host.channels();
    }

    public BlockPos pos() { return station.getBlockPos(); }
    /** The station face that looks toward {@code side}, in world terms. */
    public Face face(Direction side) { return Face.fromWorld(station.front(), side); }

    public void addWriter(Writer writer) { if (!writers.contains(writer)) writers.add(writer); }
    public void removeWriter(Writer writer) { writers.remove(writer); }

    /** What this station drives on an endpoint, 0 to 15. */
    public int driven(Face face, int channel) { return driven[index(face, channel)]; }

    /** A menu can check native control state without ticking a station. A new lever
     * position may not have reached driven yet. Do not sample arbitrary writers here. */
    int checkedDrive(Face face, int channel) {
        int peak = 0;
        for (var writer : writers) {
            if (!(writer instanceof StationSignals || writer instanceof StationControls)) return -1;
            peak = Math.max(peak, writer.level(face, channel));
        }
        return peak == driven(face, channel) ? peak : -1;
    }

    /** The strongest other source on the endpoint's network, 0 to 15. Zero while the face is not linked. */
    public int observed(Face face, int channel) { return observed[index(face, channel)]; }
    /** The network's level for the channel, as a conduit on that network reads it. */
    public int level(Face face, int channel) { return Math.max(driven(face, channel), observed(face, channel)); }
    public boolean linked(Face face) { return (linked & 1 << face.ordinal()) != 0; }
    /** Linked faces, one bit per {@link Face} ordinal. */
    public int linkedMask() { return linked; }

    /** Whether this station drives anything on the face, so its network must be read again this tick. */
    boolean drives(Face face) { return (drivingFaces & 1 << face.ordinal()) != 0; }
    /** Copies the face's sixteen driven levels into {@code out}, taking the stronger of each pair. */
    void contribute(Face face, int[] out) {
        int base = face.ordinal() * CHANNELS;
        for (int ch = 0; ch < CHANNELS; ch++) out[ch] = Math.max(out[ch], driven[base + ch]);
    }

    public String label(Face face, int channel) {
        var label = labels[index(face, channel)];
        return label == null ? "" : label;
    }
    public boolean hasLabels() {
        for (var label : labels) if (label != null) return true;
        return false;
    }
    /** Sets or, when blank, clears a label. Control characters are dropped and long labels are cut. */
    public boolean setLabel(Face face, int channel, String text) {
        var next = clean(text);
        int i = index(face, channel);
        if (java.util.Objects.equals(labels[i], next)) return false;
        labels[i] = next;
        station.setChanged();
        return true;
    }
    static String clean(String text) {
        if (text == null) return null;
        var kept = new StringBuilder();
        text.codePoints().filter(c -> !Character.isISOControl(c) && c != '§').forEach(kept::appendCodePoint);
        var trimmed = kept.toString().strip();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > LABEL_LENGTH ? trimmed.substring(0, LABEL_LENGTH).strip() : trimmed;
    }
    boolean clearLabels() {
        if (!hasLabels()) return false;
        Arrays.fill(labels, null);
        return true;
    }

    private static boolean connects(net.minecraft.world.level.Level level, BlockPos conduit, Direction side) {
        return level.isLoaded(conduit) && level.getBlockEntity(conduit) instanceof CopperlineConduitEntity c
            && c.supportsDomain(ConduitDomain.REDSTONE) && !c.isSideClosed(side.getOpposite());
    }

    /** At startup the first previous-frame link mask is empty. Check the loaded neighbor directly. */
    boolean connectedNow(Face face) {
        var side = face.toWorld(station.front());
        var level = station.getLevel();
        return level != null && connects(level, pos().relative(side), side);
    }

    /** Runs every server tick for a placed station: writers drive, then each face reads its network. */
    void tick(ServerLevel level) {
        if (station.isRemoved() || station.portable()) { rest(); return; }
        int driving = 0;
        if (writers.isEmpty()) Arrays.fill(driven, (byte) 0);
        else for (int i = 0; i < ENDPOINTS; i++) {
            int v = 0;
            for (var writer : writers) v = Math.max(v, Math.clamp(writer.level(face(i), i & 15), 0, 15));
            driven[i] = (byte) v;
            if (v > 0) driving |= 1 << i / CHANNELS;
        }
        drivingFaces = driving;
        for (var face : ALL) sample(level, face);
    }

    /** A demand-driven consumer may need its input before its own block ticker has run this tick. */
    void sample(ServerLevel level, Face face) {
        var side = face.toWorld(station.front());
        var conduit = pos().relative(side);
        int base = face.ordinal() * CHANNELS;
        if (connects(level, conduit, side)) {
            linked |= 1 << face.ordinal();
            ConduitRedstone.observe(level, conduit, pos(), drives(face), observed, base);
        } else {
            linked &= ~(1 << face.ordinal());
            Arrays.fill(observed, base, base + CHANNELS, (byte) 0);
        }
    }

    /** An inert or removed station drives and sees nothing. */
    private void rest() {
        Arrays.fill(driven, (byte) 0);
        Arrays.fill(observed, (byte) 0);
        linked = drivingFaces = 0;
    }

    void save(CompoundTag tag) {
        if (!hasLabels()) return;
        var t = new CompoundTag();
        for (int i = 0; i < ENDPOINTS; i++) if (labels[i] != null) t.putString(face(i).key() + "." + (i & 15), labels[i]);
        tag.put("StationChannelLabels", t);
    }
    void load(CompoundTag tag) {
        rest();
        Arrays.fill(labels, null);
        var t = tag.getCompound("StationChannelLabels");
        for (int i = 0; i < ENDPOINTS; i++) labels[i] = clean(t.getString(face(i).key() + "." + (i & 15)));
    }

    /** The menu's view: links, levels by endpoint and labels. */
    CompoundTag view() {
        var tag = new CompoundTag();
        tag.putInt("Links", linked);
        tag.putByteArray("Observed", observed.clone());
        tag.putByteArray("Driven", driven.clone());
        var names = new CompoundTag();
        for (int i = 0; i < ENDPOINTS; i++) if (labels[i] != null) names.putString(Integer.toString(i), labels[i]);
        tag.put("Labels", names);
        return tag;
    }
}
