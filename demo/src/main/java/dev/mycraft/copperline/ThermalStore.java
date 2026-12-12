package dev.mycraft.copperline;

/** Anything on a heat network that stores heat: thermal cells and Solar Hearths. */
interface ThermalStore {
    long storedJoules();
    long capacity();
    long maxChargeWatts();
    long maxDischargeWatts();
    long standbyLossJoules();
    /** Redstone holds stored heat back: the store still charges but never discharges. */
    boolean isHoldingReserve();
    long insertJoules(long joules);
    long extractJoules(long joules);
    void applyNetworkSummary(SolarThermalNetwork.Summary summary);
}
