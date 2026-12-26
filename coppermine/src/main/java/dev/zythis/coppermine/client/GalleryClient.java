package dev.zythis.coppermine.client;

import dev.zythis.coppermine.FoldGallery;
import dev.zythis.coppermine.TieredBarrelBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
final class GalleryClient {
    private GalleryClient() {}

    @SubscribeEvent static void exit(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !FoldGallery.inside(mc.player) || mc.options.hideGui) return;
        var g = event.getGuiGraphics();
        // Keep this clear of the chat invitation, the crosshair and the action bar.
        g.fill(5, 5, 127, 31, 0xbe161318);
        g.fill(5, 5, 7, 18, 0xffce7444);
        g.fill(7, 18, 9, 31, 0xffffd28b);
        g.drawString(mc.font, "Either light to leave", 13, 9, 0xffffdfae);
        g.drawString(mc.font, "/coppermine unfold", 13, 20, 0xfff5f3ea);
    }

    // The seam reveals no contents or permissions. The server checks both clicks.
    @SubscribeEvent static void seam(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (mc.screen != null || mc.options.hideGui || p == null || p.isCreative() || p.isSpectator()
                || !p.getMainHandItem().isEmpty() || !p.getOffhandItem().isEmpty() || FoldGallery.inside(p)
                || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
                || !(p.level().getBlockState(hit.getBlockPos()).getBlock() instanceof TieredBarrelBlock)) return;
        var gui = event.getGuiGraphics();
        int x = gui.guiWidth() / 2, y = gui.guiHeight() / 2 + 17;
        gui.fill(x - 10, y, x, y + 2, 0xffce7444);
        gui.fill(x, y + 3, x + 10, y + 5, 0xffffd28b);
        var action = p.isShiftKeyDown() ? mc.options.keyUse : mc.options.keyShift;
        var hint = action.getTranslatedKeyMessage().copy().append(
                p.isShiftKeyDown() ? "  ·  Examine the seam" : "  ·  Follow the two threads");
        gui.drawCenteredString(mc.font, hint, x, y + 9, 0xffffdfae);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void opening(ScreenEvent.Opening event) {
        var player = Minecraft.getInstance().player;
        if (player != null && FoldGallery.inside(player) && event.getNewScreen() instanceof AbstractContainerScreen<?>)
            event.setCanceled(true);
    }
}
