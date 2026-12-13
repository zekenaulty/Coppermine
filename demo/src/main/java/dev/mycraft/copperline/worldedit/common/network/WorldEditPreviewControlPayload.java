package dev.mycraft.copperline.worldedit.common.network;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record WorldEditPreviewControlPayload(Action action, Axis axis, int amount) implements CustomPacketPayload {
    public static final Type<WorldEditPreviewControlPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, "worldedit_preview_control"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorldEditPreviewControlPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public WorldEditPreviewControlPayload decode(RegistryFriendlyByteBuf buf) {
                    int actionId = buf.readByte();
                    int axisId = buf.readByte();
                    int amount = buf.readVarInt();
                    Action action = Action.fromId(actionId);
                    Axis axis = Axis.fromId(axisId);
                    return new WorldEditPreviewControlPayload(action, axis, amount);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, WorldEditPreviewControlPayload value) {
                    buf.writeByte(value.action().id());
                    buf.writeByte(value.axis() == null ? -1 : value.axis().id());
                    buf.writeVarInt(value.amount());
                }
            };

    public static WorldEditPreviewControlPayload nudge(Axis axis, int amount) {
        return new WorldEditPreviewControlPayload(Action.NUDGE, axis, amount);
    }

    public static WorldEditPreviewControlPayload rotate(Axis axis, int direction) {
        return new WorldEditPreviewControlPayload(Action.ROTATE, axis, direction);
    }

    public static WorldEditPreviewControlPayload confirm() {
        return new WorldEditPreviewControlPayload(Action.CONFIRM, null, 0);
    }

    public static WorldEditPreviewControlPayload cancel() {
        return new WorldEditPreviewControlPayload(Action.CANCEL, null, 0);
    }

    @Override
    public Type<WorldEditPreviewControlPayload> type() {
        return TYPE;
    }

    public enum Action {
        NUDGE(0),
        ROTATE(1),
        CONFIRM(2),
        CANCEL(3);

        private final int id;

        Action(int id) {
            this.id = id;
        }

        public int id() {
            return id;
        }

        public static Action fromId(int id) {
            for (Action action : values()) {
                if (action.id == id) {
                    return action;
                }
            }
            return CANCEL;
        }
    }

    public enum Axis {
        X(0),
        Y(1),
        Z(2);

        private final int id;

        Axis(int id) {
            this.id = id;
        }

        public int id() {
            return id;
        }

        public static Axis fromId(int id) {
            for (Axis axis : values()) {
                if (axis.id == id) {
                    return axis;
                }
            }
            return null;
        }
    }
}
