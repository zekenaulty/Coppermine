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

/** The garden screens, and the pot renderer: its soil, and the plant growing in it (crops by age, saplings larger). */
@EventBusSubscriber(modid="mycraft",value=Dist.CLIENT,bus=EventBusSubscriber.Bus.MOD)
public final class GardenClient {
    private GardenClient(){}
    @SubscribeEvent public static void screens(net.neoforged.neoforge.client.event.RegisterMenuScreensEvent e){
        e.register(GardenContent.POT_MENU.get(),GardenPotScreen::new);
        e.register(GardenContent.GARDENER_MENU.get(),GardenerGolemScreen::new);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers e){
        e.registerBlockEntityRenderer(GardenContent.POT_ENTITY.get(),c->new PotRenderer());
        e.registerBlockEntityRenderer(GardenContent.GARDENER_ENTITY.get(),c->new BenchGolemRenderer<>(c));
    }
    static final class PotRenderer implements BlockEntityRenderer<GardenPotEntity>{
        // The rim's opening and the soil's height in each pot, in pixels: Crop Pot 4..12 under a rim at 7, Tree Pot 2..14 under a rim at 9.
        private static final float CROP_LO=4,CROP_HI=12,CROP_FLOOR=6,TREE_LO=2,TREE_HI=14,TREE_FLOOR=8,SOIL_DEPTH=.8f,GAP=.02f;
        @Override public void render(GardenPotEntity pot,float dt,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
            boolean tree=pot.tree();
            float lo=(tree?TREE_LO:CROP_LO)/16f,hi=(tree?TREE_HI:CROP_HI)/16f,floor=(tree?TREE_FLOOR:CROP_FLOOR)/16f;
            float opening=hi-lo,top=floor+SOIL_DEPTH/16f;
            var blocks=Minecraft.getInstance().getBlockRenderer();
            // The soil: a slab of its block sitting just inside the rim, clear of the pot's floor and walls.
            if(pot.soil().getItem() instanceof BlockItem dirt){
                pose.pushPose();
                float g=GAP/16f;
                pose.translate(lo+g,floor+g,lo+g);pose.scale(opening-2*g,SOIL_DEPTH/16f-g,opening-2*g);
                blocks.renderSingleBlock(dirt.getBlock().defaultBlockState(),pose,buffers,light,overlay);
                pose.popPose();
            }
            var plant=pot.plant();if(!(plant.getItem() instanceof BlockItem item))return;
            BlockState state=item.getBlock().defaultBlockState();
            float growth=pot.progress();
            if(item.getBlock() instanceof CropBlock crop)state=crop.getStateForAge(Math.round(growth*crop.getMaxAge()));
            else if(pot.ready())state=GardenPotEntity.ripe(state); // berries, wart and cocoa show their ripe look
            // Fit the plant's footprint inside the rim opening; a sapling grows from small to most of the opening.
            var bounds=state.getShape(pot.getLevel(),pot.getBlockPos()).bounds();
            float width=bounds.getXsize()>0?(float)Math.max(bounds.getXsize(),bounds.getZsize()):1f;
            float size=tree?.4f+.45f*growth:Math.min(.5f,opening/width);
            pose.pushPose();
            pose.translate(.5,top,.5);pose.scale(size,size,size);pose.translate(-.5,0,-.5);
            blocks.renderSingleBlock(state,pose,buffers,light,overlay);
            pose.popPose();
        }
    }
}
