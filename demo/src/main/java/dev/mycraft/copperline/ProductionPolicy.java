package dev.mycraft.copperline;

/** Stock quantities are units of the selected item type in the linked supply drawer. */
public enum ProductionPolicy {
    CONTINUOUS, KEEP_STOCK, CRAFT_COUNT, UNTIL_DEPLETED;

    public String label() {
        return switch (this) {
            case CONTINUOUS -> "Continuous";
            case KEEP_STOCK -> "Maintain stock";
            case CRAFT_COUNT -> "Craft";
            case UNTIL_DEPLETED -> "Until depleted & clear";
        };
    }

    public boolean counted() { return this == KEEP_STOCK || this == CRAFT_COUNT; }
}
