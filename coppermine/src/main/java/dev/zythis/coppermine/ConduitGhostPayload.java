package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A sample dragged from JEI onto a conduit filter slot: an item, or a fluid on the fluid tab. */
public record ConduitGhostPayload(BlockPos pos, int menuId, int face, int tab, int target, int rule, int filterSide,
                                  int slot, ItemStack item, FluidStack fluid) implements CustomPacketPayload {
    public static final Type<ConduitGhostPayload> TYPE = new Type<>(Copperline.id("conduit_ghost"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ConduitGhostPayload> CODEC = StreamCodec.of(
            (b, p) -> {
                b.writeBlockPos(p.pos);
                b.writeVarInt(p.menuId);
                b.writeByte(p.face);
                b.writeByte(p.tab);
                b.writeByte(p.target);
                b.writeByte(p.rule);
                b.writeByte(p.filterSide);
                b.writeVarInt(p.slot);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(b, p.item);
                FluidStack.OPTIONAL_STREAM_CODEC.encode(b, p.fluid);
            },
            b -> new ConduitGhostPayload(b.readBlockPos(), b.readVarInt(), b.readByte(), b.readByte(), b.readByte(),
                    b.readByte(), b.readByte(), b.readVarInt(), ItemStack.OPTIONAL_STREAM_CODEC.decode(b), FluidStack.OPTIONAL_STREAM_CODEC.decode(b)));

    public static ConduitGhostPayload forMenu(ConduitMenu menu, int slot, ItemStack item, FluidStack fluid) {
        return new ConduitGhostPayload(menu.pos, menu.containerId, menu.face, menu.tab, menu.blockFace, menu.rule,
                menu.filterSide, slot, item, fluid);
    }

    boolean apply(ServerPlayer player) {
        if (!(player.containerMenu instanceof ConduitMenu m) || m.containerId != menuId || !m.pos.equals(pos)
                || m.face != face || m.tab != tab || m.blockFace != target || m.rule != rule || m.filterSide != filterSide
                || !m.editable(player) || !m.setGhost(slot, item, fluid)) return false;
        m.selected = (slot + 1) % ConduitFilter.SIZE;
        m.broadcastChanges();
        return true;
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(ConduitGhostPayload p, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (ctx.player() instanceof ServerPlayer sp) p.apply(sp);
        });
    }
}
