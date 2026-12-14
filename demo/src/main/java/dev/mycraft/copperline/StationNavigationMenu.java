package dev.mycraft.copperline;

/** Every view of a workshop exposes the same host capabilities and server-owned destinations. */
public interface StationNavigationMenu {
    StationNavigationState navigation();
}
