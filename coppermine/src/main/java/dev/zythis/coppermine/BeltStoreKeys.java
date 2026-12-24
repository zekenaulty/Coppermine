package dev.zythis.coppermine;

/**
 * Rules for the workbench's two held keys (#482, #535). The grid key defaults to Alt: hold it and click an ingredient to
 * put it in the crafting grid. The storage key also sends a grid square to the other inventory. Hold the key with Shift and click a player stack to store it in
 * supplies, or double-click to store every matching stack. The key defaults to Ctrl (Cmd on macOS) and can be rebound
 * in Controls. This class uses GLFW key numbers but no client classes, so GameTests can check it.
 */
public final class BeltStoreKeys {
    private BeltStoreKeys() {}

    public static final String BINDING_KEY = "key.coppermine.belt_store";
    public static final String BINDING = "Belt storage (hold with Shift, then click)";
    public static final String STORE_KEY = "gui.coppermine.project_table.hint.store";
    public static final String STORE = "%s+Shift-click: store in supplies";
    public static final String STORE_ALL_KEY = "gui.coppermine.project_table.hint.store_all";
    public static final String STORE_ALL = "%s+Shift+double-click: store all matching";
    public static final String UNUSABLE_KEY = "gui.coppermine.project_table.hint.store_unbound";
    public static final String UNUSABLE = "Set Belt storage in Controls to a key other than Shift to store from here";

    public static final String GRID_BINDING_KEY = "key.coppermine.grid_fill";
    public static final String GRID_BINDING = "Crafting grid (hold, then click an ingredient)";
    public static final String TO_GRID_KEY = "gui.coppermine.project_table.hint.to_grid";
    public static final String TO_GRID = "%s-click: into the crafting grid (%s+right-click: one)";
    public static final String GRID_UNUSABLE_KEY = "gui.coppermine.project_table.hint.to_grid_unbound";
    public static final String GRID_UNUSABLE = "Set Crafting grid in Controls to a key other than Shift to fill the grid";
    public static final String GRID_OTHER_KEY = "gui.coppermine.project_table.hint.grid_other";
    public static final String GRID_OTHER = "%s+Shift-click: into the drawer";
    public static final String GRID_OTHER_BELT_KEY = "gui.coppermine.project_table.hint.grid_other_belt";
    public static final String GRID_OTHER_BELT = "%s+Shift-click: to your inventory";

    private static final int LEFT_SHIFT = 340, LEFT_CONTROL = 341, LEFT_ALT = 342, LEFT_SUPER = 343;
    private static final int RIGHT_SHIFT = 344, RIGHT_CONTROL = 345, RIGHT_ALT = 346, RIGHT_SUPER = 347;

    /** The same modifier on the other side of the keyboard, so either Ctrl works when Left Control is bound. */
    public static int partner(int key) {
        if (key >= LEFT_SHIFT && key <= LEFT_SUPER) return key + 4;
        if (key >= RIGHT_SHIFT && key <= RIGHT_SUPER) return key - 4;
        return key;
    }

    /** Shift is already part of the gesture, so a Shift key can't also be the storage key. */
    public static boolean isShift(int key) { return key == LEFT_SHIFT || key == RIGHT_SHIFT; }
    public static boolean isControl(int key) { return key == LEFT_CONTROL || key == RIGHT_CONTROL; }
    public static boolean isAlt(int key) { return key == LEFT_ALT || key == RIGHT_ALT; }
    public static boolean isSuper(int key) { return key == LEFT_SUPER || key == RIGHT_SUPER; }

    /** The short name the hints give a modifier key. Any other key returns null and uses its name from Controls. */
    public static String shortName(int key, boolean mac) {
        if (isControl(key)) return "Ctrl";
        if (isAlt(key)) return "Alt";
        if (isSuper(key)) return mac ? "Cmd" : "Win";
        return null;
    }
}
