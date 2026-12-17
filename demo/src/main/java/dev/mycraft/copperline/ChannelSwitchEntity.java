package dev.mycraft.copperline;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Sixteen sockets. Each installed switch keeps a dye channel and an on/off position. On a Channel Button the
 * same sockets hold momentary buttons: a press stays on for {@link #PULSE} ticks and then releases by itself.
 */
public final class ChannelSwitchEntity extends BlockEntity {
    public static final int SOCKETS = 16, ALL = 0xffff;
    /** As long as a stone button holds its signal. */
    public static final int PULSE = 20;

    /** Item form: which sockets hold switches, which are on, and every socket's channel. */
    public record Panel(int installed, int on, List<Integer> channels) {
        public static final Panel SINGLE = new Panel(1, 0, List.of());
        public static final Codec<Panel> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, ALL).fieldOf("installed").forGetter(Panel::installed),
                Codec.intRange(0, ALL).optionalFieldOf("on", 0).forGetter(Panel::on),
                Codec.intRange(0, 15).listOf(0, SOCKETS).optionalFieldOf("channels", List.of()).forGetter(Panel::channels))
                .apply(i, Panel::new));
        public static final StreamCodec<ByteBuf, Panel> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Panel::installed, ByteBufCodecs.VAR_INT, Panel::on,
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(SOCKETS)), Panel::channels, Panel::new);

        public int count() { return Integer.bitCount(installed & ALL); }
        public int channel(int socket) { return socket < channels.size() ? channels.get(socket) & 15 : 0; }
    }

    private int installed = 1, on;
    private final byte[] channels = new byte[SOCKETS];
    private final long[] releaseAt = new long[SOCKETS];

    public ChannelSwitchEntity(BlockPos pos, BlockState state) {
        super(LightingContent.SWITCH_ENTITY.get(), pos, state);
    }

    public boolean installed(int socket) { return socket >= 0 && socket < SOCKETS && (installed >> socket & 1) != 0; }
    public boolean isOn(int socket) { return installed(socket) && (on >> socket & 1) != 0; }
    public int channel(int socket) { return channels[socket]; }
    public int count() { return Integer.bitCount(installed); }
    public boolean momentary() { return getBlockState().getBlock() instanceof ChannelSwitchBlock block && block.momentary; }
    /** The only socket of a single switch, drawn and clicked as one large lever. */
    public int single() { return count() == 1 ? Integer.numberOfTrailingZeros(installed) : -1; }

    /** Duplicate channels on one panel combine like any other conduit inputs: the strongest wins. */
    public int level(int channel) {
        int live = installed & on;
        for (int s = 0; s < SOCKETS; s++) if ((live >> s & 1) != 0 && channels[s] == channel) return 15;
        return 0;
    }

    public int strongest() { return (installed & on) != 0 ? 15 : 0; }
    public int pressed() { return Integer.bitCount(installed & on); }

    public int firstFree() {
        int free = ~installed & ALL;
        return free == 0 ? -1 : Integer.numberOfTrailingZeros(free);
    }

    /** The first dye not yet on this panel, so a new switch starts on a channel of its own. */
    public int unusedChannel() {
        int used = 0;
        for (int s = 0; s < SOCKETS; s++) if (installed(s)) used |= 1 << channels[s];
        int free = ~used & ALL;
        return free == 0 ? 0 : Integer.numberOfTrailingZeros(free);
    }

    /** Starts a button's pulse. A button that is already down ignores the press, as a vanilla button does. */
    public boolean press(int socket, long now) {
        if (!installed(socket) || isOn(socket)) return false;
        on |= 1 << socket;
        releaseAt[socket] = now + PULSE;
        changed(true);
        return true;
    }

    /** Releases every button whose pulse has ended. Returns the next release time, or -1 when none is down. */
    public long release(long now) {
        long next = -1;
        int ended = 0;
        for (int s = 0; s < SOCKETS; s++) {
            if (!isOn(s)) continue;
            if (releaseAt[s] <= now) ended |= 1 << s;
            else if (next < 0 || releaseAt[s] < next) next = releaseAt[s];
        }
        if (ended != 0) {
            on &= ~ended;
            changed(true);
        }
        return next;
    }

    @Override public void onLoad() {
        super.onLoad();
        // Game time ran on while the chunk was away; an expired pulse releases on the next tick.
        if (level instanceof net.minecraft.server.level.ServerLevel server && momentary() && on != 0) {
            long next = -1;
            for (int s = 0; s < SOCKETS; s++) if (isOn(s) && (next < 0 || releaseAt[s] < next)) next = releaseAt[s];
            server.scheduleTick(worldPosition, getBlockState().getBlock(), (int) Math.clamp(next - server.getGameTime(), 1, PULSE));
        }
    }

    public void toggle(int socket) {
        if (!installed(socket)) return;
        on ^= 1 << socket;
        changed(true);
    }

    public void setChannel(int socket, int channel) {
        if (!installed(socket) || channels[socket] == channel) return;
        channels[socket] = (byte) (channel & 15);
        changed(isOn(socket));
    }

    /** A button always arrives released; only a press starts its pulse. */
    public void install(int socket, int channel, boolean lit) {
        if (socket < 0 || installed(socket)) return;
        lit &= !momentary();
        installed |= 1 << socket;
        channels[socket] = (byte) (channel & 15);
        on = lit ? on | 1 << socket : on & ~(1 << socket);
        changed(lit);
    }

    /** The removed switch as a one-switch panel, keeping its channel and position. */
    public Panel remove(int socket) {
        if (!installed(socket) || count() == 1) return null;
        var taken = new Panel(1, isOn(socket) && !momentary() ? 1 : 0, List.of((int) channels[socket]));
        boolean wasOn = isOn(socket);
        installed &= ~(1 << socket);
        on &= ~(1 << socket);
        channels[socket] = 0;
        changed(wasOn);
        return taken;
    }

    public Panel panel() {
        var list = new ArrayList<Integer>(SOCKETS);
        for (byte c : channels) list.add((int) c);
        return new Panel(installed, on & installed, List.copyOf(list));
    }

    /** The item form. Buttons always travel released. */
    public Panel stored() {
        var live = panel();
        return momentary() ? new Panel(live.installed(), 0, live.channels()) : live;
    }

    public void apply(Panel panel) {
        installed = panel.installed() & ALL;
        if (installed == 0) installed = 1;
        on = momentary() ? 0 : panel.on() & installed;
        for (int s = 0; s < SOCKETS; s++) channels[s] = (byte) panel.channel(s);
    }

    private void changed(boolean signal) {
        setChanged();
        if (level == null || level.isClientSide) return;
        var state = getBlockState();
        level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        if (signal) level.updateNeighborsAt(worldPosition, state.getBlock());
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Installed", installed);
        tag.putInt("On", on);
        tag.putByteArray("Channels", channels.clone());
        if (momentary() && on != 0) tag.putLongArray("ReleaseAt", releaseAt.clone());
    }

    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        installed = tag.contains("Installed") ? tag.getInt("Installed") & ALL : 1;
        if (installed == 0) installed = 1;
        on = tag.getInt("On") & installed;
        var stored = tag.getByteArray("Channels");
        for (int s = 0; s < SOCKETS; s++) channels[s] = (byte) (s < stored.length ? stored[s] & 15 : 0);
        var release = tag.getLongArray("ReleaseAt");
        for (int s = 0; s < SOCKETS; s++) releaseAt[s] = s < release.length ? release[s] : 0;
    }

    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        // A plain white switch that is off drops as a fresh one and still stacks.
        var item = stored();
        boolean plain = installed == 1 && item.on() == 0 && channels[0] == 0;
        if (!plain) builder.set(LightingContent.SWITCH_PANEL.get(), item);
    }

    @Override protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        var panel = input.get(LightingContent.SWITCH_PANEL.get());
        if (panel != null) apply(panel);
    }

    @Override public void removeComponentsFromTag(CompoundTag tag) {
        super.removeComponentsFromTag(tag);
        tag.remove("Installed");
        tag.remove("On");
        tag.remove("Channels");
        tag.remove("ReleaseAt");
    }

    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveWithoutMetadata(registries);
    }

    @Override public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    public static DyeColor color(int channel) {
        return DyeColor.byId(channel & 15);
    }
}
