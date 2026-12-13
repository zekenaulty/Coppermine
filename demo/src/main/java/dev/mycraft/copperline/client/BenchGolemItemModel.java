package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Locale;
import java.util.function.Function;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.SimpleBakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.GsonHelper;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import net.neoforged.neoforge.client.model.pipeline.QuadBakingVertexConsumer;

/** The packed golem gets a static pose of the same chassis in hands, on the ground and in JEI.
 * Bake its faces when resources load. Only the paint tint depends on the individual stack. */
record BenchGolemItemModel(BenchGolemRenderer.Role role) implements IUnbakedGeometry<BenchGolemItemModel> {
    static final IGeometryLoader<BenchGolemItemModel> LOADER = (json, context) -> new BenchGolemItemModel(
            BenchGolemRenderer.Role.valueOf(GsonHelper.getAsString(json, "role").toUpperCase(Locale.ROOT)));

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker, Function<Material, TextureAtlasSprite> sprites,
                           ModelState state, ItemOverrides overrides) {
        var sprite = sprites.apply(context.getMaterial("particle"));
        var result = new SimpleBakedModel.Builder(false, true, true, context.getTransforms(), overrides).particle(sprite);
        var rig = new ClockworkGolemModel(ClockworkGolemModel.createLayer().bakeRoot());
        rig.animate(role, 0, 0, 1, 0, 0, 0);
        rig.power(false,false);

        var sink = new QuadBakingVertexConsumer() {
            int vertices;

            @Override
            public void addVertex(float x, float y, float z, int color, float u, float v, int overlay, int light,
                                  float nx, float ny, float nz) {
                super.addVertex(x, y, z).setColor(color).setUv(sprite.getU(u), sprite.getV(v))
                        .setOverlay(overlay).setLight(light).setNormal(nx, ny, nz);
                if (++vertices == 4) {
                    setDirection(Direction.getNearest(nx, ny, nz));
                    result.addUnculledFace(bakeQuad());
                    vertices = 0;
                }
            }
        };
        sink.setSprite(sprite);
        var pose = new PoseStack();
        pose.translate(.5, -.25, .5);
        pose.scale(-.92f, -.92f, .92f);
        rig.root.visit(pose, (transform, path, index, cube) -> {
            ModelPart part = rig.root;
            for (String name : path.split("/")) {
                if (name.isEmpty()) continue;
                part = part.getChild(name);
                if (!part.visible) return;
            }
            sink.setTintIndex(rig.paint.contains(part) ? 0 : -1);
            cube.compile(transform, sink, 0, 0, rig.brass.contains(part) ? 0xFFE8B967 : 0xFFFFFFFF);
        });
        return result.build();
    }
}
