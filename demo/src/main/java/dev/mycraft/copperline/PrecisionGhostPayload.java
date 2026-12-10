package dev.mycraft.copperline;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;
public record PrecisionGhostPayload(BlockPos pos,int slot,ItemStack stack) implements CustomPacketPayload {
    public static final Type<PrecisionGhostPayload> TYPE=new Type<>(Copperline.id("precision_ghost"));
    public static final StreamCodec<RegistryFriendlyByteBuf,PrecisionGhostPayload> CODEC=StreamCodec.of(
        (b,p)->{b.writeBlockPos(p.pos);b.writeVarInt(p.slot);ItemStack.OPTIONAL_STREAM_CODEC.encode(b,p.stack);},
        b->new PrecisionGhostPayload(b.readBlockPos(),b.readVarInt(),ItemStack.OPTIONAL_STREAM_CODEC.decode(b)));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void handle(PrecisionGhostPayload p,IPayloadContext ctx){
        ctx.enqueueWork(()->{
            if(ctx.player() instanceof ServerPlayer sp&&sp.containerMenu instanceof PrecisionMenu m&&m.pos.equals(p.pos)&&m.editable(sp)&&p.slot>=0&&p.slot<9){
                m.extractor.policy.ghosts[p.slot]=p.stack.isEmpty()?ItemStack.EMPTY:p.stack.copyWithCount(Math.clamp(p.stack.getCount(),1,64));
                m.extractor.changed();m.broadcastChanges();
            }
        });
    }
}
