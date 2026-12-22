package dev.zythis.coppermine;

import java.util.HashMap;
import java.util.Map;

/**
 * The Find text each Project Table keeps on this client (#390). A table's search outlives its screen: a JEI recipe
 * view, the Item sides view, or closing and reopening the inventory. It ends when the player clears it or logs out.
 * Tables are told apart by {@link ProjectTableMenu#findMemoryKey}. Only the client thread uses this.
 */
public final class DrawerFindMemory {
    private DrawerFindMemory() {}
    private static final Map<String, String> QUERIES = new HashMap<>();

    /** The search this table was left with, or "" when it has none. */
    public static String recall(String table) {
        return table == null ? "" : QUERIES.getOrDefault(table, "");
    }

    /** Keeps a table's search. A blank search is the same as clearing it. */
    public static void remember(String table, String query) {
        if (table == null) return;
        if (query == null || query.isBlank()) QUERIES.remove(table);
        else QUERIES.put(table, query);
    }

    public static void forget(String table) {
        if (table != null) QUERIES.remove(table);
    }

    /** Logging out ends every remembered search. */
    public static void forgetAll() {
        QUERIES.clear();
    }
}
