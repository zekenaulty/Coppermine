package dev.mycraft.copperline;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client-to-server payload allowing JEI ghost-ingredient drag-and-drop onto the Mechanical Assembly Golem's
 * ghost target slot (as well as explicit recipe variant selection) without requiring an item sample in hand.
 */
public record SelectGolemTargetPayload(
        int containerId,
        BlockPos pos,
        ItemStack target,
        Optional<ResourceLocation> recipeId
) implements CustomPacketPayload {
    public static final Type<SelectGolemTargetPayload> TYPE =
            new Type<>(Copperline.id("select_golem_target"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SelectGolemTargetPayload> STREAM_CODEC =
            StreamCodec.of(SelectGolemTargetPayload::encode, SelectGolemTargetPayload::decode);

    private static void encode(RegistryFriendlyByteBuf buf, SelectGolemTargetPayload msg) {
        buf.writeVarInt(msg.containerId);
        buf.writeBlockPos(msg.pos);
        ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, msg.target);
        buf.writeBoolean(msg.recipeId.isPresent());
        msg.recipeId.ifPresent(buf::writeResourceLocation);
    }

    private static SelectGolemTargetPayload decode(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        BlockPos pos = buf.readBlockPos();
        ItemStack target = ItemStack.OPTIONAL_STREAM_CODEC.decode(buf);
        Optional<ResourceLocation> recipeId = buf.readBoolean()
                ? Optional.of(buf.readResourceLocation())
                : Optional.empty();
        return new SelectGolemTargetPayload(containerId, pos, target, recipeId);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(SelectGolemTargetPayload msg, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sp) || sp.containerMenu.containerId != msg.containerId()) return;
            if(sp.containerMenu instanceof WorkerProductionMenu menu){
                if(menu.pos.equals(msg.pos()))menu.selectTarget(sp,msg.target(),msg.recipeId().orElse(null));
                return;
            }
            if(sp.containerMenu instanceof DockedWorkerMenu menu&&menu.mounted()){
                if(!menu.validDock(sp)||!menu.subject().getBlockPos().equals(msg.pos()))return;
                var target=msg.target().isEmpty()?ItemStack.EMPTY:msg.target().getItem().getDefaultInstance();
                var id=msg.recipeId().orElse(null);
                if(menu.subject() instanceof ProcessGolemEntity w&&w.editable(sp)){
                    w.selectPlayerPolicy(target);w.commission(sp);w.select(target,id);
                }else if(menu.subject() instanceof ArtisanGolemEntity w&&w.editable(sp)){
                    w.selectPlayerPolicy(target);w.commission(sp);w.select(target,id);
                }else if(menu.subject() instanceof AssemblyGolemEntity w)w.applyPlayerTargetSelection(sp,target,id);
                return;
            }
            var level = sp.serverLevel();
            if (!sp.canInteractWithBlock(msg.pos(), 0)
                    || !level.hasChunkAt(msg.pos())
                    || !IntegrationContent.mayModify(sp, msg.pos(), InteractionHand.MAIN_HAND)) {
                return;
            }
            if(sp.containerMenu instanceof GolemMobilityMenu open&&open.pos.equals(msg.pos())&&open.stillValid(sp)&&open.worker()!=null){open.worker().mobility.sample(msg.target());return;}
            if(level.getBlockEntity(msg.pos()) instanceof ProcessGolemEntity process && process.editable(sp)){process.selectPlayerPolicy(msg.target());process.commission(sp);process.select(msg.target(),msg.recipeId().orElse(null));return;}
            if(level.getBlockEntity(msg.pos()) instanceof ArtisanGolemEntity artisan && artisan.editable(sp)){artisan.selectPlayerPolicy(msg.target());artisan.commission(sp);artisan.select(msg.target(),msg.recipeId().orElse(null));return;}
            if (level.getBlockEntity(msg.pos()) instanceof AssemblyGolemEntity golem &&
                    sp.containerMenu instanceof AssemblyGolemMenu open && open.golem()==golem && open.stillValid(sp)) {
                golem.applyPlayerTargetSelection(sp, msg.target(), msg.recipeId().orElse(null));
                if (sp.containerMenu instanceof AssemblyGolemMenu menu) {
                    menu.broadcastChanges();
                }
            }
        });
    }
}
