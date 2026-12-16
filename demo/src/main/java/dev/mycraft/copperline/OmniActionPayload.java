package dev.mycraft.copperline;

import java.util.UUID;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Intent only. The server rechecks held identity, current belt access and any required fitting. */
public record OmniActionPayload(UUID toolId, int action, int value, int xpFloor, int xpAllowance, int materialReserve)
        implements CustomPacketPayload {
    public static final int SELECT_MODE = 0, OPEN_BELT = 1, LINK_BELT = 2, MAINTENANCE = 3, GOLEM_LINK = 4;
    public static final Type<OmniActionPayload> TYPE = new Type<>(Copperline.id("omni_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OmniActionPayload> CODEC = StreamCodec.of(
        (buffer, packet) -> {
            buffer.writeUUID(packet.toolId); buffer.writeVarInt(packet.action); buffer.writeVarInt(packet.value);
            buffer.writeVarInt(packet.xpFloor); buffer.writeVarInt(packet.xpAllowance); buffer.writeVarInt(packet.materialReserve);
        }, buffer -> new OmniActionPayload(buffer.readUUID(), buffer.readVarInt(), buffer.readVarInt(),
            buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt()));

    @Override public Type<OmniActionPayload> type() { return TYPE; }

    public static OmniActionPayload select(UUID id, OmniTool.Mode mode) {
        return new OmniActionPayload(id, SELECT_MODE, mode.ordinal(), 0, 0, 0);
    }

    public static OmniActionPayload utility(UUID id, int action) {
        return new OmniActionPayload(id, action, 0, 0, 0, 0);
    }

    public static OmniActionPayload golemLink(UUID id, boolean shift) {
        return new OmniActionPayload(id, GOLEM_LINK, shift ? 1 : 0, 0, 0, 0);
    }

    public static void handle(OmniActionPayload packet, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) packet.apply(player);
        });
    }

    public boolean apply(ServerPlayer player) {
        var tool = player.getMainHandItem();
        if (!player.isAlive() || player.isSpectator() || player.containerMenu != player.inventoryMenu
                || !OmniTool.is(tool) || !toolId.equals(OmniTool.id(tool))) return false;
        boolean changed;
        switch (action) {
            case SELECT_MODE -> {
                if (value < 0 || value >= OmniTool.Mode.values().length) return false;
                var mode = OmniTool.Mode.values()[value];
                if (!OmniTool.modeAvailable(tool, mode)) return false;
                if (mode == OmniTool.Mode.SMART) tool.remove(ToolmakingContent.OMNI_MODE.get());
                else tool.set(ToolmakingContent.OMNI_MODE.get(), mode);
                player.displayClientMessage(Component.translatable("message.mycraft.omni_tool.mode",
                    Component.translatable("omni.mycraft.mode." + mode.getSerializedName())), true);
                player.level().playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_CHAIN.value(),
                    SoundSource.PLAYERS, .5f, 1.6f);
                changed = true;
            }
            case OPEN_BELT -> { return BeltContent.openForOmni(player, tool); }
            case LINK_BELT -> { return BeltContent.linkEquipped(player, tool); }
            case MAINTENANCE -> {
                if (value < 0 || value >= OmniMaintenance.Mode.values().length || xpAllowance < -1) return false;
                // The maintenance service preserves the live remainder and its authorized payer for -1.
                // An explicitly edited allowance authorizes only the player who saved this intent.
                changed = OmniMaintenance.configure(player, tool, OmniMaintenance.Mode.values()[value],
                    xpFloor, xpAllowance, materialReserve);
                if (changed) player.displayClientMessage(Component.translatable("message.mycraft.omni_tool.maintenance_saved"), true);
            }
            case GOLEM_LINK -> { changed = GolemLink.trigger(player, tool, value != 0); }
            default -> { return false; }
        }
        if (changed) {
            player.getInventory().setChanged();
            player.inventoryMenu.broadcastChanges();
        }
        return changed;
    }
}
