package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import dev.zythis.coppermine.ArmorAppearance;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.block.model.ItemTransforms;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.SimpleModelState;
import net.neoforged.neoforge.client.model.geometry.IGeometryBakingContext;
import net.neoforged.neoforge.client.model.geometry.IGeometryLoader;
import net.neoforged.neoforge.client.model.geometry.IUnbakedGeometry;
import org.joml.Vector3f;

/** Authored inventory silhouettes show the same stage, fittings and worn condition as the equipped suit. */
final class ClockworkArmorItemModel implements IUnbakedGeometry<ClockworkArmorItemModel> {
    static final IGeometryLoader<ClockworkArmorItemModel> LOADER = (json, context) ->
        new ClockworkArmorItemModel(json.get("piece").getAsString());
    private static final List<String> PARTS = List.of("base_0", "base_1", "base_2", "base_3", "base_4",
        "laminate_1", "laminate_2", "laminate_3", "lining_1", "lining_2", "lining_3",
        "damper_1", "damper_2", "damper_3", "worn");
    private final String piece;

    private ClockworkArmorItemModel(String piece) {
        if (!List.of("helmet", "chestplate", "leggings", "boots").contains(piece))
            throw new IllegalArgumentException("Unknown clockwork armor piece: " + piece);
        this.piece = piece;
    }

    private ResourceLocation part(String name) {
        return ResourceLocation.fromNamespaceAndPath("coppermine", "item/armor/" + piece + "/" + name);
    }

    @Override public void resolveParents(Function<ResourceLocation, UnbakedModel> models, IGeometryBakingContext context) {
        for (var name : PARTS) models.apply(part(name)).resolveParents(models);
    }

    @Override public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
            Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        var models = new LinkedHashMap<String, BakedModel>();
        for (int i = 0; i < PARTS.size(); i++) {
            var selected = state;
            if (i >= 5) selected = new SimpleModelState(state.getRotation().compose(
                new Transformation(new Vector3f(0, 0, (i - 4) * .0005f), null, null, null)), state.isUvLocked());
            models.put(PARTS.get(i), Objects.requireNonNull(baker.bake(part(PARTS.get(i)), selected, sprites)));
        }
        return new Icon(models, context.getTransforms(), sprites.apply(context.getMaterial("particle")));
    }

    private static final class Icon extends BakedModelWrapper<BakedModel> {
        private final Map<String, BakedModel> parts;
        private final ItemTransforms transforms;
        private final TextureAtlasSprite particle;
        private final Map<ArmorAppearance.State, List<BakedModel>> selections = new LinkedHashMap<>(16, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<ArmorAppearance.State, List<BakedModel>> eldest) { return size() > 128; }
        };

        Icon(Map<String, BakedModel> parts, ItemTransforms transforms, TextureAtlasSprite particle) {
            super(parts.get("base_0")); this.parts = Map.copyOf(parts); this.transforms = transforms; this.particle = particle;
        }

        @Override public boolean usesBlockLight() { return false; }
        @Override public boolean isGui3d() { return false; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
        @Override public ItemTransforms getTransforms() { return transforms; }
        @Override public TextureAtlasSprite getParticleIcon() { return particle; }
        @Override public BakedModel applyTransform(ItemDisplayContext context, PoseStack poses, boolean leftHand) {
            transforms.getTransform(context).apply(leftHand, poses); return this;
        }
        @Override public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            return selections.computeIfAbsent(ArmorAppearance.of(stack), state -> {
                var result = new ArrayList<BakedModel>(5);
                for (var name : state.parts()) result.add(Objects.requireNonNull(parts.get(name), name));
                return List.copyOf(result);
            });
        }
    }
}
