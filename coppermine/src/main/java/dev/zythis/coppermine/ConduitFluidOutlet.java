package dev.zythis.coppermine;

import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** A finite output-only port cannot accept the usual fill-back after a receiver changes its mind. */
interface ConduitFluidOutlet extends IFluidHandler {
    /**
     * Recheck a simulated offer on the server. Reserve the exact fluid exclusively during one
     * synchronous fill, prevent overlapping extraction and pickup, and debit only the accepted
     * amount. Return that amount in mB, or zero on refusal or a stale request. Never retain
     * the receiver. Like all transfers, requires an honest return value from the receiver.
     */
    int deliverTo(FluidStack request, IFluidHandler receiver);
}
