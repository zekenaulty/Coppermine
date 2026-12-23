package dev.zythis.coppermine.worldedit.server.preview;

import dev.zythis.coppermine.worldedit.common.network.WorldEditPastePreviewPayload;
import dev.zythis.coppermine.worldedit.common.network.WorldEditPreviewControlPayload.Axis;
import dev.zythis.coppermine.worldedit.common.network.WorldEditNetwork;
import dev.zythis.coppermine.worldedit.server.WorldEditServerState;
import dev.zythis.coppermine.worldedit.server.clipboard.ClipboardBlock;
import dev.zythis.coppermine.worldedit.server.clipboard.ClipboardData;
import dev.zythis.coppermine.worldedit.server.clipboard.WorldEditClipboardTransforms;
import dev.zythis.coppermine.worldedit.server.clipboard.WorldEditClipboardOps;
import dev.zythis.coppermine.worldedit.server.clipboard.PreviewPaste;
import dev.zythis.coppermine.worldedit.server.meta.WorldEditStructureInstancesSavedData;
import dev.zythis.coppermine.worldedit.server.undo.EditOperation;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

public final class WorldEditPreviewManager {
    private WorldEditPreviewManager() {
    }

    public static boolean startPreview(ServerPlayer player, ClipboardData clipboard, BlockPos targetPos) {
        return startPreview(player, clipboard, targetPos, null);
    }

    public static boolean startPreview(
            ServerPlayer player,
            ClipboardData clipboard,
            BlockPos targetPos,
            ResourceLocation templateId) {
        return startPreview(player, clipboard, targetPos, templateId, java.util.function.UnaryOperator.identity());
    }

    /** {@code clipboard} is already filtered; {@code filter} is kept to apply again after a rotate or mirror. */
    public static boolean startPreview(
            ServerPlayer player,
            ClipboardData clipboard,
            BlockPos targetPos,
            ResourceLocation templateId,
            java.util.function.UnaryOperator<ClipboardData> filter) {
        if (clipboard == null || targetPos == null) {
            return false;
        }

        ClipboardData snapshot = new ClipboardData(
                clipboard.getOrigin(),
                clipboard.getMaxOffset(),
                clipboard.getBlocks(),
                clipboard.getPivotOffset());
        PreviewPaste preview = new PreviewPaste(snapshot, targetPos, templateId, filter);
        WorldEditServerState.setPreview(player.getUUID(), preview);
        WorldEditNetwork.sendPastePreview(player, buildPreviewPayload(targetPos, snapshot));
        return true;
    }

    public static EditOperation confirmPreview(ServerPlayer player, ServerLevel level) {
        PreviewPaste preview = WorldEditServerState.getPreview(player.getUUID());
        if (preview == null) {
            return null;
        }

        EditOperation operation = WorldEditClipboardOps.paste(level, preview.clipboard(), preview.targetPos());
        if (operation != null && !operation.isEmpty()) {
            WorldEditServerState.getUndoHistory().pushNewEdit(player.getUUID(), operation);
            if (preview.templateId() != null) {
                WorldEditStructureInstancesSavedData.recordTemplatePaste(
                        level,
                        preview.templateId(),
                        preview.targetPos(),
                        preview.clipboard());
            }
        }
        clearPreview(player.getUUID(), player);
        return operation;
    }

    public static boolean cancelPreview(ServerPlayer player) {
        PreviewPaste preview = WorldEditServerState.getPreview(player.getUUID());
        if (preview == null) {
            return false;
        }
        clearPreview(player.getUUID(), player);
        return true;
    }

    public static PreviewPaste nudgePreview(ServerPlayer player, Axis axis, int amount) {
        if (axis == null || amount == 0) {
            return null;
        }

        UUID playerId = player.getUUID();
        PreviewPaste preview = WorldEditServerState.getPreview(playerId);
        if (preview == null) {
            player.displayClientMessage(Component.literal("No active preview."), true);
            return null;
        }

        BlockPos delta = axisDelta(axis, amount);
        BlockPos newTarget = preview.targetPos().offset(delta);
        PreviewPaste updated = new PreviewPaste(preview.clipboard(), newTarget, preview.templateId(), preview.filter());
        WorldEditServerState.setPreview(playerId, updated);
        WorldEditNetwork.sendPastePreview(player, buildPreviewPayload(newTarget, preview.clipboard()));
        return updated;
    }

    public static PreviewPaste rotatePreview(ServerPlayer player, Axis axis, int direction) {
        if (axis == null || direction == 0) {
            return null;
        }

        UUID playerId = player.getUUID();
        PreviewPaste preview = WorldEditServerState.getPreview(playerId);
        if (preview == null) {
            player.displayClientMessage(Component.literal("No active preview."), true);
            return null;
        }

        ClipboardData rotated = rotateClipboard(preview.clipboard(), axis, direction);
        PreviewPaste updated = new PreviewPaste(rotated, preview.targetPos(), preview.templateId(), preview.filter());
        WorldEditServerState.setPreview(playerId, updated);
        WorldEditNetwork.sendPastePreview(player, buildPreviewPayload(preview.targetPos(), rotated));
        return updated;
    }

    /** Most preview cells sent to a client; one packet stays far below the 1 MiB custom payload limit. */
    static final int PREVIEW_LIMIT = 49_152;

