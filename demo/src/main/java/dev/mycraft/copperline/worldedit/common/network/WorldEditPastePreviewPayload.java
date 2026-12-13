package dev.mycraft.copperline.worldedit.common.network;

import dev.mycraft.copperline.worldedit.common.WorldEditConstants;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

public record WorldEditPastePreviewPayload(
        boolean active,
        BlockPos targetPos,
        BlockPos pivotOffset,
        List<PreviewBlock> blocks) implements CustomPacketPayload {
    public static final Type<WorldEditPastePreviewPayload> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(WorldEditConstants.MODID, "worldedit_paste_preview"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WorldEditPastePreviewPayload> STREAM_CODEC =
            new StreamCodec<>() {
                @Override
                public WorldEditPastePreviewPayload decode(RegistryFriendlyByteBuf buf) {
                    boolean active = buf.readBoolean();
                    if (!active) {
                        return clear();
                    }

                    BlockPos targetPos = BlockPos.of(buf.readLong());
                    BlockPos pivotOffset = BlockPos.of(buf.readLong());
                    int size = buf.readVarInt();
                    List<PreviewBlock> blocks = new ArrayList<>(size);
                    for (int i = 0; i < size; i++) {
                        BlockPos offset = BlockPos.of(buf.readLong());
                        BlockState state = Block.stateById(buf.readVarInt());
                        blocks.add(new PreviewBlock(offset, state));
                    }
                    return new WorldEditPastePreviewPayload(true, targetPos, pivotOffset, blocks);
                }

                @Override
                public void encode(RegistryFriendlyByteBuf buf, WorldEditPastePreviewPayload value) {
                    buf.writeBoolean(value.active());
                    if (!value.active()) {
                        return;
                    }
                    buf.writeLong(value.targetPos().asLong());
                    buf.writeLong(value.pivotOffset().asLong());
                    buf.writeVarInt(value.blocks().size());
                    for (PreviewBlock block : value.blocks()) {
                        buf.writeLong(block.offset().asLong());
                        buf.writeVarInt(Block.getId(block.state()));
                    }
                }
            };

    public static WorldEditPastePreviewPayload clear() {
        return new WorldEditPastePreviewPayload(false, BlockPos.ZERO, BlockPos.ZERO, List.of());
    }

    @Override
    public Type<WorldEditPastePreviewPayload> type() {
        return TYPE;
    }

    public record PreviewBlock(BlockPos offset, BlockState state) {
    }
}
