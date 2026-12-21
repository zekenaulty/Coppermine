package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.zythis.coppermine.BeltContent;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Linen hip pouches, a mechanical buckle, and the fitted magnet follow the player's body pose. */
public final class WorkBeltLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("coppermine", "textures/entity/work_belt.png");
    private static final int[] MAGNET_COLORS = {0xffffffff, 0xffa4b7be, 0xffefc267, 0xffad8de0};
    private static final int[] POLE_COLORS = {0xffffffff, 0xffd25c4b, 0xff6cb9e6, 0xff64dfcc};
    private final ModelPart belt, magnet, magnetBody, poles, field;

    WorkBeltLayer(PlayerRenderer parent) {
        super(parent);
        belt = mesh().bakeRoot();
        magnet = belt.getChild("magnet");
        magnetBody = magnet.getChild("body");
        poles = magnet.getChild("poles");
        field = magnet.getChild("field");
    }

    public static LayerDefinition mesh() {
        var mesh = new MeshDefinition();
        var root = mesh.getRoot();
        root.addOrReplaceChild("strap", CubeListBuilder.create().texOffs(32, 0)
            .addBox(-4.7f, 9.6f, -2.9f, 9.4f, 2, .65f)
            .addBox(-4.7f, 9.6f, 2.25f, 9.4f, 2, .65f)
            .addBox(-4.8f, 9.6f, -2.45f, .7f, 2, 4.9f)
            .addBox(4.1f, 9.6f, -2.45f, .7f, 2, 4.9f), PartPose.ZERO);
        root.addOrReplaceChild("buckle", CubeListBuilder.create().texOffs(64, 0)
            .addBox(-1.25f, 9.4f, -3.35f, 2.5f, 2.4f, .6f)
            .addBox(-3.9f, 10.25f, -3.05f, .35f, .5f, .3f)
            .addBox(3.55f, 10.25f, -3.05f, .35f, .5f, .3f), PartPose.ZERO);
        root.addOrReplaceChild("buckle_inset", CubeListBuilder.create().texOffs(0, 32)
            .addBox(-.8f, 9.8f, -3.45f, 1.6f, 1.6f, .18f), PartPose.ZERO);
        root.addOrReplaceChild("buckle_pin", CubeListBuilder.create().texOffs(96, 0)
            .addBox(-.15f, 9.85f, -3.65f, .3f, 1.5f, .35f)
            .addBox(-.6f, 10.4f, -3.6f, 1.2f, .35f, .25f), PartPose.ZERO);

        // Pouches sit behind the wrists so normal/slim arms and the armor's gauntlets can swing freely.
        root.addOrReplaceChild("pouches", CubeListBuilder.create().texOffs(0, 0)
            .addBox(4.05f, 11.1f, 2.8f, 3.45f, 5.4f, 3.65f)
            .addBox(-7.15f, 11.1f, 2.8f, 3.1f, 4.8f, 3.25f), PartPose.ZERO);
        root.addOrReplaceChild("flaps", CubeListBuilder.create().texOffs(32, 32)
            .addBox(3.95f, 10.75f, 2.65f, 3.65f, 1.45f, 3.95f)
            .addBox(4.15f, 11.4f, 6.4f, 3.25f, 1.8f, .35f)
            .addBox(-7.25f, 10.75f, 2.65f, 3.3f, 1.45f, 3.55f)
            .addBox(-7.05f, 11.4f, 6f, 2.9f, 1.6f, .35f), PartPose.ZERO);
        root.addOrReplaceChild("pouch_straps", CubeListBuilder.create().texOffs(32, 0)
            .addBox(5.45f, 10.65f, 6.65f, .6f, 4.4f, .2f)
            .addBox(-5.9f, 10.65f, 6.25f, .6f, 3.9f, .2f)
            .addBox(4.25f, 9.5f, 2.1f, 1, 2.7f, .6f)
            .addBox(-5.25f, 9.5f, 2.1f, 1, 2.7f, .6f), PartPose.ZERO);
        root.addOrReplaceChild("pouch_clasps", CubeListBuilder.create().texOffs(64, 0)
            .addBox(5.15f, 12.8f, 6.8f, 1.2f, 1.1f, .25f)
            .addBox(-6.2f, 12.5f, 6.4f, 1.2f, 1.1f, .25f), PartPose.ZERO);
        root.addOrReplaceChild("magnet_loop", CubeListBuilder.create().texOffs(32, 0)
            .addBox(-5.5f, 10.25f, -1.4f, .6f, 3.25f, .6f), PartPose.ZERO);

        var magnet = root.addOrReplaceChild("magnet", CubeListBuilder.create(), PartPose.offset(-5.2f, 13.1f, -1.15f));
        magnet.addOrReplaceChild("body", CubeListBuilder.create().texOffs(64, 32)
            .addBox(-1.6f, 0, -.45f, .85f, 2.7f, .9f)
            .addBox(.75f, 0, -.45f, .85f, 2.7f, .9f)
            .addBox(-1.4f, 2.5f, -.45f, 2.8f, .85f, .9f), PartPose.ZERO);
        magnet.addOrReplaceChild("poles", CubeListBuilder.create().texOffs(64, 32)
            .addBox(-1.64f, -.1f, -.49f, .93f, .75f, .98f)
            .addBox(.71f, -.1f, -.49f, .93f, .75f, .98f), PartPose.ZERO);
        magnet.addOrReplaceChild("field", CubeListBuilder.create().texOffs(64, 32)
            .addBox(-.45f, 2.4f, -.7f, .9f, .65f, 1.4f)
            .addBox(-1.78f, 1.25f, -.6f, 1.2f, .55f, 1.2f)
            .addBox(.58f, 1.25f, -.6f, 1.2f, .55f, 1.2f), PartPose.ZERO);
        return LayerDefinition.create(mesh, 128, 64);
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
            float swing, float swingAmount, float dt, float age, float yaw, float pitch) {
        if (player.isSpectator() || player.isInvisible() || !BeltContent.shouldRender(player)) return;
        int tier = BeltContent.fittedMagnetTier(BeltContent.worn(player));
        var vertices = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        pose.pushPose();
        getParentModel().body.translateAndRotate(pose);
        magnet.visible = false;
        belt.getChild("magnet_loop").visible = tier > 0;
        belt.render(pose, vertices, light, OverlayTexture.NO_OVERLAY, 0xffffffff);
        if (tier > 0) {
            magnet.zRot = Mth.sin(swing * .7f) * Math.min(.18f, swingAmount * .2f);
            magnet.translateAndRotate(pose);
            magnetBody.render(pose, vertices, light, OverlayTexture.NO_OVERLAY, MAGNET_COLORS[tier]);
            poles.render(pose, vertices, light, OverlayTexture.NO_OVERLAY, POLE_COLORS[tier]);
            if (tier > 1) field.render(pose, vertices, light, OverlayTexture.NO_OVERLAY, POLE_COLORS[tier]);
        }
        pose.popPose();
    }
}
