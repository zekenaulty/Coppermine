package dev.zythis.coppermine;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import dev.ftb.mods.ftbchunks.api.FTBChunksAPI;
import dev.ftb.mods.ftbchunks.api.Protection;
import java.util.Objects;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A short-lived hint for an explicit main-hand turn. Never consulted by Use. */
public final class WrenchPermission {
    private WrenchPermission() {}

    public record Ask(long serial, ResourceLocation dimension, BlockPos pos, Direction face,
                      int slot, UUID tool, OmniTool.Mode mode, boolean ctrl) implements CustomPacketPayload {
        static final Type<Ask> TYPE = new Type<>(Copperline.id("wrench_permission"));
        static final StreamCodec<RegistryFriendlyByteBuf, Ask> CODEC = StreamCodec.of((b, q) -> {
            b.writeLong(q.serial);
            b.writeResourceLocation(q.dimension);
            b.writeBlockPos(q.pos);
            b.writeEnum(q.face);
            b.writeByte(q.slot);
            b.writeNullable(q.tool, (buf, id) -> buf.writeUUID(id));
            b.writeEnum(q.mode);
            b.writeBoolean(q.ctrl);
        }, b -> new Ask(b.readLong(), b.readResourceLocation(), b.readBlockPos(), b.readEnum(Direction.class),
            b.readByte(), b.readNullable(buf -> buf.readUUID()), b.readEnum(OmniTool.Mode.class), b.readBoolean()));
        @Override public Type<Ask> type() { return TYPE; }
    }

    public record Reply(long serial, boolean allowed) implements CustomPacketPayload {
        static final Type<Reply> TYPE = new Type<>(Copperline.id("wrench_permission_reply"));
        static final StreamCodec<RegistryFriendlyByteBuf, Reply> CODEC = StreamCodec.of(
            (b, r) -> b.writeLong(r.serial).writeBoolean(r.allowed), b -> new Reply(b.readLong(), b.readBoolean()));
        @Override public Type<Reply> type() { return TYPE; }
    }

    // Payload handlers run on the game thread. Bound work even if a client ignores the send interval.
    private static final WeakHashMap<ServerPlayer, Integer> LAST = new WeakHashMap<>();

    static void handle(Ask ask, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player)) return;
        var reply = answer(player, ask, player.server.getTickCount());
        if (reply != null) context.reply(reply);
    }

    static Reply answer(ServerPlayer player, Ask ask, int serverTick) {
        var last = LAST.get(player);
        if (last != null && serverTick - last < 2) return null;
        LAST.put(player, serverTick);
        var level = player.serverLevel();
        var tool = player.getMainHandItem();
        var pos = ask.pos;
        if (!player.isAlive() || player.isSpectator() || player.isShiftKeyDown()
                || !OmniTool.usable(tool) || player.getInventory().selected != ask.slot
                || !Objects.equals(OmniTool.id(tool), ask.tool) || OmniTool.mode(tool) != ask.mode
                || OmniWrench.ctrlDown(player) != ask.ctrl || (!ask.ctrl && ask.mode != OmniTool.Mode.WRENCH)
                || !level.dimension().location().equals(ask.dimension) || !level.isLoaded(pos)
                || !player.canInteractWithBlock(pos, 0)) return null;
        if (!(player.pick(player.blockInteractionRange(), 1, false) instanceof BlockHitResult hit)
                || hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(pos)
                || hit.getDirection() != ask.face) return null;
        var state = level.getBlockState(pos);
        var block = state.getBlock();
        if (block instanceof CopperlineConduitBlock
                || block instanceof IWrenchable && !OmniTool.has(tool, OmniTool.Function.ENGINEERING)
                    && !OmniWrench.earlyRotation(state, level, pos)
                || !FTBChunksAPI.api().isManagerLoaded()) return null;

        // An Omni-Tool is not a BlockItem. FTB's right-click event only checks block interaction here.
        boolean allowed = !HubContent.guarded(player, level) && level.mayInteract(player, pos)
            && player.mayUseItemAt(pos, ask.face, tool)
            && IntegrationContent.previewClaim(player, pos, InteractionHand.MAIN_HAND, Protection.INTERACT_BLOCK);
        return new Reply(ask.serial, allowed);
    }
}
