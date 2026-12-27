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

/** Server feedback for a click in an open station menu (#534, #483). The client shows it beside the pointer. */
public record StationNotice(int menuId, Kind kind) implements CustomPacketPayload {
    public enum Kind {
        BELT_FULL("belt_full", "No room left in your belt for this."),
        NOT_STORABLE("not_storable", "This can't be stored in a belt."),
        CURSOR_FULL("cursor_full", "Put down what you're carrying before taking off the belt."),
        WORN_OPEN("worn_open", "This belt is open. Click it with an empty cursor to take it off."),
        HELD_OPEN("held_open", "This belt is open, so it stays here until you close it."),
        MOVE_CHANGED("move_changed", "The worn belt or inventory changed. Check it and try again."),
        MOVE_NO_STORAGE("move_no_storage", "Wear a Work Belt with storage to move your inventory."),
        MOVE_EMPTY("move_empty", "Your main inventory is empty."),
        MOVE_INELIGIBLE("move_ineligible", "None of these items can move to the worn belt in bulk."),
        MOVE_PARTIAL("move_partial", "Partly moved to the worn belt. The rest stayed in your inventory."),
        MOVE_DONE("move_done", "Moved your inventory to the worn belt."),
        TANK_NOT_EMPTY("tank_not_empty", "Use an empty Copper Fluid Tank."),
        TANK_MODULE("tank_module", "Fit a Toolmaking Module first."),
        TANK_FULL("tank_full", "All Copper Fluid Tank sockets are filled.");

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
