package dev.mycraft.copperline.worldedit.server.clipboard;

import java.util.Locale;

public enum PivotMode {
    SELECTION_MIN("selection_min", "min"),
    SELECTION_CENTER("selection_center", "center"),
    PLAYER("player"),
    LOOK("look"),
    TARGET_BLOCK("target_block", "target");

    private final String[] tokens;

    PivotMode(String... tokens) {
        this.tokens = tokens;
    }

    public String primaryToken() {
        return tokens[0];
    }

    public static PivotMode fromToken(String raw) {
        if (raw == null) {
            return null;
        }
        String token = raw.trim().toLowerCase(Locale.ROOT);
        if (token.isEmpty()) {
            return null;
        }
        for (PivotMode mode : values()) {
            for (String candidate : mode.tokens) {
                if (candidate.equals(token)) {
                    return mode;
                }
            }
        }
        return null;
    }
}
