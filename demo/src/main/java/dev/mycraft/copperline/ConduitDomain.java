package dev.mycraft.copperline;

import net.minecraft.util.StringRepresentable;

/**
 * Transport domains supported by the modular Copperline Conduit bus.
 * HEAT pools across the bus. ITEM, FLUID, ENERGY and REDSTONE have a port on every face, set with the Omni Tool.
 * ROTATION is reserved. New domains are appended so saved ids keep their meaning.
 */
public enum ConduitDomain implements StringRepresentable {
    HEAT("heat", "Heat"),
    ITEM("item", "Items"),
    ENERGY("energy", "Energy"),
    ROTATION("rotation", "Rotation"),
    FLUID("fluid", "Fluids"),
    REDSTONE("redstone", "Redstone");

    public static final com.mojang.serialization.Codec<ConduitDomain> CODEC = StringRepresentable.fromEnum(ConduitDomain::values);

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
