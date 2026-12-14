package dev.mycraft.copperline;

import net.minecraft.server.level.ServerPlayer;

/**
 * Witnessed facts for the Power Line quest chapter. Each one is earned the first time a player looks at a working
 * piece of the FE line (empty-hand inspect, or fitting a generator), not by crafting it, so the book follows what
 * the player actually got running.
 */
public final class PowerQuests {
    public static final String FIRST_LIGHT = "power/first_light";
    public static final String STORED_CHARGE = "power/stored_charge";
    public static final String TURNED_SHAFT = "power/turned_shaft";
    public static final String DYNAMO_RUNNING = "power/dynamo_running";
    public static final String REFINERY_PLANT = "power/refinery_plant";

    private PowerQuests() {}

    static void witness(ServerPlayer p, String fact, String message) {
        if (p.getAbilities().instabuild || p.isSpectator() || Copperline.has(p, fact)) return;
        Copperline.record(p, fact);
        Copperline.say(p, message);
        Copperline.ring(p.serverLevel(), p.blockPosition(), 1.3f);
    }
}
