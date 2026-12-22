package dev.zythis.coppermine;

import java.util.List;
import java.util.Locale;

/**
 * Capacity tiers shared by Coppermine chests and barrels (#392). Wood is the vanilla chest or barrel each family starts
 * from; every other tier is one step up from the tier before it. Slots keep normal stack limits.
 */
public enum StorageTier {
    WOOD(27, 0xFFFFFF),
    COPPER(45, 0xE0875A),
    IRON(54, 0xDADADA),
    GOLD(81, 0xF7D04A),
    DIAMOND(108, 0x62E0D7),
    NETHERITE(126, 0x5C5458);

    /** The tiers Coppermine adds, in upgrade order. */
    public static final List<StorageTier> UPGRADES = List.of(COPPER, IRON, GOLD, DIAMOND, NETHERITE);

    private final int slots, color;

    StorageTier(int slots, int color) {
        this.slots = slots;
        this.color = color;
    }

    public int slots() { return slots; }
    public int rows() { return slots / 9; }
    /** The trim colour of this tier's anchor metal, as 0xRRGGBB. */
    public int color() { return color; }
    public String id() { return name().toLowerCase(Locale.ROOT); }
    public StorageTier previous() { return ordinal() == 0 ? null : values()[ordinal() - 1]; }
    public StorageTier next() { return ordinal() + 1 < values().length ? values()[ordinal() + 1] : null; }
}
