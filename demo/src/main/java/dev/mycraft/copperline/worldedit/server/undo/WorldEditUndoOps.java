package dev.mycraft.copperline.worldedit.server.undo;

import net.minecraft.server.level.ServerLevel;

public final class WorldEditUndoOps {
    private WorldEditUndoOps() {
    }

    public static long applyUndo(ServerLevel level, EditOperation operation) {
        return apply(level, operation, true);
    }

    public static long applyRedo(ServerLevel level, EditOperation operation) {
        return apply(level, operation, false);
    }

    /** Restores states and block-entity data in reverse order for undo, forward order for redo. */
    private static long apply(ServerLevel level, EditOperation operation, boolean undo) {
        EditSession session = EditSession.copy(level);
        var changes = operation.changes();
        for (int i = 0; i < changes.size(); i++) {
            BlockChange change = changes.get(undo ? changes.size() - 1 - i : i);
            session.set(change.pos(),
                    undo ? change.beforeState() : change.afterState(),
                    undo ? change.beforeData() : change.afterData());
        }
        return session.commit().size();
    }
}
