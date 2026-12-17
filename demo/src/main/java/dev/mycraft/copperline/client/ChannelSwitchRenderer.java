package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mycraft.copperline.ChannelSwitchEntity;
import dev.mycraft.copperline.SwitchFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Quaternionf;

/**
 * Each switch is a dye lamp with a copper handle. A lit lamp glows and the handle sits at the top of its cell;
 * an off switch is dim with the handle at the bottom. A button is a dye cap on a copper bezel that sinks and
 * glows while pressed. Empty sockets show a dark pad so capacity stays visible.
 */
final class ChannelSwitchRenderer implements BlockEntityRenderer<ChannelSwitchEntity> {
    private final BlockState[] lamps = new BlockState[16];
    private final BlockState handle = Blocks.WAXED_COPPER_BLOCK.defaultBlockState();
    private final BlockState socket = Blocks.POLISHED_BLACKSTONE.defaultBlockState();

    ChannelSwitchRenderer() {
        for (var color : DyeColor.values())
            lamps[color.getId()] = BuiltInRegistries.BLOCK.get(
                    ResourceLocation.withDefaultNamespace(color.getName() + "_concrete")).defaultBlockState();
    }

    @Override public void render(ChannelSwitchEntity panel, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        var state = panel.getBlockState();
        pose.pushPose();
        pose.translate(.5f, .5f, .5f);
        pose.mulPose(new Quaternionf().setFromNormalized(SwitchFrame.basis(state)));
        pose.translate(-.5f, -.5f, -.5f);
        int single = panel.single();
        if (single >= 0) {
            draw(single, panel, 8, 8, 2.2f, pose, buffers, light, overlay);
        } else {
            for (int s = 0; s < ChannelSwitchEntity.SOCKETS; s++) {
                float x = SwitchFrame.centerX(s), z = SwitchFrame.centerZ(s);
                if (panel.installed(s)) draw(s, panel, x, z, 1, pose, buffers, light, overlay);
                else box(socket, x, SwitchFrame.PLATE, z, 1.6f, .2f, 1.6f, pose, buffers, light, overlay);
            }
        }
        pose.popPose();
    }

    /** One switch centered on (x, z) in panel pixels; {@code scale} enlarges the lone lever. */
    private void draw(int s, ChannelSwitchEntity panel, float x, float z, float scale, PoseStack pose,
                      MultiBufferSource buffers, int light, int overlay) {
        boolean on = panel.isOn(s);
        var lamp = lamps[panel.channel(s)];
        float y = SwitchFrame.PLATE;
        if (panel.momentary()) {
            box(handle, x, y, z, 2.9f * scale, .25f, 2.9f * scale, pose, buffers, light, overlay);
            box(lamp, x, y + .25f, z, 2.2f * scale, on ? .3f : 1.1f, 2.2f * scale, pose, buffers,
                    on ? LightTexture.FULL_BRIGHT : light, overlay);
            return;
        }
        box(lamp, x, y, z, 2.6f * scale, on ? .7f : .35f, 2.6f * scale, pose, buffers,
                on ? LightTexture.FULL_BRIGHT : light, overlay);
        // The handle stands on the lamp and moves toward the top of the cell when on.
        float travel = .7f * scale * (on ? -1 : 1);
        box(handle, x, y + (on ? .7f : .35f), z + travel, .9f * scale, 1.2f * scale, 1.1f * scale, pose, buffers, light, overlay);
    }

    /** A cuboid of a block's model, centered on (x, z) and resting on y, in panel pixels. */
    private static void box(BlockState material, float x, float y, float z, float w, float h, float d,
                            PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate((x - w / 2) / 16, y / 16, (z - d / 2) / 16);
        pose.scale(w / 16, h / 16, d / 16);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(material, pose, buffers, light, overlay);
        pose.popPose();
    }
}
