package dev.mycraft.copperline.worldedit.common.selection;

import java.util.Locale;

public enum SelectionMode {
    CUBOID("cuboid"),
    POLY("poly"),
    CONVEX("convex");

    private final String token;

    SelectionMode(String token) {
        this.token = token;
    }

    public String token() {
        return token;
    }

    public static SelectionMode fromToken(String raw) {
        if (raw == null) {
            return null;
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (SelectionMode mode : values()) {
            if (mode.token.equals(normalized)) {
                return mode;
            }
        }
        return null;
    }
}
