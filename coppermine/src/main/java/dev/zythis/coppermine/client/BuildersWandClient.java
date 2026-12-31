package dev.zythis.coppermine.client;

import dev.zythis.coppermine.BuildersWand;
import dev.zythis.coppermine.BuildersWandContent;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterItemDecorationsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The Builder's Wand on screen (#222): its chosen block on the slot, a line above the hotbar and outlines of the next click. */
@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT)
public final class BuildersWandClient {
    private BuildersWandClient() {}

    /** Crouch and scroll over a held wand to change its mode: down for the next, up for the previous (#222). */
    @SubscribeEvent static void scroll(InputEvent.MouseScrollingEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.player.isSpectator()) return;
        if (!(mc.options.keyShift.isDown() || Screen.hasShiftDown())) return;
        if (!BuildersWand.is(mc.player.getMainHandItem()) && !BuildersWand.is(mc.player.getOffhandItem())) return;
        double delta = event.getScrollDeltaY();
        if (delta == 0) return;
        PacketDistributor.sendToServer(new BuildersWandContent.SelectMode(delta > 0 ? -1 : 1));
        event.setCanceled(true);
    }

    /** Reading a belt's storage costs more than a frame should, so the ready count is refreshed a few times a second. */
    private static long countedAt = Long.MIN_VALUE;
    private static ItemStack countedFor = ItemStack.EMPTY;
    private static long ready;

    @EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Setup {
        @SubscribeEvent static void decorations(RegisterItemDecorationsEvent event) {
            // The chosen block, small in the slot's lower right, so a hotbar of wands reads at a glance.
            event.register(BuildersWandContent.WAND.get(), (graphics, font, stack, x, y) -> {
                var block = BuildersWand.selected(stack);
                if (block.isEmpty()) return false;
                var pose = graphics.pose();
                pose.pushPose();
                pose.translate(x + 8, y + 8, 160);
                pose.scale(.5f, .5f, .5f);
                graphics.renderFakeItem(block, 0, 0);
                pose.popPose();
                return false;
            });
        }
    }

    private static ItemStack held() {
        var player = Minecraft.getInstance().player;
        if (player == null) return ItemStack.EMPTY;
        for (var hand : InteractionHand.values()) {
            var stack = player.getItemInHand(hand);
            if (BuildersWand.is(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static long ready(ItemStack block) {
        var mc = Minecraft.getInstance();
        long now = mc.level == null ? 0 : mc.level.getGameTime();
        if (now - countedAt >= 5 || now < countedAt || !ItemStack.isSameItemSameComponents(block, countedFor)) {
            ready = mc.player == null ? 0 : mc.player.getAbilities().instabuild ? Long.MAX_VALUE : BuildersWand.available(mc.player, block);
            countedAt = now;
            countedFor = block.copy();
        }
        return ready;
    }

    @SubscribeEvent static void hud(RenderGuiEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || mc.options.hideGui) return;
        var wand = held();
        if (wand.isEmpty()) return;
        var block = BuildersWand.selected(wand);
        var mode = BuildersWand.modeName(wand, BuildersWand.mode(wand));
        Component text;
        int color = 0xffd8c59d;
        if (BuildersWand.exhausted(wand)) text = BuildersWand.wornMessage();
        else if (block.isEmpty()) { text = Component.translatable("hud.coppermine.builders_wand.none", mode); color = 0xffb9c5c4; }
        else {
            long n = ready(block);
            if (n == Long.MAX_VALUE) text = Component.translatable("hud.coppermine.builders_wand.creative", block.getHoverName(), mode);
            else {
                text = Component.translatable("hud.coppermine.builders_wand.ready", block.getHoverName(), mode, String.format(Locale.ROOT, "%,d", n));
                if (n == 0) color = 0xffe7a38e;
            }
        }
        var graphics = event.getGuiGraphics();
        graphics.drawString(mc.font, text, (graphics.guiWidth() - mc.font.width(text)) / 2, graphics.guiHeight() - 98, color, true);
    }

    private static net.minecraft.client.multiplayer.ClientLevel askedIn;
    private static List<BlockPos> asked = List.of();
    private static long askedAt;

    /** Asks the server about a new plan at most every other tick, and about the same one once a second in case a claim changed. */
    private static void ask(net.minecraft.client.multiplayer.ClientLevel level, List<BlockPos> plan) {
        if (level != askedIn) {
            BuildersWandContent.RefusedSpots.forget();
            askedIn = level;
            asked = List.of();
        }
        long waited = level.getGameTime() - askedAt;
        if (waited >= 0 && waited < (plan.equals(asked) ? 20 : 2)) return;
        asked = List.copyOf(plan);
        askedAt = level.getGameTime();
        PacketDistributor.sendToServer(new BuildersWandContent.AskSpots(asked));
    }

    /** Outlines where the next click would build, leaving out spots the server refuses: copper while stock lasts, red past it. */
    @SubscribeEvent static void preview(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.options.hideGui || mc.player.isShiftKeyDown()) return;
        var wand = held();
        if (wand.isEmpty() || !(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
        var block = BuildersWand.selected(wand);
        if (block.isEmpty()) return;
        List<BlockPos> plan = BuildersWand.plan(mc.level, wand, hit.getBlockPos(), hit.getDirection(), mc.player);
        if (plan.isEmpty()) return;
        ask(mc.level, plan);
        plan.removeIf(BuildersWandContent.RefusedSpots::contains);
        if (plan.isEmpty()) return;
        long stock = ready(block);
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (int i = 0; i < plan.size(); i++) {
            var box = new AABB(plan.get(i)).deflate(.02);
            if (i < stock) LevelRenderer.renderLineBox(pose, lines, box, .98f, .66f, .36f, .85f);
            else LevelRenderer.renderLineBox(pose, lines, box, .9f, .3f, .25f, .7f);
        }
        pose.popPose();
        buffers.endBatch(RenderType.lines());
    }
}
