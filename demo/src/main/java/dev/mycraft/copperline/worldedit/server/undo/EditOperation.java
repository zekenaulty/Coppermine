package dev.mycraft.copperline.worldedit.server.undo;

import java.util.List;
import java.util.Objects;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

public record EditOperation(ResourceKey<Level> dimension, List<BlockChange> changes) {
    public EditOperation {
        Objects.requireNonNull(dimension, "dimension");
        Objects.requireNonNull(changes, "changes");
    }

    public int size() {
        return changes.size();
    }

    public boolean isEmpty() {
        return changes.isEmpty();
    }
}
