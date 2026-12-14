package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A sample dragged from JEI onto a conduit filter slot: an item, or a fluid on the fluid tab. */
public record ConduitGhostPayload(BlockPos pos, int slot, ItemStack item, FluidStack fluid) implements CustomPacketPayload {
    public static final Type<ConduitGhostPayload> TYPE = new Type<>(Copperline.id("conduit_ghost"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ConduitGhostPayload> CODEC = StreamCodec.of(
            (b, p) -> {
                b.writeBlockPos(p.pos);
                b.writeVarInt(p.slot);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.item);
                FluidStack.OPTIONAL_STREAM_CODEC.encode(b, p.fluid);
            },
            b -> new ConduitGhostPayload(b.readBlockPos(), b.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), FluidStack.OPTIONAL_STREAM_CODEC.decode(b)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ConduitGhostPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp && sp.containerMenu instanceof ConduitMenu m && m.pos.equals(p.pos) && m.editable(sp)
                    && m.setGhost(p.slot, p.item, p.fluid)) {
                m.selected = (p.slot + 1) % ConduitFilter.SIZE;
                m.broadcastChanges();
            }
        });
    }
}
