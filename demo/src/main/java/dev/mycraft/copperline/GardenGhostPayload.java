package dev.mycraft.copperline;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Sets or clears the requested plant in the player's open pot. */
public record GardenGhostPayload(int containerId,BlockPos pos,int slot,ItemStack stack) implements CustomPacketPayload {
    public static final Type<GardenGhostPayload> TYPE=new Type<>(Copperline.id("garden_ghost"));
    public static final StreamCodec<RegistryFriendlyByteBuf,GardenGhostPayload> CODEC=StreamCodec.of(
        (buf,m)->{buf.writeVarInt(m.containerId);buf.writeBlockPos(m.pos);buf.writeVarInt(m.slot);ItemStack.OPTIONAL_STREAM_CODEC.encode(buf,m.stack);},
        buf->new GardenGhostPayload(buf.readVarInt(),buf.readBlockPos(),buf.readVarInt(),ItemStack.OPTIONAL_STREAM_CODEC.decode(buf)));
    @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
    public static void handle(GardenGhostPayload m,IPayloadContext ctx){
        ctx.enqueueWork(()->{
            if (!(ctx.player() instanceof ServerPlayer player) || m.slot() != 0
                    || !(player.containerMenu instanceof GardenPotMenu menu) || menu.containerId!=m.containerId() || !menu.pos().equals(m.pos())
                    || !menu.stillValid(player) || !menu.mounted()&&(player.serverLevel().getBlockEntity(m.pos()) != menu.pot()
                    || !IntegrationContent.mayModify(player, m.pos(), InteractionHand.MAIN_HAND))) return;
            menu.requestPlant(m.stack());
        });
    }
}
