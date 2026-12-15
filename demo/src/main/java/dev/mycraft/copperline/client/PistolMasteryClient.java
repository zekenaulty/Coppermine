package dev.mycraft.copperline.client;

import dev.mycraft.copperline.FlintlockPistol;
import dev.mycraft.copperline.PistolMastery;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/** Adds the weapon's slaying ledger without coupling it to a material variant's item tooltip. */
@EventBusSubscriber(modid = "mycraft", value = Dist.CLIENT)
public final class PistolMasteryClient {
    private PistolMasteryClient() { }

    @SubscribeEvent public static void tooltip(ItemTooltipEvent event) {
        if (FlintlockPistol.is(event.getItemStack()))
            PistolMastery.tooltip(event.getItemStack(), event.getToolTip(), Screen.hasShiftDown());
    }
}
