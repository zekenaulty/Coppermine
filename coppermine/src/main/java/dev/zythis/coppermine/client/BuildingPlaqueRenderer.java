package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.zythis.coppermine.BuildingPlaque;
import dev.zythis.coppermine.VillageBoardContent;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

@EventBusSubscriber(modid = "coppermine", value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class BuildingPlaqueRenderer implements BlockEntityRenderer<BuildingPlaque.Face> {
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(VillageBoardContent.FACE.get(), context -> new BuildingPlaqueRenderer());
    }

    @Override public void render(BuildingPlaque.Face face, float delta, PoseStack pose, MultiBufferSource buffers,
                                 int light, int overlay) {
        var text = face.lines();
        if (text.isEmpty()) return;
        var font = Minecraft.getInstance().font;
        var facing = face.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        int stage = text.getInt("Stage");
        String type = text.getString("Type");
        String title = text.getString("Name");
        String status = text.getString("Status");
        String next = text.getString("Next");
        pose.pushPose();
        pose.translate(.5, .5, .5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.translate(0, 0, -.309);
        pose.scale(.0105f, -.0105f, .0105f);
        int color = switch (status) {
            case "Running", "Complete", "Furnished" -> 0xff9cffcf;
            case "Idle", "Unknown" -> 0xffeee6cc;
            default -> 0xffffaa87;
        };
        String subtitle = stage > 0 ? (type.equals(title) ? "Tier " + stage : type + " · " + stage) : type.equals(title) ? "Village works" : type;
        int top = next.isEmpty() ? -25 : -31;
        draw(font, pose, buffers, light, title, top, 0xffffeaac);
        draw(font, pose, buffers, light, subtitle, top + 13, 0xfff2e4d0);
        draw(font, pose, buffers, light, status, top + 26, color);
        if (!next.isEmpty()) draw(font, pose, buffers, light, "↑ " + next, top + 39, 0xffffcd76);
        draw(font, pose, buffers, light, "Use empty hand", next.isEmpty() ? 16 : 21, 0xfff2e4d0);
        pose.popPose();
    }

    private static void draw(Font font, PoseStack pose, MultiBufferSource buffers, int light, String line, int y, int color) {
        int width = font.width(line);
        pose.pushPose();
        pose.translate(0, y, 0);
        float scale = Math.min(1.3f, 79f / Math.max(1, width));
        pose.scale(scale, scale, scale);
        font.drawInBatch(line, -width / 2f, 0, color, true, pose.last().pose(), buffers, Font.DisplayMode.NORMAL, 0, light);
        pose.popPose();
    }
}
