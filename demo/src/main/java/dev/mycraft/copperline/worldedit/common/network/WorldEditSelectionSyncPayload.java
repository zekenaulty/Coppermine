package dev.mycraft.copperline.worldedit.common.network;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;
import dev.mycraft.copperline.worldedit.common.selection.ConvexSelection;
import dev.mycraft.copperline.worldedit.common.selection.PolySelection;
import dev.mycraft.copperline.worldedit.common.selection.SelectionMode;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record WorldEditSelectionSyncPayload(
        SelectionMode mode,
        boolean hasPos1,
        BlockPos pos1,
        boolean hasPos2,
        BlockPos pos2,
        List<BlockPos> points,
        boolean closed,
        boolean hasYBounds,
        int yMin,
        int yMax) implements CustomPacketPayload {
    public static final Type<WorldEditSelectionSyncPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, "worldedit_selection_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorldEditSelectionSyncPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public WorldEditSelectionSyncPayload decode(RegistryFriendlyByteBuf buf) {
                    int modeIndex = buf.readVarInt();
                    SelectionMode mode = SelectionMode.CUBOID;
                    SelectionMode[] modes = SelectionMode.values();
                    if (modeIndex >= 0 && modeIndex < modes.length) {
                        mode = modes[modeIndex];
                    }
                    boolean hasPos1 = buf.readBoolean();
                    BlockPos pos1 = hasPos1 ? BlockPos.of(buf.readLong()) : null;
                    boolean hasPos2 = buf.readBoolean();
                    BlockPos pos2 = hasPos2 ? BlockPos.of(buf.readLong()) : null;

                    int pointCount = buf.readVarInt();
                    List<BlockPos> points = new ArrayList<>(pointCount);
                    for (int i = 0; i < pointCount; i++) {
                        points.add(BlockPos.of(buf.readLong()));
                    }
                    boolean closed = buf.readBoolean();
                    boolean hasYBounds = buf.readBoolean();
                    int yMin = 0;
                    int yMax = 0;
                    if (hasYBounds) {
                        yMin = buf.readVarInt();
                        yMax = buf.readVarInt();
                    }
                    return new WorldEditSelectionSyncPayload(
                            mode, hasPos1, pos1, hasPos2, pos2, points, closed, hasYBounds, yMin, yMax);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, WorldEditSelectionSyncPayload value) {
                    buf.writeVarInt(value.mode().ordinal());
                    buf.writeBoolean(value.hasPos1);
                    if (value.hasPos1) {
                        buf.writeLong(value.pos1.asLong());
                    }
                    buf.writeBoolean(value.hasPos2);
                    if (value.hasPos2) {
                        buf.writeLong(value.pos2.asLong());
                    }
                    buf.writeVarInt(value.points.size());
                    for (BlockPos point : value.points) {
                        buf.writeLong(point.asLong());
                    }
                    buf.writeBoolean(value.closed);
                    buf.writeBoolean(value.hasYBounds);
                    if (value.hasYBounds) {
                        buf.writeVarInt(value.yMin);
                        buf.writeVarInt(value.yMax);
                    }
                }
            };

    public static WorldEditSelectionSyncPayload fromSelection(SelectionState selection) {
        if (selection == null) {
            return new WorldEditSelectionSyncPayload(
                    SelectionMode.CUBOID, false, null, false, null, List.of(), false, false, 0, 0);
        }
        BlockPos pos1 = selection.getCuboid().getPos1();
        BlockPos pos2 = selection.getCuboid().getPos2();
        List<BlockPos> points = List.of();
        boolean closed = false;
        boolean hasYBounds = false;
        int yMin = 0;
        int yMax = 0;

        if (selection.getMode() == SelectionMode.POLY) {
            PolySelection poly = selection.getPoly();
            points = poly.getPoints();
            closed = poly.isClosed();
            hasYBounds = poly.hasYBoundsOverride();
            yMin = poly.getYMinOverride();
            yMax = poly.getYMaxOverride();
        } else if (selection.getMode() == SelectionMode.CONVEX) {
            ConvexSelection convex = selection.getConvex();
            points = convex.getPoints();
            closed = convex.isClosed();
            hasYBounds = convex.hasYBoundsOverride();
            yMin = convex.getYMinOverride();
            yMax = convex.getYMaxOverride();
        }
        return new WorldEditSelectionSyncPayload(
                selection.getMode(),
                pos1 != null, pos1,
                pos2 != null, pos2,
                points,
                closed,
                hasYBounds,
                yMin,
                yMax);
    }

    @Override
    public Type<WorldEditSelectionSyncPayload> type() {
        return TYPE;
    }
}
