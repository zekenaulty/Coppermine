package dev.zythis.coppermine.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Transformation;
import dev.zythis.coppermine.OmniToolAppearance;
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
import net.neoforged.neoforge.client.model.geometry.UnbakedGeometryHelper;
import org.joml.Vector3f;

/** Native item passes: authored flat icons in GUI, slim geometry in hands and the world. */
final class OmniToolItemModel implements IUnbakedGeometry<OmniToolItemModel> {
    static final IGeometryLoader<OmniToolItemModel> LOADER = (json, context) -> new OmniToolItemModel();
    private static final List<String> PARTS = parts();

    private static List<String> parts() {
        var names = new ArrayList<>(List.of(
            "base_0", "base_1", "base_2", "base_3", "base_4", "engineering", "drive",
            "honed_1", "honed_2", "impact_1", "impact_2", "counterweight", "saw", "tilling", "shearing", "broken",
            "mode_strip", "mode_path", "mode_till", "mode_shear", "mode_link", "mode_survey_cord",
            "mode_survey_compass", "mode_wrench", "blade"));
        for (var inlay : OmniToolAppearance.INLAYS) names.add("temper_" + inlay);
        return List.copyOf(names);
    }

    private static final int CACHE_LIMIT = 256;

    private static ResourceLocation part(String name, boolean gui) {
        return ResourceLocation.fromNamespaceAndPath("coppermine", "item/omni/" + name + (gui ? "_gui" : "_held"));
    }

    @Override
    public void resolveParents(Function<ResourceLocation, UnbakedModel> models, IGeometryBakingContext context) {
        for (var name : PARTS) for (boolean gui : new boolean[]{false, true})
            models.apply(part(name, gui)).resolveParents(models);
    }

    @Override
    public BakedModel bake(IGeometryBakingContext context, ModelBaker baker,
                           Function<Material, TextureAtlasSprite> sprites, ModelState state, ItemOverrides overrides) {
        if (!context.getRootTransform().isIdentity())
            state = UnbakedGeometryHelper.composeRootTransformIntoModelState(state, context.getRootTransform());
        Map<String, BakedModel> gui = new LinkedHashMap<>(), held = new LinkedHashMap<>();
        for (int i = 0; i < PARTS.size(); i++) {
            var name = PARTS.get(i);
            held.put(name, Objects.requireNonNull(baker.bake(part(name, false), state, sprites), name + " held model"));
            // Optional sprite passes otherwise occupy exactly the same depth as the base and each other.
            var iconState = state;
            if (i >= 5) {
                var offset = new Transformation(new Vector3f(0, 0, (i - 4) * .0005f), null, null, null);
                iconState = new SimpleModelState(state.getRotation().compose(offset), state.isUvLocked());
            }
            // Going through ModelBaker also runs vanilla ItemModelGenerator for the *_gui generated parents.
            gui.put(name, Objects.requireNonNull(baker.bake(part(name, true), iconState, sprites), name + " GUI model"));
        }
        var transforms = context.getTransforms();
        var particle = sprites.apply(context.getMaterial("particle"));
        return new Perspectives(new View(gui, transforms, true), new View(held, transforms, false), particle, overrides);
    }

    /** No mutable current perspective: ItemRenderer asks the returned view for its item passes. */
    private static final class Perspectives extends BakedModelWrapper<BakedModel> {
        private final View gui, held;
        private final TextureAtlasSprite particle;
        private final ItemOverrides overrides;

        Perspectives(View gui, View held, TextureAtlasSprite particle, ItemOverrides overrides) {
            super(held);
            this.gui = gui;
            this.held = held;
            this.particle = particle;
            this.overrides = overrides;
        }

        // GuiGraphics chooses lighting before applying the GUI transform. Physical views retain their own metadata.
        @Override public boolean usesBlockLight() { return false; }
        @Override public boolean isGui3d() { return true; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public TextureAtlasSprite getParticleIcon() { return particle; }
        @Override public ItemOverrides getOverrides() { return overrides; }
        @Override public BakedModel applyTransform(ItemDisplayContext context, PoseStack poses, boolean leftHand) {
            return (context == ItemDisplayContext.GUI ? gui : held).applyTransform(context, poses, leftHand);
        }
    }

    /** Resources and perspective stay fixed; only bounded immutable pass lists are cached, never stacks or entities. */
    private static final class View extends BakedModelWrapper<BakedModel> {
        private final Map<String, BakedModel> parts;
        private final ItemTransforms transforms;
        private final boolean gui;
        private final Map<OmniToolAppearance.State, List<BakedModel>> selections = new LinkedHashMap<>(32, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<OmniToolAppearance.State, List<BakedModel>> eldest) {
                return size() > CACHE_LIMIT;
            }
        };

        View(Map<String, BakedModel> parts, ItemTransforms transforms, boolean gui) {
            super(parts.get("base_0"));
            this.parts = Map.copyOf(parts);
            this.transforms = transforms;
            this.gui = gui;
        }

        @Override public boolean usesBlockLight() { return !gui; }
        @Override public boolean isGui3d() { return !gui; }
        @Override public boolean isCustomRenderer() { return false; }
        @Override public ItemOverrides getOverrides() { return ItemOverrides.EMPTY; }
        @Override public ItemTransforms getTransforms() { return transforms; }
        @Override public BakedModel applyTransform(ItemDisplayContext context, PoseStack poses, boolean leftHand) {
            transforms.getTransform(context).apply(leftHand, poses);
            return this;
        }
        @Override public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) {
            var state = OmniToolAppearance.of(stack);
            var cached = selections.get(state);
            if (cached != null) return cached;
            var selected = new ArrayList<BakedModel>();
            for (var name : state.parts()) selected.add(Objects.requireNonNull(parts.get(name), "Unknown Omni-Tool model part: " + name));
            var result = List.copyOf(selected);
            selections.put(state, result);
            return result;
        }
    }
}
