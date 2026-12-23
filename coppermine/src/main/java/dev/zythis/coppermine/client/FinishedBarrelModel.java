package dev.zythis.coppermine.client;

import dev.zythis.coppermine.StorageFinish;
import dev.zythis.coppermine.StorageTier;
import dev.zythis.coppermine.TieredStorageContent;
import dev.zythis.coppermine.TieredStorageEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Function;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.Material;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.IQuadTransformer;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;

/**
 * A tiered barrel's block or item model that draws a finish's own hoops (#426). The tier's model names its hoop sprites
 * {@code coppermine:block/storage/<tier>_barrel_<face>}; a barrel with a finish swaps each for
 * {@code coppermine:block/storage/<tier>_<finish>_barrel_<face>}. Every look is a plain texture file, so a resource pack
 * can repaint any one of them, and a face the pack's model draws from other sprites is left as the pack drew it.
 * Placed barrels read their finish from the block entity's model data, items from the stack's finish component.
 */
final class FinishedBarrelModel extends BakedModelWrapper<BakedModel> {
    static final String[] FACES = {"top", "side", "bottom"};

    private final Map<StorageFinish, Finished> finished = new EnumMap<>(StorageFinish.class);
    private final ItemOverrides overrides = new ItemOverrides() {
        @Override public BakedModel resolve(BakedModel model, ItemStack stack, @Nullable ClientLevel level,
                @Nullable LivingEntity entity, int seed) {
            var look = finished.get(stack.get(TieredStorageContent.FINISH.get()));
            return look != null ? look : FinishedBarrelModel.this;
        }
    };

    FinishedBarrelModel(BakedModel original, StorageTier tier, Function<Material, TextureAtlasSprite> sprites) {
        super(original);
        for (var finish : StorageFinish.values()) {
            if (finish.tier() != tier) continue;
            var swaps = new HashMap<ResourceLocation, TextureAtlasSprite>();
            for (var face : FACES) {
                var to = sprites.apply(material(TieredStorageClient.look(tier, finish) + "_barrel_" + face));
                if (!to.contents().name().equals(MissingTextureAtlasSprite.getLocation()))
                    swaps.put(sprite(TieredStorageClient.look(tier, null) + "_barrel_" + face), to);
            }
            if (!swaps.isEmpty()) finished.put(finish, new Finished(original, swaps));
        }
    }

    private static ResourceLocation sprite(String look) {
        return ResourceLocation.fromNamespaceAndPath("coppermine", "block/storage/" + look);
    }

    private static Material material(String look) { return new Material(InventoryMenu.BLOCK_ATLAS, sprite(look)); }

    @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
            ModelData data, @Nullable RenderType renderType) {
        var look = data.has(TieredStorageEntity.FINISH_MODEL) ? finished.get(data.get(TieredStorageEntity.FINISH_MODEL)) : null;
        return look != null ? look.getQuads(state, side, rand, data, renderType) : super.getQuads(state, side, rand, data, renderType);
    }

    @Override public ItemOverrides getOverrides() { return overrides; }

    /** One finish: the tier's quads with its hoop sprites swapped, worked out once per side. */
    static final class Finished extends BakedModelWrapper<BakedModel> {
        private final Map<ResourceLocation, TextureAtlasSprite> swaps;
        private final AtomicReferenceArray<List<BakedQuad>> sides = new AtomicReferenceArray<>(7);

        Finished(BakedModel original, Map<ResourceLocation, TextureAtlasSprite> swaps) {
            super(original);
            this.swaps = swaps;
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand) {
            return getQuads(state, side, rand, ModelData.EMPTY, null);
        }

        @Override public List<BakedQuad> getQuads(@Nullable BlockState state, @Nullable Direction side, RandomSource rand,
                ModelData data, @Nullable RenderType renderType) {
            int index = side == null ? 6 : side.ordinal();
            var quads = sides.get(index);
            if (quads == null) {
                quads = retexture(originalModel.getQuads(state, side, rand, data, renderType));
                sides.compareAndSet(index, null, quads);
            }
            return quads;
        }

        // The wrapper hands back the original model from both of these, which would draw the item without the swap.
        @Override public List<BakedModel> getRenderPasses(ItemStack stack, boolean fabulous) { return List.of(this); }

        @Override public BakedModel applyTransform(ItemDisplayContext context, PoseStack pose, boolean leftHand) {
            originalModel.applyTransform(context, pose, leftHand);
            return this;
        }

        private List<BakedQuad> retexture(List<BakedQuad> quads) {
            var out = new ArrayList<BakedQuad>(quads.size());
            for (var quad : quads) {
                var to = swaps.get(quad.getSprite().contents().name());
                out.add(to == null ? quad : retexture(quad, to));
            }
            return List.copyOf(out);
        }

        /** The same quad drawn from another sprite: each corner keeps its place within the sprite. */
        static BakedQuad retexture(BakedQuad quad, TextureAtlasSprite to) {
            var from = quad.getSprite();
            int[] vertices = quad.getVertices().clone();
            for (int corner = 0; corner < 4; corner++) {
                int at = corner * IQuadTransformer.STRIDE + IQuadTransformer.UV0;
                float u = (Float.intBitsToFloat(vertices[at]) - from.getU0()) / (from.getU1() - from.getU0());
                float v = (Float.intBitsToFloat(vertices[at + 1]) - from.getV0()) / (from.getV1() - from.getV0());
                vertices[at] = Float.floatToRawIntBits(to.getU0() + u * (to.getU1() - to.getU0()));
                vertices[at + 1] = Float.floatToRawIntBits(to.getV0() + v * (to.getV1() - to.getV0()));
            }
            return new BakedQuad(vertices, quad.getTintIndex(), quad.getDirection(), to, quad.isShade(), quad.hasAmbientOcclusion());
        }
    }
}
