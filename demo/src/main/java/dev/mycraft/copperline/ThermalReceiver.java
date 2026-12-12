package dev.mycraft.copperline;

import com.simibubi.create.content.processing.burner.BlazeBurnerBlock.HeatLevel;

/** Anything on a heat network that turns heat into a Create heat level: receivers and Solar Hearths. */
interface ThermalReceiver {
    boolean isPaused();
    /** The most heat this receiver will take; the network gives it no more than this. */
    default HeatLevel heatCap() { return HeatLevel.SEETHING; }
    void applyNetworkResult(HeatLevel level, SolarThermalNetwork.Summary summary);
}
