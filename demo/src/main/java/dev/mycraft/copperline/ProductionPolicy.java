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

    public ProductionPolicy next() {
        return switch (this) {
            case CRAFT_COUNT -> KEEP_STOCK;
            case KEEP_STOCK -> UNTIL_DEPLETED;
            case UNTIL_DEPLETED -> CONTINUOUS;
            case CONTINUOUS -> CRAFT_COUNT;
        };
    }
}
