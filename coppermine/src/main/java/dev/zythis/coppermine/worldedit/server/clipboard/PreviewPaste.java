package dev.zythis.coppermine.worldedit.server.clipboard;

import java.util.Objects;
import java.util.function.UnaryOperator;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

/**
 * A paste waiting for confirmation. {@code filter} is the paste's {@code --skipAir} and {@code --mask}: a rotate or
 * mirror of the clipboard during the preview passes through it again, so the preview keeps showing what the paste
 * will place.
 */
public record PreviewPaste(ClipboardData clipboard, BlockPos targetPos, ResourceLocation templateId,
        UnaryOperator<ClipboardData> filter) {
    public PreviewPaste {
        Objects.requireNonNull(clipboard, "clipboard");
        Objects.requireNonNull(targetPos, "targetPos");
        Objects.requireNonNull(filter, "filter");
    }

    public PreviewPaste(ClipboardData clipboard, BlockPos targetPos, ResourceLocation templateId) {
        this(clipboard, targetPos, templateId, UnaryOperator.identity());
    }
}
