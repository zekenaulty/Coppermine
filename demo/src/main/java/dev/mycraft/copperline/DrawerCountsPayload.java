package dev.mycraft.copperline;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Exact drawer counts for one workbench viewer (#250): the installed cells whose count changed, or every installed
 * cell when the menu resends its whole state. Counts used to ride on two data slots per possible cell.
 */
public record DrawerCountsPayload(int menuId, int[] ordinals, int[] counts) implements CustomPacketPayload {
    public static final Type<DrawerCountsPayload> TYPE = new Type<>(Copperline.id("drawer_counts"));
    public static final StreamCodec<RegistryFriendlyByteBuf, DrawerCountsPayload> CODEC = StreamCodec.of(
        (buf, m) -> { buf.writeVarInt(m.menuId); buf.writeVarIntArray(m.ordinals); buf.writeVarIntArray(m.counts); },
        buf -> new DrawerCountsPayload(buf.readVarInt(), buf.readVarIntArray(ProjectTableMenu.MAX_DRAWER),
            buf.readVarIntArray(ProjectTableMenu.MAX_DRAWER)));

    @Override public Type<DrawerCountsPayload> type() { return TYPE; }

    public static void handle(DrawerCountsPayload m, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player().containerMenu instanceof ProjectTableMenu menu && menu.containerId == m.menuId)
                menu.readCounts(m.ordinals, m.counts);
        });
    }
}
