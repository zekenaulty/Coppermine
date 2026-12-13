package dev.mycraft.copperline.worldedit.client;

import dev.mycraft.copperline.worldedit.common.network.WorldEditPastePreviewPayload;
import dev.mycraft.copperline.worldedit.common.selection.SelectionMode;
import dev.mycraft.copperline.worldedit.common.selection.SelectionState;
import dev.mycraft.copperline.worldedit.common.network.WorldEditSelectionSyncPayload;

import java.util.List;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

public final class WorldEditClientState {
    private static final SelectionState SELECTION = new SelectionState();
    private static boolean renderEnabled = true;
    private static boolean lookRenderEnabled = false;
    private static boolean gridRenderEnabled = false;
    private static boolean previewActive = false;
    private static BlockPos previewTarget = BlockPos.ZERO;
    private static BlockPos previewPivot = BlockPos.ZERO;
    private static List<WorldEditPastePreviewPayload.PreviewBlock> previewBlocks = List.of();
    private static float previewYawOffset = 0.0F;
    private static float previewPitchOffset = 0.0F;
    private static CameraType savedCameraType;
    private static boolean cameraForced = false;

    private WorldEditClientState() {
    }

    public static SelectionState getSelection() {
        return SELECTION;
    }

    public static boolean isRenderEnabled() {
        return renderEnabled;
    }

    public static void setRenderEnabled(boolean enabled) {
        renderEnabled = enabled;
    }

    public static boolean isLookRenderEnabled() {
        return lookRenderEnabled;
    }

    public static void setLookRenderEnabled(boolean enabled) {
        lookRenderEnabled = enabled;
    }

    public static boolean isGridRenderEnabled() {
        return gridRenderEnabled;
    }

    public static void setGridRenderEnabled(boolean enabled) {
        gridRenderEnabled = enabled;
    }

    public static void applySelection(WorldEditSelectionSyncPayload payload) {
        SELECTION.clear();
        SelectionMode mode = payload.mode();
        if (mode != null) {
            SELECTION.setMode(mode);
        }

        if (payload.hasPos1() && payload.pos1() != null) {
            SELECTION.getCuboid().setPos1(payload.pos1());
        }
        if (payload.hasPos2() && payload.pos2() != null) {
            SELECTION.getCuboid().setPos2(payload.pos2());
        }

        if (mode == SelectionMode.POLY) {
            SELECTION.getPoly().setPoints(payload.points(), payload.closed());
            if (payload.hasYBounds()) {
                SELECTION.getPoly().setYBounds(payload.yMin(), payload.yMax());
            } else {
                SELECTION.getPoly().clearYBounds();
            }
            SELECTION.getConvex().clear();
        } else if (mode == SelectionMode.CONVEX) {
            SELECTION.getConvex().setPoints(payload.points(), payload.closed());
            if (payload.hasYBounds()) {
                SELECTION.getConvex().setYBounds(payload.yMin(), payload.yMax());
            } else {
                SELECTION.getConvex().clearYBounds();
            }
            SELECTION.getPoly().clear();
        } else {
            SELECTION.getPoly().clear();
            SELECTION.getConvex().clear();
        }
    }

    public static boolean hasPreview() {
        return previewActive;
    }

    public static BlockPos getPreviewTarget() {
        return previewTarget;
    }

    public static BlockPos getPreviewPivot() {
        return previewPivot;
    }

    public static List<WorldEditPastePreviewPayload.PreviewBlock> getPreviewBlocks() {
        return previewBlocks;
    }

    public static float getPreviewYawOffset() {
        return previewYawOffset;
    }

    public static float getPreviewPitchOffset() {
        return previewPitchOffset;
    }

    public static void adjustPreviewYaw(float delta) {
        previewYawOffset = Mth.wrapDegrees(previewYawOffset + delta);
    }

    public static void adjustPreviewPitch(float delta) {
        previewPitchOffset = Mth.clamp(previewPitchOffset + delta, -80.0F, 80.0F);
    }

    public static void applyPreview(WorldEditPastePreviewPayload payload) {
        if (!payload.active()) {
            clearPreview();
            return;
        }

        boolean wasActive = previewActive;
        previewActive = true;
        previewTarget = payload.targetPos();
        previewPivot = payload.pivotOffset();
        previewBlocks = List.copyOf(payload.blocks());

        if (!wasActive) {
            resetPreviewCameraOffsets();
            forcePreviewCamera();
        }
    }

    /** Leaving a server forgets its selection, toggles and preview. */
    public static void reset() {
        SELECTION.clear();
        renderEnabled = true;
        lookRenderEnabled = false;
        gridRenderEnabled = false;
        clearPreview();
    }

    public static void clearPreview() {
        if (previewActive) {
            restoreCamera();
        }
        previewActive = false;
        previewTarget = BlockPos.ZERO;
        previewPivot = BlockPos.ZERO;
        previewBlocks = List.of();
        resetPreviewCameraOffsets();
    }

    private static void forcePreviewCamera() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null || minecraft.options == null) {
            return;
        }
        if (!cameraForced) {
            savedCameraType = minecraft.options.getCameraType();
            cameraForced = true;
        }
        minecraft.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    private static void restoreCamera() {
        if (!cameraForced) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft != null && minecraft.options != null && savedCameraType != null) {
            minecraft.options.setCameraType(savedCameraType);
        }
        savedCameraType = null;
        cameraForced = false;
    }

    private static void resetPreviewCameraOffsets() {
        previewYawOffset = 0.0F;
        previewPitchOffset = 0.0F;
    }
}
