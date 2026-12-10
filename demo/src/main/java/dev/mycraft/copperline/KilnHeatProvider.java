package dev.mycraft.copperline;

/** The kiln queries only the block immediately below it, in its own already ticking chunk. */
interface KilnHeatProvider {
    boolean suppliesHeat();
    void showHeat(boolean used);
}
