package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.AllItems;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.base.KineticBlockEntityRenderer;
import dev.mycraft.copperline.AbstractMechanicalGolemBlock;
import dev.mycraft.copperline.AbstractMechanicalGolemEntity;
import dev.mycraft.copperline.ArtisanGolemEntity;
import dev.mycraft.copperline.GardenerGolemEntity;
import dev.mycraft.copperline.ProcessGolemEntity;
import java.util.ArrayList;
import java.util.List;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.createmod.catnip.render.CachedBuffers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** The dock supplies rotation to the common chassis. Work gestures belong to the fitted trade. */
public final class BenchGolemRenderer<T extends AbstractMechanicalGolemEntity> implements BlockEntityRenderer<T> {
    public static final ModelLayerLocation LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath("mycraft", "bench_golem"), "main");
    static final RenderType METAL = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath("mycraft", "textures/entity/bench_golem.png"));
    private static final float DOCKED_SCALE = .72f;
    // Rig feet are at y=5 model pixels. Seat the bogies on the 2.1-pixel rails, forward of the upper drive.
    private static final float SEAT_HEIGHT = (2.1f - 5f * DOCKED_SCALE) / 16f;
    private static final float SEAT_FORWARD = -4.90f / 16f;

    enum Role {
        ASSEMBLY(0xFFD6B574), MIXER(0xFFAABDC5), PRESS(0xFF868E96), ARTISAN(0xFFC08D69), GARDENER(0xFFB5A382);

        final int color;
        Role(int color) { this.color = color; }

        int finish(DyeColor dye) {
            return dye == null ? color : 0xFF000000 | dye.getTextureDiffuseColor();
        }
    }

    static Role role(AbstractMechanicalGolemEntity golem) {
        if (golem instanceof ProcessGolemEntity process) return process.mixer() ? Role.MIXER : Role.PRESS;
        if (golem instanceof ArtisanGolemEntity) return Role.ARTISAN;
        if (golem instanceof GardenerGolemEntity) return Role.GARDENER;
        return Role.ASSEMBLY;
    }

    private final ItemRenderer items;
    private final Font font;
    private final BlockEntityRenderDispatcher dispatcher;
    private final ClockworkGolemModel model;
    private final Part geometry;
    private final ItemStack wrench = AllItems.WRENCH.asStack();
    private final ItemStack bowl = new ItemStack(Items.BOWL);

    public BenchGolemRenderer(BlockEntityRendererProvider.Context ctx) {
        items = ctx.getItemRenderer();
        font = ctx.getFont();
        dispatcher = ctx.getBlockEntityRenderDispatcher();
        model = new ClockworkGolemModel(ctx.bakeLayer(LAYER));
        geometry = Part.bake(model);
    }

    public static LayerDefinition createBodyLayer() { return ClockworkGolemModel.createLayer(); }

    /** Baked once. Vanilla exposes cubes through visit(), which also visits hidden descendants.
     * Keep their original joint hierarchy so a frame submits the visible cubes in one traversal. */
    static final class Part {
        final ModelPart joint;
        final String name;
        final Material material;
        final List<ModelPart.Cube> cubes = new ArrayList<>();
        final List<Part> children = new ArrayList<>();

        Part(ModelPart joint, String name, ClockworkGolemModel model) {
            this.joint = joint;
            this.name = name;
            material = model.eyes.contains(joint) ? Material.EYE : model.paint.contains(joint) ? Material.PAINT
                    : model.brass.contains(joint) ? Material.BRASS : Material.FRAME;
        }

        static Part bake(ClockworkGolemModel model) {
            var root = new Part(model.root, "", model);
            model.root.visit(new PoseStack(), (pose, path, index, cube) -> {
                var part = root;
                for (String name : path.split("/")) {
                    if (!name.isEmpty()) part = part.child(name, model);
                }
                part.cubes.add(cube);
            });
            return root;
        }

        private Part child(String name, ClockworkGolemModel model) {
            for (Part child : children) if (child.name.equals(name)) return child;
            Part child = new Part(joint.getChild(name), name, model);
            children.add(child);
            return child;
        }

        void draw(PoseStack pose, VertexConsumer out, int paint, int light, int overlay, boolean active) {
            if (!joint.visible) return;
            pose.pushPose();
            joint.translateAndRotate(pose);
            int color = switch (material) {
                case FRAME -> 0xFFFFFFFF;
                case BRASS -> 0xFFE8B967;
                case PAINT -> paint;
                case EYE -> active ? 0xFFFFFFFF : 0xFFB8DFE6;
            };
            int partLight = material == Material.EYE && active ? LightTexture.FULL_BRIGHT : light;
            var transform = pose.last();
            for (int i = 0; i < cubes.size(); i++) cubes.get(i).compile(transform, out, partLight, overlay, color);
            for (int i = 0; i < children.size(); i++) children.get(i).draw(pose, out, paint, light, overlay, active);
            pose.popPose();
        }
    }

    private enum Material { FRAME, BRASS, PAINT, EYE }

    @Override
    public void render(T golem, float partialTicks, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = golem.getLevel();
        if (level == null) return;
        Direction facing = golem.facing();
        Role role = role(golem);
        boolean active = golem.getBlockState().getValue(AbstractMechanicalGolemBlock.ACTIVE) && golem.getSpeed() != 0;
        int tableDy = golem.hasLinkedWorkstation() ? golem.workstationVerticalOffset() : 0;
        float phase = (golem.animPhase(partialTicks) % 1f) * Mth.TWO_PI;
        // Separate gaze/blink timing on neighboring workers. Create turns 0.3 degrees per tick per RPM.
        float time = (level.getGameTime() % 1_000_000L) + partialTicks + Math.floorMod(golem.getBlockPos().hashCode(), 197);
        double degrees = AnimationTickHolder.getRenderTime(level) * (double) golem.getSpeed() * .3
                + KineticBlockEntityRenderer.getRotationOffsetForPosition(golem, golem.getBlockPos(), Direction.Axis.Y);
        // Model +Y points down. Three revolutions leave the 10:6 pinion at its original orientation.
        float drive = -(float) (degrees % 1080.0) * Mth.DEG_TO_RAD;
        model.animate(role, golem.leanAmount(partialTicks), Mth.sin(phase), Mth.cos(phase), time, tableDy, drive);
        model.power(!golem.mobility.fittings.getStackInSlot(0).isEmpty(),!golem.mobility.fittings.getStackInSlot(1).isEmpty());

        driveEnd(golem, Direction.DOWN, pose, buffers, light);
        driveEnd(golem, Direction.UP, pose, buffers, light);
        driveEnd(golem, facing.getOpposite(), pose, buffers, light);
        pose.pushPose();
        pose.translate(.5, 0, .5);
        pose.mulPose(Axis.YP.rotationDegrees(180f - facing.toYRot()));
        float dockAngle = (float) (degrees % 360) * Mth.DEG_TO_RAD;
        // Right-angle gearcases at both ends of the jackshaft carry rotation around the seated worker.
        spindle(golem, pose, buffers, light, 3.1f, 13.99f, 10.9f, false, dockAngle);
        spindle(golem, pose, buffers, light, 14.35f, 8.2f, 5.85f, true, dockAngle);
        // Inspection wheels on the two bearing faces leave their axles and direction visible.
        MachineDetailClient.cog(pose, buffers, light, 0, 8, 4.73, .33f,
                (float) (degrees % 360) * facing.getOpposite().getAxisDirection().getStep(), Direction.Axis.Z);
        MachineDetailClient.cog(pose, buffers, light, 0, 14.54, 0, .33f,
                (float) (degrees % 360), Direction.Axis.Y);
        if(golem.mobility.away()){pose.popPose();nameplate(golem,pose,buffers,light);return;}
        pose.pushPose();
        // The rear service coupling admits orders without blocking the departure aisle.
        pose.translate(0, SEAT_HEIGHT, SEAT_FORWARD);
        if(golem.rearWorkstation())pose.mulPose(Axis.YP.rotationDegrees(180));
        pose.scale(-DOCKED_SCALE, -DOCKED_SCALE, DOCKED_SCALE);
        geometry.draw(pose, buffers.getBuffer(METAL), role.finish(golem.paintColor()), light, overlay, active);
        var piece = golem.hasLinkedWorkstation() ? golem.activeWorkpiece() : ItemStack.EMPTY;
        heldItem(golem, tool(golem, role, true), true, pose, buffers, light, overlay);
        var leftTool = tool(golem, role, false);
        // The assembly gripper picks up the committed component, then presents the workpiece on the return stroke.
        boolean pickingUp = role == Role.ASSEMBLY && !leftTool.isEmpty() && (piece.isEmpty() || Mth.cos(phase) > 0);
        if (role != Role.ASSEMBLY || pickingUp) heldItem(golem, leftTool, false, pose, buffers, light, overlay);
        if (!pickingUp && !piece.isEmpty()) {
            pose.pushPose();
            model.workpiece(pose, role);
            if (role == Role.PRESS || role == Role.MIXER) pose.mulPose(Axis.XP.rotationDegrees(90f));
            pose.scale(.20f, .20f, .20f);
            items.renderStatic(piece, ItemDisplayContext.FIXED, light, overlay, pose, buffers, level, 0);
            pose.popPose();
        }
        pose.popPose();
        pose.popPose();
        nameplate(golem, pose, buffers, light);
    }

    private ItemStack tool(T golem, Role role, boolean right) {
        return switch (role) {
            case ASSEMBLY -> right ? wrench : golem.committedStepItem();
            case PRESS -> ItemStack.EMPTY;
            case MIXER -> right ? ItemStack.EMPTY : bowl;
            case ARTISAN -> right ? ((ArtisanGolemEntity) golem).fittedTool() : ItemStack.EMPTY;
            case GARDENER -> right ? golem.activeTool() : ItemStack.EMPTY;
        };
    }

    /** All three full-width connectors meet adjacent Create shafts on the ordinary block centerlines. */
    private void driveEnd(T golem, Direction face, PoseStack pose, MultiBufferSource buffers, int light) {
        Direction.Axis axis = face.getAxis();
        float x = face.getStepX(), y = face.getStepY(), z = face.getStepZ();
        pose.pushPose();
        pose.translate(.5f + x * .505f, .5f + y * .505f, .5f + z * .505f);
        pose.scale(axis == Direction.Axis.X ? .35f : 1f, axis == Direction.Axis.Y ? .35f : 1f,
                axis == Direction.Axis.Z ? .35f : 1f);
        pose.translate(-.5f - x * .5f, -.5f - y * .5f, -.5f - z * .5f);
        var shaft = CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, golem.getBlockState(), face);
        float angle = KineticBlockEntityRenderer.getAngleForBe(golem, golem.getBlockPos(), axis);
        KineticBlockEntityRenderer.kineticRotationTransform(shaft, golem, axis, angle, light)
                .renderInto(pose, buffers.getBuffer(RenderType.solid()));
        pose.popPose();
    }

    private void spindle(T golem, PoseStack pose, MultiBufferSource buffers, int light, float y, float z,
                         float length, boolean horizontal, float angle) {
        pose.pushPose();
        pose.translate(0, y / 16f, (z - 8f) / 16f);
        if (horizontal) pose.mulPose(Axis.XP.rotationDegrees(90f));
        pose.mulPose(Axis.YP.rotation(angle));
        pose.scale(.34f, length / 8f, .34f);
        pose.translate(-.5, -.5, -.5);
        CachedBuffers.partialFacing(AllPartialModels.SHAFT_HALF, golem.getBlockState(), Direction.UP)
                .light(light).renderInto(pose, buffers.getBuffer(RenderType.solid()));
        pose.popPose();
    }

    private void heldItem(T golem, ItemStack stack, boolean right, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        if (stack.isEmpty()) return;
        pose.pushPose();
        model.hand(pose, right);
        pose.mulPose(Axis.XP.rotationDegrees(-90f));
        pose.mulPose(Axis.YP.rotationDegrees(180f));
        pose.scale(.46f, .46f, .46f);
        items.renderStatic(null, stack, right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND,
                !right, pose, buffers, golem.getLevel(), light, overlay, right ? 7 : 8);
        pose.popPose();
    }

    private void nameplate(T golem, PoseStack pose, MultiBufferSource buffers, int light) {
        var name = golem.getCustomName();
        if (name == null || Minecraft.getInstance().options.hideGui || dispatcher.camera == null
                || !(dispatcher.cameraHitResult instanceof BlockHitResult hit) || !hit.getBlockPos().equals(golem.getBlockPos())) return;
        pose.pushPose();
        pose.translate(.5, 1.14, .5);
        pose.mulPose(dispatcher.camera.rotation());
        int width = font.width(name);
        float scale = Math.min(.019f, 1.7f / Math.max(1, width));
        pose.scale(scale, -scale, scale);
        font.drawInBatch(name, -width / 2f, 0, 0xFFFFFFFF, false, pose.last().pose(), buffers,
                Font.DisplayMode.NORMAL, 0x55000000, light);
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(T golem) {
        // Includes the targeted nameplate, all three axle ends and held tools by the front corners.
        return new AABB(golem.getBlockPos()).inflate(.22, .24, .22);
    }
}
