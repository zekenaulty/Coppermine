package dev.mycraft.copperline;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;

/** Anything on a heat network that turns heat into a Create heat level: receivers and Solar Hearths. */
interface ThermalReceiver {
    boolean isPaused();
    /** Committed output, independent of the next settlement's supply and cap. */
    HeatLevel heatLevel();
    /** The most heat this receiver will take; the network gives it no more than this. */
    default HeatLevel heatCap() { return HeatLevel.SEETHING; }
    void applyNetworkResult(HeatLevel level, SolarThermalNetwork.Summary summary);

    /** Shared wrench order for separate receivers and compact hearths. Unknown saved values keep legacy output. */
    static HeatLevel nextCap(HeatLevel current) {
        return switch (current) {
            case SEETHING -> HeatLevel.KINDLED;
            case KINDLED -> HeatLevel.SMOULDERING;
            default -> HeatLevel.SEETHING;
        };
    }

    static HeatLevel readCap(String name) {
        if (HeatLevel.KINDLED.getSerializedName().equals(name)) return HeatLevel.KINDLED;
        if (HeatLevel.SMOULDERING.getSerializedName().equals(name)) return HeatLevel.SMOULDERING;
        return HeatLevel.SEETHING;
    }
}
