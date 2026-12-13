package dev.mycraft.copperline.worldedit.server.clipboard;

import java.util.Objects;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

public record PreviewPaste(ClipboardData clipboard, BlockPos targetPos, ResourceLocation templateId) {
    public PreviewPaste {
        Objects.requireNonNull(clipboard, "clipboard");
        Objects.requireNonNull(targetPos, "targetPos");
    }
}
