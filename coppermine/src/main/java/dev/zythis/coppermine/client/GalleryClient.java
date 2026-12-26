package dev.zythis.coppermine.client;

import dev.zythis.coppermine.FoldGallery;
import dev.zythis.coppermine.TieredBarrelBlock;
import dev.zythis.coppermine.GalleryView;
import dev.zythis.coppermine.ResourceCompression;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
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
public final class GalleryClient {
    private GalleryClient() {}

    private static Visit active;

    private static final class Visit {
        final ClientLevel level;
        final GalleryView view;
        final boolean gravel;
        List<GalleryView.Bay> page;
        int index;
        int elapsed = -1;
        Vec3 landing;

        Visit(ClientLevel level, GalleryView view) {
            this.level = level;
            this.view = view;
            this.page = view.page(0);
            gravel = view.bays().stream().anyMatch(b -> b.item() == Items.GRAVEL || (b.variant() == 0
                    && ResourceCompression.base(b.item().getDefaultInstance()) == Items.GRAVEL));
        }
    }

    // Ordered with the dimension change. Never queue a view for the next level or replace it mid-visit.
    public static void receive(GalleryView view) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || !FoldGallery.inside(mc.player) || mc.level == null || current() != null
                || !mc.player.blockPosition().closerThan(view.center(), 24)) return;
        active = new Visit(mc.level, view);
    }

    private static Visit current() {
        var mc = Minecraft.getInstance();
        if (active != null && (mc.level != active.level || mc.player == null || !FoldGallery.inside(mc.player)))
            active = null;
        return active;
    }

    @SubscribeEvent static void logout(ClientPlayerNetworkEvent.LoggingOut event) { active = null; }

    @SubscribeEvent static void scroll(InputEvent.MouseScrollingEvent event) {
        var visit = current();
        if (visit == null || Minecraft.getInstance().screen != null) return;
        event.setCanceled(true);
        if (event.getScrollDeltaY() == 0 || visit.view.pages() == 1) return;
        visit.index = Math.floorMod(visit.index + (event.getScrollDeltaY() < 0 ? 1 : -1), visit.view.pages());
        visit.page = visit.view.page(visit.index);
    }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        var visit = current();
        if (visit == null || !visit.gravel) return;
        var mc = Minecraft.getInstance();
        var p = mc.player;
        if (mc.isPaused() || mc.screen != null || !p.onGround()) return;
        if (visit.elapsed < 0 && p.getXRot() < 40) return;
        int age = ++visit.elapsed;
        if (age == 45) {
            // A view-space surprise anchored to a point on the floor, never a falling block.
            var yaw = Math.toRadians(p.getYRot());
            var c = visit.view.center();
            visit.landing = new Vec3(Mth.clamp(p.getX() - .87 * Math.sin(yaw) + .31 * Math.cos(yaw),
                    c.getX() - 4.5, c.getX() + 5.5), c.getY() + .27,
                    Mth.clamp(p.getZ() + .87 * Math.cos(yaw) + .31 * Math.sin(yaw), c.getZ() - 9., c.getZ() + 10.));
        }
        if (age == 61) {
            var at = visit.landing;
            visit.level.playLocalSound(at.x, at.y, at.z, SoundEvents.GRAVEL_BREAK, SoundSource.BLOCKS, .8f, .86f, false);
        }
    }

    @SubscribeEvent static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) return;
        var visit = current();
        if (visit == null) return;
        Vec3 fall = null;
        if (visit.landing != null && visit.elapsed < 78) {
            double time = visit.elapsed + event.getPartialTick().getGameTimeDeltaPartialTick(false);
            double fraction = Mth.clamp((time - 45) / 16, 0, 1);
            if (Minecraft.getInstance().options.screenEffectScale().get() > 0)
                fall = visit.landing.add(0, 4.8 * (1 - fraction * fraction), 0);
            else if (time >= 61) fall = visit.landing;
        }
        GalleryScenery.render(event, visit.view.center(), visit.page, visit.gravel, fall);
    }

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
        var visit = current();
        if (visit == null) return;
        int height = 53 + Math.max(1, visit.page.size()) * 11;
        g.fill(5, 35, 152, height, 0xb5171519);
        var label = "As of entry" + (visit.view.pages() > 1 ? "  ·  Wheel " + (visit.index + 1) + "/" + visit.view.pages() : "");
        g.drawString(mc.font, label, 11, 40, 0xffffbf89);
        if (visit.page.isEmpty()) g.drawString(mc.font, "Empty", 11, 52, 0xffefe2d0);
        int closest = -1;
        double distance = 13;
        for (int i = 0; i < visit.page.size(); i++) {
            var at = GalleryScenery.bayCenter(visit.view.center(), i);
            var away = mc.player.getEyePosition().distanceToSqr(at);
            if (away < distance && mc.player.getLookAngle().dot(at.subtract(mc.player.getEyePosition()).normalize()) > .6) {
                closest = i;
                distance = away;
            }
        }
        for (int i = 0; i < visit.page.size(); i++) {
            var bay = visit.page.get(i);
            String name = Component.translatable(bay.item().getDescriptionId()).getString();
            var total = (bay.variant() == 0 ? "" : " #" + bay.variant()) + "  × " + bay.count();
            int x = 146 - mc.font.width(total);
            int color = i == closest ? 0xffffca82 : 0xfff5f3ea;
            if (mc.font.width(name) > x - 12) name = mc.font.plainSubstrByWidth(name, x - 18) + "…";
            g.drawString(mc.font, name, 11, 52 + i * 11, color);
            g.drawString(mc.font, total, x, 52 + i * 11, color);
        }
        String caption = null;
        if (visit.view.ada() && visit.elapsed >= 0) {
            if (visit.elapsed < 45) caption = "Ada  ·  Please don't touch the load-bearing gravel.";
            if (visit.elapsed >= 122 && visit.elapsed < 196) caption = "Ada  ·  That one's probably fine.";
        }
        if (caption != null) {
            int x = g.guiWidth() / 2, y = g.guiHeight() / 2 + 29, w = mc.font.width(caption) / 2 + 6;
            g.fill(x - w, y - 4, x + w, y + 12, 0xe5171519);
            g.drawCenteredString(mc.font, caption, x, y, 0xffffdfae);
        }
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
