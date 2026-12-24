package dev.zythis.coppermine;

import java.util.function.BiConsumer;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Why the server refused a click in an open station menu (#534). The client shows it beside the pointer. */
public record StationNotice(int menuId, Kind kind) implements CustomPacketPayload {
    public enum Kind {
        BELT_FULL("belt_full", "No room left in your belt for this."),
        NOT_STORABLE("not_storable", "This can't be stored in a belt."),
        SWAP_BELT("swap_belt", "Take off the worn belt with an empty cursor first, then put this one on."),
        CURSOR_FULL("cursor_full", "Put down what you're carrying before taking off the belt."),
        WORN_OPEN("worn_open", "This belt is open. Click it with an empty cursor to take it off."),
        HELD_OPEN("held_open", "This belt is open, so it stays here until you close it.");

        private final String key, fallback;
        Kind(String key, String fallback) { this.key = key; this.fallback = fallback; }
        public Component text() { return Component.translatableWithFallback("gui.coppermine.notice." + key, fallback); }
    }

    public static final Type<StationNotice> TYPE = new Type<>(Copperline.id("station_notice"));
    public static final StreamCodec<RegistryFriendlyByteBuf, StationNotice> CODEC = StreamCodec.of(
        (buf, m) -> { buf.writeVarInt(m.menuId); buf.writeEnum(m.kind); },
        buf -> new StationNotice(buf.readVarInt(), buf.readEnum(Kind.class)));

    /** Client hook, set by the notice renderer. */
    public static BiConsumer<Integer, Kind> show = (menu, kind) -> {};
    /** Test hook: what a player was told. */
    static BiConsumer<ServerPlayer, Kind> sink;

    @Override public Type<StationNotice> type() { return TYPE; }

    public static void handle(StationNotice m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player().containerMenu.containerId == m.menuId) show.accept(m.menuId, m.kind);
        });
    }

    /** Menus also predict clicks on the client; only the server's own refusal is reported. */
    static void send(Player player, Kind kind) {
        if (!(player instanceof ServerPlayer server)) return;
        if (sink != null) sink.accept(server, kind);
        // Players without a live connection, such as those in GameTests, have nowhere to show it.
        if (server.connection != null && server.connection.getConnection().channel() != null)
            PacketDistributor.sendToPlayer(server, new StationNotice(server.containerMenu.containerId, kind));
    }

    /** Explain whatever part of a stack a belt left behind. Nothing left needs no explanation. */
    static void leftOver(Player player, ItemStack left) {
        if (!left.isEmpty()) send(player, BeltContent.canStore(player, left) ? Kind.BELT_FULL : Kind.NOT_STORABLE);
    }
}
