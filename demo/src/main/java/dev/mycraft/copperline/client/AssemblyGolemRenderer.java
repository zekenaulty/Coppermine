package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mycraft.copperline.AbstractMechanicalGolemBlock;
import dev.mycraft.copperline.AssemblyGolemEntity;
import dev.mycraft.copperline.AbstractMechanicalGolemEntity;
import dev.mycraft.copperline.SequencedAssemblyHelper;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Articulated 3D renderer for the Mechanical Assembly Golem.
 * Uses standard Mojang ModelPart space (scale -1/16, -1/16, +1/16) so UVs and normals match vanilla humanoids.
 */
public final class AssemblyGolemRenderer<T extends AbstractMechanicalGolemEntity> implements BlockEntityRenderer<T> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("mycraft", "assembly_golem"), "main");
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("mycraft", "textures/entity/assembly_golem.png");

    private final ItemRenderer itemRenderer;
    private final ModelPart waist;
    private final ModelPart torso;
    private final ModelPart backGear;
    private final ModelPart head;
    private final ModelPart visorGlow;
    private final ModelPart leftArm;
    private final ModelPart rightArm;

    public AssemblyGolemRenderer(BlockEntityRendererProvider.Context ctx) {
        this.itemRenderer = ctx.getItemRenderer();
        ModelPart root = ctx.bakeLayer(LAYER);
        this.waist = root.getChild("waist");
        this.torso = root.getChild("torso");
        this.backGear = this.torso.getChild("back_gear");
        this.head = this.torso.getChild("head");
        this.visorGlow = this.head.getChild("visor_glow");
        this.leftArm = this.torso.getChild("left_arm");
        this.rightArm = this.torso.getChild("right_arm");
    }

    public static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();

        // Standard ModelPart space: my = -worldPixelY, mz = worldPixelZ (-Z is FRONT toward Project Table).
        // Pedestal top is at worldPixelY = 5 (my = -5).
        root.addOrReplaceChild("waist",
                CubeListBuilder.create()
                        .texOffs(0, 26).addBox(-2.5f, -8.0f, -2.0f, 5.0f, 3.0f, 4.0f),
                PartPose.ZERO);

        PartDefinition torso = root.addOrReplaceChild("torso",
                CubeListBuilder.create()
                        .texOffs(0, 12).addBox(-3.5f, -5.0f, -2.0f, 7.0f, 5.0f, 4.0f),
                PartPose.offset(0.0f, -8.0f, 0.0f));

        torso.addOrReplaceChild("back_gear",
                CubeListBuilder.create()
                        .texOffs(24, 26).addBox(-2.0f, -2.0f, 0.0f, 4.0f, 4.0f, 1.0f),
                PartPose.offset(0.0f, -2.5f, 2.0f));

        PartDefinition head = torso.addOrReplaceChild("head",
                CubeListBuilder.create()
                        .texOffs(0, 0).addBox(-2.5f, -4.0f, -2.5f, 5.0f, 4.0f, 5.0f)
                        .texOffs(20, 0).addBox(-3.0f, -4.6f, -3.0f, 6.0f, 1.0f, 6.0f),
                PartPose.offset(0.0f, -5.0f, 0.0f));

        head.addOrReplaceChild("visor_glow",
                CubeListBuilder.create()
                        .texOffs(24, 12).addBox(-2.0f, -2.6f, -2.65f, 4.0f, 1.0f, 1.0f),
                PartPose.ZERO);

        // Note: with scale(-1, -1, +1), model +X is world -X (right side looking from behind -> left side facing -Z!).
        torso.addOrReplaceChild("left_arm",
                CubeListBuilder.create()
                        .texOffs(24, 16).addBox(-1.0f, -1.0f, -1.0f, 2.0f, 7.0f, 2.0f),
                PartPose.offset(4.5f, -4.2f, 0.0f));

        torso.addOrReplaceChild("right_arm",
                CubeListBuilder.create()
                        .texOffs(34, 16).addBox(-1.0f, -1.0f, -1.0f, 2.0f, 7.0f, 2.0f),
                PartPose.offset(-4.5f, -4.2f, 0.0f));

        return LayerDefinition.create(mesh, 64, 64);
    }

    @Override
    public void render(T golem, float partialTicks, PoseStack pose,
                       MultiBufferSource buffers, int packedLight, int packedOverlay) {
        var state = golem.getBlockState();
        Direction facing = state.getValue(AbstractMechanicalGolemBlock.FACING);
        boolean active = state.getValue(AbstractMechanicalGolemBlock.ACTIVE);
        float rpm = Math.abs(golem.getSpeed());
        float phase = golem.animPhase(partialTicks);
        float lean = golem.leanAmount(partialTicks);
        int tableDy = golem.hasLinkedWorkstation() ? golem.workstationVerticalOffset() : 0;

        float timeTicks = (golem.getLevel() != null ? golem.getLevel().getGameTime() : 0L) + partialTicks;
        float gearAngle = (timeTicks * rpm * 0.14f) % 360f;

        // Positive torso.xRot tips local -Y (top of torso) toward -Z (forward over the Project Table).
        float targetTorsoLeanDeg = switch (tableDy) {
            case -1 -> 28f;
            case 1 -> 10f;
            default -> 20f;
        };
        float wave = Mth.sin(phase * Mth.TWO_PI);
        float cosWave = Mth.cos(phase * Mth.TWO_PI);

        this.torso.xRot = (targetTorsoLeanDeg * lean + 2.5f * lean * Math.abs(wave)) * Mth.DEG_TO_RAD;
        this.torso.yRot = (lean * 3.5f * cosWave) * Mth.DEG_TO_RAD;
        this.backGear.zRot = gearAngle * Mth.DEG_TO_RAD;

        this.head.xRot = (6f * lean - 4.5f * lean * wave) * Mth.DEG_TO_RAD;
        this.head.yRot = (-5.5f * lean * cosWave) * Mth.DEG_TO_RAD;

        // Negative arm.xRot swings hanging arms (+Y in model space) forward toward -Z (over the Project Table).
        float idleArmPitch = -12f * Mth.DEG_TO_RAD;
        if (lean > 0.01f) {
            SequencedAssemblyHelper.StepKind kind = golem.currentStepKind();
            float workLeftPitch;
            float workRightPitch;
            float workLeftYaw = -10f * Mth.DEG_TO_RAD;
            float workRightYaw = 10f * Mth.DEG_TO_RAD;

            switch (kind) {
                case PRESSING -> {
                    float slam = (float) Math.pow(Math.max(0f, wave), 2.0);
                    float lift = -108f + 46f * slam;
                    workLeftPitch = lift * Mth.DEG_TO_RAD;
                    workRightPitch = lift * Mth.DEG_TO_RAD;
                }
                case CUTTING -> {
                    workLeftPitch = -68f * Mth.DEG_TO_RAD;
                    workRightPitch = (-72f - 16f * wave) * Mth.DEG_TO_RAD;
                    workRightYaw = (12f + 14f * cosWave) * Mth.DEG_TO_RAD;
                }
                case FILLING -> {
                    float tilt = -80f - 8f * wave;
                    workLeftPitch = tilt * Mth.DEG_TO_RAD;
                    workRightPitch = tilt * Mth.DEG_TO_RAD;
                    workLeftYaw = -18f * Mth.DEG_TO_RAD;
                    workRightYaw = 18f * Mth.DEG_TO_RAD;
                }
                default -> {
                    workLeftPitch = (-68f - 6f * cosWave) * Mth.DEG_TO_RAD;
                    workRightPitch = (-84f + 26f * wave) * Mth.DEG_TO_RAD;
                    workRightYaw = (10f - 8f * cosWave) * Mth.DEG_TO_RAD;
                }
            }
            this.leftArm.xRot = Mth.lerp(lean, idleArmPitch, workLeftPitch);
            this.rightArm.xRot = Mth.lerp(lean, idleArmPitch, workRightPitch);
            this.leftArm.yRot = Mth.lerp(lean, 0f, workLeftYaw);
            this.rightArm.yRot = Mth.lerp(lean, 0f, workRightYaw);
        } else {
            this.leftArm.xRot = idleArmPitch;
            this.rightArm.xRot = idleArmPitch;
            this.leftArm.yRot = 0f;
            this.rightArm.yRot = 0f;
        }

        pose.pushPose();
        pose.translate(0.5, 0.0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot() + 180f)); // -Z points along `facing`

        pose.pushPose();
        pose.scale(-1f, -1f, 1f);
        this.visorGlow.visible = false;
        VertexConsumer bodyVc = buffers.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
        this.waist.render(pose, bodyVc, packedLight, OverlayTexture.NO_OVERLAY);
        this.torso.render(pose, bodyVc, packedLight, OverlayTexture.NO_OVERLAY);

        if (active) {
            this.visorGlow.visible = true;
            pose.pushPose();
            this.torso.translateAndRotate(pose);
            this.head.translateAndRotate(pose);
            this.visorGlow.render(pose, bodyVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();

        // Render live workpiece directly on top of the linked Project Table + held component in right hand
        ItemStack workpiece = golem.activeWorkpiece();
        if (golem.hasLinkedWorkstation() && !workpiece.isEmpty() && golem.getLevel() != null) {
            int tableLight = packedLight;
            var frontPos = golem.getBlockPos().relative(facing).offset(0, tableDy, 0);
            if (golem.getLevel().isLoaded(frontPos.above())) {
                tableLight = LevelRenderer.getLightColor(golem.getLevel(), frontPos.above());
            }

            pose.pushPose();
            // Benchhands use separate edge work zones when sharing a refinery.
            pose.translate(0.0, 1.02 + tableDy, golem instanceof dev.mycraft.copperline.ProcessGolemEntity ? -0.70 : -0.92);
            pose.mulPose(Axis.XP.rotationDegrees(90f));
            pose.mulPose(Axis.ZP.rotationDegrees((golem.completedSteps() * 45f) % 360f));
            pose.scale(0.52f, 0.52f, 0.52f);
            itemRenderer.renderStatic(workpiece, ItemDisplayContext.FIXED, tableLight,
                    OverlayTexture.NO_OVERLAY, pose, buffers, golem.getLevel(), 0);
            pose.popPose();

            ItemStack stepItem = golem.committedStepItem();
            if (active && !stepItem.isEmpty()) {
                float drop = 0.5f + 0.5f * wave;
                pose.pushPose();
                pose.translate(0.14 * (1.0f - 0.5f * drop), 1.24 + tableDy * 0.75 - 0.18 * drop, -0.58 - 0.28 * drop);
                pose.mulPose(Axis.XP.rotationDegrees(35f + 40f * drop));
                pose.scale(0.36f, 0.36f, 0.36f);
                itemRenderer.renderStatic(stepItem, ItemDisplayContext.FIXED, tableLight,
                        OverlayTexture.NO_OVERLAY, pose, buffers, golem.getLevel(), 1);
                pose.popPose();
            }
        }

        pose.popPose();
    }

    @Override
    public boolean shouldRenderOffScreen(T golem) {
        return true;
    }
}
