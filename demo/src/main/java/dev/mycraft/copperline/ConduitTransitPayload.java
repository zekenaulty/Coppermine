package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** A cosmetic sample of a completed delivery, never an inventory or an item waiting in transit. */
public record ConduitTransitPayload(ResourceLocation dimension, Item item, List<BlockPos> route,
                                    Direction entry, Direction exit) implements CustomPacketPayload {
    public static final int MAX_ROUTE = 256;
    public static final Type<ConduitTransitPayload> TYPE = new Type<>(Copperline.id("conduit_transit"));
    private static final StreamCodec<RegistryFriendlyByteBuf, Item> ITEM_CODEC = ByteBufCodecs.registry(Registries.ITEM);

    public ConduitTransitPayload {
        Objects.requireNonNull(dimension); Objects.requireNonNull(item);
        Objects.requireNonNull(entry); Objects.requireNonNull(exit);
        route = route.stream().map(BlockPos::immutable).toList();
        if (item == Items.AIR || route.isEmpty() || route.size() > MAX_ROUTE) throw new IllegalArgumentException("Invalid conduit trace");
        for (int i = 1; i < route.size(); i++) step(route.get(i - 1), route.get(i));
    }

    // One absolute position and adjacent direction bytes keep even the longest supported path small.
    public static final StreamCodec<RegistryFriendlyByteBuf, ConduitTransitPayload> CODEC = StreamCodec.of((buffer, payload) -> {
        buffer.writeResourceLocation(payload.dimension);
        ITEM_CODEC.encode(buffer, payload.item);
        buffer.writeVarInt(payload.route.size());
        buffer.writeBlockPos(payload.route.getFirst());
        for (int i = 1; i < payload.route.size(); i++) buffer.writeByte(step(payload.route.get(i - 1), payload.route.get(i)).ordinal());
        buffer.writeByte(payload.entry.ordinal());
        buffer.writeByte(payload.exit.ordinal());
    }, buffer -> {
        var dimension = buffer.readResourceLocation();
        var item = ITEM_CODEC.decode(buffer);
        int size = buffer.readVarInt();
        if (size < 1 || size > MAX_ROUTE) throw new IllegalArgumentException("Invalid conduit trace length");
        var route = new ArrayList<BlockPos>(size);
        route.add(buffer.readBlockPos());
        for (int i = 1; i < size; i++) route.add(route.getLast().relative(readDirection(buffer)));
        return new ConduitTransitPayload(dimension, item, route, readDirection(buffer), readDirection(buffer));
    });

    private static Direction readDirection(RegistryFriendlyByteBuf buffer) {
        int direction = buffer.readUnsignedByte();
        if (direction >= Direction.values().length) throw new IllegalArgumentException("Invalid conduit trace direction");
        return Direction.values()[direction];
    }

    private static Direction step(BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX(), dy = to.getY() - from.getY(), dz = to.getZ() - from.getZ();
        if (Math.abs(dx) + Math.abs(dy) + Math.abs(dz) != 1) throw new IllegalArgumentException("Disconnected conduit trace");
        return Objects.requireNonNull(Direction.fromDelta(dx, dy, dz));
    }

    @Override public Type<? extends CustomPacketPayload> type() { return TYPE; }

    static void handle(ConduitTransitPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> dev.mycraft.copperline.client.ConduitTrafficClient.accept(payload));
    }
}
