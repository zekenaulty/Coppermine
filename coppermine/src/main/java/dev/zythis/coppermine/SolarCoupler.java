package dev.zythis.coppermine;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/**
 * A Work Belt part (#998) that fills the Solar Focuses of carried flintlock weapons from a worn refinery's Solar Hearth.
 * It takes only heat the hearth makes beyond its kiln's full demand, before that heat reaches the hearth's own store, so
 * the kiln never loses a heat level to it. All carried guns share one allowance, and each joule goes to one of them.
 */
final class SolarCoupler {
    /** The most heat the coupler passes on, shared by every carried gun. */
    static final int WATTS = 20_000;
    static final String KEY = "SolarCoupler";

    private SolarCoupler() {}

    static boolean installed(ItemStack belt) { return belt.is(BeltContent.BELT.get()) && BeltContent.read(belt).getBoolean(KEY); }

    /** Offers one tick of spare joules to the held gun, the offhand, then the rest of the inventory. Returns what they took. */
    static long feed(ServerPlayer player, long spare) {
        long left = Math.min(spare, WATTS / 20), offered = left;
        var inventory = player.getInventory();
        left -= charge(player, player.getMainHandItem(), left);
        left -= charge(player, player.getOffhandItem(), left);
        for (int slot = 0; slot < inventory.items.size() && left > 0; slot++)
            if (slot != inventory.selected) left -= charge(player, inventory.items.get(slot), left);
        return offered - left;
    }

    private static long charge(ServerPlayer player, ItemStack gun, long joules) {
        // A gun on the Equipment bench holds still while its upgrade is previewed.
        if (joules <= 0 || !FlintlockPistol.is(gun) || BeltCharger.editing(player, gun)) return 0;
        return PistolProgression.addCharge(gun, joules);
    }
}
