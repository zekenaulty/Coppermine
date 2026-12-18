package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Exact counts for one viewer (#250): a workbench's drawer cells, or with belt set the worn belt's groups in the
 * station inventory panel. Only what changed, or everything when the menu resends its whole state. These counts used
 * to ride on two data slots per possible cell or group.
 */
public record DrawerCountsPayload(int menuId, boolean belt, int[] ordinals, int[] counts) implements CustomPacketPayload {
    public static final Type<DrawerCountsPayload> TYPE = new Type<>(Copperline.id("drawer_counts"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DrawerCountsPayload> CODEC = StreamCodec.of(
        (buf, m) -> { buf.writeVarInt(m.menuId); buf.writeBoolean(m.belt); buf.writeVarIntArray(m.ordinals); buf.writeVarIntArray(m.counts); },
        buf -> new DrawerCountsPayload(buf.readVarInt(), buf.readBoolean(), buf.readVarIntArray(ProjectTableMenu.MAX_DRAWER),
            buf.readVarIntArray(ProjectTableMenu.MAX_DRAWER)));

    @Override public Type<DrawerCountsPayload> type() { return TYPE; }

    public static void handle(DrawerCountsPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            var open = ctx.player().containerMenu;
            if (open == null || open.containerId != m.menuId) return;
            if (m.belt) {
                if (open instanceof StationPlayerMenu station && station.playerInventory() != null)
                    station.playerInventory().readCounts(m.ordinals, m.counts);
            } else if (open instanceof ProjectTableMenu menu) menu.readCounts(m.ordinals, m.counts);
        });
    }
}
