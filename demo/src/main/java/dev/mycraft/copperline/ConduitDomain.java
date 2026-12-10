package dev.mycraft.copperline;

import net.minecraft.util.StringRepresentable;

/**
 * Transport domains supported by the modular Copperline Conduit bus.
 * Active HEAT pooling and opt-in ITEM insertion share the bus; ENERGY and ROTATION
 * plug into the same conduit graph and per-face wrench mask without breaking saves.
 */
public enum ConduitDomain implements StringRepresentable {
    HEAT("heat", "Heat"),
    ITEM("item", "Items"),
    ENERGY("energy", "Energy"),
    ROTATION("rotation", "Rotation");

    private final String id;
    private final String label;

    ConduitDomain(String id, String label) {
        this.id = id;
        this.label = label;
    }

    @Override
    public String getSerializedName() {
        return id;
    }

    public String label() {
        return label;
    }

    public static ConduitDomain byId(String id) {
        for (ConduitDomain d : values()) {
            if (d.id.equals(id)) return d;
        }
        return null;
    }
}
