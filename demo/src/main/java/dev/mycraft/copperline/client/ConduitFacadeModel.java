package dev.mycraft.copperline.client;

import dev.mycraft.copperline.ConduitFacade;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.ChunkRenderTypeSet;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import net.neoforged.neoforge.client.model.data.ModelData;

/**
 * Wraps every conduit block model. A covered conduit draws its cover's own baked model, with that block's
 * resource-pack textures, orientation, render layers and ambient occlusion, in place of the conduit.
 */
final class ConduitFacadeModel extends BakedModelWrapper<BakedModel> {
    ConduitFacadeModel(BakedModel conduit) { super(conduit); }

    private static BakedModel model(BlockState facade) {
        return Minecraft.getInstance().getBlockRenderer().getBlockModel(facade);
    }

    @Override
    public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource rand, ModelData data, RenderType renderType) {
        var facade = data.get(ConduitFacade.MODEL);
        return facade == null ? super.getQuads(state, side, rand, data, renderType)
                : model(facade).getQuads(facade, side, rand, ModelData.EMPTY, renderType);
    }

    @Override
    public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource rand, ModelData data) {
        var facade = data.get(ConduitFacade.MODEL);
        return facade == null ? super.getRenderTypes(state, rand, data) : model(facade).getRenderTypes(facade, rand, ModelData.EMPTY);
    }

    @Override
    public net.neoforged.neoforge.common.util.TriState useAmbientOcclusion(BlockState state, ModelData data, RenderType renderType) {
        var facade = data.get(ConduitFacade.MODEL);
        return facade == null ? super.useAmbientOcclusion(state, data, renderType)
                : model(facade).useAmbientOcclusion(facade, ModelData.EMPTY, renderType);
    }

    @Override
    public TextureAtlasSprite getParticleIcon(ModelData data) {
        var facade = data.get(ConduitFacade.MODEL);
        return facade == null ? super.getParticleIcon(data) : model(facade).getParticleIcon(ModelData.EMPTY);
    }
}
