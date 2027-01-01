package dev.zythis.coppermine.client;

import net.minecraft.client.renderer.Rect2i;

/** A screen that keeps its own place for the Inventory / Belt switch (#955). */
interface BeltTabHost {
    /** Screen coordinates, or null to use the first free place around the bag. */
    Rect2i beltTab(int width, int height);
}
