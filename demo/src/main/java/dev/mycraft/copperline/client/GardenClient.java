package dev.mycraft.copperline.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mycraft.copperline.GardenContent;
import dev.mycraft.copperline.GardenPotEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Draws the plant growing in a pot: crops by age, saplings growing larger. */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class GardenClient {
    private GardenClient(){}
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(GardenContent.POT_ENTITY.get(),c->new PotRenderer());
        e.registerBlockEntityRenderer(GardenContent.GARDENER_ENTITY.get(),c->new AssemblyGolemRenderer<>(c));
    }
    static final class PotRenderer implements BlockEntityRenderer<GardenPotEntity>{
        @Override public void render(GardenPotEntity pot,float dt,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            var plant=pot.plant();if(!(plant.getItem() instanceof BlockItem item))return;
            BlockState state=item.getBlock().defaultBlockState();
            float growth=pot.progress();
            if(item.getBlock() instanceof CropBlock crop)state=crop.getStateForAge(Math.round(growth*crop.getMaxAge()));
            boolean tree=pot.tree();
            float soil=tree?9f/16:7f/16;
            float size=tree?.45f+.45f*growth:.62f;
            pose.pushPose();
            pose.translate(.5,soil,.5);pose.scale(size,size,size);pose.translate(-.5,0,-.5);
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(state,pose,buffers,light,overlay);
            pose.popPose();
        }
    }
}
