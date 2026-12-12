package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Sets a garden ghost slot from the client (a JEI drag or a click with a carried item): a pot's locked plant
 * (slot 0), or a Gardener's crop (slot 0) or sapling (slot 1). An empty stack clears it.
 */
public record GardenGhostPayload(BlockPos pos,int slot,ItemStack stack) implements CustomPacketPayload {
    public static final Type<GardenGhostPayload> TYPE=new Type<>(Copperline.id("garden_ghost"));
    public static final StreamCodec<RegistryFriendlyByteBuf,GardenGhostPayload> CODEC=StreamCodec.of(
        (buf,m)->{buf.writeBlockPos(m.pos);buf.writeVarInt(m.slot);ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,m.stack);},
        buf->new GardenGhostPayload(buf.readBlockPos(),buf.readVarInt(),ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void handle(GardenGhostPayload m,IPayloadContext ctx){
        ctx.enqueueWork(()->{
            if(!(ctx.player() instanceof ServerPlayer sp))return;
            var level=sp.serverLevel();
            if(!level.hasChunkAt(m.pos())||!sp.canInteractWithBlock(m.pos(),4)||!IntegrationContent.mayModify(sp,m.pos(),InteractionHand.MAIN_HAND))return;
            var stack=m.stack().isEmpty()?ItemStack.EMPTY:m.stack().copyWithCount(1);
            if(level.getBlockEntity(m.pos()) instanceof GardenPotEntity pot&&m.slot()==0)pot.setLock(stack);
            else if(level.getBlockEntity(m.pos()) instanceof GardenerGolemEntity g)g.choose(m.slot()==1,stack);
        });
    }
}