    /** Only cells with an exposed face are visible in a ghost, so solid interiors are not sent. */
    public static WorldEditPastePreviewPayload buildPreviewPayload(BlockPos targetPos, ClipboardData clipboard) {
        it.unimi.dsi.fastutil.longs.LongOpenHashSet solid = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (ClipboardBlock block : clipboard.getBlocks()) {
            if (!block.state().isAir()) {
                solid.add(block.offset().asLong());
            }
        }
        List<WorldEditPastePreviewPayload.PreviewBlock> previewBlocks = new ArrayList<>();
        for (ClipboardBlock block : clipboard.getBlocks()) {
            if (block.state().isAir() || previewBlocks.size() >= PREVIEW_LIMIT) {
                continue;
            }
            boolean exposed = false;
            for (Direction direction : Direction.values()) {
                if (!solid.contains(block.offset().relative(direction).asLong())) {
                    exposed = true;
                    break;
                }
            }
            if (exposed) {
                previewBlocks.add(new WorldEditPastePreviewPayload.PreviewBlock(block.offset(), block.state()));
            }
        }
        return new WorldEditPastePreviewPayload(true, targetPos, clipboard.getPivotOffset(), previewBlocks);
    }

    private static void clearPreview(UUID playerId, ServerPlayer player) {
        WorldEditServerState.setPreview(playerId, null);
        WorldEditNetwork.sendPastePreview(player, WorldEditPastePreviewPayload.clear());
    }

    private static BlockPos axisDelta(Axis axis, int amount) {
        return switch (axis) {
            case X -> new BlockPos(amount, 0, 0);
            case Y -> new BlockPos(0, amount, 0);
            case Z -> new BlockPos(0, 0, amount);
        };
    }

    private static ClipboardData rotateClipboard(ClipboardData clipboard, Axis axis, int direction) {
        int turn = direction > 0 ? 1 : -1;
        BlockPos pivot2 = rotationPivot2(clipboard, axis);
        List<ClipboardBlock> rotatedBlocks = new ArrayList<>(clipboard.getBlocks().size());

        for (ClipboardBlock block : clipboard.getBlocks()) {
            BlockPos rotatedOffset = rotateOffset(block.offset(), pivot2, axis, turn);
            rotatedBlocks.add(block.moved(rotatedOffset, WorldEditClipboardTransforms.rotateState(block.state(),
                    Direction.Axis.valueOf(axis.name()), turn)));
        }

        return new ClipboardData(clipboard.getOrigin(), clipboard.getMaxOffset(), rotatedBlocks, clipboard.getPivotOffset());
    }

    private static BlockPos rotateOffset(BlockPos offset, BlockPos pivot2, Axis axis, int turn) {
        int ox2 = offset.getX() * 2;
        int oy2 = offset.getY() * 2;
        int oz2 = offset.getZ() * 2;

        int dx = ox2 - pivot2.getX();
        int dy = oy2 - pivot2.getY();
        int dz = oz2 - pivot2.getZ();

        int rx = dx;
        int ry = dy;
        int rz = dz;

        switch (axis) {
            case X -> {
                if (turn > 0) {
                    ry = -dz;
                    rz = dy;
                } else {
                    ry = dz;
                    rz = -dy;
                }
            }
            case Y -> {
                // Positive turns are clockwise seen from above, matching the Rotate CW button.
                if (turn > 0) {
                    rx = -dz;
                    rz = dx;
                } else {
                    rx = dz;
                    rz = -dx;
                }
            }
            case Z -> {
                if (turn > 0) {
                    rx = -dy;
                    ry = dx;
                } else {
                    rx = dy;
                    ry = -dx;
                }
            }
        }

        int nx2 = pivot2.getX() + rx;
        int ny2 = pivot2.getY() + ry;
        int nz2 = pivot2.getZ() + rz;
        return new BlockPos(nx2 / 2, ny2 / 2, nz2 / 2);
    }

    private static BlockPos rotationPivot2(ClipboardData clipboard, Axis axis) {
        BlockPos max = clipboard.getMaxOffset();
        int px = max.getX();
        int py = max.getY();
        int pz = max.getZ();

        switch (axis) {
            case X -> {
                int[] yz = alignParity(py, max.getY(), pz, max.getZ());
                py = yz[0];
                pz = yz[1];
            }
            case Y -> {
                int[] xz = alignParity(px, max.getX(), pz, max.getZ());
                px = xz[0];
                pz = xz[1];
            }
            case Z -> {
                int[] xy = alignParity(px, max.getX(), py, max.getY());
                px = xy[0];
                py = xy[1];
            }
        }

        return new BlockPos(px, py, pz);
    }

    private static int[] alignParity(int a2, int aMax, int b2, int bMax) {
        if ((a2 & 1) == (b2 & 1)) {
            return new int[] { a2, b2 };
        }

        boolean adjustA = aMax >= bMax;
        if (aMax == 0) {
            adjustA = false;
        } else if (bMax == 0) {
            adjustA = true;
        }

        if (adjustA) {
            a2 = shiftParity(a2);
        } else {
            b2 = shiftParity(b2);
        }

        return new int[] { a2, b2 };
    }

    private static int shiftParity(int pivot2) {
        return pivot2 > 0 ? pivot2 - 1 : pivot2 + 1;
    }
}
